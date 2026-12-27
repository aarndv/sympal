package com.example.sympal

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class Phase { ACTIVE, COMPLETED, ARCHIVED }
@Volatile var demoDayOffsetDays: Int = 0
fun appNowMillis(): Long = System.currentTimeMillis() + demoDayOffsetDays * 86400000L
fun localDate(now: Long = appNowMillis()) =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(now))
fun localTime(now: Long = appNowMillis()) =
    SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date(now))
fun validTime(time: String) = time.matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]"))
fun recordId(): Long = java.util.UUID.randomUUID().mostSignificantBits.ushr(1).coerceAtLeast(1000)

enum class Mode { PRE_VISIT, POST_VISIT }
enum class Category { MEDICATION, FOOD_RESTRICTION, EXERCISE }
enum class Polarity { PERFORM, AVOID }
enum class Delta { BETTER, UNCHANGED, WORSE }
enum class Status { TAKEN, SKIPPED, LOGGED_EXCEPTION, DONE, UNLOGGED }
enum class DayStatus { COMPLETE, PARTIAL_OR_SKIPPED_WITH_REASON, UNLOGGED }

data class Episode(val id: Long, val patientName: String, val mode: Mode,
    val targetVisitDate: String, val visitQuestions: String, val createdAt: String,
    val phase: Phase = Phase.ACTIVE, val closedAt: String? = null,
    val reminderTime: String? = null, val prompts: String = "",
    val instructions: String = "", val questionOverrides: Map<String, String> = emptyMap()) {
    fun questionsOn(date: String) = (questionOverrides[date] ?: prompts).lines()
        .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}
data class SymptomProfile(val id: Long, val episodeId: Long, val symptomName: String,
    val onsetDate: String, val typicalFrequency: String, val knownTriggers: String,
    val remediesTried: String = "")
data class CareDirective(val id: Long, val episodeId: Long, val category: Category,
    val label: String, val scheduleTime: String, val polarity: Polarity,
    val foodCatalogKey: String? = null, val provenance: String = "PATIENT_REPORTED",
    val startsOn: String = "", val endsOn: String = "") {
    fun applies(date: String) = date >= startsOn && (endsOn.isEmpty() || date <= endsOn)
}
data class CarePlan(
    val instructions: String = "", val questions: String = "",
    val overrides: Map<String, String> = emptyMap(), val items: List<CareDirective> = emptyList()
) {
    fun itemsFor(e: Episode): List<CareDirective> {
        require(e.mode == Mode.POST_VISIT || items.isEmpty())
        val dates = e.dates().toSet()
        require(overrides.keys.all { it in dates }) { "Choose dates within this diary." }
        val mapped = items.map { it.copy(episodeId = e.id) }
        mapped.forEachIndexed { i, item ->
            val start = item.startsOn.ifEmpty { e.createdAt }
            val end = item.endsOn.ifEmpty { e.targetVisitDate }
            require(start in dates && end in dates && start <= end) { "Check the dates for ${item.label}." }
            require(item.label.isNotBlank()) { "Enter a care instruction." }
            require(item.category != Category.MEDICATION || validTime(item.scheduleTime)) {
                "Choose a dose time for ${item.label}."
            }
            require(mapped.take(i).none { other ->
                other.category == item.category && other.label.equals(item.label, true) &&
                    other.scheduleTime == item.scheduleTime && other.startsOn <= end &&
                    other.endsOn.ifEmpty { e.targetVisitDate } >= start
            }) { "Check the repeated instruction for ${item.label}." }
        }
        return mapped
    }
}

data class DailyLog(val id: Long, val episodeId: Long, val logDate: String,
    val symptomSeverity: Int, val symptomDelta: Delta, val anomalyNote: String? = null,
    val responses: Map<String, String> = emptyMap())
data class DirectiveLog(val id: Long, val dailyLogId: Long, val directiveId: Long,
    val status: Status, val skipReasonChip: String? = null, val exceptionDishTag: String? = null)

data class Diary(val episode: Episode, val symptoms: List<SymptomProfile>,
    val directives: List<CareDirective>, val days: List<DailyLog>, val entries: List<DirectiveLog>)

fun Diary.reportedObservations(): List<String> = days.sortedBy { it.logDate }.flatMap { day ->
    buildList {
        day.anomalyNote?.trim()?.takeIf { it.isNotEmpty() }?.let {
            add("${day.logDate} · Note: ${it.take(180)}")
        }
        day.responses.toSortedMap().forEach { (question, answer) ->
            if (answer.isNotBlank()) {
                add("${day.logDate} · ${question.take(100)} Answer: ${answer.trim().take(120)}")
            }
        }
    }
}

data class Progress(val taken: Int, val due: Int, val readiness: Int,
    val map: Map<String, DayStatus>) {
    val adherence = if (due == 0) null else (100.0 * taken / due).roundToInt()
}

// Calendar dates are ISO local days. UTC arithmetic avoids DST jumps on API 24+.
fun Episode.dates(): List<String> {
    val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
        isLenient = false
    }
    fun millis(day: String) = requireNotNull(iso.parse(day)).also { require(iso.format(it) == day) }.time
    val start = millis(createdAt)
    val last = (millis(closedAt ?: targetVisitDate) - start) / 86400000L
    require(last in 0..36524)
    return (0L..last).map { iso.format(java.util.Date(start + it * 86400000L)) }
}

// throughDate is inclusive. Pass HH:mm for an in-progress day.
fun Diary.progress(throughDate: String, throughTime: String = "23:59"): Progress {
    val dates = episode.dates()
    val meds = directives.filter { it.category == Category.MEDICATION && episode.mode == Mode.POST_VISIT }
    val logs = days.associateBy { it.logDate }
    val actions = entries.associateBy { it.dailyLogId to it.directiveId }
    var taken = 0
    var due = 0
    // One point per check-in, documented dose and completed symptom attribute.
    val fields = symptoms.flatMap { listOf(it.symptomName, it.onsetDate, it.typicalFrequency, it.knownTriggers, it.remediesTried) }
    var points = fields.count { it.isNotBlank() }
    val possible = fields.size + dates.size + meds.sumOf { med -> dates.count(med::applies) }
    val grid = dates.associateWith { date ->
        if (date > throughDate) return@associateWith DayStatus.UNLOGGED
        val day = logs[date]
        if (day != null) points++
        var complete = true
        for (med in meds) {
            if (!med.applies(date)) continue
            val entry = day?.let { actions[it.id to med.id] }
            if (date == throughDate && med.scheduleTime > throughTime &&
                (entry == null || entry.status == Status.UNLOGGED)) {
                complete = false
                continue
            }
            due++
            if (entry?.status == Status.TAKEN) {
                taken++
                points++
            } else {
                complete = false
                if (entry?.status == Status.SKIPPED && !entry.skipReasonChip.isNullOrBlank()) points++
            }
        }
        when {
            day == null -> DayStatus.UNLOGGED
            complete -> DayStatus.COMPLETE
            else -> DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON
        }
    }
    return Progress(taken, due, (100.0 * points / possible).roundToInt().coerceIn(0, 100), grid)
}

fun Diary.currentProgress() = if (episode.id == DemoDiary.id) progress(days.lastOrNull()?.logDate ?: episode.createdAt)
    else progress(localDate(), localTime())

data class Answer(val status: Status, val reason: String? = null)

fun Diary.checkIn(date: String, severity: Int, answers: Map<Long, Answer>, note: String?,
                  today: String = localDate()): Pair<DailyLog, List<DirectiveLog>> {
    require(episode.phase == Phase.ACTIVE && date in episode.dates())
    require(episode.id == DemoDiary.id || date <= today)
    require(severity in 1..5)
    val id = days.find { it.logDate == date }?.id ?: recordId()
    val previous = days.lastOrNull { it.logDate < date }?.symptomSeverity ?: severity
    val delta = when {
        severity < previous -> Delta.BETTER
        severity > previous -> Delta.WORSE
        else -> Delta.UNCHANGED
    }
    val day = DailyLog(id, episode.id, date, severity, delta, note?.trim()?.ifEmpty { null })
    val actions = answers.map { (key, answer) ->
        val item = directives.single { it.id == key && it.applies(date) }
        require(episode.mode == Mode.POST_VISIT)
        require(when (item.category) {
            Category.MEDICATION -> answer.status in listOf(Status.TAKEN, Status.SKIPPED, Status.UNLOGGED)
            Category.EXERCISE -> false
            Category.FOOD_RESTRICTION -> false
        })
        DirectiveLog(recordId(), id, key, answer.status,
            answer.reason?.takeIf { answer.status == Status.SKIPPED })
    }
    return day to actions
}

object DemoDiary {
    const val id = 1L
    val episode = Episode(id, "Aaron", Mode.POST_VISIT, "2026-12-29",
        "How have my headaches changed?", "2026-12-20")
    val additionalReminders = listOf(
        CareDirective(5, id, Category.FOOD_RESTRICTION, "Limit sugar", "", Polarity.AVOID, "sugar"),
        CareDirective(6, id, Category.FOOD_RESTRICTION, "Limit purines", "", Polarity.AVOID, "purines"),
        CareDirective(7, id, Category.EXERCISE, "Stretching", "", Polarity.PERFORM),
        CareDirective(8, id, Category.EXERCISE, "Breathing exercises", "", Polarity.PERFORM)
    )
    val directives = listOf(
        CareDirective(1, id, Category.MEDICATION, "Morning tablet", "08:00", Polarity.PERFORM),
        CareDirective(2, id, Category.MEDICATION, "Evening tablet", "20:00", Polarity.PERFORM),
        CareDirective(3, id, Category.FOOD_RESTRICTION, "Limit sodium", "", Polarity.AVOID, "sodium"),
        CareDirective(4, id, Category.EXERCISE, "Light walk", "", Polarity.PERFORM)
    ) + additionalReminders
    fun checkIn(number: Int): Pair<DailyLog, List<DirectiveLog>> {
        val severity = listOf(4,4,3,4,3,3,2,2,2,1)
        val i = number - 1
        val delta = when (severity[i].compareTo(severity.getOrNull(i - 1) ?: severity[i])) {
            -1 -> Delta.BETTER
            1 -> Delta.WORSE
            else -> Delta.UNCHANGED
        }
        val reason = mapOf(3 to "Late shift", 7 to "Left tablets at home")[number]
        val day = DailyLog(number.toLong(), id, episode.dates()[i], severity[i], delta,
            mapOf(4 to "Headache after work", 10 to "Mild headache on waking")[number])
        val actions = buildList {
            fun log(key: Long, status: Status, skip: String? = null) {
                add(DirectiveLog(day.id * 10 + key, day.id, key, status, skip))
            }
            log(1, Status.TAKEN)
            if (reason == null) log(2, Status.TAKEN) else log(2, Status.SKIPPED, reason)
        }
        return day to actions
    }
}
