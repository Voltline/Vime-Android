package com.voltline.vime.app

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.engine.EngineData
import com.voltline.vime.engine.NativeEngine
import com.voltline.vime.ime.KeyboardPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.concurrent.thread

private data class ChineseDictEntry(val id: String, val pinyin: String, val text: String)
private data class JapaneseDictEntry(val id: String, val reading: String, val surface: String, val kind: String = "word")

private sealed class EditingDictEntry {
    data class Chinese(val entry: ChineseDictEntry, val isNew: Boolean) : EditingDictEntry()
    data class Japanese(val entry: JapaneseDictEntry, val isNew: Boolean) : EditingDictEntry()
}

private data class DictImportResult(val added: Int, val skipped: Int, val name: String = "")

/** Main-thread bridge to iOS ChineseUserDictionaryStore / JapaneseUserDictionaryStore inside NativeEngine. */
private object EngineUserDictionaries {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var started = false
    @Volatile private var migrated = false

    fun ensureStarted(context: Context, onReady: (String?) -> Unit) {
        if (started) {
            mainHandler.post {
                migrateLegacyIfNeeded(context)
                onReady(null)
            }
            return
        }
        val appContext = context.applicationContext
        thread(name = "vime-dict-engine-init") {
            val resources = runCatching { EngineData.install(appContext) }.getOrNull()
            mainHandler.post {
                if (resources == null) {
                    onReady("Engine resources unavailable")
                    return@post
                }
                val ok = runCatching {
                    NativeEngine.start(
                        File(appContext.filesDir, "vime").path,
                        resources.path,
                        File(appContext.cacheDir, "vime").path,
                    )
                }.getOrDefault(false)
                if (ok) {
                    started = true
                    migrateLegacyIfNeeded(appContext)
                    onReady(null)
                } else {
                    onReady("Failed to start engine")
                }
            }
        }
    }

    private fun call(request: JSONObject): JSONObject {
        val raw = NativeEngine.call("dictionary", 0, request.toString())
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("error", "Invalid engine response") }
    }

    fun listChinese(): Result<List<ChineseDictEntry>> {
        val resp = call(JSONObject().put("op", "list").put("lang", "zh"))
        if (resp.has("error")) return Result.failure(IllegalStateException(resp.optString("error")))
        val arr = resp.optJSONArray("entries") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").ifBlank { UUID.randomUUID().toString().uppercase() }
            val pinyin = o.optString("pinyin")
            val text = o.optString("text")
            if (text.isEmpty() && pinyin.isEmpty()) null else ChineseDictEntry(id, pinyin, text)
        }
        return Result.success(list)
    }

    fun saveChinese(entries: List<ChineseDictEntry>): Result<Unit> {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(JSONObject().put("id", e.id).put("pinyin", e.pinyin).put("text", e.text))
        }
        val archive = JSONObject().put("version", 1).put("entries", arr).toString()
        val resp = call(JSONObject().put("op", "save").put("lang", "zh").put("archive", archive))
        return if (resp.has("error")) Result.failure(IllegalStateException(resp.optString("error"))) else Result.success(Unit)
    }

    fun listJapanese(): Result<List<JapaneseDictEntry>> {
        val resp = call(JSONObject().put("op", "list").put("lang", "ja"))
        if (resp.has("error")) return Result.failure(IllegalStateException(resp.optString("error")))
        val arr = resp.optJSONArray("entries") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").ifBlank { UUID.randomUUID().toString().uppercase() }
            val reading = o.optString("reading")
            val surface = o.optString("surface")
            val kind = o.optString("kind", "word").let { if (it == "shortcut") "shortcut" else "word" }
            if (surface.isEmpty() && reading.isEmpty()) null else JapaneseDictEntry(id, reading, surface, kind)
        }
        return Result.success(list)
    }

    fun saveJapanese(entries: List<JapaneseDictEntry>): Result<Unit> {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(JSONObject().put("id", e.id).put("reading", e.reading).put("surface", e.surface).put("kind", e.kind))
        }
        val archive = JSONObject().put("version", 1).put("entries", arr).toString()
        val resp = call(JSONObject().put("op", "save").put("lang", "ja").put("archive", archive))
        return if (resp.has("error")) Result.failure(IllegalStateException(resp.optString("error"))) else Result.success(Unit)
    }

    fun importFile(lang: String, path: String): Result<DictImportResult> {
        val resp = call(JSONObject().put("op", "import").put("lang", lang).put("path", path))
        if (resp.has("error")) return Result.failure(IllegalStateException(resp.optString("error")))
        return Result.success(DictImportResult(resp.optInt("added", 0), resp.optInt("skipped", 0)))
    }

    fun importScel(path: String): Result<DictImportResult> {
        val resp = call(JSONObject().put("op", "importScel").put("lang", "zh").put("path", path))
        if (resp.has("error")) return Result.failure(IllegalStateException(resp.optString("error")))
        return Result.success(
            DictImportResult(
                added = resp.optInt("added", 0),
                skipped = resp.optInt("skipped", 0),
                name = resp.optString("name", ""),
            )
        )
    }

    fun exportFile(lang: String, path: String, format: String): Result<Unit> {
        val resp = call(JSONObject().put("op", "export").put("lang", lang).put("path", path).put("format", format))
        return if (resp.has("error")) Result.failure(IllegalStateException(resp.optString("error"))) else Result.success(Unit)
    }

    /** One-time migration from legacy filesDir/user_dictionary.json into iOS engine stores. */
    private fun migrateLegacyIfNeeded(context: Context) {
        if (migrated) return
        migrated = true
        val legacyFile = File(context.filesDir, "user_dictionary.json")
        if (legacyFile.isFile) {
            runCatching {
                val arr = JSONArray(legacyFile.readText())
                val legacyZh = mutableListOf<Pair<String, String>>()
                val legacyJa = mutableListOf<Pair<String, String>>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val w = o.optString("word").trim()
                    val r = o.optString("reading").trim()
                    if (w.isEmpty() || r.isEmpty()) continue
                    if (o.optString("lang", "zh") == "ja") legacyJa += w to r else legacyZh += w to r
                }
                if (legacyZh.isNotEmpty()) {
                    val current = listChinese().getOrDefault(emptyList()).toMutableList()
                    val existing = current.map { it.text to it.pinyin }.toMutableSet()
                    var changed = false
                    for ((w, r) in legacyZh) {
                        if (existing.add(w to r)) {
                            current += ChineseDictEntry(UUID.randomUUID().toString().uppercase(), r, w)
                            changed = true
                        }
                    }
                    if (changed) saveChinese(current)
                }
                if (legacyJa.isNotEmpty()) {
                    val current = listJapanese().getOrDefault(emptyList()).toMutableList()
                    val existing = current.map { it.surface to it.reading }.toMutableSet()
                    var changed = false
                    for ((w, r) in legacyJa) {
                        if (existing.add(w to r)) {
                            current += JapaneseDictEntry(UUID.randomUUID().toString().uppercase(), r, w, "word")
                            changed = true
                        }
                    }
                    if (changed) saveJapanese(current)
                }
                legacyFile.renameTo(File(context.filesDir, "user_dictionary.migrated.json"))
            }
        }
        val legacyPending = File(context.filesDir, "vime/container/Vime/RimePending/00_user_dictionary.txt")
        if (legacyPending.exists()) runCatching { legacyPending.delete() }
    }
}

/** 4.6 User dictionary management backed by iOS ChineseUserDictionaryStore / JapaneseUserDictionaryStore. */
@Composable
fun UserDictionaryPage(colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    var langTab by remember { mutableIntStateOf(0) } // 0 zh, 1 ja
    var ready by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var zhEntries by remember { mutableStateOf<List<ChineseDictEntry>>(emptyList()) }
    var jaEntries by remember { mutableStateOf<List<JapaneseDictEntry>>(emptyList()) }
    var editing by remember { mutableStateOf<EditingDictEntry?>(null) }
    var exportMenuExpanded by remember { mutableStateOf(false) }
    var pendingExportFormat by remember { mutableStateOf("json") }
    var importingScel by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var importSummary by remember { mutableStateOf<String?>(null) }

    fun reloadCurrent() {
        if (!ready) return
        if (langTab == 0) {
            EngineUserDictionaries.listChinese()
                .onSuccess { zhEntries = it }
                .onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
        } else {
            EngineUserDictionaries.listJapanese()
                .onSuccess { jaEntries = it }
                .onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
        }
    }

    LaunchedEffect(Unit) {
        EngineUserDictionaries.ensureStarted(context) { err ->
            if (err != null) {
                errorMessage = err
            } else {
                ready = true
                EngineUserDictionaries.listChinese().onSuccess { zhEntries = it }.onFailure { errorMessage = it.message }
                EngineUserDictionaries.listJapanese().onSuccess { jaEntries = it }.onFailure { errorMessage = it.message }
            }
        }
    }

    LaunchedEffect(langTab, ready) {
        exportMenuExpanded = false
        if (ready) reloadCurrent()
    }

    val importDictLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null || !ready) return@rememberLauncherForActivityResult
        val lang = if (langTab == 0) "zh" else "ja"
        val temp = File(context.cacheDir, "vime_dict_import_${System.currentTimeMillis()}.tmp")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read selected file")
        }
        copied.onFailure {
            temp.delete()
            errorMessage = it.message ?: translate("词典操作失败", locale)
            return@rememberLauncherForActivityResult
        }
        EngineUserDictionaries.importFile(lang, temp.absolutePath)
            .onSuccess { res ->
                reloadCurrent()
                importSummary = if (res.skipped == 0) {
                    translate("已添加 %d 条。", locale).replace("%d", res.added.toString())
                } else {
                    translate("已添加 %1\$d 条，跳过 %2\$d 条无法使用的词条。", locale)
                        .replace("%1\$d", res.added.toString())
                        .replace("%2\$d", res.skipped.toString())
                }
            }
            .onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
        temp.delete()
    }

    val importScelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null || !ready) return@rememberLauncherForActivityResult
        val temp = File(context.cacheDir, "vime_scel_import_${System.currentTimeMillis()}.scel")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Cannot read selected file")
        }
        copied.onFailure {
            temp.delete()
            errorMessage = it.message ?: translate("词典操作失败", locale)
            return@rememberLauncherForActivityResult
        }
        importingScel = true
        EngineUserDictionaries.importScel(temp.absolutePath)
            .onSuccess { res ->
                val name = res.name.ifBlank { translate("细胞词库", locale) }
                importSummary = if (res.skipped == 0) {
                    translate("已从“%1\$s”导入 %2\$d 个词，下次打开键盘时生效。", locale)
                        .replace("%1\$s", name)
                        .replace("%2\$d", res.added.toString())
                } else {
                    translate("已从“%1\$s”导入 %2\$d 个词，跳过 %3\$d 个无法使用的词。下次打开键盘时生效。", locale)
                        .replace("%1\$s", name)
                        .replace("%2\$d", res.added.toString())
                        .replace("%3\$d", res.skipped.toString())
                }
            }
            .onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
        importingScel = false
        temp.delete()
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null || !ready) return@rememberLauncherForActivityResult
        val lang = if (langTab == 0) "zh" else "ja"
        val temp = File(context.cacheDir, "vime_dict_export_${System.currentTimeMillis()}.json")
        EngineUserDictionaries.exportFile(lang, temp.absolutePath, "json")
            .onSuccess {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        temp.inputStream().use { input -> input.copyTo(output) }
                    } ?: error("Cannot write destination file")
                }.onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
            }
            .onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
        temp.delete()
    }

    val exportTextLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri == null || !ready) return@rememberLauncherForActivityResult
        val lang = if (langTab == 0) "zh" else "ja"
        val format = pendingExportFormat
        val temp = File(context.cacheDir, "vime_dict_export_${System.currentTimeMillis()}.txt")
        EngineUserDictionaries.exportFile(lang, temp.absolutePath, format)
            .onSuccess {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        temp.inputStream().use { input -> input.copyTo(output) }
                    } ?: error("Cannot write destination file")
                }.onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
            }
            .onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
        temp.delete()
    }

    Spacer(Modifier.height(8.dp))
    Segmented(listOf("中文词典", "日语词典"), langTab, colors, Modifier.fillMaxWidth()) { langTab = it }

    // Search bar
    Spacer(Modifier.height(10.dp))
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (search.isEmpty()) {
                    Text(
                        tr(if (langTab == 0) "搜索词语或拼音" else "搜索词语或读音"),
                        color = colors.secondary.copy(alpha = 0.6f),
                        fontSize = 16.sp,
                    )
                }
                BasicTextField(
                    search,
                    { search = it },
                    Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = colors.text, fontSize = 16.sp),
                    cursorBrush = SolidColor(colors.tint),
                    singleLine = true,
                )
            }
            if (search.isNotEmpty()) {
                Text(tr("清空"), color = colors.secondary, fontSize = 14.sp, modifier = Modifier.clickable { search = "" }.padding(4.dp))
            }
        }
    }

    // Actions above the list (aligned with iOS ChineseUserDictionaryList / JapaneseUserDictionaryList)
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        SettingRow(
            "添加词条",
            colors,
            onClick = if (ready) ({
                editing = if (langTab == 0) {
                    EditingDictEntry.Chinese(ChineseDictEntry(UUID.randomUUID().toString().uppercase(), "", ""), isNew = true)
                } else {
                    EditingDictEntry.Japanese(JapaneseDictEntry(UUID.randomUUID().toString().uppercase(), "", "", "word"), isNew = true)
                }
            }) else null,
        ) {
            Text(tr("添加"), color = if (ready) colors.tint else colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        RowDivider(colors)
        SettingRow(
            "导入词典",
            colors,
            onClick = if (ready) ({
                importDictLauncher.launch(arrayOf("application/json", "text/plain", "text/tab-separated-values", "*/*"))
            }) else null,
        ) {
            Text(tr("导入"), color = if (ready) colors.tint else colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        if (langTab == 0) {
            RowDivider(colors)
            SettingRow(
                "导入细胞词库（.scel）",
                colors,
                subtitle = if (importingScel) "正在导入" else null,
                onClick = if (ready && !importingScel) ({ importScelLauncher.launch(arrayOf("*/*")) }) else null,
            ) {
                Text(tr("导入"), color = if (ready && !importingScel) colors.tint else colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        RowDivider(colors)
        SettingRow("导出词典", colors, onClick = if (ready) ({ exportMenuExpanded = !exportMenuExpanded }) else null) {
            Text(tr("导出"), color = if (ready) colors.tint else colors.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        if (exportMenuExpanded) {
            RowDivider(colors)
            SettingRow("导出为 Vime JSON", colors, onClick = {
                exportMenuExpanded = false
                exportJsonLauncher.launch(if (langTab == 0) "VimeChineseDictionary.json" else "VimeUserDictionary.json")
            })
            RowDivider(colors)
            if (langTab == 0) {
                SettingRow("导出为文本（词语 + Tab + 拼音）", colors, onClick = {
                    exportMenuExpanded = false
                    pendingExportFormat = "text"
                    exportTextLauncher.launch("VimeChineseDictionary.txt")
                })
            } else {
                SettingRow("导出为 Google 日本語入力 文本", colors, onClick = {
                    exportMenuExpanded = false
                    pendingExportFormat = "mozc"
                    exportTextLauncher.launch("VimeUserDictionary.txt")
                })
            }
        }
    }
    Footnote(
        if (langTab == 0) {
            "词典只保存在本机。导入会与已有词条合并，可读取 Vime JSON 和每行“词语 + Tab + 拼音”的文本。细胞词库的词语加入“学到的词”，每个文件最多 50,000 个，下次打开键盘时生效。"
        } else {
            "词典只保存在本机。导入会与已有词条合并，可读取 Vime JSON、Google 日本語入力 / Microsoft IME / ATOK 导出的文本和 macOS 用户词典。"
        },
        colors,
    )

    // Entries list
    val query = search.trim()
    if (langTab == 0) {
        val letters = query.lowercase().filter { it in 'a'..'z' }
        val visible = zhEntries.filter {
            query.isEmpty() || it.text.contains(query, ignoreCase = true) ||
                (letters.isNotEmpty() && it.pinyin.replace(" ", "").contains(letters, ignoreCase = true))
        }
        SectionTitle("${tr("词条")}（${visible.size}）", colors)
        if (visible.isEmpty()) {
            Group(colors) {
                InfoBlock(
                    if (zhEntries.isEmpty()) "还没有词条" else "没有匹配的词条",
                    colors,
                    if (zhEntries.isEmpty()) "还没有词条。添加词语和拼音后，打拼音时就会出现在候选里。" else "没有匹配的词条",
                )
            }
        } else {
            Group(colors) {
                visible.forEachIndexed { idx, entry ->
                    if (idx > 0) RowDivider(colors)
                    SettingRow(
                        entry.text,
                        colors,
                        entry.pinyin,
                        onClick = { editing = EditingDictEntry.Chinese(entry, isNew = false) },
                    ) {
                        Text(
                            tr("删除"),
                            color = Color(0xFFFF3B30),
                            fontSize = 14.sp,
                            modifier = Modifier.clickable {
                                EngineUserDictionaries.listChinese()
                                    .mapCatching { current ->
                                        val next = current.filterNot { it.id == entry.id }
                                        EngineUserDictionaries.saveChinese(next).getOrThrow()
                                        next
                                    }
                                    .onSuccess { zhEntries = it }
                                    .onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
                            }.padding(4.dp),
                        )
                    }
                }
            }
        }
        Footnote(
            "整段拼音与词条的完整拼音，或两个以上音节的首字母一致时，词条排在候选第一位，例如 weimai 或 wm。重新打开键盘或继续输入即可读取更新。最多保留 1,024 条。",
            colors,
        )
    } else {
        val visible = jaEntries.filter {
            query.isEmpty() || it.surface.contains(query, ignoreCase = true) || it.reading.contains(query, ignoreCase = true)
        }
        SectionTitle("${tr("词条")}（${visible.size}）", colors)
        if (visible.isEmpty()) {
            Group(colors) {
                InfoBlock(
                    if (jaEntries.isEmpty()) "还没有词条" else "没有匹配的词条",
                    colors,
                    if (jaEntries.isEmpty()) "还没有词条。添加词语和读音后，转换时就会出现在候选里。" else "没有匹配的词条",
                )
            }
        } else {
            Group(colors) {
                visible.forEachIndexed { idx, entry ->
                    if (idx > 0) RowDivider(colors)
                    val kindLabel = if (entry.kind == "shortcut") tr("短语快捷输入") else tr("词语")
                    SettingRow(
                        entry.surface,
                        colors,
                        "${entry.reading} · $kindLabel",
                        onClick = { editing = EditingDictEntry.Japanese(entry, isNew = false) },
                    ) {
                        Text(
                            tr("删除"),
                            color = Color(0xFFFF3B30),
                            fontSize = 14.sp,
                            modifier = Modifier.clickable {
                                EngineUserDictionaries.listJapanese()
                                    .mapCatching { current ->
                                        val next = current.filterNot { it.id == entry.id }
                                        EngineUserDictionaries.saveJapanese(next).getOrThrow()
                                        next
                                    }
                                    .onSuccess { jaEntries = it }
                                    .onFailure { errorMessage = it.message ?: translate("词典操作失败", locale) }
                            }.padding(4.dp),
                        )
                    }
                }
            }
        }
        Footnote(
            "词语可参与分段转换和预测；短语仅在完整读音匹配时出现。读音支持假名或完整罗马字。重新打开键盘或继续输入即可读取更新。最多保留 1,024 条。",
            colors,
        )
    }

    // Add / Edit dialog
    editing?.let { active ->
        DictEntryEditorDialog(
            editing = active,
            colors = colors,
            onDismiss = { editing = null },
            onSaveChinese = { updated ->
                val res = EngineUserDictionaries.listChinese().mapCatching { current ->
                    val next = current.toMutableList()
                    val idx = next.indexOfFirst { it.id == updated.id }
                    if (idx >= 0) next[idx] = updated else next.add(updated)
                    EngineUserDictionaries.saveChinese(next).getOrThrow()
                    EngineUserDictionaries.listChinese().getOrThrow()
                }
                res.onSuccess {
                    zhEntries = it
                    editing = null
                }.exceptionOrNull()?.message
            },
            onSaveJapanese = { updated ->
                val res = EngineUserDictionaries.listJapanese().mapCatching { current ->
                    val next = current.toMutableList()
                    val idx = next.indexOfFirst { it.id == updated.id }
                    if (idx >= 0) next[idx] = updated else next.add(updated)
                    EngineUserDictionaries.saveJapanese(next).getOrThrow()
                    EngineUserDictionaries.listJapanese().getOrThrow()
                }
                res.onSuccess {
                    jaEntries = it
                    editing = null
                }.exceptionOrNull()?.message
            },
        )
    }

    // Error alert
    errorMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text(tr("词典操作失败")) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text(tr("好")) } },
        )
    }

    // Import summary alert
    importSummary?.let { msg ->
        AlertDialog(
            onDismissRequest = { importSummary = null },
            title = { Text(tr("导入完成")) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { importSummary = null }) { Text(tr("好")) } },
        )
    }
}

@Composable
private fun DictEntryEditorDialog(
    editing: EditingDictEntry,
    colors: AppColors,
    onDismiss: () -> Unit,
    onSaveChinese: (ChineseDictEntry) -> String?,
    onSaveJapanese: (JapaneseDictEntry) -> String?,
) {
    var field1 by remember(editing) {
        mutableStateOf(
            when (editing) {
                is EditingDictEntry.Chinese -> editing.entry.pinyin
                is EditingDictEntry.Japanese -> editing.entry.reading
            }
        )
    }
    var field2 by remember(editing) {
        mutableStateOf(
            when (editing) {
                is EditingDictEntry.Chinese -> editing.entry.text
                is EditingDictEntry.Japanese -> editing.entry.surface
            }
        )
    }
    var kind by remember(editing) {
        mutableStateOf(
            when (editing) {
                is EditingDictEntry.Chinese -> "word"
                is EditingDictEntry.Japanese -> editing.entry.kind
            }
        )
    }
    var inlineError by remember(editing) { mutableStateOf<String?>(null) }

    val isChinese = editing is EditingDictEntry.Chinese

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("词条")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.fill).padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (field1.isEmpty()) {
                        Text(
                            tr(if (isChinese) "拼音，例如 wei mai / weimai" else "读音，例如 とうきょう / toukyou"),
                            color = colors.secondary.copy(alpha = 0.7f),
                            fontSize = 15.sp,
                        )
                    }
                    BasicTextField(
                        field1,
                        { field1 = it; inlineError = null },
                        Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = colors.text, fontSize = 16.sp),
                        cursorBrush = SolidColor(colors.tint),
                        singleLine = true,
                    )
                }
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.fill).padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (field2.isEmpty()) {
                        Text(tr("词语或短语"), color = colors.secondary.copy(alpha = 0.7f), fontSize = 15.sp)
                    }
                    BasicTextField(
                        field2,
                        { field2 = it; inlineError = null },
                        Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = colors.text, fontSize = 16.sp),
                        cursorBrush = SolidColor(colors.tint),
                        singleLine = true,
                    )
                }
                if (!isChinese) {
                    Segmented(
                        options = listOf("词语", "短语快捷输入"),
                        selected = if (kind == "shortcut") 1 else 0,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                    ) { kind = if (it == 1) "shortcut" else "word" }
                }
                inlineError?.let {
                    Text(it, color = Color(0xFFFF3B30), fontSize = 13.sp)
                }
                Text(
                    tr(
                        if (isChinese) "短语里可以写 {date} 或 {time}，候选中会换成当天的日期和当前时间；也可以指定格式，例如 {date:M月d日 EEEE}。"
                        else "短语里可以写 {date} 或 {time}，候选中会换成当天的日期和当前时间；也可以指定格式，例如 {date:M/d(E)}。"
                    ),
                    color = colors.secondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("取消")) }
        },
        confirmButton = {
            TextButton(onClick = {
                val err = when (editing) {
                    is EditingDictEntry.Chinese -> onSaveChinese(editing.entry.copy(pinyin = field1.trim(), text = field2.trim()))
                    is EditingDictEntry.Japanese -> onSaveJapanese(editing.entry.copy(reading = field1.trim(), surface = field2.trim(), kind = kind))
                }
                if (err != null) inlineError = err
            }) {
                Text(tr("保存"))
            }
        },
    )
}

/** 4.7 Learned words viewer & deletion page. */
@Composable
fun LearnedWordsPage(colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    var query by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf(readLearnedEntries(context)) }
    var status by remember { mutableStateOf<String?>(null) }

    SectionTitle("搜索学习记录", colors)
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text(tr("按词语或拼音筛选"), color = colors.secondary.copy(alpha = 0.6f), fontSize = 16.sp)
                BasicTextField(query, { query = it }, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = colors.text, fontSize = 16.sp), cursorBrush = SolidColor(colors.tint), singleLine = true)
            }
            if (query.isNotEmpty()) {
                Text(tr("清空"), color = colors.secondary, fontSize = 14.sp, modifier = Modifier.clickable { query = "" }.padding(4.dp))
            }
        }
    }

    val filtered = remember(entries, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) entries else entries.filter { it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
    }

    SectionTitle(trFmt("已记录词条（%d）", filtered.size), colors)
    if (filtered.isEmpty()) {
        Group(colors) {
            InfoBlock("暂无可显示的学习记录", colors, "在键盘中长按任意候选词也可直接删除单条学习记录。")
        }
    } else {
        Group(colors) {
            filtered.take(100).forEachIndexed { idx, (w, r) ->
                if (idx > 0) RowDivider(colors)
                SettingRow(w, colors, r) {
                    Text(tr("忘记"), color = Color(0xFFFF3B30), fontSize = 14.sp, modifier = Modifier.clickable {
                        removeLearnedEntry(context, w, r)
                        entries = entries.filterNot { it.first == w && it.second == r }
                        status = translateFmt("已标记忘记「%s」", locale, w)
                    }.padding(4.dp))
                }
            }
        }
    }
    status?.let { Footnote(it, colors) }
    LearningDataSection(colors)
}

private fun readLearnedEntries(context: Context): List<Pair<String, String>> {
    val result = mutableListOf<Pair<String, String>>()
    val pendingDir = File(context.filesDir, "vime/container/Vime/RimePending")
    if (pendingDir.isDirectory) {
        pendingDir.listFiles()?.filter { it.isFile && it.name.endsWith(".txt") }?.forEach { f ->
            runCatching {
                f.readLines().forEach { line ->
                    val parts = line.trim().split('\t')
                    if (parts.size >= 2 && !parts[0].startsWith("#")) result += parts[0] to parts[1]
                }
            }
        }
    }
    return result.distinct()
}

private fun removeLearnedEntry(context: Context, word: String, reading: String) {
    runCatching {
        val dir = File(context.filesDir, "vime/container/Vime/RimePending").apply { mkdirs() }
        val file = File(dir, "99_forget_words.txt")
        file.appendText("$word\t$reading\t0\n")
    }
}

/** 4.12 Five app interface languages selector page. */
@Composable
fun AppLanguagePage(prefs: KeyboardPrefs, colors: AppColors) {
    SectionTitle("应用界面语言", colors)
    Group(colors) {
        AppLocale.entries.forEachIndexed { idx, locale ->
            if (idx > 0) RowDivider(colors)
            val chosen = prefs.appLanguage == locale.code
            SettingRow(locale.label, colors, onClick = { prefs.appLanguage = locale.code }) {
                if (chosen) Text("✓", color = Color(0xFF34C759), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    Footnote("支持简体中文、繁體中文、日本語、English 与 한국어 五种界面语言。", colors)
}
