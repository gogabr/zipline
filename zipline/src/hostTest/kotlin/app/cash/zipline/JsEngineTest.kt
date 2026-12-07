/*
 * Copyright (C) 2021 Square, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package app.cash.zipline

import app.cash.zipline.internal.bridge.CallChannel
import app.cash.zipline.internal.bridge.OUTBOUND_CHANNEL_NAME
import assertk.assertThat
import assertk.assertions.startsWith
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class HermesTest {
  private val jsEngine = JsEngine.create()

  @AfterTest
  fun tearDown() {
    jsEngine.close()
  }

  @Test
  fun version() {
    assertNotEquals("", JsEngine.version)
  }

  @Test fun helloWorld() {
    val hello = jsEngine.evaluate("'hello, world!'.toUpperCase();") as String?
    assertEquals("HELLO, WORLD!", hello)
  }

  // Unicode and locale behaviour differs per platform on purpose (see
  // specs/platform-unicode): everything below is either true everywhere or is
  // branched on hostSupportsPlatformUnicode / hostUsesHermesIntl.

  @Test fun emptyStringConvertsCase() {
    assertEquals("", jsEngine.evaluate("''.toUpperCase();"))
    assertEquals("", jsEngine.evaluate("''.toLowerCase();"))
  }

  @Test fun cyrillicCaseConversion() {
    if (!hostSupportsPlatformUnicode) return
    assertEquals(
      "ПРИВЕТ, ЁЖИК! ҐЄІЇ",
      jsEngine.evaluate("'привет, ёжик! ґєії'.toUpperCase();"),
    )
    assertEquals(
      "привет, ёжик! ґєії",
      jsEngine.evaluate("'ПРИВЕТ, ЁЖИК! ҐЄІЇ'.toLowerCase();"),
    )
  }

  @Test fun greekAndLatinExtendedCaseConversion() {
    if (!hostSupportsPlatformUnicode) return
    assertEquals("ŻÓŁĆ ΑΒΓ", jsEngine.evaluate("'żółć αβγ'.toUpperCase();"))
    assertEquals("żółć αβγ", jsEngine.evaluate("'ŻÓŁĆ ΑΒΓ'.toLowerCase();"))
  }

  @Test fun fullMappingsExpandAndFinalSigmaIsContextSensitive() {
    if (!hostSupportsPlatformUnicode) return
    assertEquals("STRASSE FI", jsEngine.evaluate("'straße ﬁ'.toUpperCase();"))
    assertEquals("οδυσσευς", jsEngine.evaluate("'ΟΔΥΣΣΕΥΣ'.toLowerCase();"))
  }

  @Test fun supplementaryPlaneCaseConversion() {
    if (!hostSupportsPlatformUnicode) return
    assertEquals(
      "\uD801\uDC00\uD801\uDC01",
      jsEngine.evaluate("'\\u{10428}\\u{10429}'.toUpperCase();"),
    )
    assertEquals(
      "\uD801\uDC28\uD801\uDC29",
      jsEngine.evaluate("'\\u{10400}\\u{10401}'.toLowerCase();"),
    )
  }

  @Test fun unpairedSurrogatesSurviveCaseConversion() {
    if (!hostSupportsPlatformUnicode) return
    // Compared inside the engine: a lone surrogate has no valid UTF-8 form.
    assertEquals(
      true,
      jsEngine.evaluate(
        "'\\uD801привет\\uDC00'.toUpperCase() === '\\uD801ПРИВЕТ\\uDC00';",
      ),
    )
  }

  @Test fun localeCompareUsesCollation() {
    if (!hostSupportsPlatformUnicode) return
    // Canonically equivalent, composed and decomposed.
    assertEquals(0, jsEngine.evaluate("'\\u00F6'.localeCompare('o\\u0308');"))
    // Code-unit order would put U+00E9 after U+007A; collation puts it between 'e' and 'f'.
    assertEquals(-1, jsEngine.evaluate("'é'.localeCompare('z');"))
    assertEquals(1, jsEngine.evaluate("'z'.localeCompare('é');"))
  }

  @Test fun localeCompareStaysWithinTheAssumedRange() {
    if (!hostSupportsPlatformUnicode) return
    // String.cpp asserts the result is in -1..1; a platform comparator that returns any
    // negative/positive int would abort a debug build.
    val script = "[" +
      "'ё'.localeCompare('ж'), 'ж'.localeCompare('ё'), 'a'.localeCompare('a')," +
      "''.localeCompare('a'), 'a'.localeCompare(''), 'Привет'.localeCompare('привет')" +
      "].every(function (r) { return r >= -1 && r <= 1; });"
    assertEquals(true, jsEngine.evaluate(script))
  }

  @Test fun dateToLocaleMethodsFormat() {
    if (!hostSupportsPlatformUnicode) return
    val combined = jsEngine.evaluate("new Date(1700000000000).toLocaleString();") as String
    val date = jsEngine.evaluate("new Date(1700000000000).toLocaleDateString();") as String
    val time = jsEngine.evaluate("new Date(1700000000000).toLocaleTimeString();") as String
    assertNotEquals("dateFormat not implemented", combined)
    assertNotEquals("dateFormat not implemented", date)
    assertNotEquals("dateFormat not implemented", time)
    assertNotEquals("", combined)
    assertNotEquals("", date)
    assertNotEquals("", time)
    assertNotEquals(date, time)
    // On mobile the date path carries no locale tag, so a locales argument changes nothing; the
    // macOS host formats dates in Intl, which does honour the tag.
    if (!hostUsesHermesIntl) {
      assertEquals(
        jsEngine.evaluate("new Date(0).toLocaleDateString();"),
        jsEngine.evaluate("new Date(0).toLocaleDateString('en-US');"),
      )
    }
  }

  @Test fun invalidDateToLocaleString() {
    assertEquals("Invalid Date", jsEngine.evaluate("new Date(NaN).toLocaleString();"))
  }

  @Test fun normalizeForms() {
    if (!hostSupportsPlatformUnicode) return
    assertEquals("A\u030A", jsEngine.evaluate("'\\u00C5'.normalize('NFD');"))
    assertEquals("\u00C5", jsEngine.evaluate("'A\\u030A'.normalize();"))
    assertEquals("fi", jsEngine.evaluate("'\\uFB01'.normalize('NFKD');"))
  }

  @Test fun normalizeInvalidFormThrowsRangeError() {
    // Hermes validates the form name before reaching the platform, so this holds everywhere.
    assertFailsWith<JsException> {
      jsEngine.evaluate("'abc'.normalize('INVALID');")
    }
  }

  @Test fun explicitLocaleTagOverridesTheDeviceLocale() {
    if (!hostSupportsPlatformUnicode) return
    // ECMA-402: a locales argument selects the mapping, whatever the device locale is. Turkish
    // dotted and dotless i make the difference visible.
    assertEquals("İ", jsEngine.evaluate("'i'.toLocaleUpperCase('tr-TR');"))
    assertEquals("ı", jsEngine.evaluate("'I'.toLocaleLowerCase('tr-TR');"))
    // A one-entry sequence means the same thing.
    assertEquals("İ", jsEngine.evaluate("'i'.toLocaleUpperCase(['tr-TR']);"))
    // Collation follows the tag too: Swedish sorts ö after z, German sorts it as o.
    assertEquals(1, jsEngine.evaluate("'ö'.localeCompare('z', 'sv-SE');"))
    assertEquals(-1, jsEngine.evaluate("'ö'.localeCompare('z', 'de-DE');"))
  }

  @Test fun explicitLocaleTagDoesNotChangeLocaleIndependentCase() {
    if (!hostSupportsPlatformUnicode) return
    // toUpperCase takes no locales argument, so a device locale cannot leak into it.
    assertEquals("I", jsEngine.evaluate("'i'.toUpperCase();"))
  }

  @Test fun linuxHostLeavesNonAsciiAlone() {
    if (hostSupportsPlatformUnicode) return
    // Declared behaviour of the Linux host build: the Lite stub is intentional.
    assertEquals("привет", jsEngine.evaluate("'привет'.toUpperCase();"))
    assertEquals("\u00C5", jsEngine.evaluate("'\\u00C5'.normalize('NFD');"))
    assertEquals(1, jsEngine.evaluate("'é'.localeCompare('z');"))
    assertEquals(
      "dateFormat not implemented",
      jsEngine.evaluate("new Date(0).toLocaleString();"),
    )
    assertEquals("HELLO", jsEngine.evaluate("'hello'.toUpperCase();"))
  }

  @Test fun exceptionsInScriptThrowInKotlin() {
    val t = assertFailsWith<JsException> {
      jsEngine.evaluate("nope();")
    }
    assertThat(t.message!!).startsWith("Property 'nope' doesn't exist")
  }

  @Test fun returnTypes() {
    assertEquals("test", jsEngine.evaluate("\"test\";"))
    assertEquals(true, jsEngine.evaluate("true;"))
    assertEquals(false, jsEngine.evaluate("false;"))
    assertEquals(1, jsEngine.evaluate("1;"))
    assertEquals(1.123, jsEngine.evaluate("1.123;"))

    assertNull(jsEngine.evaluate("undefined;"))
    assertNull(jsEngine.evaluate("null;"))

    // Arrays/objects don't fit the tagged-scalar return; they cross
    // through the outbound call channel (the production marshalling path).
    val received = mutableListOf<String>()
    jsEngine.initOutboundChannel(
      object : CallChannel {
        override fun call(callJson: String): String {
          received += callJson
          return callJson
        }

        override fun disconnect(instanceName: String): Boolean = true
      },
    )

    jsEngine.evaluate(
      """
      |globalThis.$OUTBOUND_CHANNEL_NAME.call(JSON.stringify(["test", true, false, 1, 1.123, undefined, null]));
      """.trimMargin(),
    )

    assertEquals(
      listOf("""["test",true,false,1,1.123,null,null]"""),
      received,
    )
  }

  @Test fun gc() {
    assertNull(jsEngine.evaluate("""globalThis.gc();"""))
  }
}
