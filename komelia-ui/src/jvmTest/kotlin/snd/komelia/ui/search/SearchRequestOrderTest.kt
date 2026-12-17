package snd.komelia.ui.search

import cafe.adriel.voyager.core.annotation.InternalVoyagerApi
import cafe.adriel.voyager.core.model.ScreenModelStore
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import snd.komelia.AppNotifications
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.ui.LoadState
import snd.komga.client.common.Page

@OptIn(ExperimentalCoroutinesApi::class, InternalVoyagerApi::class)
class SearchRequestOrderTest {
    @Test fun delayedOldPaginationDoesNotReplaceTheNewQueryPage() = checkLatePage(fail = false)
    @Test fun delayedOldPaginationErrorLeavesNewQueryUsable() = checkLatePage(fail = true)

    private fun checkLatePage(fail: Boolean) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = "cr-search-replay"
        val oldPage = CompletableDeferred<Page<KomeliaBook>>()
        var delayNextBookRequest = false
        try {
            val vm = ScreenModelStore.getOrPut(owner, null) {
                SearchViewModel(
                    seriesApi = stub { _, _ -> Page.empty<Any>() },
                    bookApi = stub { name, args ->
                        check(name == "getBookList")
                        if (delayNextBookRequest) {
                            delayNextBookRequest = false
                            val wait: suspend () -> Page<KomeliaBook> = { withContext(NonCancellable) { oldPage.await() } }
                            @Suppress("UNCHECKED_CAST")
                            wait.startCoroutineUninterceptedOrReturn(args.last() as Continuation<Page<KomeliaBook>>)
                        } else Page.empty<KomeliaBook>().copy(number = 0, totalPages = 5, totalElements = 50)
                    },
                    offlineSeriesApi = null, offlineBookApi = null, localLibraryManager = null,
                    appNotifications = AppNotifications(),
                )
            }
            vm.initialize("old")
            advanceUntilIdle()
            assertIs<LoadState.Success<Unit>>(vm.state.value)
            delayNextBookRequest = true
            vm.onBookPageChange(2)
            runCurrent()
            check(!delayNextBookRequest)
            vm.query = "new"
            advanceUntilIdle()
            assertEquals(1, vm.bookCurrentPage)
            if (fail) oldPage.completeExceptionally(IllegalStateException("stale page"))
            else oldPage.complete(Page.empty<KomeliaBook>().copy(number = 1, totalPages = 5, totalElements = 50))
            advanceUntilIdle()
            assertEquals(1, vm.bookCurrentPage)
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
