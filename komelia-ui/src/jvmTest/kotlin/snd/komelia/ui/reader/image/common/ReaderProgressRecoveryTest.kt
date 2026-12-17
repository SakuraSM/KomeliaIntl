package snd.komelia.ui.reader.image.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.up
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.error_retry
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Rule
import org.junit.Test
import snd.komelia.image.ReaderImage
import snd.komelia.image.ReaderImageResult
import snd.komelia.ui.reader.image.PageMetadata
import snd.komga.client.book.KomgaBookId
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReaderProgressRecoveryTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun spreadShowsPageCountAndReleasesInteractionOnPointerUpOrRemoval() {
        val pages = (1..7).map { PageMetadata(KomgaBookId("synthetic"), it, null) }
        var interactionActive = false
        var showSlider by mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(340.dp, 440.dp)) {
                    if (showSlider) PageSpreadProgressSlider(
                        pages.chunked(2), 0, {}, true, LayoutDirection.Ltr,
                        onProgressInteractionChange = { interactionActive = it },
                    )
                }
            }
        }
        compose.onNodeWithText("7").assertIsDisplayed()
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        slider.performTouchInput {
            down(center)
            moveTo(Offset(center.x + 31f, center.y))
        }
        compose.waitUntil { interactionActive }
        compose.mainClock.advanceTimeBy(5_000)
        compose.runOnIdle { assertEquals(true, interactionActive) }
        slider.performTouchInput { up() }
        compose.waitUntil { !interactionActive }
        slider.performTouchInput {
            down(center)
            moveTo(Offset(center.x - 30f, center.y))
        }
        compose.waitUntil { interactionActive }
        compose.runOnIdle { showSlider = false }
        compose.waitUntil { !interactionActive }
    }

    @Test
    fun cancellingPreviewRestoresTheReadingPageAndOnlyReleaseCommits() {
        val pages = (1..7).map { PageMetadata(KomgaBookId("preview"), it, null) }
        val commits = mutableListOf<Int>()
        var direction by mutableStateOf(LayoutDirection.Ltr)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(340.dp, 440.dp)) {
                    ProgressSlider(pages, 0, { commits.add(it) }, true, direction)
                }
            }
        }
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        slider.performTouchInput {
            down(center)
            moveTo(Offset(center.x + 24f, center.y))
        }
        // The Skiko test dispatcher does not deliver touch cancel. Replacing the
        // pointer input handler interrupts an active gesture in the same composition.
        compose.runOnIdle { direction = LayoutDirection.Rtl }
        compose.waitForIdle()
        slider.performTouchInput { up() }
        compose.runOnIdle { assertEquals(emptyList(), commits) }
        compose.onNodeWithText("1").assertIsDisplayed()
        slider.performTouchInput {
            down(center)
            moveTo(Offset(center.x + 24f, center.y))
            up()
        }
        compose.runOnIdle { check(commits.single() in 1..6) }
        slider.performSemanticsAction(SemanticsActions.SetProgress) { change -> change(0f) }
        compose.runOnIdle {
            assertEquals(2, commits.size)
            assertEquals(0, commits.last())
        }
    }

    @Test
    fun resizingSliderRecomputesTrackGeometryForSubsequentGestures() {
        val pages = (1..7).map { PageMetadata(KomgaBookId("resize"), it, null) }
        val commits = mutableListOf<Int>()
        var width by mutableStateOf(600.dp)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.size(width, 440.dp), contentAlignment = Alignment.BottomCenter) {
                        ProgressSlider(pages, 0, { commits.add(it) }, true, LayoutDirection.Ltr)
                    }
                }
            }
        }
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        var initialWidth = 0
        slider.performTouchInput {
            initialWidth = this.width
            down(center)
            up()
        }
        compose.runOnIdle { assertEquals(listOf(3), commits) }

        compose.runOnIdle { width = 360.dp }
        compose.waitForIdle()
        var shrunkWidth = 0
        slider.performTouchInput {
            shrunkWidth = this.width
            down(center)
            moveTo(Offset(right - 1f, center.y))
            up()
        }
        compose.runOnIdle {
            assertTrue(shrunkWidth < initialWidth)
            assertEquals(listOf(3, 6), commits)
        }

        compose.runOnIdle { width = 840.dp }
        compose.waitForIdle()
        var enlargedWidth = 0
        slider.performTouchInput {
            enlargedWidth = this.width
            down(center)
            up()
        }
        compose.runOnIdle {
            assertTrue(enlargedWidth > initialWidth)
            assertEquals(listOf(3, 6, 3), commits)
        }

        slider.performTouchInput {
            down(Offset(this.width * 0.92f, center.y))
            up()
        }
        compose.runOnIdle { assertEquals(listOf(3, 6, 3, 6), commits) }
    }

    @Test
    fun previewUpdatesAfterReadingPageChangesWhileSliderRemainsVisible() {
        val pages = (1..7).map { PageMetadata(KomgaBookId("sync"), it, null) }
        val commits = mutableListOf<Int>()
        var currentPage by mutableStateOf(0)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.size(600.dp, 440.dp), contentAlignment = Alignment.BottomCenter) {
                        ProgressSlider(
                            pages = pages,
                            currentPageIndex = currentPage,
                            onPageNumberChange = {
                                currentPage = it
                                commits.add(it)
                            },
                            show = true,
                            layoutDirection = LayoutDirection.Ltr,
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("1").assertIsDisplayed()
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        slider.performTouchInput {
            down(center)
            up()
        }
        compose.runOnIdle {
            assertEquals(3, currentPage)
            assertEquals(listOf(3), commits)
        }
        compose.onNodeWithText("4").assertIsDisplayed()

        slider.performTouchInput {
            down(center)
            moveTo(Offset(1f, center.y))
        }
        compose.onNodeWithText("1").assertIsDisplayed()
        compose.onNodeWithText("4").assertDoesNotExist()
        slider.performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(0, currentPage)
            assertEquals(listOf(3, 0), commits)
        }

        compose.runOnIdle { currentPage = 5 }
        compose.waitForIdle()
        compose.onNodeWithText("6").assertIsDisplayed()

        slider.performTouchInput { down(center) }
        compose.onNodeWithText("4").assertIsDisplayed()
        slider.performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(3, currentPage)
            assertEquals(listOf(3, 0, 3), commits)
        }
    }

    @Test
    fun renderErrorAfterImageLoadsOffersThePageRetryAction() {
        val errors = MutableStateFlow<Throwable?>(null)
        val painter = MutableStateFlow<Painter?>(null)
        val image = Proxy.newProxyInstance(ReaderImage::class.java.classLoader, arrayOf(ReaderImage::class.java)) { proxy, method, args ->
            when (method.name) {
                "equals" -> proxy === args[0]
                "hashCode" -> System.identityHashCode(proxy)
                "getError" -> errors
                "getPainter" -> painter
                "getDisplaySize" -> MutableStateFlow(null)
                else -> error("Unexpected image method ${method.name}")
            }
        } as ReaderImage
        var retries = 0
        compose.setContent { MaterialTheme { ReaderImageContent(ReaderImageResult.Success(image)) { retries++ } } }
        compose.runOnIdle { errors.value = IOException("synthetic render failure") }
        val retry = runBlocking { getString(Res.string.error_retry) }
        compose.onNodeWithText(retry).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }
}
