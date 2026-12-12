package com.voltline.vime.app

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.voltline.vime.update.AppRelease
import com.voltline.vime.update.UpdateJob
import com.voltline.vime.update.UpdateManager
import com.voltline.vime.update.UpdateManager.State

private fun AppLocale.releaseLanguage() = when (this) {
    AppLocale.ZhHant -> "zh-Hant"
    AppLocale.Japanese -> "ja"
    AppLocale.English -> "en"
    AppLocale.Korean -> "ko"
    else -> "zh-Hans"
}

/** Release notes as plain lines: bullets kept, Markdown emphasis dropped. */
private fun plainNotes(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    .joinToString("\n") { line -> (if (line.startsWith("- ") || line.startsWith("* ")) "• " + line.drop(2) else line).replace("**", "") }

/** A newer build: its notes, then download, progress, verify and install in place. */
@Composable
fun UpdateCard(colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    val state by UpdateManager.state.collectAsState()
    val release = when (val s = state) {
        is State.Available -> s.release.takeUnless { UpdateManager.isDismissed(context, it) }
        is State.Downloading -> s.release
        is State.Verifying -> s.release
        is State.Ready -> s.release
        is State.Failed -> s.release
        else -> null
    } ?: return
    // The first update the user sees is when to ask about notifications for the next one.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(release.tag) {
        if (Build.VERSION.SDK_INT >= 33 && UpdateManager.autoCheck(context) && !UpdateJob.canNotify(context)
            && UpdateManager.shouldAskForNotifications(context)) {
            UpdateManager.markAskedForNotifications(context)
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var confirmMetered by remember { mutableStateOf(false) }
    var showAll by remember(release.tag) { mutableStateOf(false) }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    fun start() { if (UpdateManager.isMetered(context)) confirmMetered = true else UpdateManager.download(context, release) }

    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(20.dp)).background(colors.card).padding(16.dp)) {
        Text(tr("发现新版本"), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(trFmt("版本 %s · 安装包 %s", release.versionName, size(release.apkSize)), color = colors.secondary, fontSize = 13.sp,
            modifier = Modifier.padding(top = 2.dp))
        val notes = plainNotes(release.notes(locale.releaseLanguage()))
        if (notes.isNotEmpty()) Text(notes, color = colors.text, fontSize = 14.sp, lineHeight = 20.sp,
            maxLines = if (showAll) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp).clickable { showAll = !showAll })
        Spacer(Modifier.height(12.dp))
        when (val s = state) {
            is State.Downloading -> {
                LinearProgressIndicator(progress = { if (s.total > 0) s.done.toFloat() / s.total else 0f },
                    Modifier.fillMaxWidth(), color = colors.tint, trackColor = colors.fill)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(trFmt(if (s.mirror) "正在经镜像下载 %s / %s" else "正在下载 %s / %s", size(s.done), size(s.total)), color = colors.secondary, fontSize = 13.sp,
                        modifier = Modifier.weight(1f))
                    CardButton(tr("取消"), colors, primary = false) { UpdateManager.cancel() }
                }
            }
            is State.Verifying -> Text(tr("正在校验安装包…"), color = colors.secondary, fontSize = 13.sp)
            is State.Ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("已下载并校验，可以安装"), color = colors.secondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                CardButton(tr("安装"), colors) { UpdateManager.install(context) }
            }
            else -> {
                if (s is State.Failed) Text(tr(s.problem.message), color = Color(0xFFFF3B30), fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 8.dp))
                // A package that can't install here won't be fixed by downloading it again.
                val blocked = s is State.Failed && s.problem in setOf(UpdateManager.Problem.Signature, UpdateManager.Problem.Package)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (blocked) CardButton(tr("查看发布页"), colors) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.page)))
                    } else CardButton(tr(if (s is State.Failed) "重试" else "下载并安装"), colors) { start() }
                    CardButton(tr("稍后"), colors, primary = false) { UpdateManager.dismiss(context, release) }
                }
            }
        }
        if (!context.packageManager.canRequestPackageInstalls() && state is State.Ready)
            Text(tr("允许 Vime 安装应用后会继续安装"), color = colors.secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
    if (confirmMetered) AlertDialog(
        onDismissRequest = { confirmMetered = false },
        title = { Text(tr("正在使用按流量计费的网络")) },
        text = { Text(trFmt("安装包约 %s，确定现在下载吗？", size(release.apkSize))) },
        confirmButton = { TextButton({ confirmMetered = false; UpdateManager.download(context, release) }) { Text(tr("下载")) } },
        dismissButton = { TextButton({ confirmMetered = false }) { Text(tr("取消")) } },
    )
}

@Composable
private fun CardButton(title: String, colors: AppColors, primary: Boolean = true, onClick: () -> Unit) {
    Text(title, color = if (primary) Color.White else colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(50))
            .background(if (primary) colors.tint else colors.fill).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp))
}

/** About page: check now, check automatically, and whether betas count. */
@Composable
fun UpdateSettings(colors: AppColors) {
    val context = LocalContext.current
    val state by UpdateManager.state.collectAsState()
    var auto by remember { mutableStateOf(UpdateManager.autoCheck(context)) }
    var betas by remember { mutableStateOf(UpdateManager.includesPrereleases(context)) }
    SectionTitle("更新", colors)
    Group(colors) {
        val status = when (val s = state) {
            is State.Checking -> tr("正在检查…")
            is State.UpToDate -> tr("已是最新版本")
            is State.Failed -> if (s.release == null) tr(s.problem.message) else null
            is State.Available, is State.Downloading, is State.Verifying, is State.Ready -> tr("发现新版本")
            else -> null
        }
        SettingRow("检查更新", colors, status, onClick = { UpdateManager.check(context, manual = true) })
        RowDivider(colors)
        ToggleRow("自动检查更新", colors, auto, "每天检查一次，发现新版本时发送通知。只连接 GitHub 及其镜像，不发送任何个人信息。") {
            auto = it; UpdateManager.setAutoCheck(context, it)
        }
        RowDivider(colors)
        ToggleRow("接收测试版", colors, betas, "也提示新的测试版，测试版可能不够稳定") {
            betas = it; UpdateManager.setIncludesPrereleases(context, it)
        }
    }
    Footnote("安装包从 GitHub 下载，GitHub 较慢或连不上时改用 gh-proxy.com 镜像。无论来源，都按 GitHub 公布的 SHA-256 和 Vime 的签名校验后才交给系统安装。键盘本身从不联网。", colors)
}
