package com.example.sympal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.sympal.DayStatus
import com.example.sympal.Diary
import com.example.sympal.Progress
import com.example.sympal.ui.theme.*
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.DayPosition
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TreatmentMapCalendarCard(
    diary: Diary, progress: Progress, currentDateIso: String, compact: Boolean,
    onDayClick: (String) -> Unit
) {
    val episode = diary.episode
    val start = LocalDate.parse(episode.createdAt)
    val end = LocalDate.parse(episode.closedAt ?: episode.targetVisitDate)
    val current = LocalDate.parse(currentDateIso).coerceIn(start, end)
    // Keep today in view by default and allow stepping 1 day at a time through the episode.
    val maxFirst = maxOf(start, end.minusDays(6))
    val initialFirst = maxOf(start, current.minusDays(6)).coerceAtMost(maxFirst)
    var first by remember(episode.id, currentDateIso, episode.targetVisitDate, episode.closedAt) {
        mutableStateOf(initialFirst)
    }
    var fullMonth by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large, color = SymPalCard,
        border = BorderStroke(1.dp, SymPalBorder), modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp).padding(top = if (compact) 0.dp else 4.dp, bottom = if (compact) 8.dp else 14.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 36.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Treatment map",
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = { first = first.minusDays(1) },
                    enabled = first.isAfter(start),
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous day", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { first = first.plusDays(1) },
                    enabled = first.isBefore(maxFirst),
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next day", modifier = Modifier.size(20.dp))
                }
                TextButton(onClick = { fullMonth = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text("Full month", style = MaterialTheme.typography.titleSmall)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { index ->
                    val day = first.plusDays(index.toLong())
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Weekday(day.dayOfWeek)
                        Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
                        DayCell(day, true, current, progress, onDayClick)
                    }
                }
            }
            Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
            MapLegend()
        }
    }

    if (fullMonth) {
        ModalBottomSheet(
            onDismissRequest = { fullMonth = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SymPalCard
        ) {
            MonthHistory(start, end, current, progress, onClose = { fullMonth = false }) { day ->
                fullMonth = false
                onDayClick(day)
            }
        }
    }
}

@Composable
private fun MonthHistory(
    start: LocalDate, end: LocalDate, current: LocalDate, progress: Progress,
    onClose: () -> Unit, onDayClick: (String) -> Unit
) {
    val first = YearMonth.from(start)
    val last = YearMonth.from(end)
    val state = rememberCalendarState(
        startMonth = first, endMonth = last, firstVisibleMonth = YearMonth.from(current),
        firstDayOfWeek = DayOfWeek.SUNDAY
    )
    val scope = rememberCoroutineScope()
    val month = state.firstVisibleMonth.yearMonth
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Treatment map", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onClose) { Text("Close") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (first < last) {
                IconButton(enabled = month > first, onClick = { scope.launch { state.animateScrollToMonth(month.minusMonths(1)) } }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous month")
                }
            }
            Text("${month.month.getDisplayName(TextStyle.FULL, Locale.US)} ${month.year}",
                Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            if (first < last) {
                IconButton(enabled = month < last, onClick = { scope.launch { state.animateScrollToMonth(month.plusMonths(1)) } }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next month")
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { index ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Weekday(DayOfWeek.SUNDAY.plus(index.toLong()))
                }
            }
        }
        HorizontalCalendar(
            state = state,
            dayContent = { day ->
                DayCell(day.date, day.position == DayPosition.MonthDate, current, progress, onDayClick)
            }
        )
        MapLegend()
    }
}

@Composable
private fun Weekday(day: DayOfWeek) {
    Text(day.getDisplayName(TextStyle.SHORT, Locale.US), style = MaterialTheme.typography.labelMedium, color = SymPalMuted)
}

@Composable
private fun MapLegend() {
    FlowRow(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatusLegendItem(DayStatus.COMPLETE, "Complete")
        StatusLegendItem(DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON, "Partial or skipped")
        StatusLegendItem(DayStatus.UNLOGGED, "Unlogged")
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    currentDate: LocalDate,
    progress: Progress,
    onDayClick: (String) -> Unit
) {
    val iso = date.toString()
    val inEpisode = inMonth && iso in progress.map
    val isFuture = date.isAfter(currentDate)
    val isToday = date == currentDate && inEpisode
    val status = progress.map[iso]
    val tileColor = when {
        !inEpisode || isFuture -> Color.Transparent
        isToday -> SymPalAqua
        status == DayStatus.COMPLETE -> SymPalMint
        status == DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> SymPalAmberSoft
        else -> SymPalCloud
    }
    val textColor = when {
        !inMonth -> Color.Transparent
        !inEpisode -> SymPalUnlogged.copy(alpha = 0.5f)
        isFuture -> SymPalMuted.copy(alpha = 0.5f)
        isToday -> SymPalOcean
        else -> SymPalInk
    }

    Box(
        modifier = Modifier
            .heightIn(min = 50.dp)
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tileColor)
            .then(if (isToday) Modifier.border(1.dp, SymPalOcean, RoundedCornerShape(10.dp)) else Modifier)
            .then(
                if (inEpisode && !isFuture && !(isToday && status == DayStatus.UNLOGGED)) Modifier
                    .clickable(role = Role.Button) { onDayClick(iso) }
                    .semantics {
                        contentDescription = diaryDate(iso, "EEEE, MMM d, yyyy")
                        stateDescription = when (status) {
                            DayStatus.COMPLETE -> "Complete"
                            DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> "Partial or skipped"
                            else -> "Unlogged"
                        }
                    }
                else if (isToday) Modifier.clearAndSetSemantics {
                    contentDescription = diaryDate(iso, "EEEE, MMM d, yyyy")
                    stateDescription = "Unlogged"
                } else Modifier.clearAndSetSemantics {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                text = date.dayOfMonth.toString(),
                modifier = Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isToday) FontWeight.Bold else if (inEpisode) FontWeight.Medium else FontWeight.Normal,
                color = textColor
            )
            Spacer(Modifier.height(2.dp))
            if (inEpisode && !isFuture && status != null) StatusMark(status)
            else Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StatusMark(status: DayStatus) {
    Box(Modifier.size(12.dp, 8.dp), contentAlignment = Alignment.Center) {
        when (status) {
            DayStatus.COMPLETE -> Box(Modifier.size(8.dp).background(SymPalTeal, CircleShape))
            DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> Box(Modifier.size(12.dp, 4.dp).background(SymPalAmber, CircleShape))
            DayStatus.UNLOGGED -> Box(Modifier.size(8.dp).border(1.dp, SymPalUnlogged, CircleShape))
        }
    }
}

@Composable
private fun StatusLegendItem(status: DayStatus, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        StatusMark(status)
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
