package com.example.sympal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

data class TestState(
    val diary: Diary? = null, val progress: Progress? = null,
    val catalog: Map<String, List<String>> = emptyMap(),
    val message: String = "", val busy: Boolean = false, val pdf: File? = null
)

class SymPalViewModel(app: Application) : AndroidViewModel(app) {
    private val db = DiaryStore(app)
    private val groq = GroqClient()
    private val current = MutableStateFlow(TestState())
    val state = current.asStateFlow()

    init {
        runTask {
            val catalog = foodCatalog(app)
            if (db.read(Marco.id) == null) db.resetDemoState()
            snapshot(TestState(catalog = catalog), "Ready")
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
                before.copy(message = "Action failed (${e.javaClass.simpleName}). Try again.", pdf = null)
            }
        }
    }

    private fun snapshot(state: TestState, message: String): TestState {
        val diary = requireNotNull(db.read(Marco.id))
        return state.copy(diary = diary, progress = diary.progress(diary.days.last().logDate),
            message = message, pdf = null)
    }

    fun resetDemoState() = runTask {
        db.resetDemoState()
        snapshot(it, "Marco · Day 9")
    }

    fun mockDayTen() = runTask {
        val (day, actions) = Marco.checkIn(10)
        db.saveDay(day, actions)
        snapshot(it, "Mock Day 10 saved")
    }

    fun checkIn(severity: Int, doses: Map<Long, Pair<Status, String?>>, walked: Boolean,
                dish: String?, note: String?) = runTask { state ->
        val diary = requireNotNull(state.diary)
        val date = diary.episode.targetVisitDate
        val previous = diary.days.last { it.logDate < date }.symptomSeverity
        val delta = when {
            severity < previous -> Delta.BETTER
            severity > previous -> Delta.WORSE
            else -> Delta.UNCHANGED
        }
        val day = DailyLog(10, Marco.id, date, severity, delta, note)
        val actions = diary.directives.mapNotNull { directive ->
            val id = 100 + directive.id
            when (directive.category) {
                Category.MEDICATION -> {
                    val (status, reason) = doses.getValue(directive.id)
                    require(status == Status.TAKEN || status == Status.SKIPPED)
                    DirectiveLog(id, day.id, directive.id, status, reason)
                }
                Category.EXERCISE -> if (walked) DirectiveLog(id, day.id, directive.id, Status.DONE) else null
                Category.FOOD_RESTRICTION -> dish?.let {
                    require(it in state.catalog[directive.foodCatalogKey].orEmpty())
                    DirectiveLog(id, day.id, directive.id, Status.LOGGED_EXCEPTION, exceptionDishTag = it)
                }
            }
        }
        db.saveDay(day, actions)
        snapshot(state, "Check-in saved")
    }

    fun parse(notes: String) = runTask {
        it.copy(message = groq.parse(notes, it.catalog, Marco.id).json(), pdf = null)
    }

    fun export() = runTask {
        val diary = requireNotNull(it.diary)
        val progress = requireNotNull(it.progress)
        val narrative = groq.summarize(diary, progress)
        val file = BriefPdfGenerator.generate(getApplication(), diary, progress, narrative)
        it.copy(message = narrative.source + " · " + narrative.text, pdf = file)
    }

    fun shared() { current.update { it.copy(pdf = null) } }

    override fun onCleared() = db.close()
}
