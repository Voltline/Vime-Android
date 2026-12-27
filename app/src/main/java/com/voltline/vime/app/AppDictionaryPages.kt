package com.voltline.vime.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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

internal data class ChineseDictEntry(val id: String, val pinyin: String, val text: String)
internal data class JapaneseDictEntry(val id: String, val reading: String, val surface: String, val kind: String = "word")

internal sealed class EditingDictEntry {
    data class Chinese(val entry: ChineseDictEntry, val isNew: Boolean) : EditingDictEntry()
    data class Japanese(val entry: JapaneseDictEntry, val isNew: Boolean) : EditingDictEntry()
}

internal data class DictImportResult(val added: Int, val skipped: Int)

/** Main-thread bridge to iOS ChineseUserDictionaryStore / JapaneseUserDictionaryStore inside NativeEngine. */
internal object EngineUserDictionaries {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var started = false
    @Volatile private var migrated = false

    fun ensureStarted(context: Context, onReady: (String?) -> Unit) {
        if (started) {
            mainHandler.post {
                onReady(migrationError(context))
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
                    onReady(migrationError(appContext))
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

    fun exportFile(lang: String, path: String, format: String): Result<Unit> {
        val resp = call(JSONObject().put("op", "export").put("lang", lang).put("path", path).put("format", format))
        return if (resp.has("error")) Result.failure(IllegalStateException(resp.optString("error"))) else Result.success(Unit)
    }

    /** One-time migration from legacy filesDir/user_dictionary.json into iOS engine stores. */
    private fun migrationError(context: Context): String? = runCatching {
        if (migrated) return null
        val legacyFile = File(context.filesDir, "user_dictionary.json")
        if (legacyFile.isFile) {
            val arr = JSONArray(legacyFile.readText())
            val legacyZh = mutableListOf<Pair<String, String>>()
            val legacyJa = mutableListOf<Pair<String, String>>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val w = o.optString("word").trim()
                val r = o.optString("reading").trim()
                require(w.isNotEmpty() && r.isNotEmpty())
                if (o.optString("lang", "zh") == "ja") legacyJa += w to r else legacyZh += w to r
            }
            if (legacyZh.isNotEmpty()) {
                val current = listChinese().getOrThrow().toMutableList()
                val existing = current.map { it.text to it.pinyin }.toMutableSet()
                var changed = false
                for ((w, r) in legacyZh) {
                    if (existing.add(w to r)) {
                        current += ChineseDictEntry(UUID.randomUUID().toString().uppercase(), r, w)
                        changed = true
                    }
                }
                if (changed) saveChinese(current).getOrThrow()
            }
            if (legacyJa.isNotEmpty()) {
                val current = listJapanese().getOrThrow().toMutableList()
                val existing = current.map { it.surface to it.reading }.toMutableSet()
                var changed = false
                for ((w, r) in legacyJa) {
                    if (existing.add(w to r)) {
                        current += JapaneseDictEntry(UUID.randomUUID().toString().uppercase(), r, w, "word")
                        changed = true
                    }
                }
                if (changed) saveJapanese(current).getOrThrow()
            }
            // Retry partial migrations by merging. Keep both originals on any error.
            val archive = File(context.filesDir, "user_dictionary.migrated.json")
            check(!archive.exists() && legacyFile.renameTo(archive))
            if (arr.length() > 0) {
                File(context.filesDir, "vime/container/Vime/RimePending/00_user_dictionary.txt").delete()
            }
        }
        migrated = true
        null
    }.getOrElse { "词典操作失败" }

}

@Composable
internal fun DictEntryEditorDialog(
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
                    Text(tr(it), color = Color(0xFFFF3B30), fontSize = 13.sp)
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

internal fun startLearningStore(context: Context, onReady: (String?) -> Unit) =
    EngineUserDictionaries.ensureStarted(context.applicationContext, onReady)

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
