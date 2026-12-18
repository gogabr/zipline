/*
 * Kotlin/Native host backend for Host2JsBridgeEndToEndTest.
 *
 * The round trip goes through the production engine's host-to-JS call path: callGuestFunction
 * converts each argument with anyToJs (virtual dispatch through the generated convertToJs
 * overrides, real guest factories for Long and the collections) and decodes the result with
 * bridgeForAny. The engine owns the bridge handles, so the test never frees one itself.
 */
package app.cash.zipline.bridge.test

import app.cash.zipline.JsEngine
import app.cash.zipline.internal.initModuleLoader
import app.cash.zipline.internal.loadJsModule

/** The guest app module id, as assigned by ZiplineCompiler (./<entry file>.js). */
private const val GUEST_MODULE = "./zipline-root-zipline-bridge-kotlin-plugin-tests.js"

actual class TestHost2Js actual constructor() {
  private val jsEngine = JsEngine.create()

  init {
    initModuleLoader(jsEngine)
    // The guest owns the identity and JSON.stringify entry points. require() stays inside the
    // thunk so a host that never loaded the guest module still fails inside the conversion (the
    // loud missing-prototype path) rather than on a missing global.
    jsEngine.evaluateForBridge(
      "globalThis.echoHostValue = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.echoHostValue(v); }; " +
        "globalThis.stringifyHostValue = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.stringifyHostValue(v); }; " +
        "globalThis.describeMutableBody = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeMutableBody(v); }; " +
        "globalThis.describeNarrowHolder = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeNarrowHolder(v); }; " +
        "globalThis.describeNarrowScalarProbe = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeNarrowScalarProbe(v); }; " +
        "globalThis.describeScalarArg = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeScalarArg(v); }; " +
        "globalThis.describeEncodingProbe = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeEncodingProbe(v); }; " +
        "globalThis.provideEncodingProbe = function () { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.provideEncodingProbe(); }; " +
        "globalThis.enumIsGuestSecond = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.enumIsGuestSecond(v); }; " +
        "globalThis.enumWhenName = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.enumWhenName(v); }; " +
        "globalThis.describeEnum = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeEnum(v); }; " +
        "globalThis.describeEnumList = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeEnumList(v); }; " +
        "globalThis.describeEnumNullable = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeEnumNullable(v); }; " +
        "globalThis.describeSizedEnum = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeSizedEnum(v); }; " +
        "globalThis.describeRichEnum = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeRichEnum(v); }; " +
        "globalThis.describeOp = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeOp(v); }; " +
        "globalThis.describeBridgedSealedHolder = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeBridgedSealedHolder(v); }; " +
        "globalThis.provideBridgedSealedHolder = function () { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.provideBridgedSealedHolder(); }; " +
        "globalThis.describeEnumDefaults = function (v) { " +
        "return require('$GUEST_MODULE').app.cash.zipline.bridge.test.describeEnumDefaults(v); }; 0",
      "host2js_test_globals.js",
    )
  }

  actual fun loadGuest() {
    for ((id, base64) in GeneratedGuest.modules) {
      loadJsModule(jsEngine, id, decodeGuestModule(base64))
    }
  }

  actual fun roundTrip(value: Any): Any? = jsEngine.callGuestFunction("echoHostValue", listOf(value))

  actual fun toJson(value: Any): String = jsEngine.callGuestFunction("stringifyHostValue", listOf(value)) as String

  actual fun hasGlobalFunction(name: String): Boolean = jsEngine.hasGlobalFunction(name)

  actual fun callGuestFunction(name: String, args: List<Any?>): Any? = jsEngine.callGuestFunction(name, args)

  actual fun evaluateForBridge(script: String): Any? = jsEngine.evaluateForBridge(script, "sink.js")

  actual fun close() {
    jsEngine.close()
  }
}
