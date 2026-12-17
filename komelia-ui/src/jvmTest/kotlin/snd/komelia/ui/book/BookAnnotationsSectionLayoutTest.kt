package snd.komelia.ui.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_delete
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_edit_note
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_save_image
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.book_annotations_share_image
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Rule
import org.junit.Test
import snd.komelia.reader.ReaderAnnotation
import snd.komelia.reader.ReaderAnnotationStyle
import snd.komelia.ui.KomeliaTypography

class BookAnnotationsSectionLayoutTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun phoneCardActionLabelsStaySingleLineInSimplifiedChinese() {
        verifyActionLabelsForLocale(Locale.SIMPLIFIED_CHINESE)
    }

    @Test
    fun phoneCardActionLabelsStaySingleLineInEnglish() {
        verifyActionLabelsForLocale(Locale.US)
    }

    private fun verifyActionLabelsForLocale(locale: Locale) {
        val originalLocale = Locale.getDefault()
        Locale.setDefault(locale)
        try {
            var deleted = false
            val cardWidth = mutableStateOf(328.dp)
            val fontScale = mutableFloatStateOf(1f)
            val annotation = ReaderAnnotation(
                id = "ann-1",
                bookId = "book-1",
                chapterHref = "OEBPS/ch01.xhtml",
                chapterTitle = "第一章 『斯巴尔卡』",
                quoteText = "——四人的关系维持在最恶劣的情况，故事回到开头的「斯巴尔卡」开始前。",
                noteText = "123",
                color = "#facc15",
                style = ReaderAnnotationStyle.HIGHLIGHT,
                startCharacter = 10L,
                endCharacter = 40L,
                createdAt = 1L,
                updatedAt = 2L,
            )

            compose.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, fontScale.floatValue)) {
                    MaterialTheme(typography = KomeliaTypography) {
                        Box(Modifier.requiredWidth(cardWidth.value).testTag("card-container")) {
                            BookAnnotationCard(
                                annotation = annotation,
                                onOpen = {},
                                onSaveImage = {},
                                onShareImage = {},
                                onEditNote = {},
                                onDelete = { deleted = true },
                            )
                        }
                    }
                }
            }

            val labels = runBlocking {
                listOf(
                    getString(Res.string.book_annotations_save_image),
                    getString(Res.string.book_annotations_share_image),
                    getString(Res.string.book_annotations_edit_note),
                    getString(Res.string.book_annotations_delete),
                )
            }
            if (locale == Locale.SIMPLIFIED_CHINESE) {
                assertEquals("删除", labels.last())
            }

            val configurations = listOf(
                328.dp to 1f,
                328.dp to 1.3f,
                380.dp to 1f,
            )
            for ((width, scale) in configurations) {
                compose.runOnIdle {
                    cardWidth.value = width
                    fontScale.floatValue = scale
                }
                compose.waitForIdle()

                val containerBounds = compose.onNodeWithTag("card-container").getUnclippedBoundsInRoot()
                labels.forEach { label ->
                    val node = compose.onNodeWithText(label, useUnmergedTree = true)
                    val layouts = mutableListOf<TextLayoutResult>()
                    node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                    assertTrue(layouts.isNotEmpty(), "Missing TextLayoutResult for '$label' ($locale, $width, scale=$scale)")
                    val layout = layouts.first()
                    assertEquals(
                        1,
                        layout.lineCount,
                        "Expected single-line button label for '$label' ($locale, $width, scale=$scale), got ${layout.lineCount} lines",
                    )
                    assertEquals(
                        label.length,
                        layout.getLineEnd(0, visibleEnd = true),
                        "Clipped button label '$label' ($locale, $width, scale=$scale): visibleEnd=${layout.getLineEnd(0, visibleEnd = true)}/${label.length}, size=${layout.size}, multiW=${layout.multiParagraph.width}, lineR=${layout.getLineRight(0)}",
                    )
                    assertTrue(
                        layout.getLineRight(0) <= layout.size.width + 1f,
                        "Rendered line width (${layout.getLineRight(0)}) exceeds box width (${layout.size.width}) for '$label' ($locale, $width, scale=$scale)",
                    )
                    val bounds = node.getUnclippedBoundsInRoot()
                    assertTrue(
                        bounds.left >= containerBounds.left - 2.dp && bounds.right <= containerBounds.right + 2.dp,
                        "Button label '$label' ($bounds) exceeds card container ($containerBounds) at $width / scale=$scale",
                    )
                }
            }

            compose.onNodeWithText(labels.last()).performClick()
            compose.runOnIdle { assertTrue(deleted) }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
