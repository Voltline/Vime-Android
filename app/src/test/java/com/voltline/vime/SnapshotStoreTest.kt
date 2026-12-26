package com.voltline.vime

import com.voltline.vime.backup.SnapshotStore
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SnapshotStoreTest {
    @get:Rule val root = TemporaryFolder()
    private val files by lazy { root.newFolder("files") }
    private val prefs by lazy { root.newFolder("shared_prefs") }
    private val store by lazy { SnapshotStore(files, prefs) }

    @Test fun oldestOfSevenRemainsRestorable() {
        val word = File(files, "words")
        val days = (1..7).map { i ->
            word.writeText("day$i")
            checkNotNull(store.snapshot()).also { check(it.setLastModified(1000000L * i)) }
        }
        assertEquals(7, days.distinct().size)
        assertTrue(store.prepareRestore(days.first()))
        assertTrue(days.first().exists())
        assertEquals(7, store.list().size)
        assertFalse(store.prepareRestore(days.last()))
        assertNull(store.snapshot())
        store.applyPendingRestore()
        assertEquals("day1", word.readText())
        val rollback = store.list().single(store::beforeRestore)
        assertTrue(store.prepareRestore(rollback))
        store.applyPendingRestore()
        assertEquals("day7", word.readText())
    }

    @Test fun truncatedBackupDoesNotPruneGoodCopiesOrReplaceLiveData() {
        val word = File(files, "words")
        word.writeText("yesterday")
        val archive = checkNotNull(store.snapshot())
        RandomAccessFile(archive, "rw").use { it.setLength(it.length() - 12) }
        word.writeText("today")
        assertFalse(store.prepareRestore(archive))
        store.applyPendingRestore()
        assertEquals("today", word.readText())
        assertEquals(listOf(archive), store.list())
    }

    @Test fun restartAfterEveryMoveCompletesBothGroups() {
        for (stop in 1..6) {
            val live = root.newFolder("files$stop")
            val shared = root.newFolder("prefs$stop")
            val normal = SnapshotStore(live, shared)
            val entries = listOf(File(live, "words"), File(live, "skins"), File(shared, "prefs.xml"))
            entries.forEach { it.writeText("saved") }
            val archive = checkNotNull(normal.snapshot())
            entries.forEach { it.writeText("today") }
            assertTrue(normal.prepareRestore(archive))
            var count = 0
            val interrupted = SnapshotStore(live, shared) { from, to ->
                check(from.renameTo(to))
                if (++count == stop) throw InterruptedError()
                true
            }
            assertThrows(InterruptedError::class.java) { interrupted.applyPendingRestore() }
            normal.applyPendingRestore()
            normal.applyPendingRestore()
            entries.forEach { assertEquals("after move $stop", "saved", it.readText()) }
        }
    }

    private class InterruptedError : Error()

    @Test fun refusedMoveKeepsRecoveryMaterial() {
        val word = File(files, "words").apply { writeText("saved") }
        val source = checkNotNull(store.snapshot())
        word.writeText("today")
        assertTrue(store.prepareRestore(source))
        val failed = SnapshotStore(files, prefs) { _, _ -> false }
        assertThrows(IllegalStateException::class.java) { failed.applyPendingRestore() }
        assertEquals("today", word.readText())
        assertTrue(source.exists())
        assertTrue(store.list().any(store::beforeRestore))
        assertTrue(store.prepareRestore(source))
        store.applyPendingRestore()
        assertEquals("saved", word.readText())
    }

    @Test fun fontsHaveTheirOwnBudgetAndTemporaryFilesAreSkipped() {
        val fonts = File(files, "custom_fonts").apply { mkdir() }
        val large = File(fonts, "sample.ttf")
        RandomAccessFile(large, "rw").use { it.setLength(64L * 1024 * 1024) }
        File(fonts, "font-1.tmp").writeText("unfinished")
        File(files, "words").writeText("tea")
        val snapshot = checkNotNull(store.snapshot())
        ZipFile(snapshot).use {
            assertEquals(2, it.size())
            assertNotNull(it.getEntry("files/words"))
            assertEquals(large.length(), it.getEntry("files/custom_fonts/sample.ttf").size)
        }
    }

    @Test fun prefsBackupCannotUndoRestoreAndExcludedFilesStayInPlace() {
        val xml = File(prefs, "prefs.xml").apply { writeText("saved") }
        val source = checkNotNull(store.snapshot())
        val stale = File(prefs, "prefs.xml.bak").apply { writeText("stale") }
        val asset = File(files, "engine").apply { mkdir() }.resolve("marker").apply { writeText("unchanged") }
        xml.writeText("today")
        assertTrue(store.prepareRestore(source))
        store.applyPendingRestore()
        assertEquals("saved", xml.readText())
        assertFalse(stale.exists())
        assertEquals("unchanged", asset.readText())
    }

    @Test fun ordinaryFailureRestoresLiveFilesBeforeReturning() {
        for (stop in 1..6) {
            val live = root.newFolder("live$stop")
            val shared = root.newFolder("shared$stop")
            val normal = SnapshotStore(live, shared)
            val entries = listOf(File(live, "words"), File(live, "skins"), File(shared, "prefs.xml"))
            entries.forEach { it.writeText("saved") }
            val source = checkNotNull(normal.snapshot())
            entries.forEach { it.writeText("today") }
            assertTrue(normal.prepareRestore(source))
            var count = 0
            val failed = SnapshotStore(live, shared) { from, to -> ++count != stop && from.renameTo(to) }
            assertThrows(IllegalStateException::class.java) { failed.applyPendingRestore() }
            entries.forEach { assertEquals("failure $stop", "today", it.readText()) }
            entries.first().writeText("later")
            normal.applyPendingRestore()
            assertEquals("later", entries.first().readText())
            assertTrue(normal.prepareRestore(source))
            normal.applyPendingRestore()
            entries.forEach { assertEquals("saved", it.readText()) }
        }
    }

    @Test fun emptySnapshotIsNotReportedAsRestorable() {
        assertNull(store.snapshot())
        assertTrue(store.list().isEmpty())
    }
}
