package com.example.sympal

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class BackendTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun resetSaveAndExport() = runBlocking {
        DiaryStore(context, null).use { store ->
            store.resetDemoState()
            val start = store.read(Marco.id)!!
            assertEquals(9, start.days.size)
            val (day, actions) = Marco.checkIn(10)
            repeat(2) { store.saveDay(day, actions) }
            val diary = store.read(Marco.id)!!
            assertEquals(10, diary.days.size)
            val progress = diary.progress(day.logDate)
            assertEquals(100, progress.readiness)
            assertEquals(18, progress.taken)
            val summary = GroqClient("").summarize(diary, progress)
            assertTrue(summary.text.contains("2026-12-29"))
            val pdf = BriefPdfGenerator.generate(context, diary, progress, summary)
            val share = BriefPdfGenerator.share(context, pdf)
            assertEquals("content", share.clipData!!.getItemAt(0).uri.scheme)
            PdfRenderer(ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY)).use {
                assertEquals(1, it.pageCount)
                it.openPage(0).use { page ->
                    assertEquals(595, page.width)
                    assertEquals(842, page.height)
                }
            }
            store.resetDemoState()
            assertEquals(start, store.read(Marco.id))
        }
    }

    @Test fun draftValidation() = runBlocking {
        val client = GroqClient("")
        val catalog = foodCatalog(context)
        val notes = "Limit sodium"
        val fallback = client.parse(notes, catalog, 1)
        assertTrue(fallback.directives.isEmpty())
        val response = JSONObject(fallback.json())
        val item = JSONObject().put("category", "FOOD_RESTRICTION").put("label", notes)
            .put("foodCatalogKey", "sodium")
        response.getJSONArray("directives").put(item)
        assertEquals(Polarity.AVOID, client.decode(response, notes, catalog.keys, 1).directives.single().polarity)
        item.put("foodCatalogKey", "unknown")
        assertTrue(runCatching { client.decode(response, notes, catalog.keys, 1) }.isFailure)
    }

    @Test fun dailyQuestionGuardrails() {
        val client = GroqClient("")
        val safe = JSONObject().put("questions", JSONArray()
            .put("Did you notice a headache after work today?")
            .put("When did you notice it today, if at all?"))
        assertEquals(2, client.decodeDailyQuestions(safe).questions.size)
        val speculative = JSONObject().put("questions", JSONArray()
            .put("Did poor sleep affect your headache today?")
            .put("When did you notice it today, if at all?"))
        assertTrue(runCatching { client.decodeDailyQuestions(speculative) }.isFailure)

        val active = listOf(
            "When did you notice it today, if at all?",
            "Did it happen more than once today?"
        )
        val noChange = JSONObject().put("shouldUpdate", false)
        assertNull(client.decodeAdaptedQuestions(noChange, active))
        val update = JSONObject().put("shouldUpdate", true)
            .put("removeQuestions", JSONArray())
            .put("addQuestions", JSONArray().put("What were you doing when dizziness started today, if at all?"))
        val merged = client.decodeAdaptedQuestions(update, active)!!.questions
        assertEquals(3, merged.size)
        assertTrue(merged.containsAll(active))
    }
}
