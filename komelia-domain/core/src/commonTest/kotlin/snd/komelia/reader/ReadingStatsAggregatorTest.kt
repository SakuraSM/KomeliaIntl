package snd.komelia.reader

import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReadingStatsAggregatorTest {

    @Test
    fun crossMidnightSessionsSplitAccuratelyAcrossTimezones() {
        // 2026-12-17 23:50:00 +08:00 running for 25 minutes -> 10m on Dec 17, 15m on Dec 18
        val plus8 = FixedOffsetTimeZone(UtcOffset(minutes = 480))
        val startPlus8 = LocalDate(2026, 12, 17).atTime(23, 50).toInstant(plus8).toEpochMilliseconds()
        val sessionPlus8 = ReadingSessionRecord(
            id = "s-plus8",
            bookId = "book-1",
            bookTitle = "三体",
            startUtcMs = startPlus8,
            endUtcMs = startPlus8 + 25 * 60_000L,
            elapsedMs = 25 * 60_000L,
            localDate = "2026-12-17",
            timezoneId = "Asia/Shanghai",
            offsetMinutes = 480,
            createdAt = startPlus8,
            updatedAt = startPlus8 + 25 * 60_000L,
        )
        val slicesPlus8 = splitSessionByLocalDate(sessionPlus8)
        assertEquals(
            listOf(
                LocalDate(2026, 12, 17) to 10 * 60_000L,
                LocalDate(2026, 12, 18) to 15 * 60_000L,
            ),
            slicesPlus8,
        )

        // 2026-12-17 23:40:00 -05:00 running for 40 minutes -> 20m on Dec 17, 20m on Dec 18
        val minus5 = FixedOffsetTimeZone(UtcOffset(minutes = -300))
        val startMinus5 = LocalDate(2026, 12, 17).atTime(23, 40).toInstant(minus5).toEpochMilliseconds()
        val sessionMinus5 = ReadingSessionRecord(
            id = "s-minus5",
            bookId = "book-2",
            bookTitle = "Dune",
            startUtcMs = startMinus5,
            endUtcMs = startMinus5 + 40 * 60_000L,
            elapsedMs = 40 * 60_000L,
            localDate = "2026-12-17",
            timezoneId = "America/New_York",
            offsetMinutes = -300,
            createdAt = startMinus5,
            updatedAt = startMinus5 + 40 * 60_000L,
        )
        val slicesMinus5 = splitSessionByLocalDate(sessionMinus5)
        assertEquals(
            listOf(
                LocalDate(2026, 12, 17) to 20 * 60_000L,
                LocalDate(2026, 12, 18) to 20 * 60_000L,
            ),
            slicesMinus5,
        )
    }

    @Test
    fun aggregatesWeekBoundariesStreaksHeatmapAndIgnoresDeletedOrZero() {
        val tz = FixedOffsetTimeZone(UtcOffset(minutes = 480))
        fun sessionAt(id: String, bookId: String, title: String, date: LocalDate, minutes: Int, deletedAt: Long? = null): ReadingSessionRecord {
            val start = date.atTime(10, 0).toInstant(tz).toEpochMilliseconds()
            val elapsed = minutes * 60_000L
            return ReadingSessionRecord(
                id = id,
                bookId = bookId,
                bookTitle = title,
                startUtcMs = start,
                endUtcMs = start + elapsed,
                elapsedMs = elapsed,
                localDate = date.toString(),
                timezoneId = "Asia/Shanghai",
                offsetMinutes = 480,
                createdAt = start,
                updatedAt = start + elapsed,
                deletedAt = deletedAt,
            )
        }

        // 2026-12-18 is Friday. Monday is 2026-12-14. Sunday of prior week is 2026-12-13.
        val today = LocalDate(2026, 12, 18)
        val sessions = listOf(
            sessionAt("s-sun", "book-a", "Book A", LocalDate(2026, 12, 13), 45), // prev week
            sessionAt("s-wed", "book-a", "Book A", LocalDate(2026, 12, 16), 30), // current week, meets goal
            sessionAt("s-thu", "book-b", "Book B", LocalDate(2026, 12, 17), 35), // current week, meets goal
            sessionAt("s-fri", "book-a", "Book A", LocalDate(2026, 12, 18), 20), // today < 30m goal
            sessionAt("s-del", "book-c", "Book C", LocalDate(2026, 12, 18), 90, deletedAt = 999L),
            sessionAt("s-zero", "book-c", "Book C", LocalDate(2026, 12, 18), 0),
        )
        val completions = listOf(
            ReadingCompletionRecord(
                id = "c-1",
                bookId = "book-a",
                bookTitle = "Book A",
                completedAt = 5000L,
                localDate = "2026-12-18",
                updatedAt = 5000L,
            ),
            ReadingCompletionRecord(
                id = "c-del",
                bookId = "book-c",
                bookTitle = "Book C",
                completedAt = 4000L,
                localDate = "2026-12-17",
                updatedAt = 4000L,
                deletedAt = 4500L,
            ),
        )

        val summary = aggregateReadingStats(
            sessions = sessions,
            completions = completions,
            goal = ReadingGoalSettings(minutesPerDay = 30),
            today = today,
            heatmapYear = 2026,
        )

        assertEquals(130 * 60_000L, summary.totalElapsedMs)
        assertEquals(20 * 60_000L, summary.todayElapsedMs)
        assertEquals(85 * 60_000L, summary.weekElapsedMs)
        assertEquals(130 * 60_000L, summary.monthElapsedMs)
        assertEquals(130 * 60_000L, summary.yearElapsedMs)
        assertFalse(summary.todayGoalMet)
        // Dec 17 (35m) & Dec 16 (30m) met goal; Dec 15 (0m) broke streak -> streak = 2
        assertEquals(2, summary.currentStreakDays)
        assertEquals(4, summary.activeDaysCount)
        assertEquals(1, summary.finishedBooksCount)
        assertEquals(14, summary.dailySeries.size)
        assertEquals(12, summary.weeklySeries.size)
        assertEquals(12, summary.monthlySeries.size)
        assertEquals(365, summary.heatmapDays.size)
        assertEquals(listOf("book-a", "book-b"), summary.topBooks.map { it.bookId })
        assertEquals(95 * 60_000L, summary.topBooks.first().totalElapsedMs)
        assertEquals(listOf("c-1"), summary.completedBooks.map { it.id })

        // If today reaches goal (add another 15m -> 35m), streak becomes 3 and todayGoalMet becomes true
        val summaryWithGoal = aggregateReadingStats(
            sessions = sessions + sessionAt("s-fri-2", "book-b", "Book B", LocalDate(2026, 12, 18), 15),
            completions = completions,
            goal = ReadingGoalSettings(minutesPerDay = 30),
            today = today,
        )
        assertTrue(summaryWithGoal.todayGoalMet)
        assertEquals(3, summaryWithGoal.currentStreakDays)
    }
}
