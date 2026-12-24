package com.voltline.vime

import com.voltline.vime.app.AppLocale
import com.voltline.vime.app.WhatsNew
import com.voltline.vime.app.translate
import org.junit.Assert.*
import org.junit.Test

class WhatsNewTest {
    @Test fun theNotesShowOnceAfterAnUpdateAndNeverToNewUsers() {
        assertTrue(WhatsNew.shows(seen = 0, newInstall = false))
        assertTrue(WhatsNew.shows(seen = WhatsNew.EDITION - 1, newInstall = false))
        assertFalse(WhatsNew.shows(seen = WhatsNew.EDITION, newInstall = false))
        assertFalse(WhatsNew.shows(seen = 0, newInstall = true))
    }

    @Test fun theNotesAreInEveryLanguage() {
        val texts = WhatsNew.items.flatMap { listOf(it.title, it.detail) } + listOfNotNull(WhatsNew.policyNote) +
            listOf("更新内容", "前往设置", "查看隐私政策", "继续使用")
        for (locale in AppLocale.entries - AppLocale.System - AppLocale.ZhHans) for (text in texts)
            assertNotEquals("$locale $text", text, translate(text, locale))
    }
}
