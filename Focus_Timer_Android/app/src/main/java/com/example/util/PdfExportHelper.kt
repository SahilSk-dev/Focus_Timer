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
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2) // 523f
    private const val MAX_CONTENT_Y = PAGE_HEIGHT - 46f
    private const val TABLE_HEADER_HEIGHT = 24f
    private const val TABLE_ROW_HEIGHT = 22f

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
                        putExtra(Intent.EXTRA_SUBJECT, "Focus Timer Study Report")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = Intent.createChooser(shareIntent, "Export Study Report PDF").apply {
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

    fun generateAndShareAnalysisPdf(context: Context, report: AnalyticsReport) {
        WebPortalHelper.openWebAnalytics(context)
    }

    private fun buildPdfFile(
        context: Context,
        sessions: List<StudySessionEntity>,
        periodName: String
    ): File {
        val document = PdfDocument()
        val studyOnly = sessions.filter { !it.isNonStudy }
        val totalMinutes = studyOnly.sumOf { it.minutes }
        val totalHours = totalMinutes / 60.0
        val activeDays = studyOnly.map { it.date }.distinct().size.coerceAtLeast(1)

        // Paints
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#09090B")
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#52525B")
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#09090B")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cardLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#71717A")
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val cardValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#09090B")
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#18181B")
            style = Paint.Style.FILL
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18181B")
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val cellBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#09090B")
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val zebraPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val whiteBgPaint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val cardBgPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#71717A")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val generatedAt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())

        var pageNum = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = MARGIN

        fun drawFooter(c: Canvas, pNum: Int) {
            c.drawLine(MARGIN, PAGE_HEIGHT - 34f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 34f, borderPaint)
            c.drawText("Focus Timer · Study Report", MARGIN, PAGE_HEIGHT - 20f, footerPaint)
            val pageText = "Page $pNum"
            val pw = footerPaint.measureText(pageText)
            c.drawText(pageText, PAGE_WIDTH - MARGIN - pw, PAGE_HEIGHT - 20f, footerPaint)
        }

        fun startNewPage(onHeaderRedraw: ((Canvas, Float) -> Float)? = null) {
            drawFooter(canvas, pageNum)
            document.finishPage(page)
            pageNum++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            y = MARGIN
            canvas.drawText("Focus Timer — Study Report (cont.)", MARGIN, y + 10f, subtitlePaint)
            y += 22f
            if (onHeaderRedraw != null) {
                y = onHeaderRedraw(canvas, y)
            }
        }

        // 1. Report Header
        canvas.drawText("Focus Timer — Study Report", MARGIN, y + 18f, titlePaint)
        y += 26f
        canvas.drawText("Period: $periodName  ·  Generated: $generatedAt", MARGIN, y + 10f, subtitlePaint)
        y += 22f

        // 2. Summary KPI Cards (3 equal boxes)
        val cardGap = 10f
        val cardWidth = (CONTENT_WIDTH - cardGap * 2) / 3f
        val cardHeight = 46f
        val kpis = listOf(
            "Total Study Time" to String.format(Locale.US, "%.1f hrs (%d min)", totalHours, totalMinutes),
            "Study Sessions" to "${studyOnly.size} sessions",
            "Active Days" to "$activeDays days"
        )
        kpis.forEachIndexed { idx, (label, value) ->
            val left = MARGIN + idx * (cardWidth + cardGap)
            val rect = RectF(left, y, left + cardWidth, y + cardHeight)
            canvas.drawRoundRect(rect, 6f, 6f, cardBgPaint)
            canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
            canvas.drawText(label, left + 10f, y + 16f, cardLabelPaint)
            canvas.drawText(ellipsize(value, cardValuePaint, cardWidth - 20f), left + 10f, y + 34f, cardValuePaint)
        }
        y += cardHeight + 20f

        // 3. Subject Breakdown Table
        val subjectGroups = studyOnly
            .groupBy { it.subject.ifBlank { "Other" } }
            .map { (subj, list) ->
                Triple(subj, list.size, list.sumOf { it.minutes })
            }
            .sortedByDescending { it.third }

        if (subjectGroups.isNotEmpty()) {
            // Column widths: Subject (253), Sessions (80), Duration (110), Share (80) = 523
            val subjCols = floatArrayOf(253f, 80f, 110f, 80f)
            val subjHeaders = listOf("Subject", "Sessions", "Duration", "Share")

            fun drawSubjectHeader(c: Canvas, startY: Float): Float {
                drawTableHeader(c, startY, subjCols, subjHeaders, headerBgPaint, headerTextPaint, borderPaint)
                return startY + TABLE_HEADER_HEIGHT
            }

            if (y + 20f + TABLE_HEADER_HEIGHT + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                startNewPage()
            }
            canvas.drawText("Subject Breakdown", MARGIN, y + 12f, sectionPaint)
            y += 18f
            y = drawSubjectHeader(canvas, y)

            subjectGroups.forEachIndexed { idx, (subj, count, mins) ->
                if (y + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                    startNewPage { c, ny -> drawSubjectHeader(c, ny) }
                }
                val pct = if (totalMinutes > 0) (mins * 100.0 / totalMinutes) else 0.0
                val hrs = mins / 60
                val remM = mins % 60
                val durStr = if (hrs > 0) "${hrs}h ${remM}m" else "${remM}m"
                val cells = listOf(
                    subj,
                    count.toString(),
                    durStr,
                    String.format(Locale.US, "%.1f%%", pct)
                )
                drawTableRow(
                    canvas, y, subjCols, cells,
                    if (idx % 2 == 1) zebraPaint else whiteBgPaint,
                    borderPaint, cellBoldPaint, cellTextPaint, boldFirstCol = true
                )
                y += TABLE_ROW_HEIGHT
            }
            y += 20f
        }

        // 4. Detailed Session Log Table
        // Column widths: Date (78), Time (68), Subject (175), Work Type (122), Duration (80) = 523
        val logCols = floatArrayOf(78f, 68f, 175f, 122f, 80f)
        val logHeaders = listOf("Date", "Time", "Subject", "Work Type", "Duration")

        fun drawLogHeader(c: Canvas, startY: Float): Float {
            drawTableHeader(c, startY, logCols, logHeaders, headerBgPaint, headerTextPaint, borderPaint)
            return startY + TABLE_HEADER_HEIGHT
        }

        if (y + 20f + TABLE_HEADER_HEIGHT + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
            startNewPage()
        }
        canvas.drawText("Session Log (${sessions.size})", MARGIN, y + 12f, sectionPaint)
        y += 18f
        y = drawLogHeader(canvas, y)

        val sortedSessions = sessions.sortedByDescending { it.timestamp }
        sortedSessions.forEachIndexed { idx, s ->
            if (y + TABLE_ROW_HEIGHT > MAX_CONTENT_Y) {
                startNewPage { c, ny -> drawLogHeader(c, ny) }
            }
            val subjDisplay = if (!s.subSubject.isNullOrBlank()) "${s.subject} (${s.subSubject})" else s.subject
            val workDisplay = if (s.isNonStudy) "${s.workType} · Non-Study" else s.workType
            val timeStr = timeFmt.format(Date(s.timestamp))
            val cells = listOf(
                s.date,
                timeStr,
                subjDisplay,
                workDisplay,
                "${s.minutes} min"
            )
            drawTableRow(
                canvas, y, logCols, cells,
                if (idx % 2 == 1) zebraPaint else whiteBgPaint,
                borderPaint, cellBoldPaint, cellTextPaint, boldFirstCol = false
            )
            y += TABLE_ROW_HEIGHT
        }

        drawFooter(canvas, pageNum)
        document.finishPage(page)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val outFile = File(exportDir, "Focus_Timer_Report_$fileDate.pdf")
        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        return outFile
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
            val textY = y + (TABLE_HEADER_HEIGHT / 2f) + 3.5f
            canvas.drawText(ellipsize(title, textPaint, w - 12f), x + 6f, textY, textPaint)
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
            canvas.drawText(ellipsize(raw, paint, w - 12f), x + 6f, textY, paint)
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
