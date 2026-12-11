package com.voltline.vime.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.engine.InputLanguage
import com.voltline.vime.engine.KeyboardLayout
import com.voltline.vime.ime.KeyboardController
import kotlin.math.abs

/** Vime's look: grey board, light keys, darker function keys, brand blue. */
private data class Palette(val board: Color, val key: Color, val function: Color, val text: Color, val accent: Color)

@Composable
private fun palette(): Palette = if (isSystemInDarkTheme())
    Palette(Color(0xFF1C1C1E), Color(0xFF4A4A4C), Color(0xFF2E2E30), Color.White, Color(0xFF4A8EFF))
else Palette(Color(0xFFD5D7DD), Color.White, Color(0xFFAEB3BE), Color(0xFF111111), Color(0xFF2474F5))

private val keyHeight = 52.dp

@Composable
fun KeyboardScreen(controller: KeyboardController) {
    val colors = palette()
    Column(Modifier.fillMaxWidth().background(colors.board).navigationBarsPadding().padding(bottom = 4.dp)) {
        TopBar(controller, colors)
        when {
            controller.layout == KeyboardLayout.Qwerty -> QwertyKeys(controller, colors)
            controller.language == InputLanguage.Chinese -> ChineseNineKeys(controller, colors)
            else -> KanaFlickKeys(controller, colors)
        }
    }
}

@Composable
private fun TopBar(controller: KeyboardController, colors: Palette) {
    Column(Modifier.fillMaxWidth().height(56.dp)) {
        val state = controller.state
        Text(
            state.composing, color = colors.text.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp).height(18.dp),
        )
        when {
            controller.failed -> Hint("引擎启动失败", colors)
            !controller.ready -> Hint("正在准备词库…", colors)
            controller.composing -> LazyRow(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                itemsIndexed(state.candidates) { index, text ->
                    Text(
                        text, fontSize = 18.sp, maxLines = 1,
                        color = if (index == 0) colors.accent else colors.text,
                        fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.clickable { controller.select(index) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            else -> Row(Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip(if (controller.language == InputLanguage.Chinese) "中文" else "日本語", colors) { controller.switchLanguage() }
                Spacer(Modifier.width(8.dp))
                Chip(if (controller.layout == KeyboardLayout.Qwerty) "26 键" else "九键", colors) { controller.switchLayout() }
            }
        }
    }
}

@Composable
private fun Hint(text: String, colors: Palette) =
    Text(text, color = colors.text.copy(alpha = 0.6f), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))

@Composable
private fun Chip(text: String, colors: Palette, onClick: () -> Unit) {
    Text(
        text, color = colors.text, fontSize = 14.sp,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(colors.key).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/** A key: tap only, or flick when `flicks` lists the outputs for centre, left,
 *  up, right, down. The label shows the flick target while dragging. */
@Composable
private fun RowScope.Key(
    label: String, colors: Palette, weight: Float = 1f, function: Boolean = false, small: String? = null,
    flicks: String? = null, onFlick: ((Char) -> Unit)? = null, onTap: () -> Unit = {},
) {
    var direction by remember { mutableIntStateOf(-1) }
    val shown = if (flicks != null && direction > 0 && direction < flicks.length) flicks[direction].toString() else label
    Box(
        Modifier.weight(weight).height(keyHeight).padding(3.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (direction >= 0) colors.function else if (function) colors.function else colors.key)
            .pointerInput(flicks) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    direction = 0
                    var last = down.position
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        last = change.position
                        if (flicks != null) direction = flickDirection(last - down.position, 24.dp.toPx())
                    }
                    val chosen = direction
                    direction = -1
                    if (flicks != null && onFlick != null) {
                        if (chosen in flicks.indices && flicks[chosen] != ' ') onFlick(flicks[chosen])
                    } else onTap()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(shown, color = colors.text, fontSize = if (shown.length > 2) 15.sp else 20.sp)
            if (small != null) Text(small, color = colors.text.copy(alpha = 0.55f), fontSize = 10.sp)
        }
    }
}

/** 0 centre, 1 left, 2 up, 3 right, 4 down. */
private fun flickDirection(delta: Offset, threshold: Float): Int = when {
    abs(delta.x) < threshold && abs(delta.y) < threshold -> 0
    abs(delta.x) > abs(delta.y) -> if (delta.x < 0) 1 else 3
    else -> if (delta.y < 0) 2 else 4
}

@Composable
private fun QwertyKeys(controller: KeyboardController, colors: Palette) {
    val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    val chinese = controller.language == InputLanguage.Chinese
    Column(Modifier.padding(horizontal = 3.dp)) {
        Row { rows[0].forEach { c -> Key(c.toString(), colors) { controller.type(c.toString()) } } }
        Row(Modifier.padding(horizontal = 16.dp)) { rows[1].forEach { c -> Key(c.toString(), colors) { controller.type(c.toString()) } } }
        Row {
            Key(if (chinese) "'" else "ー", colors, 1.4f, function = true) { controller.type(if (chinese) "'" else "-") }
            rows[2].forEach { c -> Key(c.toString(), colors) { controller.type(c.toString()) } }
            Key("⌫", colors, 1.4f, function = true) { controller.backspace() }
        }
        Row {
            Key(if (chinese) "中" else "日", colors, 1.3f, function = true) { controller.switchLanguage() }
            Key(if (chinese) "，" else "、", colors) { controller.punctuation(if (chinese) "，" else "、") }
            val space = if (chinese) (if (controller.composing) "选定" else "空格") else (if (controller.composing) "変換" else "空白")
            Key(space, colors, 4f) { controller.space() }
            Key("。", colors) { controller.punctuation("。") }
            Key(if (!controller.composing) "⏎" else if (chinese) "确认" else "確定", colors, 1.5f, function = true) { controller.enter() }
        }
    }
}

@Composable
private fun ChineseNineKeys(controller: KeyboardController, colors: Palette) {
    val keys = listOf(listOf("1" to "分词", "2" to "ABC", "3" to "DEF"), listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"))
    val side = listOf<Pair<String, () -> Unit>>("⌫" to { controller.backspace() }, "重输" to { controller.reset() },
        (if (controller.composing) "确认" else "⏎") to { controller.enter() })
    Column(Modifier.padding(horizontal = 3.dp)) {
        keys.forEachIndexed { row, items ->
            Row {
                Key(listOf("，", "。", "？")[row], colors, 0.8f, function = true) { controller.punctuation(listOf("，", "。", "？")[row]) }
                items.forEach { (digit, letters) ->
                    Key(letters, colors, 1.2f) { controller.type(if (digit == "1") "'" else digit) }
                }
                Key(side[row].first, colors, 0.9f, function = true) { side[row].second() }
            }
        }
        Row {
            Key("中", colors, 0.8f, function = true) { controller.switchLanguage() }
            Key("26", colors, 0.9f, function = true) { controller.switchLayout() }
            Key(if (controller.composing) "选定" else "空格", colors, 2.7f) { controller.space() }
            Key("！", colors, 0.9f, function = true) { controller.punctuation("！") }
        }
    }
}

@Composable
private fun KanaFlickKeys(controller: KeyboardController, colors: Palette) {
    // centre, left, up, right, down; ' ' = nothing
    val rows = listOf(
        listOf("あいうえお", "かきくけこ", "さしすせそ"),
        listOf("たちつてと", "なにぬねの", "はひふへほ"),
        listOf("まみむめも", "や「ゆ」よ", "らりるれろ"),
    )
    val side = listOf<Pair<String, () -> Unit>>("⌫" to { controller.backspace() },
        (if (controller.composing) "変換" else "空白") to { controller.space() },
        (if (controller.composing) "確定" else "⏎") to { controller.enter() })
    Column(Modifier.padding(horizontal = 3.dp)) {
        rows.forEachIndexed { index, items ->
            Row {
                Key(listOf("中", "26", "ABC")[index], colors, 0.8f, function = true) {
                    when (index) { 0 -> controller.switchLanguage(); 1 -> controller.switchLayout(); else -> {} }
                }
                items.forEach { flicks -> Key(flicks.first().toString(), colors, 1.2f, flicks = flicks, onFlick = { controller.type(it.toString()) }) }
                Key(side[index].first, colors, 0.9f, function = true) { side[index].second() }
            }
        }
        Row {
            Key("", colors, 0.8f, function = true)
            Key("゛゜小", colors, 1.2f) { controller.cycleKanaMark() }
            Key("わ", colors, 1.2f, flicks = "わをんー ", onFlick = { controller.type(it.toString()) })
            Key("、。?!", colors, 1.2f, flicks = "、。？！ ", onFlick = { controller.punctuation(it.toString()) })
            Key("", colors, 0.9f, function = true)
        }
    }
}
