package com.voltline.vime.app

import android.content.Context
import com.voltline.vime.ime.readBounded
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.engine.NativeEngine
import com.voltline.vime.ime.KeyboardPrefs
import org.json.JSONObject
import java.util.concurrent.Executors

internal data class LearnedWord(val text: String, val reading: String, val count: Int)
internal data class LearningResult(val rows: List<LearnedWord>, val added: Int?, val skipped: Int)

internal fun loadSettingsSummary(context: Context, done: (JSONObject?) -> Unit) =
    LearningStore.summary(context, done)

/** Worker threads only. Unknown totals must not be reported as zero. */
internal fun readSettingsSummary(): JSONObject? {
    val request = JSONObject().put("lang", "all").put("op", "summary").toString()
    var snapshot: JSONObject? = null
    for (delay in listOf(0L, 80L, 240L)) {
        if (delay > 0) Thread.sleep(delay)
        val result = runCatching { JSONObject(NativeEngine.call("learned", 0, request)) }.getOrNull() ?: continue
        if (result.has("error")) continue
        snapshot = result
        if (result.has("learned") && result.has("dictionary")) break
    }
    return snapshot
}

// Only the store API may run away from the main actor. Serialize reads and writes,
// including a reload after each edit, so a stale snapshot cannot undo a deletion.
internal object LearningStore {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun summary(context: Context, done: (JSONObject?) -> Unit) {
        startLearningStore(context.applicationContext) { error ->
            if (error != null) return@startLearningStore done(null)
            worker.execute {
                // A reset can replace the Rime database while the worker takes its
                // snapshot. Retry briefly, then show unavailable counts as a dash.
                val counts = readSettingsSummary()
                main.post { done(counts) }
            }
        }
    }

    /** 个性化统计 (stats) or 清除兴趣方向 (clearInterest); null when it failed. */
    fun personalization(context: Context, op: String, done: (JSONObject?) -> Unit) {
        startLearningStore(context.applicationContext) { error ->
            if (error != null) return@startLearningStore done(null)
            worker.execute {
                val reply = runCatching {
                    JSONObject(NativeEngine.call("personalization", 0, JSONObject().put("op", op).toString()))
                        .also { check(!it.has("error") && it.has(if (op == "stats") "counts" else "ok")) }
                }.getOrNull()
                if (op == "clearInterest" && reply != null) KeyboardPrefs(context.applicationContext).noteLearningCleared()
                main.post { done(reply) }
            }
        }
    }

    fun run(context: Context, lang: String, op: String, word: LearnedWord? = null, uri: Uri? = null,
            done: (LearningResult?) -> Unit) {
        val app = context.applicationContext
        startLearningStore(app) { error ->
            if (error != null) return@startLearningStore done(null)
            worker.execute {
                val result = runCatching {
                    val request = JSONObject().put("lang", lang).put("op", op)
                    if (word != null) request.put("text", word.text).put("reading", word.reading)
                    if (op == "import") {
                        val bytes = requireNotNull(app.contentResolver.openInputStream(requireNotNull(uri))).use {
                            it.readBounded(4 * 1024 * 1024)
                        }
                        request.put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    }
                    val reply = call(request)
                    if (op == "clear") KeyboardPrefs(app).noteLearningCleared()
                    if (op == "export") {
                        val bytes = Base64.decode(reply.getString("data"), Base64.DEFAULT)
                        requireNotNull(app.contentResolver.openOutputStream(requireNotNull(uri), "wt")).use { it.write(bytes) }
                    }
                    val rows = if (lang == "all") emptyList() else {
                        val list = if (op == "list") reply else call(JSONObject().put("lang", lang).put("op", "list"))
                        val items = list.getJSONArray("entries")
                        List(items.length()) { i ->
                            val item = items.getJSONObject(i)
                            LearnedWord(item.getString("text"), item.getString("reading"), item.getInt("count"))
                        }
                    }
                    LearningResult(rows, if (op == "import") reply.getInt("added") else null, reply.optInt("skipped"))
                }.getOrNull()
                main.post { done(result) }
            }
        }
    }

    private fun call(request: JSONObject): JSONObject =
        JSONObject(NativeEngine.call("learned", 0, request.toString())).also { check(!it.has("error")) }
}

@Composable
fun LearnedWordsPage(colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val lang = listOf("zh", "ja", "ko")[tab]
    var query by remember(lang) { mutableStateOf("") }
    var entries by remember(lang) { mutableStateOf(emptyList<LearnedWord>()) }
    var status by remember(lang) { mutableStateOf<String?>(null) }
    var confirm by remember(lang) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var page by remember(query, entries, lang) { mutableIntStateOf(0) }

    fun run(op: String, word: LearnedWord? = null, uri: Uri? = null) {
        if (busy) return
        busy = true
        confirm = false
        status = null
        LearningStore.run(context, lang, op, word, uri) { result ->
            busy = false
            if (result != null) entries = result.rows
            status = when {
                result == null -> "学习记录操作失败"
                result.added != null -> translateFmt("新增 %d 条，跳过 %d 条", locale, result.added, result.skipped)
                op == "export" -> "已导出学习记录"
                op == "clear" -> "清除请求已保存，重新打开键盘后生效"
                else -> null
            }
        }
    }
    LaunchedEffect(lang) { run("list") }
    val read = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { run("import", uri = it) } }
    val write = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let { run("export", uri = it) } }
    Group(colors) {
        SegmentRow("学习记录", colors, listOf("中文", "日语", "韩语"), tab) { if (!busy) tab = it }
        RowDivider(colors)
        Box(Modifier.fillMaxWidth().padding(16.dp)) {
            if (query.isEmpty()) Text(tr("按词语或读音筛选"), color = colors.secondary, fontSize = 16.sp)
            BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(color = colors.text, fontSize = 16.sp), cursorBrush = SolidColor(colors.tint))
        }
        if (lang == "zh") {
            RowDivider(colors)
            SettingRow("导入学习记录", colors, onClick = { if (!busy) read.launch(arrayOf("*/*")) })
        }
        if (entries.isNotEmpty()) {
            RowDivider(colors)
            SettingRow("导出学习记录", colors, onClick = { if (!busy) write.launch("vime-$lang.txt") })
            RowDivider(colors)
            SettingRow(if (confirm) "确认清除" else "清除此语言的学习记录", colors,
                onClick = { if (confirm) run("clear") else confirm = true })
        }
    }
    if (busy) Footnote("正在读取学习记录…", colors)
    status?.let { Footnote(it, colors) }
    val filtered = remember(entries, query) {
        val q = query.trim()
        entries.filter { it.text.contains(q, true) || it.reading.contains(q, true) }
    }
    SectionTitle(trFmt("已记录词条（%d）", filtered.size), colors)
    Group(colors) {
        if (filtered.isEmpty() && !busy) SettingRow("暂无可显示的学习记录", colors, onClick = { run("list") })
        if (page > 0) SettingRow("上一页", colors, onClick = { page-- })
        filtered.drop(page * 50).take(50).forEachIndexed { index, row ->
            if (index > 0) RowDivider(colors)
            SettingRow(row.text, colors, listOf(row.reading, "×${row.count}").filter(String::isNotEmpty).joinToString("  "),
                onClick = { run("forget", row) }) {
                Text(tr("忘记"), color = Color(0xFFFF3B30), fontSize = 14.sp)
            }
        }
        if (filtered.size > (page + 1) * 50) SettingRow("下一页", colors, onClick = { page++ })
    }
    LearningDataSection(colors, busy) { entries = emptyList() }
}

@Composable
fun LearningDataSection(colors: AppColors, disabled: Boolean = false, onClear: () -> Unit = {}) {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    SectionTitle("本机学习数据", colors)
    Group(colors) {
        SettingRow(if (confirm) "再次点击确认清除本机学习与校准数据" else "清除本机学习与校准数据", colors,
            subtitle = "清除中日韩学习记录及触控校准，重新打开键盘生效",
            onClick = {
                if (!busy && !disabled) {
                    if (confirm) {
                        busy = true
                        confirm = false
                        LearningStore.run(context, "all", "clear") {
                            busy = false
                            notice = if (it == null) "学习记录操作失败" else "清除请求已保存，重新打开键盘后生效"
                            if (it != null) onClear()
                        }
                    } else confirm = true
                }
            }) {
            Text(tr(if (confirm) "确认清除" else "清除"), color = Color(0xFFFF3B30), fontSize = 15.sp)
        }
    }
    notice?.let { Footnote(it, colors) }
}
