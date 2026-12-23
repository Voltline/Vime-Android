package com.voltline.vime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.voltline.vime.ime.EditorField
import com.voltline.vime.ime.SymbolPairs
import com.voltline.vime.ime.TypingContext
import com.voltline.vime.ime.decodeSettings
import org.json.JSONObject
import com.voltline.vime.ime.autoSpace
import com.voltline.vime.keyboard.categoryIndicator
import org.junit.Assert.*
import org.junit.Test

class InputParityTest {
    @Test fun practiceTimingSkipsPastesAndRoundsCharactersPerMinute() {
        assertNull(com.voltline.vime.app.practiceResult(7, 999, 0))
        val result = requireNotNull(com.voltline.vime.app.practiceResult(7, 6000, 53))
        assertEquals(70, result.speed)
        assertEquals(53, result.best)
    }

    @Test fun reversibleFlickUsesTheDominantAxisAndRadialThreshold() {
        fun direction(x: Float, y: Float) =
            com.voltline.vime.keyboard.flickDirection(androidx.compose.ui.geometry.Offset(x, y), 20f)
        assertEquals(listOf(0, 2, 1, 3, 4, 0), listOf(direction(0f, 0f), direction(0f, -30f),
            direction(-44f, -30f), direction(44f, -30f), direction(0f, 27f), direction(5f, -7f)))
        assertEquals(2, direction(15f, -15f))
    }

    @Test fun nestedPairsOnlyMatchTheirOwnClosingMark() {
        val pairs = SymbolPairs()
        assertFalse(pairs.matches(TypingContext("(", ")")))
        pairs.remember("a", "(")
        pairs.remember("a(", "「")
        assertTrue(pairs.matches(TypingContext("a(「", "」)")))
        assertFalse(pairs.matches(TypingContext("a(「文", "」)")))
        assertTrue(pairs.matches(TypingContext("a(「文", "」)"), "」"))
        pairs.pop()
        assertTrue(pairs.matches(TypingContext("a(「文」", ")"), ")"))
        assertFalse(pairs.matches(TypingContext("b(", ")")))
        assertFalse(pairs.active)
    }

    @Test fun fieldsRespectClassVariationAndPrivacyFlags() {
        val text = InputType.TYPE_CLASS_TEXT
        assertTrue(EditorField(text).assists)
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)) {
            val password = EditorField(text or variation)
            assertTrue(password.password)
            assertFalse(password.assists)
        }
        val pin = EditorField(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        assertTrue(pin.numeric && pin.password)
        assertFalse(pin.address)
        assertFalse(EditorField(text or InputType.TYPE_TEXT_VARIATION_URI).assists)
        assertFalse(EditorField(text or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS).assists)
        assertFalse(EditorField(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING).assists)
        assertTrue(EditorField(text or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS).capitalize("abc"))
        assertTrue(EditorField(text or InputType.TYPE_TEXT_FLAG_CAP_WORDS).capitalize("abc "))
    }

    @Test fun tabPositionFollowsProgressEvenWithTheSameFrames() {
        val frames = listOf(0f to 52f, 56f to 72f, 132f to 52f)
        assertEquals(0f to 52f, categoryIndicator(frames, 0f))
        assertEquals(56f to 72f, categoryIndicator(frames, 1f))
        assertEquals(94f to 62f, categoryIndicator(frames, 1.5f))
        assertEquals(132f to 52f, categoryIndicator(frames, 2.2f))
        assertEquals(28f to 62f, categoryIndicator(frames, 0.5f))
        assertNull(categoryIndicator(emptyList(), 0f))
    }

    @Test fun completionNeedsAWholeWord() {
        assertEquals("I'm", TypingContext("say I'm", ".").englishWord())
        assertNull(TypingContext("hel", "lo").englishWord())
        assertNull(TypingContext("hel", "'s").englishWord())
        assertNull(TypingContext("42hel", "").englishWord())
        assertNull(TypingContext("café", "").englishWord())
        assertNull(TypingContext("a".repeat(160), "").englishWord())
        assertEquals("", autoSpace('.'))
        assertEquals("", autoSpace(' '))
        assertEquals(" ", autoSpace(null))
    }

    @Test fun contractionIgnoresPathsHandlesAndPartialWords() {
        assertEquals("dont", TypingContext("“dont", "").contractionWord())
        for (prefix in listOf("/", "@", ".", "-", "_", "7", "あ")) {
            assertNull(TypingContext(prefix + "dont", "").contractionWord())
        }
        assertNull(TypingContext("dont", "a").contractionWord())
    }

    @Test fun doubleSpaceHonorsQuotesTimeAndWordBoundary() {
        assertTrue(TypingContext("“hello” ", "").doubleSpace(599))
        assertFalse(TypingContext("hello ", "").doubleSpace(600))
        assertFalse(TypingContext("hello. ", "").doubleSpace(100))
        assertFalse(TypingContext("hello  ", "").doubleSpace(100))
    }

    @Test fun capitalizationAfterPunctuationNeedsWhitespace() {
        assertTrue(TypingContext.sentenceStart("Stop!” "))
        assertTrue(TypingContext.sentenceStart("结束。」 "))
        assertTrue(TypingContext.sentenceStart("hello\n"))
        assertFalse(TypingContext.sentenceStart("hello "))
        assertFalse(TypingContext.sentenceStart("hello."))
    }

    private fun decode(json: JSONObject) = decodeSettings(json, setOf("vime.koreanEnglish"),
        listOf("chinese", "hyphen", "slash"), listOf("colon", "chinese"))

    @Test fun optionsThatAreGoneAreNotRestored() {
        val old = JSONObject().put("format", "vime_android_settings_backup_v1").put("previews", false)
            .put("prolongedKey", false).put("previewDwellMs", 300)
        assertEquals(mapOf<String, Any>("previews" to false), decode(old))
    }

    @Test fun layoutLimitsMatchTheKeyboard() {
        val json = JSONObject().put("format", "vime_android_settings_backup_v1")
            .put("keyboardHeightScale", 1.6).put("vime.keyCornerRadius", 17)
        assertEquals(1.6f, decode(json)["keyboardHeightScale"])
        assertEquals(16f, decode(json)["vime.keyCornerRadius"])
    }

    @Test fun keyboardCornersAreIndependentOfKeyRadius() {
        val json = JSONObject().put("format", "vime_android_settings_backup_v1").put("vime.keyCornerRadius", 12)
        assertFalse(decode(json).containsKey("roundedKeyboardTop"))
        for (enabled in listOf(false, true)) {
            val result = decode(json.put("roundedKeyboardTop", enabled))
            assertEquals(enabled, result["roundedKeyboardTop"])
            assertEquals(12f, result["vime.keyCornerRadius"])
        }
        assertTrue(runCatching { decode(json.put("roundedKeyboardTop", "false")) }.isFailure)
    }

    @Test fun bottomRowRetainsRequiredKeysAndAddressShortcuts() {
        val original = listOf("language", "symbol:😊", "space", "symbol:！")
        val json = JSONObject().put("format", "vime_android_settings_backup_v1").put("bottomRow", org.json.JSONArray(original))
        val layout = com.voltline.vime.ime.KeyboardLayout
        assertEquals(original, layout.parse(org.json.JSONArray(decode(json)["bottomRow"] as String)))
        assertEquals(listOf("language", "symbol:😊", "emoji", "punctuation", "space", "symbol:！"), layout.forField(original, true))
        for (bad in listOf(original - "space", original - "language", original + "language", original + "symbol:?")) {
            assertTrue(runCatching { decode(json.put("bottomRow", org.json.JSONArray(bad))) }.isFailure)
        }
        assertFalse(layout.symbol("abcde"))
        assertFalse(layout.symbol("a\nb"))
    }

    @Test fun legacyBackupDoesNotResetNewSettings() {
        val json = JSONObject().put("format", "vime_android_settings_backup_v1").put("glideTyping", true)
        assertEquals(mapOf("glideTyping" to true), decode(json))
        json.put("engine", JSONObject().put("vime.koreanEnglish", false).put("unknown", true))
            .put("chineseDateFormat", "slash").put("appLanguage", "ko")
            .put("customSwipeSymbols", JSONObject().put("q", "！"))
            .put("numberRailSymbols", org.json.JSONArray().put("+").put("×"))
        val result = decode(json)
        assertEquals(false, result["vime.koreanEnglish"])
        assertEquals("slash", result["vime.chineseDateFormat"])
        assertEquals("ko", result["appLanguage"])
        assertFalse(result.containsKey("unknown"))
        assertEquals("！", JSONObject(result["customSwipeSymbols"] as String).getString("q"))
        assertEquals("×", org.json.JSONArray(result["numberRailSymbols"] as String).getString(1))
    }

    @Test fun malformedBackupDoesNotReturnPartialChanges() {
        val json = JSONObject().put("format", "vime_android_settings_backup_v1").put("glideTyping", true)
        assertTrue(runCatching { decode(json.put("chineseTimeFormat", "invalid")) }.isFailure)
        json.remove("chineseTimeFormat")
        assertTrue(runCatching { decode(json.put("engine", JSONObject().put("vime.koreanEnglish", "false"))) }.isFailure)
        json.remove("engine")
        assertTrue(runCatching { decode(json.put("customSwipeSymbols", JSONObject().put("q", "long text"))) }.isFailure)
    }

    @Test fun replacementPreservesLeftAndRightContext() {
        val anchor = TypingContext("I dont", "stop")
        assertEquals(TypingContext("I don't ", "stop"), anchor.replacing("dont", "don't "))
        assertNull(anchor.replacing("don", "don't "))
        assertNull(anchor.replacing("", "anything"))
    }
}
