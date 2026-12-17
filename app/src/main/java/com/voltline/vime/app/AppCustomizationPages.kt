package com.voltline.vime.app

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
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
import com.voltline.vime.ime.KeyboardLayout
import com.voltline.vime.ime.CustomFontStore
import com.voltline.vime.ime.KeyboardPrefs

/** 4.5 Custom keyboard fonts page. */
@Composable
fun FontsPage(prefs: KeyboardPrefs, colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    var fonts by remember { mutableStateOf(CustomFontStore.list(context)) }
    var status by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    val selected = if (tab == 0) prefs.customFontFile else prefs.candidateFontFile
    fun choose(font: String, target: Int = tab) {
        if (target == 0) {
            // Detach the legacy single-font preference before changing it.
            prefs.candidateFontFile = prefs.candidateFontFile
            prefs.customFontFile = font
        } else prefs.candidateFontFile = font
    }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val target = tab
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                val name = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    }
                }.getOrNull() ?: "custom.ttf"
                CustomFontStore.importFont(context, uri, name)
            }
            saved.onSuccess { saved ->
                fonts = CustomFontStore.list(context)
                choose(saved, target)
                status = translateFmt("已导入并启用字体「%s」", locale, saved)
            }.onFailure { status = translate((it as CustomFontStore.ImportFailure).error.message, locale) }
        }
    }

    SectionTitle("使用位置", colors)
    Group(colors) {
        SegmentRow("字体", colors, listOf("按键文字", "候选栏"), tab) { tab = it }
        val family = androidx.compose.runtime.produceState<androidx.compose.ui.text.font.FontFamily?>(null, selected) {
            value = withContext(Dispatchers.IO) { CustomFontStore.loadFontFamily(context, selected) }
        }.value
        Text("Aa 123 你好 漢字 かなカナ 한글", Modifier.padding(16.dp), fontFamily = family, color = colors.text, fontSize = 19.sp)
        RowDivider(colors)
        SettingRow("导入字体 (.ttf / .otf)", colors, "字体将复制到应用私有目录，仅用于键盘渲染", onClick = {
            pickFont.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream", "*/*"))
        }) { Text(tr("导入"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
    }
    Footnote("请只导入你有权使用的字体。单个文件不超过 64 MB，最多 10 个。", colors)
    SectionTitle("系统字体", colors)
    Group(colors) {
        for ((id, title) in CustomFontStore.systemFonts) {
            SettingRow(title, colors, onClick = { choose(id) }) {
                if (selected == id) Text("✓", color = Color(0xFF34C759), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    status?.let { Footnote(it, colors) }

    if (fonts.isNotEmpty()) {
        SectionTitle(trFmt("已导入字体（%d）", fonts.size), colors)
        Group(colors) {
            fonts.forEachIndexed { idx, font ->
                if (idx > 0) RowDivider(colors)
                val active = selected == font
                SettingRow(font, colors, onClick = { choose(font) }) {
                    if (active) Text("✓", color = Color(0xFF34C759), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Text(tr("删除"), color = Color(0xFFFF3B30), fontSize = 14.sp, modifier = Modifier.clickable {
                        CustomFontStore.delete(context, font)
                        if (prefs.customFontFile == font) prefs.customFontFile = ""
                        if (prefs.candidateFontFile == font) prefs.candidateFontFile = ""
                        fonts = CustomFontStore.list(context)
                    }.padding(4.dp))
                }
            }
        }
    }
}

/** 4.9 Number left-rail symbol editor page. */
@Composable
fun NumberSymbolsPage(prefs: KeyboardPrefs, colors: AppColors) {
    var symbols by remember { mutableStateOf(prefs.numberRailSymbols) }
    var newSymbol by remember { mutableStateOf("") }

    Group(colors) {
        ToggleRow("自动配对括号", colors, prefs.autoPairBrackets) { prefs.autoPairBrackets = it }
    }
    SectionTitle("添加符号", colors)
    Group(colors) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (newSymbol.isEmpty()) Text(tr("输入符号（如 ¥、%、#）"), color = colors.secondary.copy(alpha = 0.6f), fontSize = 16.sp)
                BasicTextField(newSymbol, { if (it.isEmpty() || KeyboardLayout.symbol(it)) newSymbol = it }, Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = colors.text, fontSize = 17.sp), cursorBrush = SolidColor(colors.tint), singleLine = true)
            }
            Text(tr("添加"), color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    val v = newSymbol.trim()
                    if (KeyboardLayout.symbol(v) && v !in symbols && symbols.size < 32) {
                        symbols = symbols + v
                        prefs.numberRailSymbols = symbols
                        newSymbol = ""
                    }
                }.padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }

    SectionTitle(trFmt("当前数字左栏符号（%d）", symbols.size), colors)
    Group(colors) {
        symbols.forEachIndexed { idx, sym ->
            if (idx > 0) RowDivider(colors)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(sym, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (idx > 0) {
                    Text(tr("上移"), color = colors.tint, fontSize = 14.sp, modifier = Modifier.clickable {
                        val m = symbols.toMutableList()
                        val item = m.removeAt(idx); m.add(idx - 1, item)
                        symbols = m; prefs.numberRailSymbols = m
                    }.padding(horizontal = 6.dp))
                }
                if (idx < symbols.lastIndex) {
                    Text(tr("下移"), color = colors.tint, fontSize = 14.sp, modifier = Modifier.clickable {
                        val m = symbols.toMutableList()
                        val item = m.removeAt(idx); m.add(idx + 1, item)
                        symbols = m; prefs.numberRailSymbols = m
                    }.padding(horizontal = 6.dp))
                }
                Text(tr("删除"), color = Color(0xFFFF3B30), fontSize = 14.sp, modifier = Modifier.clickable {
                    val m = symbols.toMutableList().apply { removeAt(idx) }
                    if (m.isNotEmpty()) { symbols = m; prefs.numberRailSymbols = m }
                }.padding(horizontal = 6.dp))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Group(colors) {
        SettingRow("恢复默认符号列表", colors, onClick = {
            symbols = KeyboardPrefs.DEFAULT_NUMBER_RAIL_SYMBOLS
            prefs.numberRailSymbols = symbols
        }) { Text(tr("恢复默认"), color = Color(0xFFFF3B30), fontSize = 15.sp) }
    }
}
