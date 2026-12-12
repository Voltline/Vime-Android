package com.voltline.vime.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.ime.SkinArt
import com.voltline.vime.keyboard.*

private val previewRows = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")

@Composable
internal fun SkinSwatch(p: Palette) {
    Column(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(10.dp)).background(p.board).padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (row in previewRows) {
            Row(Modifier.weight(1f).padding(horizontal = ((10 - row.length) * 4).dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(row.length) { Box(Modifier.weight(1f).fillMaxHeight().background(p.key, RoundedCornerShape(3.dp))) }
            }
        }
    }
}

@Composable
internal fun SkinPreview(p: Palette, radius: Float, art: SkinArt?, modifier: Modifier) {
    val description = tr("当前皮肤预览")
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.board)
        .clearAndSetSemantics { contentDescription = description }) {
        val scale = minOf(maxWidth.value / 440f, maxHeight.value / 258f)
        art?.background?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
        art?.diamonds?.let { color ->
            Canvas(Modifier.matchParentSize()) {
                var x = -size.height
                while (x < size.width + size.height) {
                    for (sign in listOf(1, -1)) drawLine(Color(color), Offset(x, 0f), Offset(x + sign * size.height, size.height))
                    x += 24.dp.toPx()
                }
            }
        }
        val font = when (art?.font) {
            "handwritten" -> FontFamily.Cursive
            "rounded" -> FontFamily.SansSerif
            else -> FontFamily.Default
        }
        @Composable
        fun RowScope.cap(role: String, label: String, weight: Float = 1f, icon: KeyIcon? = null) {
            val image = art?.image(role)
            val letter = role.startsWith("letter.")
            val color = if (letter || role == "space") p.key else p.utility
            val opacity = art?.keyOpacity ?: 1f
            Box(Modifier.weight(weight).fillMaxHeight().drawBehind {
                val r = CornerRadius((radius * scale).dp.toPx())
                drawRoundRect(Color.Black, Offset(0f, 1.dp.toPx()), size, r, alpha = (art?.shadow ?: 0.22f) * opacity)
                drawRoundRect(color, cornerRadius = r, alpha = opacity)
            }.padding(1.dp), contentAlignment = Alignment.Center) {
                val hidden = image != null && (art.caption == "hidden" || (role == "space" && !art.spaceCaption))
                val corner = art?.caption == "corner"
                if (image != null) Image(image, null, Modifier.matchParentSize()
                    .padding(bottom = if (hidden || corner || icon != null) 0.dp else 9.dp))
                when {
                    image != null && role == "language" -> Icon(KeyIcon.Globe, p.text, 9.dp, Modifier.align(Alignment.BottomEnd))
                    hidden -> Unit
                    image != null && role == "return" && art.returnIcon -> Icon(KeyIcon.Return, p.text, 11.dp, Modifier.align(Alignment.BottomEnd))
                    icon != null -> if (image == null) Icon(icon, p.text, (21 * scale).dp)
                    else -> Text(label, color = p.text, fontFamily = font, maxLines = 1, softWrap = false,
                        fontSize = ((if (image != null) 12 else if (letter) 21 else 16) * scale).sp,
                        modifier = Modifier.align(if (image == null) Alignment.Center else if (corner) Alignment.BottomEnd else Alignment.BottomCenter))
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.weight(0.9f).padding(start = 5.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                art?.images?.get("brand")?.let { Image(it, null, Modifier.size(19.dp)) }
                listOf("日本語", "にほんご", "二本後").forEachIndexed { i, label ->
                    Text(label, fontSize = (20 * scale).sp, maxLines = 1, color = if (i == 0) p.accent else p.text)
                }
            }
            previewRows.forEachIndexed { i, row ->
                Row(Modifier.weight(1f).padding(horizontal = if (i == 1) this@BoxWithConstraints.maxWidth / 20 else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (i == 2) cap("shift", "", 1.5f, KeyIcon.Shift)
                    for (key in row) cap("letter." + key.lowercaseChar(), key.toString())
                    if (i == 2) cap("backspace", "", 1.5f, KeyIcon.Backspace)
                }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                cap("numbers", "123", 1.4f)
                cap("language", "", 1.3f, KeyIcon.Globe)
                cap("space", tr("空格"), 5.2f)
                cap("return", tr("换行"), 2.1f)
            }
        }
    }
}
