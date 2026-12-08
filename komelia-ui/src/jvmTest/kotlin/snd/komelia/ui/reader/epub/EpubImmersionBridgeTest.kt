package snd.komelia.ui.reader.epub

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EpubImmersionBridgeTest {

    @Test
    fun commandChannelDeliversCommandsInFifoOrderAndReturnsNullWhenClosed() = runBlocking {
        val channel = EpubCommandChannel()
        assertTrue(channel.enqueue("page_next"))
        assertTrue(channel.enqueue("page_prev"))

        assertEquals("page_next", channel.awaitNext())
        assertEquals("page_prev", channel.awaitNext())

        channel.close()
        assertFalse(channel.enqueue("page_next"))
        assertNull(channel.awaitNext())
    }

    @Test
    fun brightnessClampEnforcesSafeBoundsAndNullPassThrough() {
        assertNull(clampBrightness(null))
        assertEquals(0.02f, clampBrightness(-0.4f))
        assertEquals(0.02f, clampBrightness(0f))
        assertEquals(0.45f, clampBrightness(0.45f))
        assertEquals(1.0f, clampBrightness(1.75f))
    }
}
