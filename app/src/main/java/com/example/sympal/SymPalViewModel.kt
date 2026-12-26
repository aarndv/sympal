package com.example.sympal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

data class TestState(
    val diary: Diary? = null, val progress: Progress? = null,
    val currentDate: String = localDate(), val episodes: List<Episode> = emptyList(), val draft: Draft? = null,
    val catalog: Map<String, List<String>> = emptyMap(),
    val message: String = "", val busy: Boolean = false, val pdf: File? = null
)

class SymPalViewModel(private val app: Application) : AndroidViewModel(app) {
    private val storage = lazy { DiaryStore(app) }
    private val db by storage
    private val selection = app.getSharedPreferences("selection", 0)
    private val current = MutableStateFlow(TestState())
    val state = current.asStateFlow()
    private fun client() = GroqClient(Secrets.read(app, "groq") ?: BuildConfig.GROQ_API_KEY)

    init {
        runTask {
            File(app.cacheDir, "briefs").listFiles()?.filter {
                it.lastModified() < System.currentTimeMillis() - 3600000
            }?.forEach { it.delete() }
            if (db.read(Marco.id) == null) db.resetDemoState()
            snapshot(it.copy(catalog = foodCatalog(app)), "Ready", selection.getLong("id", Marco.id))
        }
    }

    private fun runTask(action: suspend (TestState) -> TestState) {
        val before = current.value
        if (before.busy) return
        current.value = before.copy(busy = true, message = "Working…", pdf = null)
        viewModelScope.launch {
            current.value = try {
                withContext(Dispatchers.IO) { action(before) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = if (e is IllegalArgumentException)
                    "Check the dates, times and care entries for duplicates or missing values."
                else "Action failed (${e.javaClass.simpleName}). Try again."
                before.copy(message = message, pdf = null)
            }
        }
    }

    private fun snapshot(state: TestState, message: String, id: Long = state.diary!!.episode.id): TestState {
        val diary = db.read(id) ?: requireNotNull(db.read(Marco.id))
        selection.edit().putLong("id", diary.episode.id).apply()
        val alerts = runCatching { Reminders.refresh(app, db) }
        return state.copy(diary = diary, progress = diary.currentProgress(), episodes = db.episodes(),
            message = if (alerts.isSuccess) message else "$message · Check alarm settings",
            draft = null, pdf = null)
    }

    fun refreshClock() {
        val before = current.value
        if (before.busy || before.diary == null) return
        val progress = before.diary.currentProgress()
        current.value = before.copy(progress = progress, currentDate = localDate())
    }

    fun open(id: Long) = runTask { snapshot(it, "Episode opened", id) }

    fun create(name: String, mode: Mode, start: String, end: String, questions: String,
               symptom: String, onset: String, frequency: String, triggers: String, remedies: String,
               baseline: Int) = runTask {
        val id = recordId()
        val episode = Episode(id, name.trim(), mode, end, questions, start)
        require(start <= localDate() && onset <= start && symptom.isNotBlank() && frequency.isNotBlank())
        episode.copy(createdAt = onset, targetVisitDate = start).dates()
        val profile = SymptomProfile(recordId(), id, symptom, onset, frequency, triggers, remedies)
        db.startDiary(episode, profile, baseline)
        snapshot(it, "Baseline saved", id)
    }

    fun phase(phase: Phase) = runTask {
        db.changePhase(it.diary!!.episode.id, phase)
        snapshot(it, "Episode ${phase.name.lowercase()}")
    }

    fun reminders(time: String?) = runTask {
        db.reminders(it.diary!!.episode.id, time)
        snapshot(it, "Reminder settings saved")
    }

    fun resetDemoState() = runTask {
        db.resetDemoState()
        snapshot(it, "Marco · Day 9", Marco.id)
    }

    fun mockDayTen() = runTask {
        val (day, actions) = Marco.checkIn(10)
        db.saveDay(day, actions)
        snapshot(it, "Mock Day 10 saved", Marco.id)
    }

    fun checkIn(date: String, severity: Int, answers: Map<Long, Answer>, note: String) = runTask {
        val (day, actions) = it.diary!!.checkIn(date, severity, answers, note)
        db.saveDay(day, actions)
        snapshot(it, "Check-in saved · $date")
    }

    fun parse(notes: String) = runTask {
        val draft = client().parse(notes, it.catalog, it.diary!!.episode.id)
        it.copy(message = draft.json(), draft = draft, pdf = null)
    }

    fun confirm(items: List<CareDirective>, start: String, fromDraft: Boolean) = runTask {
        val prompts = if (fromDraft) it.draft?.questions.orEmpty() else emptyList()
        db.confirm(it.diary!!.episode.id, Draft(items, prompts, "Reviewed"), start)
        snapshot(it, "Care plan saved")
    }

    fun key(value: String) = runTask {
        require(value.isBlank() || value.matches(Regex("gsk_[A-Za-z0-9_-]+")))
        Secrets.save(app, "groq", value)
        it.copy(message = "Groq settings saved")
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
