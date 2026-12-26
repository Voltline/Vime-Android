package com.voltline.vime.app

import android.content.Context
import androidx.core.content.edit
import kotlin.math.roundToInt
import com.voltline.vime.ime.readBounded
import android.net.Uri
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.ime.ClipboardEntry
import com.voltline.vime.ime.ClipboardStore
import com.voltline.vime.ime.KeyboardPrefs
import com.voltline.vime.ime.PortableSettings
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import android.content.Intent
import android.text.format.Formatter
import com.voltline.vime.backup.LocalBackups

private data class PracticePrompt(val target: String, val hint: String)

private val chinesePrompts = listOf(
    PracticePrompt("今天天气真不错", "jintian tianqi zhen bucuo"),
    PracticePrompt("谢谢你的帮助", "xiexie ni de bangzhu"),
    PracticePrompt("明天上午十点开会", "mingtian shangwu shidian kaihui"),
    PracticePrompt("周末一起去吃饭吧", "zhoumo yiqi qu chifan ba"),
    PracticePrompt("很高兴认识你", "hen gaoxing renshi ni"),
    PracticePrompt("辛苦了早点休息", "xinku le zaodian xiuxi"),
)

private val japanesePrompts = listOf(
    PracticePrompt("今日はいい天気ですね", "kyouha ii tenki desune"),
    PracticePrompt("ありがとうございます", "arigatou gozaimasu"),
    PracticePrompt("明日の会議は十時からです", "ashitano kaigiha juujikara desu"),
    PracticePrompt("駅まで歩いて五分です", "ekimade aruite gofun desu"),
    PracticePrompt("お疲れさまでした", "otsukaresama deshita"),
    PracticePrompt("よろしくお願いします", "yoroshiku onegaishimasu"),
)

private val koreanPrompts = listOf(
    PracticePrompt("안녕하세요 반갑습니다", "ㅇㅏㄴㄴㅕㅇㅎㅏㅅㅔㅇㅛ ㅂㅏㄴㄱㅏㅂㅅㅡㅂㄴㅣㄷㅏ"),
    PracticePrompt("오늘 날씨 정말 좋네요", "ㅇㅗㄴㅡㄹ ㄴㅏㄹㅆㅣ ㅈㅓㅇㅁㅏㄹ ㅈㅗㅎㄴㅔㅇㅛ"),
    PracticePrompt("도와주셔서 감사합니다", "ㄷㅗㅇㅗㅏㅈㅜㅅㅕㅅㅓ ㄱㅏㅁㅅㅏㅎㅏㅂㄴㅣㄷㅏ"),
    PracticePrompt("내일 시간 괜찮아요", "ㄴㅐㅇㅣㄹ ㅅㅣㄱㅏㄴ ㄱㅗㅐㄴㅊㅏㄴㅎㅇㅏㅇㅛ"),
    PracticePrompt("주말 잘 보내세요", "ㅈㅜㅁㅏㄹ ㅈㅏㄹ ㅂㅗㄴㅐㅅㅔㅇㅛ"),
)

/** Interactive typing practice card on the home 试打 tab (aligned with iOS KeyboardHomeView). */
@Composable
fun PracticeCard(primary: Int, typed: String, colors: AppColors, onClear: () -> Unit) {
    val prompts = when (primary) {
        0 -> chinesePrompts
        2 -> koreanPrompts
        else -> japanesePrompts
    }
    var index by rememberSaveable(primary) { mutableIntStateOf(0) }
    val prompt = prompts[index % prompts.size]
    val normalizedTyped = typed.trim()
    val prefixMatched = commonPrefixCount(normalizedTyped, prompt.target)
    val matched = prefixMatched == prompt.target.length
    val context = LocalContext.current
    val records = remember { context.getSharedPreferences("practice", Context.MODE_PRIVATE) }
    var start by rememberSaveable(primary, index) { mutableStateOf<Long?>(null) }
    var result by remember(primary, index) { mutableStateOf<PracticeResult?>(null) }
    androidx.compose.runtime.LaunchedEffect(primary, index, typed) {
        val now = android.os.SystemClock.elapsedRealtime()
        when {
            typed.isEmpty() -> { start = null; result = null }
            result != null -> Unit
            !matched && start == null -> start = now
            matched -> {
                val elapsed = now - (start ?: now)
                val key = "best.$primary"
                start = null
                result = practiceResult(prompt.target.length, elapsed, records.getInt(key, 0))
                result?.let { score -> if (score.speed > score.best) records.edit { putInt(key, score.speed) } }
            }
        }
    }
    val mismatch = prefixMatched < normalizedTyped.length && !(primary == 2 &&
        prefixMatched + 1 == normalizedTyped.length && prefixMatched < prompt.target.length &&
        java.text.Normalizer.normalize(prompt.target[prefixMatched].toString(), java.text.Normalizer.Form.NFD)
            .startsWith(java.text.Normalizer.normalize(normalizedTyped.last().toString(), java.text.Normalizer.Form.NFD)))
    val progress = if (!matched && mismatch) trFmt("在第 %d 个字检查输入", prefixMatched + 1)
        else trFmt("已输入 %d / %d", prefixMatched, prompt.target.length)

    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp))
            .background(colors.card).padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("跟打练习") + "  " + (index % prompts.size + 1) + "/" + prompts.size, color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (matched) {
                Text(tr("✓ 已完成"), color = Color(0xFF34C759), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(10.dp))
            }
            Text(tr("换一句"), color = colors.tint, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { index = (index + 1) % prompts.size; onClear() }.padding(4.dp))
        }
        Spacer(Modifier.height(8.dp))
        val target = androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.tint,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
            append(prompt.target.take(prefixMatched))
            pop()
            append(prompt.target.drop(prefixMatched))
        }
        Text(target, color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text(prompt.hint, color = colors.secondary, fontSize = 13.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            modifier = Modifier.padding(vertical = 8.dp))
        val progressTitle = tr("练习进度")
        androidx.compose.material3.LinearProgressIndicator(
            progress = { prefixMatched.toFloat() / prompt.target.length },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = progressTitle },
            color = colors.tint, trackColor = colors.fill)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(progress, color = colors.secondary, fontSize = 13.sp,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
            if (typed.isNotEmpty()) Text(tr("重试"), color = colors.tint,
                modifier = Modifier.clickable(onClick = onClear).padding(6.dp))
        }
        result?.let { score ->
            val speedLabel = trFmt("每分钟 %d 字", score.speed)
            Text(score.speed.toString() + " " + tr("字/分"), color = colors.tint, fontSize = 26.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.clearAndSetSemantics { contentDescription = speedLabel })
            Text(trFmt("用时 %s 秒", "%.1f".format(score.elapsed / 1000.0)) + " · " +
                if (score.speed > score.best) tr("新纪录！") else trFmt("最好成绩：每分钟 %d 字", score.best),
                color = colors.secondary, fontSize = 14.sp)
        }
    }
}

internal data class PracticeResult(val elapsed: Long, val speed: Int, val best: Int)
internal fun practiceResult(length: Int, elapsed: Long, best: Int): PracticeResult? {
    if (length <= 0 || elapsed < 1000) return null
    return PracticeResult(elapsed, (length * 60000.0 / elapsed).roundToInt(), best)
}

private fun commonPrefixCount(a: String, b: String): Int {
    val n = minOf(a.length, b.length)
    var i = 0
    while (i < n && a[i] == b[i]) i++
    return i
}

/** Pinned clipboard items manager inside ClipboardPage (UIAlignmentPlan 2.7). */
@Composable
fun ClipboardPinsSection(colors: AppColors) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(ClipboardStore(context).use { it.entries() }) }
    val pinned = entries.filter { it.pinned }
    SectionTitle(trFmt("已固定条目（%d）", pinned.size), colors)
    if (pinned.isEmpty()) {
        Group(colors) {
            InfoBlock("暂无固定条目", colors, "在键盘的剪贴板面板中点击图钉即可固定常用文字，固定条目不会在 24 小时后过期。")
        }
    } else {
        Group(colors) {
            pinned.forEachIndexed { index, entry ->
                if (index > 0) RowDivider(colors)
                PinnedEntryRow(entry, colors) {
                    ClipboardStore(context).use { store ->
                        store.setPinned(entry.id, false)
                        entries = store.entries()
                    }
                }
            }
        }
    }
    if (entries.isNotEmpty()) {
        // Pinned entries are kept by hand; a second tap confirms, like reset.
        var confirmClear by remember { mutableStateOf(false) }
        Spacer(Modifier.height(12.dp))
        Group(colors) {
            SettingRow(if (confirmClear) "再次点击确认清空全部剪贴板记录" else "清空全部剪贴板记录", colors,
                subtitle = "删除最近 24 小时记录与全部固定条目", onClick = {
                if (confirmClear) {
                    ClipboardStore(context).use { store ->
                        store.clearAll()
                        entries = emptyList()
                    }
                    confirmClear = false
                } else {
                    confirmClear = true
                }
            }) {
                Text(tr(if (confirmClear) "确认清空" else "清空"), color = Color(0xFFFF3B30), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun PinnedEntryRow(entry: ClipboardEntry, colors: AppColors, onUnpin: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(entry.text.replace('\n', ' '), color = colors.text, fontSize = 15.sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(tr("取消固定"), color = colors.tint, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clickable(onClick = onUnpin).padding(4.dp))
    }
}

/** Settings backup & restore page using Android SAF (UIAlignmentPlan 4.10). */
@Composable
fun BackupPage(prefs: KeyboardPrefs, colors: AppColors) {
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun process(uri: Uri?, export: Boolean) {
        if (uri == null || busy) return
        busy = true
        startLearningStore(context) { error ->
            scope.launch {
                val ok = error == null && withContext(Dispatchers.IO) {
                    runCatching {
                        if (export) {
                            val raw = PortableSettings.export(prefs)
                            requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(raw) }
                            true
                        } else {
                            val raw = requireNotNull(context.contentResolver.openInputStream(uri)).use {
                                it.readBounded(PortableSettings.LIMIT).decodeToString()
                            }
                            prefs.importBackupJson(raw)
                        }
                    }.getOrDefault(false)
                }
                busy = false
                status = if (export) {
                    if (ok) "已导出设置备份" else "导出失败，请检查存储权限"
                } else if (ok) "已恢复设置，重新打开键盘生效" else "导入失败：文件格式不受支持"
            }
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { process(it, true) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { process(it, false) }

    SectionTitle("备份与恢复", colors)
    Group(colors) {
        SettingRow("导出设置备份", colors, "导出键盘设置，以及中文和日语里你添加的词", onClick = {
            if (!busy) exportLauncher.launch("Vime.vimebackup")
        }) {
            Text(tr("导出"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        RowDivider(colors)
        SettingRow("从备份恢复设置", colors, "读取 .vimebackup 或旧版 Android JSON，合并你添加的词", onClick = {
            if (!busy) importLauncher.launch(arrayOf("*/*"))
        }) {
            Text(tr("导入"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    status?.let { Footnote(it, colors) }

    AutomaticBackups(colors, busy) { busy = it }

    SectionTitle("重置", colors)
    Group(colors) {
        SettingRow(
            if (confirmReset) "再次点击确认恢复默认设置" else "恢复默认设置",
            colors,
            subtitle = "重置键盘设置并清空剪贴板历史（含固定项），保留已学习的词库",
            onClick = {
                if (busy) return@SettingRow
                if (confirmReset) {
                    prefs.resetToDefaults()
                    confirmReset = false
                    status = "已恢复全部默认设置"
                } else {
                    confirmReset = true
                }
            },
        ) {
            Text(tr(if (confirmReset) "确认重置" else "重置"), color = Color(0xFFFF3B30), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    Footnote("备份不含导入的和学到的词、剪贴板、字体和皮肤。文件里有你添加的词，请妥善保管。", colors)
}


/** The daily local snapshots ([LocalBackups]): back up now, or restore one. */
@Composable
private fun AutomaticBackups(colors: AppColors, working: Boolean, setWorking: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var snapshots by remember { mutableStateOf(LocalBackups.list(context)) }
    var confirm by remember { mutableStateOf<File?>(null) }
    var note by remember { mutableStateOf(if (LocalBackups.restoreFailed) "恢复未完成，已保留备份" else null) }
    val format = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT) }

    SectionTitle("自动备份", colors)
    Group(colors) {
        SettingRow("立即备份", colors, onClick = {
            if (working) return@SettingRow
            setWorking(true)
            scope.launch {
                val ok = withContext(Dispatchers.IO) { LocalBackups.snapshot(context) != null }
                snapshots = LocalBackups.list(context)
                setWorking(false)
                note = if (ok) "已备份" else "备份失败"
            }
        }) {
            Text(tr("备份"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        snapshots.forEach { snapshot ->
            RowDivider(colors)
            val armed = confirm == snapshot.file
            val time = format.format(java.util.Date(snapshot.time))
            SettingRow(
                if (armed) trFmt("再次点击恢复到 %s", time) else time,
                colors,
                subtitle = Formatter.formatShortFileSize(context, snapshot.size) +
                    (if (snapshot.beforeRestore) " · " + tr("恢复前自动保存") else ""),
                onClick = {
                    if (working) return@SettingRow
                    if (!armed) { confirm = snapshot.file; return@SettingRow }
                    setWorking(true)
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { LocalBackups.prepareRestore(context, snapshot.file) }
                        if (ok) {
                            // The swap happens before anything opens the files again.
                            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                            launch?.component?.let { context.startActivity(Intent.makeRestartActivityTask(it)) }
                            Runtime.getRuntime().exit(0)
                        }
                        setWorking(false)
                        confirm = null
                        snapshots = LocalBackups.list(context)
                        note = "恢复失败，当前数据没有改动"
                    }
                },
            ) {
                Text(tr(if (armed) "确认恢复" else "恢复"), color = if (armed) Color(0xFFFF3B30) else colors.tint,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    note?.let { Footnote(it, colors) }
    Footnote(trFmt("每天在手机空闲时，把词库、设置、皮肤和字体备份到本机，保留最近 %d 份。恢复前会先保存当前状态。卸载 Vime 或清除其数据时，这些备份会一起删除。", LocalBackups.KEEP), colors)
}
