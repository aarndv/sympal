package com.example.sympal

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model by viewModels<SymPalViewModel>()
    private var scheduled = false
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) notifyTest() else toast("Allow notifications in Settings to run this test.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scheduled = savedInstanceState?.getBoolean("scheduled") ?: false
        Reminders.register(this)
        val screen = DebugTestScreen(this, model) {
            scheduled = it
            if (Reminders.permitted(this)) notifyTest()
            else permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContentView(screen)
        ViewCompat.setOnApplyWindowInsetsListener(screen) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { state ->
                    screen.render(state)
                    state.pdf?.let {
                        model.shared()
                        startActivity(Intent.createChooser(BriefPdfGenerator.share(this@MainActivity, it), "Share brief"))
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("scheduled", scheduled)
        super.onSaveInstanceState(outState)
    }

    private fun notifyTest() {
        if (scheduled) {
            Reminders.schedule(this, Marco.episode, Reminders.MEDICATION, System.currentTimeMillis() + 60000, 1)
            toast("Medication reminder scheduled. Android may delay delivery.")
        } else {
            toast(if (Reminders.post(this, Reminders.DAILY)) "Check-in notification posted" else "Check notification settings")
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

class DebugTestScreen(private val host: MainActivity, private val model: SymPalViewModel,
                      notifyTest: (Boolean) -> Unit) : ScrollView(host) {
    private val column = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
    private val stats = TextView(host)
    private val result = TextView(host).apply { setTextIsSelectable(true) }
    private val actions = mutableListOf<Button>()

    init {
        addView(column)
        column.addView(stats)
        button("Daily check-in · Day 10") { checkIn() }
        button("Reset Marco Seed (Day 9)") { model.resetDemoState() }
        button("Log Mock Day 10 Check-In") { model.mockDayTen() }
        val notes = EditText(host).apply {
            hint = "Sample post-visit notes"
            setText("Take morning tablet at 08:00. Limit sodium. Walk after lunch.")
        }
        column.addView(notes)
        button("Test Groq Post-Visit Parse") { model.parse(notes.text.toString()) }
        button("Test Notification Now") { notifyTest(false) }
        button("Schedule medication test in 1 minute") { notifyTest(true) }
        button("Generate & Share PDF") { model.export() }
        column.addView(result)
    }

    private fun button(label: String, action: () -> Unit) {
        val button = Button(host).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }
        actions.add(button)
        column.addView(button)
    }

    fun render(state: TestState) {
        actions.forEach { it.isEnabled = !state.busy && state.diary != null }
        result.text = state.message
        val p = state.progress ?: return
        stats.text = "Marco · ${state.diary?.days?.size}/10 days · Readiness ${p.readiness}%\n" +
            "Taken ${p.taken}/${p.due} (${p.adherence}%) · " +
            p.map.values.joinToString(" ") { when (it) {
                DayStatus.COMPLETE -> "C"
                DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> "P"
                DayStatus.UNLOGGED -> "-"
            } }
    }

    private fun checkIn() {
        val state = model.state.value
        val form = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
        fun choices(label: String, options: List<String>): RadioGroup {
            form.addView(TextView(host).apply { text = label })
            return RadioGroup(host).apply {
                orientation = LinearLayout.HORIZONTAL
                options.forEach { option ->
                    addView(RadioButton(host).apply { id = View.generateViewId(); text = option })
                }
                form.addView(this)
            }
        }
        fun RadioGroup.selection() = indexOfChild(findViewById<View>(checkedRadioButtonId))
        fun spinner(values: List<String>) = Spinner(host).apply {
            adapter = ArrayAdapter(host, android.R.layout.simple_spinner_dropdown_item, values)
            form.addView(this)
        }
        val severity = choices("Headache severity", (1..5).map { it.toString() })
        val meds = Marco.directives.filter { it.category == Category.MEDICATION }.associate { med ->
            val choice = choices(med.label, listOf("Taken", "Skipped"))
            val reason = spinner(listOf("Reason (optional)", "Forgot", "Away from home", "Late shift", "Other"))
            reason.visibility = View.GONE
            choice.setOnCheckedChangeListener { _, _ ->
                reason.visibility = if (choice.selection() == 1) View.VISIBLE else View.GONE
            }
            med.id to (choice to reason)
        }
        val walk = CheckBox(host).apply { text = "Completed light walk" }
        val exception = CheckBox(host).apply { text = "Food exception" }
        form.addView(walk)
        form.addView(exception)
        val dish = spinner(listOf("Choose dish") + state.catalog.getValue("sodium"))
        dish.visibility = View.GONE
        exception.setOnCheckedChangeListener { _, checked -> dish.visibility = if (checked) View.VISIBLE else View.GONE }
        val note = EditText(host).apply { hint = "Note (optional)" }
        form.addView(note)
        val dialog = AlertDialog.Builder(host).setTitle("Day 10 check-in")
            .setView(ScrollView(host).apply { addView(form) })
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (severity.selection() < 0 || meds.values.any { it.first.selection() < 0 } ||
                (exception.isChecked && dish.selectedItemPosition == 0)) {
                Toast.makeText(host, "Choose severity, each dose and any applicable dish.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val doses = meds.mapValues { (_, pair) ->
                val (choice, reason) = pair
                if (choice.selection() == 0) Status.TAKEN to null else
                    Status.SKIPPED to reason.selectedItem.toString().takeIf { reason.selectedItemPosition > 0 }
            }
            model.checkIn(severity.selection() + 1, doses, walk.isChecked,
                dish.selectedItem.toString().takeIf { exception.isChecked }, note.text.toString().trim().ifBlank { null })
            dialog.dismiss()
        }
    }
}
