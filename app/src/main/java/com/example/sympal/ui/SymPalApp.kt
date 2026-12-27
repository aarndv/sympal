package com.example.sympal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sympal.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SymPalApp(
    model: SymPalViewModel,
    onEnableReminders: (String) -> Unit,
    onNotifyTest: (Boolean) -> Unit
) {
    val state by model.state.collectAsState()
    val ctx = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var tab by remember { mutableIntStateOf(0) }
    var checkInDate by remember { mutableStateOf<String?>(null) }
    var detailsDate by remember { mutableStateOf<String?>(null) }
    var showDiaryChooser by remember { mutableStateOf(false) }
    var showIntake by remember { mutableStateOf(false) }
    var showCarePlanEditor by remember { mutableStateOf(false) }
    var transitionVisitDate by remember { mutableStateOf<String?>(null) }
    var showTailorFlow by remember { mutableStateOf(false) }
    var showQuestionDisclaimer by remember { mutableStateOf(false) }
    var showPreVisitQuestionsEditor by remember { mutableStateOf(false) }
    var showSymptomDetailsEditor by remember { mutableStateOf(false) }
    var showRemindersDialog by remember { mutableStateOf(false) }
    var showAiSummaryConfirm by remember { mutableStateOf(false) }
    var showAiKeyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        if (state.message.isNotBlank() && state.message != "Ready" && state.message != "Working…") {
            snackbarHostState.showSnackbar(state.message, duration = SnackbarDuration.Short)
        }
    }

    val diary = state.diary
    val progress = state.progress

    if (diary == null || progress == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text(state.message.ifBlank { "Loading…" }, style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }

    val episode = diary.episode
    val demo = episode.id == Marco.id
    val post = episode.mode == Mode.POST_VISIT
    val active = episode.phase == Phase.ACTIVE
    val date = if (demo) episode.targetVisitDate else minOf(localDate(), episode.targetVisitDate)
    val modeLabel = if (post) "After visit" else "Before visit"
    val simulatedTag = if (demoDayOffsetDays > 0) " · Sim $date (+${demoDayOffsetDays}d)" else ""

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "SymPal · ${episode.patientName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$modeLabel · Visit ${episode.targetVisitDate}" +
                                (if (active) "" else " · ${episode.phase.name.lowercase()}") + simulatedTag,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { showDiaryChooser = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Diaries")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        floatingActionButton = {
            if (active && tab <= 1) {
                ExtendedFloatingActionButton(
                    onClick = { checkInDate = date },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text("+ Check in", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    listOf("Today", "Plan", "Brief", "More").forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = {
                                Text(
                                    text = if (tab == index) "●" else "○",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when (tab) {
                0 -> TodayTab(
                    diary = diary,
                    progress = progress,
                    date = date,
                    demo = demo,
                    post = post,
                    active = active,
                    catalog = state.catalog,
                    onOpenCheckIn = { checkInDate = it },
                    onOpenDetails = { detailsDate = it },
                    onNotifyTest = { onNotifyTest(false) },
                    onPickReminderTime = {
                        openTimePicker(ctx, episode.reminderTime ?: "19:00", onEnableReminders)
                    }
                )
                1 -> PlanTab(
                    diary = diary,
                    date = date,
                    demo = demo,
                    post = post,
                    active = active,
                    onEditCarePlan = { showCarePlanEditor = true },
                    onOpenReminders = { showRemindersDialog = true },
                    onTailorQuestions = { showTailorFlow = true },
                    onEditPreVisitQuestions = { showQuestionDisclaimer = true },
                    onContinueAfterVisit = {
                        val minIso = maxOf(episode.createdAt, diary.days.lastOrNull()?.logDate ?: episode.createdAt)
                        val initialIso = maxOf(localDate(), episode.targetVisitDate, minIso)
                        openDatePicker(ctx, initialIso, minIso = minIso) { picked ->
                            transitionVisitDate = picked
                        }
                    },
                    onEditSymptomDetails = { showSymptomDetailsEditor = true }
                )
                2 -> BriefTab(
                    diary = diary,
                    progress = progress,
                    date = date,
                    post = post,
                    onExportLocal = { model.export(false) },
                    onExportAi = { showAiSummaryConfirm = true }
                )
                else -> MoreTab(
                    episode = episode,
                    demo = demo,
                    active = active,
                    onStartNew = { showIntake = true },
                    onSwitchDiary = { showDiaryChooser = true },
                    onPhase = { model.phase(it) },
                    onResetDemo = { model.resetDemoState() },
                    onMockDayTen = { model.mockDayTen() },
                    onNotifyTest = onNotifyTest,
                    onSimulateNextDay = { model.simulateNextDay() },
                    onResetSimulatedDate = { model.resetSimulatedDate() },
                    onOpenAiKey = { showAiKeyDialog = true }
                )
            }

            // Extra bottom breathing room for the FAB
            Spacer(Modifier.height(72.dp))
        }
    }

    // === MODAL BOTTOM SHEETS & DIALOGS ===
    checkInDate?.let { targetDate ->
        CheckInSheet(
            diary = diary,
            date = targetDate,
            onDismiss = { checkInDate = null },
            onSave = { sev, answers, note, responses ->
                checkInDate = null
                model.checkIn(targetDate, sev, answers, note, responses)
            }
        )
    }

    detailsDate?.let { targetDate ->
        DayDetailsSheet(
            diary = diary,
            date = targetDate,
            day = diary.days.find { it.logDate == targetDate },
            onDismiss = { detailsDate = null }
        )
    }

    if (showDiaryChooser) {
        DiaryChooserSheet(
            episodes = state.episodes,
            currentId = episode.id,
            onDismiss = { showDiaryChooser = false },
            onStartNew = {
                showDiaryChooser = false
                showIntake = true
            },
            onSelect = { id ->
                showDiaryChooser = false
                tab = 0
                model.open(id)
            }
        )
    }

    if (showIntake) {
        IntakeSheet(
            currentEpisode = episode,
            model = model,
            catalog = state.catalog,
            onDismiss = { showIntake = false },
            onCreate = { name, mode, start, end, visitQ, sym, onset, freq, trig, rem, sev, plan ->
                showIntake = false
                tab = 0
                model.create(name, mode, start, end, visitQ, sym, onset, freq, trig, rem, sev, plan)
            }
        )
    }

    if (showCarePlanEditor) {
        CarePlanSheet(
            title = "Your care plan",
            episode = episode,
            diary = diary,
            model = model,
            catalog = state.catalog,
            onDismiss = { showCarePlanEditor = false },
            onSave = { plan ->
                showCarePlanEditor = false
                model.updatePlan(plan)
            }
        )
    }

    transitionVisitDate?.let { nextVisit ->
        val upgraded = episode.copy(mode = Mode.POST_VISIT, targetVisitDate = nextVisit)
        CarePlanSheet(
            title = "After-visit care plan",
            episode = upgraded,
            diary = diary.copy(episode = upgraded),
            model = model,
            catalog = state.catalog,
            onDismiss = { transitionVisitDate = null },
            onSave = { plan ->
                transitionVisitDate = null
                model.transitionToPostVisit(nextVisit, plan)
            }
        )
    }

    if (showTailorFlow) {
        val profile = diary.symptoms.firstOrNull()
        if (profile != null) {
            TailorQuestionsFlow(
                context = QuestionContext(
                    profile.symptomName, profile.typicalFrequency,
                    profile.knownTriggers, profile.remediesTried,
                    episode.visitQuestions, episode.prompts
                ),
                model = model,
                onDismiss = { showTailorFlow = false },
                onConfirm = { lines ->
                    showTailorFlow = false
                    model.updatePlan(CarePlan(episode.instructions, lines, episode.questionOverrides, diary.directives))
                }
            )
        } else {
            showTailorFlow = false
        }
    }

    if (showQuestionDisclaimer) {
        QuestionEditDisclaimerDialog(
            onDismiss = { showQuestionDisclaimer = false },
            onContinue = {
                showQuestionDisclaimer = false
                showPreVisitQuestionsEditor = true
            }
        )
    }

    if (showPreVisitQuestionsEditor) {
        var text by remember(episode.prompts) { mutableStateOf(episode.prompts) }
        ModalBottomSheet(onDismissRequest = { showPreVisitQuestionsEditor = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Daily questions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Every day · one question per line") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        showPreVisitQuestionsEditor = false
                        model.updatePlan(CarePlan(questions = text.trim()))
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Save questions") }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showSymptomDetailsEditor) {
        val profile = diary.symptoms.firstOrNull()
        var triggers by remember(profile) { mutableStateOf(profile?.knownTriggers.orEmpty()) }
        var remedies by remember(profile) { mutableStateOf(profile?.remediesTried.orEmpty()) }
        var visitQs by remember(episode) { mutableStateOf(episode.visitQuestions) }
        ModalBottomSheet(onDismissRequest = { showSymptomDetailsEditor = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Symptom details & visit questions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(value = triggers, onValueChange = { triggers = it }, label = { Text("What seems to bring it on?") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = remedies, onValueChange = { remedies = it }, label = { Text("What have you tried?") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = visitQs, onValueChange = { visitQs = it }, label = { Text("What would you like to ask at your visit?") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        showSymptomDetailsEditor = false
                        model.updateDetails(visitQs.trim(), triggers.trim(), remedies.trim())
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Save details") }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showRemindersDialog) {
        var time by remember(episode.reminderTime) { mutableStateOf(episode.reminderTime ?: "19:00") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showRemindersDialog = false },
            title = { Text("Reminders") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = time,
                        onValueChange = { time = it; err = null },
                        label = { Text("Daily check-in time (HH:mm)") },
                        supportingText = { Text("Clear to turn off all reminders. Includes medication reminders at each dose time.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    err?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = time.trim()
                    if (trimmed.isNotEmpty() && !validTime(trimmed)) {
                        err = "Use HH:mm."
                    } else {
                        showRemindersDialog = false
                        if (trimmed.isEmpty()) model.reminders(null) else onEnableReminders(trimmed)
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRemindersDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAiSummaryConfirm) {
        AlertDialog(
            onDismissRequest = { showAiSummaryConfirm = false },
            title = { Text("Share PDF with AI summary") },
            text = { Text("Use artificial intelligence to draft a short summary from your totals and dated notes?") },
            confirmButton = {
                TextButton(onClick = {
                    showAiSummaryConfirm = false
                    model.export(true)
                }) { Text("Use AI") }
            },
            dismissButton = { TextButton(onClick = { showAiSummaryConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showAiKeyDialog) {
        AiKeyDialog(
            onDismiss = { showAiKeyDialog = false },
            onSave = {
                showAiKeyDialog = false
                model.key(it)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayTab(
    diary: Diary,
    progress: Progress,
    date: String,
    demo: Boolean,
    post: Boolean,
    active: Boolean,
    catalog: Map<String, List<String>>,
    onOpenCheckIn: (String) -> Unit,
    onOpenDetails: (String) -> Unit,
    onNotifyTest: () -> Unit,
    onPickReminderTime: () -> Unit
) {
    val episode = diary.episode
    val todayLog = diary.days.find { it.logDate == date }
    val todayMeds = diary.directives.filter { it.category == Category.MEDICATION && it.applies(date) }
    val loggedMedsToday = diary.entries.count { it.dailyLogId == todayLog?.id && it.status != Status.UNLOGGED }
    val isBaselineOnly = active && post && date == episode.createdAt &&
        todayLog != null && todayMeds.isNotEmpty() && loggedMedsToday == 0 &&
        todayLog.responses.isEmpty() && todayLog.anomalyNote.isNullOrBlank()

    // 1. At-a-glance Today's Status Card
    WireframeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Today · $date",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                val statusSummary = when {
                    todayLog == null -> "Not logged yet · takes under a minute"
                    isBaselineOnly -> "Baseline logged · record today's doses"
                    else -> buildString {
                        append("Logged · Severity ${todayLog.symptomSeverity}/5")
                        if (post && todayMeds.isNotEmpty()) append(" · $loggedMedsToday of ${todayMeds.size} doses logged")
                    }
                }
                Text(
                    text = statusSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (active) {
                Spacer(Modifier.width(8.dp))
                if (todayLog == null || isBaselineOnly) {
                    Button(onClick = { onOpenCheckIn(date) }) { Text("Log now") }
                } else {
                    OutlinedButton(onClick = { onOpenCheckIn(date) }) { Text("Edit") }
                }
            }
        }
    }

    // 2. Follow-Up Readiness Card
    WireframeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Follow-up readiness", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("${progress.readiness}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { progress.readiness / 100f },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
        )
        Text(
            text = buildString {
                append("${diary.days.size} of ${progress.map.size} days logged")
                if (post) append(" · ${progress.taken} of ${progress.due} doses taken")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Honest check-ins and skipped-dose reasons both count toward readiness.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    // 3. Interactive Bounded Treatment Map Grid
    val rowsByDate = remember(diary.days) { diary.days.associateBy { it.logDate } }
    val allDates = remember(episode) { episode.dates() }
    val visibleDates = if (allDates.size <= 20) allDates else allDates.takeLast(20)
    WireframeCard {
        Text("Treatment map", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            text = "■ Complete   ◧ Partial / skipped with reason   □ Unlogged   ·   Tap a day",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        visibleDates.chunked(5).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0 until 5) {
                    val dayIso = week.getOrNull(i)
                    if (dayIso == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val st = progress.map[dayIso] ?: DayStatus.UNLOGGED
                        val log = rowsByDate[dayIso]
                        val isFuture = dayIso > date
                        val isToday = dayIso == date
                        val (bg, border, fg) = when {
                            isFuture -> Triple(Color(0xFFFAFAFA), Color(0xFFE6E6E6), Color(0xFFB0B0B0))
                            st == DayStatus.COMPLETE -> Triple(Color(0xFF1A1A1A), Color(0xFF1A1A1A), Color.White)
                            st == DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> Triple(Color(0xFFDCDCDC), Color(0xFF444444), Color(0xFF111111))
                            else -> Triple(Color.White, Color(0xFFCCCCCC), Color(0xFF555555))
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = BorderStroke(if (isToday) 2.dp else 1.dp, if (isToday) Color(0xFF111111) else border),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .then(
                                    if (!isFuture) Modifier.clickable {
                                        if (active) onOpenCheckIn(dayIso) else onOpenDetails(dayIso)
                                    } else Modifier
                                )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = dayIso.takeLast(5),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = fg
                                )
                                Text(
                                    text = if (log != null) "${log.symptomSeverity}/5" else "—",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fg
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 4. Today's Care Reminders (Post-visit only)
    if (post) {
        val guidance = diary.directives.filter {
            it.applies(date) && it.category in listOf(Category.FOOD_RESTRICTION, Category.EXERCISE)
        }
        if (guidance.isNotEmpty()) {
            Text("Today's care reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            guidance.forEach { directive ->
                WireframeCard {
                    val isFood = directive.category == Category.FOOD_RESTRICTION
                    Text(
                        text = if (isFood) "Food reminder" else "Planned activity",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(directive.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    if (isFood) {
                        val examples = catalog[directive.foodCatalogKey].orEmpty()
                        if (examples.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                examples.forEach { dish ->
                                    AssistChip(onClick = {}, label = { Text(dish) })
                                }
                            }
                        }
                    }
                }
            }
        }

        if (demo) {
            OutlinedButton(onClick = onNotifyTest, modifier = Modifier.fillMaxWidth()) {
                Text("Preview check-in alert")
            }
        } else if (active) {
            OutlinedButton(onClick = onPickReminderTime, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (episode.reminderTime == null) "Set daily alert"
                    else "Daily alert · ${episode.reminderTime} · Change"
                )
            }
        }
    }
}

@Composable
private fun PlanTab(
    diary: Diary,
    date: String,
    demo: Boolean,
    post: Boolean,
    active: Boolean,
    onEditCarePlan: () -> Unit,
    onOpenReminders: () -> Unit,
    onTailorQuestions: () -> Unit,
    onEditPreVisitQuestions: () -> Unit,
    onContinueAfterVisit: () -> Unit,
    onEditSymptomDetails: () -> Unit
) {
    val episode = diary.episode
    if (post) {
        Text("Care plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        WireframeCard {
            if (episode.instructions.isNotBlank()) {
                Text(episode.instructions, style = MaterialTheme.typography.bodyMedium)
            }
            if (diary.directives.isEmpty()) {
                Text("No medications or daily reminders added yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            diary.directives.sortedBy { it.scheduleTime }.forEach {
                val range = "${it.startsOn.ifEmpty { episode.createdAt }} to ${it.endsOn.ifEmpty { episode.targetVisitDate }}"
                Text("• ${it.label} ${it.scheduleTime}".trim(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text("  $range", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (active) {
            Button(onClick = onEditCarePlan, modifier = Modifier.fillMaxWidth()) {
                Text("Edit care and questions")
            }
            if (!demo) {
                OutlinedButton(onClick = onOpenReminders, modifier = Modifier.fillMaxWidth()) {
                    Text("Reminders · ${episode.reminderTime ?: "off"}")
                }
            }
        }
    } else if (active && !demo) {
        WireframeCard {
            Text("Had your consultation?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "Continue this diary with your doctor's medications, food reminders, and next follow-up date.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(onClick = onContinueAfterVisit, modifier = Modifier.fillMaxWidth()) {
                Text("Continue after your visit")
            }
        }
    }

    Text("Daily check-in questions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    WireframeCard {
        val activeQs = episode.questionsOn(date)
        if (activeQs.isEmpty()) {
            Text("No daily questions set.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        activeQs.forEach { q ->
            Text("• $q", style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (active) {
        OutlinedButton(onClick = onTailorQuestions, modifier = Modifier.fillMaxWidth()) {
            Text("Tailor daily questions")
        }
        if (!post) {
            Button(onClick = onEditPreVisitQuestions, modifier = Modifier.fillMaxWidth()) {
                Text("Edit daily questions")
            }
        }
    }

    Text("Symptom profile & visit questions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    WireframeCard {
        diary.symptoms.forEach { s ->
            Text("${s.symptomName} · since ${s.onsetDate}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text("Frequency · ${s.typicalFrequency}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (s.knownTriggers.isNotBlank()) {
                Text("Triggers · ${s.knownTriggers}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (s.remediesTried.isNotBlank()) {
                Text("Tried · ${s.remediesTried}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (episode.visitQuestions.isNotBlank()) {
            Text("Visit questions · ${episode.visitQuestions}", style = MaterialTheme.typography.bodyMedium)
        } else {
            Text("No questions for your visit added yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (active && !demo) {
        OutlinedButton(onClick = onEditSymptomDetails, modifier = Modifier.fillMaxWidth()) {
            Text("Edit symptom details & visit questions")
        }
    }
}

@Composable
private fun BriefTab(
    diary: Diary,
    progress: Progress,
    date: String,
    post: Boolean,
    onExportLocal: () -> Unit,
    onExportAi: () -> Unit
) {
    val episode = diary.episode
    Text("Visit brief", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    WireframeCard {
        Text("Patient-Reported Regimen and Logs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            "${episode.patientName} · ${if (post) "After visit" else "Before visit"} · ${episode.createdAt} to ${episode.closedAt ?: episode.targetVisitDate}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("Check-ins · ${diary.days.size} of ${progress.map.size} days logged", style = MaterialTheme.typography.bodyMedium)
        Text("Follow-up readiness · ${progress.readiness}%", style = MaterialTheme.typography.bodyMedium)
        if (post) {
            val adherenceText = progress.adherence?.let { "$it% (${progress.taken} of ${progress.due} doses)" } ?: "No doses due yet"
            Text("Medication adherence · $adherenceText", style = MaterialTheme.typography.bodyMedium)
        }
        diary.days.lastOrNull()?.let { latest ->
            val deltaStr = when (latest.symptomDelta) {
                Delta.BETTER -> "Better"
                Delta.UNCHANGED -> "Unchanged"
                Delta.WORSE -> "Worse"
            }
            Text("Latest check-in · ${latest.logDate} (${latest.symptomSeverity}/5 · $deltaStr)", style = MaterialTheme.typography.bodyMedium)
        }
        if (episode.visitQuestions.isNotBlank()) {
            Text("Visit questions · ${episode.visitQuestions}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    // In-app 10-day symptom severity trend chart (monochrome)
    SymptomTrendCard(diary = diary, throughDate = date)

    Button(onClick = onExportLocal, modifier = Modifier.fillMaxWidth().height(50.dp)) {
        Text("Generate & share PDF")
    }
    OutlinedButton(onClick = onExportAi, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Text("Share PDF with AI summary")
    }
}

@Composable
private fun SymptomTrendCard(diary: Diary, throughDate: String) {
    val dates = remember(diary.episode, throughDate) {
        diary.episode.dates().filter { it <= throughDate }.takeLast(10)
    }
    val logsByDate = remember(diary.days) { diary.days.associateBy { it.logDate } }
    WireframeCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Symptom trend", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("Severity 1–5", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (dates.isEmpty() || logsByDate.isEmpty()) {
            Text("Log check-ins to see your symptom trend.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .padding(vertical = 8.dp)
            ) {
                val left = 12f
                val right = size.width - 12f
                val top = 8f
                val bottom = size.height - 8f
                val spanY = bottom - top

                // Horizontal grid lines for severity 1..5
                for (sev in 1..5) {
                    val y = bottom - (sev - 1) / 4f * spanY
                    drawLine(
                        color = if (sev == 1 || sev == 5) Color(0xFFD0D0D0) else Color(0xFFECECEC),
                        start = Offset(left, y),
                        end = Offset(right, y),
                        strokeWidth = 2f
                    )
                }

                val path = Path()
                var connected = false
                val points = mutableListOf<Offset>()
                dates.forEachIndexed { idx, d ->
                    val log = logsByDate[d]
                    if (log == null) {
                        connected = false
                    } else {
                        val x = if (dates.size == 1) (left + right) / 2f
                            else left + idx * (right - left) / (dates.size - 1)
                        val y = bottom - (log.symptomSeverity - 1) / 4f * spanY
                        points.add(Offset(x, y))
                        if (connected) path.lineTo(x, y) else path.moveTo(x, y)
                        connected = true
                    }
                }
                if (points.size >= 2) {
                    drawPath(path, color = Color(0xFF1A1A1A), style = Stroke(width = 5f, cap = StrokeCap.Round))
                }
                points.forEach { pt ->
                    drawCircle(color = Color(0xFF1A1A1A), radius = 8f, center = pt)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(dates.first().takeLast(5), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (dates.size > 1) {
                    Text(dates.last().takeLast(5), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun MoreTab(
    episode: Episode,
    demo: Boolean,
    active: Boolean,
    onStartNew: () -> Unit,
    onSwitchDiary: () -> Unit,
    onPhase: (Phase) -> Unit,
    onResetDemo: () -> Unit,
    onMockDayTen: () -> Unit,
    onNotifyTest: (Boolean) -> Unit,
    onSimulateNextDay: () -> Unit,
    onResetSimulatedDate: () -> Unit,
    onOpenAiKey: () -> Unit
) {
    Text("Diaries", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Button(onClick = onStartNew, modifier = Modifier.fillMaxWidth()) { Text("Start a new diary") }
    OutlinedButton(onClick = onSwitchDiary, modifier = Modifier.fillMaxWidth()) { Text("Switch diary or review archive") }

    Text(if (demo) "Demo tools" else "Manage diary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    if (!demo) {
        if (active) OutlinedButton(onClick = { onPhase(Phase.COMPLETED) }, modifier = Modifier.fillMaxWidth()) { Text("Complete diary") }
        if (episode.phase != Phase.ARCHIVED) OutlinedButton(onClick = { onPhase(Phase.ARCHIVED) }, modifier = Modifier.fillMaxWidth()) { Text("Archive diary") }
        if (!active) OutlinedButton(onClick = { onPhase(Phase.ACTIVE) }, modifier = Modifier.fillMaxWidth()) { Text("Reopen diary") }
    } else {
        OutlinedButton(onClick = onResetDemo, modifier = Modifier.fillMaxWidth()) { Text("Reset Marco Seed (Day 9)") }
        OutlinedButton(onClick = onMockDayTen, modifier = Modifier.fillMaxWidth()) { Text("Log Mock Day 10 Check-In") }
        OutlinedButton(onClick = { onNotifyTest(false) }, modifier = Modifier.fillMaxWidth()) { Text("Test Notification Now") }
        OutlinedButton(onClick = { onNotifyTest(true) }, modifier = Modifier.fillMaxWidth()) { Text("Schedule medication test in 1 minute") }
    }

    Text("Testing & AI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    OutlinedButton(onClick = onSimulateNextDay, modifier = Modifier.fillMaxWidth()) { Text("Simulate next day (+1 day)") }
    if (demoDayOffsetDays > 0) {
        OutlinedButton(onClick = onResetSimulatedDate, modifier = Modifier.fillMaxWidth()) { Text("Reset simulated date (today)") }
    }
    OutlinedButton(onClick = onOpenAiKey, modifier = Modifier.fillMaxWidth()) { Text("AI API key") }
}

@Composable
private fun WireframeCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}
