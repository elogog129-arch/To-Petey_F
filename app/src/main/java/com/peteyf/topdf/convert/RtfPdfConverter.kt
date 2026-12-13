package com.peteyf.topdf.convert

import android.content.Context
import com.peteyf.topdf.parse.RtfParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

class RtfPdfConverter(context: Context) : DocumentConverter(context) {

    override val displayName: String = "Rich Text (RTF)"

    override fun canHandle(extensionLower: String, mimeType: String): Boolean {
        return extensionLower == "rtf" || mimeType == "application/rtf" || mimeType == "text/rtf"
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
                val text = input.readBytes().toString(Charsets.ISO_8859_1)
                val blocks = RtfParser.parse(text)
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
