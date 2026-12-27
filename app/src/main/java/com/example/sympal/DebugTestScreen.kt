package com.example.sympal

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.view.inputmethod.InputMethodManager
import java.util.Calendar
import java.text.DateFormat
import android.text.InputType
import android.view.View
import android.widget.*

internal class Form(val host: MainActivity, padded: Boolean = true) : LinearLayout(host) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    init {
        orientation = VERTICAL
        if (padded) setPadding(dp(18), dp(10), dp(18), dp(18))
    }
    fun heading(title: String) = addView(TextView(host).apply {
        text = title
        textSize = 19f
        setTextColor(0xff153c3a.toInt())
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(16), 0, dp(6))
    })
    fun action(title: String, primary: Boolean = false, click: () -> Unit): Button {
        val button = Button(host).apply {
            text = title
            isAllCaps = false
            textSize = 16f
            minHeight = dp(48)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextColor(if (primary) android.graphics.Color.WHITE else 0xff134842.toInt())
            val shape = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (primary) 0xff14675e.toInt() else 0xffedf5f3.toInt())
            }
            background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x2814675e), shape, null)
            setOnClickListener { click() }
        }
        addView(button, LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
        return button
    }
    fun label(text: String) = addView(TextView(host).also { it.text = text })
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

private fun RadioGroup.index() = indexOfChild(findViewById<View>(checkedRadioButtonId))
internal fun EditText.value() = text.toString().trim()
private val scale = (1..5).map { it.toString() }

class DebugTestScreen(private val host: MainActivity, private val model: SymPalViewModel,
                      private val notifyTest: (Boolean) -> Unit) : LinearLayout(host) {
    private val column = Form(host)
    private val content = ScrollView(host).apply {
        isFillViewport = true
        addView(column)
    }
    private val checkInButton = TextView(host).apply {
        text = "+"
        textSize = 36f
        gravity = android.view.Gravity.CENTER
        setTextColor(android.graphics.Color.WHITE)
        contentDescription = "Check in"
        background = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33ffffff),
            android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xff14675e.toInt())
            }, null
        )
        elevation = 8f * resources.displayMetrics.density
    }
    private val navigation = LinearLayout(host).apply {
        orientation = HORIZONTAL
        setPadding(8, 4, 8, 4)
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    init {
        orientation = VERTICAL
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(checkInButton, LayoutParams(dp(76), dp(76)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(8)
        })
        addView(navigation, LayoutParams(LayoutParams.MATCH_PARENT, dp(58)))
    }

    private var section = 0
    private fun button(label: String, action: () -> Unit) { column.action(label, click = action) }
    private fun modeLabel(e: Episode) = if (e.mode == Mode.POST_VISIT) "After visit" else "Before visit"
    private fun careReminder(title: String, detail: String, food: Boolean) {
        val card = TextView(host).apply {
            text = "$title\n$detail"
            textSize = 16f
            setTextColor(0xff24342f.toInt())
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(if (food) 0xfffff1d9.toInt() else 0xffe7f3ef.toInt())
            }
        }
        column.addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
            bottomMargin = dp(6)
        })
    }

    fun render(state: TestState) {
        column.removeAllViews()
        if (state.busy || state.diary == null) {
            column.heading(state.message)
            checkInButton.visibility = GONE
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
        checkInButton.visibility = if (active) VISIBLE else GONE
        checkInButton.contentDescription = "Check in for $date"
        checkInButton.setOnClickListener { checkIn(d, date) }
        navigation.visibility = VISIBLE
        navigation.removeAllViews()
        listOf("Today", "Plan", "More").forEachIndexed { i, title ->
            val tab = Button(host).apply {
                text = title
                isAllCaps = false
                contentDescription = "$title tab"
                setTextColor(if (i == section) android.graphics.Color.WHITE else 0xff134842.toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(if (i == section) 0xff14675e.toInt() else 0xffedf5f3.toInt())
                }
                setOnClickListener { section = i; render(model.state.value) }
            }
            navigation.addView(tab, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
            })
        }
        column.heading("SymPal   ·   ${e.patientName}")
        column.label("${modeLabel(e)}   ·   Visit ${e.targetVisitDate}" + if (active) "" else " · ${e.phase.name.lowercase()}")
        if (state.message.isNotBlank() && state.message != "Ready") column.label(state.message)
        if (section == 0) {
            column.heading("Daily check-in")
            column.label("${d.days.size} of ${p.map.size} days logged   ·   ${p.readiness}% ready")
            if (post) column.label("${p.taken} of ${p.due} doses taken")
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
                            careReminder("Food reminder", reminder, food = true)
                        }
                        Category.EXERCISE -> {
                            careReminder("Planned activity", directive.label, food = false)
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
            button("History and earlier dates") {
                val rows = d.days.associateBy { it.logDate }
                val dates = e.dates().filter { it <= date }.reversed()
                val labels = dates.map { day ->
                    val log = rows[day]
                    "$day · " + if (log == null) "Unlogged" else "${log.symptomSeverity}/5 · ${p.map[day]}"
                }
                AlertDialog.Builder(host).setTitle("History").setItems(labels.toTypedArray()) { _, i ->
                    if (active) checkIn(d, dates[i]) else details(d, rows[dates[i]])
                }.show()
            }
            column.heading("Diaries")
            button("Start a new diary") { intake(e) }
            button("Switch episode or review archive") {
                val labels = state.episodes.map { "${it.patientName} · ${modeLabel(it)} · ${it.createdAt} · ${it.phase.name.lowercase()}" }
                AlertDialog.Builder(host).setItems(labels.toTypedArray()) { _, i -> section = 0; model.open(state.episodes[i].id) }.show()
            }
        } else if (section == 1) {
            column.heading("Care and daily questions")
            if (active && !post) {
                column.action("Edit daily questions", true) {
                    with(Form(host)) {
                        val input = field("Every day · one question per line", e.prompts)
                        show("Daily questions") { model.updatePlan(CarePlan(questions = input.value())) }
                    }
                }
            }
            if (active && post) {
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
            if (e.instructions.isNotBlank()) column.label(e.instructions)
            d.directives.forEach { column.label("• ${it.label} ${it.scheduleTime}  ·  ${it.startsOn.ifEmpty { e.createdAt }} to ${it.endsOn.ifEmpty { e.targetVisitDate }}") }
            e.questionsOn(date).forEach { column.label("• $it") }
            column.heading("Symptoms")
            d.symptoms.forEach { column.label("${it.symptomName} since ${it.onsetDate} · ${it.typicalFrequency}") }
            if (e.visitQuestions.isNotBlank()) column.label(e.visitQuestions)
        } else {
            column.heading("Visit brief")
            button("Generate & share PDF") { model.export(false) }
            button("Share PDF with Groq summary") {
                AlertDialog.Builder(host).setMessage("Send totals and dated notes to Groq for a draft summary?")
                    .setPositiveButton("Send") { _, _ -> model.export(true) }.setNegativeButton("Cancel", null).show()
            }
            column.heading(if (demo) "Demo tools" else "Manage diary")
            if (!demo) {
                if (active) button("Complete episode") { model.phase(Phase.COMPLETED) }
                if (e.phase != Phase.ARCHIVED) button("Archive episode") { model.phase(Phase.ARCHIVED) }
                if (!active) button("Reopen episode") { model.phase(Phase.ACTIVE) }
            } else {
                button("Reset Marco Seed (Day 9)") { model.resetDemoState() }
                button("Log Mock Day 10 Check-In") { model.mockDayTen() }
                button("Test Notification Now") { notifyTest(false) }
                button("Schedule medication test in 1 minute") { notifyTest(true) }
            }
            button("Personal Groq key") {
                with(Form(host)) {
                    val key = field("Key for this device. Clear to reset.")
                    key.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    show("Groq") { model.key(key.value()) }
                }
            }
        }
        content.scrollTo(0, 0)
    }

    private fun intake(current: Episode) {
        val visit = Form(host)
        val symptoms = Form(host)
        val today = Calendar.getInstance()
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

        // Presets cover common answers while keeping free text available.
        fun Form.answer(title: String, prompt: String, choices: List<String>): () -> String {
            label(title)
            val menu = pick(listOf(prompt) + choices + "Other")
            val custom = EditText(host).apply {
                hint = "Type your answer"
                visibility = View.GONE
                isSaveEnabled = false
                setSingleLine()
            }
            addView(custom)
            menu.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    custom.visibility = if (pos == menu.count - 1) View.VISIBLE else View.GONE
                }
            }
            return {
                when (menu.selectedItemPosition) {
                    0 -> ""
                    menu.count - 1 -> custom.value()
                    else -> menu.selectedItem.toString()
                }
            }
        }
        val symptom = symptoms.answer("What are you feeling?", "Choose a symptom",
            listOf("Headache", "Cough", "Fever", "Dizziness", "Stomach pain", "Fatigue", "Nausea"))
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
        val frequency = symptoms.answer("How often does it happen?", "Choose how often",
            listOf("Just once", "Occasionally", "A few times a week", "Once a day", "Several times a day", "All the time"))
        val severity = symptoms.options("How strong is it?   1 = mild, 5 = severe", scale)
        val extra = symptoms.flag("Add details for your doctor (optional)")
        val details = Form(host, false).apply { visibility = View.GONE }
        symptoms.addView(details)
        val triggers = details.field("What seems to bring it on?")
        val remedies = details.field("What have you tried?")
        val questions = details.field("What would you like to ask?")
        extra.setOnCheckedChangeListener { _, checked -> details.visibility = if (checked) View.VISIBLE else View.GONE }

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
                fun EditText.optional() = if (extra.isChecked) value() else ""
                when {
                    symptom().isBlank() -> hint("Choose or type your symptom.")
                    onset == null -> onsetButton.performClick()
                    frequency().isBlank() -> hint("Choose how often it happens.")
                    severity.index() < 0 -> hint("Choose a number from 1 to 5.")
                    else -> {
                        val plan = try {
                            if (post()) editor.value() else CarePlan()
                        } catch (ex: IllegalArgumentException) {
                            hint(ex.message.orEmpty())
                            return@setOnClickListener
                        }
                        section = 0
                        model.create(name.value(), Mode.entries[purpose.index()], start.iso(),
                            appointment!!.iso(), questions.optional(), symptom(), onset!!.iso(),
                            frequency(), triggers.optional(), remedies.optional(), severity.index() + 1, plan)
                        dialog.dismiss()
                    }
                }
            }
        }
    }

    private fun details(d: Diary, day: DailyLog?) {
        val text = if (day == null) "Unlogged" else buildString {
            appendLine("${day.logDate} · ${day.symptomSeverity}/5 · ${day.symptomDelta}")
            d.entries.filter { it.dailyLogId == day.id && it.status in listOf(Status.TAKEN, Status.SKIPPED, Status.UNLOGGED) }.forEach { entry ->
                val label = d.directives.first { it.id == entry.directiveId }.label
                appendLine("$label · ${entry.status} ${entry.skipReasonChip.orEmpty()}")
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
        val applicable = d.directives.filter { it.applies(date) }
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
        val prompts = (d.episode.questionsOn(date) + day?.responses.orEmpty().keys).distinct()
        val responses = prompts.associateWith { q -> field(q, day?.responses?.get(q).orEmpty()) }
        val note = field("Note (optional)", day?.anomalyNote.orEmpty())
        show(date) {
            require(severity.index() >= 0) { "Choose a severity." }
            val values = answers.mapNotNull { (id, read) -> read()?.let { id to it } }.toMap()
            model.checkIn(date, severity.index() + 1, values, note.value(),
                responses.mapValues { it.value.value() }.filterValues { it.isNotBlank() })
        }
    }
}
