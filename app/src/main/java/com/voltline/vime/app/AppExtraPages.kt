package com.voltline.vime.app

import android.content.Context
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.ime.ClipboardEntry
import com.voltline.vime.ime.ClipboardStore
import com.voltline.vime.ime.KeyboardPrefs
import java.io.File

private data class PracticePrompt(val target: String, val hint: String)

private val chinesePrompts = listOf(
    PracticePrompt("今天天气真不错，一起出去散步吧", "试试整句连打：jintiantianqizhenbucuo"),
    PracticePrompt("端侧语言模型完全在本地运行", "试试简拼与整句结合：dcyymx"),
    PracticePrompt("晚上想吃火锅还是烧烤", "试试带纠错的连续输入"),
    PracticePrompt("谢谢你的帮忙，明天见", "试试确认后的下一词联想"),
)

private val japanesePrompts = listOf(
    PracticePrompt("今日はいい天気ですね", "试试输入：kyouhaiitenkidesune"),
    PracticePrompt("よろしくお願いします", "试试输入：yoroshikuonegaishimasu"),
    PracticePrompt("日本語の入力を試しています", "试试长句连续转换"),
)

/** Interactive typing practice card on the home 试打 tab (aligned with iOS KeyboardHomeView). */
@Composable
fun PracticeCard(chinese: Boolean, typed: String, colors: AppColors, onClear: () -> Unit) {
    val prompts = if (chinese) chinesePrompts else japanesePrompts
    var index by rememberSaveable(chinese) { mutableIntStateOf(0) }
    val prompt = prompts[index % prompts.size]
    val normalizedTyped = typed.trim()
    val matched = normalizedTyped.contains(prompt.target)
    val prefixMatched = commonPrefixCount(normalizedTyped, prompt.target)

    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp))
            .background(colors.card).padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("跟打练习"), color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (matched) {
                Text(tr("✓ 已完成"), color = Color(0xFF34C759), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(10.dp))
            }
            Text(tr("换一句"), color = colors.tint, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { index = (index + 1) % prompts.size; onClear() }.padding(4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            val donePart = prompt.target.take(if (matched) prompt.target.length else prefixMatched)
            val restPart = prompt.target.drop(donePart.length)
            Text(donePart, color = Color(0xFF34C759), fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text(restPart, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
        Text(tr(prompt.hint), color = colors.secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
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
        Spacer(Modifier.height(12.dp))
        Group(colors) {
            SettingRow("清空全部剪贴板记录", colors, subtitle = "删除最近 24 小时记录与全部固定条目", onClick = {
                ClipboardStore(context).use { store ->
                    store.clearAll()
                    entries = emptyList()
                }
            }) {
                Text(tr("清空"), color = Color(0xFFFF3B30), fontSize = 15.sp, fontWeight = FontWeight.Medium)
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

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(prefs.exportBackupJson()) }
            true
        }.getOrDefault(false)
        status = if (ok) "已导出设置备份" else "导出失败，请检查存储权限"
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@runCatching false
            prefs.importBackupJson(raw)
        }.getOrDefault(false)
        status = if (ok) "已恢复设置，重新打开键盘生效" else "导入失败：文件格式不受支持"
    }

    SectionTitle("备份与恢复", colors)
    Group(colors) {
        SettingRow("导出设置备份", colors, "将输入法、布局、手感与表情肤色设置导出为 JSON 文件", onClick = {
            exportLauncher.launch("vime-android-settings.json")
        }) {
            Text(tr("导出"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        RowDivider(colors)
        SettingRow("从备份恢复设置", colors, "读取之前导出的 JSON 文件并覆盖当前设置", onClick = {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }) {
            Text(tr("导入"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    status?.let { Footnote(it, colors) }

    SectionTitle("重置", colors)
    Group(colors) {
        SettingRow(
            if (confirmReset) "再次点击确认恢复默认设置" else "恢复默认设置",
            colors,
            subtitle = "重置全部键盘与偏好设置，不删除已学习的词库",
            onClick = {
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
    Footnote("备份文件仅包含设置项，不包含输入的文字、学习词库或剪贴板记录。", colors)
}

/** Local learning & calibration reset controls inside PrivacyPage (UIAlignmentPlan 4.7). */
@Composable
fun LearningDataSection(colors: AppColors) {
    val context = LocalContext.current
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    SectionTitle("本机学习数据", colors)
    Group(colors) {
        SettingRow(
            if (confirmClear) "再次点击确认清除本机学习与校准数据" else "清除本机学习与校准数据",
            colors,
            subtitle = "清除中/日文用户学习词频与按键触控偏移统计，重新打开键盘生效",
            onClick = {
                if (confirmClear) {
                    clearLocalLearningFiles(context)
                    confirmClear = false
                    notice = "已清除本机学习与按键校准数据"
                } else {
                    confirmClear = true
                }
            },
        ) {
            Text(tr(if (confirmClear) "确认清除" else "清除"), color = Color(0xFFFF3B30), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    notice?.let { Footnote(it, colors) }
}

private fun clearLocalLearningFiles(context: Context) {
    val vimeDir = File(context.filesDir, "vime")
    listOf(
        File(vimeDir, "container/Vime/Rime"),
        File(vimeDir, "container/Vime/RimePending"),
        File(vimeDir, "container/Vime/JapaneseMemory"),
        File(vimeDir, "share/Vime/RimeApp"),
    ).forEach { dir -> runCatching { if (dir.exists()) dir.deleteRecursively() } }
}

/** Full privacy policy page aligned with iOS PrivacyPolicyView (UIAlignmentPlan 4.11). */
@Composable
fun PrivacyPolicyPage(colors: AppColors) {
    val sections = listOf(
        "核心承诺" to "Vime for Android 是一款完全离线的输入法应用。本应用不申请网络权限（INTERNET），不会将你的任何输入内容、剪贴板记录、学习词库或按键统计上传至任何服务器。",
        "端侧语言模型" to "中文 v2 与日文 v6 端侧语言模型直接打包在应用内，所有候选重排、整句生成、纠错与下词联想均在设备 CPU 本地完成。",
        "本地学习与用户词典" to "你确认的词语、读音与常用搭配仅保存在应用私有存储空间中，用于提升后续输入准确率。你可随时在「设置 → 学习与隐私」中清除全部本地学习数据。",
        "剪贴板历史" to "剪贴板历史默认关闭。开启后仅记录最近 24 小时的普通文本及你手动固定的条目；密码管理器标记为敏感（IS_SENSITIVE）的内容会被自动忽略。关闭开关会立即删除所有记录。",
        "按键触控校准" to "仅在本地保存各字母键的统计点击偏移量，用于改善 26 键邻键误触，不保存单次击键序列或输入文本。",
        "开源可审计" to "Vime for Android 以 GPL-3.0-or-later 许可开源，完整源码公开于 GitHub，可供随时审计。",
    )
    Spacer(Modifier.height(8.dp))
    Group(colors) {
        sections.forEachIndexed { index, (title, body) ->
            if (index > 0) RowDivider(colors)
            InfoBlock(title, colors, body)
        }
    }
    Footnote("隐私政策与 Vime iOS 版保持一致。", colors)
}
