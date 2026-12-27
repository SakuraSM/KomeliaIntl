package snd.komelia.db.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import snd.komelia.reader.END_REASON_ACTIVE_CHECKPOINT
import snd.komelia.reader.END_REASON_INTERRUPTED
import snd.komelia.reader.ReadingCompletionRecord
import snd.komelia.reader.ReadingGoalSettings
import snd.komelia.reader.ReadingSessionRecord
import snd.komelia.reader.ReadingStatsRepository

internal const val readingSessionsKey = "readingSessions"
internal const val readingCompletionsKey = "readingCompletions"
internal const val readingGoalsKey = "readingGoals"

class LocalStorageReadingStatsRepository : ReadingStatsRepository {
    private val sessionChanges = MutableStateFlow(0L)
    private val completionChanges = MutableStateFlow(0L)
    private val goalChanges = MutableStateFlow(0L)

    private val sessionSerializer = MapSerializer(String.serializer(), ReadingSessionRecord.serializer())
    private val completionSerializer = MapSerializer(String.serializer(), ReadingCompletionRecord.serializer())
    private val goalSerializer = MapSerializer(String.serializer(), ReadingGoalSettings.serializer())

    init {
        registerCrossTabStorageListener(sessionChanges)
        registerCrossTabStorageListener(completionChanges)
        registerCrossTabStorageListener(goalChanges)
    }

    override fun observeSessions(): Flow<List<ReadingSessionRecord>> =
        sessionChanges.map { getAllSessions() }

    override suspend fun getAllSessions(): List<ReadingSessionRecord> =
        readSessions().values
            .filter { it.deletedAt == null }
            .sortedWith(compareByDescending<ReadingSessionRecord> { it.startUtcMs }.thenBy { it.id })

    override suspend fun getAllSessionsIncludingDeleted(): List<ReadingSessionRecord> =
        readSessions().values
            .sortedWith(compareBy<ReadingSessionRecord>({ it.startUtcMs }, { it.id }))

    override suspend fun upsertSession(session: ReadingSessionRecord) {
        val current = readSessions().toMutableMap()
        val existing = current[session.id]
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
        current[normalized.id] = normalized
        writeStorageMap(readingSessionsKey, current, sessionSerializer)
        sessionChanges.value += 1
    }

    override suspend fun markOpenCheckpointsInterrupted(nowUtcMs: Long): Int {
        val current = readSessions().toMutableMap()
        var count = 0
        for ((id, session) in current.toList()) {
            if (session.deletedAt == null && session.endReason == END_REASON_ACTIVE_CHECKPOINT) {
                current[id] = session.copy(
                    endReason = END_REASON_INTERRUPTED,
                    updatedAt = maxOf(session.updatedAt, nowUtcMs),
                    syncVersion = session.syncVersion + 1L,
                )
                count += 1
            }
        }
        if (count > 0) {
            writeStorageMap(readingSessionsKey, current, sessionSerializer)
            sessionChanges.value += 1
        }
        return count
    }

    override fun observeCompletions(): Flow<List<ReadingCompletionRecord>> =
        completionChanges.map { getAllCompletions() }

    override suspend fun getAllCompletions(): List<ReadingCompletionRecord> =
        readCompletions().values
            .filter { it.deletedAt == null }
            .sortedWith(compareByDescending<ReadingCompletionRecord> { it.completedAt }.thenBy { it.id })

    override suspend fun getAllCompletionsIncludingDeleted(): List<ReadingCompletionRecord> =
        readCompletions().values
            .sortedWith(compareBy<ReadingCompletionRecord>({ it.completedAt }, { it.id }))

    override suspend fun upsertCompletion(completion: ReadingCompletionRecord) {
        val current = readCompletions().toMutableMap()
        val existing = current[completion.id]
        val nextVersion = if (existing == null) {
            completion.syncVersion.coerceAtLeast(1L)
        } else {
            maxOf(existing.syncVersion, completion.syncVersion) + 1L
        }
        val normalized = completion.copy(
            bookTitle = completion.bookTitle.ifBlank { existing?.bookTitle.orEmpty() },
            syncVersion = nextVersion,
        )
        current[normalized.id] = normalized
        writeStorageMap(readingCompletionsKey, current, completionSerializer)
        completionChanges.value += 1
    }

    override fun observeGoal(scopeId: String): Flow<ReadingGoalSettings> =
        goalChanges.map { getGoal(scopeId) }

    override suspend fun getGoal(scopeId: String): ReadingGoalSettings =
        readGoals()[scopeId] ?: ReadingGoalSettings(scopeId = scopeId)

    override suspend fun saveGoal(goal: ReadingGoalSettings) {
        val current = readGoals().toMutableMap()
        val existing = current[goal.scopeId]
        val nextVersion = if (existing == null) {
            goal.syncVersion.coerceAtLeast(1L)
        } else {
            maxOf(existing.syncVersion, goal.syncVersion) + 1L
        }
        val clamped = goal.copy(
            minutesPerDay = goal.minutesPerDay.coerceIn(0, 1440),
            syncVersion = nextVersion,
        )
        current[clamped.scopeId] = clamped
        writeStorageMap(readingGoalsKey, current, goalSerializer)
        goalChanges.value += 1
    }

    private fun readSessions(): Map<String, ReadingSessionRecord> =
        readStorageMapWithRecovery(readingSessionsKey)

    private fun readCompletions(): Map<String, ReadingCompletionRecord> =
        readStorageMapWithRecovery(readingCompletionsKey)

    private fun readGoals(): Map<String, ReadingGoalSettings> =
        readStorageMapWithRecovery(readingGoalsKey)
}
