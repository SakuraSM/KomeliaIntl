package snd.komelia.ui.collection

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.collection_load_failed
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.error_retry
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.navigation_back
import snd.komelia.ui.LocalAppNavigationController
import snd.komelia.ui.common.components.ErrorContent
import snd.komelia.ui.library.LibraryScreen
import snd.komelia.ui.library.LibraryTab
import snd.komelia.ui.platform.ScreenPullToRefreshBox
import org.jetbrains.compose.resources.stringResource
import snd.komelia.ui.LoadState.Error
import snd.komelia.ui.LoadState.Loading
import snd.komelia.ui.LoadState.Success
import snd.komelia.ui.LoadState.Uninitialized
import snd.komelia.ui.LocalReloadEvents
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.ReloadableScreen
import snd.komelia.ui.common.components.LoadingMaxSizeIndicator
import snd.komelia.ui.platform.BackPressHandler
import snd.komelia.ui.series.seriesScreen
import snd.komga.client.collection.KomgaCollectionId

class CollectionScreen(val collectionId: KomgaCollectionId) : ReloadableScreen {

    @Composable
    override fun Content() {
        val viewModelFactory = LocalViewModelFactory.current
        val vm = rememberScreenModel(collectionId.value) { viewModelFactory.getCollectionViewModel(collectionId) }
        val reloadEvents = LocalReloadEvents.current
        LaunchedEffect(collectionId) {
            vm.initialize()
            reloadEvents.collect { vm.reload() }
        }
        DisposableEffect(Unit) {
            vm.startKomgaEventsHandler()
            onDispose { vm.stopKomgaEventHandler() }
        }

        val navigator = LocalNavigator.currentOrThrow

        val navigation = LocalAppNavigationController.current
        val scope = rememberCoroutineScope()
        val retry: () -> Unit = { scope.launch { vm.reload() } }
        val onBack: () -> Unit = {
            if (navigator.canPop) navigator.pop()
            else navigation.open(LibraryScreen(initialTab = LibraryTab.COLLECTIONS))
        }
        ScreenPullToRefreshBox(screenState = vm.state, onRefresh = retry) {
            when (vm.state.collectAsState().value) {
                Uninitialized -> LoadingMaxSizeIndicator()
                is Success, Loading -> {
                    val collection = vm.collection
                    if (collection == null) {
                        LoadingMaxSizeIndicator()
                    } else
                        CollectionContent(
                            collection = collection,
                            onCollectionDelete = vm::onCollectionDelete,

                            series = vm.series,
                            seriesActions = vm.seriesMenuActions(),
                            onSeriesClick = { navigator push seriesScreen(it) },

                            selectedSeries = vm.selectedSeries,
                            onSeriesSelect = vm::onSeriesSelect,

                            editMode = vm.isInEditMode,
                            onEditModeChange = vm::setEditMode,
                            onReorder = vm::onSeriesReorder,
                            onReorderDragStateChange = vm::onSeriesReorderDragStateChange,

                            totalSeriesCount = vm.totalSeriesCount,
                            totalPages = vm.totalSeriesPages,
                            currentPage = vm.currentSeriesPage,
                            pageSize = vm.pageLoadSize,
                            onPageChange = vm::onPageChange,
                            onPageSizeChange = vm::onPageSizeChange,

                            cardMinSize = vm.cardWidth.collectAsState().value,
                        )
                }

                is Error -> ErrorContent(
                    message = stringResource(Res.string.collection_load_failed),
                    onReload = retry,
                    onExit = onBack,
                    reloadLabel = stringResource(Res.string.error_retry),
                    exitLabel = stringResource(Res.string.navigation_back),
                )
            }
        }
        BackPressHandler(onBack)

    }
}
