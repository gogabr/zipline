package app.cash.zipline

import java.util.Locale

/** Switches the default locale for the duration of the block, restoring the previous one after. */
internal actual fun withDeviceLocale(tag: String, block: () -> Unit): Boolean {
  val previous = Locale.getDefault()
  Locale.setDefault(Locale.forLanguageTag(tag))
  return try {
    block()
    true
  } finally {
    Locale.setDefault(previous)
  }
}
