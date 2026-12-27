package com.example.sympal

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.view.View
import android.widget.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.util.Locale

internal class PlanEditor(
    val host: MainActivity, val model: SymPalViewModel,
    private val episode: () -> Episode, diary: Diary? = null
) {
    val form = Form(host)
    private val items = diary?.directives?.toMutableList() ?: mutableListOf()
    private val overrides = diary?.episode?.questionOverrides?.toMutableMap() ?: mutableMapOf()
    private val logged = diary?.entries.orEmpty().filter { it.status != Status.UNLOGGED }
        .groupBy { it.directiveId }.mapValues { (_, logs) ->
            logs.maxOf { log -> diary!!.days.first { it.id == log.dailyLogId }.logDate }
        }
    private val notes = form.field("Doctor’s instructions or prescription", diary?.episode?.instructions.orEmpty())
    private val rows = Form(host, false)
    private val exceptions = Form(host, false)
    private val questions: EditText
    private var parsing = false

    init {
        notes.hint = "Type or paste what your doctor wrote"
        val parse = form.action("Suggest care and questions with AI") {}
        form.heading("Daily care")
        form.addView(rows)
        form.action("+ Add medicine, activity or food restriction") {
            AlertDialog.Builder(host).setItems(arrayOf("Medicine", "Physical activity", "Food restriction")) { _, i ->
                edit(null, listOf(Category.MEDICATION, Category.EXERCISE, Category.FOOD_RESTRICTION)[i])
            }.show()
        }
        form.heading("Check-in questions")
        form.label("For your own visit notes — keep 2–3 short, factual questions about what you noticed.")
        questions = form.field("Every day · one question per line", diary?.episode?.prompts.orEmpty())
        questions.hint = "Did you feel dizzy today?"
        form.addView(exceptions)
        form.action("+ Customize questions for a date") {
            confirmQuestionEdit(host) {
                val e = episode()
                chooseDate(e.createdAt, e.targetVisitDate, localDate().coerceIn(e.createdAt, e.targetVisitDate)) { customize(it) }
            }
        }
        parse.setOnClickListener {
            val input = notes.value()
            if (input.length !in 1..4000) {
                notes.error = "Enter up to 4,000 characters of instructions."
                return@setOnClickListener
            }
            AlertDialog.Builder(host).setMessage("Use artificial intelligence to turn these instructions into a draft you can review?")
                .setNegativeButton("Cancel", null).setPositiveButton("Use AI") { _, _ ->
                    host.lifecycleScope.launch {
                        parsing = true
                        parse.isEnabled = false
                        parse.text = "Reading instructions…"
                        try {
                            val result = model.draftCare(input)
                            if (form.isAttachedToWindow) preview(result)
                        } finally {
                            parsing = false
                            parse.isEnabled = true
                            parse.text = "Suggest care and questions with AI"
                        }
                    }
                }.show()
        }
        refresh()
    }

    private fun preview(draft: Draft) = with(Form(host)) {
        label(draft.source)
        val selected = draft.directives.map { flag("${it.label} ${it.scheduleTime}", true) }
        val prompts = draft.questions.map { flag(it, true) }
        show("Review suggestions", "Add selected") {
            draft.directives.forEachIndexed { i, item ->
                if (selected[i].isChecked) items.add(item.copy(id = recordId()))
            }
            questions.setText((questions.value().lines() + draft.questions.filterIndexed { i, _ ->
                prompts[i].isChecked
            }).filter { it.isNotBlank() }.distinct().joinToString("\n"))
            refresh()
        }
    }

    private fun chooseDate(min: String, max: String, initial: String, chosen: (String) -> Unit) {
        val (y, m, d) = initial.split("-").map(String::toInt)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        DatePickerDialog(host, { _, year, month, day ->
            chosen(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
        }, y, m - 1, d).apply {
            datePicker.minDate = fmt.parse(min)!!.time
            datePicker.maxDate = fmt.parse(max)!!.time
        }.show()
    }

    private fun customize(date: String) = with(Form(host)) {
        val text = field("Questions for this day only", overrides[date] ?: questions.value())
        text.hint = "Leave blank to skip questions this day"
        val reset = flag("Use everyday questions")
        show(date) {
            if (reset.isChecked) overrides.remove(date) else overrides[date] = text.value()
            refresh()
        }
    }

    private fun refresh() {
        rows.removeAllViews()
        items.forEach { item ->
            val whenDue = item.scheduleTime.ifEmpty { if (item.category == Category.MEDICATION) "Choose time" else "" }
            val range = if (item.startsOn.isEmpty() && item.endsOn.isEmpty()) "Every day"
                else "${item.startsOn.ifEmpty { episode().createdAt }} – ${item.endsOn.ifEmpty { episode().targetVisitDate }}"
            rows.action("${item.label}  $whenDue\n$range  ·  Edit") { edit(item, item.category) }
        }
        exceptions.removeAllViews()
        overrides.toSortedMap().forEach { (date, value) ->
            exceptions.action("$date · ${value.ifBlank { "Skip questions" }}") {
                confirmQuestionEdit(host) { customize(date) }
            }
        }
    }

    private fun edit(item: CareDirective?, type: Category) = with(Form(host)) {
        val e = episode()
        val last = logged[item?.id]
        val title = when (type) {
            Category.MEDICATION -> "Medicine and dose"
            Category.FOOD_RESTRICTION -> "Food restriction"
            Category.EXERCISE -> "Activity"
        }
        val name = field(title, item?.label.orEmpty()).apply { isEnabled = last == null }
        var time = item?.scheduleTime.orEmpty()
        if (type == Category.MEDICATION) {
            val picker = action(time.ifEmpty { "Choose dose time" }) {}
            picker.isEnabled = last == null
            picker.setOnClickListener {
                val (hour, minute) = time.ifEmpty { "08:00" }.split(":").map(String::toInt)
                TimePickerDialog(host, { _, h, m ->
                    time = String.format(Locale.US, "%02d:%02d", h, m)
                    picker.text = time
                }, hour, minute, false).show()
            }
            label("Add one entry for each dose time.")
        }
        val keys = model.state.value.catalog.keys.toList()
        val food = if (type == Category.FOOD_RESTRICTION) {
            label("Food category")
            val labels = listOf("Choose category") + keys.map { it.replace('_', ' ') }
            pick(labels, item?.foodCatalogKey?.replace('_', ' ')).apply { isEnabled = last == null }
        } else null
        var from = item?.startsOn ?: if (e.id == 0L) "" else localDate().coerceIn(e.createdAt, e.targetVisitDate)
        var until = item?.endsOn.orEmpty()
        val begin = action("From ${from.ifEmpty { e.createdAt }}") {}
        begin.isEnabled = last == null
        val end = action("Through ${until.ifEmpty { e.targetVisitDate }}") {}
        begin.setOnClickListener {
            chooseDate(e.createdAt, e.targetVisitDate, from.ifEmpty { e.createdAt }) {
                from = it
                begin.text = "From $it"
                if (until.isNotEmpty() && until < it) {
                    until = it
                    end.text = "Through $it"
                }
            }
        }
        end.setOnClickListener {
            chooseDate(last ?: from.ifEmpty { e.createdAt }, e.targetVisitDate, until.ifEmpty { e.targetVisitDate }) {
                until = it
                end.text = "Through $it"
            }
        }
        label(if (last == null) "For one day, choose the same date twice." else "Logged through $last. Adjust the last day here.")
        val remove = if (item != null && last == null) flag("Remove from plan") else null
        show(title, "Done") {
            if (remove?.isChecked == true) items.remove(item)
            else {
                require(name.value().isNotEmpty()) { "Enter the instruction." }
                require(type != Category.MEDICATION || validTime(time)) { "Choose a dose time." }
                require(food == null || food.selectedItemPosition > 0) { "Choose a food category." }
                val updated = CareDirective(item?.id ?: recordId(), e.id, type, name.value(), time,
                    if (food == null) Polarity.PERFORM else Polarity.AVOID,
                    food?.let { keys[it.selectedItemPosition - 1] }, startsOn = from, endsOn = until)
                if (item == null) items.add(updated) else items[items.indexOf(item)] = updated
            }
            refresh()
        }
    }

    fun value(): CarePlan {
        require(!parsing) { "Wait for the suggestions to finish." }
        return CarePlan(notes.value(), questions.value(), overrides.toMap(), items.toList()).also { it.itemsFor(episode()) }
    }
}
