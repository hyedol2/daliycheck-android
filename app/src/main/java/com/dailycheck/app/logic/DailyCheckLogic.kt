package com.dailycheck.app.logic

import com.dailycheck.app.data.AppState
import com.dailycheck.app.data.CompletionRecord
import com.dailycheck.app.data.Frequency
import com.dailycheck.app.data.RewardItem
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Pure date and checklist rules. Kept Android-free so the behavior is easy to test. */
object DailyCheckLogic {
    enum class ExpiryRisk { NONE, NORMAL, ORANGE, RED }

    data class ExpiryInfo(
        val daysLeft: Int,
        val elapsedDays: Int,
        val risk: ExpiryRisk
    )

    data class DayProgress(
        val completed: Int,
        val total: Int,
        val hasActivity: Boolean
    ) {
        val isComplete: Boolean get() = total > 0 && completed == total
    }

    fun isCompleted(
        item: RewardItem,
        records: List<CompletionRecord>,
        date: LocalDate
    ): Boolean {
        val periodStart = periodStart(item.frequency, date)
        return records.any { record ->
            val completedOn = parseDate(record.date)
            record.itemId == item.id && completedOn != null &&
                !completedOn.isAfter(date) && periodStart(item.frequency, completedOn) == periodStart
        }
    }

    fun toggleCompletion(
        item: RewardItem,
        records: List<CompletionRecord>,
        date: LocalDate,
        completed: Boolean
    ): List<CompletionRecord> {
        val period = periodStart(item.frequency, date)
        val remaining = records.filterNot { record ->
            record.itemId == item.id && parseDate(record.date)?.let { periodStart(item.frequency, it) == period } == true
        }
        return if (completed) remaining + CompletionRecord(item.id, date.toString()) else remaining
    }

    fun expiryInfo(
        item: RewardItem,
        records: List<CompletionRecord>,
        today: LocalDate
    ): ExpiryInfo? {
        if (item.expiryDays <= 0) return null
        val lastDate = records.asSequence()
            .filter { it.itemId == item.id }
            .mapNotNull { parseDate(it.date)?.takeIf { date -> !date.isAfter(today) } }
            .maxOrNull()
            ?: parseDate(item.createdOn)
            ?: today
        val elapsed = ChronoUnit.DAYS.between(lastDate, today).toInt().coerceAtLeast(0)
        val remaining = item.expiryDays - elapsed
        val risk = when {
            remaining <= 2 -> ExpiryRisk.RED
            remaining <= 5 -> ExpiryRisk.ORANGE
            else -> ExpiryRisk.NORMAL
        }
        return ExpiryInfo(daysLeft = remaining, elapsedDays = elapsed, risk = risk)
    }

    fun itemStreak(
        item: RewardItem,
        records: List<CompletionRecord>,
        today: LocalDate
    ): Int {
        val completedPeriods = records.asSequence()
            .filter { it.itemId == item.id }
            .mapNotNull { parseDate(it.date)?.takeIf { date -> !date.isAfter(today) } }
            .map { periodStart(item.frequency, it) }
            .toSet()
        val currentPeriod = periodStart(item.frequency, today)
        val stepDays = if (item.frequency == Frequency.DAILY) 1L else 7L
        val start = if (currentPeriod in completedPeriods) currentPeriod else currentPeriod.minusDays(stepDays)
        return countBackwards(start, stepDays, completedPeriods)
    }

    /**
     * Overall streak counts consecutive dates on which every enabled daily item is checked.
     * Weekly items are shown in their own weekly streak and do not interrupt the daily streak.
     * If there are no daily items, any completion record counts as an activity day.
     * An unfinished current day keeps yesterday's streak alive until the day ends.
     */
    fun overallStreak(items: List<RewardItem>, records: List<CompletionRecord>, today: LocalDate): Int {
        val dailyItems = items.filter { it.enabled && it.frequency == Frequency.DAILY }
        val activeIds = items.filter(RewardItem::enabled).mapTo(hashSetOf(), RewardItem::id)
        val doneDays = records.asSequence()
            .filter { it.itemId in activeIds }
            .mapNotNull { parseDate(it.date)?.takeIf { day -> !day.isAfter(today) } }
            .toSet()
        val validDays = if (dailyItems.isEmpty()) {
            doneDays
        } else {
            generateSequence(today) { it.minusDays(1) }
                .take(4000)
                .filter { day -> dailyItems.all { isCompleted(it, records, day) } }
                .toSet()
        }
        val start = if (today in validDays) today else today.minusDays(1)
        return countBackwards(start, 1L, validDays)
    }

    fun monthProgress(
        items: List<RewardItem>,
        records: List<CompletionRecord>,
        date: LocalDate
    ): DayProgress {
        val dailyItems = items.filter { it.enabled && it.frequency == Frequency.DAILY }
        val completedCount = dailyItems.count { isCompleted(it, records, date) }
        val hasActivity = records.any { it.date == date.toString() && items.any { item -> item.id == it.itemId && item.enabled } }
        return if (dailyItems.isEmpty()) {
            DayProgress(if (hasActivity) 1 else 0, 1, hasActivity)
        } else {
            DayProgress(completedCount, dailyItems.size, hasActivity || completedCount > 0)
        }
    }

    fun incompleteItems(state: AppState, today: LocalDate): List<RewardItem> = state.items.filter { item ->
        item.enabled && !isCompleted(item, state.completions, today)
    }

    fun periodStart(frequency: Frequency, date: LocalDate): LocalDate = when (frequency) {
        Frequency.DAILY -> date
        Frequency.WEEKLY -> date.with(DayOfWeek.MONDAY)
    }

    private fun countBackwards(start: LocalDate, stepDays: Long, values: Set<LocalDate>): Int {
        var cursor = start
        var count = 0
        while (cursor in values && count < 4000) {
            count += 1
            cursor = cursor.minusDays(stepDays)
        }
        return count
    }

    private fun parseDate(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()
}
