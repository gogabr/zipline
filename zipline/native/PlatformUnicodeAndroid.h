#pragma once

#include <jni.h>

namespace zipline {

/**
 * Resolves and caches everything `PlatformUnicodeAndroid.cpp` needs: the `JavaVM`, a global
 * reference to `app.cash.zipline.internal.AndroidUnicodeUtils`, and its four static `jmethodID`s.
 *
 * Must be called with a `JNIEnv` obtained on a thread that has a Java frame (the app's own
 * `ClassLoader`), or `FindClass` resolves against the boot class path and fails. `ContextJni`'s
 * constructor is such a place.
 */
void initializePlatformUnicodeJni(JNIEnv* env);

} // namespace zipline
