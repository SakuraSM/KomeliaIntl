package snd.komelia.ui.collection

import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.core.model.ScreenModelStore
import java.io.IOException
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
import snd.komelia.ui.LoadState
import snd.komga.client.collection.KomgaCollection
import snd.komga.client.collection.KomgaCollectionId
import snd.komga.client.common.Page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

@OptIn(InternalVoyagerApi::class, ExperimentalCoroutinesApi::class)
class CollectionLoadRecoveryTest {
    @Test
    fun failingToLoadAndRetryingNeverWritesCollectionOrder() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = "collection-load-recovery"
        val id = KomgaCollectionId("synthetic")
        val time = Instant.fromEpochMilliseconds(1_000)
        val collection = KomgaCollection(id, "Synthetic collection", true, emptyList(), time, time, false)
        var shouldFail = true
        var orderingWrites = 0
        var seriesReads = 0
        try {
            val vm = ScreenModelStore.getOrPut(owner, null) {
                CollectionViewModel(
                    collectionId = id,
                    collectionApi = stub {
                        when (it) {
                            "getOne" -> if (shouldFail) throw IOException("synthetic 503") else collection
                            "getSeriesForCollection" -> {
                                seriesReads++
                                Page.empty<Any>()
                            }
                            "updateOne" -> {
                                orderingWrites++
                                collection
                            }
                            else -> error("Unexpected collection request: $it")
                        }
                    },
                    notifications = AppNotifications(),
                    seriesApi = stub { error("Unexpected series request: $it") },
                    komgaEvents = MutableSharedFlow(),
                    taskEmitter = null,
                    cardWidthFlow = flowOf(170.dp),
                )
            }
            vm.initialize()
            advanceUntilIdle()
            assertIs<LoadState.Error>(vm.state.value)
            assertEquals(0, seriesReads)
            assertEquals(0, orderingWrites)

            shouldFail = false
            vm.reload()
            advanceUntilIdle()
            assertIs<LoadState.Success<Unit>>(vm.state.value)
            assertEquals(collection, vm.collection)
            assertEquals(1, seriesReads)
            assertEquals(0, orderingWrites)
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
