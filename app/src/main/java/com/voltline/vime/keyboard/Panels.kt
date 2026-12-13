package com.voltline.vime.keyboard

import com.voltline.vime.app.tr
import com.voltline.vime.app.trFmt

import android.graphics.Paint
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.engine.ChineseLayout
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.EditStep
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.abs
import kotlin.math.roundToInt
import com.voltline.vime.ime.HapticPreset
import com.voltline.vime.ime.KeySoundScheme
import com.voltline.vime.ime.KeyboardTheme
import com.voltline.vime.ime.Panel
import com.voltline.vime.ime.SymbolGroup
import kotlinx.coroutines.launch

/** The emoji search's query and its results, above the letter keys. */
@Composable
fun EmojiSearchStrip(c: KeyboardController, m: Metrics, colors: Palette) {
    Row(Modifier.fillMaxSize().padding(horizontal = m.h(8f)), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.width(m.h(130f)).height(m.v(34f)).clip(RoundedCornerShape(m.v(17f))).background(colors.key).padding(horizontal = m.h(10f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(KeyIcon.Search, colors.secondary, m.v(16f))
            Spacer(Modifier.width(m.h(4f)))
            Text(c.emojiQuery.ifEmpty { tr("搜索表情") }, color = if (c.emojiQuery.isEmpty()) colors.secondary else colors.text,
                fontSize = m.sp(15f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyRow(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            items(c.emojiResults.filter(::drawable)) { emoji ->
                Box(Modifier.width(m.h(44f)).fillMaxHeight().tap(c) { c.insertEmoji(emoji) }, contentAlignment = Alignment.Center) {
                    Text(emoji, fontSize = m.sp(26f))
                }
            }
        }
    }
}

/** The header of the logo's panels: the logo, the title 12 pt after it
 *  (16 pt medium), actions, and ⌃ on its key backing. */
@Composable
private fun PanelHeader(c: KeyboardController, m: Metrics, colors: Palette, title: String, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(m.header).padding(horizontal = m.toolbarInset), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(m.toolbarButton).tap(c) { c.toggleSettings() },
            contentAlignment = Alignment.Center) {
            VimeLogo(colors.accent, m.toolbarButton * 0.82f)
            if (c.prefs.brandGearBadge) BrandGearBadge(m.toolbarButton, colors.board)
        }
        Spacer(Modifier.width(m.h(12f)))
        Text(tr(title), color = colors.text, fontSize = m.sp(16f), fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
        actions()
        Spacer(Modifier.width(m.h(12f)))
        Box(Modifier.size(m.toolbarButton).clip(androidx.compose.foundation.shape.CircleShape).background(colors.key).tap(c) { c.close() },
            contentAlignment = Alignment.Center) { Icon(KeyIcon.ChevronUp, colors.secondary, m.toolbarButton * 0.7f) }
    }
}

/** The logo's panel (KeyboardSettingsPanel): rounded groups 8 pt apart,
 *  12 pt from the sides; each row an icon, its title and its control.
 *  The theme lives in the App, as on iOS. */
@Composable
fun SettingsPanel(c: KeyboardController, m: Metrics, colors: Palette) {
    val prefs = c.prefs
    Column(Modifier.fillMaxWidth().height(m.header + m.planeHeight)) {
        PanelHeader(c, m, colors, "快捷设置")
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!c.editorField.privateInput) Group(colors, Modifier.weight(1f), onTap = { c.feedback(); c.open(Panel.Clipboard) }) {
                    SettingRow(colors, KeyIcon.Clipboard, 44f) { RowLabel("剪贴板历史", colors, FontWeight.Medium) }
                }
                Group(colors, Modifier.weight(1f), onTap = { c.feedback(); c.openAppSettings() }) {
                    SettingRow(colors, KeyIcon.Sliders, 44f) { RowLabel("App 设置", colors) }
                }
            }
            var soundMenu by remember { mutableStateOf(false) }
            var hapticMenu by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Group(colors, Modifier.weight(1f)) {
                    Column {
                        SettingRow(colors, KeyIcon.Speaker, 44f, compact = true) {
                            RowLabel("按键声音", colors, modifier = Modifier.weight(1f))
                            Switch(prefs.keySound, { prefs.keySound = it; if (!it) soundMenu = false }, colors = switchColors(colors))
                        }
                        if (prefs.keySound) {
                            Box(Modifier.fillMaxWidth().padding(start = 12.dp).height(0.5.dp).background(colors.separator))
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 38.dp).tap(c) { soundMenu = !soundMenu }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(tr("声音方案"), color = colors.text.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                Text(tr(prefs.keySoundScheme.title), color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                Spacer(Modifier.width(4.dp))
                                Icon(KeyIcon.UpDown, colors.accent, 11.dp)
                            }
                            if (soundMenu) {
                                val cols = if (c.language == InputLanguage.Japanese) 2 else 3
                                PanelChipGrid(KeySoundScheme.entries, prefs.keySoundScheme, { it.title }, cols, colors) { scheme ->
                                    prefs.keySoundScheme = scheme
                                    c.previewSoundScheme(scheme)
                                }
                            }
                        }
                    }
                }
                if (c.language == InputLanguage.Japanese) Group(colors, Modifier.weight(1f)) {
                    SettingRow(colors, KeyIcon.TextBox, 44f, compact = true) {
                        RowLabel("实时转换", colors, modifier = Modifier.weight(1f))
                        Switch(prefs.liveConversion, { c.setLiveConversion(it) }, colors = switchColors(colors))
                    }
                }
            }
            Group(colors) {
                Column {
                    SettingRow(colors, KeyIcon.Vibration, 46f) {
                        RowLabel("振动", colors)
                        ThinSlider(prefs.haptic, { prefs.haptic = snappedHaptic(it); if (prefs.haptic <= 0f) hapticMenu = false }, colors, Modifier.weight(1f).height(32.dp))
                        Text(hapticDescription(prefs.haptic), color = colors.text.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(56.dp))
                    }
                    if (prefs.haptic > 0f) {
                        Box(Modifier.fillMaxWidth().padding(start = 12.dp).height(0.5.dp).background(colors.separator))
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 38.dp).tap(c) { hapticMenu = !hapticMenu }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("振动风格"), color = colors.text.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                            Text(tr(prefs.hapticPreset.title), color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            Spacer(Modifier.width(4.dp))
                            Icon(KeyIcon.UpDown, colors.accent, 11.dp)
                        }
                        if (hapticMenu) {
                            PanelChipGrid(HapticPreset.entries, prefs.hapticPreset, { it.title }, 3, colors) { preset ->
                                prefs.hapticPreset = preset
                                c.previewHapticPreset(preset)
                            }
                        }
                    }
                }
            }
            Group(colors, onTap = { c.feedback(); c.open(Panel.Edit) }) {
                SettingRow(colors, KeyIcon.Cursor, 44f) {
                    RowLabel("文本编辑", colors, FontWeight.Medium, Modifier.weight(1f))
                    Icon(KeyIcon.ChevronRight, colors.text, 14.dp)
                }
            }
            // 键盘布局: the layout in use, a menu of the language's layouts
            // (KeyboardSettingsPanel.layoutChoices).
            val choices = when (c.language) {
                InputLanguage.Chinese -> ChineseLayout.entries.map { it.title to (c.layout == it) }
                InputLanguage.Korean -> listOf("两套式" to !prefs.koreanTenKey, "天地人" to prefs.koreanTenKey)
                InputLanguage.Japanese -> listOf("罗马字" to !prefs.kanaLayout, "假名九宫格" to prefs.kanaLayout)
            }
            // A popup does not work in the keyboard's window, so the menu opens in place.
            var layoutMenu by remember { mutableStateOf(false) }
            Group(colors) {
                Column {
                    Tile(colors, KeyIcon.Keyboard, "键盘布局", stacked = false) {
                        Row(Modifier.tap(c) { layoutMenu = !layoutMenu }.padding(vertical = 4.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr(choices.firstOrNull { it.second }?.first ?: choices[0].first), color = colors.accent, fontSize = 15.sp,
                                fontWeight = FontWeight.Medium, maxLines = 1)
                            Spacer(Modifier.width(4.dp))
                            Icon(KeyIcon.UpDown, colors.accent, 12.dp)
                        }
                    }
                    if (layoutMenu) choices.forEachIndexed { index, (title, chosen) ->
                        Box(Modifier.fillMaxWidth().padding(start = 12.dp).height(0.5.dp).background(colors.separator))
                        Row(
                            Modifier.fillMaxWidth().height(44.dp).tap(c) {
                                layoutMenu = false
                                when (c.language) {
                                    InputLanguage.Chinese -> c.setChineseLayout(ChineseLayout.entries[index])
                                    InputLanguage.Korean -> c.setKoreanTenKey(index == 1)
                                    InputLanguage.Japanese -> c.setKanaLayout(index == 1)
                                }
                            }.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(24.dp)) { if (chosen) Icon(KeyIcon.Check, colors.accent, 16.dp) }
                            RowLabel(title, colors)
                        }
                    }
                }
            }
            Group(colors) {
                Column {
                    Tile(colors, KeyIcon.Grid, "数字布局", stacked = false) {
                        Segments(c, colors, listOf("九宫格", "全键盘"), if (prefs.nineKeyNumbers) 0 else 1, Modifier.widthIn(min = 110.dp)) {
                            prefs.nineKeyNumbers = it == 0
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(start = 12.dp).height(0.5.dp).background(colors.separator))
                    Tile(colors, KeyIcon.Keyboard, "单手模式", stacked = false) {
                        Segments(c, colors, listOf("关闭", "左", "右"), prefs.oneHanded, Modifier.widthIn(min = 120.dp)) {
                            prefs.oneHanded = it
                            if (it != 0) c.showNotice(if (it == 1) "已切换至左手模式" else "已切换至右手模式")
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(start = 12.dp).height(0.5.dp).background(colors.separator))
                    SettingRow(colors, KeyIcon.UpDown, 52f) {
                        RowLabel("键盘高度", colors)
                        Spacer(Modifier.width(10.dp))
                        ThinSlider(prefs.heightSlider, prefs::adjustHeight, colors, Modifier.weight(1f).height(28.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("${(prefs.keyboardHeightScale * 100).roundToInt()}%", color = colors.secondary, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
            // Only with more than one language on, as iOS's showsInputLanguage.
            val enabled = prefs.enabledLanguages
            if (enabled.size > 1) Group(colors) {
                SettingRow(colors, KeyIcon.Globe, 48f) {
                    RowLabel("输入语言", colors, modifier = Modifier.weight(1f))
                    Segments(c, colors, enabled.map { it.title }, enabled.indexOf(c.language).coerceAtLeast(0)) {
                        c.chooseLanguage(enabled[it])
                    }
                }
            }
        }
    }
}

@Composable
private fun RowLabel(text: String, colors: Palette, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier) {
    Text(tr(text), color = colors.text, fontSize = 15.sp, fontWeight = weight, maxLines = 1, softWrap = false, modifier = modifier)
}

@Composable
private fun <T> PanelChipGrid(
    values: List<T>,
    selected: T,
    title: (T) -> String,
    columns: Int,
    colors: Palette,
    onSelect: (T) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (row in values.chunked(columns)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (item in row) {
                    val chosen = item == selected
                    Box(
                        Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (chosen) colors.accent else colors.text.copy(alpha = 0.08f))
                            .pointerInput(item) { detectTapGestures { onSelect(item) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            tr(title(item)),
                            color = if (chosen) Color.White else colors.text,
                            fontSize = 13.sp,
                            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** HapticIntensity: 关闭, 中 · 60%, 强 · 100%, or a bare percentage. */
@Composable
private fun hapticDescription(value: Float): String {
    val percent = (value * 100).roundToInt()
    return when {
        percent == 0 -> tr("关闭")
        abs(value - 0.6f) < 1e-4f -> trFmt("中 · %d%%", percent)
        abs(value - 1f) < 1e-4f -> trFmt("强 · %d%%", percent)
        else -> "$percent%"
    }
}

/** Stops at 关闭, 中 and 强 within four points, as the App's slider does. */
private fun snappedHaptic(value: Float): Float =
    listOf(0f, 0.6f, 1f).minBy { abs(it - value) }.takeIf { abs(it - value) <= 0.04f } ?: value

/** iOS's slider: a thin track and a round white thumb. */
@Composable
private fun ThinSlider(value: Float, onChange: (Float) -> Unit, colors: Palette, modifier: Modifier) {
    val update by androidx.compose.runtime.rememberUpdatedState(onChange)
    androidx.compose.foundation.Canvas(
        modifier.pointerInput(Unit) {
            val pick = { x: Float -> update((x / size.width).coerceIn(0f, 1f)) }
            awaitEachGesture {
                val down = awaitFirstDown()
                pick(down.position.x)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.consume()
                    pick(change.position.x)
                }
            }
        },
    ) {
        val track = 4.dp.toPx()
        val thumb = size.height * 0.42f
        val y = size.height / 2
        val x = thumb + (size.width - 2 * thumb) * value
        drawRoundRect(colors.utility, androidx.compose.ui.geometry.Offset(0f, y - track / 2), androidx.compose.ui.geometry.Size(size.width, track), androidx.compose.ui.geometry.CornerRadius(track))
        drawRoundRect(colors.accent, androidx.compose.ui.geometry.Offset(0f, y - track / 2), androidx.compose.ui.geometry.Size(x, track), androidx.compose.ui.geometry.CornerRadius(track))
        drawCircle(Color.Black.copy(alpha = 0.2f), thumb, androidx.compose.ui.geometry.Offset(x, y + 1.dp.toPx()))
        drawCircle(Color.White, thumb, androidx.compose.ui.geometry.Offset(x, y))
    }
}

@Composable
private fun switchColors(colors: Palette) = SwitchDefaults.colors(
    checkedTrackColor = colors.accent, checkedThumbColor = Color.White,
    uncheckedTrackColor = colors.utility, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
)

/** A rounded group on the key colour (KeyboardSettingsPanel.group). */
@Composable
private fun Group(colors: Palette, modifier: Modifier = Modifier.fillMaxWidth(), onTap: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val base = modifier.clip(RoundedCornerShape(14.dp)).background(colors.key)
    Box(if (onTap != null) base.pointerInput(onTap) { detectTapGestures { onTap() } } else base) { content() }
}

/** An icon (21 pt in a 24 pt column) then the row's content, 8 pt top and
 *  bottom and 14 pt (12 when compact) at the sides. */
@Composable
private fun SettingRow(
    colors: Palette, icon: KeyIcon, minHeight: Float, compact: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val side = if (compact) 12.dp else 14.dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = minHeight.dp).padding(horizontal = side, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) { Icon(icon, colors.text, 21.dp) }
        Spacer(Modifier.width(if (compact) 8.dp else 10.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)) { content() }
    }
}

/** An icon and title over (or, alone in its row, beside) a control. */
@Composable
private fun Tile(colors: Palette, icon: KeyIcon, title: String, stacked: Boolean, control: @Composable () -> Unit) {
    val heading = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, colors.text, 17.dp)
            Spacer(Modifier.width(8.dp))
            RowLabel(title, colors)
        }
    }
    val padding = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp)
    if (stacked) Column(padding, verticalArrangement = Arrangement.spacedBy(8.dp)) { heading(); control() }
    else Row(padding, verticalAlignment = Alignment.CenterVertically) { heading(); Spacer(Modifier.weight(1f)); control() }
}

/** A segmented control: the chosen segment tinted with the accent and its title in it. */
@Composable
private fun Segments(c: KeyboardController, colors: Palette, titles: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.height(32.dp).clip(RoundedCornerShape(9.dp)).background(colors.text.copy(alpha = 0.06f)).padding(2.dp)) {
        titles.forEachIndexed { index, title ->
            val chosen = index == selected
            Box(
                Modifier.fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(if (chosen) colors.accent.copy(alpha = 0.16f) else Color.Transparent)
                    .tap(c) { onSelect(index) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr(title), color = if (chosen) colors.accent else colors.text, fontSize = 13.sp, maxLines = 1,
                    fontWeight = if (chosen) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}

/** ClipboardHistoryPanel: its own header (‹ back to quick settings, the
 *  title, 清空), the retention line, then cards under 已固定 / 最近 once
 *  anything is pinned. A card types its text; the pin keeps it past a day. */
@Composable
fun ClipboardPanel(c: KeyboardController, m: Metrics, colors: Palette) {
    val entries = c.clipboardEntries
    val pinned = entries.filter { it.pinned }
    val recent = entries.filter { !it.pinned }
    val faded = colors.text.copy(alpha = 0.55f)
    Column(Modifier.fillMaxWidth().height(m.header + m.planeHeight).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(m.header), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(minOf(36.dp, m.header - 8.dp)).clip(androidx.compose.foundation.shape.CircleShape).background(colors.key)
                .tap(c) { c.open(Panel.Settings) }, contentAlignment = Alignment.Center) { Icon(KeyIcon.ChevronLeft, colors.text, 18.dp) }
            Spacer(Modifier.width(12.dp))
            Text(tr("剪贴板历史"), color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
            Box(Modifier.width(50.dp).fillMaxHeight().tap(c) { if (recent.isNotEmpty()) c.clearClipboard() }, contentAlignment = Alignment.Center) {
                Text(tr("清空"), color = if (recent.isNotEmpty()) colors.accent else colors.accent.copy(alpha = 0.35f), fontSize = 15.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
            FitText(tr(c.clipboardNotice ?: "最近 24 小时 · 固定的条目不过期 · 仅本机保存"), faded, 12.sp, 0.8f, textAlign = TextAlign.Start)
        }
        if (entries.isEmpty()) Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Icon(KeyIcon.Clipboard, colors.text.copy(alpha = 0.35f), 32.dp)
            Spacer(Modifier.height(8.dp))
            Text(tr(if (c.prefs.clipboardHistory) "暂无剪贴板历史\n近期复制的文字会保留在这里" else "请先在 Vime App 开启剪贴板功能"), color = faded, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        } else LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            fun section(title: String, list: List<com.voltline.vime.ime.ClipboardEntry>) {
                if (pinned.isNotEmpty() && list.isNotEmpty()) item(key = title) {
                    Text(tr(title), color = faded, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 6.dp))
                }
                items(list, key = { it.id }) { entry -> ClipboardCard(c, colors, entry, faded) }
            }
            section("已固定", pinned)
            section("最近", recent)
        }
    }
}

@Composable
private fun ClipboardCard(c: KeyboardController, colors: Palette, entry: com.voltline.vime.ime.ClipboardEntry, faded: Color) {
    val age = System.currentTimeMillis() - entry.time
    val time = when {
        entry.pinned -> "已固定"
        age < 60_000 -> tr("刚刚")
        age < 3_600_000 -> trFmt("%d 分钟前", age / 60_000)
        else -> java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(entry.time))
    }
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(colors.key).tap(c) { c.pasteEntry(entry) }) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 12.dp)) {
            Text(entry.text.take(240), color = colors.text, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 30.dp))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(time, color = faded, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(tr("点击输入"), color = faded, fontSize = 12.sp)
                Spacer(Modifier.width(6.dp))
                Icon(KeyIcon.ChevronRight, faded, 12.dp)
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp).spokenLabel(if (entry.pinned) "取消固定" else "固定").tap(c) { c.pinEntry(entry) }, contentAlignment = Alignment.Center) {
            Icon(if (entry.pinned) KeyIcon.PinOn else KeyIcon.Pin, if (entry.pinned) colors.accent else colors.text.copy(alpha = 0.4f), 16.dp)
        }
    }
}

/** 文本编辑 (KeyboardEditPanel): five columns on three rows, the caret pad
 *  on the left and the editing keys on the right; arrows, word steps and
 *  ⌫ repeat while held. Unlike iOS it also copies, cuts, selects all and
 *  extends a selection (选择). */
@Composable
fun EditPanel(c: KeyboardController, m: Metrics, colors: Palette, overlay: KeyOverlay) {
    Column(Modifier.fillMaxWidth()) {
        PanelHeader(c, m, colors, "文本编辑")
        Plane(editPlane(c), m, colors, overlay, { sound: com.voltline.vime.ime.KeySound -> c.feedback(sound) })
    }
}

fun editPlane(c: KeyboardController): List<Placed> {
    val spacing = 6f
    val left = 8f
    val unitW = (440f - 2 * left - 4 * spacing) / 5
    val unitH = (Metrics.PLANE_HEIGHT - 4f - 8f - 2 * spacing) / 3
    fun key(column: Int, row: Int, span: Int, label: String = "", icon: KeyIcon? = null, utility: Boolean = false,
            repeats: Boolean = false, sound: com.voltline.vime.ime.KeySound = com.voltline.vime.ime.KeySound.Standard,
            accent: Boolean = false, dimmed: Boolean = false, action: () -> Unit) =
        Placed(left + column * (unitW + spacing), 4f + row * (unitH + spacing), span * unitW + (span - 1) * spacing, unitH,
            KeySpec(label = label, icon = icon, utility = utility, repeats = repeats, fontSize = 15f, sound = sound,
                accent = accent, dimmed = dimmed, radius = 10f, stacked = span == 1 && label.isNotEmpty(), onTap = action))
    // Android only (docs/iOSDeviations.md): 全选, 复制, 剪切 and 选择 have the
    // field act on its whole selection; with 选择 on the caret keys extend it.
    val none = !c.hasSelection || c.editorField.password
    return listOf(
        key(0, 0, 1, "行首", KeyIcon.LineStart) { c.editStep(EditStep.LineStart) },
        key(1, 0, 1, icon = KeyIcon.ArrowUp, repeats = true) { c.moveCaret(KeyEvent.KEYCODE_DPAD_UP) },
        key(2, 0, 1, "行尾", KeyIcon.LineEnd) { c.editStep(EditStep.LineEnd) },
        key(3, 0, 1, "复制", KeyIcon.Copy, utility = true, dimmed = none) { c.copySelection() },
        key(4, 0, 1, icon = KeyIcon.Backspace, utility = true, repeats = true, sound = com.voltline.vime.ime.KeySound.Delete) { c.backspace() },
        key(0, 1, 1, icon = KeyIcon.ArrowLeft, repeats = true) { c.moveCaret(KeyEvent.KEYCODE_DPAD_LEFT) },
        key(1, 1, 1, icon = KeyIcon.ArrowDown, repeats = true) { c.moveCaret(KeyEvent.KEYCODE_DPAD_DOWN) },
        key(2, 1, 1, icon = KeyIcon.ArrowRight, repeats = true) { c.moveCaret(KeyEvent.KEYCODE_DPAD_RIGHT) },
        key(3, 1, 1, "剪切", KeyIcon.Cut, utility = true, dimmed = none) { c.cutSelection() },
        key(4, 1, 1, icon = KeyIcon.Return, utility = true, sound = com.voltline.vime.ime.KeySound.Return) { c.newline() },
        key(0, 2, 1, "前一词", KeyIcon.WordLeft, repeats = true) { c.editStep(EditStep.WordLeft) },
        key(1, 2, 1, "后一词", KeyIcon.WordRight, repeats = true) { c.editStep(EditStep.WordRight) },
        key(2, 2, 1, "选择", KeyIcon.Select, accent = c.selecting) { c.toggleSelecting() },
        key(3, 2, 1, "全选", KeyIcon.SelectAll, utility = true) { c.selectAll() },
        key(4, 2, 1, "粘贴", KeyIcon.Paste, utility = true) { c.paste() },
    )
}

/** KeyboardNumberSymbolRail: a scrolling column on the utility colour,
 *  about 4¼ items in view, hairlines between them, the highlighted item
 *  (the syllable Rime reads) in the accent. */
@Composable
private fun BoxScope.Rail(
    c: KeyboardController, m: Metrics, colors: Palette, entries: List<String>, x: Float, width: Float,
    highlighted: String?, onSelect: (String) -> Unit,
) {
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(entries) { list.scrollToItem(0) }
    val item = maxOf(30f, RAIL_HEIGHT / 4.25f)
    LazyColumn(
        Modifier.offset(m.h(x), m.v(railTop)).width(m.h(width)).height(m.v(RAIL_HEIGHT))
            .clip(RoundedCornerShape(m.h(KEY_RADIUS))).background(colors.utility),
        state = list,
    ) {
        items(entries.size) { index ->
            val entry = entries[index]
            Box(Modifier.fillMaxWidth().height(m.v(item)).tap(c) { onSelect(entry) }, contentAlignment = Alignment.Center) {
                FitText(if (entry == "编辑 ↗") tr(entry) else entry, if (entry == highlighted) colors.accent else colors.text, m.sp(minOf(19f, 17f * m.scale) / minOf(m.scale, 1.1f)), 0.5f,
                    Modifier.padding(horizontal = 4.dp))
                Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp).fillMaxWidth().height(0.5.dp)
                    .background(colors.text.copy(alpha = 0.12f)))
            }
        }
    }
}

/** The nine-key rail: the syllables the digits can start with while typing,
 *  punctuation otherwise. */
@Composable
fun BoxScope.NineKeyRail(c: KeyboardController, m: Metrics, colors: Palette) {
    val syllables = if (c.composing) c.state.syllables else emptyList()
    val entries = if (c.composing) syllables else nineKeyPunctuation
    Rail(c, m, colors, entries, Metrics.gridX[0], Metrics.gridW[0], if (c.composing) c.state.syllable else null) { entry ->
        if (syllables.isEmpty()) c.literal(entry) else c.chooseSyllable(entry)
    }
}

/** The number pad's rail: user-editable symbols with an "编辑 ↗" entry at the end. */
@Composable
fun BoxScope.OperatorRail(c: KeyboardController, m: Metrics, colors: Palette) {
    val entries = if (c.editorField.phone) listOf("-", "(", ")", ",", ";") else c.prefs.numberRailSymbols + "编辑 ↗"
    Rail(c, m, colors, entries, Metrics.numberX[0], Metrics.numberW[0], "编辑 ↗") { entry ->
        if (entry == "编辑 ↗") c.openAppSettings("NumberSymbols") else c.literal(entry)
    }
}

private val nineKeyPunctuation = listOf("，", "。", "？", "！", "、", "：", "；", "…", "～", "“", "”")
