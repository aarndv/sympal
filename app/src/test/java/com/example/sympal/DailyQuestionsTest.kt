package com.example.sympal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyQuestionsTest {
    @Test fun keepsPatientQuestionAndAddsSymptomPrompt() {
        val draft = localDailyQuestions(QuestionContext("Nausea", "A few times a week", "After lunch",
            "Rest", "Does sleep affect my nausea?", "How did I sleep last night?"))
        assertEquals(2, draft.questions.size)
        assertEquals("How did I sleep last night?", draft.questions.first())
        assertTrue(draft.questions.last().contains("nausea"))
    }

    @Test fun usesVisitContextWithoutPatientWrittenPrompt() {
        val draft = localDailyQuestions(QuestionContext("Headache", "Daily", "", "",
            "Why do headaches happen at night?", ""))
        assertEquals(2, draft.questions.size)
        assertTrue(draft.questions.first().contains("headache"))
        assertTrue(draft.questions.last().startsWith("Did "))
    }

    @Test fun keepsThreePatientWrittenQuestions() {
        val written = listOf("How was my sleep?", "When did the pain start?", "What helped today?")
        val draft = localDailyQuestions(QuestionContext("Headache", "Daily", "", "", "",
            written.joinToString("\n")))
        assertEquals(written, draft.questions)
    }

    @Test fun usesTriggerInOfflineFallbackWhenProvided() {
        val draft = localDailyQuestions(QuestionContext("Numb left arm", "Daily", "After lunch", "", "", ""))
        assertEquals(2, draft.questions.size)
        assertEquals("When did your numb left arm bother you today, if at all?", draft.questions.first())
        assertEquals("Did it happen after lunch today?", draft.questions.last())
    }

    @Test fun mergesQuestionsWithFifoCapOnOpenEnded() {
        val initial = listOf(
            "When did your headache bother you today, if at all?",
            "Did it happen more than once today?"
        )
        val day2 = mergeNextDayQuestions(
            current = initial,
            remove = emptyList(),
            add = listOf("What activity were you doing when dizziness started today, if at all?")
        )
        assertEquals(3, day2.size)
        assertTrue(day2.containsAll(initial))

        val day3 = mergeNextDayQuestions(
            current = day2,
            remove = emptyList(),
            add = listOf("When did the neck tension start today, if at all?")
        )
        assertEquals(3, day3.size)
        assertEquals(2, day3.count { !isYesNoQuestion(it) })
        assertEquals(
            listOf(
                "Did it happen more than once today?",
                "What activity were you doing when dizziness started today, if at all?",
                "When did the neck tension start today, if at all?"
            ),
            day3
        )
    }

    @Test fun removesResolvedSymptomQuestionsBeforeFifo() {
        val current = listOf(
            "When did your numb left arm bother you today, if at all?",
            "Did the numbness happen more than once today?",
            "When did the neck stiffness start today, if at all?"
        )
        val updated = mergeNextDayQuestions(
            current = current,
            remove = listOf(
                "When did your numb left arm bother you today, if at all?",
                "Did the numbness happen more than once today?"
            ),
            add = listOf("Did the neck stiffness wake you up last night?")
        )
        assertEquals(
            listOf(
                "When did the neck stiffness start today, if at all?",
                "Did the neck stiffness wake you up last night?"
            ),
            updated
        )
    }
}
