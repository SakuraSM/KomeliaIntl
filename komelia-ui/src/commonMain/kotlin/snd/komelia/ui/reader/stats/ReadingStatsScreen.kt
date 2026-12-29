package snd.komelia.ui.reader.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_1
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_10
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_11
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_12
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_2
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_3
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_4
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_5
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_6
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_7
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_8
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_month_9
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_more
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_selected_day
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_weekday_fri
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_weekday_mon
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_heatmap_weekday_wed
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
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.stats_trend_goal_line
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
import snd.komelia.ui.dialogs.BasicAppDialog
import snd.komelia.ui.platform.BackPressHandler
import snd.komga.client.book.KomgaBookId
import kotlin.math.roundToInt
import kotlin.time.Clock

private val STATS_CARD_SHAPE = RoundedCornerShape(20.dp)
private val STATS_EMERALD_SUCCESS = Color(0xFF10B981)
private val HEATMAP_CELL_SIZE = 13.dp
private val HEATMAP_CELL_GAP = 3.dp
private val HEATMAP_CELL_RADIUS = 3.dp
private val HEATMAP_MONTH_LABEL_HEIGHT = 16.dp
private val HEATMAP_MONTH_LABEL_GAP = 4.dp
private val TREND_CHART_BAR_AREA_HEIGHT = 116.dp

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
                            shape = STATS_CARD_SHAPE,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().testTag("stats-empty-banner"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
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
private fun StatsCard(
    modifier: Modifier = Modifier,
    contentSpacing: androidx.compose.ui.unit.Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = STATS_CARD_SHAPE,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(contentSpacing),
            content = content,
        )
    }
}

@Composable
private fun StatsHeroCard(
    summary: ReadingStatsSummary,
    onEditGoal: () -> Unit,
) {
    StatsCard(modifier = Modifier.testTag("stats-hero-card")) {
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
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    if (summary.todayGoalMet) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = STATS_EMERALD_SUCCESS.copy(alpha = 0.16f),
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
                                    tint = STATS_EMERALD_SUCCESS,
                                )
                                Text(
                                    text = stringResource(Res.string.stats_goal_reached),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = STATS_EMERALD_SUCCESS,
                                    fontWeight = FontWeight.Medium,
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
            val percent = if (summary.todayGoalMet) {
                100
            } else {
                (progress * 100f).roundToInt().coerceAtMost(99)
            }
            val barColor = if (summary.todayGoalMet) STATS_EMERALD_SUCCESS else MaterialTheme.colorScheme.primary
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.stats_goal_label, summary.dailyGoalMinutes),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = barColor,
                        modifier = Modifier.testTag("stats-goal-percent"),
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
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

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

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
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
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
    val maxElapsedMs = remember(bars) { bars.maxOfOrNull { it.elapsedMs } ?: 0L }
    val goalMs = if (period == StatsPeriod.DAY && summary.dailyGoalMinutes > 0) {
        summary.dailyGoalMinutes * 60_000L
    } else {
        0L
    }
    val chartMaxMs = maxOf(maxElapsedMs, goalMs, 1L)
    var selectedKey by remember(period) { mutableStateOf<String?>(null) }
    val selectedBar = bars.firstOrNull { it.key == selectedKey }

    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
    val goalLineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)

    StatsCard(modifier = Modifier.testTag("stats-trend-card")) {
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
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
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

        if (maxElapsedMs > 0L || goalMs > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatReadingDuration(chartMaxMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                )
                if (goalMs > 0L) {
                    Text(
                        text = stringResource(Res.string.stats_trend_goal_line, summary.dailyGoalMinutes),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        modifier = Modifier.testTag("stats-trend-goal-caption"),
                    )
                }
            }
        }

        val labelStride = when {
            bars.size <= 7 -> 1
            else -> 2
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TREND_CHART_BAR_AREA_HEIGHT + 24.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TREND_CHART_BAR_AREA_HEIGHT),
            ) {
                val strokeWidth = 1.dp.toPx()
                val horizontalDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                drawLine(
                    color = gridLineColor,
                    start = Offset(0f, strokeWidth),
                    end = Offset(size.width, strokeWidth),
                    strokeWidth = strokeWidth,
                    pathEffect = horizontalDash,
                )
                drawLine(
                    color = gridLineColor,
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width, size.height * 0.5f),
                    strokeWidth = strokeWidth,
                    pathEffect = horizontalDash,
                )
                drawLine(
                    color = gridLineColor,
                    start = Offset(0f, size.height - strokeWidth),
                    end = Offset(size.width, size.height - strokeWidth),
                    strokeWidth = strokeWidth,
                )
                if (goalMs > 0L) {
                    val goalRatio = (goalMs.toFloat() / chartMaxMs.toFloat()).coerceIn(0f, 1f)
                    val goalY = (size.height * (1f - goalRatio)).coerceIn(strokeWidth, size.height - strokeWidth)
                    drawLine(
                        color = goalLineColor,
                        start = Offset(0f, goalY),
                        end = Offset(size.width, goalY),
                        strokeWidth = 1.25.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEachIndexed { index, entry ->
                    val selected = entry.key == selectedKey
                    val ratio = (entry.elapsedMs.toFloat() / chartMaxMs.toFloat()).coerceIn(0f, 1f)
                    val barHeight = when {
                        entry.elapsedMs <= 0L -> 3.dp
                        else -> (TREND_CHART_BAR_AREA_HEIGHT.value * ratio).dp.coerceAtLeast(8.dp)
                    }
                    val barColor = when {
                        entry.elapsedMs <= 0L -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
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
                                .height(TREND_CHART_BAR_AREA_HEIGHT),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                    .background(barColor),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        val isCrowdedPenultimate = labelStride > 1 && index == bars.lastIndex - 1
                        val showLabel = selected ||
                            index == bars.lastIndex ||
                            (!isCrowdedPenultimate && index % labelStride == 0)
                        Text(
                            text = if (showLabel) entry.shortLabel else "",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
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
    val monthMarkers = remember(weeks) {
        val markers = mutableListOf<Pair<Int, Int>>()
        var lastWeekIndex = -4
        weeks.forEachIndexed { weekIndex, week ->
            val monthStart = week.firstOrNull { it != null && it.date.day == 1 }
            if (monthStart != null && weekIndex - lastWeekIndex >= 3) {
                markers.add(weekIndex to (monthStart.date.month.ordinal + 1))
                lastWeekIndex = weekIndex
            }
        }
        markers
    }
    val monthLabels = listOf(
        stringResource(Res.string.stats_heatmap_month_1),
        stringResource(Res.string.stats_heatmap_month_2),
        stringResource(Res.string.stats_heatmap_month_3),
        stringResource(Res.string.stats_heatmap_month_4),
        stringResource(Res.string.stats_heatmap_month_5),
        stringResource(Res.string.stats_heatmap_month_6),
        stringResource(Res.string.stats_heatmap_month_7),
        stringResource(Res.string.stats_heatmap_month_8),
        stringResource(Res.string.stats_heatmap_month_9),
        stringResource(Res.string.stats_heatmap_month_10),
        stringResource(Res.string.stats_heatmap_month_11),
        stringResource(Res.string.stats_heatmap_month_12),
    )
    val weekdayLabels = mapOf(
        0 to stringResource(Res.string.stats_heatmap_weekday_mon),
        2 to stringResource(Res.string.stats_heatmap_weekday_wed),
        4 to stringResource(Res.string.stats_heatmap_weekday_fri),
    )

    StatsCard(
        modifier = Modifier.testTag("stats-heatmap-card"),
        contentSpacing = 10.dp,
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
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier
                    .width(24.dp)
                    .testTag("stats-heatmap-weekdays"),
            ) {
                Spacer(Modifier.height(HEATMAP_MONTH_LABEL_HEIGHT + HEATMAP_MONTH_LABEL_GAP))
                Column(verticalArrangement = Arrangement.spacedBy(HEATMAP_CELL_GAP)) {
                    for (row in 0 until 7) {
                        Box(
                            modifier = Modifier.height(HEATMAP_CELL_SIZE),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            val weekdayText = weekdayLabels[row]
                            if (weekdayText != null) {
                                Text(
                                    text = weekdayText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            BoxWithConstraints(Modifier.weight(1f)) {
                val step = HEATMAP_CELL_SIZE + HEATMAP_CELL_GAP
                val totalGridWidth = if (weeks.isEmpty()) {
                    0.dp
                } else {
                    step * weeks.size - HEATMAP_CELL_GAP
                }
                val scroll = key(heatmapYear) {
                    // Keep future weeks reachable, but start with the latest elapsed week in view.
                    val latestWeek = weeks.indexOfLast { week -> week.any { it != null && it.date <= today } }
                    val end = with(LocalDensity.current) {
                        (latestWeek + 1) * HEATMAP_CELL_SIZE.roundToPx() + latestWeek * HEATMAP_CELL_GAP.roundToPx()
                    }
                    rememberScrollState(initial = (end - constraints.maxWidth).coerceAtLeast(0))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scroll),
                ) {
                    Box(
                        modifier = Modifier
                            .width(totalGridWidth)
                            .height(HEATMAP_MONTH_LABEL_HEIGHT)
                            .testTag("stats-heatmap-months"),
                    ) {
                        monthMarkers.forEach { (weekIndex, monthNumber) ->
                            val label = monthLabels.getOrNull(monthNumber - 1).orEmpty()
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.offset(x = step * weekIndex),
                            )
                        }
                    }
                    Spacer(Modifier.height(HEATMAP_MONTH_LABEL_GAP))
                    Row(horizontalArrangement = Arrangement.spacedBy(HEATMAP_CELL_GAP)) {
                        for (week in weeks) {
                            Column(verticalArrangement = Arrangement.spacedBy(HEATMAP_CELL_GAP)) {
                                for (row in 0 until 7) {
                                    val cell = week.getOrNull(row)
                                    if (cell == null) {
                                        Spacer(Modifier.size(HEATMAP_CELL_SIZE))
                                    } else {
                                        val isSelected = selectedDay?.date == cell.date
                                        val isToday = cell.date == today
                                        val cellColor = heatmapLevelColor(cell.level)
                                        val borderWidth = when {
                                            isSelected -> 1.5.dp
                                            isToday -> 1.dp
                                            else -> 0.dp
                                        }
                                        val borderColor = when {
                                            isSelected -> MaterialTheme.colorScheme.onSurface
                                            isToday -> MaterialTheme.colorScheme.primary
                                            else -> Color.Transparent
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(HEATMAP_CELL_SIZE)
                                                .clip(RoundedCornerShape(HEATMAP_CELL_RADIUS))
                                                .background(cellColor)
                                                .then(
                                                    if (borderWidth > 0.dp) {
                                                        Modifier.border(
                                                            borderWidth,
                                                            borderColor,
                                                            RoundedCornerShape(HEATMAP_CELL_RADIUS),
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                )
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
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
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
                            .size(11.dp)
                            .clip(RoundedCornerShape(HEATMAP_CELL_RADIUS))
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

@Composable
private fun heatmapLevelColor(level: Int) = when (level) {
    1 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    2 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.52f)
    3 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.76f)
    4 -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
}

@Composable
private fun StatsTopBooksCard(
    books: List<BookReadingTotal>,
    onOpenBook: (String) -> Unit,
) {
    val maxBookMs = remember(books) { books.maxOfOrNull { it.totalElapsedMs }?.coerceAtLeast(1L) ?: 1L }
    StatsCard(
        modifier = Modifier.testTag("stats-top-books-card"),
        contentSpacing = 10.dp,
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
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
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
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                LinearProgressIndicator(
                    progress = { ratio },
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}

@Composable
private fun StatsFinishedBooksCard(
    completedBooks: List<ReadingCompletionRecord>,
    onOpenBook: (String) -> Unit,
) {
    StatsCard(
        modifier = Modifier.testTag("stats-finished-books-card"),
        contentSpacing = 8.dp,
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
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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

    BasicAppDialog(
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(Res.string.stats_edit_goal_title),
                style = MaterialTheme.typography.titleLarge,
            )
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.book_annotations_cancel))
                }
                FilledTonalButton(
                    enabled = parsedMinutes != null,
                    onClick = { parsedMinutes?.let(onConfirm) },
                    modifier = Modifier.testTag("stats-goal-save"),
                ) {
                    Text(stringResource(Res.string.stats_edit_goal_save))
                }
            }
        }
    }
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
