package snd.komelia

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.client.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import okio.Path.Companion.toPath
import snd.komelia.api.RemoteActuatorApi
import snd.komelia.api.RemoteAnnouncementsApi
import snd.komelia.api.RemoteApi
import snd.komelia.api.RemoteBookApi
import snd.komelia.api.RemoteCollectionsApi
import snd.komelia.api.RemoteFileSystemApi
import snd.komelia.api.LocalFirstBookApi
import snd.komelia.api.RemoteLibraryApi
import snd.komelia.api.RemoteReadListApi
import snd.komelia.api.RemoteReferentialApi
import snd.komelia.api.RemoteSeriesApi
import snd.komelia.api.RemoteSettingsApi
import snd.komelia.api.RemoteTaskApi
import snd.komelia.api.RemoteUserApi
import snd.komelia.http.ApiKeyStore
import snd.komelia.http.RememberMePersistingCookieStore
import snd.komelia.homefilters.KomgaSearchRequestSerializersModule
import snd.komelia.image.BookImageLoader
import snd.komelia.image.KomeliaImageDecoder
import snd.komelia.image.KomeliaPanelDetector
import snd.komelia.image.KomeliaUpscaler
import snd.komelia.image.ReaderImageFactory
import snd.komelia.image.coil.CoilAwareDecoder
import snd.komelia.image.coil.CoilDecoder
import snd.komelia.image.coil.FileMapper
import snd.komelia.image.coil.KomeliaFetcherFactory
import snd.komelia.image.processing.ColorCorrectionStep
import snd.komelia.image.processing.CropBordersStep
import snd.komelia.image.processing.ImageProcessingPipeline
import snd.komelia.komga.api.KomgaApi
import snd.komelia.komga.api.KomgaBookApi
import snd.komelia.offline.OfflineDependencies
import snd.komelia.offline.OfflineModule
import snd.komelia.offline.OfflineRepositories
import snd.komelia.onnxruntime.OnnxRuntime
import snd.komelia.settings.ImageReaderSettingsRepository
import snd.komelia.ui.DependencyContainer
import snd.komelia.updates.AppUpdater
import snd.komelia.updates.OnnxModelDownloader
import snd.komelia.updates.OnnxRuntimeInstaller
import snd.komelia.updates.UpdateClient
import snd.komf.client.KomfClientFactory
import snd.komf.client.KomfMangaBakaClient
import snd.komga.client.KomgaClientFactory
import snd.komga.client.sse.KomgaEvent
import snd.komga.client.user.KomgaUser
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.measureTimedValue

private val logger = KotlinLogging.logger { }

abstract class AppModule {
    protected val initScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    protected val appNotifications = AppNotifications()

    suspend fun initDependencies(): DependencyContainer {
        beforeInit()
        val appRepositories = createAppRepositories()
        closeInterruptedReadingCheckpoints(appRepositories)
        val offlineRepositories = createOfflineRepositories()
        val appJson = Json {
            ignoreUnknownKeys = true
            serializersModule = KomgaSearchRequestSerializersModule
        }
        val ktor = createKtorClient().config {
            install(ContentNegotiation) { json(appJson) }
        }
        val ktorWithoutCache = createKtorClientWithoutCache().config {
            install(ContentNegotiation) { json(appJson) }
        }

        val updateClient = UpdateClient(
            ktor = ktor,
            ktorWithoutCache = ktorWithoutCache,
        )

        val primaryServerUrl = appRepositories.settingsRepository.getServerUrl().stateIn(initScope)
        val lanServerUrl = appRepositories.settingsRepository.getLanServerUrl().stateIn(initScope)
        val serverUrlResolver = DefaultServerUrlResolver(
            primaryServerUrl = primaryServerUrl,
            lanServerUrl = lanServerUrl,
            lanAutoSwitchEnabled = appRepositories.settingsRepository.getLanAutoSwitchEnabled().stateIn(initScope),
            networkChangeEvents = networkChangeEvents(),
            httpClient = ktorWithoutCache.config { expectSuccess = false },
            scope = initScope,
        )
        val baseUrl = serverUrlResolver.effectiveServerUrl
        val knownServerUrls = primaryServerUrl.combine(lanServerUrl) { primary, lan ->
            listOf(primary, lan)
                .filter { it.isNotBlank() }
                .distinct()
                .mapNotNull { runCatching { Url(it) }.getOrNull() }
        }.stateIn(initScope)
        val komfUrl = appRepositories.komfSettingsRepository.getKomfUrl().stateIn(initScope)
        val komfEnabled = appRepositories.komfSettingsRepository.getKomfEnabled()
        val mangaBakaEnabled = appRepositories.komfSettingsRepository.getMangaBakaEnabled()

        val parsedBaseUrl = baseUrl.map { runCatching { Url(it) }.getOrNull() }.stateIn(initScope)
        val cookiesStorage = RememberMePersistingCookieStore(
            parsedBaseUrl,
            knownServerUrls,
            appRepositories.secretsRepository
        )
        cookiesStorage.loadRememberMeCookie()
        val apiKeyStore = ApiKeyStore(
            parsedBaseUrl,
            appRepositories.secretsRepository
        )
        apiKeyStore.loadStoredApiKey()

        val komgaClientFactory = KomgaClientFactory.Builder()
            .ktor(ktor)
            .baseUrl { baseUrl.value }
            .cookieStorage(cookiesStorage)
            .apiKey { apiKeyStore.apiKey }
            .build()

        val komgaClientFactoryNoCache = KomgaClientFactory.Builder()
            .ktor(ktorWithoutCache)
            .baseUrl { baseUrl.value }
            .cookieStorage(cookiesStorage)
            .apiKey { apiKeyStore.apiKey }
            .build()

        val komfClientFactory = KomfClientFactory.Builder()
            .baseUrl { komfUrl.value }
            .ktor(ktor)
            .build()
        val komfMangaBaka = komfEnabled.combine(mangaBakaEnabled) { komf, mangabaka -> komf && mangabaka }
            .map { enabled -> if (enabled) komfClientFactory.mangaBaka() else null }

        val imageDecoder = createImageDecoder()

        val isOffline = offlineRepositories?.offlineSettingsRepository?.getOfflineMode()?.stateIn(initScope)
            ?: MutableStateFlow(false)
        val currentUserFlow = MutableStateFlow<KomgaUser?>(null)
        val currentServerUrl = baseUrl

        val androidContext = createCoilContext()
        val offlineModule: OfflineDependencies? = offlineRepositories?.let {
            createOfflineModule(
                repositories = offlineRepositories,
                komgaClientFactory = komgaClientFactoryNoCache,
                onlineUser = currentUserFlow
                    .combine(isOffline) { user, isOffline -> if (isOffline) null else user }
                    .stateIn(initScope),
                onlineServerUrl = baseUrl,
                isOffline = isOffline,
            )?.initDependencies()
        }

        val komgaApi = isOffline.map { offline ->
            if (offline && offlineModule != null) offlineModule.komgaApi
            else createRemoteApi(
                komgaClientFactory = komgaClientFactory,
                offlineRepositories = offlineRepositories,
                offlineApi = offlineModule?.komgaApi,
                offlineEvents = offlineModule?.komgaEvents,
                komfMangaBaka = komfMangaBaka,
            )
        }.stateIn(initScope)

        val komgaNoRemoteCacheApi = isOffline.map { offline ->
            if (offline && offlineModule != null) offlineModule.komgaApi
            else createRemoteApi(
                komgaClientFactory = komgaClientFactoryNoCache,
                offlineRepositories = offlineRepositories,
                offlineApi = offlineModule?.komgaApi,
                offlineEvents = offlineModule?.komgaEvents,
                komfMangaBaka = komfMangaBaka,
            )
        }.stateIn(initScope)

        val komgaSharedState = KomgaAuthenticationState(
            userApi = komgaApi.map { it.userApi }.stateIn(initScope),
            libraryApi = komgaApi.map { it.libraryApi }.stateIn(initScope),
            currentUserFlow = currentUserFlow,
            serverUrl = currentServerUrl,
            primaryServerUrl = primaryServerUrl,
            offlineServer = { user -> offlineRepositories?.mediaServerRepository?.findByUserId(user.id)?.url.orEmpty() },
            isOffline = { isOffline.value },
        )


        val colorCorrectionStep = ColorCorrectionStep(
            appRepositories.bookColorCorrectionRepository,
            appRepositories.imageReaderSettingsRepository.getDefaultColorCorrection(),
        )
        val imagePipeline = createImagePipeline(
            cropBorders = appRepositories.imageReaderSettingsRepository.getCropBorders().stateIn(initScope),
            colorCorrectionStep = colorCorrectionStep
        )
        val onnxRuntimeInstaller = createOnnxRuntimeInstaller(updateClient)
        val onnxModelDownloader = createOnnxModelDownloader(updateClient)
        val onnxRuntime = createOnnxRuntime()

        val upscaler = if (onnxRuntime != null && onnxModelDownloader != null) {
            createUpscaler(
                onnxRuntime,
                onnxModelDownloader,
                appRepositories.imageReaderSettingsRepository
            )
        } else null

        val panelDetector = if (onnxRuntime != null && onnxModelDownloader != null) {
            createPanelDetector(
                onnxRuntime,
                onnxModelDownloader,
                appRepositories.imageReaderSettingsRepository
            )
        } else null

        val coil = createCoil(
            komgaApi = komgaApi,
            komfMangaBaka = komfClientFactory.mangaBaka(),
            context = androidContext,
            decoder = imageDecoder,
        )

        val komgaEvents = ManagedKomgaEvents(
            komgaApi = komgaApi,
            memoryCache = coil.memoryCache,
            diskCache = coil.diskCache,
            libraryApi = komgaApi.map { it.libraryApi },
            komgaSharedState = komgaSharedState
        )

        val readerImageFactory = createReaderImageFactory(
            imageDecoder = imageDecoder,
            pipeline = imagePipeline,
            settings = appRepositories.imageReaderSettingsRepository,
            onnxRuntimeUpscaler = upscaler,
        )

        val dependencies = DependencyContainer(
            appRepositories = appRepositories,
            serverUrlResolver = serverUrlResolver,
            apiKeyStore = apiKeyStore,

            komgaApi = komgaApi,
            isOffline = isOffline,
            komfClientFactory = komfClientFactory,
            appNotifications = appNotifications,
            komgaSharedState = komgaSharedState,
            komgaEvents = komgaEvents,
            appUpdater = createAppUpdater(updateClient),
            updateClient = updateClient,

            coilContext = androidContext,
            coilImageLoader = coil,
            imageDecoder = imageDecoder,
            bookImageLoader = createReaderImageLoader(
                bookApi = komgaNoRemoteCacheApi.map { it.bookApi }.stateIn(initScope),
                imageFactory = readerImageFactory,
                imageDecoder = createImageDecoder()
            ),
            readerImageFactory = readerImageFactory,
            windowState = createWindowState(),
            colorCorrectionStep = colorCorrectionStep,
            onnxRuntimeInstaller = onnxRuntimeInstaller,
            onnxModelDownloader = onnxModelDownloader,
            onnxRuntime = onnxRuntime,
            upscaler = upscaler,
            panelDetector = panelDetector,
            offlineDependencies = offlineModule,
            pageShareService = createPageShareService(),
        )
        afterInit(dependencies)
        return dependencies
    }

    protected open suspend fun beforeInit() = Unit
    protected open suspend fun afterInit(dependencies: DependencyContainer) = Unit

    @OptIn(ExperimentalTime::class)
    private suspend fun closeInterruptedReadingCheckpoints(appRepositories: AppRepositories) {
        runCatching {
            appRepositories.readingStatsRepository.markOpenCheckpointsInterrupted(
                Clock.System.now().toEpochMilliseconds()
            )
        }
    }

    protected fun createRemoteApi(
        komgaClientFactory: KomgaClientFactory,
        offlineRepositories: OfflineRepositories?,
        offlineApi: snd.komelia.offline.api.OfflineKomgaApi?,
        offlineEvents: SharedFlow<KomgaEvent>?,
        komfMangaBaka: Flow<KomfMangaBakaClient?>,
    ): RemoteApi {
        val remoteBookApi = RemoteBookApi(
            bookClient = komgaClientFactory.bookClient(),
            offlineBookRepository = offlineRepositories?.bookRepository,
        )
        val bookApi = if (offlineRepositories != null && offlineApi != null) {
            LocalFirstBookApi(
                remoteBookApi = remoteBookApi,
                offlineBookApi = offlineApi.bookApi,
                offlineBookRepository = offlineRepositories.bookRepository,
            )
        } else remoteBookApi

        return RemoteApi(
            actuatorApi = RemoteActuatorApi(komgaClientFactory.actuatorClient()),
            announcementsApi = RemoteAnnouncementsApi(komgaClientFactory.announcementClient()),
            bookApi = bookApi,
            collectionsApi = RemoteCollectionsApi(komgaClientFactory.collectionClient(), komfMangaBaka, appNotifications),
            fileSystemApi = RemoteFileSystemApi(komgaClientFactory.fileSystemClient()),
            libraryApi = RemoteLibraryApi(komgaClientFactory.libraryClient()),
            readListApi = RemoteReadListApi(
                readListClient = komgaClientFactory.readListClient(),
                offlineBookRepository = offlineRepositories?.bookRepository
            ),
            referentialApi = RemoteReferentialApi(komgaClientFactory.referentialClient()),
            seriesApi = RemoteSeriesApi(komgaClientFactory.seriesClient(), komfMangaBaka, appNotifications),
            settingsApi = RemoteSettingsApi(komgaClientFactory.settingsClient()),
            tasksApi = RemoteTaskApi(komgaClientFactory.taskClient()),
            userApi = RemoteUserApi(komgaClientFactory.userClient()),
            komgaClientFactory = komgaClientFactory,
            offlineEvents = offlineEvents ?: MutableSharedFlow()
        )
    }

    protected fun createCoil(
        komgaApi: StateFlow<KomgaApi>,
        komfMangaBaka: KomfMangaBakaClient,
        context: PlatformContext,
        decoder: KomeliaImageDecoder,
    ): ImageLoader {

        val timed = measureTimedValue {
            val diskCache = getCoilCacheDirectory()?.let { kotlinxPath ->
                DiskCache.Builder()
                    // kotlinx -> okio path
                    .directory(kotlinxPath.toString().toPath())
                    .build()
            }
            diskCache?.clear()
            val coilAwareDecoder = CoilAwareDecoder(decoder)

            ImageLoader.Builder(context)
                .components {
                    add(FileMapper())
                    add(CoilDecoder.Factory(coilAwareDecoder))
                    add(KomeliaFetcherFactory(komgaApi, komfMangaBaka, coilAwareDecoder))
                }
                .memoryCache(createCoilMemoryCache())
                .diskCache { diskCache }
                .build()
                .also { loader -> SingletonImageLoader.setSafe { loader } }
        }
        logger.info { "initialized Coil in ${timed.duration}" }
        return timed.value
    }

    protected fun createReaderImageLoader(
        bookApi: StateFlow<KomgaBookApi>,
        imageFactory: ReaderImageFactory,
        imageDecoder: KomeliaImageDecoder
    ): BookImageLoader {
        val diskCache = getReaderCacheDirectory()?.let { kotlinxPath ->
            DiskCache.Builder()
                .directory(kotlinxPath.toString().toPath())
                .build()
        }
        return BookImageLoader(
            bookClient = bookApi,
            readerImageFactory = imageFactory,
            imageDecoder = imageDecoder,
            diskCache = diskCache
        )
    }

    protected fun createImagePipeline(
        cropBorders: StateFlow<Boolean>,
        colorCorrectionStep: ColorCorrectionStep,
    ): ImageProcessingPipeline {
        val pipeline = ImageProcessingPipeline()
        pipeline.addStep(colorCorrectionStep)

        pipeline.addStep(CropBordersStep(cropBorders))
        return pipeline
    }


    protected abstract suspend fun createAppRepositories(): AppRepositories
    protected abstract suspend fun createOfflineRepositories(): OfflineRepositories?
    protected abstract fun createKtorClient(): HttpClient
    protected abstract fun createKtorClientWithoutCache(): HttpClient
    protected open fun networkChangeEvents(): Flow<Unit> = emptyFlow()

    protected abstract fun createAppUpdater(updateClient: UpdateClient): AppUpdater?

    protected abstract suspend fun createImageDecoder(): KomeliaImageDecoder
    protected abstract suspend fun createReaderImageFactory(
        imageDecoder: KomeliaImageDecoder,
        pipeline: ImageProcessingPipeline,
        settings: ImageReaderSettingsRepository,
        onnxRuntimeUpscaler: KomeliaUpscaler?,
    ): ReaderImageFactory

    protected abstract fun createWindowState(): AppWindowState
    protected open fun createPageShareService(): snd.komelia.image.PageShareService? = null
    protected abstract fun createCoilContext(): PlatformContext
    protected abstract fun createOnnxRuntimeInstaller(updateClient: UpdateClient): OnnxRuntimeInstaller?
    protected abstract fun createOnnxModelDownloader(updateClient: UpdateClient): OnnxModelDownloader?
    protected abstract fun createOnnxRuntime(): OnnxRuntime?
    protected abstract suspend fun createUpscaler(
        onnxRuntime: OnnxRuntime,
        modelDownloader: OnnxModelDownloader,
        settings: ImageReaderSettingsRepository,
    ): KomeliaUpscaler?

    protected abstract suspend fun createPanelDetector(
        onnxRuntime: OnnxRuntime,
        modelDownloader: OnnxModelDownloader,
        settings: ImageReaderSettingsRepository,
    ): KomeliaPanelDetector?

    protected abstract fun getCoilCacheDirectory(): Path?
    protected abstract fun createCoilMemoryCache(): MemoryCache?
    protected abstract fun getReaderCacheDirectory(): Path?

    protected abstract fun createOfflineModule(
        repositories: OfflineRepositories,
        onlineUser: StateFlow<KomgaUser?>,
        onlineServerUrl: StateFlow<String>,
        isOffline: StateFlow<Boolean>,
        komgaClientFactory: KomgaClientFactory,
    ): OfflineModule?
}
