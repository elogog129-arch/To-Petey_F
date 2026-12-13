package com.peteyf.topdf.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import com.peteyf.topdf.convert.ConversionSource

object FileUtils {

    fun buildConversionSource(context: Context, uri: Uri): ConversionSource {
        var displayName: String? = null
        var size = -1L
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    displayName = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
        val name = displayName ?: uri.lastPathSegment ?: "document"
        val mime = context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(extensionOf(name))
            ?: "application/octet-stream"
        return ConversionSource(uri, name, mime, size)
    }

    fun extensionOf(name: String): String {
        return name.substringAfterLast('.', "").lowercase()
    }

    fun suggestedPdfName(sourceName: String): String {
        val base = sourceName.substringBeforeLast('.', sourceName).ifEmpty { "document" }
        return "$base.pdf"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return ""
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.1f MB", mb)
    }

    fun createPdfInTree(context: Context, treeUri: Uri, fileName: String): Uri? {
        return try {
            val documentId = DocumentsContract.getTreeDocumentId(treeUri)
            val directoryUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
            DocumentsContract.createDocument(context.contentResolver, directoryUri, "application/pdf", fileName)
        } catch (e: Exception) {
            null
        }
    }

    fun openPdf(context: Context, uri: Uri): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    fun sharePdf(context: Context, uri: Uri, name: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, null).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
