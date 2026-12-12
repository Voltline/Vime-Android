package com.voltline.vime.app

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.BuildConfig

/** A real host field. The trace carries positions only and never leaves memory
 *  unless the user explicitly copies it. */
@Composable
fun DiagnosticsPage(colors: AppColors, setup: SetupState) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val events = remember { mutableStateListOf<String>() }
    var value by remember { mutableStateOf(TextFieldValue()) }
    val version = remember {
        runCatching { context.assets.open("engine/VERSION").bufferedReader().use { it.readLine() } }.getOrNull() ?: "—"
    }
    val info = "Vime ${BuildConfig.VERSION_NAME} · Android ${android.os.Build.VERSION.SDK_INT}\n$version"
    SectionTitle(if (setup.selected) "已启用" else "切换键盘", colors)
    Group(colors) {
        SettingRow(info, colors)
        RowDivider(colors)
        BasicTextField(value, { new ->
            value = new
            val selection = new.selection
            val marked = new.composition?.let { "${it.start}–${it.end}" } ?: "—"
            events.add("n=${new.text.length}  cursor=${selection.start}–${selection.end}  composing=$marked")
            if (events.size > 60) events.removeAt(0)
        }, Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 92.dp).focusRequester(focus),
            textStyle = TextStyle(fontSize = 18.sp, color = colors.text))
        RowDivider(colors)
        SettingRow("开始输入", colors, onClick = { focus.requestFocus(); keyboard?.show() })
        RowDivider(colors)
        SettingRow("收起键盘", colors, onClick = { manager.clearFocus(); keyboard?.hide() })
    }
    Footnote("试试输入 tennanhantenn，展开候选并逐段确认。记录只含长度、选区和组字范围。", colors)
    Group(colors) {
        SettingRow("清空", colors, onClick = { value = TextFieldValue(); events.clear() })
        RowDivider(colors)
        SettingRow("复制测试记录", colors, onClick = {
            val report = (listOf(info) + events).joinToString("\n")
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Vime", report))
        })
        Text(events.takeLast(6).joinToString("\n"), Modifier.padding(16.dp), fontSize = 12.sp, color = colors.secondary)
    }
}
