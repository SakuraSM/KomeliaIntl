package snd.komelia.db.reader

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNull
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.jdbc.upsert
import snd.komelia.db.ExposedRepository
import snd.komelia.db.tables.ReadingCompletionTable
import snd.komelia.db.tables.ReadingGoalTable
import snd.komelia.db.tables.ReadingSessionTable
import snd.komelia.reader.END_REASON_ACTIVE_CHECKPOINT
import snd.komelia.reader.END_REASON_INTERRUPTED
import snd.komelia.reader.ReadingCompletionRecord
import snd.komelia.reader.ReadingGoalSettings
import snd.komelia.reader.ReadingSessionRecord
import snd.komelia.reader.ReadingStatsRepository

class ExposedReadingStatsRepository(
    database: Database,
) : ExposedRepository(database), ReadingStatsRepository {
    private val sessionChanges = MutableStateFlow(0L)
    private val completionChanges = MutableStateFlow(0L)
    private val goalChanges = MutableStateFlow(0L)

    override fun observeSessions(): Flow<List<ReadingSessionRecord>> =
        sessionChanges.map { getAllSessions() }

    override suspend fun getAllSessions(): List<ReadingSessionRecord> {
        return transaction {
            ReadingSessionTable.selectAll()
                .where { ReadingSessionTable.deletedAt.isNull() }
                .orderBy(
                    ReadingSessionTable.startUtcMs to SortOrder.DESC,
                    ReadingSessionTable.id to SortOrder.ASC,
                )
                .map { it.toSessionRecord() }
        }
    }

    override suspend fun getAllSessionsIncludingDeleted(): List<ReadingSessionRecord> {
        return transaction {
            ReadingSessionTable.selectAll()
                .orderBy(
                    ReadingSessionTable.startUtcMs to SortOrder.ASC,
                    ReadingSessionTable.id to SortOrder.ASC,
                )
                .map { it.toSessionRecord() }
        }
    }

    override suspend fun upsertSession(session: ReadingSessionRecord) {
        transaction {
            val existing = ReadingSessionTable.selectAll()
                .where { ReadingSessionTable.id.eq(session.id) }
                .limit(1)
                .firstOrNull()
            val resolvedTitle = session.bookTitle.ifBlank {
                existing?.get(ReadingSessionTable.bookTitle).orEmpty()
            }
            val resolvedCreatedAt = existing?.get(ReadingSessionTable.createdAt) ?: session.createdAt
            val nextVersion = if (existing == null) {
                session.syncVersion.coerceAtLeast(1L)
            } else {
                maxOf(existing[ReadingSessionTable.syncVersion], session.syncVersion) + 1L
            }

            ReadingSessionTable.upsert {
                it[id] = session.id
                it[bookId] = session.bookId
                it[bookTitle] = resolvedTitle
                it[readerKind] = session.readerKind
                it[startUtcMs] = session.startUtcMs
                it[endUtcMs] = session.endUtcMs
                it[elapsedMs] = session.elapsedMs.coerceAtLeast(0L)
                it[localDate] = session.localDate
                it[timezoneId] = session.timezoneId
                it[offsetMinutes] = session.offsetMinutes
                it[endReason] = session.endReason
                it[createdAt] = resolvedCreatedAt
                it[updatedAt] = session.updatedAt
                it[deletedAt] = session.deletedAt
                it[syncVersion] = nextVersion
            }
        }
        sessionChanges.value += 1
    }

    override suspend fun markOpenCheckpointsInterrupted(nowUtcMs: Long): Int {
        val updatedCount = transaction {
            val rows = ReadingSessionTable.selectAll()
                .where {
                    ReadingSessionTable.deletedAt.isNull() and
                        ReadingSessionTable.endReason.eq(END_REASON_ACTIVE_CHECKPOINT)
                }
                .toList()
            if (rows.isEmpty()) return@transaction 0

            for (row in rows) {
                val rowId = row[ReadingSessionTable.id]
                val nextUpdated = maxOf(row[ReadingSessionTable.updatedAt], nowUtcMs)
                ReadingSessionTable.update(where = { ReadingSessionTable.id.eq(rowId) }) {
                    it[endReason] = END_REASON_INTERRUPTED
                    it[updatedAt] = nextUpdated
                    it[syncVersion] = row[ReadingSessionTable.syncVersion] + 1L
                }
            }
            rows.size
        }
        if (updatedCount > 0) sessionChanges.value += 1
        return updatedCount
    }

    override fun observeCompletions(): Flow<List<ReadingCompletionRecord>> =
        completionChanges.map { getAllCompletions() }

    override suspend fun getAllCompletions(): List<ReadingCompletionRecord> {
        return transaction {
            ReadingCompletionTable.selectAll()
                .where { ReadingCompletionTable.deletedAt.isNull() }
                .orderBy(
                    ReadingCompletionTable.completedAt to SortOrder.DESC,
                    ReadingCompletionTable.id to SortOrder.ASC,
                )
                .map { it.toCompletionRecord() }
        }
    }

    override suspend fun getAllCompletionsIncludingDeleted(): List<ReadingCompletionRecord> {
        return transaction {
            ReadingCompletionTable.selectAll()
                .orderBy(
                    ReadingCompletionTable.completedAt to SortOrder.ASC,
                    ReadingCompletionTable.id to SortOrder.ASC,
                )
                .map { it.toCompletionRecord() }
        }
    }

    override suspend fun upsertCompletion(completion: ReadingCompletionRecord) {
        transaction {
            val existing = ReadingCompletionTable.selectAll()
                .where { ReadingCompletionTable.id.eq(completion.id) }
                .limit(1)
                .firstOrNull()
            val resolvedTitle = completion.bookTitle.ifBlank {
                existing?.get(ReadingCompletionTable.bookTitle).orEmpty()
            }
            val nextVersion = if (existing == null) {
                completion.syncVersion.coerceAtLeast(1L)
            } else {
                maxOf(existing[ReadingCompletionTable.syncVersion], completion.syncVersion) + 1L
            }

            ReadingCompletionTable.upsert {
                it[id] = completion.id
                it[bookId] = completion.bookId
                it[bookTitle] = resolvedTitle
                it[completedAt] = completion.completedAt
                it[localDate] = completion.localDate
                it[completionSource] = completion.source
                it[updatedAt] = completion.updatedAt
                it[deletedAt] = completion.deletedAt
                it[syncVersion] = nextVersion
            }
        }
        completionChanges.value += 1
    }

    override fun observeGoal(scopeId: String): Flow<ReadingGoalSettings> =
        goalChanges.map { getGoal(scopeId) }

    override suspend fun getGoal(scopeId: String): ReadingGoalSettings {
        return transaction {
            ReadingGoalTable.selectAll()
                .where { ReadingGoalTable.scopeId.eq(scopeId) }
                .limit(1)
                .firstOrNull()
                ?.toGoalSettings()
                ?: ReadingGoalSettings(scopeId = scopeId)
        }
    }

    override suspend fun saveGoal(goal: ReadingGoalSettings) {
        transaction {
            val existing = ReadingGoalTable.selectAll()
                .where { ReadingGoalTable.scopeId.eq(goal.scopeId) }
                .limit(1)
                .firstOrNull()
            val nextVersion = if (existing == null) {
                goal.syncVersion.coerceAtLeast(1L)
            } else {
                maxOf(existing[ReadingGoalTable.syncVersion], goal.syncVersion) + 1L
            }
            ReadingGoalTable.upsert {
                it[scopeId] = goal.scopeId
                it[minutesPerDay] = goal.minutesPerDay.coerceIn(0, 1440)
                it[updatedAt] = goal.updatedAt
                it[syncVersion] = nextVersion
            }
        }
        goalChanges.value += 1
    }

    private fun ResultRow.toSessionRecord(): ReadingSessionRecord {
        return ReadingSessionRecord(
            id = this[ReadingSessionTable.id],
            bookId = this[ReadingSessionTable.bookId],
            bookTitle = this[ReadingSessionTable.bookTitle],
            readerKind = this[ReadingSessionTable.readerKind],
            startUtcMs = this[ReadingSessionTable.startUtcMs],
            endUtcMs = this[ReadingSessionTable.endUtcMs],
            elapsedMs = this[ReadingSessionTable.elapsedMs],
            localDate = this[ReadingSessionTable.localDate],
            timezoneId = this[ReadingSessionTable.timezoneId],
            offsetMinutes = this[ReadingSessionTable.offsetMinutes],
            endReason = this[ReadingSessionTable.endReason],
            createdAt = this[ReadingSessionTable.createdAt],
            updatedAt = this[ReadingSessionTable.updatedAt],
            deletedAt = this[ReadingSessionTable.deletedAt],
            syncVersion = this[ReadingSessionTable.syncVersion],
        )
    }

    private fun ResultRow.toCompletionRecord(): ReadingCompletionRecord {
        return ReadingCompletionRecord(
            id = this[ReadingCompletionTable.id],
            bookId = this[ReadingCompletionTable.bookId],
            bookTitle = this[ReadingCompletionTable.bookTitle],
            completedAt = this[ReadingCompletionTable.completedAt],
            localDate = this[ReadingCompletionTable.localDate],
            source = this[ReadingCompletionTable.completionSource],
            updatedAt = this[ReadingCompletionTable.updatedAt],
            deletedAt = this[ReadingCompletionTable.deletedAt],
            syncVersion = this[ReadingCompletionTable.syncVersion],
        )
    }

    private fun ResultRow.toGoalSettings(): ReadingGoalSettings {
        return ReadingGoalSettings(
            scopeId = this[ReadingGoalTable.scopeId],
            minutesPerDay = this[ReadingGoalTable.minutesPerDay],
            updatedAt = this[ReadingGoalTable.updatedAt],
            syncVersion = this[ReadingGoalTable.syncVersion],
        )
    }
}
