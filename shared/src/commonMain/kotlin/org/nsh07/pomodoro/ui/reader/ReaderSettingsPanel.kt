package org.nsh07.pomodoro.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.reader.ReaderPreferences
import kotlin.math.roundToInt

/**
 * Material 3 Expressive 风格阅读器设置面板，完整对齐原版 Shaft V3 阅读器配置：
 * - 外观与主题：7 套原版纸张/夜间配色色板、滚动/分页模式、字体、亮度与常亮/沉浸开关；
 * - 排版参数：字号步进器与滑块、行距、段距、字距、字重、首行缩进、边距、最大宽度；
 * - 朗读与辅助：原生 TTS 语速/音调/语言、自动滚动速度、护眼休息提醒、一键还原默认。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderSettingsPanel(
    platform: ReaderPlatform,
    settings: ReaderPreferences,
    initialSection: Int = 0,
    update: (ReaderPreferences) -> Unit
) {
    var section by remember(initialSection) { mutableIntStateOf(initialSection) }
    val tabs = listOf("外观主题", "排版参数", "朗读与辅助")

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        org.nsh07.pomodoro.ui.PtiloConnectedTabGroup(
            items = tabs.indices.toList(),
            selectedItem = section,
            label = { tabs[it] },
            onSelect = { section = it },
            fillWidth = true
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (section) {
                0 -> ReaderAppearanceSection(platform, settings, update)
                1 -> ReaderTypographySection(settings, update)
                else -> ReaderAssistSection(platform, settings, update)
            }
        }
    }
}

@Composable
private fun ReaderAppearanceSection(
    platform: ReaderPlatform,
    settings: ReaderPreferences,
    update: (ReaderPreferences) -> Unit
) {
    Text("纸张与夜间主题", style = typography.titleSmall, color = colorScheme.onSurface)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        shaftReaderThemes.forEach { preset ->
            val selected = settings.theme == preset.id
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { update(settings.copy(theme = preset.id)) }
                    .padding(4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = preset.paper,
                    border = BorderStroke(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) colorScheme.primary else colorScheme.outlineVariant
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (selected) "✓" else "文",
                            color = preset.ink,
                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                Text(
                    text = preset.label,
                    style = typography.labelSmall,
                    color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }

    ReaderPillOptions(
        label = "翻页方式",
        selected = settings.mode,
        options = listOf("scroll" to "上下滚动", "paged" to "左右分页"),
        update = { update(settings.copy(mode = it)) }
    )

    /*
     * Kototoro 排版引擎暂时停用，保留源码以备后续恢复。
    ReaderPillOptions(
        label = "排版引擎",
        selected = if (settings.engineLayout) "engine" else "classic",
        options = listOf("classic" to "经典布局", "engine" to "引擎布局"),
        tagPrefix = "novel_reader_engine",
    ) { value -> update(settings.copy(engineLayout = value == "engine")) }
    */

    if (settings.mode == "paged") {
        ReaderSwitchRow("从右向左翻页（日式排版）", settings.rightToLeft) {
            update(settings.copy(rightToLeft = it))
        }
    }

    ReaderPillOptions(
        label = "正文字体",
        selected = settings.font,
        options = listOf("serif" to "衬线", "sans" to "无衬线", "mono" to "等宽", "system" to "系统"),
        update = { update(settings.copy(font = it)) }
    )

    if (platform.supportsBrightness) {
        ReaderSwitchRow("跟随系统亮度", settings.brightness < 0f) {
            update(settings.copy(brightness = if (it) -1f else 0.5f))
        }
        if (settings.brightness >= 0f) {
            ReaderSliderCard("屏幕亮度", "${(settings.brightness * 100).roundToInt()}%", settings.brightness, 0.05f..1f) {
                update(settings.copy(brightness = it))
            }
        }
    }
    if (platform.supportsKeepScreen) {
        ReaderSwitchRow("阅读时保持屏幕常亮", settings.keepScreenOn) {
            update(settings.copy(keepScreenOn = it))
        }
    }
    if (platform.supportsFullscreen) {
        ReaderSwitchRow("沉浸模式隐藏底部导航栏", settings.fullscreen) {
            update(settings.copy(fullscreen = it))
        }
    }
}

@Composable
private fun ReaderTypographySection(
    settings: ReaderPreferences,
    update: (ReaderPreferences) -> Unit
) {
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("字号", style = typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        onClick = { update(settings.copy(fontSize = (settings.fontSize - 1f).coerceAtLeast(12f))) },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) { Text("A-") }
                    Text("${settings.fontSize.roundToInt()} sp", style = typography.labelLarge, color = colorScheme.primary)
                    FilledTonalButton(
                        onClick = { update(settings.copy(fontSize = (settings.fontSize + 1f).coerceAtMost(48f))) },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) { Text("A+") }
                }
            }
            Slider(
                value = settings.fontSize,
                onValueChange = { update(settings.copy(fontSize = it.roundToInt().toFloat())) },
                valueRange = 12f..48f
            )
        }
    }

    ReaderSliderCard("行距", "${(settings.lineHeight * 100).roundToInt() / 100f}x", settings.lineHeight, 1.1f..2.8f) {
        update(settings.copy(lineHeight = it))
    }
    ReaderSliderCard("段距", "${(settings.paragraphSpacing * 100).roundToInt() / 100f}", settings.paragraphSpacing, 0f..3f) {
        update(settings.copy(paragraphSpacing = it))
    }
    ReaderSliderCard("字距", "${(settings.letterSpacing * 10).roundToInt() / 10f} sp", settings.letterSpacing, -0.5f..4f) {
        update(settings.copy(letterSpacing = it))
    }
    ReaderSliderCard("字重", "${settings.weight}", settings.weight.toFloat(), 100f..900f) {
        update(settings.copy(weight = (it / 100f).roundToInt() * 100))
    }
    ReaderSliderCard("首行缩进", "${settings.indent} 字", settings.indent.toFloat(), 0f..4f) {
        update(settings.copy(indent = it.roundToInt()))
    }
    ReaderSliderCard("左右边距", "${settings.horizontalMargin.roundToInt()} dp", settings.horizontalMargin, 0f..96f) {
        update(settings.copy(horizontalMargin = it))
    }
    ReaderSliderCard("上下边距", "${settings.verticalMargin.roundToInt()} dp", settings.verticalMargin, 0f..96f) {
        update(settings.copy(verticalMargin = it))
    }
    ReaderSliderCard("正文最大宽度", "${settings.maxWidth.roundToInt()} dp", settings.maxWidth, 280f..1600f) {
        update(settings.copy(maxWidth = it))
    }
}

@Composable
private fun ReaderAssistSection(
    platform: ReaderPlatform,
    settings: ReaderPreferences,
    update: (ReaderPreferences) -> Unit
) {
    if (platform.speechAvailable) {
        ReaderSliderCard("朗读语速（原生 TTS）", "${(settings.speechRate * 100).roundToInt() / 100f}x", settings.speechRate, 0.5f..3f) {
            update(settings.copy(speechRate = it))
        }
        ReaderSliderCard("朗读音调", "${(settings.speechPitch * 100).roundToInt() / 100f}", settings.speechPitch, 0.5f..2f) {
            update(settings.copy(speechPitch = it))
        }
        ReaderPillOptions(
            label = "朗读语言",
            selected = settings.speechLocale,
            options = listOf("" to "自动/系统", "zh" to "中文", "ja" to "日语", "en" to "英语"),
            update = { update(settings.copy(speechLocale = it)) }
        )
        TextButton(
            onClick = { platform.openTtsSettings() },
            modifier = Modifier.padding(start = 2.dp)
        ) {
            Text("打开系统 TTS 语音引擎设置", style = typography.labelMedium, color = colorScheme.primary)
        }
    }
    ReaderSliderCard("自动滚动速度", "${settings.autoScrollSpeed.roundToInt()} dp/s", settings.autoScrollSpeed, 4f..150f) {
        update(settings.copy(autoScrollSpeed = it))
    }
    ReaderSliderCard(
        label = "护眼休息提醒",
        valueText = if (settings.eyeBreakMinutes == 0) "已关闭" else "${settings.eyeBreakMinutes} 分钟",
        value = settings.eyeBreakMinutes.toFloat(),
        range = 0f..120f
    ) {
        update(settings.copy(eyeBreakMinutes = it.roundToInt()))
    }
    Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) {
        OutlinedButton(onClick = { update(ReaderPreferences()) }, shape = CircleShape) {
            Text("恢复默认阅读设置")
        }
    }
}

@Composable
private fun ReaderPillOptions(
    label: String,
    selected: String,
    options: List<Pair<String, String>>,
    tagPrefix: String? = null,
    update: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = typography.labelLarge, color = colorScheme.onSurface)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (value, name) ->
                FilterChip(
                    selected = selected == value,
                    onClick = { update(value) },
                    label = { Text(name, maxLines = 1) },
                    shape = CircleShape,
                    modifier = if (tagPrefix != null) Modifier.testTag("${tagPrefix}_$value") else Modifier,
                )
            }
        }
    }
}

@Composable
private fun ReaderSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ReaderSliderCard(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = typography.labelLarge)
                Text(valueText, style = typography.labelMedium, color = colorScheme.primary)
            }
            Slider(value = value, onValueChange = onValueChange, valueRange = range)
        }
    }
}
