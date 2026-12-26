package com.voltline.vime.backup

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** All operations are serialized by LocalBackups. Only the process startup path
 * moves live files. Keep the archive and pre-restore snapshot until it finishes. */
internal class SnapshotStore(
    private val files: File,
    private val prefs: File,
    private val move: (File, File) -> Boolean = File::renameTo,
) {
    companion object {
        const val KEEP = 7
        private const val LIMIT = 64L * 1024 * 1024
        private const val BEFORE = "-before-restore"
        private val skipped = setOf("engine", "backups", "diagnostics", "native-engine-failed")
    }

    val folder = File(files, "backups")
    private val stage = File(folder, ".restore")
    private val pending = File(folder, ".restore-pending")
    private val old = File(folder, ".replaced")
    private val installing = File(old, ".installing")

    fun list() = folder.listFiles { f -> f.isFile && f.name.startsWith("Vime-") && f.name.endsWith(".zip") }
        .orEmpty().sortedByDescending { it.lastModified() }

    fun beforeRestore(file: File) = file.name.contains(BEFORE)

    private fun File.children(): List<File> = if (!exists()) emptyList() else checkNotNull(listFiles()).toList()

    // Fonts have a separate import allowance (10 files of up to 64 MiB).
    private class Budget {
        var remaining = LIMIT
        var fonts = 0
        var entries = 0
        fun charge(name: String, size: Long) {
            check(size >= 0)
            entries++
            if (name.startsWith("files/custom_fonts/")) {
                check(++fonts <= 10 && size <= LIMIT)
            } else {
                check(size <= remaining)
                remaining -= size
            }
        }
    }

    fun snapshot(protect: File? = null): File? {
        if (pending.exists()) return null
        folder.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val stem = "Vime-" + stamp + if (protect != null) BEFORE else ""
        var target = File(folder, "$stem.zip")
        var suffix = 0
        while (target.exists()) target = File(folder, "$stem-${++suffix}.zip")
        val part = File(folder, target.name + ".part")
        val ok = runCatching {
            val budget = Budget()
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                fun add(file: File, name: String) {
                    val length = file.length()
                    budget.charge(name, length)
                    zip.putNextEntry(ZipEntry(name).apply { time = file.lastModified() })
                    check(file.inputStream().use { it.copyTo(zip) } == length)
                    zip.closeEntry()
                }
                files.children().filter { it.name !in skipped }.forEach { top ->
                    top.walkTopDown().onFail { _, error -> throw error }.onEnter {
                        !(it.name == "build" && it.parentFile?.name?.startsWith("Rime") == true) &&
                            !(it.name == "Testing" && it.parentFile?.name == "Vime")
                    }.filter { it.isFile }.forEach {
                        if (top.name != "custom_fonts" || !it.name.endsWith(".tmp")) {
                            add(it, "files/" + it.relativeTo(files).invariantSeparatorsPath)
                        }
                    }
                }
                // Android also chooses the previous committed XML if a write left a .bak.
                prefs.children().filter { it.isFile && (it.name.endsWith(".xml") || it.name.endsWith(".xml.bak")) }
                    .groupBy { it.name.removeSuffix(".bak") }.forEach { (name, copies) ->
                        add(copies.firstOrNull { it.name.endsWith(".bak") } ?: copies.single(), "shared_prefs/$name")
                    }
                check(budget.entries > 0)
            }
            check(part.renameTo(target))
        }.isSuccess
        if (!ok) { part.delete(); return null }
        val reserved = if (protect == null) 1 else 2
        list().filter { it != target && it != protect }.drop(KEEP - reserved)
            .forEach { it.delete() }
        return target
    }

    fun prepareRestore(source: File): Boolean {
        if (pending.exists() || source !in list()) return false
        return runCatching {
            check(stage.deleteRecursively() && old.deleteRecursively())
            check(stage.mkdirs())
            val budget = Budget()
            // Require the central directory too. A truncated archive can still
            // yield valid leading entries to ZipInputStream.
            ZipFile(source).use { zip ->
                for (entry in zip.entries()) {
                    if (entry.isDirectory) continue
                    val parts = entry.name.split('/')
                    require(parts.size >= 2 && parts.none { it.isEmpty() || it == "." || it == ".." })
                    require((parts[0] == "files" && parts[1] !in skipped) ||
                        (parts[0] == "shared_prefs" && parts.size == 2 && parts[1].endsWith(".xml")))
                    budget.charge(entry.name, entry.size)
                    val out = File(stage, entry.name)
                    out.parentFile?.mkdirs()
                    check(out.createNewFile())
                    val crc = CRC32()
                    var size = 0L
                    zip.getInputStream(entry).use { input ->
                        out.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                size += n
                                check(size <= entry.size)
                                crc.update(buffer, 0, n)
                                output.write(buffer, 0, n)
                            }
                        }
                    }
                    check(size == entry.size && crc.value == entry.crc)
                }
                check(budget.entries > 0)
            }
            checkNotNull(snapshot(protect = source))
            check(pending.createNewFile())
        }.onFailure { stage.deleteRecursively() }.isSuccess
    }

    private fun relocate(file: File, directory: File) {
        val destination = File(directory, file.name)
        check(!destination.exists() && move(file, destination))
    }

    private fun managed(live: File) = live.children().filter {
        if (live == files) it.name !in skipped else it.name.endsWith(".xml") || it.name.endsWith(".xml.bak")
    }

    fun applyPendingRestore() {
        if (!pending.exists()) return
        check(stage.isDirectory)
        val groups = listOf("files" to files, "shared_prefs" to prefs)
            .filter { File(stage, it.first).isDirectory }
        check(groups.isNotEmpty())
        try {
            if (!installing.exists()) {
                for ((name, live) in groups) {
                    val aside = File(old, name)
                    check(aside.mkdirs() || aside.isDirectory)
                    managed(live).forEach { relocate(it, aside) }
                }
                // A restart in the second phase must leave already installed files in place.
                check(installing.createNewFile())
            }
            for ((name, live) in groups) {
                check(live.mkdirs() || live.isDirectory)
                File(stage, name).children().forEach { relocate(it, live) }
            }
            check(pending.delete())
        } catch (failure: Exception) {
            // A refused move must not leave an empty store for the running keyboard.
            // After rollback require a fresh user request. Replaying an old request
            // at the next launch could replace typing done after today's failure.
            if (installing.exists()) {
                for ((name, live) in groups) {
                    managed(live).forEach { relocate(it, File(stage, name)) }
                }
                check(installing.delete())
            }
            for ((name, live) in groups) {
                File(old, name).children().forEach { relocate(it, live) }
            }
            check(pending.delete())
            stage.deleteRecursively()
            old.deleteRecursively()
            throw failure
        }
        stage.deleteRecursively()
        old.deleteRecursively()
    }
}
