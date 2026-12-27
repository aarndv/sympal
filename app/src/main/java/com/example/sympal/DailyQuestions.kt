package com.example.sympal

data class QuestionContext(
    val symptom: String,
    val frequency: String,
    val triggers: String,
    val remedies: String,
    val visitQuestion: String,
    val existingDailyQuestions: String
)

data class QuestionDraft(val questions: List<String>, val source: String)

fun localDailyQuestions(context: QuestionContext): QuestionDraft {
    val existing = context.existingDailyQuestions.lines().map { it.trim() }
        .filter { it.isNotBlank() }.distinct().take(3)
    val symptom = context.symptom.trim().lowercase().takeIf {
        it.length in 1..45 && '\n' !in it
    }
    val trigger = context.triggers.trim().lowercase().takeIf {
        it.length in 1..40 && '\n' !in it
    }
    val first = if (symptom == null) "When did you notice your symptoms today, if at all?"
        else "When did you notice $symptom today, if at all?"
    val second = if (trigger == null) "Did it happen more than once today?"
        else "Did you notice it around $trigger today?"
    val questions = (existing + listOf(first, second)).distinct().take(maxOf(2, existing.size))
    return QuestionDraft(questions, "Local questions")
}
