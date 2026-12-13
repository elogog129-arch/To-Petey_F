package com.peteyf.topdf.parse

import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.Xml
import com.peteyf.topdf.convert.Block
import com.peteyf.topdf.convert.ConversionException
import com.peteyf.topdf.convert.TextStyle
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Minimal streaming DOCX (Office Open XML) reader.
 *
 * Supported: paragraphs, run-level bold/italic/underline/size, alignment, headings,
 * bullet lists, explicit line/page breaks, and tables (converted to bordered tables).
 * Embedded images are not rendered; a warning is reported instead of silently dropping them.
 */
object DocxParser {

    private const val WML_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    private class RunSpan(val start: Int, val end: Int, val bold: Boolean, val italic: Boolean, val underline: Boolean, val sizePt: Float?)

    private class ParagraphState {
        val text = StringBuilder()
        val runs = mutableListOf<RunSpan>()
        var runStart = 0
        var bold = false
        var italic = false
        var underline = false
        var sizePt: Float? = null
        var alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
        var headingLevel = 0
        var bullet = false
        var listLevel = 0
        var pageBreak = false

        fun reset() {
            text.setLength(0)
            runs.clear()
            runStart = 0
            bold = false
            italic = false
            underline = false
            sizePt = null
            alignment = Layout.Alignment.ALIGN_NORMAL
            headingLevel = 0
            bullet = false
            listLevel = 0
            pageBreak = false
        }
    }

    fun parse(input: InputStream, warnings: MutableList<String>): List<Block> {
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val parser = Xml.newPullParser()
                    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                    parser.setInput(zip, null)
                    return parseDocument(parser, warnings)
                }
                entry = zip.nextEntry
            }
        }
        throw ConversionException(
            "This is not a valid DOCX file (word/document.xml is missing).",
            "The file may be corrupted or renamed from another format."
        )
    }

    private fun parseDocument(parser: XmlPullParser, warnings: MutableList<String>): List<Block> {
        val blocks = mutableListOf<Block>()
        val paragraph = ParagraphState()

        var inParagraph = false
        var inRun = false
        var inRunProperties = false
        var inParagraphProperties = false
        var inTable = false
        var inRow = false
        var inCell = false
        var tableRows: MutableList<MutableList<String>>? = null
        var currentRow: MutableList<String>? = null
        var cellText: StringBuilder? = null
        var warnedImages = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "p" -> {
                        if (!inTable) {
                            paragraph.reset()
                        }
                        inParagraph = true
                    }

                    "pPr" -> inParagraphProperties = true
                    "rPr" -> inRunProperties = true
                    "r" -> {
                        if (inParagraph) {
                            inRun = true
                            paragraph.bold = false
                            paragraph.italic = false
                            paragraph.underline = false
                            paragraph.sizePt = null
                            paragraph.runStart = paragraph.text.length
                        }
                    }

                    "jc" -> if (inParagraphProperties) {
                        paragraph.alignment = when (attr(parser, "val")) {
                            "center" -> Layout.Alignment.ALIGN_CENTER
                            "right", "end" -> Layout.Alignment.ALIGN_OPPOSITE
                            else -> Layout.Alignment.ALIGN_NORMAL
                        }
                    }

                    "pStyle" -> {
                        val value = attr(parser, "val")
                        if (value != null && value.startsWith("Heading", ignoreCase = true)) {
                            paragraph.headingLevel = value.substring("Heading".length).toIntOrNull() ?: 0
                        }
                    }

                    "numPr" -> {
                        if (inParagraphProperties) {
                            paragraph.bullet = true
                        }
                    }

                    "ilvl" -> if (inParagraphProperties) {
                        paragraph.listLevel = attr(parser, "val")?.toIntOrNull() ?: 0
                    }

                    "b" -> if (inRunProperties) paragraph.bold = attr(parser, "val") != "0" && attr(parser, "val") != "false"
                    "i" -> if (inRunProperties) paragraph.italic = attr(parser, "val") != "0" && attr(parser, "val") != "false"
                    "u" -> if (inRunProperties) paragraph.underline = attr(parser, "val") != "none"
                    "sz" -> if (inRunProperties) {
                        val halfPoints = attr(parser, "val")?.toFloatOrNull()
                        if (halfPoints != null) paragraph.sizePt = halfPoints / 2f
                    }

                    "br" -> {
                        if (attr(parser, "type") == "page") {
                            paragraph.pageBreak = true
                        } else if (inParagraph) {
                            paragraph.text.append('\n')
                        }
                    }

                    "tab" -> if (inParagraph) paragraph.text.append("    ")
                    "drawing" -> if (!warnedImages) {
                        warnings.add("Embedded images in DOCX files are not rendered yet; they were skipped.")
                        warnedImages = true
                    }

                    "tbl" -> {
                        inTable = true
                        tableRows = mutableListOf()
                    }

                    "tr" -> {
                        inRow = true
                        currentRow = mutableListOf()
                    }

                    "tc" -> {
                        inCell = true
                        cellText = StringBuilder()
                    }
                }

                XmlPullParser.TEXT -> if (inParagraph && !parser.isWhitespace) {
                    paragraph.text.append(parser.text)
                }

                XmlPullParser.END_TAG -> when (parser.name) {
                    "r" -> {
                        if (inRun && paragraph.text.length > paragraph.runStart) {
                            paragraph.runs += RunSpan(
                                paragraph.runStart,
                                paragraph.text.length,
                                paragraph.bold,
                                paragraph.italic,
                                paragraph.underline,
                                paragraph.sizePt
                            )
                        }
                        inRun = false
                    }

                    "pPr" -> inParagraphProperties = false
                    "rPr" -> inRunProperties = false

                    "p" -> {
                        if (inCell) {
                            cellText?.let { builder ->
                                if (builder.isNotEmpty()) builder.append('\n')
                                builder.append(paragraph.text)
                            }
                        } else {
                            closeParagraph(paragraph, blocks)
                        }
                        inParagraph = false
                    }

                    "tc" -> {
                        inCell = false
                        currentRow?.add(cellText?.toString()?.trim() ?: "")
                        cellText = null
                    }

                    "tr" -> {
                        inRow = false
                        currentRow?.let { tableRows?.add(it) }
                        currentRow = null
                    }

                    "tbl" -> {
                        inTable = false
                        tableRows?.let { rows ->
                            if (rows.isNotEmpty()) blocks += Block.Table(rows)
                        }
                        tableRows = null
                    }
                }
            }
            event = parser.next()
        }
        if (!inTable) closeParagraph(paragraph, blocks)
        return blocks
    }

    private fun closeParagraph(paragraph: ParagraphState, blocks: MutableList<Block>) {
        val text = paragraph.text.toString()
        if (text.isNotBlank()) {
            val spannable = SpannableString(text)
            for (run in paragraph.runs) {
                if (run.bold) {
                    spannable.setSpan(StyleSpan(Typeface.BOLD), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (run.italic) {
                    spannable.setSpan(StyleSpan(Typeface.ITALIC), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (run.underline) {
                    spannable.setSpan(UnderlineSpan(), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                run.sizePt?.let {
                    spannable.setSpan(AbsoluteSizeSpan(it.toInt().coerceAtLeast(1)), run.start, run.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            val heading = paragraph.headingLevel
            val headingScale = when (heading) {
                1 -> 2.0f
                2 -> 1.6f
                3 -> 1.35f
                4 -> 1.2f
                in 5..6 -> 1.1f
                else -> 1f
            }
            val style = TextStyle(
                bold = heading in 1..6,
                sizeScale = headingScale,
                alignment = paragraph.alignment,
                bullet = paragraph.bullet,
                indentPt = if (paragraph.bullet) 6f + paragraph.listLevel * 12f else 0f,
                spaceBeforePt = if (heading in 1..3) 12f else 0f,
                spaceAfterPt = if (heading in 1..3) 8f else 6f
            )
            blocks += Block.Paragraph(spannable, style)
        }
        if (paragraph.pageBreak) {
            blocks += Block.PageBreak()
        }
        paragraph.reset()
    }

    private fun attr(parser: XmlPullParser, localName: String): String? {
        return parser.getAttributeValue(WML_NS, localName)
            ?: run {
                for (i in 0 until parser.attributeCount) {
                    if (parser.getAttributeName(i) == localName) return parser.getAttributeValue(i)
                }
                null
            }
    }

}
