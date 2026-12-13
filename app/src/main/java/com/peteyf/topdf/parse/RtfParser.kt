package com.peteyf.topdf.parse

import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import com.peteyf.topdf.convert.Block
import com.peteyf.topdf.convert.ConversionException
import com.peteyf.topdf.convert.TextStyle

/**
 * Pragmatic RTF reader. Handles common control words (bold, italic, underline, font size,
 * alignment, spacing, indent), \uN unicode escapes, \'hh byte escapes, paragraphs,
 * line breaks, page breaks, and skips metadata destinations (fonttbl, colortbl, ...).
 */
object RtfParser {

    private class RunSpan(
        val start: Int,
        val end: Int,
        val bold: Boolean,
        val italic: Boolean,
        val underline: Boolean,
        val sizePt: Float?
    )

    private class GroupState {
        var bold = false
        var italic = false
        var underline = false
        var sizePt: Float? = null
        var skip = false

        fun copyFrom(other: GroupState) {
            bold = other.bold
            italic = other.italic
            underline = other.underline
            sizePt = other.sizePt
            skip = other.skip
        }
    }

    private class ControlWord(val word: String, val number: Int?, val endIndex: Int)

    private val skipDestinations = setOf(
        "fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer",
        "footnote", "listtable", "listoverridetable", "generator", "xmlnstbl", "rsidtbl",
        "themedata", "colorschememapping", "latentstyles", "datastore", "revtbl"
    )

    fun parse(text: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val out = StringBuilder()
        val runs = mutableListOf<RunSpan>()
        val groups = ArrayDeque<GroupState>()
        val current = GroupState()

        var runStart = 0
        var alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
        var indentPt = 0f
        var spaceAfterPt = 6f
        var spaceBeforePt = 0f
        var pageBreak = false
        var groupJustOpened = false
        var pendingSkipChars = 0

        val n = text.length

        fun readControlWord(start: Int): ControlWord {
            var j = start
            val letters = StringBuilder()
            while (j < n && text[j].isLetter()) {
                letters.append(text[j])
                j += 1
            }
            var negative = false
            if (j < n && text[j] == '-') {
                negative = true
                j += 1
            }
            val digitsStart = j
            while (j < n && text[j].isDigit()) j += 1
            var number: Int? = null
            if (j > digitsStart) {
                number = (if (negative) -1 else 1) * (text.substring(digitsStart, j).toIntOrNull() ?: 0)
            } else if (negative) {
                j -= 1
            }
            if (j < n && text[j] == ' ') j += 1
            return ControlWord(letters.toString(), number, j)
        }

        fun closeRun() {
            if (out.length > runStart) {
                runs += RunSpan(runStart, out.length, current.bold, current.italic, current.underline, current.sizePt)
            }
            runStart = out.length
        }

        fun closeParagraph() {
            closeRun()
            val paragraphText = out.toString()
            if (paragraphText.isNotBlank()) {
                val spannable = SpannableString(paragraphText)
                for (run in runs) {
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
                        spannable.setSpan(
                            AbsoluteSizeSpan(it.toInt().coerceAtLeast(1)),
                            run.start,
                            run.end,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                }
                blocks += Block.Paragraph(
                    spannable,
                    TextStyle(
                        alignment = alignment,
                        indentPt = indentPt,
                        spaceBeforePt = spaceBeforePt,
                        spaceAfterPt = spaceAfterPt
                    )
                )
            } else if (blocks.isNotEmpty()) {
                blocks += Block.Paragraph("", TextStyle(spaceAfterPt = 6f))
            }
            if (pageBreak) {
                blocks += Block.PageBreak()
            }
            out.setLength(0)
            runs.clear()
            runStart = 0
            pageBreak = false
        }

        var i = 0
        while (i < n) {
            val c = text[i]
            when {
                c == '{' -> {
                    val state = GroupState()
                    state.copyFrom(current)
                    groups.addLast(state)
                    groupJustOpened = true
                    i += 1
                }

                c == '}' -> {
                    groups.removeLastOrNull()?.let { current.copyFrom(it) }
                    groupJustOpened = false
                    i += 1
                }

                c == '\\' && i + 1 < n && text[i + 1].isLetter() -> {
                    val control = readControlWord(i + 1)
                    if (groupJustOpened && control.word in skipDestinations) {
                        current.skip = true
                    }
                    groupJustOpened = false
                    if (!current.skip) {
                        when (control.word) {
                            "b" -> {
                                closeRun()
                                current.bold = control.number != 0
                            }
                            "i" -> {
                                closeRun()
                                current.italic = control.number != 0
                            }
                            "ul" -> {
                                closeRun()
                                current.underline = control.number != 0
                            }
                            "ulnone" -> {
                                closeRun()
                                current.underline = false
                            }
                            "fs" -> {
                                closeRun()
                                current.sizePt = control.number?.div(2f)
                            }
                            "plain" -> {
                                closeRun()
                                current.bold = false
                                current.italic = false
                                current.underline = false
                                current.sizePt = null
                            }
                            "par" -> closeParagraph()
                            "line" -> out.append('\n')
                            "tab" -> out.append("    ")
                            "page" -> pageBreak = true
                            "u" -> {
                                val code = (control.number ?: 0) and 0xFFFF
                                out.append(code.toChar())
                                pendingSkipChars = if (pendingSkipChars > 0) pendingSkipChars else 1
                            }
                            "uc" -> pendingSkipChars = control.number ?: 1
                            "qc" -> alignment = Layout.Alignment.ALIGN_CENTER
                            "qj", "ql" -> alignment = Layout.Alignment.ALIGN_NORMAL
                            "qr" -> alignment = Layout.Alignment.ALIGN_OPPOSITE
                            "pard" -> {
                                closeRun()
                                alignment = Layout.Alignment.ALIGN_NORMAL
                                indentPt = 0f
                                spaceAfterPt = 6f
                                spaceBeforePt = 0f
                            }
                            "li" -> indentPt = (control.number ?: 0) / 20f
                            "sa" -> spaceAfterPt = (control.number ?: 0) / 20f
                            "sb" -> spaceBeforePt = (control.number ?: 0) / 20f
                            "emdash" -> out.append('\u2014')
                            "endash" -> out.append('\u2013')
                            "lquote" -> out.append('\u2018')
                            "rquote" -> out.append('\u2019')
                            "ldblquote" -> out.append('\u201C')
                            "rdblquote" -> out.append('\u201D')
                            "bullet" -> out.append('\u2022')
                        }
                    }
                    i = control.endIndex
                }

                c == '\\' && i + 1 < n && text[i + 1] == '\'' -> {
                    if (i + 3 < n) {
                        if (pendingSkipChars > 0) {
                            pendingSkipChars -= 1
                        } else if (!current.skip) {
                            val value = text.substring(i + 2, i + 4).toIntOrNull(16)
                            if (value != null) out.append(value.toChar())
                        }
                        i += 4
                    } else {
                        i += 2
                    }
                }

                c == '\\' && i + 1 < n -> {
                    val next = text[i + 1]
                    if (next != '*') {
                        if (!current.skip) {
                            when (next) {
                                '~' -> out.append('\u00A0')
                                '{', '}', '\\' -> out.append(next)
                            }
                        }
                    }
                    i += 2
                }

                c == '\r' || c == '\n' -> i += 1

                else -> {
                    if (pendingSkipChars > 0) {
                        pendingSkipChars -= 1
                    } else if (!current.skip) {
                        out.append(c)
                    }
                    i += 1
                }
            }
        }
        closeParagraph()

        if (blocks.isEmpty()) {
            throw ConversionException("The document is empty or not a readable RTF file.")
        }
        return blocks
    }
}
