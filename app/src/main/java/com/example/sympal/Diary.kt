package com.example.sympal

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class Mode { PRE_VISIT, POST_VISIT }
enum class Category { MEDICATION, FOOD_RESTRICTION, EXERCISE }
enum class Polarity { PERFORM, AVOID }
enum class Delta { BETTER, UNCHANGED, WORSE }
enum class Status { TAKEN, SKIPPED, LOGGED_EXCEPTION, DONE, UNLOGGED }
enum class DayStatus { COMPLETE, PARTIAL_OR_SKIPPED_WITH_REASON, UNLOGGED }

data class Episode(val id: Long, val patientName: String, val mode: Mode,
    val targetVisitDate: String, val visitQuestions: String, val createdAt: String)
data class SymptomProfile(val id: Long, val episodeId: Long, val symptomName: String,
    val onsetDate: String, val typicalFrequency: String, val knownTriggers: String,
    val remediesTried: String = "")
data class CareDirective(val id: Long, val episodeId: Long, val category: Category,
    val label: String, val scheduleTime: String, val polarity: Polarity,
    val foodCatalogKey: String? = null, val provenance: String = "PATIENT_REPORTED")
data class DailyLog(val id: Long, val episodeId: Long, val logDate: String,
    val symptomSeverity: Int, val symptomDelta: Delta, val anomalyNote: String? = null)
data class DirectiveLog(val id: Long, val dailyLogId: Long, val directiveId: Long,
    val status: Status, val skipReasonChip: String? = null, val exceptionDishTag: String? = null)

data class Diary(val episode: Episode, val symptoms: List<SymptomProfile>,
    val directives: List<CareDirective>, val days: List<DailyLog>, val entries: List<DirectiveLog>)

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
    val last = (millis(targetVisitDate) - start) / 86400000L
    require(last >= 0)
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
    val possible = fields.size + dates.size * (1 + meds.size)
    val grid = dates.associateWith { date ->
        if (date > throughDate) return@associateWith DayStatus.UNLOGGED
        val day = logs[date]
        if (day != null) points++
        var complete = true
        for (med in meds) {
            if (date == throughDate && med.scheduleTime > throughTime) {
                complete = false
                continue
            }
            due++
            val entry = day?.let { actions[it.id to med.id] }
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

object Marco {
    const val id = 1L
    val episode = Episode(id, "Marco", Mode.POST_VISIT, "2026-12-29",
        "How have my headaches changed?", "2026-12-20")
    val directives = listOf(
        CareDirective(1, id, Category.MEDICATION, "Morning tablet", "08:00", Polarity.PERFORM),
        CareDirective(2, id, Category.MEDICATION, "Evening tablet", "20:00", Polarity.PERFORM),
        CareDirective(3, id, Category.FOOD_RESTRICTION, "Limit sodium", "", Polarity.AVOID, "sodium"),
        CareDirective(4, id, Category.EXERCISE, "Light walk", "", Polarity.PERFORM)
    )
    fun checkIn(number: Int): Pair<DailyLog, List<DirectiveLog>> {
        val severity = listOf(4,4,3,4,3,3,2,2,2,1)
        val i = number - 1
        val delta = when (severity[i].compareTo(severity.getOrNull(i - 1) ?: severity[i])) {
            -1 -> Delta.BETTER
            1 -> Delta.WORSE
            else -> Delta.UNCHANGED
        }
        val reason = mapOf(3 to "Late shift", 7 to "Left tablets at home")[number]
        val dish = mapOf(4 to "tuyo", 8 to "patis")[number]
        val day = DailyLog(number.toLong(), id, episode.dates()[i], severity[i], delta,
            mapOf(4 to "Headache after work", 10 to "Mild headache on waking")[number])
        val actions = buildList {
            fun log(key: Long, status: Status, skip: String? = null, tag: String? = null) {
                add(DirectiveLog(day.id * 10 + key, day.id, key, status, skip, tag))
            }
            log(1, Status.TAKEN)
            if (reason == null) log(2, Status.TAKEN) else log(2, Status.SKIPPED, reason)
            if (dish != null) log(3, Status.LOGGED_EXCEPTION, tag = dish)
            if (number % 2 == 0) log(4, Status.DONE)
        }
        return day to actions
    }
}
