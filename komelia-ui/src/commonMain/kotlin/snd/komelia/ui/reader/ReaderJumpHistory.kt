package snd.komelia.ui.reader

import kotlin.math.abs

/**
 * Tracks the pre-jump page number so a reader can offer a one-tap return pill
 * after non-adjacent progress jumps (e.g., slider seek or quick jump).
 */
class ReaderJumpHistory(
    private val minJumpDistancePages: Int = 2,
    private val autoDismissAfterAdjacentTurns: Int = 12,
) {
    var returnPage: Int? = null
        private set

    private var lastObservedPage: Int? = null
    private var adjacentStepsSinceJump: Int = 0

    fun recordJump(fromPage: Int, toPage: Int) {
        if (fromPage <= 0 || toPage <= 0) return
        if (abs(toPage - fromPage) < minJumpDistancePages) return
        returnPage = fromPage
        lastObservedPage = toPage
        adjacentStepsSinceJump = 0
    }

    fun onPageObserved(currentPage: Int) {
        val anchor = returnPage ?: run {
            lastObservedPage = currentPage
            return
        }
        val previous = lastObservedPage
        lastObservedPage = currentPage
        if (currentPage == anchor) {
            clear()
            return
        }
        if (previous != null && abs(currentPage - previous) == 1) {
            adjacentStepsSinceJump++
            if (adjacentStepsSinceJump >= autoDismissAfterAdjacentTurns) {
                clear()
            }
        }
    }

    fun consumeReturnPage(): Int? {
        val target = returnPage ?: return null
        clear()
        return target
    }

    fun dismiss() {
        clear()
    }

    fun reset() {
        returnPage = null
        lastObservedPage = null
        adjacentStepsSinceJump = 0
    }

    private fun clear() {
        returnPage = null
        adjacentStepsSinceJump = 0
    }
}
