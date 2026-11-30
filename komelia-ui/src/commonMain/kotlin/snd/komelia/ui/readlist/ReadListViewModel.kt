package snd.komelia.ui.readlist

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted.Companion.Eagerly
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import snd.komelia.AppNotifications
import snd.komelia.komga.api.KomgaBookApi
import snd.komelia.komga.api.KomgaReadListApi
import snd.komelia.komga.api.model.KomeliaBook
import snd.komelia.offline.tasks.OfflineTaskEmitter
import snd.komelia.ui.LoadState
import snd.komelia.ui.LoadState.Error
import snd.komelia.ui.LoadState.Uninitialized
import snd.komelia.ui.common.cards.defaultCardWidth
import snd.komelia.ui.common.menus.BookMenuActions
import snd.komga.client.book.KomgaBookId
import snd.komga.client.common.KomgaPageRequest
import snd.komga.client.common.PatchValue
import snd.komga.client.readlist.KomgaReadList
import snd.komga.client.readlist.KomgaReadListId
import snd.komga.client.readlist.KomgaReadListUpdateRequest
import snd.komga.client.sse.KomgaEvent
import snd.komga.client.sse.KomgaEvent.BookChanged
import snd.komga.client.sse.KomgaEvent.BookDeleted
import snd.komga.client.sse.KomgaEvent.ReadListChanged
import snd.komga.client.sse.KomgaEvent.ReadProgressChanged
import snd.komga.client.sse.KomgaEvent.ReadProgressDeleted

class ReadListViewModel(
    private val readListId: KomgaReadListId,
    private val readListApi: KomgaReadListApi,
    private val bookApi: KomgaBookApi,
    private val taskEmitter: OfflineTaskEmitter?,
    private val notifications: AppNotifications,
    private val komgaEvents: SharedFlow<KomgaEvent>,
    cardWidthFlow: Flow<Dp>
) : StateScreenModel<LoadState<Unit>>(Uninitialized) {
    val cardWidth = cardWidthFlow.stateIn(screenModelScope, Eagerly, defaultCardWidth.dp)

    var readList by mutableStateOf<KomgaReadList?>(null)
    var books by mutableStateOf<List<KomeliaBook>>(emptyList())

    var totalBookPages by mutableStateOf(1)
        private set
    var totalBookCount by mutableStateOf(0)
        private set
    var currentBookPage by mutableStateOf(1)
        private set
    var pageLoadSize by mutableStateOf(100)
        private set

    var isInEditMode by mutableStateOf(false)
        private set
    var selectedBooks by mutableStateOf<List<KomeliaBook>>(emptyList())
        private set

    private val isAnyItemDragging = MutableStateFlow(false)
    private val orderWriteMutex = Mutex()
    private var orderBeforeMove: List<KomgaBookId>? = null
    private var requestedPage = 1

    private val reloadEventsEnabled = MutableStateFlow(true)
    private val reloadJobsFlow = MutableSharedFlow<Unit>(1, 0, BufferOverflow.DROP_OLDEST)
    fun initialize() {
        if (state.value !is Uninitialized) {
            reload()
            return
        }

        mutableState.value = LoadState.Loading
        reload()
        startKomgaEventListener()

        reloadJobsFlow.onEach {
            reloadEventsEnabled.first { it }
            reloadData()
            delay(1000)
        }.launchIn(screenModelScope)
    }

    fun reload() {
        screenModelScope.launch { reloadData() }
    }

    private suspend fun reloadData() {
        isAnyItemDragging.first { !it } // suspend while drag is in progress

        mutableState.value = LoadState.Loading
        if (!loadReadList()) return

        if (isInEditMode) loadAllBooks()
        else loadBooks(requestedPage)

        if (selectedBooks.isNotEmpty()) {
            val selectedIds = selectedBooks.map { it.id }
            selectedBooks = books.filter { it.id in selectedIds }
        }

    }

    fun bookMenuActions() = BookMenuActions(
        bookApi = bookApi,
        notifications = notifications,
        scope = screenModelScope,
        taskEmitter = taskEmitter,
        onReadProgressChanged = { reload() },
    )

    fun onReadListDelete() {
        notifications.runCatchingToNotifications(screenModelScope) {
            readListApi.deleteOne(readListId)
        }
    }

    fun onPageSizeChange(pageSize: Int) {
        pageLoadSize = pageSize
        notifications.runCatchingToNotifications(screenModelScope) {
            loadBooks(1)
        }
    }

    fun onPageChange(pageNumber: Int) {
        notifications.runCatchingToNotifications(screenModelScope) {
            loadBooks(pageNumber)
        }
    }

    fun setEditMode(editMode: Boolean) {
        this.isInEditMode = editMode

        if (editMode) {
            if (totalBookCount != books.size) screenModelScope.launch { loadAllBooks() }
        } else {
            if (pageLoadSize != books.size) screenModelScope.launch { loadBooks(1) }
            selectedBooks = emptyList()
        }

    }

    fun onBookSelect(book: KomeliaBook) {
        if (selectedBooks.any { it.id == book.id }) {
            selectedBooks = selectedBooks.filter { it.id != book.id }
        } else this.selectedBooks += book
        if (selectedBooks.isNotEmpty()) setEditMode(true)
    }

    fun onBookReorder(fromIndex: Int, toIndex: Int) {
        if (!isInEditMode || readList?.ordered != true || readList?.filtered != false ||
            state.value !is LoadState.Success || books.size != totalBookCount ||
            fromIndex == toIndex || fromIndex !in books.indices || toIndex !in books.indices) return
        if (orderBeforeMove == null) orderBeforeMove = books.map { it.id }
        books = books.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
    }

    fun onReorderDragStateChange(isDragging: Boolean) {
        isAnyItemDragging.value = isDragging
        if (isDragging) return
        val original = orderBeforeMove ?: return
        orderBeforeMove = null
        val order = books.map { it.id }
        // A filtered or partially loaded list cannot safely replace its server membership.
        if (!isInEditMode || state.value !is LoadState.Success || readList?.filtered != false ||
            original == order || order.toSet() != readList?.bookIds?.toSet()) return
        screenModelScope.launch {
            orderWriteMutex.withLock {
                notifications.runCatchingToNotifications {
                    readListApi.updateOne(readListId, KomgaReadListUpdateRequest(bookIds = PatchValue.Some(order)))
                }.onFailure { reload() }
            }
        }
    }

    private suspend fun loadReadList(): Boolean =
        notifications.runCatchingToNotifications { readList = readListApi.getOne(readListId) }
            .onFailure { mutableState.value = Error(it) }.isSuccess

    private suspend fun loadAllBooks() {
        loadBooks(KomgaPageRequest(unpaged = true))
    }

    private suspend fun loadBooks(page: Int) {
        requestedPage = page
        loadBooks(
            KomgaPageRequest(pageIndex = page - 1, size = pageLoadSize)
        )
    }

    private suspend fun loadBooks(pageRequest: KomgaPageRequest) {
        notifications.runCatchingToNotifications {
            mutableState.value = LoadState.Loading
            val readListPage = readListApi.getBooksForReadList(readListId, pageRequest = pageRequest)

            currentBookPage = readListPage.number + 1
            totalBookPages = readListPage.totalPages
            totalBookCount = readListPage.totalElements
            books = readListPage.content
            mutableState.value = LoadState.Success(Unit)

        }.onFailure { mutableState.value = Error(it) }
    }

    fun stopKomgaEventHandler() {
        orderBeforeMove = null
        isAnyItemDragging.value = false
        reloadEventsEnabled.value = false
    }

    fun startKomgaEventHandler() {
        reloadEventsEnabled.value = true
    }

    private fun startKomgaEventListener() {
        komgaEvents.onEach { event ->
            when (event) {
                is ReadListChanged -> onReadListChange(event)
                is BookChanged -> onBookChange(event)
                is BookDeleted -> onBookChange(event)
                is ReadProgressChanged -> onReadProgressChange(event)
                is ReadProgressDeleted -> onReadProgressChange(event)
                else -> {}
            }
        }.launchIn(screenModelScope)
    }

    private fun onReadListChange(event: ReadListChanged) {
        if (event.readListId == readListId) reloadJobsFlow.tryEmit(Unit)
    }

    private fun onBookChange(event: KomgaEvent.BookEvent) {
        if (books.any { it.id == event.bookId }) reloadJobsFlow.tryEmit(Unit)
    }

    private fun onReadProgressChange(event: KomgaEvent.ReadProgressEvent) {
        if (books.any { it.id == event.bookId }) reloadJobsFlow.tryEmit(Unit)
    }
}
