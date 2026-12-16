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

    @Test
    fun commandChannelConflatesImeUpdatesWhilePreservingDiscreteCommands() = runBlocking {
        val channel = EpubCommandChannel()
        assertTrue(channel.enqueue("page_next"))
        assertTrue(channel.updateImeBottom(40))
        assertTrue(channel.updateImeBottom(180))
        assertTrue(channel.updateImeBottom(312))
        assertTrue(channel.enqueue("page_prev"))

        val received = listOf(channel.awaitNext(), channel.awaitNext(), channel.awaitNext())
        assertEquals(listOf("page_next", "page_prev"), received.filterNot { it?.startsWith("ime_bottom:") == true })
        assertEquals(listOf("ime_bottom:312"), received.filter { it?.startsWith("ime_bottom:") == true })

        assertTrue(channel.updateImeBottom(-20))
        assertEquals("ime_bottom:0", channel.awaitNext())

        channel.close()
        assertFalse(channel.updateImeBottom(120))
        assertNull(channel.awaitNext())
    }
}
