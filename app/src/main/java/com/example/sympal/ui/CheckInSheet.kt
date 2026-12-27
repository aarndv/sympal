package com.example.sympal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.ui.theme.*
import kotlinx.coroutines.launch

internal const val NEW_SYMPTOM_KEY = "New symptom today"
private const val SYMPTOM_STATUS_KEY = "Symptom check"

internal val symptomExamples = linkedMapOf(
    "Head and face" to listOf(
        "Headache", "Migraine", "Dizziness", "Lightheadedness",
        "Sinus pressure", "Jaw pain", "Facial swelling"
    ),
    "Eyes, ears, nose, and throat" to listOf(
        "Blurred vision", "Dry or itchy eyes", "Eye strain", "Earache",
        "Ringing in ears", "Stuffy or runny nose", "Sneezing", "Sore throat", "Hoarse voice"
    ),
    "Chest and breathing" to listOf(
        "Chest pain", "Chest tightness", "Shortness of breath", "Cough",
        "Phlegm or mucus", "Wheezing", "Fast or pounding heartbeat", "Palpitations"
    ),
    "Stomach and digestion" to listOf(
        "Stomach pain", "Heartburn or acid reflux", "Bloating", "Indigestion",
        "Nausea", "Vomiting", "Diarrhea", "Constipation", "Loss of appetite", "Abdominal cramps"
    ),
    "Neck, back, and shoulders" to listOf(
        "Neck pain", "Stiff neck", "Shoulder pain", "Upper back pain", "Lower back pain"
    ),
    "Arms, hands, legs, and feet" to listOf(
        "Joint pain", "Knee pain", "Hand or wrist pain", "Ankle or foot swelling",
        "Leg cramps", "Muscle aches", "Stiffness", "Numbness or tingling", "Cold hands or feet"
    ),
    "Skin, hair, and nails" to listOf(
        "Itching", "Rash", "Hives", "Redness", "Dry or flaky skin", "Swelling", "Bruising easily"
    ),
    "Whole body and energy" to listOf(
        "Fever", "Chills", "Night sweats", "Feeling tired or fatigued",
        "Weakness", "Body aches", "Fainting", "Unexplained weight change"
    ),
    "Mood, memory, and sleep" to listOf(
        "Trouble falling asleep", "Waking up at night", "Daytime sleepiness",
        "Feeling anxious", "Low mood", "Irritability", "Brain fog", "Difficulty concentrating"
    ),
    "Urinary and pelvic" to listOf(
        "Pain or burning when urinating", "Frequent urination",
        "Urgent need to urinate", "Lower belly pain", "Pelvic discomfort"
    )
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
        (diary.episode.questionsOn(date) + (day?.responses.orEmpty().keys - NEW_SYMPTOM_KEY - SYMPTOM_STATUS_KEY)).distinct()
    }
    val noActiveSymptom = remember(diary, date, prompts) {
        diary.episode.questionOverrides[date]?.isBlank() == true && prompts.isEmpty()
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
                if (noActiveSymptom) {
                    // Main symptom resolved and no questions left: hide initial Likert scale until they report feeling something
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SymPalCloud,
                        border = BorderStroke(1.dp, SymPalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .toggleable(hasNewSymptom, role = Role.Switch) {
                                        hasNewSymptom = it
                                        errorText = null
                                    },
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Are you feeling anything today?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (hasNewSymptom) "Describe what you’re feeling below" else "Leave off if you’re feeling symptom-free today",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SymPalMuted
                                    )
                                }
                                Switch(checked = hasNewSymptom, onCheckedChange = null)
                            }
                            AnimatedVisibility(visible = hasNewSymptom) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    OutlinedTextField(
                                        value = newSymptomText,
                                        onValueChange = { newSymptomText = it; errorText = null },
                                        label = { Text("What are you feeling?") },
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
                                    Text("How strong is it today?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    SeverityScale(severity) { severity = it; errorText = null }
                                }
                            }
                            errorText?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                } else {
                    val symptomPrompt = diary.symptoms.firstOrNull()?.symptomName?.trim()
                        ?.takeIf { it.isNotEmpty() && it.length <= 40 }
                        ?.let { "How strong is your ${it.lowercase()} today?" }
                        ?: "How strong are your symptoms today?"
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(symptomPrompt, style = MaterialTheme.typography.titleMedium)
                        SeverityScale(severity) { severity = it; errorText = null }
                        errorText?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                    }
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

                if (!noActiveSymptom) {
                    if (!showExtras) {
                        OutlinedButton(
                            onClick = { showExtras = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text("Add a note or new symptom") }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SymPalCloud,
                            border = BorderStroke(1.dp, SymPalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .toggleable(hasNewSymptom, role = Role.Switch) { hasNewSymptom = it },
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Record a new symptom",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (hasNewSymptom) "Describe the new symptom below" else "Turn on if you noticed something new today",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SymPalMuted
                                        )
                                    }
                                    Switch(checked = hasNewSymptom, onCheckedChange = null)
                                }
                                AnimatedVisibility(visible = hasNewSymptom) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                } else {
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
                    val effectiveSeverity = when {
                        noActiveSymptom && !hasNewSymptom -> 1
                        noActiveSymptom && hasNewSymptom && newSymptomText.trim().isEmpty() -> {
                            errorText = "Tell us what you’re feeling."
                            scope.launch { scroll.animateScrollTo(0) }
                            return@Button
                        }
                        severity !in 1..5 -> {
                            errorText = "Choose a severity from 1 to 5."
                            scope.launch { scroll.animateScrollTo(0) }
                            return@Button
                        }
                        else -> severity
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
                        } else if (noActiveSymptom) {
                            put(SYMPTOM_STATUS_KEY, "No symptoms today")
                        }
                    }
                    onSave(effectiveSeverity, medAnswers, note.trim(), finalResponses)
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

private fun areaStyle(area: String): Triple<ImageVector, Color, Color> = when (area) {
    "Head and face" -> Triple(Icons.Rounded.Face, SymPalAqua, SymPalOcean)
    "Eyes, ears, nose, and throat" -> Triple(Icons.Rounded.Visibility, SymPalMint, SymPalTeal)
    "Chest and breathing" -> Triple(Icons.Rounded.Air, SymPalAqua, SymPalOcean)
    "Stomach and digestion" -> Triple(Icons.Rounded.Sick, SymPalAmberSoft, SymPalAmber)
    "Neck, back, and shoulders" -> Triple(Icons.Rounded.AccessibilityNew, SymPalMint, SymPalTeal)
    "Arms, hands, legs, and feet" -> Triple(Icons.Rounded.PanTool, SymPalAqua, SymPalOcean)
    "Skin, hair, and nails" -> Triple(Icons.Rounded.Spa, SymPalMint, SymPalTeal)
    "Whole body and energy" -> Triple(Icons.Rounded.BatteryChargingFull, SymPalAmberSoft, SymPalAmber)
    "Mood, memory, and sleep" -> Triple(Icons.Rounded.Bedtime, SymPalAqua, SymPalOcean)
    else -> Triple(Icons.Rounded.WaterDrop, SymPalMint, SymPalTeal)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SymptomExamplesDialog(
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    var selectedArea by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SymPalCloud
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedArea != null) {
                    IconButton(onClick = { selectedArea = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = SymPalOcean)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = selectedArea ?: "Where do you feel it?",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = SymPalInk
                    )
                    Text(
                        text = if (selectedArea == null) "Choose a body area or feeling" else "Tap a symptom to add it",
                        style = MaterialTheme.typography.bodySmall,
                        color = SymPalMuted
                    )
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }

            val area = selectedArea
            if (area == null) {
                symptomExamples.entries.forEach { (groupName, items) ->
                    val (icon, badgeBg, iconTint) = areaStyle(groupName)
                    Surface(
                        onClick = { selectedArea = groupName },
                        shape = RoundedCornerShape(18.dp),
                        color = SymPalCard,
                        border = BorderStroke(1.dp, SymPalBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconBadge(icon = icon, container = badgeBg, tint = iconTint)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(groupName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = SymPalInk)
                                Text(
                                    text = items.take(3).joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SymPalMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = SymPalMuted)
                        }
                    }
                }
            } else {
                val (icon, badgeBg, iconTint) = areaStyle(area)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SymPalCard,
                    border = BorderStroke(1.dp, SymPalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IconBadge(icon = icon, container = badgeBg, tint = iconTint)
                            Text(area, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = SymPalInk)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            symptomExamples[area].orEmpty().forEach { symptom ->
                                Surface(
                                    onClick = { onPick(symptom) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = SymPalCloud,
                                    border = BorderStroke(1.dp, SymPalBorder)
                                ) {
                                    Text(
                                        text = symptom,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = SymPalInk,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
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
