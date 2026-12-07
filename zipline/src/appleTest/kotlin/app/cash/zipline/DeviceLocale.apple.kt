package app.cash.zipline

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import platform.posix.getenv

/**
 * Honours the request only when the process was started for that locale: Hermes' CoreFoundation
 * backend caches its locale on first use, so it cannot be changed from inside a test.
 *
 * The iOS run is therefore launched once per locale with `_HERMES_TEST_LOCALE`, and this returns
 * `false` for any other locale.
 */
@OptIn(ExperimentalForeignApi::class)
internal actual fun withDeviceLocale(tag: String, block: () -> Unit): Boolean {
  val current = getenv("_HERMES_TEST_LOCALE")?.toKString() ?: return false
  if (normalizeLocaleTag(current) != normalizeLocaleTag(tag)) return false
  block()
  return true
}
