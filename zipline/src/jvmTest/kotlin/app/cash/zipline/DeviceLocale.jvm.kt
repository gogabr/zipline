package app.cash.zipline

/**
 * The JVM host cannot switch the locale of the engine: it builds Hermes with `HERMES_ENABLE_INTL`,
 * whose ICU default locale is fixed for the process and ignores `Locale.setDefault`.
 */
internal actual fun withDeviceLocale(tag: String, block: () -> Unit): Boolean = false
