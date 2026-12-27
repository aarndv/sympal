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
        val draft = localDailyQuestions(QuestionContext("Headache", "Daily", "Long shifts", "", "", ""))
        assertEquals(2, draft.questions.size)
        assertTrue(draft.questions.last().contains("long shifts"))
        assertTrue(draft.questions.last().startsWith("Did "))
    }
}
