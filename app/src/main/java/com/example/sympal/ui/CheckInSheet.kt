package com.example.sympal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.ui.theme.*
import kotlinx.coroutines.launch

internal const val NEW_SYMPTOM_KEY = "New symptom today"

internal val symptomExamples = linkedMapOf(
    "Head and face" to listOf("Headache", "Dizziness", "Blurred vision", "Ear pain", "Sore throat"),
    "Chest and breathing" to listOf("Chest pain", "Shortness of breath", "Cough", "Wheezing", "Fast heartbeat"),
    "Stomach and digestion" to listOf("Stomach pain", "Nausea", "Vomiting", "Diarrhea", "Constipation", "Loss of appetite"),
    "Back, muscles, and joints" to listOf("Back pain", "Joint pain", "Muscle aches", "Stiffness", "Swelling"),
    "Skin" to listOf("Itching", "Rash", "Redness", "Dry skin"),
    "Whole body and energy" to listOf("Fever", "Feeling tired", "Chills", "Weakness", "Fainting"),
    "Mood and sleep" to listOf("Trouble sleeping", "Feeling anxious", "Low mood", "Difficulty concentrating"),
    "Urinary" to listOf("Pain when urinating", "Frequent urination", "Lower belly pain")
)

private val skipReasons = listOf("Forgot", "Away from home", "Late shift", "Other")
private val quickYesNo = listOf("Yes", "No", "Not sure")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CheckInSheet(
    diary: Diary,
    date: String,
    onDismiss: () -> Unit,
    onSave: (severity: Int, answers: Map<Long, Answer>, note: String, responses: Map<String, String>) -> Unit
) {
    val day = remember(diary, date) { diary.days.find { it.logDate == date } }
    val previousEntries = remember(diary, day) {
        diary.entries.filter { it.dailyLogId == day?.id }.associateBy { it.directiveId }
    }
    val meds = remember(diary, date) {
        diary.directives.filter { it.applies(date) && it.category == Category.MEDICATION }
            .sortedBy { it.scheduleTime }
    }
    val dueIds = remember(meds, date, previousEntries) {
        meds.filter {
            (date < localDate() || (it.scheduleTime <= localTime() && date == localDate())) &&
                previousEntries[it.id]?.status in listOf(null, Status.UNLOGGED)
        }.map { it.id }.toSet()
    }
    val prompts = remember(diary, date, day) {
        (diary.episode.questionsOn(date) + (day?.responses.orEmpty().keys - NEW_SYMPTOM_KEY)).distinct()
    }

    var severity by remember(day) { mutableIntStateOf(day?.symptomSeverity ?: 0) }
    val medStatuses = remember(meds, previousEntries) {
        mutableStateMapOf<Long, Status>().apply {
            meds.forEach { put(it.id, previousEntries[it.id]?.status ?: Status.UNLOGGED) }
        }
    }
    val medReasons = remember(meds, previousEntries) {
        mutableStateMapOf<Long, String>().apply {
            meds.forEach { put(it.id, previousEntries[it.id]?.skipReasonChip.orEmpty()) }
        }
    }
    val questionAnswers = remember(prompts, day) {
        mutableStateMapOf<String, String>().apply {
            prompts.forEach { put(it, day?.responses?.get(it).orEmpty()) }
        }
    }
    val initialNewSymptom = remember(day) { day?.responses?.get(NEW_SYMPTOM_KEY).orEmpty() }
    var hasNewSymptom by remember(day) { mutableStateOf(initialNewSymptom.isNotBlank()) }
    var newSymptomText by remember(day) { mutableStateOf(initialNewSymptom) }
    var note by remember(day) { mutableStateOf(day?.anomalyNote.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showExtras by remember { mutableStateOf(hasNewSymptom || note.isNotBlank()) }
    var showSymptomPicker by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                    .verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (day == null) "Daily check-in" else "Edit check-in", style = MaterialTheme.typography.titleLarge)
                        Text(diaryDate(date, "EEEE, MMM d, yyyy"), style = MaterialTheme.typography.bodyMedium, color = SymPalMuted)
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                val symptomPrompt = diary.symptoms.firstOrNull()?.symptomName?.trim()
                    ?.takeIf { it.isNotEmpty() && it.length <= 40 }
                    ?.let { "How strong is your ${it.lowercase()} today?" }
                    ?: "How strong are your symptoms today?"
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(symptomPrompt, style = MaterialTheme.typography.titleMedium)
                    SeverityScale(severity) { severity = it; errorText = null }
                    errorText?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                }

                if (meds.isNotEmpty()) {
                    HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Medications", style = MaterialTheme.typography.titleMedium)
                        Text("Choose Later to leave a dose unlogged.", style = MaterialTheme.typography.bodySmall, color = SymPalMuted)
                    }
                    val stillDue = dueIds.filter { medStatuses[it] == Status.UNLOGGED }
                    if (dueIds.size >= 3 && stillDue.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { stillDue.forEach { medStatuses[it] = Status.TAKEN } },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Mark all due doses as taken (${stillDue.size})") }
                    }
                    meds.forEach { med ->
                        val status = medStatuses[med.id] ?: Status.UNLOGGED
                        val reason = medReasons[med.id].orEmpty()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(med.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                Text(diaryTime(med.scheduleTime), style = MaterialTheme.typography.titleSmall, color = SymPalOcean)
                            }
                            DoseChoice(status) { medStatuses[med.id] = it }
                            AnimatedVisibility(visible = status == Status.SKIPPED) {
                                Column {
                                    Text("What got in the way? (optional)", style = MaterialTheme.typography.bodyMedium)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        (skipReasons + listOfNotNull(reason.takeIf { it.isNotBlank() })).distinct().forEach { chip ->
                                            FilterChip(
                                                selected = reason == chip,
                                                onClick = { medReasons[med.id] = if (reason == chip) "" else chip },
                                                label = { Text(chip) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Daily questions
                if (prompts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Daily questions (optional)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        prompts.forEach { q ->
                            val currentAns = questionAnswers[q].orEmpty()
                            if (isYesNoQuestion(q) && (currentAns.isBlank() || currentAns in quickYesNo)) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(q, style = MaterialTheme.typography.bodyMedium)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        quickYesNo.forEach { opt ->
                                            FilterChip(
                                                selected = currentAns == opt,
                                                onClick = {
                                                    questionAnswers[q] = if (currentAns == opt) "" else opt
                                                },
                                                label = { Text(opt) }
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(q, style = MaterialTheme.typography.bodyMedium)
                                OutlinedTextField(
                                    value = currentAns,
                                    onValueChange = { questionAnswers[q] = it },
                                    label = { Text("Your answer") },
                                    placeholder = {
                                        Text(
                                            if (q.startsWith("When ", ignoreCase = true))
                                                "e.g., This morning, 3:00 PM, or Not today"
                                            else "Type your answer"
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = false,
                                    maxLines = 3
                                )
                            }
                        }
                    }
                }

                if (!showExtras) {
                    OutlinedButton(
                        onClick = { showExtras = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Add a note or new symptom") }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(hasNewSymptom, role = Role.Checkbox) { hasNewSymptom = it },
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = hasNewSymptom, onCheckedChange = null)
                            Text(
                                text = "Record a new symptom",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (hasNewSymptom) {
                            OutlinedTextField(
                                value = newSymptomText,
                                onValueChange = { newSymptomText = it },
                                label = { Text("What new symptom are you feeling?") },
                                placeholder = { Text("e.g., dizziness or nausea") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                onClick = { showSymptomPicker = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Browse examples by area or feeling")
                            }
                        }
                    }

                    // Optional note
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )
                }

            }
            HorizontalDivider()
            Button(
                onClick = {
                    if (severity !in 1..5) {
                        errorText = "Choose a severity from 1 to 5."
                        scope.launch { scroll.animateScrollTo(0) }
                        return@Button
                    }
                    val medAnswers = meds.associate { med ->
                        val st = medStatuses[med.id] ?: Status.UNLOGGED
                        med.id to Answer(st, medReasons[med.id]?.takeIf { st == Status.SKIPPED && it.isNotBlank() })
                    }
                    val finalResponses = buildMap {
                        questionAnswers.forEach { (k, v) ->
                            if (v.trim().isNotEmpty()) put(k, v.trim())
                        }
                        if (hasNewSymptom && newSymptomText.trim().isNotEmpty()) {
                            put(NEW_SYMPTOM_KEY, newSymptomText.trim())
                        }
                    }
                    onSave(severity, medAnswers, note.trim(), finalResponses)
                },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth().heightIn(min = 50.dp)
            ) {
                Text(if (day == null) "Save check-in" else "Save changes")
            }
        }
    }

    if (showSymptomPicker) {
        SymptomExamplesDialog(
            onDismiss = { showSymptomPicker = false },
            onPick = { picked ->
                newSymptomText = if (newSymptomText.isBlank()) picked else "${newSymptomText.trim()}, $picked"
                showSymptomPicker = false
            }
        )
    }
}

@Composable
fun SymptomExamplesDialog(
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    var selectedArea by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(selectedArea ?: "What area or feeling is it related to?") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selectedArea == null) {
                    symptomExamples.keys.forEach { area ->
                        OutlinedButton(
                            onClick = { selectedArea = area },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(area) }
                    }
                } else {
                    symptomExamples[selectedArea].orEmpty().forEach { symptom ->
                        OutlinedButton(
                            onClick = { onPick(symptom) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(symptom) }
                    }
                }
            }
        },
        confirmButton = {
            if (selectedArea != null) {
                TextButton(onClick = { selectedArea = null }) { Text("Back") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DoseChoice(status: Status, onSelect: (Status) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Status.TAKEN to "Taken", Status.SKIPPED to "Skipped", Status.UNLOGGED to "Later").forEach { (value, label) ->
            val selected = value == status
            val accent = when (value) {
                Status.TAKEN -> SymPalTeal
                Status.SKIPPED -> SymPalAmber
                else -> SymPalOcean
            }
            Surface(
                selected = selected, onClick = { onSelect(value) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                shape = MaterialTheme.shapes.small,
                color = if (selected && value != Status.UNLOGGED) accent else if (selected) SymPalAqua else SymPalCloud,
                contentColor = if (selected && value != Status.UNLOGGED) SymPalCard else if (selected) accent else SymPalMuted,
                border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, accent) else null
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
