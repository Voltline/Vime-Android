package com.voltline.vime.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voltline.vime.keyboard.Icon
import com.voltline.vime.keyboard.KeyIcon
import com.voltline.vime.keyboard.VimeBlue

/** The app's colours: iOS's grouped lists (VimeDesign), light and dark. */
data class AppColors(
    val background: Color, val card: Color, val text: Color, val secondary: Color,
    val divider: Color, val tint: Color, val fill: Color, val dark: Boolean,
) {
    companion object {
        fun of(dark: Boolean) = if (dark) AppColors(
            Color(0xFF000000), Color(0xFF1C1C1E), Color.White, Color(0x99EBEBF5), Color(0x33FFFFFF), VimeBlue, Color(0xFF2C2C2E), true,
        ) else AppColors(
            Color(0xFFF2F2F7), Color.White, Color.Black, Color(0x993C3C43), Color(0x1F3C3C43), VimeBlue, Color(0xFFE9E9EE), false,
        )
    }
}

@Composable
internal fun highContrastEnabled(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val bold = android.os.Build.VERSION.SDK_INT >= 31 && config.fontWeightAdjustment in 1..1000
    val contrast = android.os.Build.VERSION.SDK_INT >= 34 &&
        context.getSystemService(android.app.UiModeManager::class.java).contrast > 0f
    return bold || contrast || android.provider.Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
}

/** A section's small title above its group (AppSectionTitle). */
@Composable
fun SectionTitle(text: String, colors: AppColors) {
    Text(tr(text), color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp))
}

/** A footnote under a group. */
@Composable
fun Footnote(text: String, colors: AppColors) {
    Text(tr(text), color = colors.secondary, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

/** Rows on one rounded card, with hairlines between them. */
@Composable
fun Group(colors: AppColors, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.card)) { content() }
}

@Composable
fun RowDivider(colors: AppColors) {
    HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
}

/** A row: its title, an optional subtitle, and what sits on the right. */
@Composable
fun SettingRow(
    title: String, colors: AppColors, subtitle: String? = null, onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = if (subtitle != null) 10.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr(title), color = colors.text, fontSize = 17.sp)
            if (subtitle != null) Text(tr(subtitle), color = colors.secondary, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

/** A row that opens a page. */
@Composable
fun LinkRow(title: String, colors: AppColors, value: String? = null, subtitle: String? = null, onClick: () -> Unit) {
    SettingRow(title, colors, subtitle, onClick) {
        if (value != null) Text(tr(value), color = colors.secondary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp))
        Spacer(Modifier.width(6.dp))
        Icon(KeyIcon.ChevronRight, colors.secondary.copy(alpha = 0.5f), 14.dp)
    }
}

@Composable
fun ToggleRow(title: String, colors: AppColors, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    SettingRow(title, colors, subtitle, onClick = { onChange(!checked) }) {
        Switch(checked, onChange, colors = SwitchDefaults.colors(
            checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
            uncheckedTrackColor = colors.fill, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
        ))
    }
}

/** iOS's segmented control. */
@Composable
fun Segmented(options: List<String>, selected: Int, colors: AppColors, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.height(32.dp).clip(RoundedCornerShape(9.dp)).background(colors.fill).padding(2.dp)) {
        options.forEachIndexed { index, title ->
            val on = index == selected
            Box(
                Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(7.dp))
                    .background(if (on) (if (colors.dark) Color(0xFF636366) else Color.White) else Color.Transparent)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) { Text(tr(title), color = colors.text, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) }
        }
    }
}

/** A row with a segmented control under its title. */
@Composable
fun SegmentRow(title: String, colors: AppColors, options: List<String>, selected: Int, subtitle: String? = null,
               inset: Boolean = true, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().then(if (inset) Modifier.padding(horizontal = 16.dp, vertical = 12.dp) else Modifier.padding(bottom = 12.dp))) {
        Text(tr(title), color = colors.text, fontSize = 17.sp)
        if (subtitle != null) Text(tr(subtitle), color = colors.secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        Segmented(options, selected, colors, Modifier.fillMaxWidth(), onSelect)
    }
}

@Composable
fun SliderRow(title: String, colors: AppColors, value: Float, label: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr(title), color = colors.text, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(tr(label), color = colors.secondary, fontSize = 15.sp)
        }
        val labelText = tr(title)
        Slider(value, onChange, modifier = Modifier.semantics { contentDescription = labelText; stateDescription = label }, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = colors.tint, inactiveTrackColor = colors.fill))
    }
}

/** A titled block of explanation (AppInformationSection). */
@Composable
fun InfoBlock(title: String, colors: AppColors, vararg lines: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr(title), color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        for (line in lines) Text(tr(line), color = colors.secondary, fontSize = 14.sp, lineHeight = 20.sp)
    }
}
