package snd.komelia.ui.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReaderJumpHistoryTest {

    @Test
    fun ignoresAdjacentSinglePageTurns() {
        val history = ReaderJumpHistory()
        history.recordJump(fromPage = 10, toPage = 11)
        assertNull(history.returnPage)
    }

    @Test
    fun recordsNonAdjacentJumpAndRestoresOriginalPageOnce() {
        val history = ReaderJumpHistory()
        history.recordJump(fromPage = 12, toPage = 48)
        assertEquals(12, history.returnPage)

        assertEquals(12, history.consumeReturnPage())
        assertNull(history.returnPage)
        assertNull(history.consumeReturnPage())
    }

    @Test
    fun autoDismissesAfterSustainedSequentialReadingOrReachingAnchor() {
        val history = ReaderJumpHistory(autoDismissAfterAdjacentTurns = 3)
        history.recordJump(fromPage = 5, toPage = 40)
        assertEquals(5, history.returnPage)

        history.onPageObserved(41)
        history.onPageObserved(42)
        assertEquals(5, history.returnPage)

        history.onPageObserved(43)
        assertNull(history.returnPage)

        history.recordJump(fromPage = 20, toPage = 50)
        history.onPageObserved(20)
        assertNull(history.returnPage)
    }

    @Test
    fun dismissAndResetClearPendingReturnTarget() {
        val history = ReaderJumpHistory()
        history.recordJump(fromPage = 8, toPage = 30)
        history.dismiss()
        assertNull(history.returnPage)

        history.recordJump(fromPage = 8, toPage = 30)
        history.reset()
        assertNull(history.returnPage)
    }
}
