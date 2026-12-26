package com.example.sympal

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class EpisodeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val e = Episode(500, "Synthetic Patient", Mode.POST_VISIT,
        "2024-02-29", "Review symptoms", "2024-02-26")
    private val profile = SymptomProfile(505, e.id, "Headache", e.createdAt, "Daily", "Travel", "Rest")

    @Test fun protectedHistoryAndPlan() {
        val name = "test-${recordId()}.db"
        try {
            DiaryStore(context, name).use { store ->
                store.startDiary(e, profile, 4)
                val draft = Draft(listOf(
                    CareDirective(-1, e.id, Category.MEDICATION, "Tablet", "08:00", Polarity.PERFORM),
                    CareDirective(-2, e.id, Category.FOOD_RESTRICTION, "Limit sugar", "", Polarity.AVOID, "sugar"),
                    CareDirective(-3, e.id, Category.EXERCISE, "Walk", "", Polarity.PERFORM)
                ), listOf("How did your symptoms change today?"), "Test")
                store.confirm(e.id, draft, "2024-02-28")
                assertTrue(runCatching { store.confirm(e.id, draft, "2024-02-28") }.isFailure)
                store.reminders(e.id, "18:00")
                val diary = store.read(e.id)!!
                val clock = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                val alerts = diary.nextAlerts(clock.parse("2024-02-27 12:00")!!.time)
                assertEquals("2024-02-28 08:00", clock.format(java.util.Date(alerts.single { it.channel == Reminders.MEDICATION }.epoch)))
                assertEquals(0, diary.progress("2024-02-27").due)
                val answers = diary.directives.associate { item ->
                    item.id to when (item.category) {
                        Category.MEDICATION -> Answer(Status.SKIPPED, "Travel")
                        Category.FOOD_RESTRICTION -> Answer(Status.LOGGED_EXCEPTION, dish = "halo-halo")
                        Category.EXERCISE -> Answer(Status.DONE)
                    }
                }
                val (day, actions) = diary.checkIn("2024-02-28", 3, answers, "After work")
                store.saveDay(day, actions)
                val (earlier, empty) = diary.checkIn("2024-02-27", 2, emptyMap(), null)
                store.saveDay(earlier, empty)
                val updated = store.read(e.id)!!
                assertEquals(Delta.WORSE, updated.days.last().symptomDelta)
                assertEquals(2, updated.currentProgress().due)
                assertEquals(3, updated.entries.size)
                store.changePhase(e.id, Phase.COMPLETED)
                assertTrue(runCatching { store.saveDay(day, actions) }.isFailure)
                store.changePhase(e.id, Phase.ARCHIVED)
                store.resetDemoState()
            }
            val bytes = context.getDatabasePath(name).readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(bytes.startsWith("SQLite format"))
            assertFalse(bytes.contains(e.patientName))
            DiaryStore(context, name).use {
                val saved = it.read(e.id)!!
                assertEquals(Phase.ARCHIVED, saved.episode.phase)
                assertTrue(saved.nextAlerts(0).isEmpty())
                assertEquals(3, saved.days.size)
                assertEquals(9, it.read(Marco.id)!!.days.size)
                it.changePhase(e.id, Phase.ACTIVE)
                assertEquals(Phase.ACTIVE, it.read(e.id)!!.episode.phase)
            }
        } finally {
            context.deleteDatabase(name)
            Secrets.save(context, "db.$name", "")
        }
    }

    @Test fun daySpecificCareAndQuestions() {
        DiaryStore(context, null).use { db ->
            val date = "2024-02-27"
            val question = "How was your sleep?"
            val plan = CarePlan("Written instructions", "How do you feel?", mapOf(date to question),
                listOf(CareDirective(800, e.id, Category.MEDICATION, "Tablet", "09:00",
                    Polarity.PERFORM, startsOn = date, endsOn = date)))
            db.startDiary(e, profile, 2)
            db.updatePlan(e.id, plan)
            val diary = db.read(e.id)!!
            assertEquals(plan.instructions, diary.episode.instructions)
            assertEquals(listOf(question), diary.episode.questionsOn(date))
            assertEquals(listOf(plan.questions), diary.episode.questionsOn(e.createdAt))
            assertEquals(1, diary.progress(e.targetVisitDate).due)
            val (day, entries) = diary.checkIn(date, 3, mapOf(800L to Answer(Status.TAKEN)), null)
            db.saveDay(day.copy(responses = mapOf(question to "Good")), entries)
            db.updatePlan(e.id, plan.copy(overrides = emptyMap()))
            assertEquals("Good", db.read(e.id)!!.days.last().responses[question])
            assertTrue(runCatching { db.updatePlan(e.id, CarePlan()) }.isFailure)
            assertEquals(1, db.read(e.id)!!.entries.size)
        }
    }

    @Test fun preVisitDiary() {
        DiaryStore(context, null).use { db ->
            db.startDiary(e.copy(mode = Mode.PRE_VISIT), profile, 5)
            assertTrue(runCatching { db.reminders(e.id, "12:00") }.isFailure)
            assertTrue(runCatching { db.confirm(e.id, Draft(Marco.directives, emptyList(), "Test"), e.createdAt) }.isFailure)
            val (day, entries) = db.read(e.id)!!.checkIn("2024-02-29", 2, emptyMap(), "Better")
            db.saveDay(day, entries)
            assertEquals(Delta.BETTER, db.read(e.id)!!.days.last().symptomDelta)
            assertNull(db.read(e.id)!!.currentProgress().adherence)
        }
    }
}
