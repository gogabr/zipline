package app.cash.zipline

/** Android always converts case through `java.lang.String` (see `AndroidUnicodeUtils`). */
internal actual val hostSupportsPlatformUnicode: Boolean
  get() = true

/** `HERMES_ENABLE_INTL` is off on Android, so `toLocale*` goes through `platform_unicode`. */
internal actual val hostUsesHermesIntl: Boolean
  get() = false
