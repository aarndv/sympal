package com.example.sympal

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportObservationsTest {
    @Test fun dailyAnswersReachLocalBriefSummary() = runBlocking {
        val day = DailyLog(100, Marco.id, "2026-12-20", 4, Delta.UNCHANGED,
            responses = mapOf("Did it happen after work?" to "Yes"))
        val diary = Diary(Marco.episode, emptyList(), Marco.directives, listOf(day), emptyList())
        val observations = diary.reportedObservations()
        assertTrue(observations.single().contains("Did it happen after work? Answer: Yes"))
        val summary = GroqClient("").summarize(diary, diary.progress(day.logDate))
        assertTrue(summary.text.contains("Yes (Did it happen after work?)"))
    }
}
