package dev.cubewhy.notesapp.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.core.HomePreviewTextColor
import dev.cubewhy.notesapp.data.NoteAttachment
import dev.cubewhy.notesapp.data.NoteSummary
import dev.cubewhy.notesapp.ui.components.EmptyState
import dev.cubewhy.notesapp.ui.components.NoteSummaryCard
import java.io.File
import java.text.DateFormatSymbols
import java.util.Locale

enum class HeatmapMetric {
    CREATED,
    UPDATED
}

private data class HeatmapDayCell(
    val epochDay: Long,
    val count: Int,
    val level: Int,
    val inRange: Boolean
)

private data class HeatmapGridData(
    val weeks: List<List<HeatmapDayCell>>,
    val monthLabels: Map<Int, String>,
    val totalNotes: Int,
    val activeDays: Int,
    val longestStreak: Int,
    val currentStreak: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeatmapScreen(
    notes: List<NoteSummary>,
    homeFontSizeSp: Int,
    previewMaxLines: Int,
    homePreviewTextColor: HomePreviewTextColor,
    listState: LazyListState,
    gridScrollState: ScrollState,
    autoScrollToEnd: Boolean,
    onAutoScrollConsumed: () -> Unit,
    metric: HeatmapMetric,
    selectedYear: Int?,
    selectedEpochDay: Long?,
    onMetricChange: (HeatmapMetric) -> Unit,
    onSelectedYearChange: (Int?) -> Unit,
    onSelectedEpochDayChange: (Long?) -> Unit,
    onNoteClick: (String) -> Unit,
    onBack: () -> Unit,
    resolveAttachmentFile: (NoteAttachment) -> File
) {
    val todayEpochDay = remember { DateUtils.todayEpochDay() }
    val currentYear = remember(todayEpochDay) { DateUtils.dateFromEpochDay(todayEpochDay).year }

    val availableYears = remember(notes, metric, currentYear) {
        val years = notes.map { note ->
            val ts = if (metric == HeatmapMetric.CREATED) note.createdAt else note.updatedAt
            DateUtils.dateFromEpochDay(DateUtils.epochDayFromMillis(ts)).year
        }.toMutableSet()
        years.add(currentYear)
        years.sortedDescending()
    }

    LaunchedEffect(availableYears, selectedYear) {
        if (selectedYear != null && selectedYear !in availableYears) {
            onSelectedYearChange(null)
        }
    }

    val notesByEpochDay = remember(notes, metric) {
        notes.groupBy { note ->
            val ts = if (metric == HeatmapMetric.CREATED) note.createdAt else note.updatedAt
            DateUtils.epochDayFromMillis(ts)
        }
    }

    val gridData = remember(notesByEpochDay, selectedYear, todayEpochDay) {
        buildHeatmapGridData(
            notesByEpochDay = notesByEpochDay,
            selectedYear = selectedYear,
            todayEpochDay = todayEpochDay
        )
    }

    val selectedDayNotes = remember(selectedEpochDay, notesByEpochDay) {
        selectedEpochDay?.let { notesByEpochDay[it].orEmpty() }.orEmpty()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_heatmap)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "metric_selector") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = metric == HeatmapMetric.CREATED,
                        onClick = { onMetricChange(HeatmapMetric.CREATED) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text(stringResource(R.string.heatmap_metric_created))
                    }
                    SegmentedButton(
                        selected = metric == HeatmapMetric.UPDATED,
                        onClick = { onMetricChange(HeatmapMetric.UPDATED) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text(stringResource(R.string.heatmap_metric_updated))
                    }
                }
            }

            item(key = "year_selector") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "past_year") {
                        FilterChip(
                            selected = selectedYear == null,
                            onClick = {
                                onSelectedYearChange(null)
                                onSelectedEpochDayChange(null)
                            },
                            label = { Text(stringResource(R.string.heatmap_past_year)) }
                        )
                    }
                    items(availableYears, key = { it }) { year ->
                        FilterChip(
                            selected = selectedYear == year,
                            onClick = {
                                onSelectedYearChange(year)
                                onSelectedEpochDayChange(null)
                            },
                            label = { Text(year.toString()) }
                        )
                    }
                }
            }

            item(key = "stats_row") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HeatmapStatCard(
                        value = gridData.totalNotes.toString(),
                        label = stringResource(R.string.heatmap_stat_notes),
                        modifier = Modifier.weight(1f)
                    )
                    HeatmapStatCard(
                        value = gridData.activeDays.toString(),
                        label = stringResource(R.string.heatmap_stat_active_days),
                        modifier = Modifier.weight(1f)
                    )
                    HeatmapStatCard(
                        value = if (selectedYear == null) {
                            gridData.currentStreak.toString()
                        } else {
                            gridData.longestStreak.toString()
                        },
                        label = stringResource(
                            if (selectedYear == null) {
                                R.string.heatmap_stat_current_streak
                            } else {
                                R.string.heatmap_stat_longest_streak
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item(key = "heatmap_card") {
                HeatmapGridCard(
                    gridData = gridData,
                    scrollState = gridScrollState,
                    autoScrollToEnd = autoScrollToEnd,
                    onAutoScrollConsumed = onAutoScrollConsumed,
                    selectedEpochDay = selectedEpochDay,
                    onSelectDay = { epochDay ->
                        onSelectedEpochDayChange(if (selectedEpochDay == epochDay) null else epochDay)
                    }
                )
            }

            item(key = "selected_day_header") {
                val day = selectedEpochDay
                AnimatedContent(
                    targetState = day,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                    label = "heatmapSelectedDayHeader"
                ) { currentDay ->
                    if (currentDay != null) {
                        val dateText = DateUtils.formatEpochDay(currentDay)
                        val count = notesByEpochDay[currentDay]?.size ?: 0
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, start = 4.dp, end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.heatmap_day_summary, dateText, count),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.heatmap_tap_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (selectedEpochDay != null && selectedDayNotes.isEmpty()) {
                item(key = "selected_day_empty") {
                    EmptyState(
                        icon = Icons.Outlined.GridOn,
                        title = stringResource(R.string.heatmap_no_notes_on_day),
                        subtitle = stringResource(R.string.heatmap_no_notes_on_day_subtitle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    )
                }
            } else {
                items(selectedDayNotes, key = { it.id }) { note ->
                    NoteSummaryCard(
                        note = note,
                        isSelected = false,
                        isSelectionMode = false,
                        isGrid = false,
                        noteFontSizeSp = homeFontSizeSp,
                        previewMaxLines = previewMaxLines,
                        previewTextColor = homePreviewTextColor,
                        resolveAttachmentFile = resolveAttachmentFile,
                        onClick = { onNoteClick(note.id) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatmapStatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeatmapGridCard(
    gridData: HeatmapGridData,
    scrollState: ScrollState,
    autoScrollToEnd: Boolean,
    onAutoScrollConsumed: () -> Unit,
    selectedEpochDay: Long?,
    onSelectDay: (Long) -> Unit
) {
    val cellSize = 14.dp
    val cellGap = 3.dp
    val columnStep = cellSize + cellGap
    val density = LocalDensity.current

    LaunchedEffect(autoScrollToEnd, gridData) {
        if (autoScrollToEnd) {
            scrollState.scrollTo(scrollState.maxValue)
            onAutoScrollConsumed()
        }
    }

    val weekdayLabels = remember {
        val shortDays = DateFormatSymbols.getInstance(Locale.getDefault()).shortWeekdays
        // Calendar: 1=Sun, 2=Mon, ..., 7=Sat -> our rows are Mon(0)..Sun(6)
        listOf(
            shortDays[2], // Mon
            "",
            shortDays[4], // Wed
            "",
            shortDays[6], // Fri
            "",
            ""
        )
    }

    val levelColors = listOf(
        heatmapLevelColor(0),
        heatmapLevelColor(1),
        heatmapLevelColor(2),
        heatmapLevelColor(3),
        heatmapLevelColor(4)
    )
    val selectedBorderColor = MaterialTheme.colorScheme.onSurface
    val gridWidth = if (gridData.weeks.isEmpty()) 0.dp else columnStep * gridData.weeks.size - cellGap
    val gridHeight = cellSize * 7 + cellGap * 6

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                // Fixed weekday labels column
                Column(
                    verticalArrangement = Arrangement.spacedBy(cellGap),
                    modifier = Modifier.padding(top = 20.dp, end = 6.dp)
                ) {
                    weekdayLabels.forEach { label ->
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.height(cellSize)
                        ) {
                            if (label.isNotEmpty()) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Horizontally scrollable weeks grid
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState)
                ) {
                    // Month labels header
                    Box(
                        modifier = Modifier
                            .height(18.dp)
                            .width(columnStep * gridData.weeks.size)
                    ) {
                        gridData.monthLabels.forEach { (weekIndex, monthText) ->
                            Text(
                                text = monthText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(start = columnStep * weekIndex)
                            )
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    // Single Canvas for the 7 x N grid to avoid hundreds of layout nodes
                    Canvas(
                        modifier = Modifier
                            .width(gridWidth)
                            .height(gridHeight)
                            .pointerInput(gridData, onSelectDay) {
                                detectTapGestures { offset ->
                                    val stepPx = with(density) { columnStep.toPx() }
                                    val weekIdx = (offset.x / stepPx).toInt()
                                    val dayIdx = (offset.y / stepPx).toInt()
                                    if (weekIdx in gridData.weeks.indices && dayIdx in 0..6) {
                                        val cell = gridData.weeks[weekIdx][dayIdx]
                                        if (cell.inRange) {
                                            onSelectDay(cell.epochDay)
                                        }
                                    }
                                }
                            }
                    ) {
                        val cellPx = cellSize.toPx()
                        val stepPx = columnStep.toPx()
                        val cornerPx = 3.dp.toPx()
                        val cornerRadius = CornerRadius(cornerPx, cornerPx)
                        val borderPx = 1.5.dp.toPx()
                        val cellRectSize = Size(cellPx, cellPx)
                        val borderRectSize = Size(cellPx - borderPx, cellPx - borderPx)

                        gridData.weeks.forEachIndexed { w, week ->
                            val x = w * stepPx
                            week.forEachIndexed { d, cell ->
                                if (!cell.inRange) return@forEachIndexed
                                val y = d * stepPx
                                drawRoundRect(
                                    color = levelColors[cell.level.coerceIn(0, 4)],
                                    topLeft = Offset(x, y),
                                    size = cellRectSize,
                                    cornerRadius = cornerRadius
                                )
                                if (selectedEpochDay == cell.epochDay) {
                                    drawRoundRect(
                                        color = selectedBorderColor,
                                        topLeft = Offset(x + borderPx / 2f, y + borderPx / 2f),
                                        size = borderRectSize,
                                        cornerRadius = cornerRadius,
                                        style = Stroke(width = borderPx)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Legend row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.heatmap_legend_less),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    levelColors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(2.5.dp))
                                .background(color)
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.heatmap_legend_more),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun heatmapLevelColor(level: Int): Color {
    val scheme = MaterialTheme.colorScheme
    return when (level) {
        0 -> scheme.surfaceContainerHighest
        1 -> scheme.primary.copy(alpha = 0.28f)
        2 -> scheme.primary.copy(alpha = 0.52f)
        3 -> scheme.primary.copy(alpha = 0.76f)
        else -> scheme.primary
    }
}

/**
 * Day of week for an epoch day (1970-01-01 was Thursday).
 * Returns 0 = Monday .. 6 = Sunday.
 */
private fun dayOfWeekMon0(epochDay: Long): Int =
    Math.floorMod(epochDay + 3L, 7L).toInt()

private fun buildHeatmapGridData(
    notesByEpochDay: Map<Long, List<NoteSummary>>,
    selectedYear: Int?,
    todayEpochDay: Long
): HeatmapGridData {
    val rangeStart: Long
    val rangeEnd: Long
    if (selectedYear == null) {
        // Rolling 52 weeks ending today (inclusive)
        rangeEnd = todayEpochDay
        rangeStart = todayEpochDay - 364L
    } else {
        rangeStart = DateUtils.epochDayFromDate(selectedYear, 1, 1)
        rangeEnd = DateUtils.epochDayFromDate(selectedYear, 12, 31)
    }

    val countsInRange = HashMap<Long, Int>()
    var totalNotes = 0
    var maxCount = 0
    notesByEpochDay.forEach { (day, notes) ->
        if (day in rangeStart..rangeEnd && notes.isNotEmpty()) {
            countsInRange[day] = notes.size
            totalNotes += notes.size
            if (notes.size > maxCount) maxCount = notes.size
        }
    }

    val gridStart = rangeStart - dayOfWeekMon0(rangeStart)
    val gridEnd = rangeEnd + (6 - dayOfWeekMon0(rangeEnd))
    val totalDays = (gridEnd - gridStart + 1).toInt()
    val weekCount = totalDays / 7

    val shortMonths = DateFormatSymbols.getInstance(Locale.getDefault()).shortMonths
    val monthLabels = LinkedHashMap<Int, String>()
    var lastLabeledMonth = -1
    var lastLabeledWeek = -4

    val weeks = ArrayList<List<HeatmapDayCell>>(weekCount)
    for (w in 0 until weekCount) {
        val weekCells = ArrayList<HeatmapDayCell>(7)
        for (d in 0 until 7) {
            val epochDay = gridStart + w * 7L + d
            val inRange = epochDay in rangeStart..rangeEnd
            val count = if (inRange) countsInRange[epochDay] ?: 0 else 0
            val level = computeIntensityLevel(count, maxCount)
            weekCells.add(
                HeatmapDayCell(
                    epochDay = epochDay,
                    count = count,
                    level = level,
                    inRange = inRange
                )
            )
            if (inRange) {
                val date = DateUtils.dateFromEpochDay(epochDay)
                if (date.month != lastLabeledMonth && (date.day <= 7 || w == 0) && w - lastLabeledWeek >= 3) {
                    val monthName = shortMonths.getOrNull(date.month - 1).orEmpty()
                    if (monthName.isNotEmpty()) {
                        monthLabels[w] = monthName
                        lastLabeledMonth = date.month
                        lastLabeledWeek = w
                    }
                }
            }
        }
        weeks.add(weekCells)
    }

    // Compute longest streak in range
    var longestStreak = 0
    var runningStreak = 0
    var day = rangeStart
    while (day <= rangeEnd) {
        if ((countsInRange[day] ?: 0) > 0) {
            runningStreak++
            if (runningStreak > longestStreak) longestStreak = runningStreak
        } else {
            runningStreak = 0
        }
        day++
    }

    // Compute current streak ending today (or yesterday if no notes yet today)
    var currentStreak = 0
    var cursor = if ((notesByEpochDay[todayEpochDay]?.size ?: 0) > 0) {
        todayEpochDay
    } else {
        todayEpochDay - 1L
    }
    while ((notesByEpochDay[cursor]?.size ?: 0) > 0) {
        currentStreak++
        cursor--
    }

    return HeatmapGridData(
        weeks = weeks,
        monthLabels = monthLabels,
        totalNotes = totalNotes,
        activeDays = countsInRange.size,
        longestStreak = longestStreak,
        currentStreak = currentStreak
    )
}

private fun computeIntensityLevel(count: Int, maxCount: Int): Int {
    if (count <= 0) return 0
    if (maxCount <= 1) return 4
    val ratio = count.toFloat() / maxCount.toFloat()
    return when {
        ratio <= 0.25f -> 1
        ratio <= 0.50f -> 2
        ratio <= 0.75f -> 3
        else -> 4
    }
}
