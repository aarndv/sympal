package com.example.sympal

data class QuestionContext(
    val symptom: String,
    val frequency: String,
    val triggers: String,
    val remedies: String,
    val visitQuestion: String,
    val existingDailyQuestions: String,
    val careInstructions: String = "",
    val careItems: List<String> = emptyList()
)

data class QuestionDraft(val questions: List<String>, val source: String)

private val yesNoPrompt = Regex("^(Did|Was|Were|Have|Has)\\b", RegexOption.IGNORE_CASE)

fun isYesNoQuestion(question: String): Boolean = yesNoPrompt.containsMatchIn(question.trim())

fun mergeNextDayQuestions(
    current: List<String>,
    remove: List<String>,
    add: List<String>,
    maxOpenEnded: Int = 2,
    maxYesNo: Int = 2
): List<String> {
    val toRemove = remove.map { it.trim().lowercase() }.toSet()
    val kept = current.map { it.trim() }.filter { it.isNotEmpty() && it.lowercase() !in toRemove }
    val seen = kept.map { it.lowercase() }.toMutableSet()
    val combined = kept.toMutableList()
    for (q in add.map { it.trim() }.filter { it.isNotEmpty() }) {
        if (seen.add(q.lowercase())) combined.add(q)
    }
    fun trimFifo(list: MutableList<String>, predicate: (String) -> Boolean, max: Int) {
        while (list.count(predicate) > max) {
            val oldest = list.indexOfFirst(predicate)
            if (oldest >= 0) list.removeAt(oldest) else break
        }
    }
    trimFifo(combined, { !isYesNoQuestion(it) }, maxOpenEnded)
    trimFifo(combined, { isYesNoQuestion(it) }, maxYesNo)
    return combined
}

fun localDailyQuestions(context: QuestionContext): QuestionDraft {
    val existing = context.existingDailyQuestions.lines().map { it.trim() }
        .filter { it.isNotBlank() }.distinct().take(3)
    val symptom = context.symptom.trim().lowercase().takeIf {
        it.length in 1..45 && '\n' !in it
    }
    val trigger = context.triggers.trim().lowercase().takeIf {
        it.length in 1..40 && '\n' !in it
    }
    val first = when {
        symptom == null -> "When did your symptoms bother you today, if at all?"
        symptom.startsWith("feeling ") -> "When were you $symptom today, if at all?"
        symptom.startsWith("trouble ") || symptom.startsWith("difficulty ") ->
            "When did you have $symptom today, if at all?"
        symptom.startsWith("my ") -> "When did your ${symptom.removePrefix("my ")} bother you today, if at all?"
        else -> "When did your $symptom bother you today, if at all?"
    }
    val preposition = Regex("^(after|before|during|when|at|in|on|with|from)\\b")
    val second = when {
        trigger == null -> "Did it happen more than once today?"
        preposition.containsMatchIn(trigger) -> "Did it happen $trigger today?"
        else -> "Did it happen around $trigger today?"
    }
    val questions = (existing + listOf(first, second)).distinct().take(maxOf(2, existing.size))
    return QuestionDraft(questions, "Local questions")
}
