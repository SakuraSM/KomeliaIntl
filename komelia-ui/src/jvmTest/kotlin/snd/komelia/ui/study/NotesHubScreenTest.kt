package snd.komelia.ui.study

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationStyle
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

class NotesHubScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun filtersSearchOpensBookAndTriggersDelete() {
        val notes = listOf(
            ReaderAnnotation(
                id = "n1",
                bookId = "book-1",
                bookTitle = "三体",
                chapterHref = "ch1.xhtml",
                chapterTitle = "第一章",
                quoteText = "给岁月以文明",
                noteText = "第一条笔记",
                color = "#facc15",
                style = ReaderAnnotationStyle.HIGHLIGHT,
                createdAt = 10L,
                updatedAt = 20L,
            ),
            ReaderAnnotation(
                id = "n2",
                bookId = "book-2",
                bookTitle = "沙丘",
                chapterHref = "ch2.xhtml",
                quoteText = "纯划线没有笔记",
                noteText = "",
                color = "#60a5fa",
                style = ReaderAnnotationStyle.UNDERLINE,
                createdAt = 15L,
                updatedAt = 15L,
            ),
        )
        var openedId: String? = null
        var deletedId: String? = null

        compose.setContent {
            CompositionLocalProvider(
                LocalPlatform provides PlatformType.MOBILE,
                LocalWindowWidth provides WindowSizeClass.COMPACT,
                LocalKomeliaLayout provides komeliaLayoutSpec(PlatformType.MOBILE, WindowSizeClass.COMPACT),
                LocalSurfaceAppearance provides SurfaceAppearance(AppSurfaceStyle.CLASSIC, AppTheme.DARK),
            ) {
                KomeliaTheme(AppTheme.DARK) {
                    var filter by remember { mutableStateOf(NotesHubFilterState()) }
                    NotesHubContent(
                        annotations = notes,
                        filter = filter,
                        resolvedTitles = mapOf("book-1" to "三体", "book-2" to "沙丘"),
                        onFilterChange = { filter = it },
                        onBack = {},
                        onOpenInBook = { openedId = it.id },
                        onUpdateAnnotation = {},
                        onDeleteAnnotation = { deletedId = it.id },
                        onCopyMarkdown = {},
                        onSaveMarkdown = { _, _ -> },
                    )
                }
            }
        }

        compose.onNodeWithText("给岁月以文明").assertIsDisplayed()
        compose.onNodeWithText("纯划线没有笔记").assertIsDisplayed()

        // Expand secondary filters (color/style) and filter by blue color -> hides n1
        compose.onNodeWithTag("notes-hub-more-filters").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("notes-hub-extra-filters").assertIsDisplayed()
        compose.onNodeWithContentDescription("#60a5fa").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("notes-hub-card-n1").assertDoesNotExist()
        compose.onNodeWithTag("notes-hub-card-n2").assertIsDisplayed()
        compose.onNodeWithContentDescription("#60a5fa").performClick()
        compose.onNodeWithTag("notes-hub-more-filters").performClick()
        compose.waitForIdle()

        // Toggle "With notes" filter -> hides n2
        compose.onNodeWithTag("notes-hub-notes-only").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("给岁月以文明").assertIsDisplayed()
        compose.onNodeWithTag("notes-hub-card-n2").assertDoesNotExist()

        // Toggle off, then search
        compose.onNodeWithTag("notes-hub-notes-only").performClick()
        compose.onNodeWithTag("notes-hub-search").performTextInput("沙丘")
        compose.waitForIdle()
        compose.onNodeWithTag("notes-hub-card-n1").assertDoesNotExist()
        compose.onNodeWithText("纯划线没有笔记").assertIsDisplayed()

        compose.onNodeWithTag("notes-hub-card-n2").performClick()
        assertEquals("n2", openedId)
        assertEquals(null, deletedId)
    }
}
