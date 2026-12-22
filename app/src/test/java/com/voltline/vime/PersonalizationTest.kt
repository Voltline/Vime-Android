package com.voltline.vime

import com.voltline.vime.app.AppLocale
import com.voltline.vime.app.statValue
import com.voltline.vime.app.translate
import com.voltline.vime.keyboard.CandidateVisibility
import com.voltline.vime.keyboard.CandidateVisibility.Position
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PersonalizationTest {
    private val still = Position(listOf(0, 1, 2), scrolling = false, item = 0, offset = 0)

    @Test fun onlyItemsWhollyInsideTheStripCount() {
        val items = listOf(Triple(0, -8, 40), Triple(1, 34, 50), Triple(2, 86, 14), Triple(3, 102, 30), Triple(4, 100, 0))
        assertEquals(listOf(1, 2), CandidateVisibility.fullyVisible(items, -4, 100))
    }

    /** What a tap on [picked] reports [after] ms into watching. */
    private fun tapped(after: Long, picked: Int = 1, start: Position = still, change: Pair<Long, Position>? = null): List<Int> = runBlocking {
        val position = mutableStateOf(start)
        val visibility = CandidateVisibility { position.value }
        val job = launch(start = CoroutineStart.UNDISPATCHED) { visibility.watch() }
        if (change != null) {
            delay(change.first)
            position.value = change.second
            Snapshot.sendApplyNotifications()
        }
        delay(after - (change?.first ?: 0))
        visibility.seenWith(picked).also { job.cancel() }
    }

    @Test fun aStripThatHeldStillReportsWhatWasInView() {
        assertEquals(listOf(0, 1, 2), tapped(700))
        assertEquals(emptyList<Int>(), tapped(150))
        assertEquals(emptyList<Int>(), tapped(700, picked = 3))
        assertEquals(emptyList<Int>(), tapped(700, start = still.copy(scrolling = true)))
        assertEquals(emptyList<Int>(), tapped(700, start = still.copy(visible = emptyList())))
    }

    @Test fun anyMovementEndsTheEvidence() {
        val moved = still.copy(offset = 12)
        assertEquals(emptyList<Int>(), tapped(700, change = 200L to moved))
        assertEquals(emptyList<Int>(), tapped(700, change = 600L to moved))
        // A move the flow has not delivered yet is still seen by the tap itself.
        assertEquals(emptyList<Int>(), tapped(601, change = 600L to moved))
    }

    @Test fun statsShowAPartOfItsWholeOnlyWhenThereIsOne() {
        val counts = JSONObject().put("expanded", 10).put("extraOffered", 3)
        assertEquals("3 / 10", statValue(counts, "extraOffered", "expanded"))
        assertEquals("0 / 3", statValue(counts, "extraChosen", "extraOffered"))
        assertEquals("0", statValue(counts, "semanticShown", "semanticPassed"))
        assertEquals("0", statValue(counts, "kept", null))
    }

    @Test fun thePageIsTranslated() {
        val source = listOf("app/src/main/java", "src/main/java").map { java.io.File(it, "com/voltline/vime/app/PersonalizationPage.kt") }.first { it.exists() }.readText()
        val keys = Regex("\"([^\"\\n]*[\\u4e00-\\u9fff][^\"\\n]*)\"").findAll(source).map { it.groupValues[1] }.toSet() + "拼写、纠错和兴趣"
        assertTrue(keys.size > 40)
        for (key in keys) for (locale in listOf(AppLocale.Japanese, AppLocale.English, AppLocale.Korean))
            assertNotEquals("$key $locale", key, translate(key, locale))
    }
}
