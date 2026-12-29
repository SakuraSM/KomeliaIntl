package snd.komelia.reader

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderDataBackupTest {
    @Test
    fun aStalePreviewCannotOverwriteANewerNote() = runTest {
        val notes = InMemoryReaderAnnotationRepository()
        val bookmarks = InMemoryReaderBookmarkRepository()
        val stats = InMemoryReadingStatsRepository()
        val note = ReaderAnnotation("id", "book", "a.xhtml", quoteText = "one", createdAt = 1, updatedAt = 1)
        val backup = ReaderDataBackupEnvelope(exportedAtUtcMs = 2, annotations = listOf(note))
        val preview = previewReaderDataBackup(backup, notes, bookmarks, stats)
        notes.upsert(note.copy(noteText = "new", updatedAt = 3))
        val result = runCatching { applyReaderDataBackup(preview, emptyMap(), notes, bookmarks, stats) }
        assertTrue(result.isFailure)
        assertEquals("new", notes.getAll().single().noteText)
    }


    @Test
    fun parseRejectsInvalidFormatSchemaGoalAndDuplicates() {
        assertTrue(parseReaderDataBackup("""{"exportedAtUtcMs":1,"schemaVersion":1}""").isFailure)
        assertTrue(parseReaderDataBackup("""{"exportedAtUtcMs":1,"format":"komelia-reading-data"}""").isFailure)
        assertTrue(parseReaderDataBackup("{not json").isFailure)

        val badFormat = encodeReaderDataBackup(
            ReaderDataBackupEnvelope(format = "other", exportedAtUtcMs = 100L)
        )
        assertTrue(parseReaderDataBackup(badFormat).isFailure)

        val futureSchema = encodeReaderDataBackup(
            ReaderDataBackupEnvelope(schemaVersion = 99, exportedAtUtcMs = 100L)
        )
        assertTrue(parseReaderDataBackup(futureSchema).isFailure)

        val badGoal = encodeReaderDataBackup(
            ReaderDataBackupEnvelope(
                exportedAtUtcMs = 100L,
                goal = ReadingGoalSettings(minutesPerDay = 2000),
            )
        )
        assertTrue(parseReaderDataBackup(badGoal).isFailure)

        val duplicateId = encodeReaderDataBackup(
            ReaderDataBackupEnvelope(
                exportedAtUtcMs = 100L,
                annotations = listOf(
                    ReaderAnnotation("a1", "b1", "ch1.xhtml", quoteText = "one", createdAt = 1L, updatedAt = 1L),
                    ReaderAnnotation("a1", "b1", "ch1.xhtml", quoteText = "two", createdAt = 2L, updatedAt = 2L),
                ),
            )
        )
        assertTrue(parseReaderDataBackup(duplicateId).isFailure)
    }

    @Test
    fun conflictHandlingPreventsSilentOverwriteAndTombstoneResurrectionAndDoubleImportIsIdempotent() = runTest {
        val localNote = ReaderAnnotation(
            id = "ann-conflict",
            bookId = "book-1",
            bookTitle = "三体",
            chapterHref = "ch1.xhtml",
            quoteText = "给岁月以文明",
            noteText = "本地笔记",
            createdAt = 100L,
            updatedAt = 200L,
        )
        val localDeletedNote = ReaderAnnotation(
            id = "ann-deleted",
            bookId = "book-1",
            chapterHref = "ch1.xhtml",
            quoteText = "已删除的句子",
            createdAt = 100L,
            updatedAt = 500L,
            deletedAt = 500L,
        )
        val annRepo = InMemoryReaderAnnotationRepository(listOf(localNote, localDeletedNote))
        val bmRepo = InMemoryReaderBookmarkRepository()
        val statsRepo = InMemoryReadingStatsRepository(
            initialGoals = listOf(ReadingGoalSettings(minutesPerDay = 30, updatedAt = 300L))
        )

        val importedNoteConflict = localNote.copy(noteText = "旧设备笔记", updatedAt = 250L)
        val importedResurrectAttempt = localDeletedNote.copy(deletedAt = null, updatedAt = 150L)
        val importedNewNote = ReaderAnnotation(
            id = "ann-new",
            bookId = "book-2",
            bookTitle = "流浪地球",
            chapterHref = "ch2.xhtml",
            quoteText = "希望是像钻石一样珍贵的东西",
            createdAt = 300L,
            updatedAt = 300L,
        )
        val importedNewBookmark = ReaderBookmark(
            id = "bm-1",
            bookId = "book-2",
            bookTitle = "流浪地球",
            chapterHref = "ch2.xhtml",
            label = "第2章",
            progression = 0.25,
            createdAt = 310L,
            updatedAt = 310L,
        )
        val importedSession = ReadingSessionRecord(
            id = "sess-1",
            bookId = "book-2",
            startUtcMs = 1000L,
            endUtcMs = 61000L,
            elapsedMs = 60000L,
            localDate = "2026-12-18",
            createdAt = 1000L,
            updatedAt = 61000L,
        )

        val envelope = ReaderDataBackupEnvelope(
            exportedAtUtcMs = 999L,
            deviceId = "other-device",
            annotations = listOf(importedNoteConflict, importedResurrectAttempt, importedNewNote),
            bookmarks = listOf(importedNewBookmark),
            sessions = listOf(importedSession),
            goal = ReadingGoalSettings(minutesPerDay = 45, updatedAt = 400L),
        )

        val parsed = parseReaderDataBackup(encodeReaderDataBackup(envelope)).getOrThrow()
        val preview = previewReaderDataBackup(parsed, annRepo, bmRepo, statsRepo)

        assertEquals(listOf("ann-new"), preview.newAnnotations.map { it.id })
        assertEquals(listOf("bm-1"), preview.newBookmarks.map { it.id })
        assertEquals(listOf("sess-1"), preview.newSessions.map { it.id })
        assertEquals(3, preview.conflicts.size)
        val resurrectConflict = preview.conflicts.first { it.key.id == "ann-deleted" }
        assertTrue(resurrectConflict.isTombstoneConflict)

        var copySeq = 0
        val apply1 = applyReaderDataBackup(
            preview = preview,
            choices = mapOf(
                BackupConflictKey(BackupItemType.ANNOTATION, "ann-conflict") to BackupConflictChoice.KEEP_BOTH,
                BackupConflictKey(BackupItemType.ANNOTATION, "ann-deleted") to BackupConflictChoice.KEEP_LOCAL,
                BackupConflictKey(BackupItemType.GOAL, DEFAULT_GOAL_SCOPE) to BackupConflictChoice.USE_IMPORTED,
            ),
            annotationRepository = annRepo,
            bookmarkRepository = bmRepo,
            statsRepository = statsRepo,
            idGenerator = { "copy-${++copySeq}" },
        )

        assertEquals(3, apply1.added)
        assertEquals(1, apply1.keptBoth)
        assertEquals(1, apply1.keptLocal)
        assertTrue(apply1.goalUpdated)

        // Verify tombstone stayed deleted, KEEP_BOTH preserved local and created copy-1, goal updated
        val activeAnnotations = annRepo.getAll()
        assertEquals(setOf("ann-conflict", "copy-1", "ann-new"), activeAnnotations.map { it.id }.toSet())
        assertEquals("本地笔记", activeAnnotations.first { it.id == "ann-conflict" }.noteText)
        assertEquals("旧设备笔记", activeAnnotations.first { it.id == "copy-1" }.noteText)
        assertEquals(45, statsRepo.getGoal().minutesPerDay)

        // Re-import the original archive, including the conflict resolved with KEEP_BOTH.
        val repeated = previewReaderDataBackup(parsed, annRepo, bmRepo, statsRepo)
        assertEquals(listOf("ann-deleted"), repeated.conflicts.map { it.key.id })
        assertEquals(0, repeated.totalNewCount)

        // Second import of identical clean state (using exported clean archive) must be strictly idempotent
        val cleanExport = exportReaderDataBackup(annRepo, bmRepo, statsRepo, deviceId = "self")
        val secondPreview = previewReaderDataBackup(cleanExport, annRepo, bmRepo, statsRepo)
        assertEquals(0, secondPreview.totalNewCount)
        assertTrue(secondPreview.conflicts.isEmpty())
        val apply2 = applyReaderDataBackup(
            preview = secondPreview,
            annotationRepository = annRepo,
            bookmarkRepository = bmRepo,
            statsRepository = statsRepo,
        )
        assertEquals(0, apply2.added)
        assertEquals(0, apply2.updated)
        assertEquals(0, apply2.keptBoth)
        assertFalse(apply2.goalUpdated)
    }

    @Test
    fun exportOmitsUncustomizedDefaultGoalAndDoesNotConflictWithCustomizedTarget() = runTest {
        val emptyAnn = InMemoryReaderAnnotationRepository()
        val emptyBm = InMemoryReaderBookmarkRepository()
        val freshStats = InMemoryReadingStatsRepository()
        val exported = exportReaderDataBackup(emptyAnn, emptyBm, freshStats)
        assertEquals(null, exported.goal)

        val targetStats = InMemoryReadingStatsRepository(
            initialGoals = listOf(ReadingGoalSettings(minutesPerDay = 60, updatedAt = 10L))
        )
        val preview = previewReaderDataBackup(exported, emptyAnn, emptyBm, targetStats)
        assertTrue(preview.conflicts.isEmpty())
        assertEquals(null, preview.goalAutoApply)
    }

    @Test
    fun multiBookMarkdownAndObsidianFrontmatterFormatEscapesSafely() {
        val annotations = listOf(
            ReaderAnnotation(
                id = "a1",
                bookId = "b1",
                bookTitle = "三体",
                bookAuthor = "刘慈欣",
                chapterHref = "ch1.xhtml",
                chapterTitle = "第一章",
                quoteText = "不要回答",
                noteText = "经典警告",
                createdAt = 10L,
                updatedAt = 20L,
            ),
            ReaderAnnotation(
                id = "a2",
                bookId = "b1",
                chapterHref = "ch1.xhtml",
                quoteText = "已删除",
                createdAt = 11L,
                updatedAt = 30L,
                deletedAt = 30L,
            ),
            ReaderAnnotation(
                id = "a3",
                bookId = "b2",
                chapterHref = "ch2.xhtml",
                chapterTitle = "Ch 2",
                quoteText = "Fear is the mind-killer",
                createdAt = 15L,
                updatedAt = 50L,
            ),
        )
        val md = formatMultiBookAnnotationsAsMarkdown(
            annotations = annotations,
            bookTitles = mapOf("b2" to "Dune"),
            bookAuthors = mapOf("b2" to "Frank Herbert"),
            obsidianFrontmatter = true,
            exportedDate = "2026-12-18",
        )
        assertTrue(md.startsWith("---\ntitle: \"Komelia Reading Notes\"\nexported: \"2026-12-18\"\nbooks: 2\ncount: 2\n"))
        assertTrue(md.contains("## Dune"))
        assertTrue(md.contains("Author: Frank Herbert"))
        assertTrue(md.contains("## 三体"))
        assertTrue(md.contains("- Note: 经典警告"))
        assertFalse(md.contains("已删除"))
    }
}
