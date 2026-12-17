package snd.komelia.ui.search

import androidx.compose.material3.Text
import snd.komelia.ui.common.components.BrowseSearchHeader
import snd.komelia.ui.common.components.BrowseOptionsButton
import snd.komelia.ui.common.components.DropdownChoiceMenu
import snd.komelia.ui.common.components.LabeledEntry
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.enum_all
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.browse_content_type
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.search_series_tab
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.search_books_tab

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.navbar_search
import org.jetbrains.compose.resources.stringResource
import snd.komelia.ui.LoadState
import snd.komelia.ui.LocalPlatform
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.ReloadableScreen
import snd.komelia.ui.book.bookScreen
import snd.komelia.ui.common.components.KomeliaPageScaffold
import snd.komelia.ui.common.components.ErrorContent
import snd.komelia.ui.common.components.LoadingMaxSizeIndicator
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.platform.ScreenPullToRefreshBox
import snd.komelia.ui.series.seriesScreen
import snd.komelia.ui.search.SearchViewModel.SearchResultsTab

private enum class SearchScope(val tab: SearchResultsTab) {
    ALL(SearchResultsTab.SERIES),
    SERIES(SearchResultsTab.SERIES),
    BOOKS(SearchResultsTab.BOOKS),
}

class SearchScreen(
    private val initialQuery: String?,
) : ReloadableScreen {

    @Composable
    override fun Content() {
        val viewModelFactory = LocalViewModelFactory.current
        val vm = rememberScreenModel(initialQuery) {
            viewModelFactory.getSearchViewModel()
        }
        LaunchedEffect(initialQuery) { vm.initialize(initialQuery) }

        val bookActions = remember(vm) { vm.bookMenuActions() }
        val seriesActions = remember(vm) { vm.seriesMenuActions() }
        var searchScope by rememberSaveable { mutableStateOf(SearchScope.ALL) }
        val navigator = LocalNavigator.currentOrThrow

        ScreenPullToRefreshBox(screenState = vm.state, onRefresh = vm::reload) {
            KomeliaPageScaffold(topBar = {
                BrowseSearchHeader(
                    title = stringResource(Res.string.navbar_search),
                    query = vm.query,
                    onQueryChange = { vm.query = it },
                    compactOnAndroid = true,
                    searchInitiallyExpanded = !initialQuery.isNullOrBlank(),
                    titleStyle = MaterialTheme.typography.headlineMedium.copy(fontSize = 31.5.sp, lineHeight = 38.sp),
                    titleOffset = 5.dp,
                    actions = { SearchViewOptions(searchScope) { searchScope = it } },
                )
            }) { topInset ->
                val state = vm.state.collectAsState().value
                val scrollsUnderHeader = LocalPlatform.current == PlatformType.MOBILE && state is LoadState.Success
                Column(
                    modifier = Modifier.fillMaxSize().padding(top = if (scrollsUnderHeader) 0.dp else topInset),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (state) {
                        is LoadState.Error -> ErrorContent(
                            exception = state.exception,
                            onReload = vm::reload
                        )

                        LoadState.Uninitialized, LoadState.Loading -> LoadingMaxSizeIndicator()
                        is LoadState.Success -> {

                            SearchContent(
                                query = vm.query,
                                bookMenuActions = bookActions,
                                seriesMenuActions = seriesActions,
                                searchType = searchScope.tab,
                                coverage = if (searchScope == SearchScope.BOOKS) vm.bookCoverage else vm.seriesCoverage,
                                onSearchTypeChange = {
                                    searchScope = if (it == SearchResultsTab.BOOKS) SearchScope.BOOKS else SearchScope.SERIES
                                },
                                showAll = searchScope == SearchScope.ALL,
                                onShowAll = { searchScope = SearchScope.ALL },
                                seriesCoverage = vm.seriesCoverage, bookCoverage = vm.bookCoverage,

                                seriesResults = vm.seriesResults,
                                seriesCurrentPage = vm.seriesCurrentPage,
                                seriesTotalPages = vm.seriesTotalPages,
                                onSeriesPageChange = vm::onSeriesPageChange,
                                onSeriesClick = { navigator.push(seriesScreen(it)) },

                                bookResults = vm.bookResults,
                                bookCurrentPage = vm.bookCurrentPage,
                                bookTotalPages = vm.bookTotalPages,
                                onBookPageChange = vm::onBookPageChange,
                                onBookClick = { navigator.push(bookScreen(it)) },
                                showToolbar = true,
                                scrollingTopInset = topInset.takeIf { scrollsUnderHeader },
                            )

                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SearchViewOptions(scope: SearchScope, onChange: (SearchScope) -> Unit) {
        val options = listOf(
            LabeledEntry(SearchScope.ALL, stringResource(Res.string.enum_all)),
            LabeledEntry(SearchScope.SERIES, stringResource(Res.string.search_series_tab)),
            LabeledEntry(SearchScope.BOOKS, stringResource(Res.string.search_books_tab)),
        )
        BrowseOptionsButton(active = scope != SearchScope.ALL) { dismiss ->
            DropdownChoiceMenu(
                selectedOption = options.first { it.value == scope },
                options = options,
                onOptionChange = { onChange(it.value); dismiss() },
                label = { Text(stringResource(Res.string.browse_content_type)) },
            )
        }
    }
}
