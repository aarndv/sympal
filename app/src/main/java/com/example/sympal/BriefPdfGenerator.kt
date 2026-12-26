package com.example.sympal

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File

object BriefPdfGenerator {
    fun generate(context: Context, diary: Diary, progress: Progress, narrative: Narrative): File {
        val dir = File(context.cacheDir, "briefs").apply { mkdirs() }
        val file = File.createTempFile("SymPal-", ".pdf", dir)
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
            val canvas = page.canvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            var y = 44f
            fun block(text: String, lines: Int = 1, size: Float = 11f, bold: Boolean = false) {
                paint.textSize = size
                paint.isFakeBoldText = bold
                var rest = text.replace(Regex("\\s+"), " ").trim()
                repeat(lines) { index ->
                    if (rest.isEmpty()) return
                    val count = paint.breakText(rest, true, 517f, null)
                    val end = if (count == rest.length) count else
                        rest.lastIndexOf(' ', count).takeIf { it > 0 } ?: count
                    val more = end < rest.length && index == lines - 1
                    canvas.drawText(rest.take(end) + if (more) "…" else "", 34f, y, paint)
                    rest = rest.drop(end).trimStart()
                    y += size + 5
                }
            }
            fun heading(text: String) {
                y += 12
                block(text, size = 12f, bold = true)
            }
            val episode = diary.episode
            block("Patient-Reported Regimen and Logs", size = 18f, bold = true)
            block("${episode.patientName}   |   ${episode.createdAt} to ${episode.targetVisitDate}   |   ${episode.mode}")
            block("Visit questions: ${episode.visitQuestions}", 2)
            heading(if (episode.mode == Mode.POST_VISIT) "Care plan and adherence" else "Symptom diary")
            block(diary.directives.joinToString(" / ") { "${it.label} ${it.scheduleTime}" }.ifBlank { "Symptom diary" }, 2)
            val rate = progress.adherence?.let { "$it%" } ?: "N/A"
            val doses = if (episode.mode == Mode.POST_VISIT) "Taken: ${progress.taken} of ${progress.due} due ($rate)     " else ""
            block("${doses}Follow-up readiness: ${progress.readiness}%")
            heading("Treatment map")
            block("C = complete     P = partial or skipped     - = unlogged")
            paint.textSize = 10f
            progress.map.values.toList().takeLast(40).forEachIndexed { i, status ->
                val x = 34f + i % 10 * 52f
                val top = y + (i / 10) * 22f
                paint.style = Paint.Style.STROKE
                canvas.drawRect(x, top, x + 52, top + 22, paint)
                paint.style = Paint.Style.FILL
                val code = when (status) {
                    DayStatus.COMPLETE -> "C"
                    DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> "P"
                    DayStatus.UNLOGGED -> "-"
                }
                canvas.drawText("D${(progress.map.size - 40).coerceAtLeast(0) + i + 1}  $code", x + 6, top + 15, paint)
            }
            y += ((progress.map.size.coerceAtMost(40) + 9) / 10) * 22 + 12
            if (progress.map.size > 40) block("Last 40 days shown")
            heading("Symptom trajectory (severity 1–5)")
            block(diary.symptoms.joinToString(" / ") { "${it.symptomName} since ${it.onsetDate}, ${it.typicalFrequency}, triggers: ${it.knownTriggers}, tried: ${it.remediesTried}" }, 2)
            block(diary.days.takeLast(18).joinToString("   ") { "${it.logDate.takeLast(5)}: ${it.symptomSeverity}" }, 3)
            val dates = diary.days.associate { it.id to it.logDate }
            val labels = diary.directives.associate { it.id to it.label }
            fun events(type: Status) = diary.entries.filter { it.status == type }.joinToString(" / ") {
                "${dates[it.dailyLogId]}  ${labels[it.directiveId]}: ${it.skipReasonChip ?: it.exceptionDishTag ?: "Recorded"}"
            }.ifBlank { "None recorded" }
            if (episode.mode == Mode.POST_VISIT) {
                heading("Skipped doses")
                block(events(Status.SKIPPED), 3)
                heading("Food exceptions")
                block(events(Status.LOGGED_EXCEPTION), 3)
            }
            heading("Summary · ${narrative.source}")
            block(narrative.text, 5)
            pdf.finishPage(page)
            file.outputStream().use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
    }

    fun share(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.briefs", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("SymPal brief", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
