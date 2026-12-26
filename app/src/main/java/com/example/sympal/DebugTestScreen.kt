package com.example.sympal

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.view.inputmethod.InputMethodManager
import java.util.Calendar
import java.text.DateFormat
import android.text.InputType
import android.view.View
import android.widget.*

private class Form(val host: MainActivity) : LinearLayout(host) {
    init { orientation = VERTICAL }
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
private fun EditText.value() = text.toString().trim()
private val scale = (1..5).map { it.toString() }

class DebugTestScreen(private val host: MainActivity, private val model: SymPalViewModel,
                      private val notifyTest: (Boolean) -> Unit) : ScrollView(host) {
    private val column = Form(host)
    init { addView(column) }

    private fun button(label: String, action: () -> Unit) {
        column.addView(Button(host).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        })
    }

    fun render(state: TestState) {
        column.removeAllViews()
        if (state.draft == null || state.busy) column.label(state.message)
        if (state.busy) return
        val d = state.diary ?: return
        val e = d.episode
        val p = state.progress!!
        val demo = e.id == Marco.id
        val post = e.mode == Mode.POST_VISIT
        val active = e.phase == Phase.ACTIVE
        val date = if (demo) e.targetVisitDate else minOf(localDate(), e.targetVisitDate)
        column.label("${e.patientName} · ${e.mode} · ${e.phase}\n${e.createdAt} to ${e.targetVisitDate}")
        column.label("${d.days.size}/${p.map.size} days · Readiness ${p.readiness}%" +
            if (post) " · Taken ${p.taken}/${p.due}" else "")
        if (active) button("Daily check-in · $date") {
            val today = if (demo) date else minOf(localDate(), e.targetVisitDate)
            checkIn(d, today, state.catalog)
        }
        button("History and earlier dates") {
            val rows = d.days.associateBy { it.logDate }
            val dates = e.dates().filter { it <= date }.reversed()
            val labels = dates.map { day ->
                val log = rows[day]
                "$day · " + if (log == null) "Unlogged" else "${log.symptomSeverity}/5 · ${p.map[day]}"
            }
            AlertDialog.Builder(host).setTitle("History").setItems(labels.toTypedArray()) { _, i ->
                if (active) checkIn(d, dates[i], state.catalog) else details(d, rows[dates[i]])
            }.show()
        }
        button("Start a new diary") { intake(e) }
        button("Switch episode or review archive") {
            val labels = state.episodes.map { "${it.patientName} · ${it.mode} · ${it.createdAt} · ${it.phase}" }
            AlertDialog.Builder(host).setItems(labels.toTypedArray()) { _, i -> model.open(state.episodes[i].id) }.show()
        }
        if (active && post) {
            button("Parse post-visit notes with Groq") {
                with(Form(host)) {
                    val notes = field("Send only care instructions to Groq", if (demo)
                        "Take morning tablet at 08:00. Limit sugar. Walk after lunch." else "")
                    show("Draft care instructions", "Send to Groq") {
                        require(notes.value().length in 1..4000) { "Enter 1–4000 characters." }
                        model.parse(notes.value())
                    }
                }
            }
            if (state.draft != null) {
                if (state.draft.directives.isNotEmpty())
                    button("Review and confirm draft") { review(e, state.draft.directives, state.catalog) }
                column.label(state.message)
            }
            button("Add care manually") { review(e, emptyList(), state.catalog) }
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
        button("Generate & share PDF") { model.export(false) }
        button("Share PDF with Groq summary") {
            AlertDialog.Builder(host).setMessage("Send totals and dated notes to Groq for a draft summary?")
                .setPositiveButton("Send") { _, _ -> model.export(true) }.setNegativeButton("Cancel", null).show()
        }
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
        column.label(e.visitQuestions)
        d.symptoms.forEach { column.label("${it.symptomName} since ${it.onsetDate} · ${it.typicalFrequency} · ${it.knownTriggers} · ${it.remediesTried}") }
        d.directives.forEach { column.label("${it.label} ${it.scheduleTime} · from ${it.startsOn.ifEmpty { e.createdAt }}") }
        column.label(p.map.values.takeLastDays())
        scrollTo(0, 0)
    }

    private fun Collection<DayStatus>.takeLastDays() = toList().takeLast(30).joinToString(" ") {
        when (it) {
            DayStatus.COMPLETE -> "C"
            DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> "P"
            DayStatus.UNLOGGED -> "-"
        }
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
        val endButton = visit.choice("Choose visit date") {
            datePicker(appointment ?: today, min = start) {
                appointment = it
                text = it.display()
            }
        }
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
        val details = Form(host).apply { visibility = View.GONE }
        symptoms.addView(details)
        val triggers = details.field("What seems to bring it on?")
        val remedies = details.field("What have you tried?")
        val questions = details.field("What would you like to ask?")
        extra.setOnCheckedChangeListener { _, checked -> details.visibility = if (checked) View.VISIBLE else View.GONE }

        val pages = ViewFlipper(host).apply {
            addView(ScrollView(host).apply { addView(visit) })
            addView(ScrollView(host).apply { addView(symptoms) })
            setMeasureAllChildren(false)
        }
        val dialog = AlertDialog.Builder(host).setTitle("1 of 2 · Your visit").setView(pages)
            .setNegativeButton("Cancel", null).setPositiveButton("Next", null).show()
        dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val next = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val back = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
        fun page(index: Int) {
            host.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(pages.windowToken, 0)
            pages.displayedChild = index
            dialog.setTitle(if (index == 0) "1 of 2 · Your visit" else "2 of 2 · Your symptoms")
            next.text = if (index == 0) "Next" else "Start diary"
            back.text = if (index == 0) "Cancel" else "Back"
        }
        back.setOnClickListener { if (pages.displayedChild == 0) dialog.dismiss() else page(0) }
        fun hint(text: String) = Toast.makeText(host, text, Toast.LENGTH_SHORT).show()
        next.setOnClickListener {
            if (pages.displayedChild == 0) {
                when {
                    name.value().isEmpty() -> { name.error = "Enter your name"; name.requestFocus() }
                    purpose.index() < 0 -> hint("Choose what you want to track.")
                    appointment == null -> endButton.performClick()
                    else -> {
                        if (onset?.let { it.iso() > start.iso() } == true) {
                            onset = null
                            onsetButton.text = "Choose a date"
                        }
                        page(1)
                    }
                }
            } else {
                fun EditText.optional() = if (extra.isChecked) value() else ""
                when {
                    symptom().isBlank() -> hint("Choose or type your symptom.")
                    onset == null -> onsetButton.performClick()
                    frequency().isBlank() -> hint("Choose how often it happens.")
                    severity.index() < 0 -> hint("Choose a number from 1 to 5.")
                    else -> {
                        model.create(name.value(), Mode.entries[purpose.index()], start.iso(),
                            appointment!!.iso(), questions.optional(), symptom(), onset!!.iso(),
                            frequency(), triggers.optional(), remedies.optional(), severity.index() + 1)
                        dialog.dismiss()
                    }
                }
            }
        }
    }

    private fun review(e: Episode, items: List<CareDirective>, catalog: Map<String, List<String>>) = with(Form(host)) {
        val start = field("Applies from (YYYY-MM-DD)", minOf(localDate(), e.targetVisitDate))
        val readers = (items.ifEmpty { listOf(CareDirective(0, e.id, Category.MEDICATION, "", "", Polarity.PERFORM)) })
            .map { item ->
                val include = flag("Include instruction", true)
                val category = pick(Category.entries.map { it.name }, item.category.name)
                val label = field("Instruction", item.label)
                val time = field("Dose time (HH:mm)", item.scheduleTime)
                val food = pick(listOf("Food category") + catalog.keys, item.foodCatalogKey)
                val read = fun(): CareDirective? {
                    if (!include.isChecked) return null
                    val type = Category.entries[category.selectedItemPosition]
                    val avoid = type == Category.FOOD_RESTRICTION
                    require(label.value().isNotEmpty()) { "Enter the instruction." }
                    require(type != Category.MEDICATION || validTime(time.value())) { "Set a dose time using HH:mm." }
                    require(!avoid || food.selectedItemPosition > 0) { "Select a food category." }
                    return item.copy(category = type, label = label.value(),
                        scheduleTime = if (type == Category.MEDICATION) time.value() else "",
                        foodCatalogKey = if (avoid) food.selectedItem.toString() else null,
                        polarity = if (avoid) Polarity.AVOID else Polarity.PERFORM)
                }
                read
            }
        show("Review care", "Confirm") {
            val care = readers.mapNotNull { it() }
            require(start.value() in e.dates() && care.isNotEmpty()) { "Select care and a date within the episode." }
            model.confirm(care, start.value(), items.isNotEmpty())
        }
    }

    private fun details(d: Diary, day: DailyLog?) {
        val text = if (day == null) "Unlogged" else buildString {
            appendLine("${day.logDate} · ${day.symptomSeverity}/5 · ${day.symptomDelta}")
            d.entries.filter { it.dailyLogId == day.id }.forEach { entry ->
                val label = d.directives.first { it.id == entry.directiveId }.label
                appendLine("$label · ${entry.status} ${entry.skipReasonChip ?: entry.exceptionDishTag.orEmpty()}")
            }
            append(day.anomalyNote.orEmpty())
        }
        AlertDialog.Builder(host).setMessage(text).setPositiveButton("Close", null).show()
    }

    private fun checkIn(d: Diary, date: String, catalog: Map<String, List<String>>) = with(Form(host)) {
        val day = d.days.find { it.logDate == date }
        val previous = d.entries.filter { it.dailyLogId == day?.id }.associateBy { it.directiveId }
        val severity = options(d.symptoms.firstOrNull()?.symptomName ?: "Severity", scale,
            (day?.symptomSeverity ?: 0) - 1)
        val answers = mutableMapOf<Long, () -> Answer?>()
        val applicable = d.directives.filter { it.startsOn <= date }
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
                Category.EXERCISE -> {
                    val done = flag(item.label, old?.status == Status.DONE)
                    answers[item.id] = { if (done.isChecked) Answer(Status.DONE) else null }
                }
                Category.FOOD_RESTRICTION -> {
                    val exception = flag("Exception · ${item.label}", old != null)
                    val choices = listOf("Choose dish") + catalog[item.foodCatalogKey].orEmpty()
                    val dish = pick(choices, old?.exceptionDishTag)
                    dish.visibility = if (exception.isChecked) View.VISIBLE else View.GONE
                    exception.setOnCheckedChangeListener { _, checked -> dish.visibility = if (checked) View.VISIBLE else View.GONE }
                    answers[item.id] = {
                        if (exception.isChecked) {
                            require(dish.selectedItemPosition > 0) { "Choose a dish." }
                            Answer(Status.LOGGED_EXCEPTION, dish = dish.selectedItem.toString())
                        } else null
                    }
                }
            }
        }
        val note = field(d.episode.prompts.ifBlank { "Note (optional)" }, day?.anomalyNote.orEmpty())
        show(date) {
            require(severity.index() >= 0) { "Choose a severity." }
            val values = answers.mapNotNull { (id, read) -> read()?.let { id to it } }.toMap()
            model.checkIn(date, severity.index() + 1, values, note.value())
        }
    }
}
