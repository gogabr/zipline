package app.cash.zipline

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The device-locale behaviour of `hermes::platform_unicode`, written once and run wherever a locale
 * can be established: on Android through `Locale.setDefault`, on an iOS simulator launched per
 * locale with `_HERMES_TEST_LOCALE`. [withDeviceLocale] answers whether this platform can provide
 * the requested locale, so no assertion is duplicated per platform.
 */
class DeviceLocaleUnicodeTest {
  private val jsEngine = JsEngine.create()

  @AfterTest
  fun tearDown() {
    jsEngine.close()
  }

  @Test
  fun turkishDeviceLocaleUsesDottedAndDotlessI() = inDeviceLocale("tr-TR") {
    assertEquals("İ", jsEngine.evaluate("'i'.toLocaleUpperCase();"))
    assertEquals("ı", jsEngine.evaluate("'I'.toLocaleLowerCase();"))
  }

  @Test
  fun turkishDeviceLocaleLeavesLocaleIndependentCaseAlone() = inDeviceLocale("tr-TR") {
    // toUpperCase takes no locales argument, so the device locale must not leak into it.
    assertEquals("I", jsEngine.evaluate("'i'.toUpperCase();"))
    assertEquals("i", jsEngine.evaluate("'I'.toLowerCase();"))
  }

  @Test
  fun russianDeviceLocaleCollatesYoBetweenYeAndZhe() = inDeviceLocale("ru-RU") {
    // Code-unit order would sort Yo after Zhe.
    assertEquals(-1, jsEngine.evaluate("'ё'.localeCompare('ж');"))
    assertEquals(-1, jsEngine.evaluate("'е'.localeCompare('ё');"))
  }

  @Test
  fun localeTagOverridesTheDeviceLocale() = inDeviceLocale("ru-RU") {
    // A locales argument replaces the device locale, as ECMA-402 requires.
    assertEquals("ПРИВЕТ İ", jsEngine.evaluate("'привет i'.toLocaleUpperCase('tr-TR');"))
    assertEquals("ПРИВЕТ I", jsEngine.evaluate("'привет i'.toLocaleUpperCase();"))
    // The lowercase direction needs the dotless ASCII I: İ lowercases to 'i' plus a combining dot
    // under a non-Turkic locale, so comparing it as a string would hide the mapping.
    assertEquals("ı", jsEngine.evaluate("'I'.toLocaleLowerCase('tr-TR');"))
    assertEquals("i", jsEngine.evaluate("'I'.toLocaleLowerCase();"))
  }

  @Test
  fun localeTagOverridesATurkishDeviceLocale() = inDeviceLocale("tr-TR") {
    assertEquals("I", jsEngine.evaluate("'i'.toLocaleUpperCase('en-US');"))
  }
}

/**
 * Runs [block] where platform Unicode exists and the platform can provide [tag]. A skip is
 * intentional and is reported by [withDeviceLocale]; the Linux Lite stub has nothing to test.
 */
internal fun inDeviceLocale(tag: String, block: () -> Unit) {
  if (!hostSupportsPlatformUnicode) return
  withDeviceLocale(tag, block)
}
