package com.dailycheck.app.logic

import com.dailycheck.app.data.AppState
import com.dailycheck.app.data.BackupCodec
import com.dailycheck.app.data.CompletionRecord
import com.dailycheck.app.data.Frequency
import com.dailycheck.app.data.ReminderSettings
import com.dailycheck.app.data.RewardItem
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyCheckLogicTest {
    @Test
    fun dailyAndWeeklyCompletionUseTheirOwnResetPeriods() {
        val daily = item("daily", Frequency.DAILY)
        val weekly = item("weekly", Frequency.WEEKLY)
        val records = listOf(
            CompletionRecord(daily.id, "2026-12-21"),
            CompletionRecord(weekly.id, "2026-12-21")
        )

        assertTrue(DailyCheckLogic.isCompleted(daily, records, LocalDate.parse("2026-12-21")))
        assertFalse(DailyCheckLogic.isCompleted(daily, records, LocalDate.parse("2026-12-22")))
        assertTrue(DailyCheckLogic.isCompleted(weekly, records, LocalDate.parse("2026-12-27")))
        assertFalse(DailyCheckLogic.isCompleted(weekly, records, LocalDate.parse("2026-12-28")))
    }

    @Test
    fun togglingAWeeklyCheckClearsOnlyTheCurrentWeek() {
        val weekly = item("weekly", Frequency.WEEKLY)
        val oldWeek = CompletionRecord(weekly.id, "2026-12-14")
        val thisWeek = CompletionRecord(weekly.id, "2026-12-21")
        val records = listOf(oldWeek, thisWeek)

        val unchecked = DailyCheckLogic.toggleCompletion(
            weekly, records, LocalDate.parse("2026-12-25"), completed = false
        )
        assertEquals(listOf(oldWeek), unchecked)

        val checked = DailyCheckLogic.toggleCompletion(
            weekly, unchecked, LocalDate.parse("2026-12-25"), completed = true
        )
        assertTrue(DailyCheckLogic.isCompleted(weekly, checked, LocalDate.parse("2026-12-27")))
        assertFalse(DailyCheckLogic.isCompleted(weekly, checked, LocalDate.parse("2026-12-28")))
    }

    @Test
    fun expiryRiskHasExactOrangeAndRedBoundariesAndCheckResetsCountdown() {
        val item = item("expiring", Frequency.DAILY, expiry = 30, created = "2026-01-01")
        val completion = listOf(CompletionRecord(item.id, "2026-01-01"))

        val orange = DailyCheckLogic.expiryInfo(item, completion, LocalDate.parse("2026-01-26"))
        assertNotNull(orange)
        assertEquals(5, orange!!.daysLeft)
        assertEquals(DailyCheckLogic.ExpiryRisk.ORANGE, orange.risk)

        val red = DailyCheckLogic.expiryInfo(item, completion, LocalDate.parse("2026-01-29"))
        assertNotNull(red)
        assertEquals(2, red!!.daysLeft)
        assertEquals(DailyCheckLogic.ExpiryRisk.RED, red.risk)

        val expired = DailyCheckLogic.expiryInfo(item, completion, LocalDate.parse("2026-02-01"))
        assertNotNull(expired)
        assertEquals(-1, expired!!.daysLeft)
        assertEquals(DailyCheckLogic.ExpiryRisk.RED, expired.risk)

        val resetRecords = DailyCheckLogic.toggleCompletion(
            item, completion, LocalDate.parse("2026-02-01"), completed = true
        )
        val reset = DailyCheckLogic.expiryInfo(item, resetRecords, LocalDate.parse("2026-02-01"))
        assertNotNull(reset)
        assertEquals(30, reset!!.daysLeft)
        assertEquals(DailyCheckLogic.ExpiryRisk.NORMAL, reset.risk)

        assertNull(DailyCheckLogic.expiryInfo(item("no-expiry", expiry = 0), emptyList(), LocalDate.now()))
    }

    @Test
    fun individualAndOverallDailyStreakStopAtMissingDayButSurviveAnUnfinishedToday() {
        val first = item("first", Frequency.DAILY)
        val second = item("second", Frequency.DAILY)
        val records = listOf(
            CompletionRecord(first.id, "2026-06-10"),
            CompletionRecord(first.id, "2026-06-11"),
            CompletionRecord(second.id, "2026-06-10"),
            CompletionRecord(second.id, "2026-06-11")
        )
        val today = LocalDate.parse("2026-06-12")

        assertEquals(2, DailyCheckLogic.itemStreak(first, records, today))
        assertEquals(2, DailyCheckLogic.overallStreak(listOf(first, second), records, today))

        // first has also completed today, so its own streak is 06-10, 06-11, 06-12 = 3.
        // second has not completed today, so the overall streak stays at 2 (06-10, 06-11).
        val firstDoneToday = records + CompletionRecord(first.id, "2026-06-12")
        assertEquals(3, DailyCheckLogic.itemStreak(first, firstDoneToday, today))
        assertEquals(2, DailyCheckLogic.overallStreak(listOf(first, second), firstDoneToday, today))

        val broken = listOf(
            CompletionRecord(first.id, "2026-06-10"),
            CompletionRecord(first.id, "2026-06-12"),
            CompletionRecord(second.id, "2026-06-10"),
            CompletionRecord(second.id, "2026-06-12")
        )
        assertEquals(1, DailyCheckLogic.overallStreak(listOf(first, second), broken, today))
    }

    @Test
    fun weeklyStreakCountsConsecutiveWeeksAndKeepsPreviousWeekWhileCurrentWeekIsOpen() {
        val weekly = item("weekly", Frequency.WEEKLY)
        val records = listOf(
            CompletionRecord(weekly.id, "2026-12-07"),
            CompletionRecord(weekly.id, "2026-12-14")
        )

        assertEquals(2, DailyCheckLogic.itemStreak(weekly, records, LocalDate.parse("2026-12-27")))
        assertEquals(0, DailyCheckLogic.itemStreak(weekly, records, LocalDate.parse("2026-12-28")))
    }

    @Test
    fun monthProgressMarksCompletedDatesAndWeeklyOnlyActivity() {
        val first = item("first", Frequency.DAILY)
        val second = item("second", Frequency.DAILY)
        val date = LocalDate.parse("2026-12-21")
        val dailyRecords = listOf(
            CompletionRecord(first.id, date.toString()),
            CompletionRecord(second.id, date.toString())
        )
        val complete = DailyCheckLogic.monthProgress(listOf(first, second), dailyRecords, date)
        assertTrue(complete.isComplete)
        assertEquals(2, complete.completed)

        val weekly = item("weekly", Frequency.WEEKLY)
        val weeklyProgress = DailyCheckLogic.monthProgress(
            listOf(weekly), listOf(CompletionRecord(weekly.id, date.toString())), date
        )
        assertTrue(weeklyProgress.isComplete)
    }


    @Test
    fun futureDatedWeeklyCompletionDoesNotMarkAnEarlierDayCompleteOrResetExpiry() {
        val weekly = item("weekly-future", Frequency.WEEKLY, expiry = 30, created = "2026-12-01")
        val futureRecord = CompletionRecord(weekly.id, "2026-12-25")
        val monday = LocalDate.parse("2026-12-21")

        assertFalse(DailyCheckLogic.isCompleted(weekly, listOf(futureRecord), monday))
        val expiry = DailyCheckLogic.expiryInfo(weekly, listOf(futureRecord), monday)
        assertNotNull(expiry)
        assertEquals(10, expiry!!.daysLeft)
    }

    @Test
    fun jsonBackupRoundTripsAndSanitizesDamagedFields() {
        val original = AppState(
            items = listOf(item("one", expiry = 30)),
            completions = listOf(CompletionRecord("one", "2026-12-21")),
            settings = ReminderSettings(enabled = true, hour = 20, minute = 15)
        )
        val encoded = BackupCodec.exportState(original)
        val decoded = BackupCodec.importState(encoded, LocalDate.parse("2026-12-22")).getOrThrow()
        assertEquals(original, decoded)

        val corruptedButReadable = """{
            "schemaVersion": 9,
            "items": [
              {"id":"safe","name":"  Safe  ","frequency":"DAILY","expiryDays":9000,"createdOn":"not-a-date"},
              {"id":"empty","name":"   ","frequency":"DAILY"}
            ],
            "completions": [
              {"itemId":"safe","date":"not-a-date"},
              {"itemId":"safe","date":"2026-12-23"}
            ],
            "settings": {"enabled":true,"hour":99,"minute":-4,"theme":"LIGHT"},
            "newerField":"ignored"
        }"""
        val sanitized = BackupCodec.importState(corruptedButReadable, LocalDate.parse("2026-12-22")).getOrThrow()
        assertEquals(1, sanitized.items.size)
        assertEquals("Safe", sanitized.items.single().name)
        assertEquals(3650, sanitized.items.single().expiryDays)
        assertEquals("2026-12-22", sanitized.items.single().createdOn)
        assertTrue(sanitized.completions.isEmpty())
        assertEquals(23, sanitized.settings.hour)
        assertEquals(0, sanitized.settings.minute)

        assertTrue(BackupCodec.importState("{invalid json", LocalDate.parse("2026-12-22")).isFailure)
        assertTrue(BackupCodec.importState("", LocalDate.parse("2026-12-22")).isFailure)
    }

    private fun item(
        id: String,
        frequency: Frequency = Frequency.DAILY,
        expiry: Int = 0,
        created: String = "2026-01-01"
    ) = RewardItem(
        id = id,
        name = id,
        frequency = frequency,
        expiryDays = expiry,
        createdOn = created
    )
}
