package com.example.sympal.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.ui.theme.*

@Composable
internal fun PlanTab(
    diary: Diary, date: String, demo: Boolean, post: Boolean, active: Boolean,
    catalog: Map<String, List<String>>,
    onEditCarePlan: () -> Unit, onOpenReminders: () -> Unit,
    onTailorQuestions: () -> Unit, onEditPreVisitQuestions: () -> Unit,
    onContinueAfterVisit: () -> Unit, onEditSymptomDetails: () -> Unit
) {
    val episode = diary.episode
    Text(if (post) "Your care plan" else "Before your visit", style = MaterialTheme.typography.headlineMedium)
    if (post) {
        DiaryCard {
            SectionTitle("Care schedule", "Edit", onEditCarePlan.takeIf { active })
            if (episode.instructions.isNotBlank()) Text(episode.instructions, style = MaterialTheme.typography.bodyMedium)
            if (diary.directives.isEmpty()) {
                Text(if (active) "Add your doctor’s instructions, medicines or activities here." else "No scheduled care.",
                    style = MaterialTheme.typography.bodyMedium, color = SymPalMuted)
            }
            val groups = listOf(
                Triple(Category.MEDICATION, "Medicines", diary.directives.filter { it.category == Category.MEDICATION }.sortedBy { it.scheduleTime }),
                Triple(Category.FOOD_RESTRICTION, "Food limits", diary.directives.filter { it.category == Category.FOOD_RESTRICTION }),
                Triple(Category.EXERCISE, "Activities", diary.directives.filter { it.category == Category.EXERCISE })
            ).filter { it.third.isNotEmpty() }

            groups.forEachIndexed { groupIndex, (category, heading, items) ->
                if (groupIndex > 0) HorizontalDivider()
                Text(heading, style = MaterialTheme.typography.titleSmall, color = SymPalMuted)
                items.forEach { item ->
                    val start = item.startsOn.ifEmpty { episode.createdAt }
                    val end = item.endsOn.ifEmpty { episode.targetVisitDate }
                    val range = if (start == end) diaryDate(start) else "${diaryDate(start, "MMM d")} – ${diaryDate(end)}"
                    when (category) {
                        Category.MEDICATION -> DiaryRow(Icons.Rounded.Medication, item.label, "${diaryTime(item.scheduleTime)} · $range")
                        Category.FOOD_RESTRICTION -> {
                            val examples = catalog[item.foodCatalogKey].orEmpty()
                            val detail = if (examples.isEmpty()) range else "e.g. ${examples.joinToString(", ")} · $range"
                            DiaryRow(Icons.Rounded.Restaurant, item.label, detail, SymPalAmberSoft, SymPalAmber)
                        }
                        Category.EXERCISE -> DiaryRow(Icons.AutoMirrored.Rounded.DirectionsWalk, item.label, range, SymPalMint, SymPalTeal)
                    }
                }
            }
            if (active && !demo) {
                HorizontalDivider()
                DiaryRow(Icons.Rounded.NotificationsNone, "Reminders",
                    episode.reminderTime?.let { "Daily at ${diaryTime(it)} and at dose times" } ?: "Off",
                    onClick = onOpenReminders)
            }
        }
    }

    DiaryCard {
        SectionTitle("Daily questions", "Edit", (if (post) onEditCarePlan else onEditPreVisitQuestions).takeIf { active })
        val questions = episode.questionsOn(date)
        if (questions.isEmpty()) {
            Text(if (active) "Choose a few questions to answer at check-in." else "No questions for this date.",
                style = MaterialTheme.typography.bodyMedium, color = SymPalMuted)
        }
        questions.forEachIndexed { i, q -> Text("${i + 1}.  $q", style = MaterialTheme.typography.bodyMedium) }
        if (active) {
            FilledTonalButton(onClick = onTailorQuestions, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Tailor daily questions")
            }
        }
    }

    DiaryCard {
        SectionTitle("Symptom details", "Edit", onEditSymptomDetails.takeIf { active && !demo })
        diary.symptoms.forEach { s ->
            DiaryRow(Icons.Rounded.MonitorHeart, s.symptomName, "${s.typicalFrequency} · Since ${diaryDate(s.onsetDate)}")
            if (s.knownTriggers.isNotBlank()) Text("Triggers · ${s.knownTriggers}", style = MaterialTheme.typography.bodyMedium)
            if (s.remediesTried.isNotBlank()) Text("Tried · ${s.remediesTried}", style = MaterialTheme.typography.bodyMedium)
        }
        HorizontalDivider()
        Text("Questions for your visit", style = MaterialTheme.typography.titleSmall)
        Text(episode.visitQuestions.ifBlank { if (active && !demo) "Tap Edit to add a question for your doctor." else "No questions recorded." },
            style = MaterialTheme.typography.bodyMedium)
    }
    if (!post && active && !demo) {
        DiaryCard {
            DiaryRow(Icons.Rounded.EventAvailable, "Had your consultation?",
                "Add your doctor’s care plan and next visit date.", onClick = onContinueAfterVisit)
        }
    }
}

@Composable
internal fun BriefTab(
    diary: Diary, progress: Progress, date: String, post: Boolean,
    onExportLocal: () -> Unit, onExportAi: () -> Unit
) {
    val episode = diary.episode
    Text("Visit brief", style = MaterialTheme.typography.headlineMedium)
    DiaryCard {
        DiaryRow(Icons.Rounded.Description, episode.patientName,
            "${diaryDate(episode.createdAt)} – ${diaryDate(episode.closedAt ?: episode.targetVisitDate)}")
        HorizontalDivider()
        BriefMetric("Days logged", "${diary.days.size} of ${progress.map.size}")
        if (post && diary.directives.any { it.category == Category.MEDICATION }) {
            BriefMetric("Doses taken", "${progress.taken} of ${progress.due}" + (progress.adherence?.let { " ($it%)" } ?: ""))
        }
        BriefMetric("Follow-up readiness", "${progress.readiness}%")
        Text(
            if (post) "Readiness reflects the details you record, including reasons for skipped doses."
            else "Readiness reflects your check-ins and symptom details.",
            style = MaterialTheme.typography.bodySmall, color = SymPalMuted
        )
        if (episode.visitQuestions.isNotBlank()) {
            HorizontalDivider()
            Text("For your doctor", style = MaterialTheme.typography.titleSmall)
            Text(episode.visitQuestions, style = MaterialTheme.typography.bodyMedium)
        }
    }
    SymptomTrendChartCard(diary, date)
    Button(onClick = onExportLocal, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
        Icon(Icons.Rounded.IosShare, null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Generate & share PDF")
    }
    TextButton(onClick = onExportAi, modifier = Modifier.fillMaxWidth()) {
        Text("Share PDF with AI summary")
    }
}

@Composable
private fun BriefMetric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleMedium, color = SymPalOcean)
    }
}

@Composable
internal fun MoreTab(
    episode: Episode, demo: Boolean, active: Boolean, onStartNew: () -> Unit,
    onSwitchDiary: () -> Unit, onPhase: (Phase) -> Unit, onResetDemo: () -> Unit,
    onMockDayTen: () -> Unit, onNotifyTest: (Boolean) -> Unit, onSimulateNextDay: () -> Unit,
    onResetSimulatedDate: () -> Unit, onOpenAiKey: () -> Unit
) {
    var pendingPhase by remember(episode.id) { mutableStateOf<Phase?>(null) }
    var showDemoTools by remember { mutableStateOf(demoDayOffsetDays > 0) }
    Text("Diaries & settings", style = MaterialTheme.typography.headlineMedium)
    Button(onClick = onStartNew, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
        Icon(Icons.Rounded.Add, null)
        Spacer(Modifier.width(8.dp))
        Text("Start a new diary")
    }
    DiaryCard {
        DiaryRow(Icons.Rounded.SwapHoriz, "Switch diary", "View all diaries and archives", onClick = onSwitchDiary)
        if (!demo) {
            HorizontalDivider()
            Text(episode.patientName, style = MaterialTheme.typography.titleMedium)
            if (active) DiaryRow(Icons.Rounded.TaskAlt, "Complete diary") { pendingPhase = Phase.COMPLETED }
            if (episode.phase != Phase.ARCHIVED) DiaryRow(Icons.Rounded.Archive, "Archive diary") { pendingPhase = Phase.ARCHIVED }
            if (!active) DiaryRow(Icons.Rounded.Unarchive, "Reopen diary") { onPhase(Phase.ACTIVE) }
        }
    }
    DiaryCard {
        DiaryRow(Icons.Rounded.Key, "Personal AI key", "Optional AI features", onClick = onOpenAiKey)
        if (BuildConfig.DEBUG) {
            HorizontalDivider()
            DiaryRow(Icons.Rounded.Build, "Demo & testing tools", if (showDemoTools) "Hide tools" else "Show tools") {
                showDemoTools = !showDemoTools
            }
        }
    }
    if (BuildConfig.DEBUG && showDemoTools) {
        DiaryCard {
            if (demo) {
                OutlinedButton(onClick = onResetDemo, modifier = Modifier.fillMaxWidth()) { Text("Reset ${DemoDiary.episode.patientName}’s demo (Day 9)") }
                OutlinedButton(onClick = onMockDayTen, modifier = Modifier.fillMaxWidth()) { Text("Log Mock Day 10 Check-In") }
                OutlinedButton(onClick = { onNotifyTest(false) }, modifier = Modifier.fillMaxWidth()) { Text("Test Notification Now") }
                OutlinedButton(onClick = { onNotifyTest(true) }, modifier = Modifier.fillMaxWidth()) { Text("Schedule medication test in 1 minute") }
            }
            OutlinedButton(onClick = onSimulateNextDay, modifier = Modifier.fillMaxWidth()) { Text("Simulate next day (+1 day)") }
            if (demoDayOffsetDays > 0) OutlinedButton(onClick = onResetSimulatedDate, modifier = Modifier.fillMaxWidth()) { Text("Reset simulated date (today)") }
        }
    }
    pendingPhase?.let { phase ->
        val action = if (phase == Phase.COMPLETED) "Complete" else "Archive"
        AlertDialog(
            onDismissRequest = { pendingPhase = null },
            title = { Text("$action this diary?") },
            text = { Text("Reminders will pause. You can still review entries, share the visit brief and reopen the diary later.") },
            confirmButton = { TextButton(onClick = { pendingPhase = null; onPhase(phase) }) { Text(action) } },
            dismissButton = { TextButton(onClick = { pendingPhase = null }) { Text("Cancel") } }
        )
    }
}
