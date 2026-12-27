package snd.komelia.ui

import snd.komelia.reader.ReaderAnnotationRepository
import snd.komelia.reader.AccountReaderAnnotationRepository
import snd.komelia.reader.AccountReaderBookmarkRepository
import snd.komelia.reader.AccountReadingStatsRepository
import snd.komelia.reader.InMemoryReaderAnnotationRepository
import snd.komelia.reader.InMemoryReaderBookmarkRepository
import snd.komelia.reader.InMemoryReadingStatsRepository
import snd.komelia.reader.convertLegacyTtsuAnnotations
import snd.komelia.reader.exportReaderDataBackup
import snd.komelia.reader.unassignedRecords
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.Navigator
import kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.komga.api.KomgaApi
import snd.komelia.offline.local.isLocalLibrary
import snd.komelia.komga.api.model.KomeliaSeries
import snd.komelia.ui.book.BookViewModel
import snd.komelia.ui.collection.CollectionViewModel
import snd.komelia.ui.color.ColorCorrectionViewModel
import snd.komelia.ui.common.menus.bulk.BookBulkActions
import snd.komelia.ui.common.menus.bulk.CollectionBulkActions
import snd.komelia.ui.common.menus.bulk.ReadListBulkActions
import snd.komelia.ui.common.menus.bulk.SeriesBulkActions
import snd.komelia.ui.dialogs.book.edit.BookEditDialogViewModel
import snd.komelia.ui.dialogs.book.editbulk.BookBulkEditDialogViewModel
import snd.komelia.ui.dialogs.collectionadd.AddToCollectionDialogViewModel
import snd.komelia.ui.dialogs.collectionedit.CollectionEditDialogViewModel
import snd.komelia.ui.dialogs.filebrowser.FileBrowserDialogViewModel
import snd.komelia.ui.dialogs.komf.identify.KomfIdentifyDialogViewModel
import snd.komelia.ui.dialogs.komf.identify.KomfLibraryIdentifyViewmodel
import snd.komelia.ui.dialogs.komf.mangabaka.KomfMangaBakaLinkViewModel
import snd.komelia.ui.dialogs.komf.mangabaka.KomfMangaBakaUnlinkViewModel
import snd.komelia.ui.dialogs.komf.reset.KomfResetMetadataDialogViewModel
import snd.komelia.ui.dialogs.libraryedit.LibraryEditDialogViewModel
import snd.komelia.ui.dialogs.oneshot.OneshotEditDialogViewModel
import snd.komelia.ui.dialogs.readlistadd.AddToReadListDialogViewModel
import snd.komelia.ui.dialogs.readlistedit.ReadListEditDialogViewModel
import snd.komelia.ui.dialogs.series.edit.SeriesEditDialogViewModel
import snd.komelia.ui.dialogs.series.editbulk.SeriesBulkEditDialogViewModel
import snd.komelia.ui.dialogs.user.PasswordChangeDialogViewModel
import snd.komelia.ui.dialogs.user.UserAddDialogViewModel
import snd.komelia.ui.dialogs.user.UserEditDialogViewModel
import snd.komelia.ui.home.HomeFilterData
import snd.komelia.ui.home.HomeViewModel
import snd.komelia.ui.home.edit.FilterEditViewModel
import snd.komelia.ui.library.LibraryViewModel
import snd.komelia.ui.local.LocalContentViewModel
import snd.komelia.ui.login.LoginViewModel
import snd.komelia.ui.login.offline.OfflineLoginViewModel
import snd.komelia.ui.oneshot.OneshotViewModel
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.reader.epub.EpubReaderViewModel
import snd.komelia.ui.reader.image.ReaderViewModel
import snd.komelia.ui.readlist.ReadListViewModel
import snd.komelia.ui.search.SearchViewModel
import snd.komelia.ui.series.SeriesViewModel
import snd.komelia.ui.series.SeriesViewModel.SeriesTab
import snd.komelia.ui.settings.account.AccountSettingsViewModel
import snd.komelia.ui.settings.analysis.MediaAnalysisViewModel
import snd.komelia.ui.settings.announcements.AnnouncementsViewModel
import snd.komelia.ui.settings.appearance.AppSettingsViewModel
import snd.komelia.ui.settings.authactivity.AuthenticationActivityViewModel
import snd.komelia.ui.settings.epub.EpubReaderSettingsViewModel
import snd.komelia.ui.settings.imagereader.ImageReaderSettingsViewModel
import snd.komelia.ui.settings.imagereader.DefaultColorCorrectionDependencies
import snd.komelia.ui.settings.komf.KomfSharedState
import snd.komelia.ui.settings.komf.general.KomfSettingsViewModel
import snd.komelia.ui.settings.komf.jobs.KomfJobsViewModel
import snd.komelia.ui.settings.komf.mangabaka.KomfMangaBakaSettingsViewModel
import snd.komelia.ui.settings.komf.notifications.KomfNotificationSettingsViewModel
import snd.komelia.ui.settings.komf.processing.KomfProcessingSettingsViewModel
import snd.komelia.ui.settings.komf.providers.KomfProvidersSettingsViewModel
import snd.komelia.ui.settings.navigation.SettingsNavigationViewModel
import snd.komelia.ui.settings.network.NetworkSettingsViewModel
import snd.komelia.ui.settings.offline.OfflineSettingsViewModel
import snd.komelia.ui.settings.local.LocalLibraryViewModel
import snd.komelia.ui.settings.server.ServerSettingsViewModel
import snd.komelia.ui.settings.updates.AppUpdatesViewModel
import snd.komelia.ui.settings.users.UsersViewModel
import snd.komelia.ui.topbar.NotificationsState
import snd.komelia.ui.topbar.SearchBarState
import snd.komelia.updates.AppRelease
import snd.komelia.updates.StartupUpdateChecker
import snd.komf.api.KomfServerLibraryId
import snd.komf.api.KomfServerSeriesId
import snd.komf.api.MediaServer
import snd.komf.api.MediaServer.KAVITA
import snd.komf.api.MediaServer.KOMGA
import snd.komga.client.book.KomgaBookId
import snd.komga.client.collection.KomgaCollection
import snd.komga.client.collection.KomgaCollectionId
import snd.komga.client.library.KomgaLibrary
import snd.komga.client.library.KomgaLibraryId
import snd.komga.client.readlist.KomgaReadList
import snd.komga.client.readlist.KomgaReadListId
import snd.komga.client.series.KomgaSeriesId
import snd.komga.client.user.KomgaUser

class ViewModelFactory(
    private val dependencies: DependencyContainer,
    private val platformType: PlatformType,
) {
    private val appRepositories = dependencies.appRepositories
    private val komgaApi
        get() = dependencies.komgaApi.value

    private fun komgaApiFor(
        book: KomeliaBook? = null,
        series: KomeliaSeries? = null,
        bookId: KomgaBookId? = null,
        seriesId: KomgaSeriesId? = null,
    ): KomgaApi =
        if (shouldUseOfflineContentApi(book?.libraryId, series?.libraryId, bookId, seriesId)) {
            dependencies.offlineDependencies?.komgaApi ?: komgaApi
        } else {
            komgaApi
        }

    private val releases = MutableStateFlow<List<AppRelease>>(emptyList())
    private val imageReaderCurrentBook = MutableStateFlow<KomgaBookId?>(null)
        .also { dependencies.colorCorrectionStep.setBookFlow(it) }

    private val komfSharedState = KomfSharedState(
        komfConfigClient = dependencies.komfClientFactory.configClient(),
        komgaServerClient = dependencies.komfClientFactory.mediaServerClient(KOMGA),
        kavitaServerClient = dependencies.komfClientFactory.mediaServerClient(KAVITA),
        notifications = dependencies.appNotifications,
    )

    private val startupUpdateChecker = dependencies.appUpdater?.let { updater ->
        StartupUpdateChecker(
            updater,
            appRepositories.settingsRepository,
            releases
        )
    }
    val screenReloadEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = DROP_OLDEST)

    fun getLibraryViewModel(
        libraryId: KomgaLibraryId?,
    ): LibraryViewModel {
        val selectedApi = if (libraryId?.isLocalLibrary() == true) {
            dependencies.offlineDependencies?.komgaApi ?: komgaApi
        } else {
            komgaApi
        }
        return LibraryViewModel(
            libraryApi = selectedApi.libraryApi,
            collectionApi = selectedApi.collectionsApi,
            readListsApi = selectedApi.readListApi,
            seriesApi = selectedApi.seriesApi,
            referentialApi = selectedApi.referentialApi,

            appNotifications = dependencies.appNotifications,
            komgaEvents = dependencies.komgaEvents.events,
            libraryFlow = getLibraryFlow(libraryId, selectedApi),
            settingsRepository = appRepositories.settingsRepository,
            taskEmitter = dependencies.offlineDependencies?.taskEmitter,
        )
    }

    fun getHomeViewModel(): HomeViewModel {
        return HomeViewModel(
            seriesApi = komgaApi.seriesApi,
            bookApi = komgaApi.bookApi,
            offlineSeriesApi = dependencies.offlineDependencies?.komgaApi?.seriesApi,
            offlineBookApi = dependencies.offlineDependencies?.komgaApi?.bookApi,
            appNotifications = dependencies.appNotifications,
            komgaEvents = dependencies.komgaEvents.events,
            filterRepository = appRepositories.homeScreenFilterRepository,
            taskEmitter = dependencies.offlineDependencies?.taskEmitter,
            localLibraryManager = dependencies.offlineDependencies?.localLibraryManager,
            cardWidthFlow = getGridCardWidth(),
        )
    }

    fun getLocalContentViewModel(): LocalContentViewModel = LocalContentViewModel(
        localLibraryManager = dependencies.offlineDependencies?.localLibraryManager,
        availableBooksRepository = dependencies.offlineDependencies?.availableBooksRepository,
        bookApi = komgaApi.bookApi,
        appNotifications = dependencies.appNotifications,
        taskEmitter = dependencies.offlineDependencies?.taskEmitter,
        cardWidthFlow = getGridCardWidth(),
        downloadsFactory = { scope -> dependencies.offlineDependencies?.let { offline ->
            snd.komelia.ui.settings.offline.downloads.OfflineDownloadsState(
                downloadEvents = offline.bookDownloadEvents, platformContext = dependencies.coilContext,
                taskEmitter = offline.taskEmitter, tasksRepository = offline.repositories.tasksRepository,
                settingsRepository = offline.repositories.offlineSettingsRepository, coroutineScope = scope)
        } },
    )

    fun getFilterEditViewModel(homeFilters: List<HomeFilterData>?): FilterEditViewModel {
        return FilterEditViewModel(
            initialFilters = homeFilters,
            appNotifications = dependencies.appNotifications,
            seriesApi = komgaApi.seriesApi,
            bookApi = komgaApi.bookApi,
            readListApi = komgaApi.readListApi,
            collectionApi = komgaApi.collectionsApi,
            referentialApi = komgaApi.referentialApi,
            filterRepository = appRepositories.homeScreenFilterRepository,
            libraries = getLibraries(),
            cardWidthFlow = getGridCardWidth(),
        )
    }

    fun getNavigationViewModel(): MainScreenViewModel {
        return MainScreenViewModel(
            komgaEvents = dependencies.komgaEvents.events,
            screenReloadFlow = screenReloadEvents,
            searchBarState = SearchBarState(
                seriesApi = komgaApi.seriesApi,
                bookApi = komgaApi.bookApi,
                appNotifications = dependencies.appNotifications,
                libraries = dependencies.komgaSharedState.libraries
            ),
            notificationsState = NotificationsState(
                komgaEvents = dependencies.komgaEvents.events,
                bookDownloadEvents = dependencies.offlineDependencies?.bookDownloadEvents
            ),
            offlineSettingsRepository = dependencies.offlineDependencies?.repositories?.offlineSettingsRepository,
        )
    }

    fun getSeriesViewModel(
        seriesId: KomgaSeriesId,
        series: KomeliaSeries? = null,
        defaultTab: SeriesTab? = null,
    ): SeriesViewModel {
        val selectedApi = komgaApiFor(series = series, seriesId = seriesId)
        return SeriesViewModel(
            seriesId = seriesId,
            series = series,
            libraries = dependencies.komgaSharedState.libraries,
            libraryApi = selectedApi.libraryApi,
            seriesApi = selectedApi.seriesApi,
            komfMangaBakaClient = dependencies.komfClientFactory.mangaBaka(),
            komfSettingsRepository = appRepositories.komfSettingsRepository,
            taskEmitter = dependencies.offlineDependencies?.taskEmitter,
            localLibraryManager = dependencies.offlineDependencies?.localLibraryManager,
            bookApi = selectedApi.bookApi,
            collectionApi = selectedApi.collectionsApi,
            notifications = dependencies.appNotifications,
            events = dependencies.komgaEvents.events,
            settingsRepository = appRepositories.settingsRepository,
            referentialApi = selectedApi.referentialApi,
            defaultTab = defaultTab ?: SeriesTab.BOOKS,
        )
    }

    fun getBookViewModel(bookId: KomgaBookId, book: KomeliaBook?): BookViewModel {
        val selectedApi = komgaApiFor(book = book, bookId = bookId)
        return BookViewModel(
            book = book,
            bookId = bookId,
            bookApi = selectedApi.bookApi,
            libraryApi = selectedApi.libraryApi,
            notifications = dependencies.appNotifications,
            komgaEvents = dependencies.komgaEvents.events,
            libraries = dependencies.komgaSharedState.libraries,
            settingsRepository = appRepositories.settingsRepository,
            readListApi = selectedApi.readListApi,
            taskEmitter = dependencies.offlineDependencies?.taskEmitter,
            localLibraryManager = dependencies.offlineDependencies?.localLibraryManager,
        )
    }

    fun getOneshotViewModel(
        seriesId: KomgaSeriesId,
        series: KomeliaSeries? = null,
        book: KomeliaBook? = null,
    ): OneshotViewModel {
        val selectedApi = komgaApiFor(book = book, series = series, seriesId = seriesId)
        return OneshotViewModel(
            series = series,
            book = book,
            seriesId = seriesId,
            seriesApi = selectedApi.seriesApi,
            bookApi = selectedApi.bookApi,
            libraryApi = selectedApi.libraryApi,
            events = dependencies.komgaEvents.events,
            notifications = dependencies.appNotifications,
            libraries = dependencies.komgaSharedState.libraries,
            taskEmitter = dependencies.offlineDependencies?.taskEmitter,
            localLibraryManager = dependencies.offlineDependencies?.localLibraryManager,
            settingsRepository = appRepositories.settingsRepository,
            readListApi = selectedApi.readListApi,
            collectionApi = selectedApi.collectionsApi,
        )
    }

    fun getBookReaderViewModel(
        book: KomeliaBook? = null,
        navigator: Navigator,
        markReadProgress: Boolean,
        bookSiblingsContext: BookSiblingsContext
    ): ReaderViewModel {
        val selectedApi = komgaApiFor(book)
        return ReaderViewModel(
            book = book,
            bookApi = selectedApi.bookApi,
            seriesApi = selectedApi.seriesApi,
            readListApi = selectedApi.readListApi,
            navigator = navigator,
            appNotifications = dependencies.appNotifications,
            readerSettingsRepository = appRepositories.imageReaderSettingsRepository,
            imageLoader = dependencies.bookImageLoader,
            readerImageFactory = dependencies.readerImageFactory,
            currentBookId = imageReaderCurrentBook,
            colorCorrectionRepository = appRepositories.bookColorCorrectionRepository,
            colorCorrectionIsActive = dependencies.colorCorrectionStep.isActive,
            pageShareService = dependencies.pageShareService,
            onnxRuntime = dependencies.onnxRuntime,
            panelDetector = dependencies.panelDetector,
            upscaler = dependencies.upscaler,
            bookSiblingsContext = bookSiblingsContext,
            markReadProgress = markReadProgress,
            commonSettingsRepository = appRepositories.settingsRepository,
        )
    }

    fun getLoginViewModel(): LoginViewModel {
        return LoginViewModel(
            serverUrlResolver = dependencies.serverUrlResolver,
            settingsRepository = appRepositories.settingsRepository,
            secretsRepository = appRepositories.secretsRepository,
            apiKeyStore = dependencies.apiKeyStore,
            komgaUserApi = dependencies.komgaApi.map { it.userApi },
            komgaLibraryApi = dependencies.komgaApi.map { it.libraryApi },
            komgaAuthState = dependencies.komgaSharedState,
            notifications = dependencies.appNotifications,
            platform = platformType,
            offlineUserRepository = dependencies.offlineDependencies?.repositories?.userRepository,
            offlineServerRepository = dependencies.offlineDependencies?.repositories?.mediaServerRepository,
            offlineSettingsRepository = dependencies.offlineDependencies?.repositories?.offlineSettingsRepository,
            offlineLibraryApi = dependencies.offlineDependencies?.komgaApi?.libraryApi,
            localLibraryManager = dependencies.offlineDependencies?.localLibraryManager,
            logJournalRepository = dependencies.offlineDependencies?.repositories?.logJournalRepository,
        )
    }

    fun getLibraryEditDialogViewModel(library: KomgaLibrary?, onDismissRequest: () -> Unit) =
        LibraryEditDialogViewModel(
            library = library,
            onDialogDismiss = onDismissRequest,
            libraryApi = komgaApi.libraryApi,
            appNotifications = dependencies.appNotifications,
        )

    fun getSeriesEditDialogViewModel(series: KomeliaSeries, onDismissRequest: () -> Unit) =
        SeriesEditDialogViewModel(
            series = series,
            onDialogDismiss = onDismissRequest,
            seriesApi = komgaApi.seriesApi,
            referentialApi = komgaApi.referentialApi,
            notifications = dependencies.appNotifications,
            cardWidth = getGridCardWidth(),
        )

    fun getSeriesBulkEditDialogViewModel(series: List<KomeliaSeries>, onDismissRequest: () -> Unit) =
        SeriesBulkEditDialogViewModel(
            series = series,
            onDialogDismiss = onDismissRequest,
            seriesApi = komgaApi.seriesApi,
            referentialApi = komgaApi.referentialApi,
            notifications = dependencies.appNotifications,
        )

    fun getBookEditDialogViewModel(book: KomeliaBook, onDismissRequest: () -> Unit) =
        BookEditDialogViewModel(
            book = book,
            onDialogDismiss = onDismissRequest,
            bookApi = komgaApi.bookApi,
            referentialApi = komgaApi.referentialApi,
            notifications = dependencies.appNotifications,
            cardWidth = getGridCardWidth(),
        )

    fun getOneshotEditDialogViewModel(
        seriesId: KomgaSeriesId,
        series: KomeliaSeries?,
        book: KomeliaBook?,
        onDismissRequest: () -> Unit
    ) = OneshotEditDialogViewModel(
        seriesId = seriesId,
        series = series,
        book = book,
        onDialogDismiss = onDismissRequest,
        bookApi = komgaApi.bookApi,
        seriesApi = komgaApi.seriesApi,
        referentialApi = komgaApi.referentialApi,
        notifications = dependencies.appNotifications,
        cardWidth = getGridCardWidth(),
    )

    fun getBookBulkEditDialogViewModel(books: List<KomeliaBook>, onDismissRequest: () -> Unit) =
        BookBulkEditDialogViewModel(
            books = books,
            onDialogDismiss = onDismissRequest,
            bookApi = komgaApi.bookApi,
            referentialApi = komgaApi.referentialApi,
            notifications = dependencies.appNotifications,
        )

    fun getCollectionEditDialogViewModel(
        collection: KomgaCollection,
        onDismissRequest: () -> Unit
    ) = CollectionEditDialogViewModel(
        collection = collection,
        onDialogDismiss = onDismissRequest,
        collectionApi = komgaApi.collectionsApi,
        notifications = dependencies.appNotifications,
        cardWidth = getGridCardWidth(),
    )

    fun getReadListEditDialogViewModel(readList: KomgaReadList, onDismissRequest: () -> Unit) =
        ReadListEditDialogViewModel(
            readList = readList,
            onDialogDismiss = onDismissRequest,
            readListApi = komgaApi.readListApi,
            notifications = dependencies.appNotifications,
            cardWidth = getGridCardWidth(),
        )

    fun getAddToCollectionDialogViewModel(series: List<KomeliaSeries>, onDismissRequest: () -> Unit) =
        AddToCollectionDialogViewModel(
            series = series,
            onDismissRequest = onDismissRequest,
            collectionApi = komgaApi.collectionsApi,
            appNotifications = dependencies.appNotifications,
        )

    fun getAddToReadListDialogViewModel(books: List<KomeliaBook>, onDismissRequest: () -> Unit) =
        AddToReadListDialogViewModel(
            books = books,
            onDismissRequest = onDismissRequest,
            readListApi = komgaApi.readListApi,
            appNotifications = dependencies.appNotifications,
        )

    fun getFileBrowserDialogViewModel() =
        FileBrowserDialogViewModel(komgaApi.fileSystemApi, dependencies.appNotifications)


    fun getSearchViewModel() = SearchViewModel(
        taskEmitter = dependencies.offlineDependencies?.taskEmitter,
        seriesApi = komgaApi.seriesApi,
        bookApi = komgaApi.bookApi,
        offlineSeriesApi = dependencies.offlineDependencies?.komgaApi?.seriesApi,
        offlineBookApi = dependencies.offlineDependencies?.komgaApi?.bookApi,
        localLibraryManager = dependencies.offlineDependencies?.localLibraryManager,
        appNotifications = dependencies.appNotifications,
    )


    fun getAccountViewModel(): AccountSettingsViewModel {
        val user = requireNotNull(dependencies.komgaSharedState.authenticatedUser.value)
        return AccountSettingsViewModel(user)
    }

    fun getAuthenticationActivityViewModel(forMe: Boolean): AuthenticationActivityViewModel {
        return AuthenticationActivityViewModel(
            forMe,
            komgaApi.userApi,
            dependencies.appNotifications
        )
    }

    fun getUsersViewModel(): UsersViewModel {
        val user = requireNotNull(dependencies.komgaSharedState.authenticatedUser.value)
        return UsersViewModel(dependencies.appNotifications, komgaApi.userApi, user)
    }

    fun getPasswordChangeDialogViewModel(user: KomgaUser?) = PasswordChangeDialogViewModel(
        dependencies.appNotifications,
        komgaApi.userApi,
        user
    )

    fun getUserAddDialogViewModel(): UserAddDialogViewModel {
        return UserAddDialogViewModel(
            appNotifications = dependencies.appNotifications,
            userApi = komgaApi.userApi
        )
    }

    fun getUserEditDialogViewModel(user: KomgaUser): UserEditDialogViewModel {
        val libraries = requireNotNull(dependencies.komgaSharedState.libraries.value)
        return UserEditDialogViewModel(
            dependencies.appNotifications,
            user,
            libraries,
            komgaApi.userApi
        )
    }

    fun getServerSettingsViewModel(): ServerSettingsViewModel {
        return ServerSettingsViewModel(
            appNotifications = dependencies.appNotifications,
            settingsApi = komgaApi.settingsApi,
            bookApi = komgaApi.bookApi,
            libraryApi = komgaApi.libraryApi,
            libraries = dependencies.komgaSharedState.libraries,
            taskApi = komgaApi.tasksApi,
            actuatorApi = komgaApi.actuatorApi
        )
    }

    fun getAnnouncementsViewModel(): AnnouncementsViewModel {
        return AnnouncementsViewModel(
            appNotifications = dependencies.appNotifications,
            announcementsApi = komgaApi.announcementsApi,
        )
    }

    fun getSettingsNavigationViewModel(rootNavigator: Navigator): SettingsNavigationViewModel {
        return SettingsNavigationViewModel(
            rootNavigator = rootNavigator,
            appNotifications = dependencies.appNotifications,
            userApi = komgaApi.userApi,
            komgaSharedState = dependencies.komgaSharedState,
            secretsRepository = appRepositories.secretsRepository,
            apiKeyStore = dependencies.apiKeyStore,
            offlineSettingsRepository = dependencies.offlineDependencies?.repositories?.offlineSettingsRepository,
            logJournalRepository = dependencies.offlineDependencies?.repositories?.logJournalRepository,
            isOffline = dependencies.isOffline,
            currentServerUrl = appRepositories.settingsRepository.getServerUrl(),
            bookApi = komgaApi.bookApi,
            latestVersion = appRepositories.settingsRepository.getLastCheckedReleaseVersion(),
            komfEnabled = appRepositories.komfSettingsRepository.getKomfEnabled(),
            platformType = platformType,
            updatesEnabled = dependencies.appUpdater != null,
            user = dependencies.komgaSharedState.authenticatedUser,
        )
    }

    fun getAppearanceViewModel(): AppSettingsViewModel {
        return AppSettingsViewModel(appRepositories.settingsRepository)
    }

    fun getNetworkSettingsViewModel(): NetworkSettingsViewModel {
        return NetworkSettingsViewModel(
            settingsRepository = appRepositories.settingsRepository,
            serverUrlResolver = dependencies.serverUrlResolver,
        )
    }

    fun getSettingsUpdatesViewModel(): AppUpdatesViewModel {
        return AppUpdatesViewModel(
            releases = releases,
            updater = dependencies.appUpdater,
            settings = appRepositories.settingsRepository,
            notifications = dependencies.appNotifications,
        )
    }

    fun getCollectionViewModel(collectionId: KomgaCollectionId): CollectionViewModel {
        return CollectionViewModel(
            collectionId = collectionId,
            collectionApi = komgaApi.collectionsApi,
            notifications = dependencies.appNotifications,
            seriesApi = komgaApi.seriesApi,
            komgaEvents = dependencies.komgaEvents.events,
            cardWidthFlow = getGridCardWidth(),
            taskEmitter = dependencies.offlineDependencies?.taskEmitter
        )
    }

    fun getReadListViewModel(readListId: KomgaReadListId): ReadListViewModel {
        return ReadListViewModel(
            readListId = readListId,
            readListApi = komgaApi.readListApi,
            bookApi = komgaApi.bookApi,
            taskEmitter = dependencies.offlineDependencies?.taskEmitter,
            notifications = dependencies.appNotifications,
            komgaEvents = dependencies.komgaEvents.events,
            cardWidthFlow = getGridCardWidth()
        )
    }

    fun getMediaAnalysisViewModel(): MediaAnalysisViewModel {
        return MediaAnalysisViewModel(
            bookApi = komgaApi.bookApi,
            appNotifications = dependencies.appNotifications,
        )
    }

    fun getKomfSettingsViewModel(
        enableKavita: Boolean,
        integrationToggleEnabled: Boolean,
    ): KomfSettingsViewModel {
        return KomfSettingsViewModel(
            komfConfigClient = dependencies.komfClientFactory.configClient(),
            komgaMediaServerClient = dependencies.komfClientFactory.mediaServerClient(KOMGA),
            kavitaMediaServerClient = if (enableKavita) dependencies.komfClientFactory.mediaServerClient(KAVITA) else null,
            appNotifications = dependencies.appNotifications,
            settingsRepository = appRepositories.komfSettingsRepository,
            integrationToggleEnabled = integrationToggleEnabled,
            komfSharedState = komfSharedState,
        )
    }

    fun getKomfNotificationViewModel(): KomfNotificationSettingsViewModel {
        return KomfNotificationSettingsViewModel(
            komfConfigClient = dependencies.komfClientFactory.configClient(),
            komfNotificationClient = dependencies.komfClientFactory.notificationClient(),
            appNotifications = dependencies.appNotifications,
            komfConfig = komfSharedState
        )
    }

    fun getKomfProcessingViewModel(serverType: MediaServer): KomfProcessingSettingsViewModel {
        return KomfProcessingSettingsViewModel(
            komfConfigClient = dependencies.komfClientFactory.configClient(),
            appNotifications = dependencies.appNotifications,
            serverType = serverType,
            komfSharedState = komfSharedState
        )
    }

    fun getKomfProvidersViewModel(): KomfProvidersSettingsViewModel {
        return KomfProvidersSettingsViewModel(
            komfConfigClient = dependencies.komfClientFactory.configClient(),
            appNotifications = dependencies.appNotifications,
            komfSharedState = komfSharedState
        )
    }

    fun getKomfJobsViewModel(): KomfJobsViewModel {
        return KomfJobsViewModel(
            jobClient = dependencies.komfClientFactory.jobClient(),
            seriesApi = komgaApi.seriesApi,
            appNotifications = dependencies.appNotifications
        )
    }

    fun getKomfMangaBakaSettingsViewModel(): KomfMangaBakaSettingsViewModel {
        return KomfMangaBakaSettingsViewModel(
            settingsRepository = dependencies.appRepositories.komfSettingsRepository,
            configClient = dependencies.komfClientFactory.configClient(),
            appNotifications = dependencies.appNotifications,
            komfSharedState = komfSharedState
        )
    }

    fun getKomfIdentifyDialogViewModel(
        series: KomeliaSeries,
        onDismissRequest: () -> Unit
    ): KomfIdentifyDialogViewModel {
        return KomfIdentifyDialogViewModel(
            seriesId = KomfServerSeriesId(series.id.value),
            libraryId = KomfServerLibraryId(series.libraryId.value),
            seriesName = series.metadata.title,
            komfConfig = komfSharedState,
            komfMetadataClient = dependencies.komfClientFactory.metadataClient(KOMGA),
            komfJobClient = dependencies.komfClientFactory.jobClient(),
            appNotifications = dependencies.appNotifications,
            onDismiss = onDismissRequest,
        )
    }

    fun getKomfResetMetadataDialogViewModel(
        onDismissRequest: () -> Unit
    ): KomfResetMetadataDialogViewModel {
        return KomfResetMetadataDialogViewModel(
            komfMetadataClient = dependencies.komfClientFactory.metadataClient(KOMGA),
            appNotifications = dependencies.appNotifications,
            onDismiss = onDismissRequest,
        )
    }

    fun getKomfLibraryIdentifyViewModel(
        library: KomgaLibrary
    ): KomfLibraryIdentifyViewmodel {
        return KomfLibraryIdentifyViewmodel(
            libraryId = KomfServerLibraryId(library.id.value),
            komfMetadataClient = dependencies.komfClientFactory.metadataClient(KOMGA),
            appNotifications = dependencies.appNotifications,
        )
    }

    fun getKomfMangaBakaLinkDialogViewModel(
        series: KomeliaSeries,
        onDismissRequest: () -> Unit
    ): KomfMangaBakaLinkViewModel {
        return KomfMangaBakaLinkViewModel(
            series = series,
            mangaBakaClient = dependencies.komfClientFactory.mangaBaka(),
            appNotifications = dependencies.appNotifications,
            appEvents = dependencies.komgaEvents,
            onDismiss = onDismissRequest
        )
    }

    fun getKomfMangaBakaUnlinkDialogViewModel(
        series: KomeliaSeries,
        onDismissRequest: () -> Unit
    ): KomfMangaBakaUnlinkViewModel {
        return KomfMangaBakaUnlinkViewModel(
            series = series,
            mangaBakaClient = dependencies.komfClientFactory.mangaBaka(),
            appNotifications = dependencies.appNotifications,
            appEvents = dependencies.komgaEvents,
            onDismiss = onDismissRequest
        )
    }

    fun getBookReadingNavigationState(book: KomeliaBook, scope: kotlinx.coroutines.CoroutineScope) =
        snd.komelia.ui.book.BookReadingNavigationState(komgaApiFor(book).bookApi, book, scope)

    private var accountCache: Pair<String?, snd.komelia.AppRepositories>? = null

    private fun readerRepositories(): snd.komelia.AppRepositories {
        val account = dependencies.komgaSharedState.readerAccount
        accountCache?.let { if (it.first == account) return it.second }
        val scoped = with(appRepositories) {
            copy(
                readerAnnotationRepository = account?.let { AccountReaderAnnotationRepository(readerAnnotationRepository, it) }
                    ?: InMemoryReaderAnnotationRepository(),
                readerBookmarkRepository = account?.let { AccountReaderBookmarkRepository(readerBookmarkRepository, it) }
                    ?: InMemoryReaderBookmarkRepository(),
                readingStatsRepository = account?.let { AccountReadingStatsRepository(readingStatsRepository, it) }
                    ?: InMemoryReadingStatsRepository(),
            )
        }
        accountCache = account to scoped
        return scoped
    }

    internal suspend fun applyReaderImport(
        expected: ReaderAnnotationRepository,
        apply: suspend () -> snd.komelia.reader.ReaderDataBackupApplyResult,
    ): snd.komelia.reader.ReaderDataBackupApplyResult {
        suspend fun checkedImport(): snd.komelia.reader.ReaderDataBackupApplyResult {
            if (getReaderAnnotationRepository() !== expected) {
                throw snd.komelia.reader.StaleReaderPreviewException()
            }
            return apply()
        }
        return appRepositories.readerImportTransaction?.execute { checkedImport() } ?: checkedImport()
    }

    internal suspend fun unassignedReadingData() = with(appRepositories) {
        val legacy = exportReaderDataBackup(
            readerAnnotationRepository, readerBookmarkRepository, readingStatsRepository
        ).unassignedRecords()
        val existing = legacy.annotations.mapTo(mutableSetOf()) { it.id }
        val ttu = epubReaderSettingsRepository.getTtsuReaderSettings().annotationsByBook.flatMap { (book, notes) ->
            convertLegacyTtsuAnnotations(book, notes, existing)
        }
        legacy.copy(annotations = legacy.annotations + ttu.distinctBy { it.id })
    }

    fun getReaderAnnotationRepository() = readerRepositories().readerAnnotationRepository

    fun getReaderBookmarkRepository() = readerRepositories().readerBookmarkRepository

    fun getReadingStatsRepository() = readerRepositories().readingStatsRepository

    fun getBookApi(bookId: KomgaBookId) = komgaApiFor(bookId = bookId).bookApi

    fun getOfflineBookApi() = dependencies.offlineDependencies?.komgaApi?.bookApi

    fun getAppNotifications() = dependencies.appNotifications

    fun getPageShareService() = dependencies.pageShareService

    fun getEpubReaderViewModel(
        bookId: KomgaBookId,
        bookSiblingsContext: BookSiblingsContext,
        book: KomeliaBook? = null,
        markReadProgress: Boolean = true,
    ): EpubReaderViewModel {
        val selectedApi = komgaApiFor(book)
        return EpubReaderViewModel(
            bookId = bookId,
            book = book,
            markReadProgress = markReadProgress,
            bookApi = selectedApi.bookApi,
            seriesApi = selectedApi.seriesApi,
            readListApi = selectedApi.readListApi,
            serverUrl = dependencies.serverUrlResolver.effectiveServerUrl,
            epubSettingsRepository = appRepositories.epubReaderSettingsRepository,
            settingsRepository = appRepositories.settingsRepository,
            fontsRepository = appRepositories.fontsRepository,
            windowState = dependencies.windowState,
            platformType = platformType,
            bookSiblingsContext = bookSiblingsContext,
            readerAnnotationRepository = readerRepositories().readerAnnotationRepository,
            readerBookmarkRepository = readerRepositories().readerBookmarkRepository,
            readingStatsRepository = readerRepositories().readingStatsRepository,
            pageShareService = dependencies.pageShareService,
        )
    }

    fun getEpubReaderSettingsViewModel(): EpubReaderSettingsViewModel {
        return EpubReaderSettingsViewModel(
            settingsRepository = appRepositories.epubReaderSettingsRepository,
            commonSettingsRepository = appRepositories.settingsRepository,
        )
    }

    fun getCurvesViewModel(
        bookId: KomgaBookId,
        pageNumber: Int,
    ): ColorCorrectionViewModel {
        return ColorCorrectionViewModel(
            bookColorCorrectionRepository = appRepositories.bookColorCorrectionRepository,
            curvePresetRepository = appRepositories.colorCurvesPresetsRepository,
            levelsPresetRepository = appRepositories.colorLevelsPresetRepository,
            imageLoader = dependencies.bookImageLoader,
            appNotifications = dependencies.appNotifications,
            bookId = bookId,
            pageNumber = pageNumber,
            settingsRepository = appRepositories.imageReaderSettingsRepository,
        )
    }

    fun getSeriesBulkActions() = SeriesBulkActions(
        seriesApi = komgaApi.seriesApi,
        komfClient = dependencies.komfClientFactory.metadataClient(KOMGA),
        taskEmitter = dependencies.offlineDependencies?.taskEmitter,
        notifications = dependencies.appNotifications,
    )

    fun getCollectionBulkActions() = CollectionBulkActions(
        komgaApi.collectionsApi,
        dependencies.appNotifications,
    )

    fun getBookBulkActions() = BookBulkActions(
        bookApi = komgaApi.bookApi,
        taskEmitter = dependencies.offlineDependencies?.taskEmitter,
        notifications = dependencies.appNotifications
    )

    fun getReadListBulkActions() = ReadListBulkActions(
        komgaApi.readListApi,
        dependencies.appNotifications,
    )

    fun getImageReaderSettingsViewModel(): ImageReaderSettingsViewModel {
        return ImageReaderSettingsViewModel(
            settingsRepository = appRepositories.imageReaderSettingsRepository,
            commonSettingsRepository = appRepositories.settingsRepository,
            appNotifications = dependencies.appNotifications,

            onnxRuntime = dependencies.onnxRuntime,
            upscaler = dependencies.upscaler,
            panelDetector = dependencies.panelDetector,
            onnxRuntimeInstaller = dependencies.onnxRuntimeInstaller,
            onnxModelDownloader = dependencies.onnxModelDownloader,

            coilMemoryCache = dependencies.coilImageLoader.memoryCache,
            coilDiskCache = dependencies.coilImageLoader.diskCache,
            readerDiskCache = dependencies.bookImageLoader.diskCache,
            colorCorrectionDependencies = DefaultColorCorrectionDependencies(
                appRepositories.imageReaderSettingsRepository,
                appRepositories.colorCurvesPresetsRepository,
                appRepositories.colorLevelsPresetRepository,
                dependencies.appNotifications,
            ),
        )
    }

    fun getOfflineModeSettingsViewModel(): OfflineSettingsViewModel {
        val offlineDependencies = checkNotNull(dependencies.offlineDependencies)
        return OfflineSettingsViewModel(
            authState = dependencies.komgaSharedState,
            appNotifications = dependencies.appNotifications,
            offlineSettingsRepository = offlineDependencies.repositories.offlineSettingsRepository,
            userRepository = offlineDependencies.repositories.userRepository,
            serverRepository = offlineDependencies.repositories.mediaServerRepository,
            offlineLibraryApi = offlineDependencies.komgaApi.libraryApi,
            logJournalRepository = offlineDependencies.repositories.logJournalRepository,
            serverDeleteAction = offlineDependencies.actions.get(),
            userDeleteAction = offlineDependencies.actions.get(),
            platformContext = dependencies.coilContext,
            bookRepository = offlineDependencies.repositories.bookRepository,
            seriesRepository = offlineDependencies.repositories.seriesRepository,
            mediaRepository = offlineDependencies.repositories.mediaRepository,
            bookDeleteAction = offlineDependencies.actions.get(),
            seriesDeleteAction = offlineDependencies.actions.get(),

            taskEmitter = offlineDependencies.taskEmitter,
            tasksRepository = offlineDependencies.repositories.tasksRepository,
            downloadEvents = offlineDependencies.bookDownloadEvents
        )
    }

    fun getLocalLibraryViewModel(): LocalLibraryViewModel =
        LocalLibraryViewModel(dependencies.offlineDependencies?.localLibraryManager)

    fun getOfflineLoginViewModel(): OfflineLoginViewModel {
        val offlineDependencies = checkNotNull(dependencies.offlineDependencies)
        return OfflineLoginViewModel(
            appNotifications = dependencies.appNotifications,
            offlineSettingsRepository = offlineDependencies.repositories.offlineSettingsRepository,
            userRepository = offlineDependencies.repositories.userRepository,
            serverRepository = offlineDependencies.repositories.mediaServerRepository,
            komgaAuthState = dependencies.komgaSharedState,
            offlineLibraryApi = offlineDependencies.komgaApi.libraryApi,
            logJournalRepository = offlineDependencies.repositories.logJournalRepository,
            serverDeleteAction = offlineDependencies.actions.get(),
            userDeleteAction = offlineDependencies.actions.get(),
        )
    }

    fun getStartupUpdateChecker() = startupUpdateChecker

    fun getLibraries(): StateFlow<List<KomgaLibrary>> = dependencies.komgaSharedState.libraries

    private fun getLibraryFlow(id: KomgaLibraryId?, api: KomgaApi = komgaApi): Flow<KomgaLibrary?> {
        if (id == null) return flowOf(null)
        if (id.isLocalLibrary()) return flow { emit(api.libraryApi.getLibrary(id)) }
        return dependencies.komgaSharedState.libraries.map { libraries -> libraries.firstOrNull { it.id == id } }
    }

    private fun getGridCardWidth(): Flow<Dp> {
        return appRepositories.settingsRepository.getCardWidth().map { it.dp }
    }
}
