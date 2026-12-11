package com.voltline.vime.keyboard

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
import com.voltline.vime.engine.KeyboardLayout
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.EditStep
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.abs
import kotlin.math.roundToInt
import com.voltline.vime.ime.KeyboardTheme
import com.voltline.vime.ime.Panel
import com.voltline.vime.ime.SymbolGroup
import kotlinx.coroutines.launch

private val glyphs = Paint()
private val glyphCache = HashMap<String, Boolean>()

/** Emoji this device's font draws (KeyboardEmojiAvailability on iOS). */
private fun drawable(text: String) = glyphCache.getOrPut(text) { glyphs.hasGlyph(text) }

@Composable
private fun BarKey(
    c: KeyboardController, m: Metrics, colors: Palette, label: String?, icon: KeyIcon? = null,
    accent: Boolean = false, width: Float = 63f, onTap: () -> Unit,
) {
    Box(
        Modifier.width(m.h(width)).height(m.v(KEY_H)).clip(RoundedCornerShape(KEY_RADIUS.dp))
            .background(if (accent) colors.accent else colors.utility).tap(c, action = onTap),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (accent) colors.onAccent else colors.text
        if (icon != null) Icon(icon, tint, m.v(24f)) else Text(label.orEmpty(), color = tint, fontSize = m.sp(17f))
    }
}

private const val KEY_H = 46.5f

@Composable
private fun Tabs(c: KeyboardController, m: Metrics, colors: Palette, titles: List<String>, selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    LazyRow(modifier, verticalAlignment = Alignment.CenterVertically) {
        items(titles.size) { index ->
            Box(
                Modifier.padding(horizontal = m.h(2f)).height(m.v(32f)).clip(RoundedCornerShape(m.v(16f)))
                    .background(if (index == selected) colors.key else Color.Transparent)
                    .tap(c) { onSelect(index) }.padding(horizontal = m.h(10f)),
                contentAlignment = Alignment.Center,
            ) { Text(titles[index], color = if (index == selected) colors.accent else colors.text, fontSize = m.sp(16f), maxLines = 1) }
        }
    }
}

/** 符号: groups of KeyboardSymbolCatalog, 常用 first, seven to a row. */
@Composable
fun SymbolsPanel(c: KeyboardController, m: Metrics, colors: Palette) {
    val groups = c.catalogs?.symbols.orEmpty()
    var selected by remember { mutableIntStateOf(0) }
    val group = groups.getOrNull(selected)
    Column(Modifier.fillMaxWidth().height(m.header + m.planeHeight)) {
        Tabs(c, m, colors, groups.map(SymbolGroup::name), selected, Modifier.fillMaxWidth().height(m.header).padding(horizontal = m.h(6f))) { selected = it }
        // Five rows of seven; ABC and ⌫ hold the last row's corners, and the
        // grid scrolls beneath them.
        val row = m.v(225.5f / 5)
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = m.h(2.5f))) {
            LazyVerticalGrid(GridCells.Fixed(7), Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = row)) {
                items(group?.items.orEmpty()) { symbol ->
                    SymbolCell(c, m, colors, symbol, c.catalogs?.symbolVariants?.get(symbol).orEmpty(), row)
                }
            }
            val cell = m.width / 7 - m.h(5f)
            Box(Modifier.align(Alignment.BottomStart).padding(m.h(2.5f)).size(cell, row - m.h(5f)).clip(RoundedCornerShape(KEY_RADIUS.dp))
                .background(colors.accent).tap(c) { c.close() }, contentAlignment = Alignment.Center) {
                Text("ABC", color = colors.onAccent, fontSize = m.sp(16f))
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(m.h(2.5f)).size(cell, row - m.h(5f)).clip(RoundedCornerShape(KEY_RADIUS.dp))
                .background(colors.utility).tap(c) { c.backspace() }, contentAlignment = Alignment.Center) {
                Icon(KeyIcon.Backspace, colors.text, m.v(22f))
            }
        }
    }
}

@Composable
private fun SymbolCell(c: KeyboardController, m: Metrics, colors: Palette, symbol: String, variants: List<String>, row: androidx.compose.ui.unit.Dp) {
    var showing by remember { mutableStateOf(false) }
    Box(
        Modifier.padding(m.h(2.5f)).height(row - m.h(5f)).clip(RoundedCornerShape(KEY_RADIUS.dp)).background(colors.key)
            .pointerInput(symbol) {
                detectTapGestures(
                    onPress = { c.feedback() },
                    onLongPress = { if (variants.isNotEmpty()) showing = true },
                    onTap = { c.literal(symbol) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = colors.text, fontSize = m.sp(if (symbol.length > 2) 14f else 20f), maxLines = 1)
    }
    if (showing) VariantsRow(c, m, colors, listOf(symbol) + variants) { showing = false }
}

/** A held symbol's or emoji's other forms, chosen with a tap. */
@Composable
private fun VariantsRow(c: KeyboardController, m: Metrics, colors: Palette, values: List<String>, dismiss: () -> Unit) {
    androidx.compose.ui.window.Popup(alignment = Alignment.TopCenter, offset = androidx.compose.ui.unit.IntOffset(0, -140), onDismissRequest = dismiss) {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(if (colors.dark) colors.pressed else Color.White).padding(4.dp)) {
            for (value in values) Box(
                Modifier.size(m.h(44f)).tap(c) { c.literal(value); dismiss() },
                contentAlignment = Alignment.Center,
            ) { Text(value, color = colors.text, fontSize = m.sp(26f)) }
        }
    }
}

/** 表情 and 颜文字: group tabs, a grid that scrolls sideways, and
 *  ABC · 表情/颜文字 · search · ⌫ below, as on iOS. */
@Composable
fun EmojiPanel(c: KeyboardController, m: Metrics, colors: Palette) {
    val catalogs = c.catalogs
    var kaomoji by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val groups = remember(catalogs) {
        catalogs?.emoji.orEmpty().map { SymbolGroup(it.name, it.items.filter(::drawable)) }.filter { it.items.isNotEmpty() }
    }
    val shown = if (kaomoji) catalogs?.kaomoji.orEmpty() else groups
    val rows = if (kaomoji) 4 else 5
    // Each group starts a new column, so its first item is where its tab scrolls.
    val padded = remember(shown, rows) {
        val items = mutableListOf<String?>()
        val starts = mutableListOf<Int>()
        for (group in shown) {
            starts += items.size
            items += group.items
            while (items.size % rows != 0) items += null
        }
        items to starts
    }
    val (items, starts) = padded
    val current by remember(starts) { androidx.compose.runtime.derivedStateOf { starts.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceAtLeast(0) } }
    var toned by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().height(m.header + m.planeHeight)) {
        Tabs(c, m, colors, shown.map { it.name }, current, Modifier.fillMaxWidth().height(m.header).padding(horizontal = m.h(6f))) { index ->
            scope.launch { grid.scrollToItem(starts[index]) }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            androidx.compose.foundation.lazy.grid.LazyHorizontalGrid(
                androidx.compose.foundation.lazy.grid.GridCells.Fixed(rows), Modifier.fillMaxSize().padding(horizontal = m.h(4f)), state = grid,
            ) {
                items(items.size) { index ->
                    val item = items[index]
                    val tones = if (kaomoji || item == null) emptyList() else catalogs?.tones?.get(item).orEmpty()
                    Box(
                        Modifier.width(m.h(if (kaomoji) 108f else 47.5f)).fillMaxHeight().pointerInput(item) {
                            if (item != null) detectTapGestures(
                                onPress = { c.feedback() },
                                onLongPress = { if (tones.isNotEmpty()) toned = item },
                                onTap = { c.literal(item) },
                            )
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item != null) Text(item, color = colors.text, fontSize = m.sp(if (kaomoji) 14f else 27f), maxLines = 1, overflow = TextOverflow.Clip)
                    }
                }
            }
            val base = toned
            if (base != null) Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = m.v(6f)).clip(RoundedCornerShape(10.dp))
                    .background(if (colors.dark) colors.pressed else Color.White).padding(4.dp),
            ) {
                for (form in catalogs?.tones?.get(base).orEmpty()) Box(
                    Modifier.size(m.h(46f)).tap(c) { c.literal(form); toned = null }, contentAlignment = Alignment.Center,
                ) { Text(form, fontSize = m.sp(28f)) }
                Box(Modifier.size(m.h(46f)).tap(c) { toned = null }, contentAlignment = Alignment.Center) { Icon(KeyIcon.Close, colors.text, m.v(20f)) }
            }
        }
        Row(Modifier.fillMaxWidth().height(m.v(56f)).padding(horizontal = m.h(5f)), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(m.h(7f))) {
            BarKey(c, m, colors, "ABC", accent = true) { c.close() }
            Row(Modifier.weight(1f).height(m.v(KEY_H)).clip(RoundedCornerShape(m.v(KEY_H / 2))).background(colors.utility).padding(m.v(3f))) {
                for ((title, value) in listOf("表情" to false, "颜文字" to true)) Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(m.v(KEY_H / 2))).background(if (kaomoji == value) colors.key else Color.Transparent)
                        .tap(c) { if (kaomoji != value) { kaomoji = value; toned = null; scope.launch { grid.scrollToItem(0) } } },
                    contentAlignment = Alignment.Center,
                ) { Text(title, color = colors.text, fontSize = m.sp(15f)) }
            }
            BarKey(c, m, colors, null, KeyIcon.Search, width = 52f) { c.open(Panel.EmojiSearch) }
            BarKey(c, m, colors, null, KeyIcon.Backspace, width = 52f) { c.backspace() }
        }
    }
}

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
            Text(c.emojiQuery.ifEmpty { "搜索表情" }, color = if (c.emojiQuery.isEmpty()) colors.secondary else colors.text,
                fontSize = m.sp(15f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyRow(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            items(c.emojiResults.filter(::drawable)) { emoji ->
                Box(Modifier.width(m.h(44f)).fillMaxHeight().tap(c) { c.literal(emoji) }, contentAlignment = Alignment.Center) {
                    Text(emoji, fontSize = m.sp(26f))
                }
            }
        }
    }
}

/** The header of the logo's panels: the logo, a title, actions, and ⌃. */
@Composable
private fun PanelHeader(c: KeyboardController, m: Metrics, colors: Palette, title: String, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(m.header).padding(horizontal = m.toolbarInset), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(m.toolbarButton).clip(androidx.compose.foundation.shape.CircleShape).tap(c) { c.toggleSettings() },
            contentAlignment = Alignment.Center) { VimeLogo(colors.accent, m.toolbarButton * 0.82f) }
        Spacer(Modifier.width(m.h(10f)))
        Text(title, color = colors.text, fontSize = m.sp(18f), modifier = Modifier.weight(1f), maxLines = 1)
        actions()
        Box(Modifier.size(m.v(34f)).clip(androidx.compose.foundation.shape.CircleShape).background(colors.key).tap(c) { c.close() },
            contentAlignment = Alignment.Center) { Icon(KeyIcon.ChevronUp, colors.text, m.v(24f)) }
    }
}

/** The logo's panel: iOS's quick settings. */
@Composable
fun SettingsPanel(c: KeyboardController, m: Metrics, colors: Palette) {
    val prefs = c.prefs
    Column(Modifier.fillMaxWidth().height(m.header + m.planeHeight)) {
        PanelHeader(c, m, colors, "快捷设置")
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = m.h(12f)).padding(bottom = m.v(8f)),
            verticalArrangement = Arrangement.spacedBy(m.v(8f)),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(m.h(8f))) {
                Tile(c, m, colors, "剪贴板历史", Modifier.weight(1f)) { c.open(Panel.Clipboard) }
                Tile(c, m, colors, "App 设置", Modifier.weight(1f)) { c.openAppSettings() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(m.h(8f))) {
                Card(m, colors, Modifier.weight(1f)) {
                    SettingRow(m, colors, "按键声音") { Switch(prefs.keySound, { prefs.keySound = it }, colors = switchColors(colors)) }
                }
                if (c.language == InputLanguage.Japanese) Card(m, colors, Modifier.weight(1f)) {
                    SettingRow(m, colors, "实时转换") { Switch(prefs.liveConversion, { c.setLiveConversion(it) }, colors = switchColors(colors)) }
                }
            }
            Card(m, colors) {
                SettingRow(m, colors, "振动") {
                    ThinSlider(prefs.haptic, { prefs.haptic = snappedHaptic(it) }, colors, Modifier.weight(1f).padding(horizontal = m.h(10f)).height(m.v(32f)))
                    Text(hapticDescription(prefs.haptic), color = colors.secondary, fontSize = m.sp(13f))
                }
            }
            Card(m, colors, onTap = { c.open(Panel.Edit) }) {
                SettingRow(m, colors, "文本编辑") { Icon(KeyIcon.Right, colors.secondary, m.v(18f)) }
            }
            Card(m, colors) {
                Text("键盘布局", color = colors.secondary, fontSize = m.sp(13f), modifier = Modifier.padding(top = m.v(10f)))
                SettingRow(m, colors, "输入语言") {
                    Segments(c, m, colors, listOf("中文", "日语"), if (c.language == InputLanguage.Chinese) 0 else 1) {
                        c.chooseLanguage(if (it == 0) InputLanguage.Chinese else InputLanguage.Japanese)
                    }
                }
                if (c.language == InputLanguage.Chinese) SettingRow(m, colors, "布局") {
                    Segments(c, m, colors, listOf("全拼", "九键"), if (c.layout == KeyboardLayout.Qwerty) 0 else 1) {
                        c.setChineseLayout(if (it == 0) KeyboardLayout.Qwerty else KeyboardLayout.NineKey)
                    }
                } else SettingRow(m, colors, "布局") {
                    Segments(c, m, colors, listOf("罗马字", "假名九宫格"), if (prefs.kanaLayout) 1 else 0) { c.setKanaLayout(it == 1) }
                }
            }
            Card(m, colors) {
                SettingRow(m, colors, "数字布局") {
                    Segments(c, m, colors, listOf("九宫格", "全键盘"), if (prefs.nineKeyNumbers) 0 else 1) { prefs.nineKeyNumbers = it == 0 }
                }
            }
            Card(m, colors) {
                SettingRow(m, colors, "主题") {
                    Segments(c, m, colors, KeyboardTheme.entries.map { it.title }, prefs.theme.ordinal) { prefs.theme = KeyboardTheme.entries[it] }
                }
            }
        }
    }
}

/** HapticIntensity: 关闭, 中 · 60%, 强 · 100%, or a bare percentage. */
private fun hapticDescription(value: Float): String {
    val percent = (value * 100).roundToInt()
    return when {
        percent == 0 -> "关闭"
        abs(value - 0.6f) < 1e-4f -> "中 · $percent%"
        abs(value - 1f) < 1e-4f -> "强 · $percent%"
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

@Composable
private fun Tile(c: KeyboardController, m: Metrics, colors: Palette, title: String, modifier: Modifier, onTap: () -> Unit) {
    Box(
        modifier.height(m.v(54f)).clip(RoundedCornerShape(12.dp)).background(colors.key).tap(c, action = onTap).padding(horizontal = m.h(16f)),
        contentAlignment = Alignment.CenterStart,
    ) { Text(title, color = colors.text, fontSize = m.sp(17f), maxLines = 1) }
}

@Composable
private fun Card(m: Metrics, colors: Palette, modifier: Modifier = Modifier.fillMaxWidth(), onTap: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val base = modifier.clip(RoundedCornerShape(12.dp)).background(colors.key)
    Column((if (onTap != null) base.pointerInput(onTap) { detectTapGestures { onTap() } } else base).padding(horizontal = m.h(16f))) { content() }
}

@Composable
private fun SettingRow(m: Metrics, colors: Palette, title: String, control: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(m.v(54f)), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = colors.text, fontSize = m.sp(17f), modifier = Modifier.padding(end = m.h(8f)))
        Spacer(Modifier.weight(0.001f))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { control() }
    }
}

@Composable
private fun Segments(c: KeyboardController, m: Metrics, colors: Palette, titles: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.height(m.v(32f)).clip(RoundedCornerShape(8.dp)).background(colors.utility).padding(2.dp)) {
        titles.forEachIndexed { index, title ->
            Box(
                Modifier.fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(if (index == selected) colors.board else Color.Transparent)
                    .tap(c) { onSelect(index) }.padding(horizontal = m.h(9f)),
                contentAlignment = Alignment.Center,
            ) { Text(title, color = colors.text, fontSize = m.sp(14f), maxLines = 1) }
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
    Column(Modifier.fillMaxWidth().height(m.header + m.planeHeight).padding(horizontal = m.h(8f))) {
        Row(Modifier.fillMaxWidth().height(m.header), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(minOf(36.dp, m.header - 8.dp)).clip(androidx.compose.foundation.shape.CircleShape).background(colors.key)
                .tap(c) { c.open(Panel.Settings) }, contentAlignment = Alignment.Center) { Icon(KeyIcon.ChevronLeft, colors.text, 18.dp) }
            Spacer(Modifier.width(12.dp))
            Text("剪贴板历史", color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
            Box(Modifier.width(50.dp).fillMaxHeight().tap(c) { if (recent.isNotEmpty()) c.clearClipboard() }, contentAlignment = Alignment.Center) {
                Text("清空", color = if (recent.isNotEmpty()) colors.accent else colors.accent.copy(alpha = 0.35f), fontSize = 15.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
            Text(c.clipboardNotice ?: "最近 24 小时 · 固定的条目不过期 · 仅本机保存", color = faded, fontSize = 12.sp, maxLines = 1)
        }
        if (entries.isEmpty()) Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Icon(KeyIcon.Clipboard, faded, 32.dp)
            Spacer(Modifier.height(8.dp))
            Text(if (c.prefs.clipboardHistory) "暂无剪贴板历史\n近期复制的文字会保留在这里" else "请先在 Vime App 开启剪贴板功能", color = faded, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        } else LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            fun section(title: String, list: List<com.voltline.vime.ime.ClipboardEntry>) {
                if (pinned.isNotEmpty() && list.isNotEmpty()) item(key = title) {
                    Text(title, color = faded, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 6.dp))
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
        age < 60_000 -> "刚刚"
        age < 3_600_000 -> "${age / 60_000} 分钟前"
        else -> java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(entry.time))
    }
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(colors.key).tap(c) { c.pasteEntry(entry) }) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 12.dp)) {
            Text(entry.text.take(240), color = colors.text, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 30.dp))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(time, color = faded, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("点击输入", color = faded, fontSize = 12.sp)
                Spacer(Modifier.width(6.dp))
                Icon(KeyIcon.ChevronRight, faded, 12.dp)
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp).tap(c) { c.pinEntry(entry) }, contentAlignment = Alignment.Center) {
            Icon(if (entry.pinned) KeyIcon.PinOn else KeyIcon.Pin, if (entry.pinned) colors.accent else colors.text.copy(alpha = 0.4f), 16.dp)
        }
    }
}

/** 文本编辑 (KeyboardEditPanel): five columns on three rows, the caret pad
 *  on the left and the editing keys on the right; arrows, word steps and
 *  ⌫ repeat while held. Copy, cut and select all are left to the system. */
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
            repeats: Boolean = false, sound: com.voltline.vime.ime.KeySound = com.voltline.vime.ime.KeySound.Standard, action: () -> Unit) =
        Placed(left + column * (unitW + spacing), 4f + row * (unitH + spacing), span * unitW + (span - 1) * spacing, unitH,
            KeySpec(label = label, icon = icon, utility = utility, repeats = repeats, fontSize = 15f, sound = sound,
                radius = 10f, stacked = span == 1 && label.isNotEmpty(), onTap = action))
    return listOf(
        key(0, 0, 1, "行首", KeyIcon.LineStart) { c.editStep(EditStep.LineStart) },
        key(1, 0, 1, icon = KeyIcon.ArrowUp, repeats = true) { c.moveCaret(KeyEvent.KEYCODE_DPAD_UP) },
        key(2, 0, 1, "行尾", KeyIcon.LineEnd) { c.editStep(EditStep.LineEnd) },
        key(3, 0, 2, icon = KeyIcon.Backspace, utility = true, repeats = true, sound = com.voltline.vime.ime.KeySound.Delete) { c.backspace() },
        key(0, 1, 1, icon = KeyIcon.ArrowLeft, repeats = true) { c.moveCaret(KeyEvent.KEYCODE_DPAD_LEFT) },
        key(1, 1, 1, icon = KeyIcon.ArrowDown, repeats = true) { c.moveCaret(KeyEvent.KEYCODE_DPAD_DOWN) },
        key(2, 1, 1, icon = KeyIcon.ArrowRight, repeats = true) { c.moveCaret(KeyEvent.KEYCODE_DPAD_RIGHT) },
        key(3, 1, 2, "换行", KeyIcon.Return, utility = true, sound = com.voltline.vime.ime.KeySound.Return) { c.newline() },
        key(0, 2, 1, "前一词", KeyIcon.WordLeft, repeats = true) { c.editStep(EditStep.WordLeft) },
        key(1, 2, 1, "后一词", KeyIcon.WordRight, repeats = true) { c.editStep(EditStep.WordRight) },
        key(2, 2, 3, "粘贴", KeyIcon.Paste, utility = true) { c.paste() },
    )
}

/** The nine-key rail: punctuation, or the syllables while composing with
 *  the chosen one in the accent colour; one panel with lines between rows. */
@Composable
fun BoxScope.NineKeyRail(c: KeyboardController, m: Metrics, colors: Palette) {
    val syllables = if (c.composing) c.state.syllables else emptyList()
    val entries = syllables.ifEmpty { listOf("，", "。", "？", "！") }
    val chosen = c.state.syllable
    LazyColumn(
        Modifier.offset(m.h(Metrics.gridX[0]), m.v(railTop)).width(m.h(Metrics.gridW[0])).height(m.v(RAIL_HEIGHT))
            .clip(RoundedCornerShape(KEY_RADIUS.dp)).background(colors.utility).padding(horizontal = m.h(8f)),
    ) {
        items(entries.size) { index ->
            val entry = entries[index]
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
            val highlighted = syllables.isNotEmpty() && (entry == chosen || (chosen == null && index == 0))
            Box(
                Modifier.fillMaxWidth().height(m.v(RAIL_HEIGHT / 4) - 1.dp)
                    .tap(c) { if (syllables.isEmpty()) c.literal(entry) else c.chooseSyllable(entry) },
                contentAlignment = Alignment.Center,
            ) { Text(entry, color = if (highlighted) colors.accent else colors.text, fontSize = m.sp(17f), maxLines = 1) }
        }
    }
}

/** The number pad's operators: one rail with lines between them. */
@Composable
fun BoxScope.OperatorRail(c: KeyboardController, m: Metrics, colors: Palette) {
    Column(
        Modifier.offset(m.h(Metrics.gridX[0]), m.v(railTop)).width(m.h(Metrics.gridW[0])).height(m.v(RAIL_HEIGHT))
            .clip(RoundedCornerShape(KEY_RADIUS.dp)).background(colors.utility).padding(horizontal = m.h(8f)),
    ) {
        numberOperators.forEachIndexed { index, op ->
            if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
            Box(Modifier.fillMaxWidth().weight(1f).tap(c) { c.literal(op) }, contentAlignment = Alignment.Center) {
                Text(op, color = colors.text, fontSize = m.sp(20f))
            }
        }
    }
}
