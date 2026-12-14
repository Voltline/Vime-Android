package com.voltline.vime.app

import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.voltline.vime.BuildConfig
import com.voltline.vime.engine.ChineseLayout
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.ime.ClipboardStore
import com.voltline.vime.ime.KeyboardPrefs
import com.voltline.vime.keyboard.Icon
import com.voltline.vime.keyboard.KeyIcon
import com.voltline.vime.keyboard.VimeLogo
import org.json.JSONObject

private data class Destination(val page: Page, val detail: String, val tint: Color,
                               val icon: KeyIcon? = null, val glyph: String = "")

@Composable
internal fun SettingsPage(prefs: KeyboardPrefs, setup: SetupState, colors: AppColors, open: (Page) -> Unit) {
    LaunchedEffect(prefs) { prefs.reload() }
    val locale = LocalAppLocale.current
    val layouts = prefs.enabledLanguages.joinToString(" · ") {
        translate(when (it) {
            InputLanguage.Japanese -> if (prefs.kanaLayout) "假名九宫格" else "罗马字"
            InputLanguage.Chinese -> ChineseLayout.of(prefs.layout).title
            InputLanguage.Korean -> if (prefs.koreanTenKey) "天地人" else "两套式"
        }, locale)
    }
    val haptic = when (prefs.haptic) {
        0f -> tr("关闭")
        0.6f -> tr("中")
        1f -> tr("强")
        else -> hapticDescription(prefs.haptic, locale)
    }
    val tiles = listOf(
        Destination(Page.InputMethods, layouts, Color(0xFF009EBB), KeyIcon.Globe),
        Destination(Page.Conversion, tr(if (prefs.phraseSuggestions) "下一词联想 开" else "下一词联想 关"),
            colors.tint, glyph = when { prefs.japaneseInputEnabled -> "あ"; prefs.chineseInputEnabled -> "中"; else -> "한" }),
        Destination(Page.UserDict, tr("姓名、词语与短语"), Color(0xFFEC8700), KeyIcon.TextBox),
        Destination(Page.Feel, tr("振动") + " " + haptic + " · " + tr(if (prefs.nineKeyNumbers) "九宫格" else "全键盘"),
            Color(0xFF009C92), KeyIcon.Keyboard),
        Destination(Page.NumberSymbols, trFmt(if (prefs.autoPairBrackets) "%d 个常用 · 自动配对开" else "%d 个常用 · 自动配对关",
            prefs.numberRailSymbols.size), Color(0xFF5856D6), glyph = "#"),
        Destination(Page.Clipboard, tr(if (prefs.clipboardHistory) "自动读取已开启" else "自动读取已关闭"),
            Color(0xFF757580), KeyIcon.Clipboard),
    )

    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        val stacked = LocalDensity.current.fontScale > 1.3f || maxWidth < 308.dp
        Column {
            UpdateCard(colors)
            StatusCard(prefs, setup, stacked, open)
            SectionTitle("常用开关", colors)
            Group(colors) {
                QuickToggle("下一词联想", "确认文字后建议接下来的词", KeyIcon.TextBox,
                    prefs.phraseSuggestions, colors) { prefs.phraseSuggestions = it }
                RowDivider(colors)
                QuickToggle("按键声音", "按键时播放声音", KeyIcon.Speaker, prefs.keySound, colors) { prefs.keySound = it }
                RowDivider(colors)
                ClipboardToggle(prefs, colors)
            }
            SectionTitle("更多设置", colors)
            for (row in tiles.chunked(if (stacked) 1 else 2)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (tile in row) {
                        Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 118.dp)
                            .clip(RoundedCornerShape(20.dp)).background(colors.card)
                            .clickable(role = Role.Button) { open(tile.page) }.padding(16.dp)) {
                            Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(tile.tint),
                                contentAlignment = Alignment.Center) {
                                if (tile.icon != null) Icon(tile.icon, Color.White, 21.dp)
                                else Text(tile.glyph, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(tr(tile.page.title), color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(tile.detail, color = colors.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
            Group(colors) {
                LinkRow("学习与隐私", colors) { open(Page.Privacy) }
                RowDivider(colors)
                LinkRow("启用指南", colors) { open(Page.Guide) }
                RowDivider(colors)
                LinkRow("界面语言", colors, value = AppLocale.fromCode(prefs.appLanguage).label) { open(Page.AppLanguage) }
                RowDivider(colors)
                LinkRow("引擎与日志", colors) { open(Page.EngineLog) }
                if (BuildConfig.DEBUG) {
                    RowDivider(colors)
                    LinkRow("问题诊断", colors) { open(Page.Diagnostics) }
                }
                RowDivider(colors)
                LinkRow("关于 Vime", colors, value = BuildConfig.VERSION_NAME) { open(Page.About) }
            }
        }
    }
}

@Composable
private fun StatusCard(prefs: KeyboardPrefs, setup: SetupState, stacked: Boolean, open: (Page) -> Unit) {
    val context = LocalContext.current
    val running = setup.enabled && setup.selected
    val blue = Color(0xFF1965DF)
    val white = Color.White
    val detail = if (!running) tr(if (setup.enabled) "也可以在打字时点导航栏的键盘按钮切换" else "进入“屏幕键盘”列表，打开 Vime")
        else if (prefs.lastKeyboardUse == 0L) tr("当前键盘是 Vime")
        else {
            val minutes = (System.currentTimeMillis() - prefs.lastKeyboardUse).coerceAtLeast(0) / 60000
            when {
                minutes == 0L -> tr("刚刚使用过")
                minutes < 60 -> trFmt("%d 分钟前使用过", minutes)
                minutes < 1440 -> trFmt("%d 小时前使用过", minutes / 60)
                else -> trFmt("%d 天前使用过", minutes / 1440)
            }
        }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(blue).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(white.copy(alpha = .18f)),
                contentAlignment = Alignment.Center) {
                if (running) VimeLogo(white, 32.dp) else Icon(KeyIcon.Keyboard, white, 26.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(tr(when { running -> "键盘运行正常"; setup.enabled -> "已启用，尚未切换"; else -> "还没启用键盘" }),
                    color = white, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(detail, color = white.copy(alpha = .92f), fontSize = 13.sp)
            }
        }
        if (running) {
            var counts by remember { mutableStateOf<JSONObject?>(null) }
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            DisposableEffect(lifecycle) {
                var generation = 0
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        val request = ++generation
                        loadSettingsSummary(context) { if (request == generation) counts = it }
                    }
                }
                lifecycle.addObserver(observer)
                onDispose { generation++; lifecycle.removeObserver(observer) }
            }
            val ja = prefs.japaneseInputEnabled
            val layout = ChineseLayout.of(prefs.layout)
            val model = if (ja) prefs.japaneseRanking else prefs.chineseInputEnabled &&
                !layout.shapeCode && layout != ChineseLayout.Jyutping && prefs.chineseLanguageModel
            val status = tr(when {
                !model -> "词典排序"
                counts?.optBoolean("paused") == true -> "已暂停"
                counts?.optBoolean(if (ja) "ja" else "zh") == true -> "已开启"
                prefs.lastKeyboardUse == 0L -> "待使用"
                else -> "待加载"
            })
            val learned = counts?.optInt("learned", -1) ?: -1
            val dictionary = counts?.optInt("dictionary", -1) ?: -1
            val stats = listOf(Triple("智能排序", status, Page.Conversion),
                Triple("已学习", if (learned < 0) "—" else trFmt("%d 个", learned), Page.LearnedWords),
                Triple("用户词典", if (dictionary < 0) "—" else trFmt("%d 条", dictionary), Page.UserDict))
            for (row in stats.chunked(if (stacked) 1 else 3)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((title, value, page) in row) {
                        Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp))
                            .background(white.copy(alpha = .16f)).clickable(role = Role.Button) { open(page) }
                            .padding(horizontal = 10.dp, vertical = 10.dp)) {
                            Text(tr(title), color = white.copy(alpha = .92f), fontSize = 12.sp)
                            Text(value, color = white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            Button(onClick = {
                if (setup.enabled) context.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
                else context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = white, contentColor = blue)) {
                Text(tr(if (setup.enabled) "切换到 Vime" else "打开系统设置"))
            }
            TextButton({ open(Page.Guide) }, Modifier.fillMaxWidth()) { Text(tr("启用指南"), color = white) }
        }
    }
}

@Composable
private fun QuickToggle(title: String, detail: String, icon: KeyIcon, value: Boolean, colors: AppColors,
                        change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = change)
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, colors.tint, 22.dp)
        Column(Modifier.weight(1f)) {
            Text(tr(title), color = colors.text, fontSize = 17.sp)
            Text(tr(detail), color = colors.secondary, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Switch(value, null, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759),
            checkedThumbColor = Color.White, uncheckedTrackColor = colors.fill, uncheckedThumbColor = Color.White))
    }
}

@Composable
internal fun ClipboardToggle(prefs: KeyboardPrefs, colors: AppColors) {
    val context = LocalContext.current
    var confirming by remember { mutableStateOf<Boolean?>(null) }
    fun disable() {
        ClipboardStore(context).use { it.clearAll() }
        prefs.clipboardHistory = false
    }
    QuickToggle("自动读取剪贴板", "复制的文字出现在候选栏", KeyIcon.Clipboard, prefs.clipboardHistory, colors) { enable ->
        if (enable || ClipboardStore(context).use { it.entries().any { row -> row.pinned } }) confirming = enable
        else disable()
    }
    confirming?.let { enable ->
        AlertDialog(onDismissRequest = { confirming = null },
            title = { Text(tr(if (enable) "开启自动读取剪贴板？" else "关闭后将删除全部剪贴板记录")) },
            text = { Text(tr(if (enable) "键盘显示时会读取你复制的文本，可能包含敏感信息。最近 24 小时的记录和你固定的条目仅保存在本机，不上传；密码管理器标记为敏感的内容不会记录。关闭功能会删除全部记录。" else "固定的条目也会被删除。")) },
            dismissButton = { TextButton({ confirming = null }) { Text(tr("取消")) } },
            confirmButton = { TextButton({
                if (enable) prefs.clipboardHistory = true else disable()
                confirming = null
            }) { Text(tr(if (enable) "了解并开启" else "关闭并删除")) } })
    }
}
