package snd.komelia.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_notes_hub_summary_count
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_notes_hub_summary_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_notes_hub_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_summary_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_summary_goal
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_summary_plain
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_reading_stats_title
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import snd.komelia.ui.common.components.EmptyState
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_group_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_open_local
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_browse_library
import androidx.compose.material3.MaterialTheme
import snd.komelia.ui.common.components.KomeliaModalBottomSheet as ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.home_filter_default_recently_read_books
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.komga.api.model.KomeliaSeries
import snd.komelia.ui.LocalKomeliaLayout
import snd.komelia.ui.LocalMacOS
import snd.komelia.ui.MacDesign
import snd.komelia.ui.ReadingDesign
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.reading_recent_heading
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as listItems
import snd.komelia.ui.common.cards.BookDetailedListCard
import snd.komelia.ui.common.components.KomeliaPageScaffold
import snd.komelia.ui.common.components.PauseGlassWhileBusy
import snd.komelia.ui.common.menus.BookMenuActions
import snd.komelia.ui.common.menus.SeriesMenuActions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeContent(
    filters: List<HomeFilterData>,
    activeFilterNumber: Int,
    onFilterChange: (Int) -> Unit,

    cardWidth: Dp,
    onSeriesClick: (KomeliaSeries) -> Unit,
    seriesMenuActions: SeriesMenuActions,
    bookMenuActions: BookMenuActions,
    onBookClick: (KomeliaBook) -> Unit,
    onBookReadClick: (KomeliaBook, Boolean) -> Unit,
    recentlyReadBooks: List<KomeliaBook> = emptyList(),
    isOffline: Boolean = false,
    onBrowse: (() -> Unit)? = null,
    notesCount: Int = 0,
    annotatedNotesCount: Int = 0,
    onOpenNotesHub: (() -> Unit)? = null,
    todayReadingMinutes: Int = 0,
    dailyGoalMinutes: Int = 30,
    onOpenReadingStats: (() -> Unit)? = null,
) {
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    var showRecent by remember { mutableStateOf(false) }
    PauseGlassWhileBusy(gridState.isScrollInProgress)
    KomeliaPageScaffold(topBar = {
        HomeBrowseHeader(
            filters = filters,
            recentlyReadBooks = recentlyReadBooks,
            currentFilterNumber = activeFilterNumber,
            onFilterChange = {
                onFilterChange(it)
                coroutineScope.launch { gridState.animateScrollToItem(0) }
            },
        )
    }) { topInset ->
        DisplayContent(
            topInset = topInset,
            filters = filters,
            recentlyReadBooks = recentlyReadBooks,
            activeFilterNumber = activeFilterNumber,

            gridState = gridState,
            cardWidth = cardWidth,
            onSeriesClick = onSeriesClick,
            seriesMenuActions = seriesMenuActions,
            bookMenuActions = bookMenuActions,
            onBookClick = onBookClick,
            onBookReadClick = onBookReadClick,
            onFilterChange = onFilterChange,
            onShowRecent = { showRecent = true },
            isOffline = isOffline,
            onBrowse = onBrowse,
            notesCount = notesCount,
            annotatedNotesCount = annotatedNotesCount,
            onOpenNotesHub = onOpenNotesHub,
            todayReadingMinutes = todayReadingMinutes,
            dailyGoalMinutes = dailyGoalMinutes,
            onOpenReadingStats = onOpenReadingStats,
        )
    }
    if (showRecent) ModalBottomSheet(onDismissRequest = { showRecent = false }) {
        Text(stringResource(Res.string.home_filter_default_recently_read_books), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = ReadingDesign.pageInset, vertical = 12.dp))
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = ReadingDesign.pageInset)) {
            listItems(recentlyReadBooks, key = { it.id.value }) { book ->
                BookDetailedListCard(book, onClick = { showRecent = false; onBookClick(book) },
                    bookMenuActions = bookMenuActions, onBookReadClick = { showRecent = false; onBookReadClick(book, it) })
            }
        }
    }
}

@Composable
private fun DisplayContent(
    topInset: Dp,
    filters: List<HomeFilterData>,
    recentlyReadBooks: List<KomeliaBook>,
    activeFilterNumber: Int,
    gridState: LazyGridState,
    cardWidth: Dp,
    onSeriesClick: (KomeliaSeries) -> Unit,
    seriesMenuActions: SeriesMenuActions,
    bookMenuActions: BookMenuActions,
    onBookClick: (KomeliaBook) -> Unit,
    onBookReadClick: (KomeliaBook, Boolean) -> Unit,
    onFilterChange: (Int) -> Unit,
    onShowRecent: () -> Unit,
    isOffline: Boolean,
    onBrowse: (() -> Unit)?,
    notesCount: Int,
    annotatedNotesCount: Int,
    onOpenNotesHub: (() -> Unit)?,
    todayReadingMinutes: Int,
    dailyGoalMinutes: Int,
    onOpenReadingStats: (() -> Unit)?,
) {
    val layout = LocalKomeliaLayout.current
    val mac = LocalMacOS.current
    val columns = snd.komelia.ui.common.itemlist.posterGridCells(cardWidth)
    val featured = remember(filters, activeFilterNumber) { homeFeaturedBook(filters, activeFilterNumber) }
    val recentLabel = stringResource(Res.string.reading_recent_heading)
    val recentFeatured = remember(recentlyReadBooks) { mostRecentlyReadingBook(recentlyReadBooks) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            modifier = Modifier
                .widthIn(max = layout.contentMaxWidth)
                .fillMaxSize()
                .padding(start = if (mac) MacDesign.pageInset else ReadingDesign.homeInset, end = if (mac) MacDesign.pageInset else 10.dp),
            state = gridState,
            columns = columns,
            horizontalArrangement = Arrangement.spacedBy(layout.gridSpacing),
            verticalArrangement = Arrangement.spacedBy(layout.gridSpacing),
            contentPadding = PaddingValues(
                top = (if (mac) 32.dp else 8.dp) + topInset,
                bottom = layout.gridBottomPadding + layout.sectionSpacing,
            )
        ) {
            if (!hasHomeResults(filters, recentlyReadBooks.isNotEmpty(), activeFilterNumber)) {
                val allGroups = activeFilterNumber == HOME_ALL_TAB_ID
                item(span = { GridItemSpan(maxLineSpan) }, key = "home-empty") {
                    EmptyState(
                        title = stringResource(if (allGroups) Res.string.home_empty else Res.string.home_group_empty),
                        modifier = Modifier.fillMaxWidth().padding(top = 44.dp, bottom = 24.dp),
                        action = if (allGroups && onBrowse != null) {
                            {
                                FilledTonalButton(onClick = onBrowse) {
                                    Text(stringResource(if (isOffline) Res.string.home_open_local else Res.string.home_browse_library))
                                }
                            }
                        } else null,
                    )
                }
            }
            if (activeFilterNumber == HOME_ALL_TAB_ID && (onOpenNotesHub != null || onOpenReadingStats != null)) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "home-reading-shortcuts") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(end = if (mac) 0.dp else 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(layout.gridSpacing),
                    ) {
                        if (onOpenNotesHub != null) {
                            val notesSummary = if (notesCount > 0) {
                                stringResource(Res.string.home_notes_hub_summary_count, notesCount, annotatedNotesCount)
                            } else {
                                stringResource(Res.string.home_notes_hub_summary_empty)
                            }
                            HomeReadingShortcutCard(
                                title = stringResource(Res.string.home_notes_hub_title),
                                summary = notesSummary,
                                icon = Icons.Rounded.BookmarkAdded,
                                onClick = onOpenNotesHub,
                                modifier = Modifier.weight(1f).testTag("home-notes-hub-card"),
                            )
                        }
                        if (onOpenReadingStats != null) {
                            val statsSummary = when {
                                todayReadingMinutes > 0 && dailyGoalMinutes > 0 ->
                                    stringResource(Res.string.home_reading_stats_summary_goal, todayReadingMinutes, dailyGoalMinutes)
                                todayReadingMinutes > 0 ->
                                    stringResource(Res.string.home_reading_stats_summary_plain, todayReadingMinutes)
                                else ->
                                    stringResource(Res.string.home_reading_stats_summary_empty)
                            }
                            HomeReadingShortcutCard(
                                title = stringResource(Res.string.home_reading_stats_title),
                                summary = statsSummary,
                                icon = Icons.Rounded.BarChart,
                                onClick = onOpenReadingStats,
                                modifier = Modifier.weight(1f).testTag("home-reading-stats-card"),
                            )
                        }
                    }
                }
            }
            if (activeFilterNumber == HOME_ALL_TAB_ID && recentlyReadBooks.isNotEmpty()) {
                BookFilterEntry(
                    label = recentLabel,
                    books = recentlyReadBooks,
                    featuredBook = recentFeatured ?: featured?.book,
                    bookMenuActions = bookMenuActions,
                    onBookClick = onBookClick,
                    onBookReadClick = onBookReadClick,
                    preview = true,
                    macPreview = mac,
                    onViewAll = onShowRecent,
                )
            }
            for (data in filters) {
                if (activeFilterNumber == HOME_ALL_TAB_ID || data.filter.order == activeFilterNumber) {
                    if (activeFilterNumber == HOME_ALL_TAB_ID && recentlyReadBooks.isNotEmpty() && isReadingOverviewFilter(data.filter)) continue
                    when (data) {
                        is BookFilterData -> BookFilterEntry(
                            label = data.filter.label,
                            books = data.books,
                            featuredBook = featured?.takeIf {
                                it.groupOrder == data.filter.order &&
                                    (activeFilterNumber != HOME_ALL_TAB_ID || recentlyReadBooks.isEmpty())
                            }?.book,
                            bookMenuActions = bookMenuActions,
                            onBookClick = onBookClick,
                            onBookReadClick = onBookReadClick,
                            preview = activeFilterNumber == HOME_ALL_TAB_ID,
                            macPreview = mac,
                            onViewAll = { onFilterChange(data.filter.order) },
                        )

                        is SeriesFilterData -> SeriesFilterEntries(
                            label = data.filter.label,
                            series = data.series,
                            onSeriesClick = onSeriesClick,
                            seriesMenuActions = seriesMenuActions,
                            preview = activeFilterNumber == HOME_ALL_TAB_ID,
                            onViewAll = { onFilterChange(data.filter.order) },
                        )

                    }
                }
            }
        }
    }
}

internal fun hasHomeResults(filters: List<HomeFilterData>, hasRecent: Boolean, activeGroup: Int): Boolean =
    activeGroup == HOME_ALL_TAB_ID && hasRecent || filters.any { entry ->
        (activeGroup == HOME_ALL_TAB_ID || entry.filter.order == activeGroup) && when (entry) {
            is BookFilterData -> entry.books.isNotEmpty()
            is SeriesFilterData -> entry.series.isNotEmpty()
        }
    }

@Composable
internal fun HomeReadingShortcutCard(
    title: String,
    summary: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.heightIn(min = 64.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            ) {
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
