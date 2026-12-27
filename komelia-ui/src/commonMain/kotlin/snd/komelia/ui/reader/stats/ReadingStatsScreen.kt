package snd.komelia.ui.reader.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_cancel
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.navigation_back
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_duration_hours_minutes
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_duration_less_than_min
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_duration_minutes
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_edit_goal
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_edit_goal_custom
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_edit_goal_hint
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_edit_goal_save
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_edit_goal_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_empty_banner_body
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_empty_banner_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_finished_books_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_finished_books_heading
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_goal_label
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_goal_none
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_goal_reached
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_heading
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_less
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_more
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_selected_day
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_kpi_active_days
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_kpi_finished
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_kpi_streak
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_kpi_streak_days
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_kpi_total
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_period_day
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_period_month
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_period_week
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_period_year
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_screen_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_today_heading
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_top_books_heading
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_top_books_sessions
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_trend_heading
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import snd.komelia.reader.BookReadingTotal
import snd.komelia.reader.HeatmapDayBucket
import snd.komelia.reader.ReadingCompletionRecord
import snd.komelia.reader.ReadingGoalSettings
import snd.komelia.reader.ReadingStatsSummary
import snd.komelia.reader.aggregateReadingStats
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.LocalKomeliaLayout
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.ReadingDesign
import snd.komelia.ui.book.BookScreen
import snd.komelia.ui.common.components.BrowsePageHeader
import snd.komelia.ui.common.components.KomeliaPageScaffold
import snd.komelia.ui.common.components.LocalNavigationBarInset
import snd.komelia.ui.platform.BackPressHandler
import snd.komga.client.book.KomgaBookId
import kotlin.time.Clock

internal enum class StatsPeriod {
    DAY,
    WEEK,
    MONTH,
    YEAR,
}

class ReadingStatsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val factory = LocalViewModelFactory.current
        val statsRepo = factory.getReadingStatsRepository()
        val scope = rememberCoroutineScope()

        val sessions by remember(statsRepo) { statsRepo.observeSessions() }
            .collectAsState(initial = emptyList())
        val completions by remember(statsRepo) { statsRepo.observeCompletions() }
            .collectAsState(initial = emptyList())
        val goal by remember(statsRepo) { statsRepo.observeGoal() }
            .collectAsState(initial = ReadingGoalSettings())

        val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
        var period by rememberSaveable { mutableStateOf(StatsPeriod.DAY) }
        var heatmapYear by rememberSaveable { mutableStateOf(today.year) }

        val summary = remember(sessions, completions, goal, today, heatmapYear) {
            aggregateReadingStats(
                sessions = sessions,
                completions = completions,
                goal = goal,
                today = today,
                heatmapYear = heatmapYear,
            )
        }

        ReadingStatsContent(
            summary = summary,
            period = period,
            today = today,
            onPeriodChange = { period = it },
            onHeatmapYearChange = { year -> heatmapYear = year.coerceIn(2000, today.year) },
            onSaveGoal = { minutes ->
                scope.launch {
                    statsRepo.saveGoal(
                        goal.copy(
                            minutesPerDay = minutes.coerceIn(0, 1440),
                            updatedAt = Clock.System.now().toEpochMilliseconds(),
                        )
                    )
                }
            },
            onOpenBook = { bookId ->
                navigator push BookScreen(KomgaBookId(bookId), BookSiblingsContext.Series)
            },
            onBack = { navigator.pop() },
        )
        BackPressHandler { navigator.pop() }
    }
}

@Composable
internal fun ReadingStatsContent(
    summary: ReadingStatsSummary,
    period: StatsPeriod,
    today: LocalDate,
    onPeriodChange: (StatsPeriod) -> Unit,
    onHeatmapYearChange: (Int) -> Unit,
    onSaveGoal: (Int) -> Unit,
    onOpenBook: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val layout = LocalKomeliaLayout.current
    var showGoalDialog by remember { mutableStateOf(false) }

    KomeliaPageScaffold(
        modifier = modifier,
        topBar = {
            BrowsePageHeader(
                title = stringResource(Res.string.stats_screen_title),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(Res.string.navigation_back))
                    }
                },
            )
        },
    ) { topInset ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = layout.contentMaxWidth)
                    .fillMaxSize()
                    .testTag("stats-list"),
                contentPadding = PaddingValues(
                    start = ReadingDesign.pageInset,
                    end = ReadingDesign.pageInset,
                    top = topInset + 8.dp,
                    bottom = LocalNavigationBarInset.current + 20.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hero") {
                    StatsHeroCard(
                        summary = summary,
                        onEditGoal = { showGoalDialog = true },
                    )
                }
                if (summary.totalElapsedMs == 0L && summary.completedBooks.isEmpty()) {
                    item(key = "empty-hint") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().testTag("stats-empty-banner"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.stats_empty_banner_title),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = stringResource(Res.string.stats_empty_banner_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item(key = "trends") {
                    StatsTrendCard(
                        summary = summary,
                        period = period,
                        onPeriodChange = onPeriodChange,
                    )
                }
                item(key = "heatmap") {
                    StatsHeatmapCard(
                        heatmapYear = summary.heatmapYear,
                        today = today,
                        days = summary.heatmapDays,
                        onYearChange = onHeatmapYearChange,
                    )
                }
                if (summary.topBooks.isNotEmpty()) {
                    item(key = "top-books") {
                        StatsTopBooksCard(
                            books = summary.topBooks.take(10),
                            onOpenBook = onOpenBook,
                        )
                    }
                }
                item(key = "finished-books") {
                    StatsFinishedBooksCard(
                        completedBooks = summary.completedBooks,
                        onOpenBook = onOpenBook,
                    )
                }
            }
        }
    }

    if (showGoalDialog) {
        EditDailyGoalDialog(
            currentMinutes = summary.dailyGoalMinutes,
            onDismiss = { showGoalDialog = false },
            onConfirm = { newMinutes ->
                showGoalDialog = false
                onSaveGoal(newMinutes)
            },
        )
    }
}

@Composable
private fun StatsHeroCard(
    summary: ReadingStatsSummary,
    onEditGoal: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("stats-hero-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(Res.string.stats_today_heading),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = formatReadingDuration(summary.todayElapsedMs),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (summary.todayGoalMet) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.testTag("stats-goal-met-badge"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = stringResource(Res.string.stats_goal_reached),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }
                TextButton(
                    onClick = onEditGoal,
                    modifier = Modifier.testTag("stats-edit-goal-button"),
                ) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(Res.string.stats_edit_goal))
                }
            }

            if (summary.dailyGoalMinutes > 0) {
                val goalMs = summary.dailyGoalMinutes * 60_000f
                val progress = (summary.todayElapsedMs.toFloat() / goalMs).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(Res.string.stats_goal_label, summary.dailyGoalMinutes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                }
            } else {
                Text(
                    text = stringResource(Res.string.stats_goal_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatsKpiCell(
                    label = stringResource(Res.string.stats_kpi_streak),
                    value = stringResource(Res.string.stats_kpi_streak_days, summary.currentStreakDays),
                    modifier = Modifier.weight(1f),
                )
                StatsKpiCell(
                    label = stringResource(Res.string.stats_kpi_total),
                    value = formatReadingDuration(summary.totalElapsedMs),
                    modifier = Modifier.weight(1f),
                )
                StatsKpiCell(
                    label = stringResource(Res.string.stats_kpi_active_days),
                    value = summary.activeDaysCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                StatsKpiCell(
                    label = stringResource(Res.string.stats_kpi_finished),
                    value = summary.finishedBooksCount.toString(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StatsKpiCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class StatsBarEntry(
    val key: String,
    val shortLabel: String,
    val detailLabel: String,
    val elapsedMs: Long,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsTrendCard(
    summary: ReadingStatsSummary,
    period: StatsPeriod,
    onPeriodChange: (StatsPeriod) -> Unit,
) {
    val bars = remember(summary, period) {
        when (period) {
            StatsPeriod.DAY -> summary.dailySeries.map {
                StatsBarEntry(
                    key = it.date.toString(),
                    shortLabel = "${it.date.day}",
                    detailLabel = it.date.toString(),
                    elapsedMs = it.elapsedMs,
                )
            }
            StatsPeriod.WEEK -> summary.weeklySeries.map {
                StatsBarEntry(
                    key = it.weekStart.toString(),
                    shortLabel = "${it.weekStart.month.ordinal + 1}/${it.weekStart.day}",
                    detailLabel = "${it.weekStart} ~ ${it.weekEnd}",
                    elapsedMs = it.elapsedMs,
                )
            }
            StatsPeriod.MONTH -> summary.monthlySeries.map {
                val monthPadded = it.month.toString().padStart(2, '0')
                StatsBarEntry(
                    key = "${it.year}-$monthPadded",
                    shortLabel = "${it.month}",
                    detailLabel = "${it.year}-$monthPadded",
                    elapsedMs = it.elapsedMs,
                )
            }
            StatsPeriod.YEAR -> summary.yearlySeries.map {
                StatsBarEntry(
                    key = "${it.year}",
                    shortLabel = "${it.year}",
                    detailLabel = "${it.year}",
                    elapsedMs = it.elapsedMs,
                )
            }
        }
    }
    val periodTotalMs = remember(bars) { bars.sumOf { it.elapsedMs } }
    val maxElapsedMs = remember(bars) { bars.maxOfOrNull { it.elapsedMs }?.coerceAtLeast(1L) ?: 1L }
    var selectedKey by remember(period) { mutableStateOf<String?>(null) }
    val selectedBar = bars.firstOrNull { it.key == selectedKey }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("stats-trend-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.stats_trend_heading),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (selectedBar != null) {
                        "${selectedBar.detailLabel} · ${formatReadingDuration(selectedBar.elapsedMs)}"
                    } else {
                        formatReadingDuration(periodTotalMs)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = period == StatsPeriod.DAY,
                    onClick = { onPeriodChange(StatsPeriod.DAY) },
                    label = { Text(stringResource(Res.string.stats_period_day)) },
                    modifier = Modifier.testTag("stats-period-day"),
                )
                FilterChip(
                    selected = period == StatsPeriod.WEEK,
                    onClick = { onPeriodChange(StatsPeriod.WEEK) },
                    label = { Text(stringResource(Res.string.stats_period_week)) },
                    modifier = Modifier.testTag("stats-period-week"),
                )
                FilterChip(
                    selected = period == StatsPeriod.MONTH,
                    onClick = { onPeriodChange(StatsPeriod.MONTH) },
                    label = { Text(stringResource(Res.string.stats_period_month)) },
                    modifier = Modifier.testTag("stats-period-month"),
                )
                FilterChip(
                    selected = period == StatsPeriod.YEAR,
                    onClick = { onPeriodChange(StatsPeriod.YEAR) },
                    label = { Text(stringResource(Res.string.stats_period_year)) },
                    modifier = Modifier.testTag("stats-period-year"),
                )
            }

            val labelStride = when {
                bars.size <= 7 -> 1
                else -> 2
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEachIndexed { index, entry ->
                    val selected = entry.key == selectedKey
                    val ratio = (entry.elapsedMs.toFloat() / maxElapsedMs.toFloat()).coerceIn(0f, 1f)
                    val barHeight = when {
                        entry.elapsedMs <= 0L -> 4.dp
                        else -> (108f * ratio).dp.coerceAtLeast(8.dp)
                    }
                    val barColor = when {
                        entry.elapsedMs <= 0L -> MaterialTheme.colorScheme.surfaceVariant
                        selected -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                selectedKey = if (selected) null else entry.key
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(112.dp),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(barColor),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        val showLabel = index % labelStride == 0 || index == bars.lastIndex || selected
                        Text(
                            text = if (showLabel) entry.shortLabel else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsHeatmapCard(
    heatmapYear: Int,
    today: LocalDate,
    days: List<HeatmapDayBucket>,
    onYearChange: (Int) -> Unit,
) {
    var selectedDay by remember(heatmapYear) { mutableStateOf<HeatmapDayBucket?>(null) }
    val weeks = remember(heatmapYear, days) {
        val jan1 = LocalDate(heatmapYear, 1, 1)
        val leadingBlanks = (jan1.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal + 7) % 7
        val padded = List<HeatmapDayBucket?>(leadingBlanks) { null } + days
        padded.chunked(7)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("stats-heatmap-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.stats_heatmap_heading),
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onYearChange(heatmapYear - 1) },
                        modifier = Modifier.testTag("stats-heatmap-prev-year"),
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, null)
                    }
                    Text(
                        text = heatmapYear.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.testTag("stats-heatmap-year"),
                    )
                    IconButton(
                        onClick = { onYearChange(heatmapYear + 1) },
                        enabled = heatmapYear < today.year,
                        modifier = Modifier.testTag("stats-heatmap-next-year"),
                    ) {
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                }
            }

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cellSize = 11.dp
                val gap = 3.dp
                val scroll = key(heatmapYear) {
                    // Keep future weeks reachable, but start with the latest elapsed week in view.
                    val latestWeek = weeks.indexOfLast { week -> week.any { it != null && it.date <= today } }
                    val end = with(LocalDensity.current) {
                        (latestWeek + 1) * cellSize.roundToPx() + latestWeek * gap.roundToPx()
                    }
                    rememberScrollState(initial = (end - constraints.maxWidth).coerceAtLeast(0))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scroll),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    for (week in weeks) {
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            for (row in 0 until 7) {
                                val cell = week.getOrNull(row)
                                if (cell == null) {
                                    Spacer(Modifier.size(cellSize))
                                } else {
                                    val isSelected = selectedDay?.date == cell.date
                                    val cellColor = heatmapLevelColor(cell.level)
                                    val borderColor = if (isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        cellColor
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(cellSize)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(cellColor)
                                            .border(if (isSelected) 1.dp else 0.dp, borderColor, RoundedCornerShape(2.dp))
                                            .clickable {
                                                selectedDay = if (isSelected) null else cell
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val selectedText = selectedDay?.let { day ->
                    stringResource(
                        Res.string.stats_heatmap_selected_day,
                        day.date.toString(),
                        formatReadingDuration(day.elapsedMs),
                    )
                }.orEmpty()
                Text(
                    text = selectedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.stats_heatmap_less),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    for (level in 0..4) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(heatmapLevelColor(level)),
                        )
                    }
                    Text(
                        text = stringResource(Res.string.stats_heatmap_more),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun heatmapLevelColor(level: Int) = when (level) {
    1 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    2 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
    3 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    4 -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.surfaceVariant
}

@Composable
private fun StatsTopBooksCard(
    books: List<BookReadingTotal>,
    onOpenBook: (String) -> Unit,
) {
    val maxBookMs = remember(books) { books.maxOfOrNull { it.totalElapsedMs }?.coerceAtLeast(1L) ?: 1L }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("stats-top-books-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(Res.string.stats_top_books_heading),
                style = MaterialTheme.typography.titleMedium,
            )
            books.forEachIndexed { index, book ->
                val ratio = (book.totalElapsedMs.toFloat() / maxBookMs.toFloat()).coerceIn(0.05f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onOpenBook(book.bookId) }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${index + 1}.",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = book.bookTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${formatReadingDuration(book.totalElapsedMs)} · ${
                                stringResource(Res.string.stats_top_books_sessions, book.sessionCount)
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsFinishedBooksCard(
    completedBooks: List<ReadingCompletionRecord>,
    onOpenBook: (String) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("stats-finished-books-card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.stats_finished_books_heading),
                style = MaterialTheme.typography.titleMedium,
            )
            if (completedBooks.isEmpty()) {
                Text(
                    text = stringResource(Res.string.stats_finished_books_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                completedBooks.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onOpenBook(item.bookId) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = item.bookTitle.ifBlank { item.bookId },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = item.localDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditDailyGoalDialog(
    currentMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val presets = listOf(15, 30, 45, 60)
    var inputText by remember { mutableStateOf(currentMinutes.toString()) }
    val parsedMinutes = inputText.trim().toIntOrNull()?.coerceIn(0, 1440)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.stats_edit_goal_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.stats_edit_goal_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = parsedMinutes == preset,
                            onClick = { inputText = preset.toString() },
                            label = { Text(stringResource(Res.string.stats_duration_minutes, preset)) },
                            modifier = Modifier.testTag("stats-goal-preset-$preset"),
                        )
                    }
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { raw ->
                        if (raw.length <= 4 && raw.all { it.isDigit() }) {
                            inputText = raw
                        }
                    },
                    label = { Text(stringResource(Res.string.stats_edit_goal_custom)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("stats-goal-custom-input"),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedMinutes != null,
                onClick = { parsedMinutes?.let(onConfirm) },
                modifier = Modifier.testTag("stats-goal-save"),
            ) {
                Text(stringResource(Res.string.stats_edit_goal_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.book_annotations_cancel))
            }
        },
    )
}

@Composable
private fun formatReadingDuration(elapsedMs: Long): String {
    if (elapsedMs <= 0L) return stringResource(Res.string.stats_duration_minutes, 0)
    if (elapsedMs < 60_000L) return stringResource(Res.string.stats_duration_less_than_min)
    val totalMinutes = (elapsedMs / 60_000L).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        stringResource(Res.string.stats_duration_hours_minutes, hours, minutes)
    } else {
        stringResource(Res.string.stats_duration_minutes, minutes)
    }
}
