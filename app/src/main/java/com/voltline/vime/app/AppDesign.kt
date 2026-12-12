package com.voltline.vime.app

import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.keyboard.VimeBlue
import com.voltline.vime.keyboard.VimeLogo
import kotlin.math.cos
import kotlin.math.sin

/** Vime Design v2 Night Sky backdrop (aligned with iOS VimeSky.swift). */
@Composable
fun VimeSkyBackdrop(dark: Boolean, modifier: Modifier = Modifier) {
    val stars = remember {
        listOf(
            Triple(0.12f, 0.08f, 1.6f), Triple(0.28f, 0.14f, 1.1f), Triple(0.45f, 0.06f, 1.8f),
            Triple(0.67f, 0.11f, 1.3f), Triple(0.84f, 0.07f, 1.5f), Triple(0.91f, 0.19f, 1.2f),
            Triple(0.18f, 0.24f, 1.0f), Triple(0.55f, 0.21f, 1.4f), Triple(0.76f, 0.26f, 1.1f),
            Triple(0.36f, 0.30f, 1.2f), Triple(0.08f, 0.34f, 1.5f), Triple(0.62f, 0.35f, 1.0f),
        )
    }
    val pulse = rememberInfiniteTransition(label = "sky")
    val shimmer by pulse.animateFloat(
        initialValue = 0.35f, targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "shimmer",
    )
    Canvas(modifier.fillMaxSize()) {
        if (dark) {
            drawRect(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A1024), Color(0xFF070B18), Color(0xFF000000)),
                    startY = 0f, endY = size.height * 0.55f,
                )
            )
            drawCircle(
                Brush.radialGradient(
                    colors = listOf(VimeBlue.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.8f, size.height * 0.08f),
                    radius = size.width * 0.65f,
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.8f, size.height * 0.08f),
            )
            stars.forEachIndexed { idx, (fx, fy, r) ->
                val alpha = if (idx % 2 == 0) shimmer else (1.15f - shimmer).coerceIn(0.25f, 0.85f)
                drawCircle(Color.White.copy(alpha = alpha * 0.65f), r.dp.toPx(), Offset(size.width * fx, size.height * fy))
            }
        } else {
            drawRect(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFEAF1FF), Color(0xFFF2F2F7)),
                    startY = 0f, endY = size.height * 0.32f,
                )
            )
        }
    }
}

/** Celebration particle burst on completing first-launch setup (aligned with iOS VimeCelebration). */
@Composable
fun CelebrationBurst(modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    val palette = remember {
        listOf(VimeBlue, Color(0xFF34C759), Color(0xFFFF9500), Color(0xFFAF52DE), Color(0xFFFF2D55), Color(0xFF30B0C7))
    }
    Canvas(modifier.size(160.dp)) {
        val t = progress.value
        val center = Offset(size.width / 2f, size.height / 2f)
        val count = 18
        for (i in 0 until count) {
            val angle = (2.0 * Math.PI * i / count)
            val dist = size.minDimension * 0.45f * t
            val x = center.x + (cos(angle) * dist).toFloat()
            val y = center.y + (sin(angle) * dist).toFloat()
            val alpha = (1f - t).coerceIn(0f, 1f)
            val radius = (5.dp.toPx() * (1f - t * 0.45f)).coerceAtLeast(1.5f)
            drawCircle(palette[i % palette.size].copy(alpha = alpha), radius, Offset(x, y))
        }
    }
}

/** 4-step First Launch onboarding flow (aligned with iOS FirstLaunchView.swift). */
@Composable
fun FirstLaunchFlow(setup: SetupState, colors: AppColors, onFinish: () -> Unit) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var sampleText by rememberSaveable { mutableStateOf("") }

    // Auto-advance when system detects enablement / selection.
    LaunchedEffect(setup.enabled, setup.selected, step) {
        if (step == 1 && setup.enabled) step = 2
        else if (step == 2 && setup.selected) step = 3
    }

    Box(Modifier.fillMaxSize()) {
        VimeSkyBackdrop(colors.dark)
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    repeat(4) { i ->
                        Box(
                            Modifier.height(4.dp).width(if (i == step) 28.dp else 12.dp)
                                .clip(CircleShape)
                                .background(if (i <= step) colors.tint else colors.divider)
                        )
                    }
                }
                Text(tr("跳过"), color = colors.secondary, fontSize = 15.sp,
                    modifier = Modifier.clickable(onClick = onFinish).padding(6.dp))
            }

            Spacer(Modifier.weight(1f))

            when (step) {
                0 -> {
                    VimeLogo(colors.tint, 72.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(tr("欢迎使用 Vime"), color = colors.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        tr("完全离线的端侧中日英输入法。\n内置中文 v2 与日文 v6 语言模型，不申请网络权限，输入内容始终留在本机。"),
                        color = colors.secondary, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
                    )
                }
                1 -> {
                    Text(tr("第 2 步 · 启用键盘"), color = colors.tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(tr("在系统设置中打开 Vime"), color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(tr("点击下方按钮前往系统「屏幕键盘」列表并启用 Vime。"), color = colors.secondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(20.dp))
                    PrimaryPill(tr(if (setup.enabled) "✓ 已启用" else "前往系统设置"), colors) {
                        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    }
                }
                2 -> {
                    Text(tr("第 3 步 · 切换键盘"), color = colors.tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(tr("将当前输入法切到 Vime"), color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(tr("在系统输入法选择器中选中「Vime」。"), color = colors.secondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(20.dp))
                    PrimaryPill(tr(if (setup.selected) "✓ 已切换为 Vime" else "打开输入法选择器"), colors) {
                        context.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
                    }
                }
                else -> {
                    Box(contentAlignment = Alignment.Center) {
                        CelebrationBurst()
                        VimeLogo(Color(0xFF34C759), 56.dp)
                    }
                    Text(tr("准备就绪，来打一句试试"), color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 84.dp).clip(RoundedCornerShape(14.dp))
                            .background(colors.card).padding(14.dp),
                    ) {
                        if (sampleText.isEmpty()) Text(tr("试试输入 nihao 或 kyouhaiitenki"), color = colors.secondary.copy(alpha = 0.6f), fontSize = 16.sp)
                        BasicTextField(sampleText, { sampleText = it }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            textStyle = TextStyle(color = colors.text, fontSize = 16.sp), cursorBrush = SolidColor(colors.tint))
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            PrimaryPill(tr(if (step < 3) "继续" else "开始使用 Vime"), colors, modifier = Modifier.fillMaxWidth()) {
                if (step < 3) step++ else onFinish()
            }
        }
    }
}

@Composable
private fun PrimaryPill(label: String, colors: AppColors, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(14.dp)).background(colors.tint)
            .clickable(onClick = onClick).padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}
