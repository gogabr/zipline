package app.cash.zipline.internal

import java.text.Collator
import java.text.DateFormat
import java.text.Normalizer
import java.util.Date
import java.util.Locale

/**
 * The Android half of `hermes::platform_unicode`, called from `native/PlatformUnicodeAndroid.cpp`.
 *
 * Hermes ships an equivalent Java class, but its C++ side needs `fbjni`, which broke this project at
 * runtime before. A plain JNI call into these `@JvmStatic` methods needs no extra dependency.
 *
 * Every function here is resolved by name from native code, so the R8 rules in
 * `src/jniMain/resources/META-INF/proguard/app_cash_zipline.pro` keep it.
 */
internal object AndroidUnicodeUtils {
  /** Mirrors `hermes::platform_unicode::CaseConversion`. */
  private const val TO_UPPER = 0
  private const val TO_LOWER = 1

  /** Mirrors `hermes::platform_unicode::NormalizationForm`. */
  private const val FORM_C = 0
  private const val FORM_D = 1
  private const val FORM_KC = 2
  private const val FORM_KD = 3

  /**
   * Collation, in the caller's explicit locale when one was passed, else in the device locale.
   *
   * The return value is clamped: `String.prototype.localeCompare` asserts the result is in -1..1,
   * and `Collator.compare` is only documented to return a negative, zero or positive int.
   */
  @JvmStatic
  fun localeCompare(left: String, right: String, tag: String?): Int {
    val collator = Collator.getInstance(localeFor(tag))
    // Match CoreFoundation's kCFCompareNonliteral and ECMA-262's canonical equivalence, so a
    // precomposed and a decomposed spelling of the same letter compare equal.
    collator.decomposition = Collator.CANONICAL_DECOMPOSITION
    return collator.compare(left, right).coerceIn(-1, 1)
  }

  /** Formats a timestamp in the device locale, appending date and/or time like the CF backend. */
  @JvmStatic
  fun dateFormat(unixtimeMs: Double, formatDate: Boolean, formatTime: Boolean): String {
    val locale = Locale.getDefault()
    val format: DateFormat = when {
      formatDate && formatTime ->
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM, locale)

      formatDate -> DateFormat.getDateInstance(DateFormat.MEDIUM, locale)

      formatTime -> DateFormat.getTimeInstance(DateFormat.MEDIUM, locale)

      // Hermes never asks for neither; the CF backend would produce an empty string.
      else -> return ""
    }
    return format.format(Date(unixtimeMs.toLong()))
  }

  /**
   * Case conversion using the platform's full Unicode mapping.
   *
   * `useCurrentLocale` false means ECMA-262's locale-independent mapping, which Java spells
   * `Locale.ROOT`; true means the device locale, which is what `toLocaleUpperCase` asks for. An
   * explicit tag -- `toLocaleUpperCase('tr-TR')` -- wins over both, as ECMA-402 requires.
   */
  @JvmStatic
  fun convertToCase(
    input: String,
    targetCase: Int,
    useCurrentLocale: Boolean,
    tag: String?,
  ): String {
    val locale = when {
      tag != null -> localeFor(tag)
      useCurrentLocale -> Locale.getDefault()
      else -> Locale.ROOT
    }
    return when (targetCase) {
      TO_UPPER -> input.uppercase(locale)
      TO_LOWER -> input.lowercase(locale)
      else -> input
    }
  }

  /** The locale a BCP-47 tag names, falling back to the device locale if it names none. */
  private fun localeFor(tag: String?): Locale {
    if (tag == null) return Locale.getDefault()
    val parsed = Locale.forLanguageTag(tag)
    // forLanguageTag yields the root locale for a tag it cannot parse.
    return if (parsed.language.isEmpty()) Locale.getDefault() else parsed
  }

  /** Normalizes into one of the four UAX #15 forms. */
  @JvmStatic
  fun normalize(input: String, form: Int): String {
    val target = when (form) {
      FORM_C -> Normalizer.Form.NFC
      FORM_D -> Normalizer.Form.NFD
      FORM_KC -> Normalizer.Form.NFKC
      FORM_KD -> Normalizer.Form.NFKD
      else -> return input
    }
    return Normalizer.normalize(input, target)
  }
}
