package com.voltline.vime.app

import android.content.Context
import com.voltline.vime.ime.readBounded
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.voltline.vime.engine.NativeEngine
import com.voltline.vime.ime.KeyboardPrefs
import org.json.JSONObject
import java.util.concurrent.Executors

/** [learned] is false for an imported Chinese word that was never chosen. */
internal data class LearnedWord(val text: String, val reading: String, val count: Int, val learned: Boolean = true)
/** [name] is a cell dictionary's own name, empty for any other import. */
internal data class LearningResult(val rows: List<LearnedWord>, val added: Int, val skipped: Int, val name: String)

/** 添加与导入 on the status card; null while either count is unknown. */
internal fun addedAndImported(counts: JSONObject): Int? =
    if (counts.has("dictionary") && counts.has("imported")) counts.getInt("dictionary") + counts.getInt("imported") else null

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

    /** 个性化统计 (stats); null when it failed. */
    fun personalization(context: Context, op: String, done: (JSONObject?) -> Unit) {
        startLearningStore(context.applicationContext) { error ->
            if (error != null) return@startLearningStore done(null)
            worker.execute {
                val reply = runCatching {
                    JSONObject(NativeEngine.call("personalization", 0, JSONObject().put("op", op).toString()))
                        .also { check(!it.has("error") && it.has("counts")) }
                }.getOrNull()
                main.post { done(reply) }
            }
        }
    }

    /** A picked file's contents, or null when it cannot be read or is over [limit]. */
    fun read(context: Context, uri: Uri, limit: Int, done: (ByteArray?) -> Unit) {
        val app = context.applicationContext
        worker.execute {
            val bytes = runCatching { requireNotNull(app.contentResolver.openInputStream(uri)).use { it.readBounded(limit) } }.getOrNull()
            main.post { done(bytes) }
        }
    }

    fun run(context: Context, lang: String, op: String, word: LearnedWord? = null, uri: Uri? = null, data: ByteArray? = null,
            done: (LearningResult?) -> Unit) {
        val app = context.applicationContext
        startLearningStore(app) { error ->
            if (error != null) return@startLearningStore done(null)
            worker.execute {
                val result = runCatching {
                    val request = JSONObject().put("lang", lang).put("op", op)
                    if (word != null) request.put("text", word.text).put("reading", word.reading)
                    if (op == "import") request.put("data", Base64.encodeToString(requireNotNull(data), Base64.NO_WRAP))
                    val reply = call(request)
                    if (op == "clear" || op == "clearLearned") KeyboardPrefs(app).noteLearningCleared()
                    if (op == "export") {
                        val bytes = Base64.decode(reply.getString("data"), Base64.DEFAULT)
                        requireNotNull(app.contentResolver.openOutputStream(requireNotNull(uri), "wt")).use { it.write(bytes) }
                    }
                    val rows = if (lang == "all") emptyList() else {
                        val list = if (op == "list") reply else call(JSONObject().put("lang", lang).put("op", "list"))
                        val items = list.getJSONArray("entries")
                        List(items.length()) { i ->
                            val item = items.getJSONObject(i)
                            LearnedWord(item.getString("text"), item.getString("reading"), item.getInt("count"), item.optBoolean("learned", true))
                        }
                    }
                    LearningResult(rows, reply.optInt("added"), reply.optInt("skipped"), reply.optString("name"))
                }.getOrNull()
                main.post { done(result) }
            }
        }
    }

    private fun call(request: JSONObject): JSONObject =
        JSONObject(NativeEngine.call("learned", 0, request.toString())).also { check(!it.has("error")) }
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
            subtitle = "清除中日韩学到的词、导入的词及触控校准，重新打开键盘生效",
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
