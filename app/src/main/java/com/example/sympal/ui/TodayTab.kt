package com.example.sympal.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.ui.theme.*

@Composable
internal fun TodayTab(
    diary: Diary, progress: Progress, date: String, post: Boolean, active: Boolean,
    catalog: Map<String, List<String>>,
    onOpenDetails: (String) -> Unit, onPlan: () -> Unit, onBrief: () -> Unit
) {
    val episode = diary.episode
    val log = diary.days.find { it.logDate == date }
    val care = if (post && active) diary.directives.filter { it.applies(date) }
        .sortedBy { it.scheduleTime.ifEmpty { "24:00" } } else emptyList()
    val past = episode.id != DemoDiary.id && date < localDate()
    val summary = when {
        !active -> "${diaryDate(episode.createdAt)} – ${diaryDate(date)}"
        log != null -> "Checked in · Severity ${log.symptomSeverity} of 5"
        past -> "Last day of this diary"
        else -> "No check-in yet · Tap + to log today"
    }

    // Measure the available space after the app bar, system insets and navigation.
    // Keep a scroll fallback for enlarged text and unusually long patient-entered labels.
    BoxWithConstraints(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
        val compact = maxHeight < 620.dp
        val compactReadiness = maxHeight < 640.dp
        val roomy = maxHeight >= 680.dp
        val gap = when {
            roomy -> 15.dp
            maxHeight < 550.dp -> 6.dp
            compact -> 9.dp
            else -> 12.dp
        }
        Column(
            Modifier.fillMaxSize().testTag("todayDashboard").verticalScroll(rememberScrollState())
                .padding(horizontal = if (maxWidth < 380.dp) 14.dp else 20.dp)
                .padding(top = if (compact) 2.dp else 8.dp, bottom = gap),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
                Text(
                    when (episode.phase) {
                        Phase.ACTIVE -> diaryDate(date, "EEEE, MMM d")
                        Phase.ARCHIVED -> "Archived diary"
                        Phase.COMPLETED -> "Completed diary"
                    },
                    modifier = Modifier.semantics { heading() },
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium
                )
                if (!active) {
                    Text(summary, style = MaterialTheme.typography.bodyMedium, color = SymPalMuted)
                } else {
                    val checkedIn = log != null
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (checkedIn) SymPalMint else SymPalAqua.copy(alpha = 0.7f),
                        border = BorderStroke(
                            1.dp,
                            if (checkedIn) SymPalTeal.copy(alpha = 0.35f) else SymPalOcean.copy(alpha = 0.2f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = if (compact) 1.dp else 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (checkedIn) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = if (checkedIn) SymPalTeal else SymPalOcean,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = when {
                                    checkedIn -> "Checked in today · Severity ${log!!.symptomSeverity} of 5"
                                    past -> "Not logged · Last day of this diary"
                                    else -> "Not checked in yet"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (checkedIn) SymPalOcean else SymPalInk
                            )
                        }
                    }
                }
                if (demoDayOffsetDays > 0) Text("Simulated date · ${diaryDate(localDate())}", color = SymPalOcean)
            }

            if (care.isNotEmpty()) {
                DailyCare(
                    title = if (past) "Care for ${diaryDate(date, "MMM d")}" else "Today’s care",
                    care = care,
                    entries = diary.entries.filter { it.dailyLogId == log?.id }.associateBy { it.directiveId },
                    catalog = catalog, compact = compact, roomy = roomy, onPlan = onPlan
                )
            }

            key(episode.id, date, episode.targetVisitDate, episode.closedAt) {
                TreatmentMapCalendarCard(diary, progress, date, compact, onOpenDetails)
            }
            VisitReadiness(diary, progress, compactReadiness, onBrief)
        }
    }
}

private fun Category.careTitle() = when (this) {
    Category.MEDICATION -> "Medicines"
    Category.FOOD_RESTRICTION -> "Food limits"
    Category.EXERCISE -> "Activities"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyCare(
    title: String, care: List<CareDirective>, entries: Map<Long, DirectiveLog>,
    catalog: Map<String, List<String>>, compact: Boolean, roomy: Boolean, onPlan: () -> Unit
) {
    val groups = care.groupBy { it.category }
    val overflow = care.size > 4
    // Keep the usual two doses separate. Busy schedules still show every category.
    val rows = groups.flatMap { (category, items) ->
        if (!overflow || (category == Category.MEDICATION && items.size <= 2 && !compact)) {
            items.map { listOf(it) }
        } else listOf(items)
    }
    var showAll by remember { mutableStateOf(false) }
    var selectedGroup by remember { mutableStateOf<Category?>(null) }
    var selectedFood by remember { mutableStateOf<CareDirective?>(null) }
    val rowHeight = when {
        roomy -> 54.dp
        compact -> 40.dp
        else -> 46.dp
    }
    Surface(
        shape = MaterialTheme.shapes.large, color = SymPalCard,
        border = BorderStroke(1.dp, SymPalBorder)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = if (compact) 0.dp else 4.dp, bottom = if (compact) 6.dp else 12.dp)) {
            SectionTitle(title, if (overflow) "See all" else "View plan") {
                if (overflow) showAll = true else onPlan()
            }
            rows.forEachIndexed { index, items ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 46.dp))
                val modifier = Modifier.heightIn(min = rowHeight)
                if (items.size == 1) {
                    val item = items.single()
                    val onFoodTap = if (item.category == Category.FOOD_RESTRICTION &&
                        catalog[item.foodCatalogKey].orEmpty().isNotEmpty()
                    ) ({ selectedFood = item }) else null
                    CareLine(item, entries[item.id], catalog, modifier.padding(vertical = if (compact) 1.dp else 3.dp), onFoodTap)
                } else {
                    CareGroup(items, entries, modifier) { selectedGroup = items.first().category }
                }
            }
        }
    }

    if (showAll || selectedGroup != null) {
        fun close() {
            showAll = false
            selectedGroup = null
        }
        ModalBottomSheet(
            onDismissRequest = ::close,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SymPalCard
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(selectedGroup?.careTitle() ?: title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = ::close) { Text("Close") }
                }
                groups.forEach { (category, items) ->
                    if (showAll || category == selectedGroup) {
                        if (showAll) {
                            Text(category.careTitle(), Modifier.padding(top = 14.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleMedium)
                        }
                        items.forEachIndexed { index, item ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 46.dp))
                            val onFoodTap = if (item.category == Category.FOOD_RESTRICTION &&
                                catalog[item.foodCatalogKey].orEmpty().isNotEmpty()
                            ) ({ selectedFood = item }) else null
                            CareLine(item, entries[item.id], catalog, Modifier.heightIn(min = 64.dp).padding(vertical = 6.dp), onFoodTap)
                        }
                    }
                }
                TextButton(onClick = { close(); onPlan() }, modifier = Modifier.fillMaxWidth()) { Text("View plan") }
            }
        }
    }

    selectedFood?.let { foodItem ->
        FoodExamplesSheet(
            label = foodItem.label,
            foodCatalogKey = foodItem.foodCatalogKey,
            examples = catalog[foodItem.foodCatalogKey].orEmpty(),
            onDismiss = { selectedFood = null }
        )
    }
}

@Composable
private fun CareGroup(
    items: List<CareDirective>, entries: Map<Long, DirectiveLog>, modifier: Modifier, onClick: () -> Unit
) {
    val category = items.first().category
    val preview = if (category == Category.MEDICATION) {
        val recorded = items.count { entries[it.id]?.status in listOf(Status.TAKEN, Status.SKIPPED) }
        if (recorded > 0) "$recorded of ${items.size} doses logged"
        else items.joinToString(" · ") { diaryTime(it.scheduleTime) }
    } else items.joinToString(" · ") { it.label }
    Surface(onClick = onClick, color = SymPalCard, shape = MaterialTheme.shapes.small, modifier = modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CareIcon(category)
            Column(Modifier.weight(1f)) {
                Text("${category.careTitle()} (${items.size})", style = MaterialTheme.typography.titleSmall)
                Text(preview, style = MaterialTheme.typography.bodySmall, color = SymPalMuted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = SymPalOcean, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun CareIcon(category: Category, foodCatalogKey: String? = null) {
    val (icon, background, tint) = when (category) {
        Category.MEDICATION -> Triple(Icons.Rounded.Medication, SymPalAqua, SymPalOcean)
        Category.FOOD_RESTRICTION -> Triple(foodRestrictionIcon(foodCatalogKey), SymPalAmberSoft, SymPalAmber)
        Category.EXERCISE -> Triple(Icons.AutoMirrored.Rounded.DirectionsWalk, SymPalMint, SymPalTeal)
    }
    Surface(shape = MaterialTheme.shapes.small, color = background, modifier = Modifier.size(34.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint) }
    }
}

@Composable
private fun CareLine(
    item: CareDirective,
    entry: DirectiveLog?,
    catalog: Map<String, List<String>>,
    modifier: Modifier,
    onClick: (() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CareIcon(item.category, item.foodCatalogKey)
            Column(Modifier.weight(1f)) {
                Text(item.label, style = MaterialTheme.typography.titleSmall)
                if (item.category == Category.FOOD_RESTRICTION) {
                    val examples = catalog[item.foodCatalogKey].orEmpty()
                    if (examples.isNotEmpty()) {
                        Text(
                            examples.take(3).joinToString(", ", prefix = "e.g. "),
                            style = MaterialTheme.typography.bodySmall,
                            color = SymPalMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (item.category == Category.MEDICATION) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(diaryTime(item.scheduleTime), style = MaterialTheme.typography.titleSmall, color = SymPalOcean)
                    when (entry?.status) {
                        Status.TAKEN -> Text("Taken", style = MaterialTheme.typography.bodySmall, color = SymPalTeal)
                        Status.SKIPPED -> Text("Skipped", style = MaterialTheme.typography.bodySmall, color = SymPalAmber)
                        else -> Unit
                    }
                }
            } else if (onClick != null) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = SymPalOcean, modifier = Modifier.size(20.dp))
            }
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, color = SymPalCard, shape = MaterialTheme.shapes.small) {
            content()
        }
    } else {
        content()
    }
}

@Composable
private fun VisitReadiness(diary: Diary, progress: Progress, compact: Boolean, onBrief: () -> Unit) {
    val fraction by animateFloatAsState(progress.readiness / 100f, label = "Readiness")
    Surface(
        onClick = onBrief, color = SymPalOcean, contentColor = SymPalCard,
        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(horizontal = 18.dp, vertical = if (compact) 8.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Follow-up readiness", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("${progress.readiness}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            LinearProgressIndicator(
                progress = { fraction }, color = SymPalMint, trackColor = SymPalCard.copy(alpha = 0.24f),
                drawStopIndicator = {}, gapSize = 0.dp, modifier = Modifier.fillMaxWidth().height(6.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Visit ${diaryDate(diary.episode.targetVisitDate, "MMM d")} · ${diary.days.size} of ${progress.map.size} days logged",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = SymPalAqua)
                Text("View brief", style = MaterialTheme.typography.titleSmall)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
            }
        }
    }
}
