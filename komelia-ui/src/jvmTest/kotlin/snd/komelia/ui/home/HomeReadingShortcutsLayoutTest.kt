package snd.komelia.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeReadingShortcutsLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun narrowPhoneLargeFontKeepsEqualHeightsWithoutOverflow() {
        var notesClicks = 0
        var statsClicks = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.3f)) {
                MaterialTheme {
                    Box(Modifier.width(360.dp)) {
                        HomeReadingShortcutsRow(
                            notesCount = 14,
                            annotatedNotesCount = 5,
                            latestHighlightText = "The wind reached the cliff before the tide did.",
                            latestHighlightColor = "#60a5fa",
                            onOpenNotesHub = { notesClicks++ },
                            todayReadingMinutes = 18,
                            dailyGoalMinutes = 30,
                            readingStreakDays = 2,
                            onOpenReadingStats = { statsClicks++ },
                        )
                    }
                }
            }
        }

        val notesBounds = compose.onNodeWithTag("home-notes-hub-card").getUnclippedBoundsInRoot()
        val statsBounds = compose.onNodeWithTag("home-reading-stats-card").getUnclippedBoundsInRoot()
        assertEquals(notesBounds.bottom - notesBounds.top, statsBounds.bottom - statsBounds.top)
        assertTrue((notesBounds.bottom - notesBounds.top) >= 48.dp, "Notes card lost minimum touch height")
        assertTrue((statsBounds.bottom - statsBounds.top) >= 48.dp, "Stats card lost minimum touch height")
        assertTrue(statsBounds.right <= 360.dp, "Shortcut row overflowed 360dp container")
        assertTrue(notesBounds.right < statsBounds.left, "Shortcut cards overlapped horizontally")

        compose.onNode(hasText("14", substring = true), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasText("5 notes", substring = true), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasText("The wind reached", substring = true), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasText("18", substring = true), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasText("Goal 30 min", substring = true), useUnmergedTree = true).assertIsDisplayed()

        compose.onNodeWithTag("home-notes-hub-card").performClick()
        compose.onNodeWithTag("home-reading-stats-card").performClick()
        assertEquals(1, notesClicks)
        assertEquals(1, statsClicks)
    }

    @Test fun emptyStateShowsCleanPromptsAndHandlesClicks() {
        var notesClicks = 0
        var statsClicks = 0
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(390.dp)) {
                    HomeReadingShortcutsRow(
                        notesCount = 0,
                        annotatedNotesCount = 0,
                        latestHighlightText = null,
                        latestHighlightColor = null,
                        onOpenNotesHub = { notesClicks++ },
                        todayReadingMinutes = 0,
                        dailyGoalMinutes = 0,
                        readingStreakDays = 0,
                        onOpenReadingStats = { statsClicks++ },
                    )
                }
            }
        }

        compose.onNode(hasText("Highlights, notes & exports", substring = true), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasText("Track daily reading", substring = true), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("home-notes-hub-card").performClick()
        compose.onNodeWithTag("home-reading-stats-card").performClick()
        assertEquals(1, notesClicks)
        assertEquals(1, statsClicks)
    }

    @Test fun goalMetWithHoursFormatsDurationAndStreak() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(412.dp)) {
                    HomeReadingShortcutsRow(
                        notesCount = 3,
                        annotatedNotesCount = 0,
                        latestHighlightText = "  Line one\nline two  ",
                        latestHighlightColor = "invalid-color",
                        onOpenNotesHub = {},
                        todayReadingMinutes = 80,
                        dailyGoalMinutes = 30,
                        readingStreakDays = 5,
                        onOpenReadingStats = {},
                    )
                }
            }
        }

        compose.onNode(hasText("Line one line two", substring = true), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasText("1h 20m", substring = true), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasText("Goal met · 5d streak", substring = true), useUnmergedTree = true).assertIsDisplayed()
    }
}
