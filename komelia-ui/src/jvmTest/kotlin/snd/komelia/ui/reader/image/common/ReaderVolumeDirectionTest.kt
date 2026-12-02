package snd.komelia.ui.reader.image.common

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import snd.komelia.settings.model.PagedReadingDirection
import snd.komelia.ui.reader.image.paged.pagedReaderOnKeyEvents as handlePagedKeys
import snd.komelia.ui.reader.image.panels.pagedReaderOnKeyEvents as handlePanelKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ReaderVolumeDirectionTest {
    @Test
    fun rightToLeftKeepsRelativeVolumeKeysAndMirrorsHorizontalArrows() {
        for (panels in listOf(false, true)) {
            var offset = 0
            fun press(key: Key, volumeNavigation: Boolean = true): Boolean {
                val event = KeyEvent(key = key, type = KeyEventType.KeyUp)
                val direction = PagedReadingDirection.RIGHT_TO_LEFT
                val next: () -> Unit = { offset++ }
                val previous: () -> Unit = { offset-- }
                return if (panels) handlePanelKeys(event, direction, {}, next, previous, volumeNavigation)
                else handlePagedKeys(
                    event, direction, false, {}, {}, {}, {}, {}, {}, next, previous, volumeNavigation,
                )
            }
            assertTrue(press(Key.VolumeDown))
            assertEquals(1, offset)
            assertTrue(press(Key.VolumeUp))
            assertEquals(0, offset)
            assertTrue(press(Key.DirectionLeft))
            assertEquals(1, offset)
            assertTrue(press(Key.DirectionRight))
            assertEquals(0, offset)
            assertFalse(press(Key.VolumeDown, volumeNavigation = false))
            assertEquals(0, offset)
        }
    }
}
