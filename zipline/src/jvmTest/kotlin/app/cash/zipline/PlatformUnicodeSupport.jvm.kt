package app.cash.zipline

private val osName: String = System.getProperty("os.name").orEmpty()

/**
 * The JVM host loads whichever host library was built for the machine it runs on: the CoreFoundation
 * dylib on macOS, the Lite-stub `.so` on Linux. Android is a separate source set, so `os.name`
 * being "Linux" there cannot leak into this answer.
 */
internal actual val hostSupportsPlatformUnicode: Boolean
  get() = !osName.startsWith("Linux", ignoreCase = true)

internal actual val hostUsesHermesIntl: Boolean
  get() = osName.startsWith("Mac", ignoreCase = true) || osName.startsWith("Darwin", ignoreCase = true)
