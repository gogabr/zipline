package app.cash.zipline

/**
 * Whether this platform's engine implements the four `hermes::platform_unicode` entry points
 * (case conversion, collation, date formatting, normalization).
 *
 * True on Android, iOS and the macOS host; false on the Linux host build, which deliberately ships
 * the no-op "Lite" backend. Tests branch on this instead of assuming one behaviour everywhere, so
 * the Linux limitation is asserted rather than silently skipped.
 */
internal expect val hostSupportsPlatformUnicode: Boolean

/**
 * Whether `toLocaleUpperCase`, `toLocaleLowerCase` and `localeCompare` are served by ECMA-402
 * `Intl` rather than by `hermes::platform_unicode`.
 *
 * Only the macOS host build enables `HERMES_ENABLE_INTL`; Android and iOS route those calls through
 * `platform_unicode`, which ignores a locale tag argument and always uses the device locale.
 */
internal expect val hostUsesHermesIntl: Boolean
