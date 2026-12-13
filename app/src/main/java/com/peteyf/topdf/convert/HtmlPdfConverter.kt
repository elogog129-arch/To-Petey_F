package com.peteyf.topdf.convert

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import com.peteyf.topdf.util.CharsetDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.OutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.math.ceil

/**
 * Renders HTML with an offscreen WebView and prints it into a paginated PDF.
 * Runs the WebView on the main thread; pagination scales the rendered content
 * into the configured page geometry.
 */
class HtmlPdfConverter(context: Context) : DocumentConverter(context) {

    override val displayName: String = "HTML"

    override fun canHandle(extensionLower: String, mimeType: String): Boolean {
        return extensionLower in setOf("html", "htm", "xhtml") || mimeType == "text/html"
    }

    override suspend fun convert(
        sources: List<ConversionSource>,
        options: LayoutOptions,
        warnings: MutableList<String>,
        output: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val source = sources.first()
        try {
            val bytes = openSource(source)?.use { it.readBytes() }
                ?: return@withContext Result.failure(
                    ConversionException("Could not open the selected file.", "The file may have been moved or deleted.")
                )
            if (bytes.isEmpty()) {
                return@withContext Result.failure(ConversionException("The document is empty."))
            }
            val charset = CharsetDetector.detect(ByteArrayInputStream(bytes))
            val html = String(bytes, charset).trimStart('\uFEFF')
            renderToPdf(html, options, warnings, output)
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

    private suspend fun renderToPdf(
        html: String,
        options: LayoutOptions,
        warnings: MutableList<String>,
        output: OutputStream
    ) = suspendCoroutine<Unit> { continuation ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            var webView: WebView? = null
            try {
                webView = WebView(context)
                webView.settings.javaScriptEnabled = false
                webView.settings.loadWithOverviewMode = false
                webView.settings.useWideViewPort = false
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        mainHandler.postDelayed({
                            try {
                                paginateAndWrite(view, options, warnings, output)
                                view.destroy()
                                continuation.resume(Unit)
                            } catch (t: Throwable) {
                                try {
                                    view.destroy()
                                } catch (_: Throwable) {
                                }
                                continuation.resumeWithException(t)
                            }
                        }, 250L)
                    }
                }
                webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            } catch (t: Throwable) {
                try {
                    webView?.destroy()
                } catch (_: Throwable) {
                }
                continuation.resumeWithException(t)
            }
        }
    }

    private fun paginateAndWrite(
        view: WebView,
        options: LayoutOptions,
        warnings: MutableList<String>,
        output: OutputStream
    ) {
        val density = context.resources.displayMetrics.density
        val margin = options.marginPt
        val pageWidthPt = options.pageWidthPt
        val pageHeightPt = options.pageHeightPt
        val contentWidthPt = pageWidthPt - 2 * margin
        val contentHeightPt = pageHeightPt - 2 * margin

        val webViewWidthPx = (contentWidthPt * density).toInt().coerceAtLeast(1)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(webViewWidthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        view.layout(0, 0, webViewWidthPx, view.measuredHeight.coerceAtLeast(1))

        val contentHeightPx = view.measuredHeight.toFloat()
        val pageContentHeightPx = contentHeightPt * density
        val totalPages = ceil(contentHeightPx / pageContentHeightPx).toInt().coerceIn(1, 10000)
        if (totalPages > 200) {
            warnings.add("Very long document ($totalPages pages); rendering may use a lot of memory.")
        }

        val document = PdfDocument()
        try {
            val scale = 1f / density
            val footerPaint = Paint().apply {
                textSize = 9f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.SANS_SERIF
            }
            for (pageIndex in 0 until totalPages) {
                val page = document.startPage(
                    PdfDocument.PageInfo.Builder(
                        pageWidthPt.toInt().coerceAtLeast(1),
                        pageHeightPt.toInt().coerceAtLeast(1),
                        pageIndex + 1
                    ).create()
                )
                val canvas = page.canvas
                canvas.save()
                canvas.scale(scale, scale)
                canvas.translate(margin * density, margin * density - pageIndex * pageContentHeightPx)
                canvas.clipRect(
                    0f,
                    pageIndex * pageContentHeightPx,
                    webViewWidthPx.toFloat(),
                    (pageIndex + 1) * pageContentHeightPx
                )
                view.draw(canvas)
                canvas.restore()
                if (options.pageNumbers) {
                    canvas.drawText(
                        (pageIndex + 1).toString(),
                        pageWidthPt / 2f,
                        pageHeightPt - margin / 2f + 3f,
                        footerPaint
                    )
                }
                document.finishPage(page)
            }
            document.writeTo(output)
        } finally {
            document.close()
        }
    }
}
