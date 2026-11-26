package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * 排行榜时光机日期选择弹窗（Material 3 Expressive 规范）：
 * - 支持按年月日自由切换历史日期（YYYY-MM-DD），回溯 Pixiv 历史排行榜
 * - 包含常用快捷跳转（今日、昨日、7天前、30天前、1年前、5年前）
 * - 严格限制未来日期不可选（Pixiv 榜单不存在未来数据）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloRankingDatePickerDialog(
    currentDate: String?,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val today = remember { LocalDate.now() }
    val minDate = remember { LocalDate.of(2007, 9, 13) } // Pixiv 创办日期

    val initialSelected = remember(currentDate) {
        if (!currentDate.isNullOrBlank()) {
            try {
                LocalDate.parse(currentDate, DateTimeFormatter.ISO_LOCAL_DATE)
            } catch (_: Exception) {
                today
            }
        } else {
            today
        }
    }

    var selectedDate by remember { mutableStateOf(initialSelected) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(initialSelected)) }
    var showYearSelector by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 440.dp)
                .wrapContentHeight(),
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header with Time Machine Title
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "排行榜时光机",
                            style = typography.titleLargeEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "选择任意历史日期查看当日 Pixiv 榜单",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer
                    ) {
                        Text(
                            text = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                            style = typography.labelLargeEmphasized,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Quick presets row
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        "今日" to today,
                        "昨日" to today.minusDays(1),
                        "7天前" to today.minusDays(7),
                        "30天前" to today.minusDays(30),
                        "1年前" to today.minusYears(1),
                        "5年前" to today.minusYears(5)
                    )

                    presets.forEach { (label, date) ->
                        val isSelected = selectedDate == date
                        FilledTonalButton(
                            onClick = {
                                selectedDate = date
                                displayedMonth = YearMonth.from(date)
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (isSelected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                                contentColor = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(label, style = typography.labelSmall, fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Month / Year Navigation Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalIconButton(
                            onClick = { displayedMonth = displayedMonth.minusYears(1) },
                            modifier = Modifier.size(34.dp),
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Text("«", style = typography.titleMedium)
                        }
                        FilledTonalIconButton(
                            onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                            modifier = Modifier.size(34.dp),
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Text("‹", style = typography.titleMedium)
                        }
                    }

                    TextButton(
                        onClick = { showYearSelector = !showYearSelector },
                        shape = CircleShape
                    ) {
                        Text(
                            text = "${displayedMonth.year}年 ${displayedMonth.monthValue}月",
                            style = typography.titleMediumEmphasized,
                            color = colorScheme.primary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val canGoNextMonth = displayedMonth.isBefore(YearMonth.from(today))
                        val canGoNextYear = displayedMonth.plusYears(1).isBefore(YearMonth.from(today).plusMonths(1))

                        FilledTonalIconButton(
                            onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                            enabled = canGoNextMonth,
                            modifier = Modifier.size(34.dp),
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Text("›", style = typography.titleMedium)
                        }
                        FilledTonalIconButton(
                            onClick = { displayedMonth = displayedMonth.plusYears(1) },
                            enabled = canGoNextYear,
                            modifier = Modifier.size(34.dp),
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Text("»", style = typography.titleMedium)
                        }
                    }
                }

                if (showYearSelector) {
                    // Quick Year Grid
                    val currentYear = today.year
                    val years = (2007..currentYear).toList().reversed()
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.height(200.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(years) { year ->
                            val isYearSelected = displayedMonth.year == year
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isYearSelected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                                contentColor = if (isYearSelected) colorScheme.onPrimary else colorScheme.onSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        displayedMonth = displayedMonth.withYear(year)
                                        showYearSelector = false
                                    }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$year",
                                        style = typography.labelLarge,
                                        fontWeight = if (isYearSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Weekday headers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        val daysOfWeek = listOf(
                            DayOfWeek.SUNDAY,
                            DayOfWeek.MONDAY,
                            DayOfWeek.TUESDAY,
                            DayOfWeek.WEDNESDAY,
                            DayOfWeek.THURSDAY,
                            DayOfWeek.FRIDAY,
                            DayOfWeek.SATURDAY
                        )
                        daysOfWeek.forEach { dow ->
                            val name = dow.getDisplayName(TextStyle.SHORT, Locale.CHINESE)
                            Text(
                                text = name,
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Calendar Days Grid
                    val firstDayOfMonth = displayedMonth.atDay(1)
                    val daysInMonth = displayedMonth.lengthOfMonth()
                    val leadingEmptySlots = firstDayOfMonth.dayOfWeek.value % 7

                    val totalCells = leadingEmptySlots + daysInMonth
                    val rows = (totalCells + 6) / 7

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (row in 0 until rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                for (col in 0 until 7) {
                                    val cellIndex = row * 7 + col
                                    val dayNum = cellIndex - leadingEmptySlots + 1

                                    if (dayNum in 1..daysInMonth) {
                                        val date = displayedMonth.atDay(dayNum)
                                        val isSelected = date == selectedDate
                                        val isToday = date == today
                                        val isFuture = date.isAfter(today)
                                        val isBeforePixiv = date.isBefore(minDate)
                                        val isEnabled = !isFuture && !isBeforePixiv

                                        val bgColor = when {
                                            isSelected -> colorScheme.primary
                                            isToday -> colorScheme.primaryContainer.copy(alpha = 0.4f)
                                            else -> Color.Transparent
                                        }

                                        val textColor = when {
                                            !isEnabled -> colorScheme.onSurface.copy(alpha = 0.25f)
                                            isSelected -> colorScheme.onPrimary
                                            isToday -> colorScheme.primary
                                            else -> colorScheme.onSurface
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .padding(2.dp)
                                                .clip(CircleShape)
                                                .background(bgColor)
                                                .then(
                                                    if (isToday && !isSelected) {
                                                        Modifier.border(1.dp, colorScheme.primary, CircleShape)
                                                    } else Modifier
                                                )
                                                .clickable(enabled = isEnabled) {
                                                    selectedDate = date
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$dayNum",
                                                style = typography.bodyMedium,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                color = textColor
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1f).padding(2.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Bottom Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            selectedDate = today
                            displayedMonth = YearMonth.from(today)
                        }
                    ) {
                        Text("回今天")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = CircleShape
                        ) {
                            Text("取消")
                        }

                        Button(
                            onClick = {
                                onDateSelected(selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE))
                                onDismiss()
                            },
                            shape = CircleShape
                        ) {
                            Text("穿越前往")
                        }
                    }
                }
            }
        }
    }
}
