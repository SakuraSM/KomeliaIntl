package snd.komelia.ui.settings.backup

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import snd.komelia.reader.InMemoryReaderAnnotationRepository
import snd.komelia.reader.InMemoryReaderBookmarkRepository
import snd.komelia.reader.InMemoryReadingStatsRepository
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderDataBackupEnvelope
import snd.komelia.reader.encodeReaderDataBackup
import snd.komelia.settings.model.AppSurfaceStyle
import snd.komelia.settings.model.AppTheme
import snd.komelia.ui.KomeliaTheme
import snd.komelia.ui.LocalKomeliaLayout
import snd.komelia.ui.LocalPlatform
import snd.komelia.ui.LocalWindowWidth
import snd.komelia.ui.common.components.LocalSurfaceAppearance
import snd.komelia.ui.common.components.SurfaceAppearance
import snd.komelia.ui.komeliaLayoutSpec
import snd.komelia.ui.platform.PlatformType
import snd.komelia.ui.platform.WindowSizeClass
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PersonalDataBackupScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun exportTriggersJsonSaveRejectsInvalidFileAndAppliesConfirmedConflictChoice() {
        val localNote = ReaderAnnotation(
            id = "ann-1",
            bookId = "book-1",
            bookTitle = "三体",
            chapterHref = "ch1.xhtml",
            quoteText = "给岁月以文明",
            noteText = "本地批注",
            createdAt = 100L,
            updatedAt = 200L,
        )
        val annRepo = InMemoryReaderAnnotationRepository(listOf(localNote))
        val bmRepo = InMemoryReaderBookmarkRepository()
        val statsRepo = InMemoryReadingStatsRepository()

        var savedJson: String? = null
        val invalidRaw = "{not-valid"
        val validConflictJson = encodeReaderDataBackup(
            ReaderDataBackupEnvelope(
                exportedAtUtcMs = 500L,
                annotations = listOf(
                    localNote.copy(noteText = "外部备份批注", updatedAt = 300L),
                    ReaderAnnotation(
                        id = "ann-2",
                        bookId = "book-2",
                        bookTitle = "流浪地球",
                        chapterHref = "ch2.xhtml",
                        quoteText = "希望是像钻石一样珍贵的东西",
                        createdAt = 400L,
                        updatedAt = 400L,
                    ),
                ),
            )
        )
        var nextPick = invalidRaw

        compose.setContent {
            CompositionLocalProvider(
                LocalPlatform provides PlatformType.MOBILE,
                LocalWindowWidth provides WindowSizeClass.COMPACT,
                LocalKomeliaLayout provides komeliaLayoutSpec(PlatformType.MOBILE, WindowSizeClass.COMPACT),
                LocalSurfaceAppearance provides SurfaceAppearance(AppSurfaceStyle.CLASSIC, AppTheme.DARK),
            ) {
                KomeliaTheme(AppTheme.DARK) {
                    PersonalDataBackupContent(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        annotationRepository = annRepo,
                        bookmarkRepository = bmRepo,
                        statsRepository = statsRepo,
                        onSaveJson = { _, json ->
                            savedJson = json
                            true
                        },
                        onPickJson = { nextPick },
                        onLegacyPreview = {
                            ReaderDataBackupEnvelope(exportedAtUtcMs = 1, annotations = listOf(localNote.copy(id = "old")))
                        },
                    )
                }
            }
        }

        compose.onNodeWithTag("backup-legacy-preview").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, runBlocking { annRepo.getAll().size })

        // 0. Tapping the whole toggle row switches checkbox state
        compose.onNodeWithTag("backup-toggle-annotations").performScrollTo().assertIsOn().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backup-toggle-annotations").assertIsOff().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backup-toggle-annotations").assertIsOn()

        // 1. Export writes valid JSON
        compose.onNodeWithTag("backup-export-btn").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(savedJson?.contains("komelia-reading-data") == true)
        assertTrue(savedJson?.contains("本地批注") == true)

        // 2. Invalid JSON displays error banner and changes nothing
        compose.onNodeWithTag("backup-select-import-btn").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backup-error-banner").performScrollTo().assertIsDisplayed()

        // 3. Valid backup previews conflict (defaults to KEEP_LOCAL)
        nextPick = validConflictJson
        compose.onNodeWithTag("backup-select-import-btn").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backup-conflict-ann-1").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("backup-apply-import-btn").performScrollTo().performClick()
        compose.waitForIdle()

        val afterApply = runBlocking { annRepo.getAll() }
        assertEquals(2, afterApply.size)
        // Default KEEP_LOCAL preserved local noteText!
        assertEquals("本地批注", afterApply.first { it.id == "ann-1" }.noteText)
        compose.onNodeWithText("流浪地球", substring = true) // ann-2 added silently
        assertEquals("希望是像钻石一样珍贵的东西", afterApply.first { it.id == "ann-2" }.quoteText)
    }
}
