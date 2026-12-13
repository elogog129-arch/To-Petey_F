package com.peteyf.topdf.convert

import android.content.Context
import java.io.OutputStream

class DocPdfConverter(context: Context) : DocumentConverter(context) {

    override val displayName: String = "Legacy Word document (.doc)"

    override fun canHandle(extensionLower: String, mimeType: String): Boolean {
        return extensionLower == "doc" || mimeType == "application/msword"
    }

    override suspend fun convert(
        sources: List<ConversionSource>,
        options: LayoutOptions,
        warnings: MutableList<String>,
        output: OutputStream
    ): Result<Unit> {
        return Result.failure(
            ConversionException(
                "Legacy Word (.doc) files cannot be converted reliably on-device.",
                "Open the file in Word, LibreOffice, or Google Docs and re-save it as .docx, then convert again."
            )
        )
    }
}
