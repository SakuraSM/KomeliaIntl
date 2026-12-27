package snd.komelia.ui.reader.epub

import kotlin.test.Test
import kotlin.test.assertEquals

class TtuReadingPositionTest {
    @Test
    fun restoresInsideRepeatedTextAndCountsSupplementaryCharactersOnce() {
        val nodes = sequenceOf("前文", null, "甲🚀乙甲🚀乙")
        val context = ttuBeforeText(nodes, 5)
        assertEquals("甲🚀", context)
        assertEquals(5L, ttuRestoreOffset(nodes, context, 4))
        assertEquals(8L, ttuRestoreOffset(nodes, context, 9))
        assertEquals(7L, ttuRestoreOffset(nodes, "missing", 7))
        assertEquals(null, ttuBeforeText(nodes, 0))
    }
}
