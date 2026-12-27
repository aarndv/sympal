package com.example.sympal

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File

object BriefPdfGenerator {
    private const val WIDTH = 595
    private const val HEIGHT = 842
    private const val MARGIN = 34f
    private val ink = Color.rgb(14, 42, 56)
    private val muted = Color.rgb(75, 105, 119)
    private val teal = Color.rgb(20, 150, 127)
    private val pale = Color.rgb(241, 249, 255)
    private val border = Color.rgb(203, 226, 234)

    private class Sheet(private val canvas: Canvas) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun text(value: String, x: Float, y: Float, size: Float = 9f,
                 color: Int = ink, bold: Boolean = false) {
            paint.style = Paint.Style.FILL
            paint.color = color
            paint.textSize = size
            paint.isFakeBoldText = bold
            canvas.drawText(value, x, y, paint)
        }

        fun box(x: Float, y: Float, w: Float, h: Float, fill: Int = Color.WHITE,
                stroke: Int = border, radius: Float = 7f) {
            val rect = RectF(x, y, x + w, y + h)
            paint.style = Paint.Style.FILL
            paint.color = fill
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f
            paint.color = stroke
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.FILL
        }

        fun rule(x1: Float, y1: Float, x2: Float, y2: Float, color: Int = border,
                 weight: Float = 1f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = weight
            paint.color = color
            canvas.drawLine(x1, y1, x2, y2, paint)
            paint.style = Paint.Style.FILL
        }

        fun dot(x: Float, y: Float, color: Int) {
            paint.color = color
            canvas.drawCircle(x, y, 2.5f, paint)
        }

        fun wrap(value: String, width: Float, size: Float = 9f): List<String> {
            paint.textSize = size
            val words = value.replace(Regex("\\s+"), " ").trim().split(' ')
            val rows = mutableListOf<String>()
            var current = ""
            for (word in words) {
                if (word.isBlank()) continue
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= width) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) rows += current
                    current = word
                    while (paint.measureText(current) > width) {
                        val count = paint.breakText(current, true, width, null).coerceAtLeast(1)
                        rows += current.take(count)
                        current = current.drop(count)
                    }
                }
            }
            if (current.isNotEmpty()) rows += current
            return rows
        }

        fun paragraph(value: String, x: Float, y: Float, width: Float, limit: Int,
                      size: Float = 9f, step: Float = 12f,
                      more: String = "More details in diary"): Int {
            val rows = wrap(value, width, size)
            val visible = if (rows.size > limit) rows.take(limit - 1) + more else rows
            visible.forEachIndexed { i, row -> text(row, x, y + i * step, size) }
            return visible.size
        }

        fun list(values: List<String>, x: Float, y: Float, width: Float, count: Int,
                 empty: String): Float {
            if (values.isEmpty()) {
                text(empty, x, y, 8.5f, muted)
                return y + 14f
            }
            var cursor = y
            values.take(count).forEach {
                cursor += paragraph("• $it", x, cursor, width, 2, 8.5f, 11f) * 11f + 5f
            }
            if (values.size > count) {
                text("${values.size - count} more in diary", x, cursor, 8f, muted)
                cursor += 13f
            }
            return cursor
        }

        fun section(title: String, x: Float, y: Float) = text(title, x, y, 11f, ink, true)

        fun chart(diary: Diary, throughDate: String) {
            val dates = diary.episode.dates().filter { it <= throughDate }.takeLast(10)
            val readings = diary.days.associateBy { it.logDate }
            val left = 68f
            val right = 542f
            val top = 224f
            val bottom = 304f
            for (severity in 1..5) {
                val y = bottom - (severity - 1) * 20f
                rule(left, y, right, y, if (severity == 1 || severity == 5) border else pale)
                text(severity.toString(), 50f, y + 3f, 8f, muted)
            }
            if (dates.isEmpty()) return
            val path = Path()
            var connected = false
            dates.forEachIndexed { index, date ->
                val log = readings[date]
                if (log == null) {
                    connected = false
                } else {
                    val x = left + index * (right - left) / (dates.size - 1).coerceAtLeast(1)
                    val y = bottom - (log.symptomSeverity - 1) * 20f
                    if (connected) path.lineTo(x, y) else path.moveTo(x, y)
                    connected = true
                }
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = teal
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
            dates.forEachIndexed { index, date ->
                readings[date]?.let { log ->
                    val x = left + index * (right - left) / (dates.size - 1).coerceAtLeast(1)
                    dot(x, bottom - (log.symptomSeverity - 1) * 20f, teal)
                }
            }
            text(dates.first().takeLast(5), left, 323f, 8f, muted)
            if (dates.size > 1) text(dates.last().takeLast(5), right - 26f, 323f, 8f, muted)
        }
    }

    fun generate(context: Context, diary: Diary, progress: Progress, narrative: Narrative): File {
        val dir = File(context.cacheDir, "briefs").apply { mkdirs() }
        val file = File.createTempFile("SymPal-", ".pdf", dir)
        val pdf = PdfDocument()
        try {
            val pdfPage = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, 1).create())
            val page = Sheet(pdfPage.canvas)
            val episode = diary.episode
            page.text("Patient-Reported Regimen and Logs", MARGIN, 48f, 18f, ink, true)
            page.text("${episode.patientName}  •  ${episode.createdAt} to ${episode.closedAt ?: episode.targetVisitDate}",
                MARGIN, 69f, 10f, muted)
            page.text(if (episode.mode == Mode.POST_VISIT) "AFTER VISIT" else "BEFORE VISIT",
                468f, 69f, 8f, teal, true)
            page.rule(MARGIN, 81f, WIDTH - MARGIN, 81f)

            val middleMetric = if (episode.mode == Mode.POST_VISIT) {
                Triple("ADHERENCE", progress.adherence?.let { "$it%" } ?: "—",
                    "${progress.taken} of ${progress.due} doses")
            } else {
                Triple("VISIT DATE", episode.targetVisitDate, "planned appointment")
            }
            val metrics = listOf(
                Triple("CHECK-INS", "${diary.days.size}", "recorded"),
                middleMetric,
                Triple("READINESS", "${progress.readiness}%", "for next visit")
            )
            metrics.forEachIndexed { index, (label, value, detail) ->
                val x = MARGIN + index * 180f
                page.box(x, 95f, 167f, 60f, if (index == 2) pale else Color.WHITE)
                page.text(label, x + 11f, 110f, 8f, muted, true)
                page.text(value, x + 11f, 136f, if (index == 1 && episode.mode == Mode.PRE_VISIT) 16f else 20f, ink, true)
                if (index != 1 || episode.mode == Mode.POST_VISIT) {
                    page.text(detail, x + 70f, 136f, 8f, muted)
                }
                if (index == 1 && episode.mode == Mode.POST_VISIT && progress.adherence != null) {
                    page.box(x + 11f, 145f, 145f, 5f, pale, pale, 2.5f)
                    page.box(x + 11f, 145f, 145f * progress.adherence / 100f,
                        5f, teal, teal, 2.5f)
                }
            }

            page.section("Symptom trend", MARGIN, 184f)
            page.text("Most recent 10 days · severity 1–5", MARGIN + 108f, 184f, 8f, muted)
            page.box(MARGIN, 198f, 527f, 137f)
            val throughDate = if (episode.id == DemoDiary.id) episode.targetVisitDate else
                minOf(localDate(), progress.map.keys.lastOrNull() ?: localDate())
            page.chart(diary, throughDate)
            val profile = diary.symptoms.firstOrNull()
            if (profile != null) {
                val summaryLine = listOfNotNull(
                    "${profile.symptomName} since ${profile.onsetDate}",
                    profile.typicalFrequency.takeIf { it.isNotBlank() },
                    profile.knownTriggers.takeIf { it.isNotBlank() }?.let { "triggers: $it" },
                    profile.remediesTried.takeIf { it.isNotBlank() }?.let { "tried: $it" }
                ).joinToString(" · ")
                page.paragraph(summaryLine, MARGIN, 352f, 527f, 2, 8.5f, 11f)
            }

            val map = progress.map.entries.filter { it.key <= throughDate }.takeLast(20)
            page.section("Treatment map", MARGIN, 391f)
            page.text("Filled = complete   Amber = partial   Outline = unlogged", MARGIN + 110f,
                391f, 8f, muted)
            page.box(MARGIN, 403f, 527f, 66f)
            map.forEachIndexed { i, entry ->
                val x = MARGIN + 9f + i % 10 * 51f
                val y = 412f + i / 10 * 26f
                val color = when (entry.value) {
                    DayStatus.COMPLETE -> teal
                    DayStatus.PARTIAL_OR_SKIPPED_WITH_REASON -> Color.rgb(188, 127, 31)
                    DayStatus.UNLOGGED -> Color.WHITE
                }
                page.box(x, y, 45f, 20f, color, if (color == Color.WHITE) border else color, 4f)
                page.text(entry.key.takeLast(5), x + 7f, y + 13f, 8f,
                    if (color == Color.WHITE) muted else Color.WHITE, true)
            }

            page.box(MARGIN, 483f, 255f, 205f)
            page.box(306f, 483f, 255f, 205f)
            page.section(if (episode.mode == Mode.PRE_VISIT) "Symptom details" else "Care plan",
                MARGIN + 11f, 503f)
            if (episode.mode == Mode.PRE_VISIT) {
                val details = diary.symptoms.map {
                    "${it.symptomName} · since ${it.onsetDate} · ${it.typicalFrequency}"
                }
                val y = page.list(details, MARGIN + 11f, 522f, 233f, 3, "Symptom diary")
                profile?.let {
                    val notes = listOfNotNull(
                        it.knownTriggers.takeIf { v -> v.isNotBlank() }?.let { v -> "Triggers: $v." },
                        it.remediesTried.takeIf { v -> v.isNotBlank() }?.let { v -> "Remedies tried: $v." }
                    ).joinToString(" ")
                    if (notes.isNotBlank()) {
                        page.paragraph(notes, MARGIN + 11f, y + 4f, 233f, 3, 8.5f, 11f)
                    }
                }
            } else {
                val medicines = diary.directives.filter { it.category == Category.MEDICATION }
                    .map { "${it.label} · ${it.scheduleTime}" }
                var y = page.list(medicines, MARGIN + 11f, 522f, 233f, 3, "Care in diary")
                val guidance = diary.directives.filter { it.category != Category.MEDICATION }.map { it.label }
                if (guidance.isNotEmpty() && y < 641f) {
                    page.text("DAILY GUIDANCE", MARGIN + 11f, y + 3f, 8f, muted, true)
                    y = page.list(guidance, MARGIN + 11f, y + 18f, 233f, 2, "")
                }
                if (episode.instructions.isNotBlank() && y < 660f) {
                    page.paragraph(episode.instructions, MARGIN + 11f, y, 233f, 2, 8f, 11f)
                }
            }

            page.section("For the next visit", 317f, 503f)
            val questions = episode.visitQuestions.split(Regex("(?<=\\?)\\s+|\\n+"))
                .map { it.trim() }.filter { it.isNotEmpty() }
            var nextY = page.list(questions, 317f, 522f, 233f, 3, "Questions in diary")
            val dates = diary.days.associate { it.id to it.logDate }
            val labels = diary.directives.associate { it.id to it.label }
            val allSkipped = diary.entries.filter { it.status == Status.SKIPPED }
            val skipped = allSkipped.takeLast(2).map {
                "${dates[it.dailyLogId]} ${labels[it.directiveId]}: ${it.skipReasonChip ?: "Reason unrecorded"}"
            }
            if (skipped.isNotEmpty() && nextY < 643f) {
                page.text("SKIPPED DOSES", 317f, nextY + 3f, 8f, muted, true)
                nextY = page.list(skipped, 317f, nextY + 18f, 233f, 2, "")
                if (allSkipped.size > 2 && nextY < 679f) {
                    page.text("${allSkipped.size - 2} earlier in diary", 317f, nextY, 8f, muted)
                }
            }

            page.section("Clinical summary", MARGIN, 710f)
            page.box(MARGIN, 720f, 527f, 91f, pale, pale)
            page.paragraph(narrative.text.ifBlank { "Check-ins are ready for review." },
                MARGIN + 12f, 738f, 503f, 5, 9.5f, 13f,
                "Summary abbreviated for one-page brief")
            page.text("Patient reported · ${narrative.source} · Prepared ${localDate()}",
                MARGIN, 830f, 8f, muted)
            page.text("1 / 1", 537f, 830f, 8f, muted)

            pdf.finishPage(pdfPage)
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
