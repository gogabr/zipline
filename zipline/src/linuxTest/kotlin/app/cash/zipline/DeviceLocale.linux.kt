package app.cash.zipline

/** The Linux host builds Hermes with the Unicode Lite stub, so there is no locale behaviour to test. */
internal actual fun withDeviceLocale(tag: String, block: () -> Unit): Boolean = false
