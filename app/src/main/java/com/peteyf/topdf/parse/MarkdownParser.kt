package com.peteyf.topdf.parse

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import com.peteyf.topdf.convert.Block
import com.peteyf.topdf.convert.ConversionException
import com.peteyf.topdf.convert.TextStyle

object MarkdownParser {

    private const val FLAG_BOLD = 1
    private const val FLAG_ITALIC = 2
    private const val FLAG_CODE = 4
    private const val FLAG_LINK = 8

    private class SpanSpec(val start: Int, val end: Int, val flags: Int)

    fun parse(text: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var index = 0

        while (index < lines.size) {
            val line = lines[index].trimEnd()

            when {
                line.isBlank() -> index += 1

                isFenceStart(line) -> {
                    val code = StringBuilder()
                    index += 1
                    while (index < lines.size && !isFenceStart(lines[index].trimEnd())) {
                        code.append(lines[index]).append('\n')
                        index += 1
                    }
                    index += 1
                    blocks += Block.Paragraph(
                        code.toString().trimEnd('\n'),
                        TextStyle(
                            monospace = true,
                            sizeScale = 0.9f,
                            spaceAfterPt = 10f,
                            color = 0xFF333333.toInt()
                        )
                    )
                }

                isHorizontalRule(line) -> {
                    blocks += Block.Rule()
                    index += 1
                }

                else -> {
                    val heading = headingOf(line)
                    if (heading != null) {
                        blocks += Block.Paragraph(inline(heading.second), headingStyle(heading.first))
                        index += 1
                    } else if (line.startsWith(">")) {
                        val quote = StringBuilder()
                        while (index < lines.size && lines[index].trimEnd().startsWith(">")) {
                            quote.append(lines[index].trimEnd().removePrefix(">").trim()).append(' ')
                            index += 1
                        }
                        blocks += Block.Paragraph(
                            inline(quote.toString().trim()),
                            TextStyle(italic = true, indentPt = 16f, color = 0xFF555555.toInt(), spaceAfterPt = 10f)
                        )
                    } else if (isListItem(line)) {
                        while (index < lines.size && isListItem(lines[index].trimEnd())) {
                            val item = lines[index].trimEnd()
                            val markerLength = listItemMarkerLength(item)
                            val content = item.substring(markerLength).trim()
                            val ordered = item[0].isDigit()
                            blocks += if (ordered) {
                                Block.Paragraph(inline(content), TextStyle(indentPt = 12f, spaceAfterPt = 3f))
                            } else {
                                Block.Paragraph(inline(content), TextStyle(bullet = true, indentPt = 6f, spaceAfterPt = 3f))
                            }
                            index += 1
                        }
                    } else {
                        val paragraph = StringBuilder()
                        while (index < lines.size) {
                            val current = lines[index].trimEnd()
                            if (current.isBlank() || isFenceStart(current) || isHorizontalRule(current) ||
                                headingOf(current) != null || isListItem(current) || current.startsWith(">")
                            ) {
                                break
                            }
                            paragraph.append(current.trim()).append(' ')
                            index += 1
                        }
                        blocks += Block.Paragraph(inline(paragraph.toString().trim()))
                    }
                }
            }
        }
        if (blocks.isEmpty()) {
            throw ConversionException("The document is empty.")
        }
        return blocks
    }

    private fun isFenceStart(line: String): Boolean {
        val trimmed = line.trimStart()
        return trimmed.startsWith("```") || trimmed.startsWith("~~~")
    }

    private fun isHorizontalRule(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.length < 3) return false
        val chars = trimmed.toCharArray()
        val marker = chars[0]
        if (marker !in charArrayOf('-', '*', '_')) return false
        return chars.all { it == marker || it.isWhitespace() } && chars.count { it == marker } >= 3
    }

    private fun headingOf(line: String): Pair<Int, String>? {
        val trimmed = line.trimStart()
        if (!trimmed.startsWith("#")) return null
        var level = 0
        while (level < trimmed.length && trimmed[level] == '#' && level < 6) level += 1
        if (level >= trimmed.length || trimmed[level] != ' ') return null
        return Pair(level, trimmed.substring(level + 1).trim())
    }

    private fun isListItem(line: String): Boolean {
        val trimmed = line.trimStart()
        if (trimmed.length < 2) return false
        if (trimmed[0] in charArrayOf('-', '*', '+') && trimmed[1] == ' ') return true
        val dot = trimmed.indexOf(". ")
        if (dot in 1..4 && trimmed.substring(0, dot).all { it.isDigit() }) return true
        return false
    }

    private fun listItemMarkerLength(line: String): Int {
        val trimmed = line.trimStart()
        val dot = trimmed.indexOf(". ")
        return if (dot in 1..4) dot + 2 else 2
    }

    private fun headingStyle(level: Int): TextStyle {
        val scale = when (level) {
            1 -> 2.0f
            2 -> 1.6f
            3 -> 1.35f
            4 -> 1.2f
            else -> 1.1f
        }
        return TextStyle(
            bold = true,
            sizeScale = scale,
            spaceBeforePt = if (level <= 2) 14f else 10f,
            spaceAfterPt = if (level <= 2) 8f else 6f
        )
    }

    fun inline(text: String): SpannableString {
        val out = StringBuilder()
        val spans = mutableListOf<SpanSpec>()
        parseInline(text, 0, text.length, 0, out, spans)

        val result = SpannableString(out)
        for (spec in spans) {
            if (spec.flags and FLAG_BOLD != 0) {
                result.setSpan(StyleSpan(Typeface.BOLD), spec.start, spec.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (spec.flags and FLAG_ITALIC != 0) {
                result.setSpan(StyleSpan(Typeface.ITALIC), spec.start, spec.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (spec.flags and FLAG_CODE != 0) {
                result.setSpan(TypefaceSpan("monospace"), spec.start, spec.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                result.setSpan(BackgroundColorSpan(0x22999999), spec.start, spec.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (spec.flags and FLAG_LINK != 0) {
                result.setSpan(UnderlineSpan(), spec.start, spec.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return result
    }

    private fun parseInline(
        text: String,
        from: Int,
        to: Int,
        flags: Int,
        out: StringBuilder,
        spans: MutableList<SpanSpec>
    ) {
        var i = from
        while (i < to) {
            val c = text[i]
            when {
                c == '\\' && i + 1 < to -> {
                    out.append(text[i + 1])
                    i += 2
                }

                c == '`' -> {
                    val close = text.indexOf('`', i + 1)
                    if (close != -1 && close < to && close > i + 1) {
                        emit(text, i + 1, close, flags or FLAG_CODE, out, spans)
                        i = close + 1
                    } else {
                        out.append(c)
                        i += 1
                    }
                }

                text.startsWith("**", i) -> {
                    val close = text.indexOf("**", i + 2)
                    if (close != -1 && close + 2 <= to && close > i + 2) {
                        parseInline(text, i + 2, close, flags or FLAG_BOLD, out, spans)
                        i = close + 2
                    } else {
                        out.append(c)
                        i += 1
                    }
                }

                text.startsWith("__", i) -> {
                    val close = text.indexOf("__", i + 2)
                    if (close != -1 && close + 2 <= to && close > i + 2) {
                        parseInline(text, i + 2, close, flags or FLAG_BOLD, out, spans)
                        i = close + 2
                    } else {
                        out.append(c)
                        i += 1
                    }
                }

                c == '*' -> {
                    val close = text.indexOf('*', i + 1)
                    if (close != -1 && close < to && close > i + 1) {
                        parseInline(text, i + 1, close, flags or FLAG_ITALIC, out, spans)
                        i = close + 1
                    } else {
                        out.append(c)
                        i += 1
                    }
                }

                c == '_' -> {
                    val close = text.indexOf('_', i + 1)
                    if (close != -1 && close < to && close > i + 1) {
                        parseInline(text, i + 1, close, flags or FLAG_ITALIC, out, spans)
                        i = close + 1
                    } else {
                        out.append(c)
                        i += 1
                    }
                }

                c == '[' -> {
                    val closeBracket = text.indexOf(']', i)
                    val hasParens = closeBracket != -1 && closeBracket + 1 < to && text[closeBracket + 1] == '('
                    val closeParen = if (hasParens) text.indexOf(')', closeBracket + 2) else -1
                    if (hasParens && closeParen != -1 && closeParen < to) {
                        val before = out.length
                        parseInline(text, i + 1, closeBracket, flags or FLAG_LINK, out, spans)
                        if (out.length == before) {
                            out.append(text, i + 1, closeBracket)
                        }
                        i = closeParen + 1
                    } else {
                        out.append(c)
                        i += 1
                    }
                }

                else -> {
                    out.append(c)
                    i += 1
                }
            }
        }
    }

    private fun emit(
        text: String,
        from: Int,
        to: Int,
        flags: Int,
        out: StringBuilder,
        spans: MutableList<SpanSpec>
    ) {
        if (to <= from) return
        val start = out.length
        out.append(text, from, to)
        spans += SpanSpec(start, out.length, flags)
    }
}
