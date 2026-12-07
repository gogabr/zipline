/*
 * Android implementation of `hermes::platform_unicode`.
 *
 * Hermes' own Java backend needs fbjni plus a Java class that this project does not package, and
 * pulling fbjni in previously broke the app at runtime. This shim calls a plain Kotlin helper
 * (`app.cash.zipline.internal.AndroidUnicodeUtils`) over JNI instead, so case conversion, collation,
 * date formatting and normalization all use the platform's own routines and the device locale.
 */

#include "PlatformUnicodeAndroid.h"

#ifdef __ANDROID__

#include <hermes/Platform/Unicode/PlatformUnicode.h>

#include <cstddef>
#include <mutex>
#include <vector>

#include <android/log.h>

namespace {

constexpr const char* kLogTag = "ZiplineUnicode";
constexpr const char* kHelperClass = "app/cash/zipline/internal/AndroidUnicodeUtils";

struct JniState {
  JavaVM* vm = nullptr;
  jclass helper = nullptr;
  jmethodID convertToCase = nullptr;
  jmethodID localeCompare = nullptr;
  jmethodID dateFormat = nullptr;
  jmethodID normalize = nullptr;
  bool ready = false;
};

JniState& state() {
  static JniState instance;
  return instance;
}

std::once_flag& initFlag() {
  static std::once_flag flag;
  return flag;
}

/// Detaches the calling thread when it leaves scope, but only if this file attached it.
class ThreadDetacher {
 public:
  explicit ThreadDetacher(JavaVM* vm) : vm_(vm) {}
  ~ThreadDetacher() {
    if (vm_ != nullptr) {
      vm_->DetachCurrentThread();
    }
  }

 private:
  JavaVM* vm_;
};

/// The environment for the current thread, attaching it if the engine called us off a Java thread.
/// Returns nullptr when the JVM cannot be reached; callers then fall back to a no-op.
JNIEnv* envForCurrentThread() {
  JniState& s = state();
  if (!s.ready || s.vm == nullptr) {
    return nullptr;
  }

  JNIEnv* env = nullptr;
  if (s.vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) == JNI_OK) {
    return env;
  }

#ifndef __ANDROID__
  if (s.vm->AttachCurrentThread(reinterpret_cast<void**>(&env), nullptr) != JNI_OK) {
#else
  if (s.vm->AttachCurrentThread(&env, nullptr) != JNI_OK) {
#endif
    return nullptr;
  }
  if (env != nullptr) {
    thread_local ThreadDetacher detacher(s.vm);
  }
  return env;
}

/// Logs and clears a pending Java exception. Case conversion must never unwind a Java exception
/// through the engine, and a pending exception left behind aborts the process at the next JNI call.
void logAndClear(JNIEnv* env, const char* where) {
  if (env->ExceptionCheck()) {
    env->ExceptionDescribe();
    env->ExceptionClear();
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "JNI call failed in %s", where);
  }
}

jstring toJavaString(JNIEnv* env, llvh::ArrayRef<char16_t> chars) {
  return env->NewString(
      reinterpret_cast<const jchar*>(chars.data()), static_cast<jsize>(chars.size()));
}

/// The explicit BCP-47 tag as a Java string, or null when the caller passed none.
jstring toJavaLocale(JNIEnv* env, llvh::ArrayRef<char16_t> tag) {
  if (tag.empty()) {
    return nullptr;
  }
  return toJavaString(env, tag);
}

/// Replaces `out` with the contents of `str`. The length may change (ß becomes SS).
bool copyFromJavaString(JNIEnv* env, jstring str, std::vector<char16_t>& out) {
  if (str == nullptr) {
    return false;
  }
  const jsize length = env->GetStringLength(str);
  out.resize(static_cast<size_t>(length));
  if (length > 0) {
    const jchar* chars = env->GetStringChars(str, nullptr);
    if (chars == nullptr) {
      return false;
    }
    for (jsize i = 0; i < length; i++) {
      out[static_cast<size_t>(i)] = static_cast<char16_t>(chars[i]);
    }
    env->ReleaseStringChars(str, chars);
  }
  return true;
}

} // namespace

namespace zipline {

void initializePlatformUnicodeJni(JNIEnv* env) {
  std::call_once(initFlag(), [env]() {
    JniState& s = state();

    // A pending exception left by unrelated code would make every JNI call below abort the VM
    // ("JNI FindClass called with pending exception"). It is not ours to swallow, so hold on to it
    // and rethrow it once our own lookups are done.
    jthrowable pending = env->ExceptionOccurred();
    if (pending != nullptr) {
      env->ExceptionClear();
      __android_log_print(
          ANDROID_LOG_WARN, kLogTag, "initializing with an unrelated exception pending");
    }
    auto restorePending = [env, pending]() {
      if (pending != nullptr) {
        env->Throw(pending);
        env->DeleteLocalRef(pending);
      }
    };

    if (env->GetJavaVM(&s.vm) != JNI_OK || s.vm == nullptr) {
      __android_log_print(
          ANDROID_LOG_ERROR, kLogTag, "no JavaVM; platform Unicode stays disabled");
      restorePending();
      return;
    }

    jclass local = env->FindClass(kHelperClass);
    if (local == nullptr) {
      __android_log_print(
          ANDROID_LOG_ERROR,
          kLogTag,
          "cannot resolve %s; non-ASCII case conversion will be a no-op "
          "(check the R8 keep rule)",
          kHelperClass);
      logAndClear(env, "FindClass");
      restorePending();
      return;
    }
    s.helper = static_cast<jclass>(env->NewGlobalRef(local));
    env->DeleteLocalRef(local);
    if (s.helper == nullptr) {
      logAndClear(env, "NewGlobalRef");
      restorePending();
      return;
    }

    s.convertToCase = env->GetStaticMethodID(
        s.helper,
        "convertToCase",
        "(Ljava/lang/String;IZLjava/lang/String;)Ljava/lang/String;");
    s.localeCompare = env->GetStaticMethodID(
        s.helper,
        "localeCompare",
        "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)I");
    s.dateFormat = env->GetStaticMethodID(
        s.helper, "dateFormat", "(DZZ)Ljava/lang/String;");
    s.normalize =
        env->GetStaticMethodID(s.helper, "normalize", "(Ljava/lang/String;I)Ljava/lang/String;");

    if (s.convertToCase == nullptr || s.localeCompare == nullptr || s.dateFormat == nullptr ||
        s.normalize == nullptr) {
      logAndClear(env, "GetStaticMethodID");
      __android_log_print(ANDROID_LOG_ERROR, kLogTag, "helper methods missing; Unicode disabled");
      restorePending();
      return;
    }

    s.ready = true;
    restorePending();
  });
}

} // namespace zipline

namespace hermes {
namespace platform_unicode {

int localeCompare(
    llvh::ArrayRef<char16_t> left,
    llvh::ArrayRef<char16_t> right,
    llvh::ArrayRef<char16_t> tag) {
  JNIEnv* env = envForCurrentThread();
  if (env == nullptr) {
    return 0;
  }

  jstring jLeft = toJavaString(env, left);
  jstring jRight = toJavaString(env, right);
  jstring jTag = toJavaLocale(env, tag);
  jint result = 0;
  if (jLeft != nullptr && jRight != nullptr) {
    result =
        env->CallStaticIntMethod(state().helper, state().localeCompare, jLeft, jRight, jTag);
    if (env->ExceptionCheck()) {
      logAndClear(env, "localeCompare");
      result = 0;
    }
  }
  if (jLeft != nullptr) env->DeleteLocalRef(jLeft);
  if (jRight != nullptr) env->DeleteLocalRef(jRight);
  if (jTag != nullptr) env->DeleteLocalRef(jTag);

  // String.prototype.localeCompare asserts this range; the helper already clamps.
  return result < 0 ? -1 : (result > 0 ? 1 : 0);
}

void dateFormat(
    double unixtimeMs,
    bool formatDate,
    bool formatTime,
    llvh::SmallVectorImpl<char16_t>& buf) {
  JNIEnv* env = envForCurrentThread();
  if (env == nullptr) {
    return;
  }

  auto jFormatted = static_cast<jstring>(env->CallStaticObjectMethod(
      state().helper,
      state().dateFormat,
      static_cast<jdouble>(unixtimeMs),
      static_cast<jboolean>(formatDate),
      static_cast<jboolean>(formatTime)));
  if (env->ExceptionCheck()) {
    logAndClear(env, "dateFormat");
    return;
  }

  std::vector<char16_t> converted;
  if (copyFromJavaString(env, jFormatted, converted)) {
    buf.append(converted.begin(), converted.end());
  }
  if (jFormatted != nullptr) env->DeleteLocalRef(jFormatted);
}

void convertToCase(
    llvh::SmallVectorImpl<char16_t>& cs,
    CaseConversion targetCase,
    bool useCurrentLocale,
    llvh::ArrayRef<char16_t> tag) {
  JNIEnv* env = envForCurrentThread();
  if (env == nullptr) {
    return;
  }

  std::vector<char16_t> input(cs.begin(), cs.end());
  jstring jInput = toJavaString(env, input);
  if (jInput == nullptr) {
    logAndClear(env, "convertToCase/NewString");
    return;
  }
  jstring jTag = toJavaLocale(env, tag);

  auto jConverted = static_cast<jstring>(env->CallStaticObjectMethod(
      state().helper,
      state().convertToCase,
      jInput,
      static_cast<jint>(targetCase),
      static_cast<jboolean>(useCurrentLocale),
      jTag));
  env->DeleteLocalRef(jInput);
  if (jTag != nullptr) env->DeleteLocalRef(jTag);

  if (env->ExceptionCheck()) {
    logAndClear(env, "convertToCase");
    return;
  }

  std::vector<char16_t> converted;
  if (copyFromJavaString(env, jConverted, converted)) {
    cs.assign(converted.begin(), converted.end());
  }
  if (jConverted != nullptr) env->DeleteLocalRef(jConverted);
}

void normalize(llvh::SmallVectorImpl<char16_t>& buf, NormalizationForm form) {
  JNIEnv* env = envForCurrentThread();
  if (env == nullptr) {
    return;
  }

  std::vector<char16_t> input(buf.begin(), buf.end());
  jstring jInput = toJavaString(env, input);
  if (jInput == nullptr) {
    logAndClear(env, "normalize/NewString");
    return;
  }

  auto jNormalized = static_cast<jstring>(env->CallStaticObjectMethod(
      state().helper, state().normalize, jInput, static_cast<jint>(form)));
  env->DeleteLocalRef(jInput);

  if (env->ExceptionCheck()) {
    logAndClear(env, "normalize");
    return;
  }

  std::vector<char16_t> converted;
  if (copyFromJavaString(env, jNormalized, converted)) {
    buf.assign(converted.begin(), converted.end());
  }
  if (jNormalized != nullptr) env->DeleteLocalRef(jNormalized);
}

} // namespace platform_unicode
} // namespace hermes

#endif // __ANDROID__
