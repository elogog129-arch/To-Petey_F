package com.peteyf.topdf.convert

import android.content.Context
import com.peteyf.topdf.util.CharsetDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.OutputStream

class TextPdfConverter(context: Context) : DocumentConverter(context) {

    override val displayName: String = "Plain text"

    override fun canHandle(extensionLower: String, mimeType: String): Boolean {
        if (extensionLower in setOf("md", "markdown", "html", "htm", "rtf", "docx", "doc")) return false
        return extensionLower in setOf("txt", "text", "log", "csv", "tsv") ||
            mimeType.startsWith("text/")
    }

    override suspend fun convert(
        sources: List<ConversionSource>,
        options: LayoutOptions,
        warnings: MutableList<String>,
        output: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val source = sources.first()
        try {
            val stream = openSource(source)
                ?: return@withContext Result.failure(
                    ConversionException("Could not open the selected file.", "The file may have been moved or deleted.")
                )
            stream.use { input ->
                val buffered = BufferedInputStream(input)
                val charset = CharsetDetector.detect(buffered)
                val blocks = mutableListOf<Block>()
                buffered.reader(charset).forEachLine { line ->
                    val cleaned = line.replace("\t", "    ").trimEnd().trimStart('\uFEFF')
                    if (cleaned.isEmpty()) {
                        blocks += Block.Paragraph("", TextStyle(spaceAfterPt = 6f))
                    } else {
                        blocks += Block.Paragraph(cleaned, TextStyle(spaceAfterPt = 2f))
                    }
                }
                if (blocks.isEmpty()) {
                    return@withContext Result.failure(ConversionException("The document is empty."))
                }
                PdfComposer(options, warnings).compose(blocks, output)
            }
            Result.success(Unit)
        } catch (e: ConversionException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(
                ConversionException(
                    "Failed to convert ${source.displayName}: ${e.message ?: e.javaClass.simpleName}"
                )
            )
        }
    }
}
