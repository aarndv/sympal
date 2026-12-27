package com.example.sympal

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.view.inputmethod.InputMethodManager
import java.util.Calendar
import java.text.DateFormat
import android.text.InputType
import android.view.View
import android.widget.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

internal class Form(val host: MainActivity, padded: Boolean = true) : LinearLayout(host) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    init {
        orientation = VERTICAL
        if (padded) setPadding(dp(18), dp(10), dp(18), dp(18))
    }
    fun heading(title: String) = addView(TextView(host).apply {
        text = title
        textSize = 18f
        setTextColor(0xff111111.toInt())
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(16), 0, dp(6))
    })
    fun action(title: String, primary: Boolean = false, click: () -> Unit): Button {
        val button = Button(host).apply {
            text = title
            isAllCaps = false
            textSize = 15f
            minHeight = dp(46)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setTextColor(if (primary) android.graphics.Color.WHITE else 0xff111111.toInt())
            val shape = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(if (primary) 0xff1a1a1a.toInt() else 0xfff3f3f3.toInt())
                if (!primary) setStroke(dp(1), 0xffd0d0d0.toInt())
            }
            background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22000000), shape, null)
            setOnClickListener { click() }
        }
        addView(button, LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
        return button
    }
    fun label(text: String) = addView(TextView(host).apply {
        this.text = text
        setTextColor(0xff222222.toInt())
        setPadding(0, dp(2), 0, dp(2))
    })
    fun muted(text: String) = addView(TextView(host).apply {
        this.text = text
        textSize = 13f
        setTextColor(0xff5f5f5f.toInt())
        setPadding(0, dp(2), 0, dp(4))
    })
    fun card(block: Form.() -> Unit): Form {
        val box = Form(host, false).apply {
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0xfffafafa.toInt())
                setStroke(dp(1), 0xffd6d6d6.toInt())
            }
            block()
        }
        addView(box, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
            bottomMargin = dp(6)
        })
        return box
    }
    fun field(title: String, initial: String = ""): EditText {
        label(title)
        return EditText(host).apply {
            setText(initial)
            isSaveEnabled = false
            importantForAutofillCompat()
        }.also { addView(it) }
    }
    private fun EditText.importantForAutofillCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 26) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        imeOptions = imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    }
    fun flag(title: String, value: Boolean = false) = CheckBox(host).apply {
        text = title
        isChecked = value
    }.also { addView(it) }

    fun pick(items: List<String>, selected: String? = null) = Spinner(host).apply {
        adapter = ArrayAdapter(host, android.R.layout.simple_spinner_dropdown_item, items)
        setSelection(items.indexOf(selected).coerceAtLeast(0))
    }.also { addView(it) }

    fun options(title: String, items: List<String>, initial: Int = -1): RadioGroup {
        label(title)
        val group = RadioGroup(host).apply { orientation = HORIZONTAL }
        items.forEachIndexed { i, item ->
            val radio = RadioButton(host).apply { id = View.generateViewId(); text = item }
            group.addView(radio)
            if (initial == i) group.check(radio.id)
        }
        addView(group)
        return group
    }

    fun show(title: String, action: String = "Save", save: () -> Unit) {
        val dialog = AlertDialog.Builder(host).setTitle(title)
            .setView(ScrollView(host).also { it.addView(this) })
            .setPositiveButton(action, null).setNegativeButton("Cancel", null).show()
        dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            try {
                save()
                dialog.dismiss()
            } catch (e: IllegalArgumentException) {
                Toast.makeText(host, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }
}

internal fun confirmQuestionEdit(host: MainActivity, onContinue: () -> Unit) {
    AlertDialog.Builder(host)
        .setTitle("Before you edit questions")
        .setMessage("Daily questions are for recording what happened and when to share at your next visit—not for diagnosing or replacing medical advice. Keep them short (2–3 factual questions), unless your doctor asked you to track something specific.")
        .setPositiveButton("Continue") { _, _ -> onContinue() }
        .setNegativeButton("Cancel", null)
        .show()
}

private fun RadioGroup.index() = indexOfChild(findViewById<View>(checkedRadioButtonId))
internal fun EditText.value() = text.toString().trim()
private val scale = (1..5).map { it.toString() }
private val yesNoQuestion = Regex("^(Did|Was|Were|Have|Has)\\b", RegexOption.IGNORE_CASE)
private const val NEW_SYMPTOM_KEY = "New symptom today"
private val symptomExamples = linkedMapOf(
    "Head and face" to listOf("Headache", "Dizziness", "Blurred vision", "Ear pain", "Sore throat"),
    "Chest and breathing" to listOf("Chest pain", "Shortness of breath", "Cough", "Wheezing", "Fast heartbeat"),
    "Stomach and digestion" to listOf("Stomach pain", "Nausea", "Vomiting", "Diarrhea", "Constipation", "Loss of appetite"),
    "Back, muscles, and joints" to listOf("Back pain", "Joint pain", "Muscle aches", "Stiffness", "Swelling"),
    "Skin" to listOf("Itching", "Rash", "Redness", "Dry skin"),
    "Whole body and energy" to listOf("Fever", "Feeling tired", "Chills", "Weakness", "Fainting"),
    "Mood and sleep" to listOf("Trouble sleeping", "Feeling anxious", "Low mood", "Difficulty concentrating"),
    "Urinary" to listOf("Pain when urinating", "Frequent urination", "Lower belly pain")
)

class DebugTestScreen(private val host: MainActivity, private val model: SymPalViewModel,
                      private val notifyTest: (Boolean) -> Unit) : LinearLayout(host) {
    private val headerBar = LinearLayout(host).apply {
        orientation = HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
        setBackgroundColor(android.graphics.Color.WHITE)
        setPadding(dp(18), dp(10), dp(18), dp(10))
    }
    private val headerDivider = View(host).apply {
        setBackgroundColor(0xffe5e5e5.toInt())
    }
    private val column = Form(host)
    private val content = ScrollView(host).apply {
        isFillViewport = true
        setBackgroundColor(android.graphics.Color.WHITE)
        addView(column)
    }
    private val checkInButton = TextView(host).apply {
        text = "+ Check in"
        textSize = 16f
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        gravity = android.view.Gravity.CENTER
        setTextColor(android.graphics.Color.WHITE)
        setPadding(dp(24), dp(10), dp(24), dp(10))
        contentDescription = "Check in"
        background = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33ffffff),
            android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(0xff1a1a1a.toInt())
            }, null
        )
        elevation = 4f * resources.displayMetrics.density
    }
    private val navDivider = View(host).apply {
        setBackgroundColor(0xffe5e5e5.toInt())
    }
    private val navigation = LinearLayout(host).apply {
        orientation = HORIZONTAL
        setBackgroundColor(android.graphics.Color.WHITE)
        setPadding(dp(8), dp(6), dp(8), dp(6))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    init {
        orientation = VERTICAL
        setBackgroundColor(android.graphics.Color.WHITE)
        addView(headerBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(headerDivider, LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(checkInButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(48)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            topMargin = dp(4)
            bottomMargin = dp(8)
        })
        addView(navDivider, LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))
        addView(navigation, LayoutParams(LayoutParams.MATCH_PARENT, dp(58)))
    }

    private var section = 0
    private fun button(label: String, action: () -> Unit) { column.action(label, click = action) }
    private fun modeLabel(e: Episode) = if (e.mode == Mode.POST_VISIT) "After visit" else "Before visit"
    private fun dayStatusLabel(status: DayStatus?) = when (status) {
        DayStatus.COMPLETE -> "Complete"
        DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> "Partial"
        DayStatus.UNLOGGED, null -> "Unlogged"
    }
    private fun deltaLabel(delta: Delta) = when (delta) {
        Delta.BETTER -> "Better"
        Delta.UNCHANGED -> "Unchanged"
        Delta.WORSE -> "Worse"
    }
    private fun entryStatusLabel(status: Status) = when (status) {
        Status.TAKEN -> "Taken"
        Status.SKIPPED -> "Skipped"
        Status.UNLOGGED -> "Unlogged"
        Status.LOGGED_EXCEPTION -> "Exception"
        Status.DONE -> "Done"
    }
    private fun careReminder(title: String, detail: String) {
        column.card {
            addView(TextView(host).apply {
                text = title
                textSize = 13f
                setTextColor(0xff5f5f5f.toInt())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            addView(TextView(host).apply {
                text = detail
                textSize = 15f
                setTextColor(0xff111111.toInt())
                setPadding(0, dp(3), 0, 0)
            })
        }
    }

    private fun openDiaryChooser(state: TestState, current: Episode) {
        val items = listOf("+ Start a new diary") + state.episodes.map {
            "${it.patientName} · ${modeLabel(it)} · ${it.createdAt} · ${it.phase.name.lowercase()}"
        }
        AlertDialog.Builder(host).setTitle("Diaries").setItems(items.toTypedArray()) { _, i ->
            if (i == 0) intake(current)
            else {
                section = 0
                model.open(state.episodes[i - 1].id)
            }
        }.show()
    }

    private fun readinessBar(percent: Int): View {
        val track = FrameLayout(host).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(0xffe5e5e5.toInt())
            }
        }
        val fill = View(host).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(0xff1a1a1a.toInt())
            }
        }
        val row = LinearLayout(host).apply {
            orientation = HORIZONTAL
            val clamped = percent.coerceIn(0, 100)
            if (clamped > 0) addView(fill, LayoutParams(0, LayoutParams.MATCH_PARENT, clamped.toFloat()))
            if (clamped < 100) addView(View(host), LayoutParams(0, LayoutParams.MATCH_PARENT, (100 - clamped).toFloat()))
        }
        track.addView(row, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        return track
    }

    private fun treatmentMapGrid(d: Diary, p: Progress, date: String, active: Boolean) {
        val rowsByDate = d.days.associateBy { it.logDate }
        val allDates = d.episode.dates()
        val visibleDates = if (allDates.size <= 20) allDates else allDates.takeLast(20)
        column.card {
            addView(TextView(host).apply {
                text = "Treatment map"
                textSize = 15f
                setTextColor(0xff111111.toInt())
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            muted("■ Complete   ◧ Partial   □ Unlogged   ·   Tap a day to log or review")
            visibleDates.chunked(5).forEach { week ->
                val row = LinearLayout(host).apply { orientation = HORIZONTAL }
                for (col in 0 until 5) {
                    val day = week.getOrNull(col)
                    if (day == null) {
                        row.addView(View(host), LayoutParams(0, dp(52), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
                        continue
                    }
                    val status = p.map[day] ?: DayStatus.UNLOGGED
                    val log = rowsByDate[day]
                    val isFuture = day > date
                    val isToday = day == date
                    val cell = TextView(host).apply {
                        text = "${day.takeLast(5)}\n${if (log != null) "${log.symptomSeverity}/5" else "—"}"
                        textSize = 12f
                        gravity = android.view.Gravity.CENTER
                        val (bg, stroke, fg) = when {
                            isFuture -> Triple(0xfffafafa.toInt(), 0xffe8e8e8.toInt(), 0xffb0b0b0.toInt())
                            status == DayStatus.COMPLETE -> Triple(0xff1a1a1a.toInt(), 0xff1a1a1a.toInt(), android.graphics.Color.WHITE)
                            status == DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> Triple(0xffdcdcdc.toInt(), 0xff444444.toInt(), 0xff111111.toInt())
                            else -> Triple(android.graphics.Color.WHITE, 0xffcccccc.toInt(), 0xff555555.toInt())
                        }
                        setTextColor(fg)
                        if (isToday) setTypeface(typeface, android.graphics.Typeface.BOLD)
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = dp(8).toFloat()
                            setColor(bg)
                            setStroke(dp(if (isToday) 2 else 1), if (isToday) 0xff111111.toInt() else stroke)
                        }
                        if (!isFuture) {
                            setOnClickListener {
                                if (active) checkIn(d, day) else details(d, log)
                            }
                        }
                    }
                    row.addView(cell, LayoutParams(0, dp(52), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
                }
                addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            }
        }
    }

    fun render(state: TestState) {
        headerBar.removeAllViews()
        column.removeAllViews()
        if (state.busy || state.diary == null) {
            headerBar.visibility = GONE
            headerDivider.visibility = GONE
            column.heading(state.message)
            checkInButton.visibility = GONE
            navDivider.visibility = GONE
            navigation.visibility = GONE
            return
        }
        val d = state.diary
        val e = d.episode
        val p = state.progress!!
        val demo = e.id == Marco.id
        val post = e.mode == Mode.POST_VISIT
        val active = e.phase == Phase.ACTIVE
        val date = if (demo) e.targetVisitDate else minOf(localDate(), e.targetVisitDate)

        // Compact monochrome top bar with diary switcher
        headerBar.visibility = VISIBLE
        headerDivider.visibility = VISIBLE
        val titleStack = LinearLayout(host).apply { orientation = VERTICAL }
        titleStack.addView(TextView(host).apply {
            text = "SymPal · ${e.patientName}"
            textSize = 18f
            setTextColor(0xff111111.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        val simulatedTag = if (demoDayOffsetDays > 0) " · Sim $date (+${demoDayOffsetDays}d)" else ""
        titleStack.addView(TextView(host).apply {
            text = "${modeLabel(e)} · Visit ${e.targetVisitDate}" +
                (if (active) "" else " · ${e.phase.name.lowercase()}") + simulatedTag
            textSize = 13f
            setTextColor(0xff5f5f5f.toInt())
        })
        headerBar.addView(titleStack, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        headerBar.addView(Button(host).apply {
            text = "Diaries"
            isAllCaps = false
            textSize = 13f
            minHeight = dp(38)
            minimumWidth = 0
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setTextColor(0xff111111.toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(0xfff3f3f3.toInt())
                setStroke(dp(1), 0xffd0d0d0.toInt())
            }
            setOnClickListener { openDiaryChooser(state, e) }
        }, LayoutParams(LayoutParams.WRAP_CONTENT, dp(38)))

        checkInButton.visibility = if (active && section <= 1) VISIBLE else GONE
        checkInButton.contentDescription = "Check in for $date"
        checkInButton.setOnClickListener { checkIn(d, date) }
        navDivider.visibility = VISIBLE
        navigation.visibility = VISIBLE
        navigation.removeAllViews()
        listOf("Today", "Plan", "Brief", "More").forEachIndexed { i, title ->
            val tab = Button(host).apply {
                text = title
                isAllCaps = false
                textSize = 14f
                contentDescription = "$title tab"
                setTextColor(if (i == section) android.graphics.Color.WHITE else 0xff333333.toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(if (i == section) 0xff1a1a1a.toInt() else 0xfff3f3f3.toInt())
                    if (i != section) setStroke(dp(1), 0xffdcdcdc.toInt())
                }
                setOnClickListener { section = i; render(model.state.value) }
            }
            navigation.addView(tab, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }

        if (state.message.isNotBlank() && state.message != "Ready") {
            column.muted(state.message)
        }

        if (section == 0) {
            // Follow-up readiness card
            column.card {
                val topRow = LinearLayout(host).apply { orientation = HORIZONTAL }
                topRow.addView(TextView(host).apply {
                    text = "Follow-up readiness"
                    textSize = 15f
                    setTextColor(0xff111111.toInt())
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
                topRow.addView(TextView(host).apply {
                    text = "${p.readiness}%"
                    textSize = 15f
                    setTextColor(0xff111111.toInt())
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
                addView(topRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                addView(readinessBar(p.readiness), LayoutParams(LayoutParams.MATCH_PARENT, dp(8)).apply {
                    topMargin = dp(8)
                    bottomMargin = dp(8)
                })
                val summary = buildString {
                    append("${d.days.size} of ${p.map.size} days logged")
                    if (post) append("   ·   ${p.taken} of ${p.due} doses taken")
                }
                muted(summary)
                if (active && post && date == e.createdAt) {
                    val todayLog = d.days.find { it.logDate == date }
                    val hasMedsToday = d.directives.any { it.category == Category.MEDICATION && it.applies(date) }
                    val loggedMeds = d.entries.count { it.dailyLogId == todayLog?.id && it.status != Status.UNLOGGED }
                    if (todayLog != null && hasMedsToday && loggedMeds == 0 &&
                        todayLog.responses.isEmpty() && todayLog.anomalyNote.isNullOrBlank()) {
                        label("Baseline logged · tap + Check in to record today's doses.")
                    }
                }
            }

            // Interactive bounded Treatment Map grid
            treatmentMapGrid(d, p, date, active)
            if (e.dates().size > 20) {
                button("All dates & history") {
                    val rows = d.days.associateBy { it.logDate }
                    val dates = e.dates().filter { it <= date }.reversed()
                    val labels = dates.map { day ->
                        val log = rows[day]
                        "$day · " + if (log == null) "Unlogged" else "${log.symptomSeverity}/5 · ${dayStatusLabel(p.map[day])}"
                    }
                    AlertDialog.Builder(host).setTitle("History").setItems(labels.toTypedArray()) { _, i ->
                        if (active) checkIn(d, dates[i]) else details(d, rows[dates[i]])
                    }.show()
                }
            }

            // Post-visit daily care reminders & alert control
            if (post) {
                val guidance = d.directives.filter { it.applies(date) &&
                    it.category in listOf(Category.FOOD_RESTRICTION, Category.EXERCISE) }
                if (guidance.isNotEmpty()) column.heading("Today's care reminders")
                guidance.forEach { directive ->
                    when (directive.category) {
                        Category.FOOD_RESTRICTION -> {
                            val examples = state.catalog[directive.foodCatalogKey].orEmpty()
                            val reminder = if (examples.isEmpty()) directive.label
                                else "${directive.label}\nExamples · ${examples.joinToString(", ")}"
                            careReminder("Food reminder", reminder)
                        }
                        Category.EXERCISE -> {
                            careReminder("Planned activity", directive.label)
                        }
                        else -> Unit
                    }
                }
                if (demo) button("Preview check-in alert") { notifyTest(false) }
                else if (active) button(if (e.reminderTime == null) "Set daily alert"
                    else "Daily alert · ${e.reminderTime} · Change") {
                    val time = e.reminderTime ?: "19:00"
                    TimePickerDialog(host, { _, hour, minute ->
                        host.enable(String.format(java.util.Locale.US, "%02d:%02d", hour, minute))
                    }, time.take(2).toInt(), time.takeLast(2).toInt(), false).show()
                }
            }
        } else if (section == 1) {
            if (post) {
                column.heading("Care plan")
                column.card {
                    if (e.instructions.isNotBlank()) label(e.instructions)
                    if (d.directives.isEmpty()) muted("No medications or daily reminders added yet.")
                    d.directives.sortedBy { it.scheduleTime }.forEach {
                        label("• ${it.label} ${it.scheduleTime}  ·  ${it.startsOn.ifEmpty { e.createdAt }} to ${it.endsOn.ifEmpty { e.targetVisitDate }}")
                    }
                }
                if (active) {
                    column.action("Edit care and questions", true) {
                        val editor = PlanEditor(host, model, { e }, d)
                        editor.form.show("Your care plan") { model.updatePlan(editor.value()) }
                    }
                    if (!demo) button("Reminders · ${e.reminderTime ?: "off"}") {
                        with(Form(host)) {
                            val time = field("Daily check-in time (HH:mm). Clear to turn off all reminders.", e.reminderTime ?: "19:00")
                            label("Includes medication reminders at each saved dose time.")
                            show("Reminders") {
                                require(time.value().isEmpty() || validTime(time.value())) { "Use HH:mm." }
                                if (time.value().isEmpty()) model.reminders(null) else host.enable(time.value())
                            }
                        }
                    }
                }
            }

            column.heading("Daily check-in questions")
            column.card {
                val activeQs = e.questionsOn(date)
                if (activeQs.isEmpty()) muted("No daily questions set.")
                activeQs.forEach { label("• $it") }
            }
            if (active) {
                button("Tailor daily questions") {
                    d.symptoms.firstOrNull()?.let { profile ->
                        tailorDailyQuestions(QuestionContext(profile.symptomName, profile.typicalFrequency,
                            profile.knownTriggers, profile.remediesTried, e.visitQuestions, e.prompts)) { lines ->
                            model.updatePlan(CarePlan(e.instructions, lines, e.questionOverrides, d.directives))
                        }
                    }
                }
                if (!post) {
                    column.action("Edit daily questions", true) {
                        confirmQuestionEdit(host) {
                            with(Form(host)) {
                                val input = field("Every day · one question per line", e.prompts)
                                show("Daily questions") { model.updatePlan(CarePlan(questions = input.value())) }
                            }
                        }
                    }
                    if (!demo) button("Continue after your visit") {
                        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                        val minIso = maxOf(e.createdAt, d.days.lastOrNull()?.logDate ?: e.createdAt)
                        val initialIso = maxOf(localDate(), e.targetVisitDate, minIso)
                        val (y, m, day) = initialIso.split("-").map(String::toInt)
                        DatePickerDialog(host, { _, year, month, dayOfMonth ->
                            val nextVisit = String.format(java.util.Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                            val upgraded = e.copy(mode = Mode.POST_VISIT, targetVisitDate = nextVisit)
                            val editor = PlanEditor(host, model, { upgraded }, d.copy(episode = upgraded))
                            editor.form.show("After-visit care plan") {
                                model.transitionToPostVisit(nextVisit, editor.value())
                            }
                        }, y, m - 1, day).apply {
                            datePicker.minDate = fmt.parse(minIso)!!.time
                            setTitle("Next follow-up visit date")
                        }.show()
                    }
                }
            }

            column.heading("Symptom profile & visit questions")
            column.card {
                d.symptoms.forEach {
                    label("${it.symptomName} since ${it.onsetDate} · ${it.typicalFrequency}")
                    if (it.knownTriggers.isNotBlank()) muted("Triggers · ${it.knownTriggers}")
                    if (it.remediesTried.isNotBlank()) muted("Tried · ${it.remediesTried}")
                }
                if (e.visitQuestions.isNotBlank()) label("Visit questions · ${e.visitQuestions}")
                else muted("No questions for your visit added yet.")
            }
            if (active && !demo) button("Edit symptom details & visit questions") {
                val profile = d.symptoms.firstOrNull()
                with(Form(host)) {
                    val triggers = field("What seems to bring it on?", profile?.knownTriggers.orEmpty())
                    val remedies = field("What have you tried?", profile?.remediesTried.orEmpty())
                    val questions = field("What would you like to ask at your visit?", e.visitQuestions)
                    show("Symptom details") {
                        model.updateDetails(questions.value(), triggers.value(), remedies.value())
                    }
                }
            }
        } else if (section == 2) {
            column.heading("Visit brief")
            column.card {
                addView(TextView(host).apply {
                    text = "Patient-Reported Regimen and Logs"
                    textSize = 15f
                    setTextColor(0xff111111.toInt())
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
                muted("${e.patientName} · ${modeLabel(e)} · ${e.createdAt} to ${e.closedAt ?: e.targetVisitDate}")
                label("Check-ins · ${d.days.size} of ${p.map.size} days logged")
                label("Follow-up readiness · ${p.readiness}%")
                if (post) {
                    val adherenceText = p.adherence?.let { "$it% (${p.taken} of ${p.due} doses)" } ?: "No doses due yet"
                    label("Medication adherence · $adherenceText")
                }
                d.days.lastOrNull()?.let { latest ->
                    label("Latest check-in · ${latest.logDate} (${latest.symptomSeverity}/5 · ${deltaLabel(latest.symptomDelta)})")
                }
                if (e.visitQuestions.isNotBlank()) muted("Visit questions · ${e.visitQuestions}")
            }
            column.action("Generate & share PDF", true) { model.export(false) }
            button("Share PDF with AI summary") {
                AlertDialog.Builder(host).setMessage("Use artificial intelligence to draft a short summary from your totals and dated notes?")
                    .setPositiveButton("Use AI") { _, _ -> model.export(true) }.setNegativeButton("Cancel", null).show()
            }
        } else {
            column.heading("Diaries")
            button("Start a new diary") { intake(e) }
            button("Switch diary or review archive") { openDiaryChooser(state, e) }
            column.heading(if (demo) "Demo tools" else "Manage diary")
            if (!demo) {
                if (active) button("Complete diary") { model.phase(Phase.COMPLETED) }
                if (e.phase != Phase.ARCHIVED) button("Archive diary") { model.phase(Phase.ARCHIVED) }
                if (!active) button("Reopen diary") { model.phase(Phase.ACTIVE) }
            } else {
                button("Reset Marco Seed (Day 9)") { model.resetDemoState() }
                button("Log Mock Day 10 Check-In") { model.mockDayTen() }
                button("Test Notification Now") { notifyTest(false) }
                button("Schedule medication test in 1 minute") { notifyTest(true) }
            }
            column.heading("Testing & AI")
            button("Simulate next day (+1 day)") { model.simulateNextDay() }
            if (demoDayOffsetDays > 0) {
                button("Reset simulated date (today)") { model.resetSimulatedDate() }
            }
            button("AI API key") {
                with(Form(host)) {
                    val key = field("API key for this device. Clear to reset.")
                    key.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    show("AI settings") { model.key(key.value()) }
                }
            }
        }
        content.scrollTo(0, 0)
    }

    private fun loadingScreen(message: String): Dialog {
        val panel = LinearLayout(host).apply {
            orientation = VERTICAL
            gravity = android.view.Gravity.CENTER
            setBackgroundColor(android.graphics.Color.WHITE)
            addView(ProgressBar(host), LayoutParams(dp(44), dp(44)).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
            })
            addView(TextView(host).apply {
                text = message
                textSize = 20f
                gravity = android.view.Gravity.CENTER
                setTextColor(0xff111111.toInt())
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(24)
                marginStart = dp(24)
                marginEnd = dp(24)
            })
        }
        return Dialog(host, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen).apply {
            setContentView(panel)
            setCancelable(false)
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            show()
        }
    }

    private fun tailorDailyQuestions(context: QuestionContext, onUse: (String) -> Unit) {
        fun review(draft: QuestionDraft) {
            with(Form(host)) {
                label("${draft.source} · These questions appear in each daily check-in.")
                val fields = draft.questions.mapIndexed { index, question ->
                    field("Question ${index + 1}", question)
                }
                show("Review daily questions", "Use questions") {
                    val selected = fields.map { it.value() }
                    require(selected.size in 2..3 && selected.distinct().size == selected.size &&
                        selected.all { it.length in 3..120 }) {
                        "Keep two or three short, different daily questions."
                    }
                    onUse(selected.joinToString("\n"))
                }
            }
        }
        if (!model.hasGroqKey()) {
            review(localDailyQuestions(context))
            return
        }
        AlertDialog.Builder(host).setTitle("Customize daily check-in")
            .setMessage("Use artificial intelligence to suggest two short daily check-in questions from your symptom details and visit questions? You can review and edit them before saving.")
            .setPositiveButton("Use AI") { _, _ ->
                val loading = loadingScreen("Personalizing your daily check-in…")
                host.lifecycleScope.launch {
                    try {
                        val draft = model.draftDailyQuestions(context)
                        loading.dismiss()
                        if (!host.isFinishing) review(draft)
                    } finally {
                        loading.dismiss()
                    }
                }
            }
            .setNegativeButton("Use standard questions") { _, _ -> review(localDailyQuestions(context)) }
            .show()
    }

    private fun intake(current: Episode) {
        val visit = Form(host)
        val symptoms = Form(host)
        val today = Calendar.getInstance().apply { timeInMillis = appNowMillis() }
        val start = today.clone() as Calendar
        var appointment: Calendar? = null
        var onset: Calendar? = null
        fun Calendar.iso() = localDate(timeInMillis)
        fun Calendar.display() = DateFormat.getDateInstance(DateFormat.MEDIUM).format(time)

        fun Form.choice(title: String, action: Button.() -> Unit) = Button(host).apply {
            text = title
            isAllCaps = false
            setOnClickListener { action() }
        }.also { addView(it) }

        fun datePicker(initial: Calendar, min: Calendar? = null, max: Calendar? = null,
                       selected: (Calendar) -> Unit) {
            val picker = DatePickerDialog(host, { _, year, month, day ->
                selected(Calendar.getInstance().apply { set(year, month, day) })
            }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH))
            min?.let { picker.datePicker.minDate = it.timeInMillis }
            max?.let { picker.datePicker.maxDate = it.timeInMillis }
            picker.show()
        }

        val name = visit.field("Who is this diary for?", current.patientName.takeUnless { current.id == Marco.id }.orEmpty())
        name.hint = "Your name"
        name.setSingleLine()
        val purpose = visit.options("What would you like to do?",
            listOf("Track symptoms before a visit", "Follow a care plan after a visit")).apply {
            orientation = LinearLayout.VERTICAL
        }
        visit.label("When is your next visit?")
        fun Button.pickVisit(done: () -> Unit = {}) {
            datePicker(appointment ?: today, min = start) {
                appointment = it
                text = it.display()
                done()
            }
        }
        val endButton = visit.choice("Choose visit date") { pickVisit() }
        visit.choice("Start today · ${start.display()}") {
            datePicker(start, max = today) {
                start.timeInMillis = it.timeInMillis
                text = "Start on ${it.display()}"
                if (appointment?.let { date -> date.iso() < start.iso() } == true) {
                    appointment = null
                    endButton.text = "Choose visit date"
                }
            }
        }

        val symptom = symptoms.field("What are you feeling?").apply {
            hint = "e.g., throbbing headache and dizziness"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 2
            maxLines = 3
            setHorizontallyScrolling(false)
            gravity = android.view.Gravity.TOP
        }
        symptoms.action("Browse examples by area or feeling") {
            val areas = symptomExamples.keys.toTypedArray()
            AlertDialog.Builder(host).setTitle("What area or feeling is it related to?").setItems(areas) { _, area ->
                AlertDialog.Builder(host).setTitle(areas[area])
                    .setItems(symptomExamples.getValue(areas[area]).toTypedArray()) { _, index ->
                        symptom.setText(symptomExamples.getValue(areas[area])[index])
                        symptom.setSelection(symptom.text.length)
                    }.show()
            }.show()
        }
        symptoms.label("When did it begin?")
        val onsetButton = symptoms.choice("Choose a date") {
            val choices = arrayOf(if (start.iso() == today.iso()) "Today" else "On ${start.display()}",
                if (start.iso() == today.iso()) "Yesterday" else "The day before", "Pick a date")
            fun select(date: Calendar) {
                onset = date
                text = date.display()
            }
            AlertDialog.Builder(host).setItems(choices) { _, index ->
                if (index == 2) datePicker(onset ?: start, max = start, selected = ::select)
                else select((start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -index) })
            }.show()
        }
        val frequency = symptoms.field("How often has this happened?").apply {
            hint = "For example, a few times this week"
            setSingleLine()
        }
        symptoms.action("See common answers") {
            val answers = arrayOf("Just once", "Once in a while", "A few times a week",
                "About once a day", "Several times a day", "Most of the time", "I'm not sure yet")
            AlertDialog.Builder(host).setTitle("How often has this happened?")
                .setItems(answers) { _, index -> frequency.setText(answers[index]) }.show()
        }
        val severity = symptoms.options("How strong is it?   1 = mild, 5 = severe", scale)
        val extra = symptoms.flag("Add details for your doctor (optional)")
        val details = Form(host, false).apply { visibility = View.GONE }
        symptoms.addView(details)
        val triggers = details.field("What seems to bring it on?")
        val remedies = details.field("What have you tried?")
        val questions = details.field("What would you like to ask at your visit?").apply {
            hint = "e.g., Does sleep affect my headaches?"
        }
        extra.setOnCheckedChangeListener { _, checked ->
            details.visibility = if (checked) View.VISIBLE else View.GONE
            val hasDetails = listOf(triggers, remedies, questions).any { it.value().isNotBlank() }
            extra.text = if (!checked && hasDetails) "Add details for your doctor (entered)"
                else "Add details for your doctor (optional)"
        }

        fun post() = purpose.index() == 1
        val editor = PlanEditor(host, model, {
            Episode(0, name.value(), Mode.POST_VISIT, appointment!!.iso(), questions.value(), start.iso())
        })
        val pages = ViewFlipper(host).apply {
            addView(ScrollView(host).apply { addView(visit) })
            addView(ScrollView(host).apply { addView(symptoms) })
            addView(ScrollView(host).apply { addView(editor.form) })
            setMeasureAllChildren(false)
        }
        val dialog = AlertDialog.Builder(host).setTitle("Your visit").setView(pages)
            .setNegativeButton("Cancel", null).setPositiveButton("Next", null).show()
        dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val next = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val back = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
        fun page(index: Int) {
            host.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(pages.windowToken, 0)
            val count = if (post()) 3 else 2
            pages.displayedChild = if (post() && index > 0) 3 - index else index
            val titles = if (post()) listOf("Your visit", "Your care plan", "Your symptoms")
                else listOf("Your visit", "Your symptoms")
            dialog.setTitle("${index + 1} of $count · ${titles[index]}")
            next.text = if (index + 1 < count) "Next" else "Start diary"
            back.text = if (index == 0) "Cancel" else "Back"
        }
        purpose.setOnCheckedChangeListener { _, _ -> page(0) }
        back.setOnClickListener {
            when {
                pages.displayedChild == 0 -> dialog.dismiss()
                pages.displayedChild == 1 && post() -> page(1)
                else -> page(0)
            }
        }
        fun advance() {
            if (onset?.let { it.iso() > start.iso() } == true) {
                onset = null
                onsetButton.text = "Choose a date"
            }
            page(1)
        }
        fun hint(text: String) = Toast.makeText(host, text, Toast.LENGTH_SHORT).show()
        next.setOnClickListener {
            if (pages.displayedChild == 0) {
                when {
                    name.value().isEmpty() -> { name.error = "Enter your name"; name.requestFocus() }
                    purpose.index() < 0 -> hint("Choose what you want to track.")
                    appointment == null -> endButton.pickVisit(::advance)
                    else -> advance()
                }
            } else if (pages.displayedChild == 2) {
                try {
                    editor.value()
                    page(2)
                } catch (ex: IllegalArgumentException) {
                    hint(ex.message.orEmpty())
                }
            } else {
                when {
                    symptom.value().isBlank() -> { symptom.error = "Tell us what you're feeling."; symptom.requestFocus() }
                    onset == null -> onsetButton.performClick()
                    frequency.value().isBlank() -> { frequency.error = "Tell us how often it happens."; frequency.requestFocus() }
                    severity.index() < 0 -> hint("Choose a number from 1 to 5.")
                    else -> {
                        val plan = try {
                            if (post()) editor.value() else CarePlan()
                        } catch (ex: IllegalArgumentException) {
                            hint(ex.message.orEmpty())
                            return@setOnClickListener
                        }
                        fun finishIntake(finalPlan: CarePlan) {
                            section = 0
                            val loading = loadingScreen("Creating your personalized diary…")
                            model.create(name.value(), Mode.entries[purpose.index()], start.iso(),
                                appointment!!.iso(), questions.value(), symptom.value(), onset!!.iso(),
                                frequency.value(), triggers.value(), remedies.value(),
                                severity.index() + 1, finalPlan)
                            dialog.dismiss()
                            host.lifecycleScope.launch {
                                try { model.state.first { !it.busy } }
                                finally { loading.dismiss() }
                            }
                        }
                        if (post() && plan.questions.isNotBlank()) {
                            finishIntake(plan)
                        } else {
                            val context = QuestionContext(symptom.value(), frequency.value(),
                                triggers.value(), remedies.value(), questions.value(), plan.questions)
                            tailorDailyQuestions(context) { lines ->
                                finishIntake(plan.copy(questions = lines))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun details(d: Diary, day: DailyLog?) {
        val text = if (day == null) "Unlogged" else buildString {
            appendLine("${day.logDate} · ${day.symptomSeverity}/5 · ${deltaLabel(day.symptomDelta)}")
            d.entries.filter { it.dailyLogId == day.id && it.status in listOf(Status.TAKEN, Status.SKIPPED, Status.UNLOGGED) }.forEach { entry ->
                val label = d.directives.first { it.id == entry.directiveId }.label
                val reason = entry.skipReasonChip?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                appendLine("$label · ${entryStatusLabel(entry.status)}$reason")
            }
            day.responses.forEach { (q, answer) -> appendLine("$q $answer") }
            append(day.anomalyNote.orEmpty())
        }
        AlertDialog.Builder(host).setMessage(text).setPositiveButton("Close", null).show()
    }

    private fun checkIn(d: Diary, date: String) = with(Form(host)) {
        val day = d.days.find { it.logDate == date }
        val previous = d.entries.filter { it.dailyLogId == day?.id }.associateBy { it.directiveId }
        val severity = options(d.symptoms.firstOrNull()?.symptomName ?: "Severity", scale,
            (day?.symptomSeverity ?: 0) - 1)
        val answers = mutableMapOf<Long, () -> Answer?>()
        val applicable = d.directives.filter { it.applies(date) }.sortedBy { it.scheduleTime }
        val due = applicable.filter {
            it.category == Category.MEDICATION && (date < localDate() || it.scheduleTime <= localTime() &&
                date == localDate()) && previous[it.id]?.status in listOf(null, Status.UNLOGGED)
        }
        val dueChoices = mutableListOf<RadioGroup>()
        if (due.size >= 3) {
            addView(Button(host).apply {
                text = "Mark ${due.size} unlogged doses due as taken"
                isAllCaps = false
                setOnClickListener {
                    dueChoices.filter { it.index() == 2 }.forEach { it.check(it.getChildAt(0).id) }
                }
            })
        }
        applicable.forEach { item ->
            val old = previous[item.id]
            when (item.category) {
                Category.MEDICATION -> {
                    val statuses = listOf(Status.TAKEN, Status.SKIPPED, Status.UNLOGGED)
                    val choice = options("${item.label} · ${item.scheduleTime}", listOf("Taken", "Skipped", "Later"),
                        statuses.indexOf(old?.status ?: Status.UNLOGGED))
                    if (item in due) dueChoices.add(choice)
                    val reasons = listOf("Reason (optional)", "Forgot", "Away from home", "Late shift", "Other")
                    val reason = pick((reasons + listOfNotNull(old?.skipReasonChip)).distinct(), old?.skipReasonChip)
                    fun toggle() { reason.visibility = if (choice.index() == 1) View.VISIBLE else View.GONE }
                    toggle()
                    choice.setOnCheckedChangeListener { _, _ -> toggle() }
                    answers[item.id] = { Answer(statuses[choice.index()],
                        reason.selectedItem.toString().takeIf { reason.selectedItemPosition > 0 }) }
                }
                Category.EXERCISE, Category.FOOD_RESTRICTION -> Unit
            }
        }
        val prompts = (d.episode.questionsOn(date) + (day?.responses.orEmpty().keys - NEW_SYMPTOM_KEY)).distinct()
        val responses = mutableMapOf<String, () -> String>()
        prompts.forEach { q ->
            val previousAnswer = day?.responses?.get(q).orEmpty()
            val quickAnswers = listOf("Yes", "No", "Not sure")
            if (yesNoQuestion.containsMatchIn(q) &&
                (previousAnswer.isBlank() || previousAnswer in quickAnswers)) {
                val choice = options(q, quickAnswers, quickAnswers.indexOf(previousAnswer))
                responses[q] = { quickAnswers.getOrNull(choice.index()).orEmpty() }
            } else {
                val answer = field(q, previousAnswer).apply {
                    hint = if (q.startsWith("When ", ignoreCase = true)) "e.g., This morning, 3:00 PM, or Not today"
                        else "Type your answer"
                }
                responses[q] = { answer.value() }
            }
        }
        val previousNewSymptom = day?.responses?.get(NEW_SYMPTOM_KEY).orEmpty()
        val hasNewSymptom = flag("I'm feeling a new symptom today", previousNewSymptom.isNotBlank())
        val newSymptomBox = Form(host, false).apply {
            visibility = if (hasNewSymptom.isChecked) View.VISIBLE else View.GONE
        }
        addView(newSymptomBox)
        val newSymptomField = newSymptomBox.field("What new symptom are you feeling?", previousNewSymptom).apply {
            hint = "e.g., dizziness or nausea"
            setSingleLine()
        }
        newSymptomBox.action("Browse examples by area or feeling") {
            val areas = symptomExamples.keys.toTypedArray()
            AlertDialog.Builder(host).setTitle("What area or feeling is it related to?").setItems(areas) { _, area ->
                AlertDialog.Builder(host).setTitle(areas[area])
                    .setItems(symptomExamples.getValue(areas[area]).toTypedArray()) { _, index ->
                        val picked = symptomExamples.getValue(areas[area])[index]
                        val existing = newSymptomField.value()
                        val updated = if (existing.isBlank()) picked else "$existing, $picked"
                        newSymptomField.setText(updated)
                        newSymptomField.setSelection(newSymptomField.text.length)
                    }.show()
            }.show()
        }
        hasNewSymptom.setOnCheckedChangeListener { _, checked ->
            newSymptomBox.visibility = if (checked) View.VISIBLE else View.GONE
        }
        responses[NEW_SYMPTOM_KEY] = {
            if (hasNewSymptom.isChecked) newSymptomField.value() else ""
        }
        val note = field("Note (optional)", day?.anomalyNote.orEmpty())
        show(date) {
            require(severity.index() >= 0) { "Choose a severity." }
            val values = answers.mapNotNull { (id, read) -> read()?.let { id to it } }.toMap()
            model.checkIn(date, severity.index() + 1, values, note.value(),
                responses.mapValues { it.value() }.filterValues { it.isNotBlank() })
        }
    }
}
