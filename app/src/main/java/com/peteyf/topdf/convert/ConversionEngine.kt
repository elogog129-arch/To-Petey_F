package com.peteyf.topdf.convert

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

object ConversionEngine {

    suspend fun convert(
        context: Context,
        sources: List<ConversionSource>,
        options: LayoutOptions,
        destinationUri: Uri
    ): ConversionOutcome = withContext(Dispatchers.IO) {
        val warnings = mutableListOf<String>()
        val tempFile = File(context.cacheDir, "conversion-${System.nanoTime()}.pdf")
        try {
            val converter = ConverterRegistry.converterFor(sources, context)
                ?: return@withContext ConversionOutcome.Failure(
                    "Unsupported file format: ${sources.first().displayName}",
                    "Supported formats: TXT, MD, HTML, DOCX, RTF, JPG/PNG/WEBP/GIF/BMP images."
                )

            FileOutputStream(tempFile).use { output ->
                val result = converter.convert(sources, options, warnings, output)
                result.exceptionOrNull()?.let { failure ->
                    return@withContext ConversionOutcome.Failure(
                        failure.message ?: "Conversion failed.",
                        (failure as? ConversionException)?.hint
                    )
                }
            }

            validate(tempFile)
            copyToDestination(context, tempFile, destinationUri)
            ConversionOutcome.Success(destinationUri, warnings.toList(), tempFile.length())
        } catch (e: ConversionException) {
            ConversionOutcome.Failure(e.message ?: "Conversion failed.", e.hint)
        } catch (e: Exception) {
            ConversionOutcome.Failure(
                "Conversion failed: ${e.message ?: e.javaClass.simpleName}"
            )
        } finally {
            tempFile.delete()
        }
    }

    private fun validate(file: File) {
        if (!file.exists() || file.length() == 0L) {
            throw ConversionException(
                "The converted PDF file is empty.",
                "The source document may be empty or unreadable."
            )
        }
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(5)
            if (raf.read(header) < 5 || !String(header, Charsets.US_ASCII).startsWith("%PDF-")) {
                throw ConversionException("The generated PDF file is not valid.")
            }
        }
    }

    private fun copyToDestination(context: Context, tempFile: File, destinationUri: Uri) {
        val out = context.contentResolver.openOutputStream(destinationUri, "wt")
            ?: throw ConversionException("Could not open the destination file for writing.")
        out.use { output ->
            tempFile.inputStream().use { input ->
                input.copyTo(output)
            }
            output.flush()
        }
    }
}
