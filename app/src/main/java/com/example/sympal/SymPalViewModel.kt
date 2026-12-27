package com.example.sympal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

data class TestState(
    val diary: Diary? = null, val progress: Progress? = null,
    val currentDate: String = localDate(), val episodes: List<Episode> = emptyList(),
    val catalog: Map<String, List<String>> = emptyMap(),
    val message: String = "", val busy: Boolean = false, val pdf: File? = null
)

class SymPalViewModel(private val app: Application) : AndroidViewModel(app) {
    private val storage = lazy { DiaryStore(app) }
    private val db by storage
    private val selection = app.getSharedPreferences("selection", 0)
    private val current = MutableStateFlow(TestState())
    val state = current.asStateFlow()
    private val taskMutex = Mutex()
    @Volatile private var pendingAdaptation: Job? = null
    private fun client() = GroqClient(Secrets.read(app, "groq") ?: BuildConfig.GROQ_API_KEY)

    init {
        runTask {
            File(app.cacheDir, "briefs").listFiles()?.filter {
                it.lastModified() < System.currentTimeMillis() - 3600000
            }?.forEach { it.delete() }
            db.ensureDemoState()
            snapshot(it.copy(catalog = foodCatalog(app)), "Ready", selection.getLong("id", DemoDiary.id))
        }
    }

    private fun runTask(action: suspend (TestState) -> TestState) {
        viewModelScope.launch {
            taskMutex.withLock {
                val before = current.value
                current.value = before.copy(busy = true, message = "Working…", pdf = null)
                current.value = try {
                    withContext(Dispatchers.IO) { action(before) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val message = if (e is IllegalArgumentException)
                        "Check the dates, times and care entries for duplicates or missing values."
                    else "Something went wrong. Try again."
                    before.copy(message = message, pdf = null)
                }
            }
        }
    }

    private fun snapshot(state: TestState, message: String, id: Long = state.diary!!.episode.id): TestState {
        val diary = db.read(id) ?: requireNotNull(db.read(DemoDiary.id))
        selection.edit().putLong("id", diary.episode.id).apply()
        val alerts = runCatching { Reminders.refresh(app, db) }
        return state.copy(diary = diary, progress = diary.currentProgress(), currentDate = localDate(),
            episodes = db.episodes(),
            message = if (alerts.isSuccess) message else "$message · Check alarm settings",
            pdf = null)
    }

    fun refreshClock() {
        val before = current.value
        if (before.busy || before.diary == null) return
        val progress = before.diary.currentProgress()
        current.value = before.copy(progress = progress, currentDate = localDate())
    }

    fun open(id: Long) = runTask { snapshot(it, "Diary opened", id) }

    fun create(name: String, mode: Mode, start: String, end: String, questions: String,
               symptom: String, onset: String, frequency: String, triggers: String, remedies: String,
               baseline: Int, plan: CarePlan = CarePlan()) = runTask {
        val id = recordId()
        val episode = Episode(id, name.trim(), mode, end, questions, start, instructions = plan.instructions,
            prompts = plan.questions, questionOverrides = plan.overrides)
        require(start <= localDate() && onset <= start && symptom.isNotBlank() && frequency.isNotBlank())
        episode.copy(createdAt = onset, targetVisitDate = start).dates()
        val profile = SymptomProfile(recordId(), id, symptom, onset, frequency, triggers, remedies)
        db.startDiary(episode, profile, baseline, plan.itemsFor(episode))
        snapshot(it, "Diary started", id)
    }

    fun phase(phase: Phase) = runTask {
        db.changePhase(it.diary!!.episode.id, phase)
        snapshot(it, "Diary ${phase.name.lowercase()}")
    }

    fun reminders(time: String?) = runTask {
        db.reminders(it.diary!!.episode.id, time)
        snapshot(it, "Reminder settings saved")
    }

    fun resetDemoState() = runTask {
        pendingAdaptation?.cancel()
        demoDayOffsetDays = 0
        db.resetDemoState()
        snapshot(it, "${DemoDiary.episode.patientName} · Day 9", DemoDiary.id)
    }

    fun simulateNextDay() {
        viewModelScope.launch {
            pendingAdaptation?.join()
            runTask {
                demoDayOffsetDays += 1
                snapshot(it, "Simulated next day · ${localDate()}")
            }
        }
    }

    fun resetSimulatedDate() = runTask {
        demoDayOffsetDays = 0
        snapshot(it, "Returned to today · ${localDate()}")
    }

    fun mockDayTen() = runTask {
        val (day, actions) = DemoDiary.checkIn(10)
        db.saveDay(day, actions)
        snapshot(it, "Mock Day 10 saved", DemoDiary.id)
    }

    fun checkIn(date: String, severity: Int, answers: Map<Long, Answer>, note: String, responses: Map<String, String>) = runTask {
        val diary = it.diary!!
        val (day, actions) = diary.checkIn(date, severity, answers, note)
        db.saveDay(day.copy(responses = responses), actions)
        val saved = snapshot(it, "Check-in saved · $date")
        val updated = saved.diary
        if (updated != null && hasGroqKey() && updated.episode.phase == Phase.ACTIVE &&
            (responses.isNotEmpty() || note.isNotBlank())) {
            val nextDate = updated.episode.dates().firstOrNull { d -> d > date }
            if (nextDate != null) {
                scheduleAdaptiveQuestions(updated, date, nextDate)
            }
        }
        saved
    }

    private fun scheduleAdaptiveQuestions(diary: Diary, todayDate: String, nextDate: String) {
        pendingAdaptation?.cancel()
        pendingAdaptation = viewModelScope.launch(Dispatchers.IO) {
            val adapted = client().adaptNextDayQuestions(diary, todayDate, nextDate)
            val carried = diary.episode.questionOverrides[todayDate]
            val nextLines = adapted?.questions?.joinToString("\n")
                ?: carried?.takeIf { diary.episode.questionOverrides[nextDate] == null }
                ?: return@launch
            taskMutex.withLock {
                val now = current.value
                if (now.diary?.episode?.id != diary.episode.id) return@withLock
                runCatching {
                    db.setQuestionOverride(diary.episode.id, nextDate, nextLines)
                    val msg = if (adapted != null) "Check-in saved · tomorrow's questions updated" else now.message
                    current.value = snapshot(now, msg, diary.episode.id)
                }
            }
        }
    }

    suspend fun draftCare(notes: String): Draft = withContext(Dispatchers.IO) {
        client().parse(notes, state.value.catalog, 0)
    }

    fun hasGroqKey() = (Secrets.read(app, "groq") ?: BuildConfig.GROQ_API_KEY).isNotBlank()

    suspend fun draftDailyQuestions(context: QuestionContext): QuestionDraft = withContext(Dispatchers.IO) {
        client().suggestDailyQuestions(context)
    }

    fun updatePlan(plan: CarePlan) = runTask {
        db.updatePlan(it.diary!!.episode.id, plan)
        snapshot(it, "Care and questions saved")
    }

    fun updateDetails(visitQuestions: String, triggers: String, remedies: String) = runTask {
        db.updateDetails(it.diary!!.episode.id, visitQuestions, triggers, remedies)
        snapshot(it, "Symptom details saved")
    }

    fun transitionToPostVisit(targetVisitDate: String, plan: CarePlan) = runTask {
        db.transitionToPostVisit(it.diary!!.episode.id, targetVisitDate, plan)
        snapshot(it, "Diary updated for after-visit care")
    }

    fun key(value: String) = runTask {
        require(value.isBlank() || value.matches(Regex("gsk_[A-Za-z0-9_-]+")))
        Secrets.save(app, "groq", value)
        it.copy(message = "AI settings saved")
    }

    fun export(online: Boolean) = runTask {
        val diary = requireNotNull(it.diary)
        val progress = diary.currentProgress()
        val narrative = (if (online) client() else GroqClient("")).summarize(diary, progress)
        val file = BriefPdfGenerator.generate(app, diary, progress, narrative)
        it.copy(message = narrative.source + " · " + narrative.text, pdf = file)
    }

    fun shared() { current.update { it.copy(pdf = null) } }
    override fun onCleared() { if (storage.isInitialized()) db.close() }
}
