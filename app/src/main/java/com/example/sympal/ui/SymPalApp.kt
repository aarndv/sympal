package com.example.sympal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.ui.theme.*
import kotlinx.coroutines.delay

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
    var showSavedCheck by remember { mutableStateOf(false) }

    LaunchedEffect(showSavedCheck) {
        if (showSavedCheck) {
            delay(1500)
            showSavedCheck = false
        }
    }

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
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Hi, ${episode.patientName}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = SymPalInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$modeLabel · Visit ${episode.targetVisitDate}" +
                                (if (active) "" else " · ${episode.phase.name.lowercase()}") + simulatedTag,
                            style = MaterialTheme.typography.bodySmall,
                            color = SymPalMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SymPalAqua.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "SymPal",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SymPalOcean,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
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
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(20.dp),
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("Check in", fontWeight = FontWeight.SemiBold) }
                )
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    val navItems = listOf(
                        "Today" to Icons.Rounded.Today,
                        "Plan" to Icons.AutoMirrored.Rounded.EventNote,
                        "Brief" to Icons.Rounded.Description,
                        "More" to Icons.Rounded.MoreHoriz
                    )
                    navItems.forEachIndexed { index, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when (tab) {
                0 -> TodayTab(
                    diary = diary,
                    progress = progress,
                    date = date,
                    post = post,
                    active = active,
                    catalog = state.catalog,
                    onOpenCheckIn = { checkInDate = it },
                    onOpenDetails = { detailsDate = it }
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

        // Quiet, restrained confirmation pill after saving a check-in
        AnimatedVisibility(
            visible = showSavedCheck,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SymPalMint,
                border = BorderStroke(1.dp, SymPalTeal.copy(alpha = 0.4f)),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SymPalTeal, modifier = Modifier.size(18.dp))
                    Text("Check-in saved", style = MaterialTheme.typography.labelMedium, color = SymPalOcean, fontWeight = FontWeight.SemiBold)
                }
            }
        }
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
                showSavedCheck = true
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
    post: Boolean,
    active: Boolean,
    catalog: Map<String, List<String>>,
    onOpenCheckIn: (String) -> Unit,
    onOpenDetails: (String) -> Unit
) {
    val episode = diary.episode
    val todayLog = diary.days.find { it.logDate == date }
    val todayMeds = diary.directives.filter { it.category == Category.MEDICATION && it.applies(date) }
    val takenToday = diary.entries.count { it.dailyLogId == todayLog?.id && it.status == Status.TAKEN }
    val loggedMedsToday = diary.entries.count { it.dailyLogId == todayLog?.id && it.status != Status.UNLOGGED }
    val isBaselineOnly = active && post && date == episode.createdAt &&
        todayLog != null && todayMeds.isNotEmpty() && loggedMedsToday == 0 &&
        todayLog.responses.isEmpty() && todayLog.anomalyNote.isNullOrBlank()

    // 1. Compact Today & Follow-Up Readiness Card
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SymPalCard,
        border = BorderStroke(1.dp, SymPalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SymPalAqua.copy(alpha = 0.5f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconBadge(
                        icon = if (todayLog != null && !isBaselineOnly) Icons.Rounded.EventAvailable else Icons.Rounded.EditCalendar,
                        container = SymPalCard,
                        tint = SymPalOcean
                    )
                    Column {
                        Text(
                            text = "Today · $date",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SymPalInk
                        )
                        val statusSummary = when {
                            todayLog == null -> "Not logged yet · under 1 min"
                            isBaselineOnly -> "Baseline logged · record today's doses"
                            else -> "Logged · Severity ${todayLog.symptomSeverity}/5"
                        }
                        Text(text = statusSummary, style = MaterialTheme.typography.bodySmall, color = SymPalMuted)
                    }
                }
                if (active) {
                    Spacer(Modifier.width(8.dp))
                    if (todayLog == null || isBaselineOnly) {
                        Button(
                            onClick = { onOpenCheckIn(date) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) { Text("Log now") }
                    } else {
                        OutlinedButton(
                            onClick = { onOpenCheckIn(date) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("Edit") }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Follow-up readiness", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = SymPalInk)
                    Text("${progress.readiness}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SymPalOcean)
                }
                LinearProgressIndicator(
                    progress = { progress.readiness / 100f },
                    color = SymPalTeal,
                    trackColor = SymPalAqua,
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                )
            }
        }
    }

    // 2. Two-Column Scannable Stat Tiles (explicit timeframes)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.CalendarMonth,
            badgeColor = SymPalAqua,
            iconTint = SymPalOcean,
            label = "Days logged",
            value = "${diary.days.size} of ${progress.map.size}",
            sublabel = "this diary"
        )
        if (post) {
            val todayValue = if (todayMeds.isNotEmpty()) "$takenToday of ${todayMeds.size}" else "${progress.taken} of ${progress.due}"
            val todayLabel = if (todayMeds.isNotEmpty()) "Doses taken today" else "Doses taken so far"
            val totalSub = if (todayMeds.isNotEmpty()) "${progress.taken}/${progress.due} total" else "this diary"
            StatTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Medication,
                badgeColor = SymPalMint,
                iconTint = SymPalTeal,
                label = todayLabel,
                value = todayValue,
                sublabel = totalSub
            )
        } else {
            val latestSev = diary.days.lastOrNull()?.symptomSeverity?.let { "$it / 5" } ?: "—"
            StatTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.MonitorHeart,
                badgeColor = SymPalMint,
                iconTint = SymPalTeal,
                label = "Latest severity",
                value = latestSev,
                sublabel = diary.days.lastOrNull()?.logDate?.takeLast(5) ?: "not logged"
            )
        }
    }

    // 3. Today's Care Reminders ABOVE the Treatment Map so reminders are always visible without scrolling!
    if (post) {
        val guidance = diary.directives.filter {
            it.applies(date) && it.category in listOf(Category.FOOD_RESTRICTION, Category.EXERCISE)
        }
        if (guidance.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                guidance.forEach { directive ->
                    val isFood = directive.category == Category.FOOD_RESTRICTION
                    val examples = if (isFood) catalog[directive.foodCatalogKey].orEmpty() else emptyList()
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isFood) SymPalAmberSoft else SymPalMint,
                        border = BorderStroke(1.dp, if (isFood) SymPalAmber.copy(alpha = 0.25f) else SymPalTeal.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconBadge(
                                icon = if (isFood) Icons.Rounded.Restaurant else Icons.AutoMirrored.Rounded.DirectionsWalk,
                                container = SymPalCard,
                                tint = if (isFood) SymPalAmber else SymPalTeal
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isFood) "Food reminder · ${directive.label}" else "Planned activity · ${directive.label}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SymPalInk
                                )
                                if (examples.isNotEmpty()) {
                                    Text(
                                        text = "e.g., ${examples.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SymPalMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 4. Compact Interactive Bounded Treatment Map (WeekCalendar by default, expandable to Full Month)
    TreatmentMapCalendarCard(
        diary = diary,
        progress = progress,
        currentDateIso = date,
        active = active,
        onDayClick = { dayIso ->
            if (active) onOpenCheckIn(dayIso) else onOpenDetails(dayIso)
        }
    )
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
                Surface(shape = RoundedCornerShape(12.dp), color = SymPalCloud, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = episode.instructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = SymPalMuted,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            if (diary.directives.isEmpty()) {
                Text("No medications or daily reminders added yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            diary.directives.sortedBy { it.scheduleTime }.forEach { item ->
                val range = "${item.startsOn.ifEmpty { episode.createdAt }} to ${item.endsOn.ifEmpty { episode.targetVisitDate }}"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (item.category == Category.MEDICATION && item.scheduleTime.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(10.dp), color = SymPalAqua) {
                            Text(
                                text = item.scheduleTime,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SymPalOcean,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        IconBadge(
                            icon = if (item.category == Category.FOOD_RESTRICTION) Icons.Rounded.Restaurant else Icons.AutoMirrored.Rounded.DirectionsWalk,
                            container = if (item.category == Category.FOOD_RESTRICTION) SymPalAmberSoft else SymPalMint,
                            tint = if (item.category == Category.FOOD_RESTRICTION) SymPalAmber else SymPalTeal
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(range, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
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

    // Miniature stylized A4 clinician brief preview card
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SymPalCard,
        border = BorderStroke(1.dp, SymPalBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Deep Ocean A4 header band
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SymPalOcean)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "PATIENT-REPORTED REGIMEN AND LOGS",
                    style = MaterialTheme.typography.labelSmall,
                    color = SymPalAqua,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${episode.patientName} · ${if (post) "After visit" else "Before visit"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${episode.createdAt} to ${episode.closedAt ?: episode.targetVisitDate}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 3 side-by-side KPI tiles matching the PDF's 3-box metric row
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BriefKpiTile(Modifier.weight(1f), "Check-ins", "${diary.days.size}/${progress.map.size}")
                    if (post) {
                        BriefKpiTile(Modifier.weight(1f), "Adherence", progress.adherence?.let { "$it%" } ?: "—")
                    } else {
                        BriefKpiTile(Modifier.weight(1f), "Visit", episode.targetVisitDate.takeLast(5))
                    }
                    BriefKpiTile(Modifier.weight(1f), "Readiness", "${progress.readiness}%")
                }

                diary.days.lastOrNull()?.let { latest ->
                    val deltaStr = when (latest.symptomDelta) {
                        Delta.BETTER -> "Better"
                        Delta.UNCHANGED -> "Unchanged"
                        Delta.WORSE -> "Worse"
                    }
                    Text(
                        "Latest check-in · ${latest.logDate} (${latest.symptomSeverity}/5 · $deltaStr)",
                        style = MaterialTheme.typography.bodySmall,
                        color = SymPalInk
                    )
                }
                if (episode.visitQuestions.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(12.dp), color = SymPalCloud, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("For the next visit", style = MaterialTheme.typography.labelSmall, color = SymPalOcean, fontWeight = FontWeight.SemiBold)
                            Text(episode.visitQuestions, style = MaterialTheme.typography.bodySmall, color = SymPalInk)
                        }
                    }
                }
            }
        }
    }

    // In-app 10-day symptom severity trend chart (Vico)
    SymptomTrendChartCard(diary = diary, throughDate = date)

    Button(onClick = onExportLocal, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(50.dp)) {
        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Generate & share PDF")
    }
    OutlinedButton(onClick = onExportAi, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Share PDF with AI summary")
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
    var footerTaps by remember { mutableIntStateOf(0) }
    var showDemoTools by remember { mutableStateOf(demoDayOffsetDays > 0) }

    Text("Diaries", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Button(onClick = onStartNew, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Start a new diary")
    }
    OutlinedButton(onClick = onSwitchDiary, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Switch diary or review archive")
    }

    if (!demo) {
        Text("Manage diary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (active) OutlinedButton(onClick = { onPhase(Phase.COMPLETED) }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) { Text("Complete diary") }
        if (episode.phase != Phase.ARCHIVED) OutlinedButton(onClick = { onPhase(Phase.ARCHIVED) }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) { Text("Archive diary") }
        if (!active) OutlinedButton(onClick = { onPhase(Phase.ACTIVE) }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) { Text("Reopen diary") }
    }

    Spacer(Modifier.height(12.dp))
    // Subtle footer: tap 3 times to toggle hidden Demo & testing tools so they never clutter the main UI
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                footerTaps += 1
                if (footerTaps >= 3) {
                    showDemoTools = !showDemoTools
                    footerTaps = 0
                }
            }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (showDemoTools) "SymPal · Offline patient diary (demo tools open)" else "SymPal · Offline patient diary",
            style = MaterialTheme.typography.labelSmall,
            color = SymPalMuted
        )
    }

    if (showDemoTools) {
        WireframeCard {
            Text("Demo & testing tools", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = SymPalOcean)
            if (demo) {
                OutlinedButton(onClick = onResetDemo, modifier = Modifier.fillMaxWidth()) { Text("Reset Marco Seed (Day 9)") }
                OutlinedButton(onClick = onMockDayTen, modifier = Modifier.fillMaxWidth()) { Text("Log Mock Day 10 Check-In") }
                OutlinedButton(onClick = { onNotifyTest(false) }, modifier = Modifier.fillMaxWidth()) { Text("Test Notification Now") }
                OutlinedButton(onClick = { onNotifyTest(true) }, modifier = Modifier.fillMaxWidth()) { Text("Schedule medication test in 1 minute") }
            }
            OutlinedButton(onClick = onSimulateNextDay, modifier = Modifier.fillMaxWidth()) { Text("Simulate next day (+1 day)") }
            if (demoDayOffsetDays > 0) {
                OutlinedButton(onClick = onResetSimulatedDate, modifier = Modifier.fillMaxWidth()) { Text("Reset simulated date (today)") }
            }
            OutlinedButton(onClick = onOpenAiKey, modifier = Modifier.fillMaxWidth()) { Text("AI API key") }
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, container: Color, tint: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container,
        modifier = Modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun StatTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    badgeColor: Color,
    iconTint: Color,
    label: String,
    value: String,
    sublabel: String = ""
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SymPalCard,
        border = BorderStroke(1.dp, SymPalBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconBadge(icon = icon, container = badgeColor, tint = iconTint)
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = SymPalMuted, maxLines = 1)
                Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SymPalInk)
                if (sublabel.isNotBlank()) {
                    Text(sublabel, style = MaterialTheme.typography.labelSmall, color = SymPalMuted)
                }
            }
        }
    }
}

@Composable
private fun BriefKpiTile(modifier: Modifier = Modifier, label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SymPalCloud,
        border = BorderStroke(1.dp, SymPalBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = SymPalMuted)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = SymPalOcean)
        }
    }
}

@Composable
private fun WireframeCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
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
