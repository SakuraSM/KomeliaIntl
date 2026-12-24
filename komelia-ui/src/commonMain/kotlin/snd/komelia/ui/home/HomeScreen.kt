package snd.komelia.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import snd.komelia.reader.ReadingGoalSettings
import snd.komelia.reader.aggregateReadingStats
import snd.komelia.ui.LoadState
import snd.komelia.ui.LocalAppNavigationController
import snd.komelia.ui.library.LibraryScreen
import snd.komelia.ui.local.LocalContentScreen
import snd.komelia.ui.LocalKomgaState
import snd.komelia.ui.LocalOfflineMode
import snd.komelia.ui.LocalReloadEvents
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.ReloadableScreen
import snd.komelia.ui.SignalFirstScreenReady
import snd.komelia.ui.book.bookScreen
import snd.komelia.ui.common.components.ErrorContent
import snd.komelia.ui.common.components.LoadingMaxSizeIndicator
import snd.komelia.ui.platform.ScreenPullToRefreshBox
import snd.komelia.ui.reader.readerScreen
import snd.komelia.ui.reader.stats.ReadingStatsScreen
import snd.komelia.ui.series.seriesScreen
import snd.komelia.ui.study.NotesHubScreen
import snd.komga.client.library.KomgaLibraryId
import kotlin.time.Clock

class HomeScreen(private val libraryId: KomgaLibraryId? = null) : ReloadableScreen {

    @Composable
    override fun Content() {
        val viewModelFactory = LocalViewModelFactory.current
        val isOffline = LocalOfflineMode.current.collectAsState().value
        val serverUrl = LocalKomgaState.current.serverUrl.value

        val vmKey = remember(libraryId, isOffline, serverUrl) {
            buildString {
                libraryId?.let { append(it.value) }
                append(serverUrl)
                append(isOffline.toString())
            }
        }
        val vm = rememberScreenModel(vmKey) { viewModelFactory.getHomeViewModel() }
        val annotationRepo = viewModelFactory.getReaderAnnotationRepository()
        val allAnnotations = remember(annotationRepo) { annotationRepo.observeAll() }
            .collectAsState(initial = emptyList()).value
        val statsRepo = viewModelFactory.getReadingStatsRepository()
        val allSessions = remember(statsRepo) { statsRepo.observeSessions() }
            .collectAsState(initial = emptyList()).value
        val readingGoal = remember(statsRepo) { statsRepo.observeGoal() }
            .collectAsState(initial = ReadingGoalSettings()).value
        val today = remember(allSessions) { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
        val statsSummary = remember(allSessions, readingGoal, today) {
            aggregateReadingStats(
                sessions = allSessions,
                completions = emptyList(),
                goal = readingGoal,
                today = today,
            )
        }
        val todayReadingMinutes = (statsSummary.todayElapsedMs / 60_000L).toInt()
        val readingStreakDays = statsSummary.currentStreakDays
        val latestAnnotation = remember(allAnnotations) { allAnnotations.maxByOrNull { it.updatedAt } }
        val navigator = LocalNavigator.currentOrThrow
        val reloadEvents = LocalReloadEvents.current
        val navigation = LocalAppNavigationController.current

        LaunchedEffect(Unit) {
            vm.initialize()
            reloadEvents.collect { vm.reload() }
        }

        DisposableEffect(Unit) {
            vm.startKomgaEventsHandler()
            onDispose { vm.stopKomgaEventsHandler() }
        }

        ScreenPullToRefreshBox(screenState = vm.state, onRefresh = vm::reload) {
            val state = vm.state.collectAsState().value
            val filters = vm.currentFilters.collectAsState().value
            val recentlyRead = vm.recentlyReadBooks.collectAsState().value
            val hasSnapshot = filters.isNotEmpty() || recentlyRead.isNotEmpty()
            val loadingInitialContent = !hasSnapshot && (state == LoadState.Loading || state == LoadState.Uninitialized)
            when {
                loadingInitialContent -> LoadingMaxSizeIndicator()

                state is LoadState.Error && !hasSnapshot -> ErrorContent(
                    exception = state.exception,
                    onReload = vm::reload
                )

                else ->
                    HomeContent(
                        filters = filters,
                        recentlyReadBooks = recentlyRead,
                        isOffline = isOffline,
                        onBrowse = { navigation.open(if (isOffline) LocalContentScreen() else LibraryScreen()) },
                        activeFilterNumber = vm.activeFilterNumber.collectAsState().value,
                        onFilterChange = vm::onFilterChange,
                        cardWidth = vm.cardWidth.collectAsState().value,
                        onSeriesClick = { navigator push seriesScreen(it) },
                        seriesMenuActions = vm.seriesMenuActions(),
                        bookMenuActions = vm.bookMenuActions(),
                        onBookClick = { navigator push bookScreen(it) },
                        onBookReadClick = { book, markProgress ->
                            navigator.parent?.push(readerScreen(book, markProgress))
                        },
                        notesCount = allAnnotations.size,
                        annotatedNotesCount = allAnnotations.count { it.noteText.isNotBlank() },
                        latestHighlightText = latestAnnotation?.quoteText,
                        latestHighlightColor = latestAnnotation?.color,
                        onOpenNotesHub = { navigator push NotesHubScreen() },
                        todayReadingMinutes = todayReadingMinutes,
                        dailyGoalMinutes = readingGoal.minutesPerDay,
                        readingStreakDays = readingStreakDays,
                        onOpenReadingStats = { navigator push ReadingStatsScreen() },
                    )

            }
            // Give the first batch a chance to arrive, but make the navigation
            // and loading indicator available if the server is still responding.
            SignalFirstScreenReady(waitMillis = if (loadingInitialContent) 700 else 0)
        }
    }
}
