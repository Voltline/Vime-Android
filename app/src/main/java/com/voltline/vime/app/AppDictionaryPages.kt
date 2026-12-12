package com.voltline.vime.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.ime.KeyboardPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class UserDictEntry(val word: String, val reading: String, val language: String)

object UserDictStore {
    private fun file(context: Context): File = File(context.filesDir, "user_dictionary.json")

    fun load(context: Context): List<UserDictEntry> {
        val f = file(context)
        if (!f.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull {
                val o = arr.getJSONObject(it)
                val w = o.optString("word").trim()
                val r = o.optString("reading").trim()
                val lang = o.optString("lang", "zh")
                if (w.isEmpty() || r.isEmpty()) null else UserDictEntry(w, r, lang)
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, entries: List<UserDictEntry>) {
        val arr = JSONArray()
        entries.forEach {
            arr.put(JSONObject().put("word", it.word).put("reading", it.reading).put("lang", it.language))
        }
        file(context).writeText(arr.toString(2))
        syncChinesePending(context, entries.filter { it.language == "zh" })
    }

    /** Writes Chinese user words into RimePending so RimeEngine merges them on next start. */
    private fun syncChinesePending(context: Context, zhEntries: List<UserDictEntry>) {
        runCatching {
            val dir = File(context.filesDir, "vime/container/Vime/RimePending").apply { mkdirs() }
            val out = File(dir, "00_user_dictionary.txt")
            if (zhEntries.isEmpty()) {
                if (out.exists()) out.delete()
            } else {
                out.writeText(zhEntries.joinToString("\n") { "${it.word}\t${it.reading}\t10" } + "\n")
            }
        }
    }
}

/** 4.6 User dictionary management (Chinese & Japanese, with text import). */
@Composable
fun UserDictionaryPage(colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    var langTab by remember { mutableIntStateOf(0) } // 0 zh, 1 ja
    val langCode = if (langTab == 0) "zh" else "ja"
    var allEntries by remember { mutableStateOf(UserDictStore.load(context)) }
    var word by remember { mutableStateOf("") }
    var reading by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val added = runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@runCatching 0
            val parsed = text.lineSequence().mapNotNull { line ->
                val parts = line.trim().split('\t')
                if (parts.size >= 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    UserDictEntry(parts[0].trim(), parts[1].trim(), langCode)
                } else null
            }.toList()
            if (parsed.isNotEmpty()) {
                val merged = (allEntries + parsed).distinctBy { Triple(it.word, it.reading, it.language) }
                allEntries = merged
                UserDictStore.save(context, merged)
            }
            parsed.size
        }.getOrDefault(0)
        status = if (added > 0) translateFmt("已导入 %d 条词条，重新打开键盘生效", locale, added) else translate("未检测到有效词条（格式：词语<Tab>读音）", locale)
    }

    Spacer(Modifier.height(8.dp))
    Segmented(listOf("中文词典", "日语词典"), langTab, colors, Modifier.fillMaxWidth()) { langTab = it }

    SectionTitle("添加词条", colors)
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("词语"), color = colors.text, fontSize = 15.sp, modifier = Modifier.width(52.dp))
            Box(Modifier.weight(1f)) {
                if (word.isEmpty()) Text(tr(if (langTab == 0) "例如：维米输入法" else "例如：推し活"), color = colors.secondary.copy(alpha = 0.6f), fontSize = 15.sp)
                BasicTextField(word, { word = it }, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = colors.text, fontSize = 16.sp), cursorBrush = SolidColor(colors.tint), singleLine = true)
            }
        }
        RowDivider(colors)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(if (langTab == 0) "拼音" else "读音"), color = colors.text, fontSize = 15.sp, modifier = Modifier.width(52.dp))
            Box(Modifier.weight(1f)) {
                if (reading.isEmpty()) Text(tr(if (langTab == 0) "例如：wei mi shu ru fa" else "例如：おしかつ"), color = colors.secondary.copy(alpha = 0.6f), fontSize = 15.sp)
                BasicTextField(reading, { reading = it }, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = colors.text, fontSize = 16.sp), cursorBrush = SolidColor(colors.tint), singleLine = true)
            }
            Text(tr("添加"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    val w = word.trim(); val r = reading.trim()
                    if (w.isNotEmpty() && r.isNotEmpty()) {
                        val next = (allEntries + UserDictEntry(w, r, langCode)).distinctBy { Triple(it.word, it.reading, it.language) }
                        allEntries = next
                        UserDictStore.save(context, next)
                        word = ""; reading = ""
                        status = translateFmt("已添加「%s」", locale, w)
                    }
                }.padding(horizontal = 8.dp, vertical = 4.dp))
        }
        RowDivider(colors)
        SettingRow("从文本文件导入", colors, "每行一条：词语 + Tab + 拼音/假名", onClick = {
            importLauncher.launch(arrayOf("text/plain", "*/*"))
        }) { Text(tr("导入"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
    status?.let { Footnote(it, colors) }

    val visible = allEntries.filter { it.language == langCode }
    SectionTitle(trFmt("已添加词条（%d）", visible.size), colors)
    if (visible.isEmpty()) {
        Group(colors) { InfoBlock("暂无自定义词条", colors, "添加常用人名、专有名词或快捷短语，重新打开键盘后即可在候选中出现。") }
    } else {
        Group(colors) {
            visible.forEachIndexed { idx, entry ->
                if (idx > 0) RowDivider(colors)
                SettingRow(entry.word, colors, entry.reading) {
                    Text(tr("删除"), color = Color(0xFFFF3B30), fontSize = 14.sp, modifier = Modifier.clickable {
                        val next = allEntries.filterNot { it == entry }
                        allEntries = next
                        UserDictStore.save(context, next)
                    }.padding(4.dp))
                }
            }
        }
    }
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
