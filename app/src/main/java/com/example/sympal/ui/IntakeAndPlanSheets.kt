package com.example.sympal.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.ui.theme.SymPalMuted
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.launch

private val frequencyPresets = listOf(
    "Just once", "Once in a while", "A few times a week",
    "About once a day", "Several times a day", "Most of the time"
)

internal fun openDatePicker(
    context: Context,
    initialIso: String,
    minIso: String? = null,
    maxIso: String? = null,
    onPicked: (String) -> Unit
) {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val (y, m, d) = initialIso.split("-").map(String::toInt)
    DatePickerDialog(context, { _, year, month, day ->
        onPicked(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
    }, y, m - 1, d).apply {
        minIso?.let { datePicker.minDate = fmt.parse(it)!!.time }
        maxIso?.let { datePicker.maxDate = fmt.parse(it)!!.time }
    }.show()
}

internal fun openTimePicker(context: Context, initial: String, onPicked: (String) -> Unit) {
    val parts = initial.ifBlank { "08:00" }.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: 8
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    TimePickerDialog(context, { _, h, m ->
        onPicked(String.format(Locale.US, "%02d:%02d", h, m))
    }, hour, minute, false).show()
}

private fun shiftIso(baseIso: String, daysDelta: Int): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance().apply {
        time = fmt.parse(baseIso)!!
        add(Calendar.DAY_OF_MONTH, daysDelta)
    }
    return fmt.format(cal.time)
}

@Composable
fun QuestionEditDisclaimerDialog(
    onDismiss: () -> Unit,
    onContinue: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Before you edit questions") },
        text = {
            Text(
                "Use two or three short questions to record what happened and when. Include anything your doctor asked you to track. Ask your doctor for medical advice."
            )
        },
        confirmButton = {
            TextButton(onClick = onContinue) { Text("Continue") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TailorQuestionsFlow(
    context: QuestionContext,
    model: SymPalViewModel,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var draft by remember {
        mutableStateOf<QuestionDraft?>(if (model.hasGroqKey()) null else localDailyQuestions(context))
    }

    if (loading) {
        SymPalLoadingDialog(
            title = "Personalizing your daily check-in…",
            subtitle = "You’ll be able to review and edit the questions before saving.",
            aiIcon = true
        )
    } else if (draft == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Customize daily check-in") },
            text = {
                val basis = if (context.careInstructions.isNotBlank() || context.careItems.isNotEmpty()) {
                    "your care plan, doctor’s instructions, and symptom details"
                } else {
                    "your symptom details and visit questions"
                }
                Text(
                    "Use artificial intelligence to suggest two short daily check-in questions from $basis? You can edit them before saving."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    loading = true
                    scope.launch {
                        draft = try {
                            model.draftDailyQuestions(context)
                        } finally {
                            loading = false
                        }
                    }
                }) { Text("Use AI") }
            },
            dismissButton = {
                TextButton(onClick = { draft = localDailyQuestions(context) }) {
                    Text("Use standard questions")
                }
            }
        )
    } else {
        val currentDraft = draft!!
        val editable = remember(currentDraft) { currentDraft.questions.toMutableStateList() }
        var err by remember { mutableStateOf<String?>(null) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Review daily questions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "${currentDraft.source} · These questions appear in each daily check-in.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                editable.forEachIndexed { index, q ->
                    OutlinedTextField(
                        value = q,
                        onValueChange = { editable[index] = it; err = null },
                        label = { Text("Question ${index + 1}") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                err?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium) }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        onClick = {
                            val selected = editable.map { it.trim() }.filter { it.isNotEmpty() }
                            if (selected.size !in 2..3 || selected.distinct().size != selected.size ||
                                selected.any { it.length !in 3..120 }) {
                                err = "Keep two or three short, different daily questions."
                                return@Button
                            }
                            onConfirm(selected.joinToString("\n"))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Use questions") }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IntakeSheet(
    currentEpisode: Episode,
    model: SymPalViewModel,
    catalog: Map<String, List<String>>,
    onDismiss: () -> Unit,
    onCreate: (
        name: String, mode: Mode, start: String, end: String, visitQuestions: String,
        symptom: String, onset: String, frequency: String, triggers: String, remedies: String,
        baseline: Int, plan: CarePlan
    ) -> Unit
) {
    val ctx = LocalContext.current
    val todayIso = remember { localDate() }
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(currentEpisode.patientName.takeUnless { currentEpisode.id == DemoDiary.id }.orEmpty()) }
    var mode by remember { mutableStateOf<Mode?>(null) }
    var startIso by remember { mutableStateOf(todayIso) }
    var visitIso by remember { mutableStateOf<String?>(null) }

    // Care plan state (for Post-Visit Step 2)
    var instructions by remember { mutableStateOf("") }
    var dailyQuestions by remember { mutableStateOf("") }
    val overrides = remember { mutableStateMapOf<String, String>() }
    val directives = remember { mutableStateListOf<CareDirective>() }

    // Symptom state
    var symptom by remember { mutableStateOf("") }
    var onsetIso by remember { mutableStateOf<String?>(null) }
    var frequency by remember { mutableStateOf("") }
    var severity by remember { mutableIntStateOf(0) }
    var showDoctorDetails by remember { mutableStateOf(false) }
    var triggers by remember { mutableStateOf("") }
    var remedies by remember { mutableStateOf("") }
    var visitQuestions by remember { mutableStateOf("") }

    var errorText by remember { mutableStateOf<String?>(null) }
    var showSymptomPicker by remember { mutableStateOf(false) }
    var pendingTailor by remember { mutableStateOf<Pair<QuestionContext, CarePlan>?>(null) }

    val isPost = mode == Mode.POST_VISIT
    val totalSteps = if (isPost) 3 else 2
    val stepTitle = when {
        step == 0 -> "Your visit"
        isPost && step == 1 -> "Your care plan"
        else -> "Your symptoms"
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val scroll = key(step) { rememberScrollState() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                .verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("New diary · Step ${step + 1} of $totalSteps", style = MaterialTheme.typography.bodySmall, color = SymPalMuted)
                    Text(stepTitle, style = MaterialTheme.typography.titleLarge)
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
            LinearProgressIndicator(
                progress = { (step + 1f) / totalSteps },
                modifier = Modifier.fillMaxWidth().height(4.dp)
            )

            if (step == 0) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Who is this diary for?") },
                    placeholder = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("What would you like to do?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                listOf(
                    Triple(
                        Mode.PRE_VISIT,
                        "Before a visit",
                        "Record symptoms and questions for your doctor."
                    ),
                    Triple(
                        Mode.POST_VISIT,
                        "After a visit",
                        "Track symptoms and follow your doctor’s care plan."
                    )
                ).forEach { (m, title, desc) ->
                    val selected = mode == m
                    Surface(
                        selected = selected, onClick = { mode = m; errorText = null },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            RadioButton(selected, onClick = null)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(title, style = MaterialTheme.typography.titleMedium)
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = SymPalMuted)
                            }
                        }
                    }
                }

                Text("Dates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                OutlinedButton(
                    onClick = {
                        openDatePicker(ctx, visitIso ?: startIso, minIso = startIso) {
                            visitIso = it; errorText = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(visitIso?.let { "Next visit · ${diaryDate(it)}" } ?: "Choose next visit date")
                }
                OutlinedButton(
                    onClick = {
                        openDatePicker(ctx, startIso, maxIso = todayIso) { picked ->
                            startIso = picked
                            if (visitIso != null && visitIso!! < picked) visitIso = null
                            if (onsetIso != null && onsetIso!! > picked) onsetIso = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (startIso == todayIso) "Start today · ${diaryDate(startIso)}" else "Start on · ${diaryDate(startIso)}")
                }
            } else if (isPost && step == 1) {
                val draftEpisode = Episode(0, name.trim(), Mode.POST_VISIT, visitIso!!, visitQuestions.trim(), startIso)
                CarePlanEditorContent(
                    episode = draftEpisode,
                    model = model,
                    catalog = catalog,
                    logged = emptyMap(),
                    instructions = instructions,
                    onInstructionsChange = { instructions = it },
                    questions = dailyQuestions,
                    onQuestionsChange = { dailyQuestions = it },
                    overrides = overrides,
                    directives = directives,
                    showDailyQuestionsField = false
                )
            } else {
                OutlinedTextField(
                    value = symptom,
                    onValueChange = { symptom = it; errorText = null },
                    label = { Text("What are you feeling?") },
                    placeholder = { Text("e.g., throbbing headache and dizziness") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showSymptomPicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Browse examples by area or feeling") }

                Text("When did it begin?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val yesterdayIso = remember(startIso) { shiftIso(startIso, -1) }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = onsetIso == startIso,
                        onClick = { onsetIso = startIso; errorText = null },
                        label = { Text(if (startIso == todayIso) "Today" else "Start day") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = onsetIso == yesterdayIso,
                        onClick = { onsetIso = yesterdayIso; errorText = null },
                        label = { Text(if (startIso == todayIso) "Yesterday" else "Day before") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = onsetIso != null && onsetIso != startIso && onsetIso != yesterdayIso,
                        onClick = {
                            openDatePicker(ctx, onsetIso ?: startIso, maxIso = startIso) {
                                onsetIso = it; errorText = null
                            }
                        },
                        label = {
                            Text(
                                if (onsetIso != null && onsetIso != startIso && onsetIso != yesterdayIso)
                                    diaryDate(onsetIso!!, "MMM d") else "Pick date"
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("How often has this happened?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    frequencyPresets.forEach { preset ->
                        FilterChip(
                            selected = frequency.equals(preset, ignoreCase = true),
                            onClick = { frequency = preset; errorText = null },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = frequency,
                    onValueChange = { frequency = it; errorText = null },
                    label = { Text("Or type frequency") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("How strong is it right now?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                SeverityScale(severity) { severity = it; errorText = null }

                val hasDetails = triggers.isNotBlank() || remedies.isNotBlank() || visitQuestions.isNotBlank()
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(showDoctorDetails, role = Role.Checkbox) { showDoctorDetails = it },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Checkbox(checked = showDoctorDetails, onCheckedChange = null)
                    Text(
                        if (!showDoctorDetails && hasDetails) "Add details for your doctor (entered)"
                        else "Add details for your doctor (optional)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (showDoctorDetails) {
                    OutlinedTextField(
                        value = triggers,
                        onValueChange = { triggers = it },
                        label = { Text("What seems to bring it on?") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = remedies,
                        onValueChange = { remedies = it },
                        label = { Text("What have you tried?") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = visitQuestions,
                        onValueChange = { visitQuestions = it },
                        label = { Text("What would you like to ask at your visit?") },
                        placeholder = { Text("e.g., Does sleep affect my headaches?") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            errorText?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step -= 1; errorText = null },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Back") }
                }
                Button(
                    onClick = {
                        errorText = null
                        if (step == 0) {
                            when {
                                name.trim().isEmpty() -> errorText = "Enter your name."
                                mode == null -> errorText = "Choose before visit or after visit."
                                visitIso == null -> errorText = "Choose your next visit date."
                                else -> step = 1
                            }
                        } else if (isPost && step == 1) {
                            val checkEp = Episode(0, name.trim(), Mode.POST_VISIT, visitIso!!, visitQuestions.trim(), startIso)
                            val checkPlan = CarePlan(instructions.trim(), dailyQuestions.trim(), overrides.toMap(), directives.toList())
                            val valid = runCatching { checkPlan.itemsFor(checkEp) }
                            if (valid.isFailure) errorText = valid.exceptionOrNull()?.message ?: "Check your care entries."
                            else step = 2
                        } else {
                            when {
                                symptom.trim().isEmpty() -> errorText = "Tell us what you're feeling."
                                onsetIso == null -> errorText = "Choose when it began."
                                frequency.trim().isEmpty() -> errorText = "Tell us how often it happens."
                                severity !in 1..5 -> errorText = "Choose a severity from 1 to 5."
                                else -> {
                                    val plan = if (isPost) CarePlan(
                                        instructions.trim(), dailyQuestions.trim(), overrides.toMap(), directives.toList()
                                    ) else CarePlan()
                                    val qCtx = QuestionContext(
                                        symptom = symptom.trim(),
                                        frequency = frequency.trim(),
                                        triggers = triggers.trim(),
                                        remedies = remedies.trim(),
                                        visitQuestion = visitQuestions.trim(),
                                        existingDailyQuestions = plan.questions,
                                        careInstructions = if (isPost) instructions.trim() else "",
                                        careItems = if (isPost) directives.map { it.label } else emptyList()
                                    )
                                    pendingTailor = qCtx to plan
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(if (step + 1 < totalSteps) "Next" else "Start diary")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showSymptomPicker) {
        SymptomExamplesDialog(
            onDismiss = { showSymptomPicker = false },
            onPick = { picked -> symptom = picked; showSymptomPicker = false; errorText = null }
        )
    }

    pendingTailor?.let { (qCtx, basePlan) ->
        TailorQuestionsFlow(
            context = qCtx,
            model = model,
            onDismiss = { pendingTailor = null },
            onConfirm = { lines ->
                pendingTailor = null
                onCreate(
                    name.trim(), mode!!, startIso, visitIso!!, visitQuestions.trim(),
                    symptom.trim(), onsetIso!!, frequency.trim(), triggers.trim(),
                    remedies.trim(), severity, basePlan.copy(questions = lines)
                )
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarePlanSheet(
    title: String,
    episode: Episode,
    diary: Diary,
    model: SymPalViewModel,
    catalog: Map<String, List<String>>,
    onDismiss: () -> Unit,
    onSave: (CarePlan) -> Unit
) {
    val logged = remember(diary) {
        diary.entries.filter { it.status != Status.UNLOGGED }
            .groupBy { it.directiveId }.mapValues { (_, logs) ->
                logs.maxOf { log -> diary.days.first { it.id == log.dailyLogId }.logDate }
            }
    }
    var instructions by remember { mutableStateOf(episode.instructions) }
    var questions by remember { mutableStateOf(episode.prompts) }
    val overrides = remember { mutableStateMapOf<String, String>().apply { putAll(episode.questionOverrides) } }
    val directives = remember { mutableStateListOf<CareDirective>().apply { addAll(diary.directives) } }
    var errorText by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
            CarePlanEditorContent(
                episode = episode,
                model = model,
                catalog = catalog,
                logged = logged,
                instructions = instructions,
                onInstructionsChange = { instructions = it },
                questions = questions,
                onQuestionsChange = { questions = it },
                overrides = overrides,
                directives = directives
            )
            errorText?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium) }
            Button(
                onClick = {
                    val plan = CarePlan(instructions.trim(), questions.trim(), overrides.toMap(), directives.toList())
                    val valid = runCatching { plan.itemsFor(episode) }
                    if (valid.isFailure) {
                        errorText = valid.exceptionOrNull()?.message ?: "Check dates and care items."
                    } else {
                        onSave(plan)
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) { Text("Save plan") }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CarePlanEditorContent(
    episode: Episode,
    model: SymPalViewModel,
    catalog: Map<String, List<String>>,
    logged: Map<Long, String>,
    instructions: String,
    onInstructionsChange: (String) -> Unit,
    questions: String,
    onQuestionsChange: (String) -> Unit,
    overrides: MutableMap<String, String>,
    directives: MutableList<CareDirective>,
    showDailyQuestionsField: Boolean = true
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var parsing by remember { mutableStateOf(false) }
    var showAiConfirm by remember { mutableStateOf(false) }
    var parsedDraft by remember { mutableStateOf<Draft?>(null) }
    var showAddCategory by remember { mutableStateOf(false) }
    var editingDirective by remember { mutableStateOf<Pair<CareDirective?, Category>?>(null) }
    var showQuestionDisclaimer by remember { mutableStateOf<(() -> Unit)?>(null) }
    var editingOverrideDate by remember { mutableStateOf<String?>(null) }

    OutlinedTextField(
        value = instructions,
        onValueChange = onInstructionsChange,
        label = { Text("Doctor's instructions or prescription") },
        placeholder = { Text("Type or paste what your doctor wrote") },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedButton(
        onClick = { showAiConfirm = true },
        enabled = !parsing && instructions.trim().length in 1..4000,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            if (parsing) "Reading instructions…"
            else if (showDailyQuestionsField) "Suggest care and questions with AI"
            else "Suggest care items with AI"
        )
    }

    Text("Daily care", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    if (directives.isEmpty()) {
        Text("Add each medicine, activity or food restriction from your care plan.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    directives.sortedBy { it.scheduleTime }.forEach { item ->
        val whenDue = when {
            validTime(item.scheduleTime) -> diaryTime(item.scheduleTime)
            item.category == Category.MEDICATION -> "Choose time"
            else -> ""
        }
        val range = if (item.startsOn.isEmpty() && item.endsOn.isEmpty()) "Every day"
            else "${diaryDate(item.startsOn.ifEmpty { episode.createdAt })} – ${diaryDate(item.endsOn.ifEmpty { episode.targetVisitDate })}"
        Surface(
            onClick = { editingDirective = item to item.category },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${item.label} $whenDue".trim(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(range, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Edit", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    OutlinedButton(onClick = { showAddCategory = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Add a care instruction")
    }

    Text("Check-in questions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    if (showDailyQuestionsField) {
        Text(
            "For your own visit notes — keep 2–3 short, factual questions about what you noticed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = questions,
            onValueChange = onQuestionsChange,
            label = { Text("Every day · one question per line") },
            placeholder = { Text("Did you feel dizzy today?") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
    } else {
        Text(
            "Daily check-in questions will be suggested automatically from your care plan and symptoms. You can still customize questions for a specific date.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    overrides.toSortedMap().forEach { (date, value) ->
        OutlinedButton(
            onClick = { showQuestionDisclaimer = { editingOverrideDate = date } },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("${diaryDate(date)} · ${value.ifBlank { "Skip questions" }}")
        }
    }
    OutlinedButton(
        onClick = {
            showQuestionDisclaimer = {
                openDatePicker(
                    ctx,
                    localDate().coerceIn(episode.createdAt, episode.targetVisitDate),
                    minIso = episode.createdAt,
                    maxIso = episode.targetVisitDate
                ) { editingOverrideDate = it }
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Customize questions for a date")
    }

    if (parsing) {
        SymPalLoadingDialog(
            title = "Reading your doctor’s instructions…",
            subtitle = if (showDailyQuestionsField)
                "Drafting care items and daily check-in questions for your review."
            else
                "Drafting care items for your review.",
            aiIcon = true
        )
    }

    if (showAiConfirm) {
        AlertDialog(
            onDismissRequest = { showAiConfirm = false },
            title = { Text(if (showDailyQuestionsField) "Suggest care and questions" else "Suggest care items") },
            text = {
                Text(
                    if (showDailyQuestionsField)
                        "Use artificial intelligence to turn these instructions into a draft care plan and questions? You can review each suggestion."
                    else
                        "Use artificial intelligence to turn these instructions into draft daily care items? You can review each suggestion."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showAiConfirm = false
                    parsing = true
                    scope.launch {
                        parsedDraft = try {
                            model.draftCare(instructions.trim())
                        } finally {
                            parsing = false
                        }
                    }
                }) { Text("Use AI") }
            },
            dismissButton = { TextButton(onClick = { showAiConfirm = false }) { Text("Cancel") } }
        )
    }

    parsedDraft?.let { draft ->
        val selectedDirectives = remember(draft) { List(draft.directives.size) { true }.toMutableStateList() }
        val selectedQuestions = remember(draft) { List(draft.questions.size) { true }.toMutableStateList() }
        AlertDialog(
            onDismissRequest = { parsedDraft = null },
            title = { Text("Review suggestions") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(draft.source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    draft.directives.forEachIndexed { i, item ->
                        val meta = when (item.category) {
                            Category.MEDICATION -> if (validTime(item.scheduleTime)) "Medicine · ${diaryTime(item.scheduleTime)}" else "Medicine · Choose time"
                            Category.FOOD_RESTRICTION -> "Food limit · ${item.foodCatalogKey.orEmpty().replace('_', ' ').replaceFirstChar(Char::uppercase)}"
                            Category.EXERCISE -> "Activity"
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = selectedDirectives[i], onCheckedChange = { selectedDirectives[i] = it })
                            Column {
                                Text(item.label, style = MaterialTheme.typography.bodyMedium)
                                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (showDailyQuestionsField) {
                        draft.questions.forEachIndexed { i, q ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = selectedQuestions[i], onCheckedChange = { selectedQuestions[i] = it })
                                Text(q, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    draft.directives.forEachIndexed { i, item ->
                        if (selectedDirectives[i]) directives.add(item.copy(id = recordId()))
                    }
                    if (showDailyQuestionsField) {
                        val merged = (questions.lines() + draft.questions.filterIndexed { i, _ -> selectedQuestions[i] })
                            .map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
                        onQuestionsChange(merged)
                    }
                    parsedDraft = null
                }) { Text("Add selected") }
            },
            dismissButton = { TextButton(onClick = { parsedDraft = null }) { Text("Cancel") } }
        )
    }

    if (showAddCategory) {
        AlertDialog(
            onDismissRequest = { showAddCategory = false },
            title = { Text("Add to care plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Category.MEDICATION to "Medicine",
                        Category.EXERCISE to "Physical activity",
                        Category.FOOD_RESTRICTION to "Food restriction"
                    ).forEach { (cat, label) ->
                        OutlinedButton(
                            onClick = { showAddCategory = false; editingDirective = null to cat },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showAddCategory = false }) { Text("Cancel") } }
        )
    }

    editingDirective?.let { (existing, category) ->
        DirectiveEditorDialog(
            episode = episode,
            item = existing,
            type = category,
            lastLogged = logged[existing?.id],
            catalogKeys = catalog.keys.toList(),
            onDismiss = { editingDirective = null },
            onDelete = {
                if (existing != null) directives.remove(existing)
                editingDirective = null
            },
            onSave = { updatedList ->
                if (existing == null) directives.addAll(updatedList)
                else {
                    val idx = directives.indexOf(existing)
                    if (idx >= 0 && updatedList.isNotEmpty()) directives[idx] = updatedList.first()
                }
                editingDirective = null
            }
        )
    }

    showQuestionDisclaimer?.let { action ->
        QuestionEditDisclaimerDialog(
            onDismiss = { showQuestionDisclaimer = null },
            onContinue = { showQuestionDisclaimer = null; action() }
        )
    }

    editingOverrideDate?.let { date ->
        var text by remember(date) { mutableStateOf(overrides[date] ?: questions) }
        var reset by remember(date) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { editingOverrideDate = null },
            title = { Text(diaryDate(date)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Questions for this day only") },
                        placeholder = { Text("Leave blank to skip questions this day") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = reset, onCheckedChange = { reset = it })
                        Text("Use everyday questions")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (reset) overrides.remove(date) else overrides[date] = text.trim()
                    editingOverrideDate = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingOverrideDate = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectiveEditorDialog(
    episode: Episode,
    item: CareDirective?,
    type: Category,
    lastLogged: String?,
    catalogKeys: List<String>,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (List<CareDirective>) -> Unit
) {
    val ctx = LocalContext.current
    val title = when (type) {
        Category.MEDICATION -> "Medicine and dose"
        Category.FOOD_RESTRICTION -> "Food restriction"
        Category.EXERCISE -> "Activity"
    }
    var label by remember { mutableStateOf(item?.label.orEmpty()) }
    val times = remember {
        mutableStateListOf<String>().apply {
            val initial = item?.scheduleTime?.takeIf(::validTime)
            if (type == Category.MEDICATION) add(initial ?: "08:00")
        }
    }
    val defaultDoseSlots = remember { listOf("08:00", "20:00", "13:00", "17:00", "10:00", "22:00") }
    var foodKey by remember { mutableStateOf(item?.foodCatalogKey) }
    var from by remember { mutableStateOf(item?.startsOn ?: if (episode.id == 0L) "" else localDate().coerceIn(episode.createdAt, episode.targetVisitDate)) }
    var until by remember { mutableStateOf(item?.endsOn.orEmpty()) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it; err = null },
                    enabled = lastLogged == null,
                    label = { Text(title) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == Category.MEDICATION) {
                    Text(
                        if (times.size > 1) "Dose times (${times.size} per day)" else "Dose time",
                        style = MaterialTheme.typography.labelMedium
                    )
                    times.forEachIndexed { index, slot ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    openTimePicker(ctx, slot.ifEmpty { "08:00" }) { picked ->
                                        times[index] = picked
                                        err = null
                                    }
                                },
                                enabled = lastLogged == null,
                                modifier = Modifier.weight(1f)
                            ) { Text(if (validTime(slot)) diaryTime(slot) else "Choose dose time") }
                            if (item == null && times.size > 1 && lastLogged == null) {
                                IconButton(onClick = { times.removeAt(index); err = null }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove time")
                                }
                            }
                        }
                    }
                    if (item == null && lastLogged == null && times.size < 6) {
                        FilledTonalButton(
                            onClick = {
                                val nextDefault = defaultDoseSlots.firstOrNull { it !in times } ?: "12:00"
                                openTimePicker(ctx, nextDefault) { picked ->
                                    if (picked !in times) times.add(picked)
                                    err = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add another time")
                        }
                    }
                }
                if (type == Category.FOOD_RESTRICTION) {
                    Text("Food category", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        catalogKeys.forEach { key ->
                            FilterChip(
                                selected = foodKey == key,
                                enabled = lastLogged == null,
                                onClick = { foodKey = key; err = null },
                                leadingIcon = { Icon(foodRestrictionIcon(key), null, modifier = Modifier.size(16.dp)) },
                                label = { Text(key.replace('_', ' ').replaceFirstChar(Char::uppercase)) }
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            openDatePicker(ctx, from.ifEmpty { episode.createdAt }, episode.createdAt, episode.targetVisitDate) {
                                from = it
                                if (until.isNotEmpty() && until < it) until = it
                            }
                        },
                        enabled = lastLogged == null,
                        modifier = Modifier.weight(1f)
                    ) { Text("From ${diaryDate(from.ifEmpty { episode.createdAt }, "MMM d")}") }
                    OutlinedButton(
                        onClick = {
                            openDatePicker(ctx, until.ifEmpty { episode.targetVisitDate }, lastLogged ?: from.ifEmpty { episode.createdAt }, episode.targetVisitDate) {
                                until = it
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("To ${diaryDate(until.ifEmpty { episode.targetVisitDate }, "MMM d")}") }
                }
                if (item != null && lastLogged == null) {
                    TextButton(onClick = onDelete) { Text("Remove from plan") }
                }
                err?.let { Text(it, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val distinctTimes = times.filter(::validTime).distinct()
                when {
                    label.trim().isEmpty() -> err = "Enter the instruction."
                    type == Category.MEDICATION && distinctTimes.isEmpty() -> err = "Choose a dose time."
                    type == Category.FOOD_RESTRICTION && foodKey == null -> err = "Choose a food category."
                    type == Category.MEDICATION -> onSave(
                        distinctTimes.mapIndexed { idx, t ->
                            CareDirective(
                                if (idx == 0 && item != null) item.id else recordId(),
                                episode.id, type, label.trim(), t,
                                Polarity.PERFORM, null,
                                startsOn = from, endsOn = until
                            )
                        }
                    )
                    else -> onSave(
                        listOf(
                            CareDirective(
                                item?.id ?: recordId(), episode.id, type, label.trim(), "",
                                if (type == Category.FOOD_RESTRICTION) Polarity.AVOID else Polarity.PERFORM,
                                if (type == Category.FOOD_RESTRICTION) foodKey else null,
                                startsOn = from, endsOn = until
                            )
                        )
                    )
                }
            }) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryChooserSheet(
    episodes: List<Episode>,
    currentId: Long,
    onDismiss: () -> Unit,
    onStartNew: () -> Unit,
    onSelect: (Long) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Diaries", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Button(onClick = onStartNew, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Start a new diary")
            }
            episodes.forEach { ep ->
                val isCurrent = ep.id == currentId
                val modeStr = if (ep.mode == Mode.POST_VISIT) "After visit" else "Before visit"
                Surface(
                    onClick = { onSelect(ep.id) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(if (isCurrent) 2.dp else 1.dp, if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(ep.patientName + if (ep.id == DemoDiary.id) " · Demo" else "", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "$modeStr · ${diaryDate(ep.createdAt)} – ${diaryDate(ep.closedAt ?: ep.targetVisitDate)} · ${ep.phase.name.lowercase()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailsSheet(
    diary: Diary,
    date: String,
    day: DailyLog?,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)? = null
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(diaryDate(date, "EEEE, MMM d, yyyy"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (day == null) {
                Text("Unlogged", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val deltaText = when (day.symptomDelta) {
                    Delta.BETTER -> "Better"
                    Delta.UNCHANGED -> "Unchanged"
                    Delta.WORSE -> "Worse"
                }
                Text("Severity · ${day.symptomSeverity}/5 ($deltaText)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                diary.entries.filter { it.dailyLogId == day.id && it.status in listOf(Status.TAKEN, Status.SKIPPED, Status.UNLOGGED) }
                    .forEach { entry ->
                        val label = diary.directives.firstOrNull { it.id == entry.directiveId }?.label ?: "Medication"
                        val st = when (entry.status) {
                            Status.TAKEN -> "Taken"
                            Status.SKIPPED -> "Skipped"
                            else -> "Unlogged"
                        }
                        val reason = entry.skipReasonChip?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        Text("• $label · $st$reason", style = MaterialTheme.typography.bodyMedium)
                    }
                day.responses.forEach { (q, a) ->
                    Column {
                        Text(q, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(a, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                day.anomalyNote?.takeIf { it.isNotBlank() }?.let {
                    Text("Note · $it", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (onEdit != null) {
                Button(onClick = onEdit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(if (day == null) "Add past entry" else "Edit check-in")
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Close") }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun AiKeyDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var key by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Personal AI key") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it; err = null },
                    label = { Text("API key") },
                    supportingText = { Text("Stored on this device. With a key, Sympal can use artificial intelligence to suggest care plans, summarize briefs, and tailor next-day questions. Save a blank field to clear your key.") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = key.trim()
                if (trimmed.isNotEmpty() && !trimmed.matches(Regex("gsk_[A-Za-z0-9_-]+"))) {
                    err = "Enter a valid API key (or leave blank to clear)."
                } else {
                    onSave(trimmed)
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
