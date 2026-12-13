package com.peteyf.topdf.convert

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BulletSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import java.io.OutputStream
import kotlin.math.max

/**
 * Lays out styled text blocks into a paginated PDF using android.graphics.pdf.PdfDocument.
 * All geometry is expressed in PDF points (1/72 inch), which matches the PdfDocument
 * canvas coordinate system for pages created via PageInfo.Builder.
 */
class PdfComposer(
    private val options: LayoutOptions,
    private val warnings: MutableList<String>
) {
    private val paintCache = HashMap<Int, TextPaint>()
    private val rulePaint = Paint().apply {
        strokeWidth = 1f
        color = Color.GRAY
    }
    private val borderPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.75f
        color = Color.DKGRAY
    }
    private val footerPaint = Paint().apply {
        textSize = 9f
        color = Color.GRAY
        textAlign = Paint.Align.CENTER
    }

    fun compose(blocks: List<Block>, output: OutputStream) {
        val document = PdfDocument()
        try {
            val writer = PageWriter(document)
            for (block in blocks) {
                when (block) {
                    is Block.Paragraph -> writer.drawParagraph(
                        buildLayout(block.text, block.style, writer.contentWidthPt - block.style.indentPt),
                        block.style
                    )
                    is Block.PageBreak -> writer.pageBreak(block.count)
                    is Block.Rule -> writer.drawRule(block.thicknessPt)
                    is Block.Table -> writer.drawTable(block)
                }
            }
            writer.finish()
            document.writeTo(output)
        } finally {
            document.close()
        }
    }

    private fun buildLayout(text: CharSequence, style: TextStyle, widthPt: Float): StaticLayout {
        val paint = paintFor(style)
        val spannable = applyParagraphStyle(text, style)
        val width = widthPt.toInt().coerceIn(1, 100000)
        return StaticLayout.Builder.obtain(spannable, 0, spannable.length, paint, width)
            .setAlignment(style.alignment)
            .setLineSpacing(0f, style.lineSpacingMult)
            .setIncludePad(false)
            .build()
    }

    private fun applyParagraphStyle(text: CharSequence, style: TextStyle): SpannableString {
        val spannable = if (text is SpannableString) text else SpannableString(text)
        if (style.bold) {
            spannable.setSpan(StyleSpan(Typeface.BOLD), 0, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (style.italic) {
            spannable.setSpan(StyleSpan(Typeface.ITALIC), 0, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (style.underline) {
            spannable.setSpan(UnderlineSpan(), 0, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (style.sizeScale != 1f) {
            spannable.setSpan(RelativeSizeSpan(style.sizeScale), 0, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (style.monospace) {
            spannable.setSpan(TypefaceSpan("monospace"), 0, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (style.bullet) {
            spannable.setSpan(BulletSpan(12), 0, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        style.color?.let {
            spannable.setSpan(ForegroundColorSpan(it), 0, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return spannable
    }

    private fun paintFor(style: TextStyle): TextPaint {
        val key = (if (style.bold) 1 else 0) or
            (if (style.italic) 2 else 0) or
            (if (style.monospace) 4 else 0)
        return paintCache.getOrPut(key) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = options.baseTextSizePt
                typeface = when {
                    style.monospace -> Typeface.MONOSPACE
                    style.bold && style.italic -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
                    style.bold -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    style.italic -> Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
                    else -> Typeface.SANS_SERIF
                }
            }
        }
    }

    private inner class PageWriter(private val document: PdfDocument) {
        val contentWidthPt = options.pageWidthPt - 2 * options.marginPt
        val contentHeightPt = options.pageHeightPt - 2 * options.marginPt
        private val bottomLimit = options.marginPt + contentHeightPt

        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var cursorY = options.marginPt
        private var warnedOversizedLine = false

        fun startPage() {
            page?.let { document.finishPage(it) }
            pageNumber += 1
            val newPage = document.startPage(
                PdfDocument.PageInfo.Builder(
                    options.pageWidthPt.toInt().coerceAtLeast(1),
                    options.pageHeightPt.toInt().coerceAtLeast(1),
                    pageNumber
                ).create()
            )
            page = newPage
            canvas = newPage.canvas
            cursorY = options.marginPt
            if (options.pageNumbers) {
                newPage.canvas.drawText(
                    pageNumber.toString(),
                    options.pageWidthPt / 2f,
                    options.pageHeightPt - options.marginPt / 2f + 3f,
                    footerPaint
                )
            }
        }

        fun ensureSpace(needed: Float) {
            if (page == null || cursorY + needed > bottomLimit) startPage()
        }

        fun pageBreak(count: Int) {
            repeat(count.coerceIn(1, 1000)) { startPage() }
        }

        fun drawRule(thicknessPt: Float) {
            ensureSpace(thicknessPt + 8f)
            val c = canvas ?: return
            val y = cursorY + 4f
            c.drawLine(options.marginPt, y, options.pageWidthPt - options.marginPt, y, rulePaint)
            cursorY += thicknessPt + 8f
        }

        fun drawParagraph(layout: StaticLayout, style: TextStyle) {
            cursorY += style.spaceBeforePt
            var lineIndex = 0
            while (lineIndex < layout.lineCount) {
                val lineHeight = layout.getLineBottom(lineIndex) - layout.getLineTop(lineIndex)
                if (page == null || cursorY + lineHeight > bottomLimit) startPage()
                val startLine = lineIndex
                var endLine = startLine
                var chunkHeight = 0f
                val available = bottomLimit - cursorY
                while (endLine < layout.lineCount) {
                    val h = layout.getLineBottom(endLine) - layout.getLineTop(endLine)
                    if (endLine > startLine && chunkHeight + h > available) break
                    chunkHeight += h
                    endLine += 1
                }
                if (endLine > startLine && chunkHeight > available && !warnedOversizedLine) {
                    warnings.add("Some lines were taller than one page and may be clipped.")
                    warnedOversizedLine = true
                }
                val c = canvas ?: return
                c.save()
                c.clipRect(0f, cursorY - 1f, options.pageWidthPt, cursorY + chunkHeight + 2f)
                c.translate(options.marginPt + style.indentPt, cursorY - layout.getLineTop(startLine))
                layout.draw(c)
                c.restore()
                cursorY += chunkHeight
                lineIndex = endLine
            }
            cursorY += style.spaceAfterPt
        }

        fun drawTable(block: Block.Table) {
            if (block.rows.isEmpty()) return
            val columns = max(1, block.rows.maxOf { it.size })
            val columnWidth = contentWidthPt / columns
            val padding = 4f

            for ((rowIndex, row) in block.rows.withIndex()) {
                val cellLayouts = arrayOfNulls<StaticLayout>(columns)
                var rowHeight = 0f
                for (column in 0 until columns) {
                    val cellText = row.getOrNull(column) ?: ""
                    val style = if (block.hasHeaderRow && rowIndex == 0) {
                        TextStyle(bold = true, spaceAfterPt = 0f)
                    } else {
                        TextStyle(spaceAfterPt = 0f)
                    }
                    val layout = buildLayout(cellText, style, columnWidth - 2 * padding)
                    cellLayouts[column] = layout
                    rowHeight = max(rowHeight, layout.height.toFloat())
                }
                rowHeight += 2 * padding

                if (rowHeight > contentHeightPt) {
                    warnings.add("A table row was taller than one page and was clipped.")
                    rowHeight = contentHeightPt
                }
                ensureSpace(rowHeight)
                val c = canvas ?: continue
                val top = cursorY
                val left = options.marginPt
                val right = left + columnWidth * columns

                for (column in 0 until columns) {
                    val layout = cellLayouts[column] ?: continue
                    val cellLeft = left + column * columnWidth
                    c.save()
                    c.clipRect(cellLeft, top, cellLeft + columnWidth, top + rowHeight)
                    c.translate(cellLeft + padding, top + padding)
                    layout.draw(c)
                    c.restore()
                }
                c.drawRect(left, top, right, top + rowHeight, borderPaint)
                for (column in 1 until columns) {
                    val x = left + column * columnWidth
                    c.drawLine(x, top, x, top + rowHeight, borderPaint)
                }
                cursorY = top + rowHeight + 2f
            }
            cursorY += 6f
        }

        fun finish() {
            if (page == null) startPage()
            page?.let { document.finishPage(it) }
            page = null
            canvas = null
        }
    }
}
