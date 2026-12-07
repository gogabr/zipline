package app.cash.zipline

/**
 * Runs [block] with the device locale set to [tag], and reports whether this platform could
 * provide that locale.
 *
 * The behaviour under test is the same everywhere; only the way a locale is established differs:
 *
 * * Android can switch the default locale for the duration of a test, so the test restores the
 *   previous one afterwards.
 * * Kotlin/Native cannot: Hermes' CoreFoundation backend reads the locale once per process, so the
 *   request is honoured only when the process was started with `_HERMES_TEST_LOCALE` naming it.
 * * The JVM host cannot either, and does not need to: it builds Hermes with `HERMES_ENABLE_INTL`, so
 *   `toLocale*` never reaches the platform Unicode backend, and `Locale.setDefault` does not affect
 *   ICU's process locale.
 *
 * A `false` result means "not testable here", not "passed": the single body in
 * `DeviceLocaleUnicodeTest` runs on Android and on an iOS simulator launched per locale.
 */
internal expect fun withDeviceLocale(tag: String, block: () -> Unit): Boolean

/** `tr_TR` and `tr-TR` name the same locale; compare them in one spelling. */
internal fun normalizeLocaleTag(tag: String): String = tag.replace('_', '-').lowercase()
