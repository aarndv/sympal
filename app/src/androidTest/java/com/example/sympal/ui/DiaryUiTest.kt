package com.example.sympal.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.sympal.*
import com.example.sympal.ui.theme.SympalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DiaryUiTest {
    @get:Rule val compose = createComposeRule()
    private val date = DemoDiary.episode.targetVisitDate
    private val diary = Diary(DemoDiary.episode, emptyList(), DemoDiary.directives.take(4), listOf(DemoDiary.checkIn(9).first), emptyList())

    @Test fun recordsSkippedDoseWithoutRequiringOtherAnswers() {
        var answers: Map<Long, Answer>? = null
        var severity: Int? = null
        compose.setContent {
            SympalTheme {
                CheckInSheet(diary, date, {}) { level, doses, _, _ ->
                    answers = doses
                    severity = level
                }
            }
        }
        compose.onNodeWithText("Save check-in").performClick()
        compose.onNodeWithText("Choose a severity from 1 to 5.").assertIsDisplayed()
        compose.onNodeWithContentDescription("2 of 5, Noticeable").performClick().assertIsSelected()
        compose.onAllNodesWithText("Skipped")[0].performScrollTo().performClick()
        compose.onNodeWithText("Late shift").performScrollTo().performClick()
        compose.onNodeWithText("Save check-in").performClick()
        compose.runOnIdle {
            assertEquals(2, severity)
            assertEquals(Answer(Status.SKIPPED, "Late shift"), answers?.get(1L))
            assertEquals(Answer(Status.UNLOGGED), answers?.get(2L))
        }
    }

    @Test fun calendarReviewsEarlierDatesAndKeepsTodayReadOnly() {
        var review: String? = null
        compose.setContent {
            SympalTheme {
                TodayTab(diary, diary.progress(date), date, true, true, emptyMap(),
                    onOpenDetails = { review = it }, onPlan = {}, onBrief = {})
            }
        }
        compose.onNodeWithContentDescription("Monday, Dec 28, 2026").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("2026-12-28", review)
        }
        compose.onNodeWithContentDescription("Tuesday, Dec 29, 2026").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Full month").performClick()
        compose.onNodeWithText("December 2026").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sunday, Dec 20, 2026").performClick()
        compose.runOnIdle { assertEquals("2026-12-20", review) }
        compose.onNodeWithText("December 2026").assertDoesNotExist()
        compose.onNodeWithContentDescription("Wednesday, Dec 30, 2026").assertDoesNotExist()
    }

    @Test fun archivedEntryHasNoEditAction() {
        val day = diary.days.single()
        compose.setContent {
            SympalTheme { DayDetailsSheet(diary, day.logDate, day, {}) }
        }
        compose.onNodeWithText("Edit check-in").assertDoesNotExist()
        compose.onNodeWithText("Close").assertIsDisplayed()
    }

    @Test fun editingOneDosePreservesPreviousResponsesAndOutcomes() {
        val (day, entries) = DemoDiary.checkIn(9)
        val logged = day.copy(anomalyNote = "After work", responses = mapOf("Did it last?" to "Yes"))
        val existing = diary.copy(days = listOf(logged), entries = entries)
        var answers: Map<Long, Answer>? = null
        compose.setContent {
            SympalTheme {
                CheckInSheet(existing, logged.logDate, {}) { level, doses, note, responses ->
                    assertEquals(logged.symptomSeverity, level)
                    assertEquals(logged.anomalyNote, note)
                    assertEquals(logged.responses, responses)
                    answers = doses
                }
            }
        }
        compose.onAllNodesWithText("Skipped")[1].performScrollTo().performClick()
        compose.onNodeWithText("Save changes").performClick()
        compose.runOnIdle {
            assertEquals(Answer(Status.TAKEN), answers?.get(1L))
            assertEquals(Answer(Status.SKIPPED), answers?.get(2L))
        }
    }

    @Test fun beforeVisitShowsSummaryWithoutInlineFormOrMedicationPrompts() {
        val beforeVisit = diary.copy(episode = diary.episode.copy(mode = Mode.PRE_VISIT), directives = emptyList())
        compose.setContent {
            SympalTheme {
                TodayTab(beforeVisit, beforeVisit.progress(date), date, false, true, emptyMap(),
                    onOpenDetails = {}, onPlan = {}, onBrief = {})
            }
        }
        compose.onNodeWithText("Today’s care").assertDoesNotExist()
        compose.onNodeWithContentDescription("3 of 5, Moderate").assertDoesNotExist()
        compose.onNodeWithText("Not checked in yet", substring = true).assertIsDisplayed().assertHasNoClickAction()
    }

    @Test fun dashboardFitsAboveNavigationOnShortAndTallPhones() {
        val size = mutableStateOf(411 to 692)
        val logged = mutableStateOf(false)
        val days = (1..10).map(DemoDiary::checkIn)
        compose.setContent {
            SympalTheme {
                val sample = days.take(if (logged.value) 10 else 9)
                val current = diary.copy(
                    symptoms = listOf(SymptomProfile(1, DemoDiary.id, "Headache", date, "Daily", "Long shifts", "Rest")),
                    days = sample.map { it.first }, entries = sample.flatMap { it.second }
                )
                Box(Modifier.size(size.value.first.dp, size.value.second.dp)) {
                    TodayTab(current, current.currentProgress(), date, true, true,
                        mapOf("sodium" to listOf("bagoong", "tuyo", "patis")), {}, {}, {})
                }
            }
        }
        // These are the remaining dimensions after the app and system bars.
        for (bounds in listOf(411 to 692, 390 to 612, 360 to 522)) {
            for (saved in listOf(false, true)) {
                compose.runOnIdle { size.value = bounds; logged.value = saved }
                compose.onNodeWithText("View brief").assertIsDisplayed()
                compose.onNodeWithText("Morning tablet").assertIsDisplayed()
                compose.onNodeWithText("Light walk").assertIsDisplayed()
                compose.onNodeWithText("Treatment map").assertIsDisplayed()
                val node = compose.onNodeWithTag("todayDashboard").fetchSemanticsNode()
                val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
                assertEquals("Extra scroll at $bounds, saved=$saved", 0f, range.maxValue(), 0f)
            }
        }
    }

    @Test fun longPlansKeepEveryInstructionAccessible() {
        val more = DemoDiary.directives.first().copy(id = 5, label = "Lunch tablet", scheduleTime = "12:00")
        val extended = diary.copy(directives = diary.directives + more)
        compose.setContent {
            SympalTheme {
                TodayTab(extended, extended.progress(date), date, true, true, emptyMap(), {}, {}, {})
            }
        }
        compose.onNodeWithText("Medicines (3)").assertIsDisplayed()
        compose.onNodeWithText("Light walk").assertIsDisplayed()
        compose.onNodeWithText("All 5 items").performClick()
        compose.onNodeWithText("Lunch tablet").assertIsDisplayed()
        compose.onNodeWithText("View plan").assertIsDisplayed()
    }

    @Test fun multipleFoodLimitsAndActivitiesStayVisibleAndOpenTheirOwnDetails() {
        val extended = diary.copy(directives = DemoDiary.directives)
        val size = mutableStateOf(411 to 692)
        compose.setContent {
            SympalTheme {
                Box(Modifier.size(size.value.first.dp, size.value.second.dp)) {
                    TodayTab(extended, extended.progress(date), date, true, true,
                        mapOf("sugar" to listOf("halo-halo"), "purines" to listOf("sardines")), {}, {}, {})
                }
            }
        }
        for (bounds in listOf(411 to 692, 390 to 612, 360 to 522)) {
            compose.runOnIdle { size.value = bounds }
            compose.onNodeWithText("All 8 items").assertIsDisplayed()
            compose.onNodeWithText("Food limits (3)").assertIsDisplayed()
            compose.onNodeWithText("Activities (3)").assertIsDisplayed()
            compose.onNodeWithText("View brief").assertIsDisplayed()
            val node = compose.onNodeWithTag("todayDashboard").fetchSemanticsNode()
            assertEquals("Extra scroll at $bounds", 0f, node.config[SemanticsProperties.VerticalScrollAxisRange].maxValue(), 0f)
        }
        compose.onNodeWithText("Food limits (3)").performClick()
        listOf("Limit sodium", "Limit sugar", "Limit purines", "e.g. halo-halo", "e.g. sardines").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Activities (3)").performClick()
        listOf("Light walk", "Stretching", "Breathing exercises").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test fun checkInCircleExtendsAboveTheBarAndAcceptsTapsThere() {
        var taps = 0
        compose.setContent { SympalTheme { DiaryNavigation(0, true, {}, { taps++ }) } }
        val circle = compose.onNodeWithTag("checkInCircle", useUnmergedTree = true)
        val bounds = circle.getUnclippedBoundsInRoot()
        val edge = compose.onNodeWithTag("navigationEdge").getUnclippedBoundsInRoot()
        assertTrue(bounds.top + 16.dp < edge.top)
        assertTrue(bounds.bottom > edge.top)
        val label = compose.onNodeWithText("Check in", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(label.top - bounds.bottom >= 5.dp)
        circle.performTouchInput { click(Offset(center.x, height * 0.18f)) }
        compose.runOnIdle { assertEquals(1, taps) }
    }

    @Test fun persistentCheckInIsAvailableFromEveryTabAfterScrolling() {
        val openedFrom = mutableListOf<Int>()
        compose.setContent {
            SympalTheme {
                val tab = remember { mutableIntStateOf(0) }
                Scaffold(bottomBar = {
                    DiaryNavigation(tab.intValue, true, { tab.intValue = it }, { openedFrom += tab.intValue })
                }) { padding ->
                    Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
                        repeat(60) { Text("Entry $it") }
                    }
                }
            }
        }
        compose.onNodeWithText("Entry 59").performScrollTo()
        listOf("Today", "Plan", "Brief", "More").forEach { label ->
            compose.onNodeWithText(label).performClick()
            compose.onNodeWithText("Check in").assertIsDisplayed().performClick()
            compose.onNodeWithText(label).assertIsSelected()
        }
        compose.runOnIdle { assertEquals(listOf(0, 1, 2, 3), openedFrom) }
    }

    @Test fun readOnlyDiariesKeepNavigationWithoutLogging() {
        compose.setContent { SympalTheme { DiaryNavigation(0, false, {}, {}) } }
        compose.onNodeWithText("Check in").assertDoesNotExist()
        compose.onNodeWithText("Brief").assertIsDisplayed()
    }
}
