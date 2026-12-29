package snd.komelia.reader

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

const val BACKUP_FORMAT = "komelia-reading-data"
const val BACKUP_SCHEMA_VERSION = 1
const val MAX_BACKUP_BYTES = 20 * 1024 * 1024
const val MAX_BACKUP_ITEMS_PER_SECTION = 50_000

private val backupJson = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
}

@Serializable
data class ReaderDataBackupEnvelope(
    @Required val format: String = BACKUP_FORMAT,
    @Required val schemaVersion: Int = BACKUP_SCHEMA_VERSION,
    val exportedAtUtcMs: Long,
    val deviceId: String = "",
    val annotations: List<ReaderAnnotation> = emptyList(),
    val bookmarks: List<ReaderBookmark> = emptyList(),
    val sessions: List<ReadingSessionRecord> = emptyList(),
    val completions: List<ReadingCompletionRecord> = emptyList(),
    val goal: ReadingGoalSettings? = null,
)

enum class BackupItemType {
    ANNOTATION,
    BOOKMARK,
    GOAL,
}

enum class BackupConflictChoice {
    KEEP_LOCAL,
    USE_IMPORTED,
    KEEP_BOTH,
}

data class BackupConflictKey(
    val type: BackupItemType,
    val id: String,
)

data class BackupConflictItem(
    val key: BackupConflictKey,
    val bookId: String,
    val bookTitle: String,
    val summary: String,
    val localSummary: String,
    val importedSummary: String,
    val isTombstoneConflict: Boolean,
    val localAnnotation: ReaderAnnotation? = null,
    val importedAnnotation: ReaderAnnotation? = null,
    val localBookmark: ReaderBookmark? = null,
    val importedBookmark: ReaderBookmark? = null,
    val localGoal: ReadingGoalSettings? = null,
    val importedGoal: ReadingGoalSettings? = null,
)

data class ReaderDataBackupPreview(
    val envelope: ReaderDataBackupEnvelope,
    val newAnnotations: List<ReaderAnnotation>,
    val unchangedAnnotations: Int,
    val newBookmarks: List<ReaderBookmark>,
    val unchangedBookmarks: Int,
    val newSessions: List<ReadingSessionRecord>,
    val unchangedSessions: Int,
    val newCompletions: List<ReadingCompletionRecord>,
    val unchangedCompletions: Int,
    val goalAutoApply: ReadingGoalSettings?,
    val conflicts: List<BackupConflictItem>,
    val overlappingSessionWarnings: Int,
) {
    val totalNewCount: Int
        get() = newAnnotations.size + newBookmarks.size + newSessions.size + newCompletions.size +
            if (goalAutoApply != null) 1 else 0
}

data class ReaderDataBackupApplyResult(
    val added: Int,
    val updated: Int,
    val keptBoth: Int,
    val keptLocal: Int,
    val goalUpdated: Boolean,
)

suspend fun exportReaderDataBackup(
    annotationRepository: ReaderAnnotationRepository,
    bookmarkRepository: ReaderBookmarkRepository,
    statsRepository: ReadingStatsRepository,
    includeAnnotations: Boolean = true,
    includeBookmarks: Boolean = true,
    includeStats: Boolean = true,
    includeDeletedTombstones: Boolean = true,
    deviceId: String = "",
    nowUtcMs: Long = Clock.System.now().toEpochMilliseconds(),
): ReaderDataBackupEnvelope {
    val annotations = if (!includeAnnotations) {
        emptyList()
    } else if (includeDeletedTombstones) {
        annotationRepository.getAllIncludingDeleted()
    } else {
        annotationRepository.getAll()
    }

    val bookmarks = if (!includeBookmarks) {
        emptyList()
    } else if (includeDeletedTombstones) {
        bookmarkRepository.getAllIncludingDeleted()
    } else {
        bookmarkRepository.getAll()
    }

    val sessions = if (!includeStats) {
        emptyList()
    } else if (includeDeletedTombstones) {
        statsRepository.getAllSessionsIncludingDeleted()
    } else {
        statsRepository.getAllSessions()
    }

    val completions = if (!includeStats) {
        emptyList()
    } else if (includeDeletedTombstones) {
        statsRepository.getAllCompletionsIncludingDeleted()
    } else {
        statsRepository.getAllCompletions()
    }

    val goal = if (includeStats) {
        statsRepository.getGoal().takeIf { it.updatedAt > 0L }
    } else {
        null
    }

    return ReaderDataBackupEnvelope(
        format = BACKUP_FORMAT,
        schemaVersion = BACKUP_SCHEMA_VERSION,
        exportedAtUtcMs = nowUtcMs,
        deviceId = deviceId,
        annotations = annotations,
        bookmarks = bookmarks,
        sessions = sessions,
        completions = completions,
        goal = goal,
    )
}

fun encodeReaderDataBackup(envelope: ReaderDataBackupEnvelope): String {
    return backupJson.encodeToString(envelope)
}

fun parseReaderDataBackup(rawJson: String): Result<ReaderDataBackupEnvelope> {
    val bytes = rawJson.encodeToByteArray()
    if (bytes.size > MAX_BACKUP_BYTES) {
        return Result.failure(IllegalArgumentException("Backup file exceeds 20 MB limit"))
    }
    val envelope = try {
        backupJson.decodeFromString<ReaderDataBackupEnvelope>(rawJson)
    } catch (e: Exception) {
        return Result.failure(IllegalArgumentException("Invalid backup JSON: ${e.message}", e))
    }

    if (envelope.format != BACKUP_FORMAT) {
        return Result.failure(IllegalArgumentException("Unsupported backup format: ${envelope.format}"))
    }
    if (envelope.schemaVersion != BACKUP_SCHEMA_VERSION) {
        return Result.failure(IllegalArgumentException("Unsupported schema version: ${envelope.schemaVersion}"))
    }

    val checks = listOf(
        envelope.annotations.size,
        envelope.bookmarks.size,
        envelope.sessions.size,
        envelope.completions.size,
    )
    if (checks.any { it > MAX_BACKUP_ITEMS_PER_SECTION }) {
        return Result.failure(IllegalArgumentException("Backup section exceeds maximum item count"))
    }

    val annIds = hashSetOf<String>()
    for (ann in envelope.annotations) {
        if (ann.id.isBlank() || ann.bookId.isBlank()) {
            return Result.failure(IllegalArgumentException("Annotation entry has blank id or bookId"))
        }
        if (!annIds.add(ann.id)) {
            return Result.failure(IllegalArgumentException("Duplicate annotation id: ${ann.id}"))
        }
    }

    val bmIds = hashSetOf<String>()
    for (bm in envelope.bookmarks) {
        if (bm.id.isBlank() || bm.bookId.isBlank()) {
            return Result.failure(IllegalArgumentException("Bookmark entry has blank id or bookId"))
        }
        if (bm.progression != null && (bm.progression.isNaN() || bm.progression !in 0.0..1.0)) {
            return Result.failure(IllegalArgumentException("Bookmark progression out of bounds: ${bm.id}"))
        }
        if (!bmIds.add(bm.id)) {
            return Result.failure(IllegalArgumentException("Duplicate bookmark id: ${bm.id}"))
        }
    }

    val sessionIds = hashSetOf<String>()
    for (session in envelope.sessions) {
        if (session.id.isBlank() || session.bookId.isBlank() || session.elapsedMs < 0L) {
            return Result.failure(IllegalArgumentException("Invalid reading session entry: ${session.id}"))
        }
        if (!sessionIds.add(session.id)) {
            return Result.failure(IllegalArgumentException("Duplicate session id: ${session.id}"))
        }
    }

    val completionIds = hashSetOf<String>()
    for (completion in envelope.completions) {
        if (completion.id.isBlank() || completion.bookId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid completion entry: ${completion.id}"))
        }
        if (!completionIds.add(completion.id)) {
            return Result.failure(IllegalArgumentException("Duplicate completion id: ${completion.id}"))
        }
    }

    val goal = envelope.goal
    if (goal != null && goal.minutesPerDay !in 0..1440) {
        return Result.failure(IllegalArgumentException("Reading goal minutesPerDay must be within 0..1440"))
    }

    return Result.success(envelope)
}

suspend fun previewReaderDataBackup(
    envelope: ReaderDataBackupEnvelope,
    annotationRepository: ReaderAnnotationRepository,
    bookmarkRepository: ReaderBookmarkRepository,
    statsRepository: ReadingStatsRepository,
): ReaderDataBackupPreview {
    val localAnnotations = annotationRepository.getAllIncludingDeleted().associateBy { it.id }
    val localBookmarks = bookmarkRepository.getAllIncludingDeleted().associateBy { it.id }
    val localSessions = statsRepository.getAllSessionsIncludingDeleted().associateBy { it.id }
    val localCompletions = statsRepository.getAllCompletionsIncludingDeleted().associateBy { it.id }
    val localGoal = statsRepository.getGoal()

    val annotationsByCreation by lazy { localAnnotations.values.groupBy { it.createdAt } }
    val newAnnotations = mutableListOf<ReaderAnnotation>()
    var unchangedAnnotations = 0
    val conflicts = mutableListOf<BackupConflictItem>()

    for (rawImported in envelope.annotations) {
        val imported = rawImported.copy(
            chapterHref = normalizeAnnotationChapterHref(rawImported.chapterHref),
            color = rawImported.color.ifBlank { DEFAULT_ANNOTATION_COLOR },
        )
        val local = localAnnotations[imported.id]
        if (local == null) {
            newAnnotations += imported
        } else if (
            annotationsContentMatch(local, imported) ||
            // KEEP_BOTH changes the id but preserves the creation time and content.
            (local.deletedAt == null && imported.deletedAt == null &&
                annotationsByCreation[imported.createdAt].orEmpty().any { annotationsContentMatch(it, imported) })
        ) {
            unchangedAnnotations += 1
        } else {
            val tombstoneConflict = (local.deletedAt != null) != (imported.deletedAt != null)
            conflicts += BackupConflictItem(
                key = BackupConflictKey(BackupItemType.ANNOTATION, imported.id),
                bookId = imported.bookId,
                bookTitle = imported.bookTitle.ifBlank { local.bookTitle.ifBlank { imported.bookId } },
                summary = imported.quoteText.take(60),
                localSummary = describeAnnotation(local),
                importedSummary = describeAnnotation(imported),
                isTombstoneConflict = tombstoneConflict,
                localAnnotation = local,
                importedAnnotation = imported,
            )
        }
    }

    val bookmarksByCreation by lazy { localBookmarks.values.groupBy { it.createdAt } }
    val newBookmarks = mutableListOf<ReaderBookmark>()
    var unchangedBookmarks = 0
    for (rawImported in envelope.bookmarks) {
        val imported = rawImported.copy(
            chapterHref = normalizeAnnotationChapterHref(rawImported.chapterHref),
        )
        val local = localBookmarks[imported.id]
        if (local == null) {
            newBookmarks += imported
        } else if (
            bookmarksContentMatch(local, imported) ||
            // KEEP_BOTH changes the id but preserves the creation time and content.
            (local.deletedAt == null && imported.deletedAt == null &&
                bookmarksByCreation[imported.createdAt].orEmpty().any { bookmarksContentMatch(it, imported) })
        ) {
            unchangedBookmarks += 1
        } else {
            val tombstoneConflict = (local.deletedAt != null) != (imported.deletedAt != null)
            conflicts += BackupConflictItem(
                key = BackupConflictKey(BackupItemType.BOOKMARK, imported.id),
                bookId = imported.bookId,
                bookTitle = imported.bookTitle.ifBlank { local.bookTitle.ifBlank { imported.bookId } },
                summary = imported.label.ifBlank { imported.chapterTitle.ifBlank { imported.chapterHref } },
                localSummary = describeBookmark(local),
                importedSummary = describeBookmark(imported),
                isTombstoneConflict = tombstoneConflict,
                localBookmark = local,
                importedBookmark = imported,
            )
        }
    }

    val newSessions = mutableListOf<ReadingSessionRecord>()
    var unchangedSessions = 0
    val localActiveIntervals = localSessions.values
        .filter { it.deletedAt == null && it.elapsedMs > 0L }
        .map { it.startUtcMs to (it.startUtcMs + it.elapsedMs) }
    var overlappingWarnings = 0

    for (session in envelope.sessions) {
        val existing = localSessions[session.id]
        if (existing == null) {
            newSessions += session
            if (session.deletedAt == null && session.elapsedMs > 0L) {
                val sEnd = session.startUtcMs + session.elapsedMs
                if (localActiveIntervals.any { (ls, le) -> session.startUtcMs < le && sEnd > ls }) {
                    overlappingWarnings += 1
                }
            }
        } else {
            unchangedSessions += 1
        }
    }

    val newCompletions = mutableListOf<ReadingCompletionRecord>()
    var unchangedCompletions = 0
    for (completion in envelope.completions) {
        if (localCompletions[completion.id] == null) {
            newCompletions += completion
        } else {
            unchangedCompletions += 1
        }
    }

    var goalAutoApply: ReadingGoalSettings? = null
    val importedGoal = envelope.goal
    if (importedGoal != null && importedGoal.minutesPerDay != localGoal.minutesPerDay) {
        if (localGoal.updatedAt == 0L) {
            goalAutoApply = importedGoal
        } else {
            conflicts += BackupConflictItem(
                key = BackupConflictKey(BackupItemType.GOAL, localGoal.scopeId),
                bookId = "",
                bookTitle = "Daily reading goal",
                summary = "${localGoal.minutesPerDay} min -> ${importedGoal.minutesPerDay} min",
                localSummary = "${localGoal.minutesPerDay} min/day",
                importedSummary = "${importedGoal.minutesPerDay} min/day",
                isTombstoneConflict = false,
                localGoal = localGoal,
                importedGoal = importedGoal,
            )
        }
    }

    return ReaderDataBackupPreview(
        envelope = envelope,
        newAnnotations = newAnnotations,
        unchangedAnnotations = unchangedAnnotations,
        newBookmarks = newBookmarks,
        unchangedBookmarks = unchangedBookmarks,
        newSessions = newSessions,
        unchangedSessions = unchangedSessions,
        newCompletions = newCompletions,
        unchangedCompletions = unchangedCompletions,
        goalAutoApply = goalAutoApply,
        conflicts = conflicts,
        overlappingSessionWarnings = overlappingWarnings,
    )
}

class StaleReaderPreviewException : IllegalStateException("Reading data changed after preview")

suspend fun applyReaderDataBackup(
    preview: ReaderDataBackupPreview,
    choices: Map<BackupConflictKey, BackupConflictChoice> = emptyMap(),
    annotationRepository: ReaderAnnotationRepository,
    bookmarkRepository: ReaderBookmarkRepository,
    statsRepository: ReadingStatsRepository,
    idGenerator: () -> String = { kotlin.uuid.Uuid.random().toString() },
): ReaderDataBackupApplyResult {
    val current = previewReaderDataBackup(preview.envelope, annotationRepository, bookmarkRepository, statsRepository)
    if (preview != current) {
        throw StaleReaderPreviewException()
    }
    var added = 0
    var updated = 0
    var keptBoth = 0
    var keptLocal = 0
    var goalUpdated = false

    for (ann in preview.newAnnotations) {
        annotationRepository.upsertRaw(ann)
        if (ann.deletedAt == null) added += 1
    }
    for (bm in preview.newBookmarks) {
        bookmarkRepository.upsertRaw(bm)
        if (bm.deletedAt == null) added += 1
    }
    for (session in preview.newSessions) {
        statsRepository.upsertSession(session)
        if (session.deletedAt == null) added += 1
    }
    for (completion in preview.newCompletions) {
        statsRepository.upsertCompletion(completion)
        if (completion.deletedAt == null) added += 1
    }

    preview.goalAutoApply?.let { autoGoal ->
        statsRepository.saveGoal(autoGoal)
        goalUpdated = true
    }

    for (conflict in preview.conflicts) {
        val choice = choices[conflict.key] ?: BackupConflictChoice.KEEP_LOCAL
        when (conflict.key.type) {
            BackupItemType.ANNOTATION -> {
                val local = conflict.localAnnotation
                val imported = conflict.importedAnnotation
                when (choice) {
                    BackupConflictChoice.KEEP_LOCAL -> keptLocal += 1
                    BackupConflictChoice.USE_IMPORTED -> if (imported != null) {
                        val nextVer = maxOf(local?.syncVersion ?: 1L, imported.syncVersion) + 1L
                        annotationRepository.upsertRaw(imported.copy(syncVersion = nextVer))
                        updated += 1
                    }
                    BackupConflictChoice.KEEP_BOTH -> if (imported != null && imported.deletedAt == null) {
                        annotationRepository.upsertRaw(imported.copy(id = idGenerator(), deletedAt = null, syncVersion = 1L))
                        keptBoth += 1
                    } else {
                        keptLocal += 1
                    }
                }
            }
            BackupItemType.BOOKMARK -> {
                val local = conflict.localBookmark
                val imported = conflict.importedBookmark
                when (choice) {
                    BackupConflictChoice.KEEP_LOCAL -> keptLocal += 1
                    BackupConflictChoice.USE_IMPORTED -> if (imported != null) {
                        val nextVer = maxOf(local?.syncVersion ?: 1L, imported.syncVersion) + 1L
                        bookmarkRepository.upsertRaw(imported.copy(syncVersion = nextVer))
                        updated += 1
                    }
                    BackupConflictChoice.KEEP_BOTH -> if (imported != null && imported.deletedAt == null) {
                        bookmarkRepository.upsertRaw(imported.copy(id = idGenerator(), deletedAt = null, syncVersion = 1L))
                        keptBoth += 1
                    } else {
                        keptLocal += 1
                    }
                }
            }
            BackupItemType.GOAL -> {
                val importedGoal = conflict.importedGoal
                if (choice == BackupConflictChoice.USE_IMPORTED && importedGoal != null) {
                    statsRepository.saveGoal(importedGoal)
                    goalUpdated = true
                } else {
                    keptLocal += 1
                }
            }
        }
    }

    return ReaderDataBackupApplyResult(
        added = added,
        updated = updated,
        keptBoth = keptBoth,
        keptLocal = keptLocal,
        goalUpdated = goalUpdated,
    )
}

private fun annotationsContentMatch(a: ReaderAnnotation, b: ReaderAnnotation): Boolean {
    return a.bookId == b.bookId &&
        normalizeAnnotationChapterHref(a.chapterHref) == normalizeAnnotationChapterHref(b.chapterHref) &&
        a.chapterTitle == b.chapterTitle &&
        a.quoteText == b.quoteText &&
        a.noteText == b.noteText &&
        a.color == b.color &&
        a.style == b.style &&
        a.startCharacter == b.startCharacter &&
        a.endCharacter == b.endCharacter &&
        a.locatorJson == b.locatorJson &&
        a.deletedAt == b.deletedAt &&
        a.createdAt == b.createdAt &&
        a.updatedAt == b.updatedAt
}

private fun bookmarksContentMatch(a: ReaderBookmark, b: ReaderBookmark): Boolean {
    return a.bookId == b.bookId &&
        normalizeAnnotationChapterHref(a.chapterHref) == normalizeAnnotationChapterHref(b.chapterHref) &&
        a.chapterTitle == b.chapterTitle &&
        a.label == b.label &&
        a.excerpt == b.excerpt &&
        a.progression == b.progression &&
        a.characterOffset == b.characterOffset &&
        a.locatorJson == b.locatorJson &&
        a.engine == b.engine &&
        a.deletedAt == b.deletedAt &&
        a.createdAt == b.createdAt &&
        a.updatedAt == b.updatedAt
}

private fun describeAnnotation(ann: ReaderAnnotation): String {
    if (ann.deletedAt != null) return "[Deleted] ${ann.quoteText.take(40)}"
    return if (ann.noteText.isNotBlank()) "${ann.quoteText.take(30)} — ${ann.noteText.take(30)}" else ann.quoteText.take(50)
}

private fun describeBookmark(bm: ReaderBookmark): String {
    if (bm.deletedAt != null) return "[Deleted] ${bm.label.ifBlank { bm.chapterTitle }}"
    return bm.label.ifBlank { bm.chapterTitle.ifBlank { bm.chapterHref } }
}
