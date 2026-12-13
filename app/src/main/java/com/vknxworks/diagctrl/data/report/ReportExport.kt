package com.vknxworks.diagctrl.data.report

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.vknxworks.diagctrl.R
import com.vknxworks.diagctrl.data.diag.Category
import com.vknxworks.diagctrl.data.diag.Outcome
import com.vknxworks.diagctrl.data.diag.Report
import com.vknxworks.diagctrl.data.diag.TestId
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date

/** Writes a saved report as a PDF (to hand to a customer) or as plain text (to paste into a message). */
object ReportExport {
    fun outcomeText(context: Context, o: Outcome): String = context.getString(
        when (o) {
            Outcome.PASS -> R.string.o_pass
            Outcome.FAIL -> R.string.o_fail
            Outcome.SKIPPED -> R.string.o_skipped
            Outcome.NOT_PRESENT -> R.string.o_not_present
        },
    )

    fun date(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(millis))

    /** One sentence on how the phone did. */
    fun verdict(context: Context, r: Report): String = when {
        r.results.isEmpty() -> context.getString(R.string.verdict_none)
        r.failed == 0 -> context.getString(R.string.verdict_ok)
        else -> context.resources.getQuantityString(R.plurals.verdict_problems, r.failed, r.failed)
    }

    fun counts(context: Context, r: Report): String = context.getString(
        R.string.report_counts,
        r.passed,
        r.failed,
        r.results.count { it.outcome == Outcome.SKIPPED },
        r.results.count { it.outcome == Outcome.NOT_PRESENT },
    )

    /** A file name with only letters, digits, spaces, dots, dashes and underscores. */
    fun fileName(r: Report, ext: String): String {
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(Date(r.createdAt))
        val title = r.title.replace(Regex("[^\\p{L}\\p{N} ._-]"), " ").replace(Regex("\\s+"), " ").trim().take(60)
        return listOf("DiagCtrl", title, day).filter { it.isNotBlank() }.joinToString(" - ") + ".$ext"
    }

    fun text(context: Context, r: Report): String = buildString {
        r.business?.takeIf { it.isNotBlank() }?.let { appendLine(it) }
        appendLine(context.getString(R.string.report_heading))
        appendLine(r.title)
        appendLine(date(r.createdAt))
        r.technician?.takeIf { it.isNotBlank() }?.let { appendLine(context.getString(R.string.report_by, it)) }
        appendLine()
        appendLine(verdict(context, r))
        appendLine(counts(context, r))
        r.note?.takeIf { it.isNotBlank() }?.let { appendLine(); appendLine(it) }
        appendLine()
        appendLine(context.getString(R.string.report_device).uppercase())
        r.device.forEach { appendLine("${it.label}: ${it.value}") }
        Category.entries.forEach { cat ->
            val rows = r.results.filter { it.id.category == cat }.sortedBy { it.id.ordinal }
            if (rows.isEmpty()) return@forEach
            appendLine()
            appendLine(context.getString(cat.title).uppercase())
            rows.forEach { t ->
                appendLine("${context.getString(t.id.title)}: ${outcomeText(context, t.outcome)}")
                t.details.forEach { appendLine("  ${it.label}: ${it.value}") }
            }
        }
        appendLine()
        r.contact?.takeIf { it.isNotBlank() }?.let { appendLine(it) }
        append(context.getString(R.string.report_made_with, r.appVersion))
    }

    // ---------- PDF ----------

    private const val W = 595
    private const val H = 842
    private const val M = 44f

    private class Pen(val context: Context, val doc: PdfDocument, val footer: String) {
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        val canvas get() = page!!.canvas

        fun newPage() {
            finish()
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M
        }

        fun finish() {
            val p = page ?: return
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f; color = Color.rgb(110, 114, 122) }
            p.canvas.drawText(footer, M, H - 24f, paint)
            val n = context.getString(R.string.report_page, pageNo)
            p.canvas.drawText(n, W - M - paint.measureText(n), H - 24f, paint)
            doc.finishPage(p)
            page = null
        }

        fun room(h: Float) {
            if (page == null || y + h > H - 50f) newPage()
        }

        fun layout(text: String, paint: TextPaint, width: Float): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(10))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.15f)
                .build()

        fun text(text: String, paint: TextPaint, x: Float = M, width: Float = W - 2 * M, gap: Float = 4f) {
            val l = layout(text, paint, width)
            room(l.height.toFloat())
            canvas.save()
            canvas.translate(x, y)
            l.draw(canvas)
            canvas.restore()
            y += l.height + gap
        }
    }

    private fun paint(size: Float, bold: Boolean = false, color: Int = Color.rgb(17, 18, 22)) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }

    private fun outcomeColor(o: Outcome) = when (o) {
        Outcome.PASS -> Color.rgb(21, 128, 61)
        Outcome.FAIL -> Color.rgb(209, 43, 74)
        else -> Color.rgb(110, 114, 122)
    }

    fun pdf(context: Context, r: Report, out: OutputStream) {
        val doc = PdfDocument()
        val pen = Pen(context, doc, listOfNotNull(r.contact?.takeIf { it.isNotBlank() }, context.getString(R.string.report_made_with, r.appVersion)).joinToString("  ·  "))
        try {
            pen.newPage()
            val muted = Color.rgb(94, 98, 108)
            r.business?.takeIf { it.isNotBlank() }?.let { pen.text(it, paint(20f, bold = true), gap = 2f) }
            pen.text(context.getString(R.string.report_heading), paint(12f, color = muted), gap = 14f)
            pen.text(r.title, paint(16f, bold = true), gap = 2f)
            val meta = listOfNotNull(date(r.createdAt), r.technician?.takeIf { it.isNotBlank() }?.let { context.getString(R.string.report_by, it) }).joinToString("  ·  ")
            pen.text(meta, paint(10f, color = muted), gap = 14f)

            // The verdict, in a tinted band.
            val verdict = verdict(context, r)
            val vp = paint(14f, bold = true, color = if (r.failed == 0) Color.rgb(21, 128, 61) else Color.rgb(209, 43, 74))
            val band = pen.layout(verdict, vp, W - 2 * M - 24f)
            pen.room(band.height + 40f)
            val bg = Paint().apply { color = if (r.failed == 0) Color.rgb(232, 247, 238) else Color.rgb(253, 236, 240) }
            pen.canvas.drawRoundRect(M, pen.y, W - M, pen.y + band.height + 36f, 10f, 10f, bg)
            pen.canvas.save()
            pen.canvas.translate(M + 12f, pen.y + 9f)
            band.draw(pen.canvas)
            pen.canvas.restore()
            pen.canvas.drawText(counts(context, r), M + 12f, pen.y + band.height + 24f, paint(9.5f, color = muted))
            pen.y += band.height + 50f
            r.note?.takeIf { it.isNotBlank() }?.let { pen.text(it, paint(10.5f), gap = 12f) }

            fun heading(t: String) {
                pen.room(40f)
                pen.y += 6f
                pen.text(t.uppercase(), paint(9f, bold = true, color = muted), gap = 4f)
                val line = Paint().apply { color = Color.rgb(220, 223, 228); strokeWidth = 0.8f }
                pen.canvas.drawLine(M, pen.y, W - M, pen.y, line)
                pen.y += 6f
            }

            fun row(label: String, value: String, valueColor: Int = Color.rgb(17, 18, 22), boldValue: Boolean = false) {
                val lp = paint(10f, color = muted)
                val vpaint = paint(10f, bold = boldValue, color = valueColor)
                val labelW = 170f
                val ll = pen.layout(label, lp, labelW - 8f)
                val vl = pen.layout(value, vpaint, W - 2 * M - labelW)
                val h = maxOf(ll.height, vl.height).toFloat()
                pen.room(h + 4f)
                pen.canvas.save()
                pen.canvas.translate(M, pen.y)
                ll.draw(pen.canvas)
                pen.canvas.translate(labelW, 0f)
                vl.draw(pen.canvas)
                pen.canvas.restore()
                pen.y += h + 4f
            }

            heading(context.getString(R.string.report_device))
            r.device.forEach { row(it.label, it.value) }

            Category.entries.forEach { cat ->
                val rows = r.results.filter { it.id.category == cat }.sortedBy { it.id.ordinal }
                if (rows.isEmpty()) return@forEach
                heading(context.getString(cat.title))
                rows.forEach { t ->
                    pen.y += 2f
                    row(context.getString(t.id.title), outcomeText(context, t.outcome), outcomeColor(t.outcome), boldValue = true)
                    t.details.forEach { d -> row("    " + d.label, d.value) }
                }
            }
            val untested = TestId.entries.filter { id -> r.results.none { it.id == id } }
            if (untested.isNotEmpty() && r.results.isNotEmpty()) {
                heading(context.getString(R.string.report_not_tested))
                pen.text(untested.joinToString(", ") { context.getString(it.title) }, paint(10f, color = muted))
            }
            pen.finish()
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }
}
