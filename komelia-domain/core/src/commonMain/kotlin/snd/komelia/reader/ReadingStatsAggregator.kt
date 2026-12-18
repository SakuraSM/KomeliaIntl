package snd.komelia.reader

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.FixedOffsetTimeZone
import kotlinx.datetime.LocalDate
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

data class DailyReadingBucket(
    val date: LocalDate,
    val elapsedMs: Long,
)

data class WeeklyReadingBucket(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val elapsedMs: Long,
)

data class MonthlyReadingBucket(
    val year: Int,
    val month: Int,
    val elapsedMs: Long,
)

data class YearlyReadingBucket(
    val year: Int,
    val elapsedMs: Long,
)

data class HeatmapDayBucket(
    val date: LocalDate,
    val elapsedMs: Long,
    val level: Int,
)

data class BookReadingTotal(
    val bookId: String,
    val bookTitle: String,
    val totalElapsedMs: Long,
    val lastReadAtMs: Long,
    val sessionCount: Int,
)

data class ReadingStatsSummary(
    val totalElapsedMs: Long,
    val todayElapsedMs: Long,
    val weekElapsedMs: Long,
    val monthElapsedMs: Long,
    val yearElapsedMs: Long,
    val dailyGoalMinutes: Int,
    val todayGoalMet: Boolean,
    val currentStreakDays: Int,
    val activeDaysCount: Int,
    val finishedBooksCount: Int,
    val dailySeries: List<DailyReadingBucket>,
    val weeklySeries: List<WeeklyReadingBucket>,
    val monthlySeries: List<MonthlyReadingBucket>,
    val yearlySeries: List<YearlyReadingBucket>,
    val heatmapYear: Int,
    val heatmapDays: List<HeatmapDayBucket>,
    val topBooks: List<BookReadingTotal>,
    val completedBooks: List<ReadingCompletionRecord>,
)

fun splitSessionByLocalDate(session: ReadingSessionRecord): List<Pair<LocalDate, Long>> {
    if (session.deletedAt != null || session.elapsedMs <= 0L) return emptyList()

    val offsetMinutes = session.offsetMinutes.coerceIn(-18 * 60, 18 * 60)
    val zone = FixedOffsetTimeZone(UtcOffset(minutes = offsetMinutes))

    val result = mutableListOf<Pair<LocalDate, Long>>()
    var currentStartMs = session.startUtcMs
    var remainingMs = session.elapsedMs
    var guard = 0
    while (remainingMs > 0L && guard < 366) {
        val currentDate = Instant.fromEpochMilliseconds(currentStartMs).toLocalDateTime(zone).date
        val nextMidnightMs = currentDate
            .plus(1, DateTimeUnit.DAY)
            .atStartOfDayIn(zone)
            .toEpochMilliseconds()
        val msUntilMidnight = (nextMidnightMs - currentStartMs).coerceAtLeast(1L)
        val chunkMs = minOf(remainingMs, msUntilMidnight)
        result += currentDate to chunkMs
        currentStartMs += chunkMs
        remainingMs -= chunkMs
        guard += 1
    }
    if (remainingMs > 0L && result.isNotEmpty()) {
        val last = result.removeAt(result.lastIndex)
        result += last.first to (last.second + remainingMs)
    }
    return result
}

fun aggregateReadingStats(
    sessions: List<ReadingSessionRecord>,
    completions: List<ReadingCompletionRecord>,
    goal: ReadingGoalSettings,
    today: LocalDate,
    heatmapYear: Int = today.year,
): ReadingStatsSummary {
    val activeSessions = sessions.filter { it.deletedAt == null && it.elapsedMs > 0L }
    val activeCompletions = completions
        .filter { it.deletedAt == null }
        .sortedWith(compareByDescending<ReadingCompletionRecord> { it.completedAt }.thenBy { it.id })

    val dailyMap = linkedMapOf<LocalDate, Long>()
    val monthMap = linkedMapOf<Pair<Int, Int>, Long>()
    val yearMap = linkedMapOf<Int, Long>()
    val bookTotalsMap = linkedMapOf<String, MutableBookAggregate>()
    var totalElapsedMs = 0L

    for (session in activeSessions) {
        totalElapsedMs += session.elapsedMs
        val slices = splitSessionByLocalDate(session)
        for ((date, chunkMs) in slices) {
            dailyMap[date] = (dailyMap[date] ?: 0L) + chunkMs
            val monthKey = date.year to (date.month.ordinal + 1)
            monthMap[monthKey] = (monthMap[monthKey] ?: 0L) + chunkMs
            yearMap[date.year] = (yearMap[date.year] ?: 0L) + chunkMs
        }

        val agg = bookTotalsMap.getOrPut(session.bookId) {
            MutableBookAggregate(
                bookId = session.bookId,
                bookTitle = session.bookTitle,
                totalElapsedMs = 0L,
                lastReadAtMs = 0L,
                sessionCount = 0,
            )
        }
        if (agg.bookTitle.isBlank() && session.bookTitle.isNotBlank()) {
            agg.bookTitle = session.bookTitle
        }
        agg.totalElapsedMs += session.elapsedMs
        agg.lastReadAtMs = maxOf(agg.lastReadAtMs, session.endUtcMs)
        agg.sessionCount += 1
    }

    val todayElapsedMs = dailyMap[today] ?: 0L
    val currentWeekStart = startOfMondayWeek(today)
    val currentWeekEnd = currentWeekStart.plus(6, DateTimeUnit.DAY)
    var weekElapsedMs = 0L
    var cursor = currentWeekStart
    while (cursor <= currentWeekEnd) {
        weekElapsedMs += dailyMap[cursor] ?: 0L
        cursor = cursor.plus(1, DateTimeUnit.DAY)
    }

    val currentMonthKey = today.year to (today.month.ordinal + 1)
    val monthElapsedMs = monthMap[currentMonthKey] ?: 0L
    val yearElapsedMs = yearMap[today.year] ?: 0L

    val goalMinutes = goal.minutesPerDay.coerceIn(0, 1440)
    val goalMs = goalMinutes * 60_000L
    val todayGoalMet = goalMs > 0L && todayElapsedMs >= goalMs

    val currentStreakDays = if (goalMs <= 0L) {
        0
    } else {
        var streak = 0
        var checkDate = if (todayElapsedMs >= goalMs) today else today.minus(1, DateTimeUnit.DAY)
        while ((dailyMap[checkDate] ?: 0L) >= goalMs) {
            streak += 1
            checkDate = checkDate.minus(1, DateTimeUnit.DAY)
        }
        streak
    }

    val dailySeries = (13 downTo 0).map { offset ->
        val date = today.minus(offset, DateTimeUnit.DAY)
        DailyReadingBucket(date = date, elapsedMs = dailyMap[date] ?: 0L)
    }

    val weeklySeries = (11 downTo 0).map { weekOffset ->
        val start = currentWeekStart.minus(weekOffset * 7, DateTimeUnit.DAY)
        val end = start.plus(6, DateTimeUnit.DAY)
        var sum = 0L
        var d = start
        while (d <= end) {
            sum += dailyMap[d] ?: 0L
            d = d.plus(1, DateTimeUnit.DAY)
        }
        WeeklyReadingBucket(weekStart = start, weekEnd = end, elapsedMs = sum)
    }

    val monthlySeries = (11 downTo 0).map { monthOffset ->
        val ym = shiftYearMonth(today.year, today.month.ordinal + 1, -monthOffset)
        MonthlyReadingBucket(
            year = ym.first,
            month = ym.second,
            elapsedMs = monthMap[ym] ?: 0L,
        )
    }

    val yearsSet = (yearMap.keys + today.year).sorted()
    val yearlySeries = yearsSet.map { year ->
        YearlyReadingBucket(year = year, elapsedMs = yearMap[year] ?: 0L)
    }

    val jan1 = LocalDate(heatmapYear, 1, 1)
    val dec31 = LocalDate(heatmapYear, 12, 31)
    val maxYearDayMs = generateSequence(jan1) { d -> if (d < dec31) d.plus(1, DateTimeUnit.DAY) else null }
        .maxOfOrNull { dailyMap[it] ?: 0L } ?: 0L

    val heatmapDays = buildList {
        var d = jan1
        while (d <= dec31) {
            val ms = dailyMap[d] ?: 0L
            add(
                HeatmapDayBucket(
                    date = d,
                    elapsedMs = ms,
                    level = computeHeatmapLevel(ms, goalMs, maxYearDayMs),
                )
            )
            d = d.plus(1, DateTimeUnit.DAY)
        }
    }

    val topBooks = bookTotalsMap.values
        .map {
            BookReadingTotal(
                bookId = it.bookId,
                bookTitle = it.bookTitle.ifBlank { it.bookId },
                totalElapsedMs = it.totalElapsedMs,
                lastReadAtMs = it.lastReadAtMs,
                sessionCount = it.sessionCount,
            )
        }
        .sortedWith(
            compareByDescending<BookReadingTotal> { it.totalElapsedMs }
                .thenByDescending { it.lastReadAtMs }
                .thenBy { it.bookId }
        )

    return ReadingStatsSummary(
        totalElapsedMs = totalElapsedMs,
        todayElapsedMs = todayElapsedMs,
        weekElapsedMs = weekElapsedMs,
        monthElapsedMs = monthElapsedMs,
        yearElapsedMs = yearElapsedMs,
        dailyGoalMinutes = goalMinutes,
        todayGoalMet = todayGoalMet,
        currentStreakDays = currentStreakDays,
        activeDaysCount = dailyMap.values.count { it > 0L },
        finishedBooksCount = activeCompletions.map { it.bookId }.distinct().size,
        dailySeries = dailySeries,
        weeklySeries = weeklySeries,
        monthlySeries = monthlySeries,
        yearlySeries = yearlySeries,
        heatmapYear = heatmapYear,
        heatmapDays = heatmapDays,
        topBooks = topBooks,
        completedBooks = activeCompletions,
    )
}

private fun startOfMondayWeek(date: LocalDate): LocalDate {
    val offsetFromMonday = date.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal
    return date.minus(offsetFromMonday, DateTimeUnit.DAY)
}

private fun shiftYearMonth(year: Int, month1Based: Int, deltaMonths: Int): Pair<Int, Int> {
    val totalMonths = year * 12 + (month1Based - 1) + deltaMonths
    val shiftedYear = totalMonths.floorDiv(12)
    val shiftedMonth = (totalMonths % 12 + 12) % 12 + 1
    return shiftedYear to shiftedMonth
}

private fun computeHeatmapLevel(elapsedMs: Long, goalMs: Long, maxDayMs: Long): Int {
    if (elapsedMs <= 0L) return 0
    val referenceMs = when {
        goalMs > 0L -> goalMs
        maxDayMs > 0L -> maxDayMs
        else -> 30 * 60_000L
    }
    val ratio = elapsedMs.toDouble() / referenceMs.toDouble()
    return when {
        ratio < 0.25 -> 1
        ratio < 0.65 -> 2
        ratio < 1.0 -> 3
        else -> 4
    }
}

private class MutableBookAggregate(
    val bookId: String,
    var bookTitle: String,
    var totalElapsedMs: Long,
    var lastReadAtMs: Long,
    var sessionCount: Int,
)
