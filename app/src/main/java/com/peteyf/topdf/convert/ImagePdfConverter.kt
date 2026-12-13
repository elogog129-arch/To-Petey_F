package com.peteyf.topdf.convert

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.min

/**
 * Converts one or more images into a PDF with one page per image,
 * scaled to fit the page content area and centered.
 */
class ImagePdfConverter(context: Context) : DocumentConverter(context) {

    override val displayName: String = "Images"

    override fun canHandle(extensionLower: String, mimeType: String): Boolean {
        return extensionLower in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heif", "heic") ||
            mimeType.startsWith("image/")
    }

    override suspend fun convert(
        sources: List<ConversionSource>,
        options: LayoutOptions,
        warnings: MutableList<String>,
        output: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) {
            return@withContext Result.failure(ConversionException("No images were selected."))
        }
        try {
            val firstBitmapBounds = decodeBounds(sources.first())
            val effectiveOptions = resolveOrientation(options, firstBitmapBounds)

            val document = PdfDocument()
            try {
                val paint = Paint().apply { isFilterBitmap = true }
                for ((index, source) in sources.withIndex()) {
                    val bitmap = decodeImage(source, warnings)
                        ?: return@withContext Result.failure(
                            ConversionException(
                                "Unsupported or corrupted image: ${source.displayName}",
                                "Supported image formats: JPG, PNG, WEBP, GIF, BMP."
                            )
                        )
                    val rotated = applyExifRotation(source, bitmap)

                    val landscape = rotated.width > rotated.height
                    val pageWidth = if (landscape) effectiveOptions.pageFormat.heightPt.toInt() else effectiveOptions.pageFormat.widthPt.toInt()
                    val pageHeight = if (landscape) effectiveOptions.pageFormat.widthPt.toInt() else effectiveOptions.pageFormat.heightPt.toInt()

                    val page = document.startPage(
                        PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                    )
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    val availableWidth = pageWidth - 2 * effectiveOptions.marginPt
                    val availableHeight = pageHeight - 2 * effectiveOptions.marginPt
                    val scale = min(availableWidth / rotated.width, availableHeight / rotated.height)
                    val drawWidth = rotated.width * scale
                    val drawHeight = rotated.height * scale
                    val left = (pageWidth - drawWidth) / 2f
                    val top = (pageHeight - drawHeight) / 2f
                    canvas.drawBitmap(rotated, null, RectF(left, top, left + drawWidth, top + drawHeight), paint)

                    document.finishPage(page)
                    if (rotated !== bitmap) {
                        rotated.recycle()
                    }
                    bitmap.recycle()
                }
                document.writeTo(output)
            } finally {
                document.close()
            }
            Result.success(Unit)
        } catch (e: ConversionException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(
                ConversionException(
                    "Failed to convert images: ${e.message ?: e.javaClass.simpleName}"
                )
            )
        }
    }

    private fun resolveOrientation(options: LayoutOptions, firstSize: Pair<Int, Int>): LayoutOptions {
        if (options.orientation != OrientationMode.AUTO) return options
        val landscape = firstSize.first > firstSize.second
        return options.copy(
            orientation = if (landscape) OrientationMode.LANDSCAPE else OrientationMode.PORTRAIT
        )
    }

    private fun openStream(source: ConversionSource): InputStream? {
        return context.contentResolver.openInputStream(source.uri)
    }

    private fun decodeBounds(source: ConversionSource): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
        return Pair(options.outWidth, options.outHeight)
    }

    private fun decodeImage(source: ConversionSource, warnings: MutableList<String>): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= 2048 || bounds.outHeight / (sampleSize * 2) >= 2048) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = openStream(source)?.use { BitmapFactory.decodeStream(it, null, decodeOptions) }
        if (bitmap == null) {
            warnings.add("Image ${source.displayName} could not be decoded and was skipped.")
        }
        return bitmap
    }

    private fun applyExifRotation(source: ConversionSource, bitmap: Bitmap): Bitmap {
        val rotation = openStream(source)?.use { stream ->
            try {
                when (ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } catch (e: Exception) {
                0f
            }
        } ?: 0f
        if (rotation == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(rotation) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
