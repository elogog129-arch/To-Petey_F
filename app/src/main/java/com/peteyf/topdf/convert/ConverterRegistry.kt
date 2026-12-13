package com.peteyf.topdf.convert

import android.content.Context

object ConverterRegistry {

    fun converterFor(sources: List<ConversionSource>, context: Context): DocumentConverter? {
        if (sources.isEmpty()) return null
        val primary = sources.first()
        val extension = primary.displayName.substringAfterLast('.', "").lowercase()
        val mime = primary.mimeType.lowercase()
        return allConverters(context).firstOrNull { it.canHandle(extension, mime) }
    }

    private fun allConverters(context: Context): List<DocumentConverter> = listOf(
        MarkdownPdfConverter(context),
        TextPdfConverter(context),
        HtmlPdfConverter(context),
        DocxPdfConverter(context),
        RtfPdfConverter(context),
        ImagePdfConverter(context),
        DocPdfConverter(context)
    )
}
