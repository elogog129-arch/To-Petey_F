package com.peteyf.topdf.convert

import android.content.Context
import android.net.Uri
import java.io.InputStream
import java.io.OutputStream

data class ConversionSource(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long = -1L
)

abstract class DocumentConverter(protected val context: Context) {
    abstract val displayName: String

    abstract fun canHandle(extensionLower: String, mimeType: String): Boolean

    abstract suspend fun convert(
        sources: List<ConversionSource>,
        options: LayoutOptions,
        warnings: MutableList<String>,
        output: OutputStream
    ): Result<Unit>

    protected fun openSource(source: ConversionSource): InputStream? {
        return context.contentResolver.openInputStream(source.uri)
    }
}
