package snd.komelia.reader

import io.ktor.http.Url
import kotlinx.coroutines.flow.map

private const val ACCOUNT_MARKER = "komelia-account-v1:"

// Length framing keeps server paths, user ids and arbitrary imported ids unambiguous.
// Only the configured primary endpoint participates, never a temporary LAN route.
fun readerAccountPrefix(primaryUrl: String, userId: String): String {
    require(userId.isNotBlank())
    val trimmed = primaryUrl.trim()
    val server = if (trimmed.isBlank()) {
        "local"
    } else {
        runCatching {
            Url(trimmed).run {
                "${protocol.name}://$host:$port${encodedPath.trimEnd('/')}"
            }
        }.getOrElse {
            trimmed.trimEnd('/')
        }
    }
    return "$ACCOUNT_MARKER${server.length}:$server${userId.length}:$userId:"
}

fun ReaderDataBackupEnvelope.unassignedRecords() = copy(
    annotations = annotations.filterNot { it.id.startsWith(ACCOUNT_MARKER) },
    bookmarks = bookmarks.filterNot { it.id.startsWith(ACCOUNT_MARKER) },
    sessions = sessions.filterNot { it.id.startsWith(ACCOUNT_MARKER) },
    completions = completions.filterNot { it.id.startsWith(ACCOUNT_MARKER) },
    goal = goal?.takeIf { it.updatedAt > 0L },
)

// Each instance stays bound to its original account, including delayed reader disposal.

class AccountReaderAnnotationRepository(
    private val storage: ReaderAnnotationRepository,
    private val prefix: String,
) : ReaderAnnotationRepository {
    private fun ReaderAnnotation.stored() = copy(id = prefix + id, bookId = prefix + bookId)
    private fun visible(rows: List<ReaderAnnotation>) = rows.mapNotNull {
        if (it.id.startsWith(prefix) && it.bookId.startsWith(prefix)) {
            it.copy(id = it.id.removePrefix(prefix), bookId = it.bookId.removePrefix(prefix))
        } else {
            null
        }
    }

    override fun observeByBook(bookId: String) = storage.observeByBook(prefix + bookId).map(::visible)
    override suspend fun getByBook(bookId: String) = visible(storage.getByBook(prefix + bookId))
    override fun observeAll() = storage.observeAll().map(::visible)
    override suspend fun getAll() = visible(storage.getAll())
    override suspend fun getAllIncludingDeleted() = visible(storage.getAllIncludingDeleted())
    override suspend fun upsert(annotation: ReaderAnnotation) = storage.upsert(annotation.stored())
    override suspend fun upsertRaw(annotation: ReaderAnnotation) = storage.upsertRaw(annotation.stored())
    override suspend fun delete(bookId: String, annotationId: String) =
        storage.delete(prefix + bookId, prefix + annotationId)
    override suspend fun deleteAllForBook(bookId: String) = storage.deleteAllForBook(prefix + bookId)
}

class AccountReaderBookmarkRepository(
    private val storage: ReaderBookmarkRepository,
    private val prefix: String,
) : ReaderBookmarkRepository {
    private fun ReaderBookmark.stored() = copy(id = prefix + id, bookId = prefix + bookId)
    private fun visible(rows: List<ReaderBookmark>) = rows.mapNotNull {
        if (it.id.startsWith(prefix) && it.bookId.startsWith(prefix)) {
            it.copy(id = it.id.removePrefix(prefix), bookId = it.bookId.removePrefix(prefix))
        } else {
            null
        }
    }

    override fun observeByBook(bookId: String) = storage.observeByBook(prefix + bookId).map(::visible)
    override suspend fun getByBook(bookId: String) = visible(storage.getByBook(prefix + bookId))
    override fun observeAll() = storage.observeAll().map(::visible)
    override suspend fun getAll() = visible(storage.getAll())
    override suspend fun getAllIncludingDeleted() = visible(storage.getAllIncludingDeleted())
    override suspend fun upsert(bookmark: ReaderBookmark) = storage.upsert(bookmark.stored())
    override suspend fun upsertRaw(bookmark: ReaderBookmark) = storage.upsertRaw(bookmark.stored())
    override suspend fun delete(bookId: String, bookmarkId: String) =
        storage.delete(prefix + bookId, prefix + bookmarkId)
    override suspend fun deleteAllForBook(bookId: String) = storage.deleteAllForBook(prefix + bookId)
}

class AccountReadingStatsRepository(
    private val storage: ReadingStatsRepository,
    private val prefix: String,
) : ReadingStatsRepository {
    private fun visibleSessions(rows: List<ReadingSessionRecord>) = rows.mapNotNull {
        if (it.id.startsWith(prefix)) {
            it.copy(id = it.id.removePrefix(prefix))
        } else {
            null
        }
    }

    override fun observeSessions() = storage.observeSessions().map(::visibleSessions)
    override suspend fun getAllSessions() = visibleSessions(storage.getAllSessions())
    override suspend fun getAllSessionsIncludingDeleted() =
        visibleSessions(storage.getAllSessionsIncludingDeleted())
    override suspend fun upsertSession(session: ReadingSessionRecord) =
        storage.upsertSession(session.copy(id = prefix + session.id))

    private fun visibleCompletions(rows: List<ReadingCompletionRecord>) = rows.mapNotNull {
        if (it.id.startsWith(prefix)) {
            it.copy(id = it.id.removePrefix(prefix))
        } else {
            null
        }
    }

    override fun observeCompletions() = storage.observeCompletions().map(::visibleCompletions)
    override suspend fun getAllCompletions() = visibleCompletions(storage.getAllCompletions())
    override suspend fun getAllCompletionsIncludingDeleted() =
        visibleCompletions(storage.getAllCompletionsIncludingDeleted())
    override suspend fun upsertCompletion(completion: ReadingCompletionRecord) =
        storage.upsertCompletion(completion.copy(id = prefix + completion.id))

    override fun observeGoal(scopeId: String) =
        storage.observeGoal(prefix + scopeId).map { it.copy(scopeId = scopeId) }
    override suspend fun getGoal(scopeId: String) =
        storage.getGoal(prefix + scopeId).copy(scopeId = scopeId)
    override suspend fun saveGoal(goal: ReadingGoalSettings) =
        storage.saveGoal(goal.copy(scopeId = prefix + goal.scopeId))

    override suspend fun markOpenCheckpointsInterrupted(nowUtcMs: Long): Int {
        val open = getAllSessions().filter { it.endReason == END_REASON_ACTIVE_CHECKPOINT }
        open.forEach { upsertSession(it.copy(endReason = END_REASON_INTERRUPTED, updatedAt = maxOf(nowUtcMs, it.updatedAt))) }
        return open.size
    }
}
