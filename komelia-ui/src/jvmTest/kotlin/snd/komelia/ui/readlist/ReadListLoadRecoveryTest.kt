package snd.komelia.ui.readlist

import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.core.model.ScreenModelStore
import java.io.IOException
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant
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
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.ui.LoadState
import snd.komga.client.common.Page
import snd.komga.client.readlist.KomgaReadList
import snd.komga.client.readlist.KomgaReadListId

@OptIn(ExperimentalCoroutinesApi::class, InternalVoyagerApi::class)
class ReadListLoadRecoveryTest {
    @Test fun readListFailureMustNotWriteOrderAndRetryMustReloadBooks() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = "cr-readlist-replay"
        val id = KomgaReadListId("synthetic-review")
        val now = Instant.fromEpochMilliseconds(1000)
        val list = KomgaReadList(id, "Synthetic list", "", true, emptyList(), now, now, false)
        var fail = true
        var writes = 0
        var reads = 0
        var failPage = true
        try {
            val vm = ScreenModelStore.getOrPut(owner, null) {
                ReadListViewModel(
                    readListId = id,
                    readListApi = stub { name, _ ->
                        when (name) {
                            "getOne" -> if (fail) throw IOException("synthetic immediate failure") else list
                            "getBooksForReadList" -> {
                                reads++
                                if (failPage) throw IOException("synthetic page failure")
                                Page.empty<KomeliaBook>()
                            }
                            "updateOne" -> {
                                writes++
                                Unit
                            }
                            else -> error(name)
                        }
                    },
                    bookApi = stub { name, _ -> error(name) },
                    taskEmitter = null,
                    notifications = AppNotifications(),
                    komgaEvents = MutableSharedFlow(),
                    cardWidthFlow = flowOf(170.dp),
                )
            }
            vm.initialize()
            advanceUntilIdle()
            assertIs<LoadState.Error>(vm.state.value)
            fail = false
            vm.reload()
            advanceUntilIdle()
            assertEquals(0, writes)
            assertEquals(1, reads)
            assertIs<LoadState.Error>(vm.state.value)
            failPage = false
            vm.reload()
            advanceUntilIdle()
            assertEquals(0, writes)
            assertEquals(2, reads)
            assertIs<LoadState.Success<Unit>>(vm.state.value)
        } finally {
            ScreenModelStore.onDisposeNavigator(owner)
            Dispatchers.resetMain()
        }
    }

    private inline fun <reified T> stub(crossinline result: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            result(method.name.substringBefore('-'), args ?: emptyArray())
        } as T
}
