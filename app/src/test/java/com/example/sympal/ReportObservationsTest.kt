package com.example.sympal

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportObservationsTest {
    @Test fun dailyAnswersReachLocalBriefSummary() = runBlocking {
        val day = DailyLog(100, DemoDiary.id, "2026-12-20", 4, Delta.UNCHANGED,
            responses = mapOf("Did it happen after work?" to "Yes"))
        val diary = Diary(DemoDiary.episode, emptyList(), DemoDiary.directives, listOf(day), emptyList())
        val observations = diary.reportedObservations()
        assertTrue(observations.single().contains("Did it happen after work? Answer: Yes"))
        val summary = GroqClient("").summarize(diary, diary.progress(day.logDate))
        assertTrue(summary.text.contains("Yes (Did it happen after work?)"))
    }

    @Test fun localSummaryCoversMultipleRecentObservations() = runBlocking {
        val day1 = DailyLog(101, DemoDiary.id, "2026-12-20", 4, Delta.UNCHANGED, "Morning tension",
            responses = mapOf("Did it happen after work?" to "Yes"))
        val day2 = DailyLog(102, DemoDiary.id, "2026-12-21", 3, Delta.BETTER, "Better after rest",
            responses = mapOf("When did you notice headache today, if at all?" to "Evening"))
        val diary = Diary(DemoDiary.episode, emptyList(), DemoDiary.directives, listOf(day1, day2), emptyList())
        val summary = GroqClient("").summarize(diary, diary.progress(day2.logDate))
        assertTrue(summary.text.contains("2026-12-20"))
        assertTrue(summary.text.contains("2026-12-21"))
        assertTrue(summary.text.contains("Evening"))
    }
}
