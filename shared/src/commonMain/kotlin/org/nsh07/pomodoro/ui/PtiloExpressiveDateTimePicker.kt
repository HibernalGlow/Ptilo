package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import com.kizitonwose.calendar.core.OutDateStyle
import com.kizitonwose.calendar.core.daysOfWeek
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minusMonth
import kotlinx.datetime.number
import kotlinx.datetime.plusMonth
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.application.pixivPublicationDay
import org.ptilo.core.domain.currentTimeMillis
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear

/**
 * Unified Material 3 Expressive DateTime Range Dialog:
 * - Top persistent granularity switcher (`年 | 月 | 日` or `年 | 月 | 日 | 时 | 分`); selecting a value
 *   NEVER forces auto-advancing to the next granularity.
 * - Day grid powered by `kizitonwose/Calendar` (`HorizontalCalendar`), Year/Month/Hour/Minute
 *   powered by matching MD3E grids (with configurable minute step 1/5/10/15m).
 * - Direct keyboard text input always available alongside visual grid selection.
 * - Optional "不限时间" toggle for unrestricted collection or unfiltered browsing.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloExpressiveDateTimeRangeDialog(
    title: String,
    subtitle: String? = null,
    includeTime: Boolean,
    allowUnrestricted: Boolean,
    initialUnrestricted: Boolean = false,
    initialStart: ExpressiveDateTime? = null,
    initialEnd: ExpressiveDateTime? = null,
    confirmLabel: String = "应用",
    onDismiss: () -> Unit,
    onConfirm: (ExpressiveDateTimeRangeResult) -> Unit
) {
    val today = remember { pixivPublicationDay(currentTimeMillis()) }
    val defaultStart = remember(today) { ExpressiveDateTime.fromLocalDate(today, 0, 0) }
    val defaultEnd = remember(today) { ExpressiveDateTime.fromLocalDate(today, 23, 59) }

    var unrestricted by remember { mutableStateOf(allowUnrestricted && initialUnrestricted) }
    var startValue by remember { mutableStateOf(initialStart) }
    var endValue by remember { mutableStateOf(initialEnd) }
    var editingEnd by remember { mutableStateOf(false) }
    var granularity by remember { mutableStateOf(DateTimeGranularity.DAY) }
    var minuteStep by remember { mutableStateOf(MinuteStep.FIVE) }

    val activeValue = if (editingEnd) endValue else startValue
    val fallbackDisplay = if (editingEnd) defaultEnd else defaultStart
    val displayValue = activeValue ?: fallbackDisplay

    var textDraft by remember(editingEnd, activeValue, includeTime) {
        mutableStateOf(activeValue?.toCompactLabel(includeTime).orEmpty())
    }
    var textInvalid by remember(editingEnd, activeValue) { mutableStateOf(false) }

    fun updateActive(next: ExpressiveDateTime?) {
        unrestricted = false
        if (editingEnd) endValue = next else startValue = next
    }

    val rangeValid = unrestricted ||
        startValue == null ||
        endValue == null ||
        startValue!! <= endValue!!

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(min = 340.dp, max = 520.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = typography.titleLargeEmphasized, color = colorScheme.onSurface)
                        if (!subtitle.isNullOrBlank()) {
                            Text(subtitle, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                    }
                    FilledTonalIconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }

                // Quick range presets + optional "不限时间"
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (allowUnrestricted) {
                        QuickRangePill(
                            label = "不限时间",
                            selected = unrestricted,
                            emphasized = true,
                            onClick = {
                                unrestricted = true
                                startValue = null
                                endValue = null
                            }
                        )
                    }
                    listOf(
                        "24h" to 1,
                        "近 7 天" to 7,
                        "近 30 天" to 30,
                        "近半年" to 180,
                        "近 1 年" to 365
                    ).forEach { (label, days) ->
                        val startDay = LocalDate.fromEpochDays(today.toEpochDays() - (days - 1))
                        val isMatch = !unrestricted &&
                            startValue?.toLocalDate() == startDay &&
                            endValue?.toLocalDate() == today
                        QuickRangePill(
                            label = label,
                            selected = isMatch,
                            onClick = {
                                unrestricted = false
                                startValue = ExpressiveDateTime.fromLocalDate(startDay, 0, 0)
                                endValue = ExpressiveDateTime.fromLocalDate(today, 23, 59)
                            }
                        )
                    }
                }

                // Start / End endpoint selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                ) {
                    val startText = if (unrestricted) "不限" else startValue?.toCompactLabel(includeTime) ?: "不限开始"
                    val endText = if (unrestricted) "不限" else endValue?.toCompactLabel(includeTime) ?: "至今"
                    listOf(false to ("开始 · $startText"), true to ("结束 · $endText")).forEachIndexed { idx, (isEnd, label) ->
                        val selected = !unrestricted && editingEnd == isEnd
                        ToggleButton(
                            checked = selected,
                            onCheckedChange = {
                                unrestricted = false
                                editingEnd = isEnd
                            },
                            shapes = if (idx == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
                            else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            colors = ToggleButtonDefaults.colors(
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurfaceVariant,
                                checkedContainerColor = colorScheme.primaryContainer,
                                checkedContentColor = colorScheme.onPrimaryContainer
                            ),
                            buttonSize = ToggleButtonSize.Small,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Text(label, style = typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (unrestricted) {
                    Surface(
                        shape = shapes.large,
                        color = colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "已选择「不限时间」",
                                style = typography.titleSmall,
                                color = colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "将不受投稿日期窗口限制，直接按最新顺序处理；点上方任意快捷区间或「开始 / 结束」即可随时切换为自定义时间范围。",
                                style = typography.bodySmall,
                                color = colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                } else {
                    // Persistent top granularity switcher (NEVER auto-advances on selection)
                    ExpressiveGranularityBar(
                        selected = granularity,
                        value = displayValue,
                        includeTime = includeTime,
                        onSelect = { granularity = it }
                    )

                    // Direct keyboard input always available
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = { raw ->
                            textDraft = raw
                            if (raw.isBlank()) {
                                textInvalid = false
                                updateActive(null)
                            } else {
                                val parsed = ExpressiveDateTime.parseFlexible(
                                    raw = raw,
                                    defaultHour = if (editingEnd) 23 else 0,
                                    defaultMinute = if (editingEnd) 59 else 0
                                )
                                if (parsed != null) {
                                    textInvalid = false
                                    updateActive(parsed)
                                } else {
                                    textInvalid = true
                                }
                            }
                        },
                        singleLine = true,
                        isError = textInvalid || !rangeValid,
                        shape = CircleShape,
                        label = {
                            Text(
                                if (includeTime) "直接输入（YYYY-MM-DD HH:mm 或留空不限）"
                                else "直接输入（YYYY-MM-DD 或留空不限）",
                                style = typography.labelSmall
                            )
                        },
                        trailingIcon = if (textDraft.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = {
                                        textDraft = ""
                                        textInvalid = false
                                        updateActive(null)
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "清除", modifier = Modifier.size(15.dp))
                                }
                            }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Active granularity grid surface
                    Surface(
                        shape = shapes.large,
                        color = colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val motion = motionScheme
                        AnimatedContent(
                            targetState = granularity,
                            transitionSpec = {
                                fadeIn(motion.fastEffectsSpec()).togetherWith(fadeOut(motion.fastEffectsSpec()))
                            },
                            label = "expressive_datetime_granularity",
                            modifier = Modifier.fillMaxWidth().padding(12.dp)
                        ) { activeGranularity ->
                            when (activeGranularity) {
                                DateTimeGranularity.YEAR -> ExpressiveYearGrid(
                                    selectedYear = displayValue.year,
                                    currentYear = today.year,
                                    onSelectYear = { y -> updateActive(displayValue.withYear(y)) }
                                )
                                DateTimeGranularity.MONTH -> ExpressiveMonthGrid(
                                    year = displayValue.year,
                                    selectedMonth = displayValue.month,
                                    onChangeYear = { y -> updateActive(displayValue.withYear(y)) },
                                    onSelectMonth = { m -> updateActive(displayValue.withMonth(m)) }
                                )
                                DateTimeGranularity.DAY -> ExpressiveKizitonwoseDayGrid(
                                    selectedDate = activeValue?.toLocalDate(),
                                    displayDate = displayValue.toLocalDate(),
                                    today = today,
                                    rangeStart = startValue?.toLocalDate(),
                                    rangeEnd = endValue?.toLocalDate(),
                                    onSelectDate = { date -> updateActive(displayValue.withDate(date)) }
                                )
                                DateTimeGranularity.HOUR -> ExpressiveHourGrid(
                                    selectedHour = displayValue.hour,
                                    onSelectHour = { h -> updateActive(displayValue.withHour(h)) },
                                    onQuickTime = { h, m -> updateActive(displayValue.withHour(h).withMinute(m)) }
                                )
                                DateTimeGranularity.MINUTE -> ExpressiveMinuteGrid(
                                    selectedMinute = displayValue.minute,
                                    step = minuteStep,
                                    onStepChange = { minuteStep = it },
                                    onSelectMinute = { m -> updateActive(displayValue.withMinute(m)) }
                                )
                            }
                        }
                    }

                    if (!rangeValid) {
                        Text(
                            text = "开始时间不能晚于结束时间",
                            style = typography.labelSmall,
                            color = colorScheme.error
                        )
                    }
                }

                // Footer actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!unrestricted && (startValue != null || endValue != null)) {
                        TextButton(
                            onClick = {
                                startValue = null
                                endValue = null
                                textDraft = ""
                                textInvalid = false
                            }
                        ) { Text("清空区间") }
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = onDismiss, shape = CircleShape) { Text("取消") }
                    Button(
                        enabled = rangeValid && !textInvalid,
                        shape = CircleShape,
                        onClick = {
                            onConfirm(
                                ExpressiveDateTimeRangeResult(
                                    unrestricted = unrestricted || (startValue == null && endValue == null),
                                    start = if (unrestricted) null else startValue,
                                    end = if (unrestricted) null else endValue
                                )
                            )
                        }
                    ) { Text(confirmLabel) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveGranularityBar(
    selected: DateTimeGranularity,
    value: ExpressiveDateTime,
    includeTime: Boolean,
    onSelect: (DateTimeGranularity) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val tabs = remember(includeTime) {
        if (includeTime) DateTimeGranularity.entries
        else listOf(DateTimeGranularity.YEAR, DateTimeGranularity.MONTH, DateTimeGranularity.DAY)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        tabs.forEachIndexed { idx, item ->
            val isSelected = selected == item
            val chipLabel = when (item) {
                DateTimeGranularity.YEAR -> "${value.year}年"
                DateTimeGranularity.MONTH -> "${value.month}月"
                DateTimeGranularity.DAY -> "${value.day}日"
                DateTimeGranularity.HOUR -> "${value.hour.toString().padStart(2, '0')}时"
                DateTimeGranularity.MINUTE -> "${value.minute.toString().padStart(2, '0')}分"
            }
            ToggleButton(
                checked = isSelected,
                onCheckedChange = {
                    if (!isSelected) haptic.performSegmentTick()
                    onSelect(item)
                },
                shapes = when (idx) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurfaceVariant,
                    checkedContainerColor = colorScheme.primary,
                    checkedContentColor = colorScheme.onPrimary
                ),
                buttonSize = ToggleButtonSize.Small,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Text(
                    text = chipLabel,
                    style = typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExpressiveYearGrid(
    selectedYear: Int,
    currentYear: Int,
    onSelectYear: (Int) -> Unit
) {
    val pageSize = 12
    var pageStart by remember(selectedYear) {
        val aligned = ((selectedYear - ExpressiveDateTime.MIN_YEAR) / pageSize) * pageSize + ExpressiveDateTime.MIN_YEAR
        mutableIntStateOf(aligned.coerceIn(ExpressiveDateTime.MIN_YEAR, ExpressiveDateTime.MAX_YEAR - pageSize + 1))
    }
    val years = remember(pageStart) {
        (pageStart until (pageStart + pageSize).coerceAtMost(ExpressiveDateTime.MAX_YEAR + 1)).toList()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = { pageStart = (pageStart - pageSize).coerceAtLeast(ExpressiveDateTime.MIN_YEAR) },
                enabled = pageStart > ExpressiveDateTime.MIN_YEAR,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) { Text("« -12年", style = typography.labelSmall) }
            Text("${years.first()} – ${years.last()}", style = typography.labelLarge, color = colorScheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onSelectYear(currentYear) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("今年", style = typography.labelSmall) }
                FilledTonalButton(
                    onClick = {
                        pageStart = (pageStart + pageSize).coerceAtMost(ExpressiveDateTime.MAX_YEAR - pageSize + 1)
                    },
                    enabled = pageStart + pageSize <= ExpressiveDateTime.MAX_YEAR,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("+12年 »", style = typography.labelSmall) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().height(132.dp)
        ) {
            items(years) { year ->
                GridCellPill(
                    label = "$year",
                    selected = year == selectedYear,
                    isToday = year == currentYear,
                    onClick = { onSelectYear(year) }
                )
            }
        }
    }
}

@Composable
private fun ExpressiveMonthGrid(
    year: Int,
    selectedMonth: Int,
    onChangeYear: (Int) -> Unit,
    onSelectMonth: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = { onChangeYear((year - 1).coerceAtLeast(ExpressiveDateTime.MIN_YEAR)) },
                enabled = year > ExpressiveDateTime.MIN_YEAR,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) { Text("‹ ${year - 1}", style = typography.labelSmall) }
            Text("${year}年", style = typography.titleSmall, color = colorScheme.onSurface)
            FilledTonalButton(
                onClick = { onChangeYear((year + 1).coerceAtMost(ExpressiveDateTime.MAX_YEAR)) },
                enabled = year < ExpressiveDateTime.MAX_YEAR,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) { Text("${year + 1} ›", style = typography.labelSmall) }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().height(132.dp)
        ) {
            items((1..12).toList()) { month ->
                GridCellPill(
                    label = "${month}月",
                    selected = month == selectedMonth,
                    isToday = false,
                    onClick = { onSelectMonth(month) }
                )
            }
        }
    }
}

/**
 * Standard calendar day grid powered by `kizitonwose/Calendar` (`HorizontalCalendar`).
 * Selecting a day updates the state immediately and keeps the user on the Day grid.
 */
@Composable
private fun ExpressiveKizitonwoseDayGrid(
    selectedDate: LocalDate?,
    displayDate: LocalDate,
    today: LocalDate,
    rangeStart: LocalDate?,
    rangeEnd: LocalDate?,
    onSelectDate: (LocalDate) -> Unit
) {
    val scope = rememberCoroutineScope()
    val startMonth = remember { YearMonth(ExpressiveDateTime.MIN_YEAR, 1) }
    val endMonth = remember { YearMonth(ExpressiveDateTime.MAX_YEAR, 12) }
    val targetMonth = remember(displayDate.year, displayDate.month) {
        YearMonth(displayDate.year, displayDate.month)
    }
    val daysOfWeek = remember { daysOfWeek(firstDayOfWeek = DayOfWeek.MONDAY) }
    val calendarState = rememberCalendarState(
        startMonth = startMonth,
        endMonth = endMonth,
        firstVisibleMonth = targetMonth,
        firstDayOfWeek = DayOfWeek.MONDAY,
        outDateStyle = OutDateStyle.EndOfRow
    )

    LaunchedEffect(targetMonth) {
        if (calendarState.firstVisibleMonth.yearMonth != targetMonth) {
            calendarState.scrollToMonth(targetMonth)
        }
    }

    val visibleMonth = calendarState.firstVisibleMonth.yearMonth
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = {
                    val prev = visibleMonth.minusMonth()
                    if (prev >= startMonth) scope.launch { calendarState.animateScrollToMonth(prev) }
                },
                enabled = visibleMonth > startMonth,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) { Text("‹ 上月", style = typography.labelSmall) }

            Text(
                text = "${visibleMonth.year}年 ${visibleMonth.month.number}月",
                style = typography.titleSmall,
                color = colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        onSelectDate(today)
                        scope.launch { calendarState.animateScrollToMonth(YearMonth(today.year, today.month)) }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("今天", style = typography.labelSmall) }
                FilledTonalButton(
                    onClick = {
                        val next = visibleMonth.plusMonth()
                        if (next <= endMonth) scope.launch { calendarState.animateScrollToMonth(next) }
                    },
                    enabled = visibleMonth < endMonth,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("下月 ›", style = typography.labelSmall) }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            daysOfWeek.forEach { dow ->
                Text(
                    text = dow.shortChineseLabel(),
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalCalendar(
            state = calendarState,
            modifier = Modifier.fillMaxWidth(),
            dayContent = { day ->
                ExpressiveCalendarDayCell(
                    day = day,
                    isSelected = day.date == selectedDate && day.position == DayPosition.MonthDate,
                    isToday = day.date == today && day.position == DayPosition.MonthDate,
                    isRangeEndpoint = day.position == DayPosition.MonthDate &&
                        (day.date == rangeStart || day.date == rangeEnd),
                    isInRange = day.position == DayPosition.MonthDate &&
                        rangeStart != null && rangeEnd != null &&
                        day.date > rangeStart && day.date < rangeEnd,
                    onClick = { onSelectDate(day.date) }
                )
            }
        )
    }
}

@Composable
private fun ExpressiveCalendarDayCell(
    day: CalendarDay,
    isSelected: Boolean,
    isToday: Boolean,
    isRangeEndpoint: Boolean,
    isInRange: Boolean,
    onClick: () -> Unit
) {
    val inMonth = day.position == DayPosition.MonthDate
    val bg = when {
        isSelected -> colorScheme.primary
        isRangeEndpoint -> colorScheme.secondaryContainer
        isInRange -> colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    val fg = when {
        isSelected -> colorScheme.onPrimary
        isRangeEndpoint -> colorScheme.onSecondaryContainer
        isInRange -> colorScheme.onPrimaryContainer
        inMonth -> colorScheme.onSurface
        else -> colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    }
    val cellShape = if (isInRange) RoundedCornerShape(8.dp) else CircleShape
    Box(
        modifier = Modifier
            .aspectRatio(1.15f)
            .padding(2.dp)
            .clip(cellShape)
            .background(bg)
            .clickable(enabled = inMonth, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = cellShape,
            color = Color.Transparent,
            border = if (isToday && !isSelected) BorderStroke(1.2.dp, colorScheme.primary) else null
        ) {
            Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = day.date.day.toString(),
                    style = typography.labelMedium,
                    fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                    color = fg
                )
            }
        }
    }
}

@Composable
private fun ExpressiveHourGrid(
    selectedHour: Int,
    onSelectHour: (Int) -> Unit,
    onQuickTime: (Int, Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("选择小时（24 小时制）", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuickRangePill(label = "00:00", selected = false, onClick = { onQuickTime(0, 0) })
                QuickRangePill(label = "12:00", selected = false, onClick = { onQuickTime(12, 0) })
                QuickRangePill(label = "23:59", selected = false, onClick = { onQuickTime(23, 59) })
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().height(168.dp)
        ) {
            items((0..23).toList()) { hour ->
                GridCellPill(
                    label = hour.toString().padStart(2, '0'),
                    selected = hour == selectedHour,
                    isToday = false,
                    onClick = { onSelectHour(hour) }
                )
            }
        }
    }
}

@Composable
private fun ExpressiveMinuteGrid(
    selectedMinute: Int,
    step: MinuteStep,
    onStepChange: (MinuteStep) -> Unit,
    onSelectMinute: (Int) -> Unit
) {
    val minutes = remember(step) { step.minutes() }
    val columns = when (step) {
        MinuteStep.ONE -> 6
        MinuteStep.FIVE -> 4
        MinuteStep.TEN -> 3
        MinuteStep.FIFTEEN -> 4
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("分钟步长", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MinuteStep.entries.forEach { candidate ->
                    QuickRangePill(
                        label = candidate.label,
                        selected = step == candidate,
                        onClick = { onStepChange(candidate) }
                    )
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp, max = 188.dp)
        ) {
            items(minutes) { minute ->
                GridCellPill(
                    label = minute.toString().padStart(2, '0'),
                    selected = minute == selectedMinute,
                    isToday = false,
                    onClick = { onSelectMinute(minute) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GridCellPill(
    label: String,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.surfaceContainerHigh,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "dt_cell_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "dt_cell_fg"
    )
    val shape = if (selected) CircleShape else RoundedCornerShape(12.dp)
    Surface(
        shape = shape,
        color = bg,
        border = if (isToday && !selected) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.7f)) else null,
        modifier = Modifier
            .height(36.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickRangePill(
    label: String,
    selected: Boolean,
    emphasized: Boolean = false,
    onClick: () -> Unit
) {
    val bg = when {
        selected && emphasized -> colorScheme.primary
        selected -> colorScheme.primaryContainer
        else -> colorScheme.surfaceContainerHigh
    }
    val fg = when {
        selected && emphasized -> colorScheme.onPrimary
        selected -> colorScheme.onPrimaryContainer
        else -> colorScheme.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = bg,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

private fun DayOfWeek.shortChineseLabel(): String = when (this) {
    DayOfWeek.MONDAY -> "一"
    DayOfWeek.TUESDAY -> "二"
    DayOfWeek.WEDNESDAY -> "三"
    DayOfWeek.THURSDAY -> "四"
    DayOfWeek.FRIDAY -> "五"
    DayOfWeek.SATURDAY -> "六"
    DayOfWeek.SUNDAY -> "日"
}
