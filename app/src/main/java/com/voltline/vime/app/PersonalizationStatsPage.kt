package com.voltline.vime.app

import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.json.JSONObject
import java.text.NumberFormat

/** Running totals of what the options did. Numbers only, no text. */
@Composable
internal fun PersonalizationStatsPage(colors: AppColors) {
    val context = LocalContext.current
    var counts by remember { mutableStateOf<JSONObject?>(null) }
    var loaded by remember { mutableStateOf(false) }
    val refresh = {
        LearningStore.personalization(context, "stats") { counts = it?.optJSONObject("counts"); loaded = true }
    }
    // Typing happens in other apps, so read again each time the page returns.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val totals = counts
    if (totals == null) {
        if (loaded) {
            Group(colors) { SettingRow("刷新", colors, onClick = refresh) }
            Footnote("暂时无法读取统计，请稍后重试。", colors)
        }
        return
    }
    StatRows(colors, totals, listOf(Stat("累计保留的输入", "kept"), Stat("其中主动点选", "taps")))
    Footnote(if (totals.optInt("kept") == 0) "暂无记录。打开个性化选项并重新打开键盘，输入一段文字后收起键盘，再回到这里。"
        else "每次完整输入且没有立即删除，记一次。最后一次可能要等切换输入框或关闭键盘后才计入。", colors)
    SectionTitle("学习简拼与混拼", colors)
    StatRows(colors, totals, listOf(Stat("学习全拼", "full"), Stat("学习简拼", "abbreviated"), Stat("学习混拼", "mixed"),
        Stat("扩大查找", "expanded"), Stat("找到额外候选", "extraOffered", "expanded"), Stat("选中额外候选", "extraChosen", "extraOffered")))
    Footnote("额外候选可能排在后面，需要滚动才能看到。", colors)
    SectionTitle("减少纠错干扰", colors)
    StatRows(colors, totals, listOf(Stat("纠错排在第二位", "correctionSecond"), Stat("主动跳过纠错", "confirmedSkip"),
        Stat("纠错移到第三位", "deferred", "correctionSecond"), Stat("选中前移的原拼候选", "choseLiteral"), Stat("仍选中后移的纠错", "choseDeferred")))
    Footnote("同类纠错要在同一次使用中多次跳过才会后移。这里是历次使用的累计次数。", colors)
    SectionTitle("按兴趣推荐简拼词", colors)
    StatRows(colors, totals, listOf(Stat("计入兴趣的词", "semanticLearned"), Stat("符合条件的简拼", "semanticTriggered"),
        Stat("找到推荐词", "semanticNominated", "semanticTriggered"), Stat("通过模型复核", "semanticPassed", "semanticNominated"),
        Stat("显示在第五位", "semanticShown", "semanticPassed"), Stat("选中推荐词", "semanticChosen", "semanticShown"),
        Stat("选中后立即删除", "semanticUndone", "semanticChosen")))
    Footnote("每次按键分别计数。计入 8 个词后开始推荐。只保存兴趣方向，不保存词语。", colors)
    Group(colors) {
        SettingRow("刷新", colors, onClick = refresh)
        RowDivider(colors)
        SettingRow("分享统计数字", colors, onClick = {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, totals.toString()), null))
        })
    }
    Footnote("只统计打开的选项，且只在允许学习的输入框中计数。统计只有累计数字，不含按键、候选或前文。关闭选项后数字仍会保留。", colors)
}

private class Stat(val title: String, val key: String, val of: String? = null)

/** "3 / 10" where a count is part of another that is not zero (iOS's rows). */
internal fun statValue(counts: JSONObject, key: String, of: String?): String {
    val format = NumberFormat.getIntegerInstance()
    val value = format.format(counts.optLong(key))
    val total = of?.let { counts.optLong(it) } ?: 0
    return if (total > 0) "$value / ${format.format(total)}" else value
}

@Composable
private fun StatRows(colors: AppColors, counts: JSONObject, rows: List<Stat>) = Group(colors) {
    rows.forEachIndexed { index, row ->
        if (index > 0) RowDivider(colors)
        SettingRow(row.title, colors) { Text(statValue(counts, row.key, row.of), color = colors.secondary, fontSize = 17.sp) }
    }
}
