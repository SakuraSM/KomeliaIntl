package snd.komelia.ui.library

import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.core.model.ScreenModelStore
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import snd.komelia.AppNotifications
import snd.komga.client.common.Page
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(InternalVoyagerApi::class, ExperimentalCoroutinesApi::class)
class LibraryTabRetentionTest {
    @Test
    fun retainedLibraryDoesNotApplyItsInitialTabAgainAfterReturning() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = "library-tab-retention"
        try {
            val vm = ScreenModelStore.getOrPut(owner, null) {
                LibraryViewModel(
                    libraryApi = stub { error("Unexpected library load: $it") },
                    collectionApi = stub { Page.empty<Any>() },
                    readListsApi = stub { Page.empty<Any>() },
                    taskEmitter = null,
                    seriesApi = stub { error("Unexpected series load: $it") },
                    referentialApi = stub { error("Unexpected referential load: $it") },
                    appNotifications = AppNotifications(),
                    komgaEvents = MutableSharedFlow(),
                    libraryFlow = flowOf(null),
                    settingsRepository = stub { flowOf(20) },
                )
            }

            vm.initialize(initialTab = LibraryTab.COLLECTIONS)
            advanceUntilIdle()
            assertEquals(LibraryTab.COLLECTIONS, vm.currentTab)

            vm.selectTab(LibraryTab.READ_LISTS)
            vm.stopKomgaEventHandler()
            vm.startKomgaEventHandler()
            vm.initialize(initialTab = LibraryTab.SERIES)
            advanceUntilIdle()
            assertEquals(LibraryTab.READ_LISTS, vm.currentTab)
        } finally {
            ScreenModelStore.onDisposeNavigator(owner)
            Dispatchers.resetMain()
        }
    }

    private inline fun <reified T> stub(crossinline response: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            response(method.name.substringBefore('-'))
        } as T
}
