package com.example.sympal.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.kizitonwose.calendar.compose.rememberCalendarState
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
    val startMonth = remember(startDate) { YearMonth.from(startDate) }
    val endMonth = remember(endDate) { YearMonth.from(endDate) }
    val initialMonth = remember(currentDate, startMonth, endMonth) {
        val m = YearMonth.from(currentDate)
        when {
            m < startMonth -> startMonth
            m > endMonth -> endMonth
            else -> m
        }
    }
    val calendarState = rememberCalendarState(
        startMonth = startMonth,
        endMonth = endMonth,
        firstVisibleMonth = initialMonth,
        firstDayOfWeek = DayOfWeek.SUNDAY
    )
    val daysOfWeek = remember {
        listOf(
            DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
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
                    text = "Treatment map",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                val visibleMonth = calendarState.firstVisibleMonth.yearMonth
                Text(
                    text = "${visibleMonth.month.getDisplayName(TextStyle.FULL, Locale.US)} ${visibleMonth.year}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Legend with subtle non-judgmental status dots
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusLegendItem(SymPalTeal, "Complete")
                StatusLegendItem(SymPalAmber, "Partial / skipped")
                StatusLegendItem(SymPalUnlogged, "Unlogged")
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

            HorizontalCalendar(
                state = calendarState,
                dayContent = { day ->
                    val iso = day.date.toString()
                    val inMonth = day.position == DayPosition.MonthDate
                    val inEpisode = inMonth && iso in episodeDates
                    val isFuture = day.date.isAfter(currentDate)
                    val isToday = day.date == currentDate && inEpisode
                    val status = progress.map[iso]
                    val dotColor = when {
                        !inEpisode || isFuture -> null
                        status == DayStatus.COMPLETE -> SymPalTeal
                        status == DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> SymPalAmber
                        else -> SymPalUnlogged
                    }
                    val textColor = when {
                        !inMonth -> Color.Transparent
                        !inEpisode -> SymPalUnlogged.copy(alpha = 0.55f)
                        isFuture -> SymPalMuted.copy(alpha = 0.5f)
                        isToday -> SymPalTealDeep
                        else -> SymPalInk
                    }

                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isToday) SymPalTealSoft else Color.Transparent)
                            .then(
                                if (inEpisode && !isFuture) {
                                    Modifier.clickable { onDayClick(iso) }
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = day.date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (isToday) FontWeight.Bold else if (inEpisode) FontWeight.Medium else FontWeight.Normal,
                                color = textColor
                            )
                            Spacer(Modifier.height(3.dp))
                            if (dotColor != null) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                            } else {
                                Spacer(Modifier.height(6.dp))
                            }
                        }
                    }
                }
            )

            Text(
                text = if (active) "Tap any past or current day to log or update." else "Tap any logged day to review details.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
