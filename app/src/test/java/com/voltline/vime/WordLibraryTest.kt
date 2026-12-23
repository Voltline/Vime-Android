package com.voltline.vime

import com.voltline.vime.app.*
import com.voltline.vime.engine.InputLanguage.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WordLibraryTest {
    @Test fun aLanguageShowsWhileItIsOnOrHoldsWords() {
        assertEquals(listOf(Japanese, Chinese), libraryPages(listOf(Chinese, Japanese), emptyList()))
        assertEquals(listOf(Chinese, Korean), libraryPages(listOf(Chinese), listOf(Korean)))
        assertEquals(listOf(Japanese), libraryPages(emptyList(), emptyList()))
    }

    @Test fun onlyVimeJsonGoesToTheAddedWords() {
        assertTrue(isVimeDictionary("\uFEFF \n{\"version\":1}".toByteArray()))
        assertFalse(isVimeDictionary("你好\tni hao\t1\n".toByteArray()))
        assertFalse(isVimeDictionary(byteArrayOf(0x40, 0x15, 0, 0)))
        assertFalse(isVimeDictionary(ByteArray(0)))
    }

    @Test fun searchReadsPinyinWithoutSpacesAndEitherKana() {
        assertTrue(matchesPinyin("你好", "ni hao", "NiHao"))
        assertTrue(matchesPinyin("你好", "ni hao", " 好 "))
        assertFalse(matchesPinyin("你好", "ni hao", "再见"))
        assertEquals("とうきょうヷー", hiragana("トウキョウヷー"))
    }

    @Test fun theStatusCardAddsBothCountsOrNeither() {
        assertEquals(5, addedAndImported(JSONObject().put("dictionary", 2).put("imported", 3)))
        assertNull(addedAndImported(JSONObject().put("dictionary", 2)))
    }

    @Test fun anImportNamesACellDictionary() {
        fun summary(name: String, skipped: Int, locale: AppLocale) = importSummary(LearningResult(emptyList(), 7, skipped, name), locale)
        assertEquals("已导入 7 个词，下次打开键盘时生效。", summary("", 0, AppLocale.ZhHans))
        assertEquals("已从“诗词”导入 7 个词，跳过 2 个无法使用的词。下次打开键盘时生效。", summary("诗词", 2, AppLocale.ZhHans))
        for (locale in AppLocale.entries) for (name in listOf("", "诗词")) for (skipped in listOf(0, 2)) {
            val text = summary(name, skipped, locale)
            assertTrue(text, "7" in text && name in text && (skipped == 0 || "2" in text) && '%' !in text)
        }
    }

    @Test fun thePageIsTranslated() {
        val source = listOf("app/src/main/java", "src/main/java").map { java.io.File(it, "com/voltline/vime/app/WordLibraryPage.kt") }.first { it.exists() }.readText()
        val keys = Regex("\"([^\"\\n]*[\\u4e00-\\u9fff][^\"\\n]*)\"").findAll(source).map { it.groupValues[1].replace("\\$", "$") }.toSet()
        assertTrue(keys.size > 40)
        for (key in keys) for (locale in listOf(AppLocale.Japanese, AppLocale.English, AppLocale.Korean))
            assertNotEquals("$key $locale", key, translate(key, locale))
    }
}
