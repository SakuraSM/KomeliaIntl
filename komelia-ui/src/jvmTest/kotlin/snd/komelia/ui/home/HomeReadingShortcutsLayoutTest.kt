package snd.komelia.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import snd.komelia.homefilters.BooksHomeScreenFilter
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.ui.LocalBookDownloadEvents
import snd.komelia.ui.LocalKomeliaLayout
import snd.komelia.ui.LocalKomgaEvents
import snd.komelia.ui.LocalKomgaState
import snd.komelia.ui.LocalLibraries
import snd.komelia.ui.LocalMacOS
import snd.komelia.ui.LocalOfflineMode
import snd.komelia.ui.LocalPlatform
import snd.komelia.ui.LocalWindowWidth
import snd.komelia.ui.common.components.LocalSurfaceAppearance
import snd.komelia.ui.common.components.SurfaceAppearance
import snd.komelia.ui.common.menus.BookMenuActions
import snd.komelia.ui.common.menus.SeriesMenuActions
import snd.komelia.ui.komeliaLayoutSpec
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.platform.WindowSizeClass
import snd.komga.client.book.KomgaBookId
import snd.komga.client.book.KomgaBookMetadata
import snd.komga.client.book.KomgaMediaStatus
import snd.komga.client.book.Media
import snd.komga.client.book.MediaProfile
import snd.komga.client.book.ReadProgress
import snd.komga.client.library.KomgaLibraryId
import snd.komga.client.series.KomgaSeriesId
import snd.komga.client.sse.KomgaEvent
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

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

    @Test fun homeContentPlacesShortcutsBelowRecentlyReadHero() {
        val recentBook = syntheticBook("recent-1")
        compose.setContent {
            HomeOrderTestScope {
                HomeContent(
                    filters = emptyList(),
                    activeFilterNumber = HOME_ALL_TAB_ID,
                    onFilterChange = {},
                    cardWidth = 160.dp,
                    onSeriesClick = {},
                    seriesMenuActions = emptySeriesMenuActions(),
                    bookMenuActions = emptyBookMenuActions(),
                    onBookClick = {},
                    onBookReadClick = { _, _ -> },
                    recentlyReadBooks = listOf(recentBook),
                    notesCount = 4,
                    annotatedNotesCount = 1,
                    latestHighlightText = "Saved quote",
                    latestHighlightColor = "#facc15",
                    onOpenNotesHub = {},
                    todayReadingMinutes = 12,
                    dailyGoalMinutes = 30,
                    readingStreakDays = 2,
                    onOpenReadingStats = {},
                )
            }
        }

        val heroBounds = compose.onNodeWithTag("home-reading-heading", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val notesBounds = compose.onNodeWithTag("home-notes-hub-card", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val statsBounds = compose.onNodeWithTag("home-reading-stats-card", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(heroBounds.bottom <= notesBounds.top, "Continue reading hero must appear above notes card")
        assertTrue(heroBounds.bottom <= statsBounds.top, "Continue reading hero must appear above stats card")
    }

    @Test fun homeContentPlacesShortcutsBelowFilterFeaturedHeroWhenRecentIsEmpty() {
        val featuredBook = syntheticBook("featured-1")
        val filter = BookFilterData(
            books = listOf(featuredBook),
            filter = BooksHomeScreenFilter.OnDeck(order = 1, label = "On deck", pageSize = 10),
        )
        compose.setContent {
            HomeOrderTestScope {
                HomeContent(
                    filters = listOf(filter),
                    activeFilterNumber = HOME_ALL_TAB_ID,
                    onFilterChange = {},
                    cardWidth = 160.dp,
                    onSeriesClick = {},
                    seriesMenuActions = emptySeriesMenuActions(),
                    bookMenuActions = emptyBookMenuActions(),
                    onBookClick = {},
                    onBookReadClick = { _, _ -> },
                    recentlyReadBooks = emptyList(),
                    notesCount = 2,
                    annotatedNotesCount = 0,
                    onOpenNotesHub = {},
                    todayReadingMinutes = 5,
                    dailyGoalMinutes = 30,
                    onOpenReadingStats = {},
                )
            }
        }

        val heroBounds = compose.onNodeWithTag("home-reading-heading", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val notesBounds = compose.onNodeWithTag("home-notes-hub-card", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(heroBounds.bottom <= notesBounds.top, "Featured filter hero must appear above notes card")
    }

    @Test fun homeContentStillShowsShortcutsWhenHomeIsEmpty() {
        compose.setContent {
            HomeOrderTestScope {
                HomeContent(
                    filters = emptyList(),
                    activeFilterNumber = HOME_ALL_TAB_ID,
                    onFilterChange = {},
                    cardWidth = 160.dp,
                    onSeriesClick = {},
                    seriesMenuActions = emptySeriesMenuActions(),
                    bookMenuActions = emptyBookMenuActions(),
                    onBookClick = {},
                    onBookReadClick = { _, _ -> },
                    recentlyReadBooks = emptyList(),
                    notesCount = 0,
                    annotatedNotesCount = 0,
                    onOpenNotesHub = {},
                    todayReadingMinutes = 0,
                    dailyGoalMinutes = 30,
                    onOpenReadingStats = {},
                )
            }
        }

        compose.onNodeWithTag("home-notes-hub-card", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("home-reading-stats-card", useUnmergedTree = true).assertIsDisplayed()
    }

    @androidx.compose.runtime.Composable
    private fun HomeOrderTestScope(content: @androidx.compose.runtime.Composable () -> Unit) {
        val events = remember { MutableSharedFlow<KomgaEvent>() }
        val libraries = remember { MutableStateFlow<List<snd.komga.client.library.KomgaLibrary>>(emptyList()) }
        val offline = remember { MutableStateFlow(false) }
        val authentication = remember {
            snd.komelia.KomgaAuthenticationState(
                MutableStateFlow(noApi<snd.komelia.komga.api.KomgaUserApi>()),
                MutableStateFlow(noApi<snd.komelia.komga.api.KomgaLibraryApi>()),
                MutableStateFlow(null),
                MutableStateFlow("https://fixture.invalid"),
            )
        }
        CompositionLocalProvider(
            LocalDensity provides Density(1f),
            LocalPlatform provides PlatformType.MOBILE,
            LocalMacOS provides false,
            LocalWindowWidth provides WindowSizeClass.COMPACT,
            LocalKomeliaLayout provides komeliaLayoutSpec(PlatformType.MOBILE, WindowSizeClass.COMPACT),
            LocalKomgaEvents provides events,
            LocalLibraries provides libraries,
            LocalBookDownloadEvents provides null,
            LocalOfflineMode provides offline,
            LocalKomgaState provides authentication,
            LocalSurfaceAppearance provides SurfaceAppearance(),
        ) {
            MaterialTheme {
                Box(Modifier.width(390.dp).height(900.dp)) {
                    content()
                }
            }
        }
    }

    private inline fun <reified T> noApi(): T = java.lang.reflect.Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java),
    ) { _, method, _ -> error("Test must not call ${method.name}") } as T

    private fun emptyBookMenuActions() = BookMenuActions({}, {}, {}, {}, {}, {}, {})
    private fun emptySeriesMenuActions() = SeriesMenuActions({}, {}, {}, {}, {}, {}, {}, {})

    private fun syntheticBook(id: String): KomeliaBook {
        val timestamp = Instant.fromEpochMilliseconds(1_000)
        return KomeliaBook(
            id = KomgaBookId(id),
            seriesId = KomgaSeriesId("series-$id"),
            seriesTitle = "Synthetic Series",
            libraryId = KomgaLibraryId("library-1"),
            name = id,
            url = "synthetic://$id",
            number = 1,
            created = timestamp,
            lastModified = timestamp,
            fileLastModified = timestamp,
            sizeBytes = 20,
            size = "20 B",
            media = Media(KomgaMediaStatus.READY, "application/epub+zip", 10, "", false, false, MediaProfile.EPUB),
            metadata = KomgaBookMetadata(
                id,
                "",
                "1",
                1f,
                null,
                emptyList(),
                emptyList(),
                "",
                emptyList(),
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                timestamp,
                timestamp,
            ),
            readProgress = ReadProgress(3, false, timestamp, "test", "test", timestamp, timestamp),
            deleted = false,
            fileHash = "",
            oneshot = false,
            downloaded = true,
            localFileLastModified = timestamp,
            remoteFileUnavailable = false,
        )
    }
}
