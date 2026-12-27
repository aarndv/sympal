package com.example.sympal

import org.junit.Assert.*
import org.junit.Test

class ProgressTest {
    private val seed = (1..9).map(DemoDiary::checkIn)
    private val diary = Diary(DemoDiary.episode, emptyList(), DemoDiary.directives,
        seed.map { it.first }, seed.flatMap { it.second })

    @Test fun dueDosesRespectClockAndMissingDays() {
        val nine = diary.progress("2026-12-28")
        assertEquals(16, nine.taken)
        assertEquals(18, nine.due)
        assertEquals(89, nine.adherence)
        assertEquals(10, nine.map.size)
        assertEquals(DayStatus.UNLOGGED, nine.map.values.last())
        assertEquals(19, diary.progress("2026-12-29", "12:00").due)
        assertEquals(20, diary.progress("2027-01-01").due)
        assertEquals(0, diary.progress("2026-12-19").due)
    }

    @Test fun documentedSkipsGetReadinessCredit() {
        val score = diary.progress("2026-12-28")
        assertEquals(90, score.readiness)
        assertEquals(2, score.map.values.count { it == DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON })
        val incomplete = diary.copy(entries = diary.entries.map { it.copy(skipReasonChip = null) })
        assertTrue(incomplete.progress("2026-12-28").readiness < score.readiness)
        val pre = diary.copy(episode = diary.episode.copy(mode = Mode.PRE_VISIT))
        assertNull(pre.progress("2026-12-28").adherence)
    }
}
