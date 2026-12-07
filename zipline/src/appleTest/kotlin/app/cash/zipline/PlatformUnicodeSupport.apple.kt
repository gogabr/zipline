package app.cash.zipline

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.OsFamily
import kotlin.native.Platform

/** Apple targets use Hermes' CoreFoundation backend. */
internal actual val hostSupportsPlatformUnicode: Boolean
  get() = true

/** Only the macOS host library is built with `HERMES_ENABLE_INTL`; iOS is not. */
@OptIn(ExperimentalNativeApi::class)
internal actual val hostUsesHermesIntl: Boolean
  get() = Platform.osFamily == OsFamily.MACOSX
