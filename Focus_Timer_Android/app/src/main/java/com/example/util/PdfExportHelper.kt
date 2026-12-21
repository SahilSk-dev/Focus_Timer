package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.StudySessionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WebPortalHelper {
    const val WEB_URL = "https://focustimer-sk.vercel.app"
    const val ANALYTICS_URL = "https://focustimer-sk.vercel.app/#analytics"
    const val HISTORY_PDF_URL = "https://focustimer-sk.vercel.app/#history"

    fun openWebAnalytics(context: Context) {
        openUrl(context, ANALYTICS_URL)
    }

    fun openWebHistoryReport(context: Context) {
        openUrl(context, HISTORY_PDF_URL)
    }

    fun openUrl(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open browser: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }
}

object PdfExportHelper {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f // ~14mm, matching Web's 14mm margin
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2) // 515f
    private const val BANNER_HEIGHT = 90f // ~32mm, matching Web's dark banner
    private const val MAX_CONTENT_Y = PAGE_HEIGHT - 44f
    private const val TABLE_HEADER_HEIGHT = 23f
    private const val TABLE_ROW_HEIGHT = 20f

    fun generateAndSharePdf(
        context: Context,
        sessions: List<StudySessionEntity>,
        periodName: String = "All Time"
    ) {
        if (sessions.isEmpty()) {
            Toast.makeText(context, "No sessions to export yet", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(context, "Generating PDF report...", Toast.LENGTH_SHORT).show()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val pdfFile = buildPdfFile(context, sessions, periodName)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    pdfFile
                )
                withContext(Dispatchers.Main) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Focus Study Timer Report")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = Intent.createChooser(shareIntent, "Export PDF Report").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(chooser)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        "Could not export PDF: ${e.localizedMessage ?: "Unknown error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun buildPdfFile(
        context: Context,
        sessions: List<StudySessionEntity>,
        periodName: String
    ): File {
        val document = PdfDocument()
        val studyOnly = sessions.filter { !it.isNonStudy }
        val nonStudyOnly = sessions.filter { it.isNonStudy }
        val studyMinutes = studyOnly.sumOf { it.minutes }
        val nonStudyMinutes = nonStudyOnly.sumOf { it.minutes }
        val studyHours = studyMinutes / 60.0
        val nonStudyHours = nonStudyMinutes / 60.0

        val subjectGroups = studyOnly
            .groupBy { it.subject.ifBlank { "Other" } }
            .map { (subj, list) -> Triple(subj, list.size, list.sumOf { it.minutes }) }
            .sortedByDescending { it.third }

        val sortedSessions = sessions.sortedBy { it.timestamp }

        // Pre-calculate exact page count for "Page X of Y"
        val totalPages = computeTotalPages(subjectGroups.size, sortedSessions.size)

        // Paints matching Web jsPDF theme (#09090B banner, #18181B table header, #F8FAFC zebra)
        val bannerBgPaint = Paint().apply {
            color = Color.rgb(9, 9, 11)
            style = Paint.Style.FILL
        }
        val bannerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bannerSubtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(212, 212, 216)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val summaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 24, 27)
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(24, 24, 27)
            style = Paint.Style.FILL
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val cellBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(9, 9, 11)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val zebraPaint = Paint().apply {
            color = Color.rgb(248, 250, 252)
            style = Paint.Style.FILL
        }
        val whiteBgPaint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val borderPaint = Paint().apply {
            color = Color.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(148, 163, 184)
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val generatedDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val titleStr = if (periodName == "All Time") "Full Study Report" else "Study Report ($periodName)"

        var pageNum = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y: Float

        fun drawFooter(c: Canvas, pNum: Int) {
            val footerText = "Page $pNum of $totalPages  |  Focus Study Timer"
            val fw = footerPaint.measureText(footerText)
            c.drawText(footerText, (PAGE_WIDTH - fw) / 2f, PAGE_HEIGHT - 20f, footerPaint)
        }

        fun startNewPage(onHeaderRedraw: ((Canvas, Float) -> Float)? = null) {
            drawFooter(canvas, pageNum)
            document.finishPage(page)
            pageNum++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = MARGIN
            if (onHeaderRedraw != null) {
                y = onHeaderRedraw(canvas, y)
            }
        }

        // Page 1 Top Dark Banner (Matches Web jsPDF exactly)
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), BANNER_HEIGHT, bannerBgPaint)
        canvas.drawText("FOCUS STUDY TIMER", MARGIN, 40f, bannerTitlePaint)
        canvas.drawText("$titleStr  |  Generated: $generatedDate", MARGIN, 62f, bannerSubtitlePaint)

        // Summary line below banner
        val summaryLine = String.format(
            Locale.US,
            "Total Study: %.1f hrs (%d mins)   |   Non-Study: %.1f hrs   |   Sessions: %d",
            studyHours, studyMinutes, nonStudyHours, sessions.size
        )
        y = BANNER_HEIGHT + 26f
        canvas.drawText(summaryLine, MARGIN, y, summaryPaint)
        y += 22f

        // Table 1: Subject Breakdown (if any study sessions)
        if (subjectGroups.isNotEmpty()) {
            // Widths sum = 515f: Subject (255), Sessions (80), Duration (100), Share (80)
            val subjCols = floatArrayOf(255f, 80f, 100f, 80f)
            val subjHeaders = listOf("Subject", "Sessions", "Duration", "Share")

            fun drawSubjectHeader(c: Canvas, startY: Float): Float {
                drawTableHeader(c, startY, subjCols, subjHeaders, headerBgPaint, headerTextPaint, borderPaint)
                return startY + TABLE_HEADER_HEIGHT
            }

            if (y + 18f + TABLE_HEADER_HEIGHT + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                startNewPage()
            }
            canvas.drawText("Subject Summary", MARGIN, y + 10f, sectionPaint)
            y += 16f
            y = drawSubjectHeader(canvas, y)

            subjectGroups.forEachIndexed { idx, (subj, count, mins) ->
                if (y + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                    startNewPage { c, ny -> drawSubjectHeader(c, ny) }
                }
                val pct = if (studyMinutes > 0) (mins * 100.0 / studyMinutes) else 0.0
                val hrs = mins / 60
                val remM = mins % 60
                val durStr = if (hrs > 0) "${hrs}h ${remM}m" else "${remM}m"
                drawTableRow(
                    canvas, y, subjCols,
                    listOf(subj, count.toString(), durStr, String.format(Locale.US, "%.1f%%", pct)),
                    if (idx % 2 == 1) zebraPaint else whiteBgPaint,
                    borderPaint, cellBoldPaint, cellTextPaint, boldFirstCol = true
                )
                y += TABLE_ROW_HEIGHT
            }
            y += 18f
        }

        // Table 2: Unified Session Log (Matches Web: Date | Time | Subject | Work Type | Duration | Category)
        // Widths sum = 515f: Date (64), Time (106), Subject (140), Work Type (85), Duration (56), Category (64)
        val logCols = floatArrayOf(64f, 106f, 140f, 85f, 56f, 64f)
        val logHeaders = listOf("Date", "Time", "Subject", "Work Type", "Duration", "Category")

        fun drawLogHeader(c: Canvas, startY: Float): Float {
            drawTableHeader(c, startY, logCols, logHeaders, headerBgPaint, headerTextPaint, borderPaint)
            return startY + TABLE_HEADER_HEIGHT
        }

        if (y + 18f + TABLE_HEADER_HEIGHT + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
            startNewPage()
        }
        canvas.drawText("Session Log (${sortedSessions.size})", MARGIN, y + 10f, sectionPaint)
        y += 16f
        y = drawLogHeader(canvas, y)

        sortedSessions.forEachIndexed { idx, s ->
            if (y + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                startNewPage { c, ny -> drawLogHeader(c, ny) }
            }
            val endMs = s.timestamp
            val startMs = endMs - (s.minutes * 60_000L)
            val timeRange = if (endMs > 0L) "${timeFmt.format(Date(startMs))} - ${timeFmt.format(Date(endMs))}" else "-"
            val subjDisplay = if (!s.subSubject.isNullOrBlank()) "${s.subject} (${s.subSubject})" else s.subject
            val workStr = s.workType.ifBlank { "N/A" }
            val catStr = if (s.isNonStudy) "Non-Study" else "Study"

            drawTableRow(
                canvas, y, logCols,
                listOf(s.date, timeRange, subjDisplay, workStr, "${s.minutes} min", catStr),
                if (idx % 2 == 1) zebraPaint else whiteBgPaint,
                borderPaint, cellBoldPaint, cellTextPaint, boldFirstCol = false
            )
            y += TABLE_ROW_HEIGHT
        }

        drawFooter(canvas, pageNum)
        document.finishPage(page)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, "focus-timer-report.pdf")
        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        return outFile
    }

    private fun computeTotalPages(subjectCount: Int, sessionCount: Int): Int {
        var pages = 1
        var y = BANNER_HEIGHT + 26f + 22f

        if (subjectCount > 0) {
            if (y + 18f + TABLE_HEADER_HEIGHT + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                pages++
                y = MARGIN
            }
            y += 16f + TABLE_HEADER_HEIGHT
            repeat(subjectCount) {
                if (y + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                    pages++
                    y = MARGIN + TABLE_HEADER_HEIGHT
                }
                y += TABLE_ROW_HEIGHT
            }
            y += 18f
        }

        if (y + 18f + TABLE_HEADER_HEIGHT + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
            pages++
            y = MARGIN
        }
        y += 16f + TABLE_HEADER_HEIGHT
        repeat(sessionCount) {
            if (y + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                pages++
                y = MARGIN + TABLE_HEADER_HEIGHT
            }
            y += TABLE_ROW_HEIGHT
        }
        return pages
    }

    private fun drawTableHeader(
        canvas: Canvas,
        y: Float,
        colWidths: FloatArray,
        headers: List<String>,
        bgPaint: Paint,
        textPaint: Paint,
        borderPaint: Paint
    ) {
        val rect = RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + TABLE_HEADER_HEIGHT)
        canvas.drawRect(rect, bgPaint)
        canvas.drawRect(rect, borderPaint)

        var x = MARGIN
        headers.forEachIndexed { idx, title ->
            val w = colWidths[idx]
            if (idx > 0) {
                canvas.drawLine(x, y, x, y + TABLE_HEADER_HEIGHT, borderPaint)
            }
            val textY = y + (TABLE_HEADER_HEIGHT / 2f) + 3f
            canvas.drawText(ellipsize(title, textPaint, w - 10f), x + 5f, textY, textPaint)
            x += w
        }
    }

    private fun drawTableRow(
        canvas: Canvas,
        y: Float,
        colWidths: FloatArray,
        values: List<String>,
        bgPaint: Paint,
        borderPaint: Paint,
        boldPaint: Paint,
        normalPaint: Paint,
        boldFirstCol: Boolean
    ) {
        val rect = RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + TABLE_ROW_HEIGHT)
        canvas.drawRect(rect, bgPaint)
        canvas.drawRect(rect, borderPaint)

        var x = MARGIN
        values.forEachIndexed { idx, raw ->
            val w = colWidths[idx]
            if (idx > 0) {
                canvas.drawLine(x, y, x, y + TABLE_ROW_HEIGHT, borderPaint)
            }
            val paint = if (boldFirstCol && idx == 0) boldPaint else normalPaint
            val textY = y + (TABLE_ROW_HEIGHT / 2f) + 3f
            canvas.drawText(ellipsize(raw, paint, w - 10f), x + 5f, textY, paint)
            x += w
        }
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 4f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val ellipsisWidth = paint.measureText(ellipsis)
        val count = paint.breakText(text, true, (maxWidth - ellipsisWidth).coerceAtLeast(1f), null)
        return if (count > 0) text.substring(0, count) + ellipsis else ellipsis
    }
}
