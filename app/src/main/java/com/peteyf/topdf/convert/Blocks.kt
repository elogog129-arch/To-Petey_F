package com.peteyf.topdf.convert

import android.text.Layout

enum class PageFormat(val widthPt: Float, val heightPt: Float, val label: String) {
    A4(595f, 842f, "A4"),
    LETTER(612f, 792f, "Letter"),
    LEGAL(612f, 1008f, "Legal");

    override fun toString(): String = label
}

enum class OrientationMode(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape");

    override fun toString(): String = label
}

data class LayoutOptions(
    val pageFormat: PageFormat = PageFormat.A4,
    val orientation: OrientationMode = OrientationMode.PORTRAIT,
    val marginPt: Float = 56f,
    val baseTextSizePt: Float = 11f,
    val pageNumbers: Boolean = true
) {
    private val resolvedOrientation: OrientationMode
        get() = if (orientation == OrientationMode.AUTO) OrientationMode.PORTRAIT else orientation

    val pageWidthPt: Float
        get() = if (resolvedOrientation == OrientationMode.LANDSCAPE) pageFormat.heightPt else pageFormat.widthPt

    val pageHeightPt: Float
        get() = if (resolvedOrientation == OrientationMode.LANDSCAPE) pageFormat.widthPt else pageFormat.heightPt
}

data class TextStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val sizeScale: Float = 1f,
    val monospace: Boolean = false,
    val color: Int? = null,
    val spaceBeforePt: Float = 0f,
    val spaceAfterPt: Float = 6f,
    val indentPt: Float = 0f,
    val bullet: Boolean = false,
    val alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    val lineSpacingMult: Float = 1.15f
)

sealed class Block {
    data class Paragraph(val text: CharSequence, val style: TextStyle = TextStyle()) : Block()
    data class PageBreak(val count: Int = 1) : Block()
    data class Rule(val thicknessPt: Float = 1f) : Block()
    data class Table(val rows: List<List<String>>, val hasHeaderRow: Boolean = false) : Block()
}
