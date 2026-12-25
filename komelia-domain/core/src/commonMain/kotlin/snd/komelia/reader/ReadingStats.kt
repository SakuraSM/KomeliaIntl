package snd.komelia.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

const val READER_KIND_EPUB = "epub"
const val READER_KIND_IMAGE = "image"
const val DEFAULT_GOAL_SCOPE = "global"

const val END_REASON_ACTIVE_CHECKPOINT = "active_checkpoint"
const val END_REASON_PAUSED = "paused"
const val END_REASON_IDLE = "idle"
const val END_REASON_BOOK_SWITCH = "book_switch"
const val END_REASON_CLOSED = "closed"
const val END_REASON_INTERRUPTED = "interrupted"

@Serializable
data class ReadingSessionRecord(
    val id: String,
    val bookId: String,
    val bookTitle: String = "",
    val readerKind: String = READER_KIND_EPUB,
    val startUtcMs: Long,
    val endUtcMs: Long,
    val elapsedMs: Long,
    val localDate: String,
    val timezoneId: String = "UTC",
    val offsetMinutes: Int = 0,
    val endReason: String = END_REASON_CLOSED,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncVersion: Long = 1L,
)

@Serializable
data class ReadingCompletionRecord(
    val id: String,
    val bookId: String,
    val bookTitle: String = "",
    val completedAt: Long,
    val localDate: String,
    val source: String = "reader",
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val syncVersion: Long = 1L,
)

@Serializable
data class ReadingGoalSettings(
    val scopeId: String = DEFAULT_GOAL_SCOPE,
    val minutesPerDay: Int = 30,
    val updatedAt: Long = 0L,
    val syncVersion: Long = 1L,
)

interface ReadingStatsRepository {
    fun observeSessions(): Flow<List<ReadingSessionRecord>>
    suspend fun getAllSessions(): List<ReadingSessionRecord>
    suspend fun getAllSessionsIncludingDeleted(): List<ReadingSessionRecord>
    suspend fun upsertSession(session: ReadingSessionRecord)
    suspend fun markOpenCheckpointsInterrupted(nowUtcMs: Long): Int

    fun observeCompletions(): Flow<List<ReadingCompletionRecord>>
    suspend fun getAllCompletions(): List<ReadingCompletionRecord>
    suspend fun getAllCompletionsIncludingDeleted(): List<ReadingCompletionRecord>
    suspend fun upsertCompletion(completion: ReadingCompletionRecord)

    fun observeGoal(scopeId: String = DEFAULT_GOAL_SCOPE): Flow<ReadingGoalSettings>
    suspend fun getGoal(scopeId: String = DEFAULT_GOAL_SCOPE): ReadingGoalSettings
    suspend fun saveGoal(goal: ReadingGoalSettings)
}

class InMemoryReadingStatsRepository(
    initialSessions: List<ReadingSessionRecord> = emptyList(),
    initialCompletions: List<ReadingCompletionRecord> = emptyList(),
    initialGoals: List<ReadingGoalSettings> = emptyList(),
) : ReadingStatsRepository {
    private val sessions = MutableStateFlow(initialSessions.associateBy { it.id })
    private val completions = MutableStateFlow(initialCompletions.associateBy { it.id })
    private val goals = MutableStateFlow(initialGoals.associateBy { it.scopeId })

    override fun observeSessions(): Flow<List<ReadingSessionRecord>> =
        sessions.map { entries -> sortActiveSessions(entries.values) }

    override suspend fun getAllSessions(): List<ReadingSessionRecord> =
        sortActiveSessions(sessions.value.values)

    override suspend fun getAllSessionsIncludingDeleted(): List<ReadingSessionRecord> =
        sessions.value.values.sortedWith(compareBy<ReadingSessionRecord>({ it.startUtcMs }, { it.id }))

    override suspend fun upsertSession(session: ReadingSessionRecord) {
        val existing = sessions.value[session.id]
        val nextVersion = if (existing == null) {
            session.syncVersion.coerceAtLeast(1L)
        } else {
            maxOf(existing.syncVersion, session.syncVersion) + 1L
        }
        val normalized = session.copy(
            bookTitle = session.bookTitle.ifBlank { existing?.bookTitle.orEmpty() },
            elapsedMs = session.elapsedMs.coerceAtLeast(0L),
            createdAt = existing?.createdAt ?: session.createdAt,
            syncVersion = nextVersion,
        )
        sessions.value = sessions.value + (normalized.id to normalized)
    }

    override suspend fun markOpenCheckpointsInterrupted(nowUtcMs: Long): Int {
        var count = 0
        val updated = sessions.value.toMutableMap()
        for ((id, session) in sessions.value) {
            if (session.deletedAt == null && session.endReason == END_REASON_ACTIVE_CHECKPOINT) {
                updated[id] = session.copy(
                    endReason = END_REASON_INTERRUPTED,
                    updatedAt = maxOf(session.updatedAt, nowUtcMs),
                    syncVersion = session.syncVersion + 1L,
                )
                count += 1
            }
        }
        if (count > 0) {
            sessions.value = updated
        }
        return count
    }

    override fun observeCompletions(): Flow<List<ReadingCompletionRecord>> =
        completions.map { entries -> sortActiveCompletions(entries.values) }

    override suspend fun getAllCompletions(): List<ReadingCompletionRecord> =
        sortActiveCompletions(completions.value.values)

    override suspend fun getAllCompletionsIncludingDeleted(): List<ReadingCompletionRecord> =
        completions.value.values.sortedWith(compareBy<ReadingCompletionRecord>({ it.completedAt }, { it.id }))

    override suspend fun upsertCompletion(completion: ReadingCompletionRecord) {
        val existing = completions.value[completion.id]
        val nextVersion = if (existing == null) {
            completion.syncVersion.coerceAtLeast(1L)
        } else {
            maxOf(existing.syncVersion, completion.syncVersion) + 1L
        }
        val normalized = completion.copy(
            bookTitle = completion.bookTitle.ifBlank { existing?.bookTitle.orEmpty() },
            syncVersion = nextVersion,
        )
        completions.value = completions.value + (normalized.id to normalized)
    }

    override fun observeGoal(scopeId: String): Flow<ReadingGoalSettings> =
        goals.map { entries -> entries[scopeId] ?: ReadingGoalSettings(scopeId = scopeId) }

    override suspend fun getGoal(scopeId: String): ReadingGoalSettings =
        goals.value[scopeId] ?: ReadingGoalSettings(scopeId = scopeId)

    override suspend fun saveGoal(goal: ReadingGoalSettings) {
        val existing = goals.value[goal.scopeId]
        val nextVersion = if (existing == null) {
            goal.syncVersion.coerceAtLeast(1L)
        } else {
            maxOf(existing.syncVersion, goal.syncVersion) + 1L
        }
        val clamped = goal.copy(
            minutesPerDay = goal.minutesPerDay.coerceIn(0, 1440),
            syncVersion = nextVersion,
        )
        goals.value = goals.value + (clamped.scopeId to clamped)
    }

    private fun sortActiveSessions(values: Collection<ReadingSessionRecord>): List<ReadingSessionRecord> =
        values
            .filter { it.deletedAt == null }
            .sortedWith(compareByDescending<ReadingSessionRecord> { it.startUtcMs }.thenBy { it.id })

    private fun sortActiveCompletions(values: Collection<ReadingCompletionRecord>): List<ReadingCompletionRecord> =
        values
            .filter { it.deletedAt == null }
            .sortedWith(compareByDescending<ReadingCompletionRecord> { it.completedAt }.thenBy { it.id })
}
