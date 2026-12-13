package com.peteyf.topdf.convert

import android.content.Context
import com.peteyf.topdf.parse.MarkdownParser
import com.peteyf.topdf.util.CharsetDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.OutputStream

class MarkdownPdfConverter(context: Context) : DocumentConverter(context) {

    override val displayName: String = "Markdown"

    override fun canHandle(extensionLower: String, mimeType: String): Boolean {
        return extensionLower in setOf("md", "markdown", "mdown", "mkdn")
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
                val text = buffered.readBytes().toString(charset).trimStart('\uFEFF')
                val blocks = MarkdownParser.parse(text)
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
