package com.example.sympal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.ui.theme.*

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
    var showSymptomPicker by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sheet header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Daily check-in",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = date,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }

            // Severity section (tactile tonal 1–5 selector)
            val severityLabels = listOf("", "Mild", "Noticeable", "Moderate", "Strong", "Severe")
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SymPalCloud,
                border = BorderStroke(1.dp, SymPalBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = diary.symptoms.firstOrNull()?.symptomName ?: "Symptom severity",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (severity in 1..5) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SymPalAqua
                            ) {
                                Text(
                                    text = "$severity · ${severityLabels[severity]}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SymPalOcean,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (1..5).forEach { level ->
                            val selected = severity == level
                            val selectedBg = when (level) {
                                1 -> SymPalMint
                                2 -> SymPalAqua
                                3 -> SymPalTeal.copy(alpha = 0.25f)
                                4 -> SymPalTeal
                                else -> SymPalOcean
                            }
                            val selectedFg = if (level >= 4) Color.White else SymPalOcean
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) selectedBg else SymPalCard,
                                border = BorderStroke(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) SymPalOcean else SymPalBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { severity = level; errorText = null }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$level",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) selectedFg else SymPalInk
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1 · Mild", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("5 · Severe", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Post-visit medications
            if (meds.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(10.dp), color = SymPalAqua, modifier = Modifier.size(32.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Medication, contentDescription = null, tint = SymPalOcean, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = "Medications",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (dueIds.size >= 3) {
                        OutlinedButton(
                            onClick = {
                                dueIds.forEach { id ->
                                    if (medStatuses[id] == Status.UNLOGGED) medStatuses[id] = Status.TAKEN
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Mark ${dueIds.size} unlogged doses due as taken")
                        }
                    }
                    meds.forEach { med ->
                        val status = medStatuses[med.id] ?: Status.UNLOGGED
                        val reason = medReasons[med.id].orEmpty()
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SymPalCard,
                            border = BorderStroke(1.dp, SymPalBorder)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(shape = RoundedCornerShape(10.dp), color = SymPalAqua) {
                                        Text(
                                            text = med.scheduleTime,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = SymPalOcean,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                    Text(
                                        text = med.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                // Unified 3-segment pill toggle
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = SymPalCloud,
                                    border = BorderStroke(1.dp, SymPalBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(
                                            Triple(Status.TAKEN, "Taken", SymPalTeal),
                                            Triple(Status.SKIPPED, "Skipped", SymPalAmber),
                                            Triple(Status.UNLOGGED, "Later", SymPalOcean)
                                        ).forEach { (st, label, accent) ->
                                            val isSel = status == st
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(38.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (isSel) accent else Color.Transparent)
                                                    .clickable { medStatuses[med.id] = st },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (isSel) Color.White else SymPalMuted
                                                )
                                            }
                                        }
                                    }
                                }
                                if (status == Status.SKIPPED) {
                                    Text(
                                        text = "Reason (optional · helps your doctor)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        (skipReasons + listOfNotNull(reason.takeIf { it.isNotBlank() })).distinct()
                                            .forEach { chip ->
                                                FilterChip(
                                                    selected = reason == chip,
                                                    onClick = {
                                                        medReasons[med.id] = if (reason == chip) "" else chip
                                                    },
                                                    label = { Text(chip) }
                                                )
                                            }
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
                        text = "Daily questions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    prompts.forEach { q ->
                        val currentAns = questionAnswers[q].orEmpty()
                        if (isYesNoQuestion(q) && (currentAns.isBlank() || currentAns in quickYesNo)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(q, style = MaterialTheme.typography.bodyMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    quickYesNo.forEach { opt ->
                                        FilterChip(
                                            selected = currentAns == opt,
                                            onClick = {
                                                questionAnswers[q] = if (currentAns == opt) "" else opt
                                            },
                                            label = { Text(opt) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = currentAns,
                                onValueChange = { questionAnswers[q] = it },
                                label = { Text(q) },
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

            // New symptom checkbox toggle
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = hasNewSymptom,
                        onCheckedChange = { hasNewSymptom = it }
                    )
                    Text(
                        text = "I'm feeling a new symptom today",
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

            errorText?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Button(
                onClick = {
                    if (severity !in 1..5) {
                        errorText = "Choose a severity from 1 to 5."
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
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Save check-in")
            }
            Spacer(Modifier.height(12.dp))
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
