package app.cash.zipline

/** The Linux host build keeps `HERMES_UNICODE_LITE`: it is a build convenience, not a target. */
internal actual val hostSupportsPlatformUnicode: Boolean
  get() = false

internal actual val hostUsesHermesIntl: Boolean
  get() = false
