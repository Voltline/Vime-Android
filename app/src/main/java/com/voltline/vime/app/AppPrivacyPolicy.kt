package com.voltline.vime.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The full policy, the same documents as iOS's PrivacyPolicy*.json: a
 *  paragraph of inline Markdown (bold only), or a table shown as one card per row. */
internal class PrivacyPolicy(
    val updated: String, val effective: String, val scope: String, val introduction: String,
    val highlights: List<String>, val sections: List<Section>,
) {
    sealed interface Block {
        data class Text(val text: String) : Block
        data class Table(val columns: List<String>, val rows: List<List<String>>) : Block
    }
    class Section(val title: String, val paragraphs: List<Block>)

    companion object {
        /** Translations sit beside the Simplified Chinese source as PrivacyPolicy-<language>.json. */
        fun load(context: Context, locale: AppLocale): PrivacyPolicy {
            val name = when (locale) {
                AppLocale.ZhHant, AppLocale.Japanese, AppLocale.English, AppLocale.Korean -> "PrivacyPolicy-${locale.code}.json"
                else -> "PrivacyPolicy.json"
            }
            val text = runCatching { context.assets.open("privacy/$name") }.getOrElse { context.assets.open("privacy/PrivacyPolicy.json") }
                .use { it.readBytes().decodeToString() }
            val json = JSONObject(text)
            fun strings(array: JSONArray) = List(array.length()) { array.getString(it) }
            val sections = json.getJSONArray("sections").let { list ->
                List(list.length()) { i ->
                    val section = list.getJSONObject(i)
                    val paragraphs = section.getJSONArray("paragraphs")
                    Section(section.getString("title"), List(paragraphs.length()) { j ->
                        when (val item = paragraphs.get(j)) {
                            is JSONObject -> Block.Table(strings(item.getJSONArray("columns")),
                                item.getJSONArray("rows").let { rows -> List(rows.length()) { strings(rows.getJSONArray(it)) } })
                            else -> Block.Text(item.toString())
                        }
                    })
                }
            }
            return PrivacyPolicy(json.getString("updated"), json.getString("effective"), json.getString("scope"),
                json.getString("introduction"), strings(json.getJSONArray("highlights")), sections)
        }
    }
}

/** `**bold**` spans of the policy's inline Markdown. */
private fun markdown(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { index, part ->
        if (index % 2 == 1) { pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold)); append(part); pop() } else append(part)
    }
}

/** PrivacyPolicyView: header, key points, contents that jump to each section,
 *  the sections, and a way to contact the developer. */
@Composable
fun PrivacyPolicyPage(colors: AppColors) {
    val context = LocalContext.current
    val locale = LocalAppLocale.current
    val policy by produceState<Result<PrivacyPolicy>?>(null, locale) {
        value = withContext(Dispatchers.IO) { runCatching { PrivacyPolicy.load(context, locale) } }
    }
    val result = policy ?: return
    val loaded = result.getOrNull() ?: run {
        Text(tr("隐私政策文件未找到"), color = colors.secondary, fontSize = 15.sp, modifier = Modifier.padding(16.dp))
        return
    }
    val scope = rememberCoroutineScope()
    val anchors = remember(loaded) { List(loaded.sections.size) { BringIntoViewRequester() } }
    val body = 15.sp
    val lines = 23.sp
    SelectionContainer {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Vime for Android 隐私政策"), color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(tr("更新日期：%@\n生效日期：%@").replaceFirst("%@", loaded.updated).replaceFirst("%@", loaded.effective),
                    color = colors.secondary, fontSize = 14.sp, lineHeight = 21.sp)
                Text(loaded.scope, color = colors.text, fontSize = 14.sp, lineHeight = 21.sp)
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).heightIn(min = 0.5.dp).background(colors.divider))
                Text(markdown(loaded.introduction), color = colors.text, fontSize = body, lineHeight = lines)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.tint.copy(alpha = 0.08f)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("要点速览"), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                for (item in loaded.highlights) Row {
                    Box(Modifier.padding(top = 9.dp, end = 10.dp).size(6.dp).clip(CircleShape).background(colors.tint))
                    Text(markdown(item), color = colors.text, fontSize = body, lineHeight = lines)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("目录"), color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                loaded.sections.forEachIndexed { index, section ->
                    Text(section.title, color = colors.tint, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().clickable { scope.launch { anchors[index].bringIntoView() } }
                            .heightIn(min = 32.dp).padding(vertical = 6.dp))
                }
            }
            loaded.sections.forEachIndexed { index, section ->
                Column(Modifier.bringIntoViewRequester(anchors[index]), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(section.title, color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    for (block in section.paragraphs) when (block) {
                        is PrivacyPolicy.Block.Text -> Text(markdown(block.text), color = colors.text, fontSize = body, lineHeight = lines)
                        is PrivacyPolicy.Block.Table -> PolicyTable(block, colors)
                    }
                }
            }
            Text(tr("联系开发者"), color = colors.tint, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Voltline/Vime-Android/issues")))
                }.padding(vertical = 8.dp))
        }
    }
}

/** Phone-width tables: each row is a card, its first cell the card title. */
@Composable
private fun PolicyTable(table: PrivacyPolicy.Block.Table, colors: AppColors) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in table.rows) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.card).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(row.firstOrNull().orEmpty(), color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                for ((column, cell) in table.columns.zip(row).drop(1)) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(column, color = colors.secondary, fontSize = 12.sp)
                    Text(markdown(cell), color = colors.text, fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}
