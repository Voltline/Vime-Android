package com.voltline.vime.app

import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.voltline.vime.diagnostics.DiagnosticLog
import com.voltline.vime.engine.NativeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 引擎与日志 (iOS EngineDiagnosticsView): the engine switch, and the
 *  diagnostic log testers export and share. Both settings stay on this
 *  device (NativeEngine.DEVICE_LOCAL). */
@Composable
fun EngineLogPage(colors: AppColors) {
    val context = LocalContext.current
    val store = remember { context.getSharedPreferences(NativeEngine.DEVICE_LOCAL, Context.MODE_PRIVATE) }
    var nativeEngine by remember { mutableStateOf(store.getBoolean("vime.nativeEngine", true)) }
    var diagnosticLog by remember { mutableStateOf(store.getBoolean("vime.diagnosticLog", true)) }
    var size by remember { mutableLongStateOf(0L) }
    var fileCount by remember { mutableIntStateOf(0) }
    var preparing by remember { mutableStateOf(false) }
    var confirmingClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun reload() = scope.launch {
        val files = withContext(Dispatchers.IO) { DiagnosticLog.files(context) }
        fileCount = files.size
        size = files.sumOf { it.length() }
    }
    LaunchedEffect(Unit) { reload() }

    SectionTitle("引擎", colors)
    Group(colors) {
        ToggleRow("新输入引擎", colors, nativeEngine, subtitle = "中日韩共用一套本地引擎。学习数据与原引擎分开保存") {
            nativeEngine = it
            store.edit().putBoolean("vime.nativeEngine", it).apply()
        }
        RowDivider(colors)
        val running = when {
            NativeEngine.kind == NativeEngine.Kind.Native -> "新输入引擎"
            NativeEngine.fallbackReason == "missing_dictionary" -> "原来的引擎（没有新引擎的词库）"
            NativeEngine.fallbackReason == "open_failed" -> "原来的引擎（新引擎的词库无法打开）"
            else -> "原来的引擎"
        }
        SettingRow("正在使用", colors, subtitle = running)
    }
    Footnote("关闭后改用原来的引擎，键盘不会自动切换。", colors)
    if (nativeEngine != (NativeEngine.kind == NativeEngine.Kind.Native) && NativeEngine.fallbackReason == null)
        Footnote("更改在 Vime 重新启动后生效，例如在系统设置中强行停止 Vime。", colors)

    SectionTitle("诊断日志", colors)
    Group(colors) {
        ToggleRow("记录诊断日志", colors, diagnosticLog, subtitle = "记录耗时、内存和错误，不记录输入的文字。日志只保存在本机，由你手动分享") {
            diagnosticLog = it
            store.edit().putBoolean("vime.diagnosticLog", it).commit()
            if (it) DiagnosticLog.start(context, DiagnosticLog.Process.App) else DiagnosticLog.stop()
            reload()
        }
        RowDivider(colors)
        SettingRow("已保存", colors) {
            Text(trFmt("%s · %d 个文件", Formatter.formatShortFileSize(context, size), fileCount), color = colors.secondary, fontSize = 17.sp)
        }
        RowDivider(colors)
        val canExport = !preparing && fileCount > 0
        SettingRow(if (preparing) "正在准备…" else "导出日志", colors, onClick = if (!canExport) null else ({
            preparing = true
            scope.launch {
                val zip = withContext(Dispatchers.IO) { runCatching { DiagnosticLog.export(context) }.getOrNull() }
                preparing = false
                reload()
                if (zip != null) {
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".skins", zip)
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }, null))
                }
            }
        })) {}
        RowDivider(colors)
        SettingRow("清除日志", colors, onClick = if (fileCount == 0) null else ({ confirmingClear = true })) {}
    }

    if (confirmingClear) AlertDialog(
        onDismissRequest = { confirmingClear = false },
        title = { Text(tr("清除所有诊断日志？")) },
        confirmButton = {
            TextButton(onClick = {
                confirmingClear = false
                scope.launch {
                    withContext(Dispatchers.IO) { DiagnosticLog.clear(context) }
                    reload()
                }
            }) { Text(tr("清除日志"), color = Color(0xFFFF3B30)) }
        },
        dismissButton = { TextButton(onClick = { confirmingClear = false }) { Text(tr("取消")) } },
    )
}
