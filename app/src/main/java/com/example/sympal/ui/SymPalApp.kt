package com.example.sympal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.R
import com.example.sympal.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SymPalApp(
    model: SymPalViewModel,
    onEnableReminders: (String) -> Unit,
    onNotifyTest: (Boolean) -> Unit,
    onSharePdf: (java.io.File) -> Unit
) {
    val state by model.state.collectAsState()
    val ctx = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableIntStateOf(0) }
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
    BackHandler(enabled = tab != 0) { tab = 0 }

    LaunchedEffect(state.message) {
        if (state.message.isNotBlank() && state.message != "Ready" && state.message != "Working…") {
            val message = state.message.replace(Regex("""\b\d{4}-\d{2}-\d{2}\b""")) {
                runCatching { diaryDate(it.value) }.getOrDefault(it.value)
            }
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    val diary = state.diary
    val progress = state.progress

    if (diary == null || progress == null) {
        Box(Modifier.fillMaxSize().background(SymPalCloud), contentAlignment = Alignment.Center) {
            SymPalLoadingCard(
                title = state.message.ifBlank { "Opening Sympal…" },
                subtitle = "Preparing your offline diary.",
                aiIcon = false
            )
        }
        return
    }

    val episode = diary.episode
    val demo = episode.id == DemoDiary.id
    val post = episode.mode == Mode.POST_VISIT
    val active = episode.phase == Phase.ACTIVE
    val date = episode.closedAt ?: if (demo) episode.targetVisitDate else minOf(state.currentDate, episode.targetVisitDate)
    val scrollStates = List(3) { rememberScrollState() }
    LaunchedEffect(episode.id) { scrollStates.forEach { it.scrollTo(0) } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(painterResource(R.drawable.sympal_mark), null, Modifier.size(36.dp))
                Text("Sympal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = SymPalInk)
                Spacer(Modifier.weight(1f))
                Surface(
                    onClick = { showDiaryChooser = true }, shape = CircleShape, color = SymPalCard,
                    modifier = Modifier.widthIn(max = 180.dp).semantics { contentDescription = "Switch diary" }
                ) {
                    Row(
                        Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.PersonOutline, null, Modifier.size(20.dp), tint = SymPalOcean)
                        Text(
                            episode.patientName + if (demo) " · Demo" else "",
                            Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(20.dp))
                    }
                }
            }
        },
        bottomBar = {
            DiaryNavigation(
                tab = tab,
                active = active,
                checkedInToday = diary.days.any { it.logDate == date },
                onSelect = { tab = it },
                onCheckIn = { checkInDate = date }
            )
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            if (tab == 0) {
                key(episode.id) {
                    TodayTab(
                        diary = diary,
                        progress = progress,
                        date = date,
                        post = post,
                        active = active,
                        catalog = state.catalog,
                        onOpenDetails = { detailsDate = it },
                        onPlan = { tab = 1 },
                        onBrief = { tab = 2 }
                    )
                }
            } else {
                Column(
                    modifier = Modifier.widthIn(max = 620.dp).fillMaxSize()
                        .verticalScroll(scrollStates[tab - 1])
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (demoDayOffsetDays > 0) {
                        Text("Simulated date · ${diaryDate(state.currentDate)}", color = SymPalOcean)
                    }
                    when (tab) {
                        1 -> PlanTab(
                            diary = diary,
                            date = date,
                            demo = demo,
                            post = post,
                            active = active,
                            catalog = state.catalog,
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
                            onOpenReminders = { showRemindersDialog = true },
                            onPhase = { model.phase(it) },
                            onResetDemo = { model.resetDemoState() },
                            onMockDayTen = { model.mockDayTen() },
                            onNotifyTest = onNotifyTest,
                            onSimulateNextDay = { model.simulateNextDay() },
                            onResetSimulatedDate = { model.resetSimulatedDate() },
                            onOpenAiKey = { showAiKeyDialog = true }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (state.busy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SymPalInk.copy(alpha = 0.22f))
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    SymPalLoadingCard(
                        title = state.message.ifBlank { "Working…" },
                        subtitle = "Just a moment while we update your diary.",
                        aiIcon = false
                    )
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
                model.checkIn(targetDate, sev, answers, note, responses)
            }
        )
    }

    detailsDate?.let { targetDate ->
        DayDetailsSheet(
            diary = diary,
            date = targetDate,
            day = diary.days.find { it.logDate == targetDate },
            onDismiss = { detailsDate = null },
            onEdit = if (active && targetDate != date) ({
                detailsDate = null
                checkInDate = targetDate
            }) else null
        )
    }

    state.pdf?.let { pdfFile ->
        PdfPreviewSheet(
            file = pdfFile,
            onDismiss = { model.shared() },
            onShare = { file ->
                model.shared()
                onSharePdf(file)
            }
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
                    symptom = profile.symptomName,
                    frequency = profile.typicalFrequency,
                    triggers = profile.knownTriggers,
                    remedies = profile.remediesTried,
                    visitQuestion = episode.visitQuestions,
                    existingDailyQuestions = episode.prompts,
                    careInstructions = episode.instructions,
                    careItems = diary.directives.map { it.label }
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
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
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
                        model.updatePlan(CarePlan(questions = text.trim(), overrides = episode.questionOverrides))
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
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
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Save details") }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showRemindersDialog) {
        var time by remember(episode.reminderTime) { mutableStateOf(episode.reminderTime ?: "19:00") }
        var enabled by remember { mutableStateOf(episode.reminderTime != null) }
        AlertDialog(
            onDismissRequest = { showRemindersDialog = false },
            title = { Text("Reminders") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Daily check-in and doses", Modifier.weight(1f))
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                    if (enabled) {
                        DiaryRow(Icons.Rounded.Schedule, "Daily check-in", diaryTime(time)) {
                            openTimePicker(ctx, time) { time = it }
                        }
                        Text("Medication reminders follow the times in your care plan.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showRemindersDialog = false
                    if (enabled) onEnableReminders(time) else model.reminders(null)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRemindersDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAiSummaryConfirm) {
        AlertDialog(
            onDismissRequest = { showAiSummaryConfirm = false },
            title = { Text("Share PDF with AI summary") },
            text = { Text("Use artificial intelligence to draft a short summary from your totals, dated notes, and answers? You can share the PDF when it’s ready.") },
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

@Composable
internal fun DiaryNavigation(
    tab: Int,
    active: Boolean,
    onSelect: (Int) -> Unit,
    onCheckIn: () -> Unit,
    checkedInToday: Boolean = false
) {
    // Reserve the raised area in the scaffold so the entire circle receives touches.
    val buttonSlot = 80.dp
    val labelGap = 6.dp
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(top = if (active) 22.dp + labelGap else 0.dp)) {
            HorizontalDivider(Modifier.testTag("navigationEdge"))
            Surface(color = SymPalCard, modifier = Modifier.fillMaxWidth()) {
                NavigationBar(
                    containerColor = SymPalCard,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    val tabs = listOf(
                        "Today" to Icons.Rounded.Today,
                        "Plan" to Icons.AutoMirrored.Rounded.EventNote,
                        "Brief" to Icons.Rounded.Description,
                        "More" to Icons.Rounded.MoreHoriz
                    )
                    tabs.forEachIndexed { index, (label, icon) ->
                        if (index == 2 && active) Spacer(Modifier.width(buttonSlot))
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { onSelect(index) },
                            icon = { Icon(icon, contentDescription = null) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = SymPalMint, selectedIconColor = SymPalOcean,
                                selectedTextColor = SymPalOcean, unselectedIconColor = SymPalMuted
                            ),
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
        if (active) {
            Column(
                Modifier.align(Alignment.TopCenter).width(buttonSlot)
                    .clickable(role = Role.Button, onClick = onCheckIn),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(72.dp).testTag("checkInCircle"),
                    shape = CircleShape, color = SymPalCard, shadowElevation = 3.dp
                ) {
                    Box(
                        Modifier.padding(4.dp).background(if (checkedInToday) SymPalTeal else SymPalOcean, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (checkedInToday) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(38.dp),
                            tint = SymPalCard
                        )
                    }
                }
                Spacer(Modifier.height(labelGap))
                Text(
                    text = if (checkedInToday) "Checked in" else "Check in",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (checkedInToday) SymPalTeal else SymPalOcean,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
