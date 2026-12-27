package com.example.sympal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.sympal.DayStatus
import com.example.sympal.Diary
import com.example.sympal.Progress
import com.example.sympal.dates
import com.example.sympal.ui.theme.*
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.WeekCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.compose.weekcalendar.rememberWeekCalendarState
import com.kizitonwose.calendar.core.DayPosition
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TreatmentMapCalendarCard(
    diary: Diary,
    progress: Progress,
    currentDateIso: String,
    active: Boolean,
    onDayClick: (String) -> Unit
) {
    val episodeDates = remember(diary.episode) { diary.episode.dates().toSet() }
    val startDate = remember(diary.episode) { LocalDate.parse(diary.episode.createdAt) }
    val endDate = remember(diary.episode) { LocalDate.parse(diary.episode.closedAt ?: diary.episode.targetVisitDate) }
    val currentDate = remember(currentDateIso) { LocalDate.parse(currentDateIso) }
    val clampedCurrent = remember(currentDate, startDate, endDate) {
        when {
            currentDate.isBefore(startDate) -> startDate
            currentDate.isAfter(endDate) -> endDate
            else -> currentDate
        }
    }
    var expandedMonth by remember { mutableStateOf(false) }

    val weekState = rememberWeekCalendarState(
        startDate = startDate,
        endDate = endDate,
        firstVisibleWeekDate = clampedCurrent,
        firstDayOfWeek = DayOfWeek.SUNDAY
    )
    val startMonth = remember(startDate) { YearMonth.from(startDate) }
    val endMonth = remember(endDate) { YearMonth.from(endDate) }
    val monthState = rememberCalendarState(
        startMonth = startMonth,
        endMonth = endMonth,
        firstVisibleMonth = YearMonth.from(clampedCurrent),
        firstDayOfWeek = DayOfWeek.SUNDAY
    )
    val daysOfWeek = remember {
        listOf(
            DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Treatment map",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val monthLabel = if (expandedMonth) monthState.firstVisibleMonth.yearMonth
                        else YearMonth.from(weekState.firstVisibleWeek.days.first().date)
                    Text(
                        text = monthLabel.month.getDisplayName(TextStyle.SHORT, Locale.US) + " ${monthLabel.year}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (expandedMonth) "Compact" else "Full month",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = SymPalOcean,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expandedMonth = !expandedMonth }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            // Weekday header
            Row(modifier = Modifier.fillMaxWidth()) {
                daysOfWeek.forEach { dow ->
                    Text(
                        text = dow.getDisplayName(TextStyle.NARROW, Locale.US),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (expandedMonth) {
                HorizontalCalendar(
                    state = monthState,
                    dayContent = { day ->
                        DayCell(
                            date = day.date,
                            inMonth = day.position == DayPosition.MonthDate,
                            episodeDates = episodeDates,
                            currentDate = currentDate,
                            progress = progress,
                            onDayClick = onDayClick
                        )
                    }
                )
            } else {
                WeekCalendar(
                    state = weekState,
                    dayContent = { day ->
                        DayCell(
                            date = day.date,
                            inMonth = true,
                            episodeDates = episodeDates,
                            currentDate = currentDate,
                            progress = progress,
                            onDayClick = onDayClick
                        )
                    }
                )
            }

            // Compact dot legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusLegendItem(SymPalTeal, "Complete")
                    StatusLegendItem(SymPalAmber, "Partial")
                    StatusLegendItem(SymPalUnlogged, "Unlogged")
                }
                Text(
                    text = if (active) "Tap a day" else "Tap to view",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    episodeDates: Set<String>,
    currentDate: LocalDate,
    progress: Progress,
    onDayClick: (String) -> Unit
) {
    val iso = date.toString()
    val inEpisode = inMonth && iso in episodeDates
    val isFuture = date.isAfter(currentDate)
    val isToday = date == currentDate && inEpisode
    val status = progress.map[iso]
    val dotColor = when {
        !inEpisode || isFuture -> null
        status == DayStatus.COMPLETE -> SymPalTeal
        status == DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> SymPalAmber
        else -> SymPalUnlogged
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
            .height(42.dp)
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isToday) SymPalAqua else Color.Transparent)
            .then(
                if (inEpisode && !isFuture) Modifier.clickable { onDayClick(iso) } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isToday) FontWeight.Bold else if (inEpisode) FontWeight.Medium else FontWeight.Normal,
                color = textColor
            )
            Spacer(Modifier.height(2.dp))
            if (dotColor != null) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun StatusLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
