package snd.komelia.ui.reader.stats

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import snd.komelia.reader.READER_KIND_EPUB
import snd.komelia.reader.ReadingCompletionRecord
import snd.komelia.reader.ReadingGoalSettings
import snd.komelia.reader.ReadingSessionRecord
import snd.komelia.reader.aggregateReadingStats
import snd.komelia.settings.model.AppSurfaceStyle
import snd.komelia.settings.model.AppTheme
import snd.komelia.ui.KomeliaTheme
import snd.komelia.ui.LocalKomeliaLayout
import snd.komelia.ui.LocalPlatform
import snd.komelia.ui.LocalWindowWidth
import snd.komelia.ui.common.components.LocalSurfaceAppearance
import snd.komelia.ui.common.components.SurfaceAppearance
import snd.komelia.ui.komeliaLayoutSpec
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.platform.WindowSizeClass
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReadingStatsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun rendersKpisSwitchesPeriodsChangesHeatmapYearAndSavesGoal() {
        val today = LocalDate(2026, 6, 15)
        val sessions = listOf(
            ReadingSessionRecord(
                id = "s-today",
                bookId = "book-1",
                bookTitle = "三体",
                readerKind = READER_KIND_EPUB,
                startUtcMs = 1_781_500_000_000L,
                endUtcMs = 1_781_502_100_000L,
                elapsedMs = 35 * 60_000L,
                localDate = "2026-06-15",
                timezoneId = "UTC",
                offsetMinutes = 0,
                createdAt = 1_781_500_000_000L,
                updatedAt = 1_781_502_100_000L,
            )
        )
        val completions = listOf(
            ReadingCompletionRecord(
                id = "completion:book-1:epub_reader",
                bookId = "book-1",
                bookTitle = "三体",
                completedAt = 1_781_502_100_000L,
                localDate = "2026-06-15",
                source = "epub_reader",
                updatedAt = 1_781_502_100_000L,
            )
        )
        var savedGoalMinutes: Int? = null

        compose.setContent {
            CompositionLocalProvider(
                LocalPlatform provides PlatformType.MOBILE,
                LocalWindowWidth provides WindowSizeClass.COMPACT,
                LocalKomeliaLayout provides komeliaLayoutSpec(PlatformType.MOBILE, WindowSizeClass.COMPACT),
                LocalSurfaceAppearance provides SurfaceAppearance(AppSurfaceStyle.CLASSIC, AppTheme.DARK),
            ) {
                KomeliaTheme(AppTheme.DARK) {
                    var period by remember { mutableStateOf(StatsPeriod.DAY) }
                    var year by remember { mutableStateOf(today.year) }
                    val summary = remember(period, year) {
                        aggregateReadingStats(
                            sessions = sessions,
                            completions = completions,
                            goal = ReadingGoalSettings(minutesPerDay = 30),
                            today = today,
                            heatmapYear = year,
                        )
                    }
                    ReadingStatsContent(
                        modifier = Modifier.width(360.dp),
                        summary = summary,
                        period = period,
                        today = today,
                        onPeriodChange = { period = it },
                        onHeatmapYearChange = { year = it },
                        onSaveGoal = { savedGoalMinutes = it },
                        onOpenBook = {},
                        onBack = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("stats-goal-met-badge").assertIsDisplayed()
        compose.onNodeWithTag("stats-goal-percent").assertTextContains("100%")
        compose.onNodeWithTag("stats-trend-goal-caption").assertIsDisplayed()
        compose.onNodeWithTag("stats-heatmap-year").assertTextContains("2026")

        val grid = compose.onNode(hasScrollAction() and hasAnyAncestor(hasTestTag("stats-heatmap-card")))
        fun scrollRange() = grid.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange]
        compose.onNodeWithTag("stats-list").performScrollToNode(hasTestTag("stats-heatmap-card"))
        compose.onNodeWithTag("stats-heatmap-weekdays").assertIsDisplayed()
        compose.onNodeWithTag("stats-heatmap-months").assertIsDisplayed()
        val initial = scrollRange().value()
        // June 15 is in column 25 of 53; each week column uses 13dp cell + 3dp gap = 16dp.
        assertTrue(initial > 0f)
        assertEquals(28 * 16f, scrollRange().maxValue() - initial)
        compose.onNodeWithTag("stats-heatmap-next-year").assertIsNotEnabled()

        grid.performSemanticsAction(SemanticsActions.ScrollBy) { it(-30f, 0f) }
        compose.waitForIdle()
        val manual = scrollRange().value()
        assertTrue(manual < initial)
        for (period in listOf("week", "month", "year")) {
            compose.onNodeWithTag("stats-period-$period").performClick()
            compose.onNodeWithTag("stats-heatmap-year").assertTextContains("2026")
            assertEquals(manual, scrollRange().value())
        }

        compose.onNodeWithTag("stats-heatmap-prev-year").performClick()
        compose.onNodeWithTag("stats-heatmap-year").assertTextContains("2025")
        assertEquals(scrollRange().maxValue(), scrollRange().value())
        compose.onNodeWithTag("stats-heatmap-next-year").performClick()
        compose.onNodeWithTag("stats-heatmap-year").assertTextContains("2026")
        assertEquals(initial, scrollRange().value())
        compose.onNodeWithTag("stats-list").performScrollToNode(hasTestTag("stats-edit-goal-button"))

        // Edit goal dialog -> pick preset 45 -> save
        compose.onNodeWithTag("stats-edit-goal-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("stats-goal-preset-45").performClick()
        compose.onNodeWithTag("stats-goal-save").performClick()
        compose.waitForIdle()
        assertEquals(45, savedGoalMinutes)

        // Scroll down to verify most-read and finished book sections render
        compose.onNodeWithTag("stats-list").performScrollToNode(hasTestTag("stats-finished-books-card"))
        compose.waitForIdle()
        compose.onAllNodesWithText("三体").onFirst().assertIsDisplayed()
    }

    @Test
    fun capsGoalPercentAt99UntilDailyGoalIsActuallyMet() {
        val today = LocalDate(2026, 6, 15)
        val almostDoneSession = ReadingSessionRecord(
            id = "s-almost",
            bookId = "book-1",
            bookTitle = "三体",
            readerKind = READER_KIND_EPUB,
            startUtcMs = 1_781_500_000_000L,
            endUtcMs = 1_781_503_590_000L,
            elapsedMs = 59 * 60_000L + 50_000L, // 59m 50s of 60m goal -> 99.72%
            localDate = "2026-06-15",
            timezoneId = "UTC",
            offsetMinutes = 0,
            createdAt = 1_781_500_000_000L,
            updatedAt = 1_781_503_590_000L,
        )
        val summary = aggregateReadingStats(
            sessions = listOf(almostDoneSession),
            completions = emptyList(),
            goal = ReadingGoalSettings(minutesPerDay = 60),
            today = today,
            heatmapYear = today.year,
        )

        compose.setContent {
            CompositionLocalProvider(
                LocalPlatform provides PlatformType.MOBILE,
                LocalWindowWidth provides WindowSizeClass.COMPACT,
                LocalKomeliaLayout provides komeliaLayoutSpec(PlatformType.MOBILE, WindowSizeClass.COMPACT),
                LocalSurfaceAppearance provides SurfaceAppearance(AppSurfaceStyle.CLASSIC, AppTheme.DARK),
            ) {
                KomeliaTheme(AppTheme.DARK) {
                    ReadingStatsContent(
                        modifier = Modifier.width(360.dp),
                        summary = summary,
                        period = StatsPeriod.DAY,
                        today = today,
                        onPeriodChange = {},
                        onHeatmapYearChange = {},
                        onSaveGoal = {},
                        onOpenBook = {},
                        onBack = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("stats-goal-percent").assertTextContains("99%")
        compose.onNodeWithTag("stats-goal-met-badge").assertDoesNotExist()
    }
}
