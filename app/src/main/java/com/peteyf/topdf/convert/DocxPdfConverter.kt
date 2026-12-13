package com.peteyf.topdf.convert

import android.content.Context
import com.peteyf.topdf.parse.DocxParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

class DocxPdfConverter(context: Context) : DocumentConverter(context) {

    override val displayName: String = "Word document (DOCX)"

    override fun canHandle(extensionLower: String, mimeType: String): Boolean {
        return extensionLower == "docx" ||
            mimeType == "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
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
                val blocks = DocxParser.parse(input, warnings)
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
                    "Failed to convert ${source.displayName}: ${e.message ?: e.javaClass.simpleName}",
                    "The file may be corrupted or may not be a real DOCX file."
                )
            )
        }
    }
}
