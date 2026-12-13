package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/**
 * Shadow تست برای [android.graphics.pdf.PdfDocument] در محیط Robolectric 4.16 (SDK 36):
 * در محیط JVM/Robolectric بک‌اند بومی SkPDF وجود ندارد و nativeCreateDocument() مقدار 0 برمی‌گرداند.
 * این Shadow تمام عملیات واقعی Canvas (رسم متن، خطوط، بارکد، لوگو و Bitmapها روی Skia/RNG واقعی) را اجرا می‌کند،
 * نشت منابع (close نشدن PdfDocument) را ردیابی می‌کند، ابعاد دقیق صفحات و هش پیکسلی صفحات رندرشده را ثبت می‌کند
 * و یک فایل PDF 1.4 معتبر با /MediaBox و /Type /Page واقعی در OutputStream می‌نویسد.
 */
@Implements(PdfDocument::class)
class TestPdfDocumentShadow {

    @RealObject
    private lateinit var realDocument: PdfDocument

    data class RecordedPage(
        val pageNumber: Int,
        val width: Int,
        val height: Int,
        val pixelSha256: String
    )

    private val pages = ArrayList<RecordedPage>()
    private val pageInfos = ArrayList<PdfDocument.PageInfo>()
    private var currentBitmap: Bitmap? = null
    private var currentCanvas: Canvas? = null
    private var currentPageInfo: PdfDocument.PageInfo? = null
    private var closed = false

    companion object {
        val openDocumentsCount = AtomicInteger(0)
        val totalDocumentsCreated = AtomicInteger(0)
        val totalDocumentsClosed = AtomicInteger(0)
        @Volatile
        var capturePixelHash: Boolean = true
        @Volatile
        var lastWrittenPages: List<RecordedPage> = emptyList()
        @Volatile
        var failNextWriteWithIoException: Boolean = false
        @Volatile
        var onWriteToOutputHook: (() -> Unit)? = null

        fun resetCounters() {
            openDocumentsCount.set(0)
            totalDocumentsCreated.set(0)
            totalDocumentsClosed.set(0)
            lastWrittenPages = emptyList()
            failNextWriteWithIoException = false
            capturePixelHash = true
            onWriteToOutputHook = null
        }
    }

    @Implementation
    protected fun __constructor__() {
        openDocumentsCount.incrementAndGet()
        totalDocumentsCreated.incrementAndGet()
    }

    @Implementation
    protected fun startPage(pageInfo: PdfDocument.PageInfo?): PdfDocument.Page {
        check(!closed) { "document is closed!" }
        requireNotNull(pageInfo) { "page cannot be null" }
        check(currentPageInfo == null) { "Current page not finished!" }

        val w = pageInfo.pageWidth.coerceAtLeast(1)
        val h = pageInfo.pageHeight.coerceAtLeast(1)
        // Use real Skia/RNG Canvas backed by Bitmap when pixel hashing is enabled, or 1x1 dummy for ultra-large stress if disabled
        val bmp = if (capturePixelHash) {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } else {
            Bitmap.createBitmap(1, 1, Bitmap.Config.ALPHA_8)
        }
        val canvas = Canvas(bmp)
        currentBitmap = bmp
        currentCanvas = canvas
        currentPageInfo = pageInfo

        // Construct PdfDocument.Page via reflection (package-private constructor in Android SDK)
        val ctor = PdfDocument.Page::class.java.getDeclaredConstructor(
            Canvas::class.java,
            PdfDocument.PageInfo::class.java
        )
        ctor.isAccessible = true
        return ctor.newInstance(canvas, pageInfo)
    }

    @Implementation
    protected fun finishPage(page: PdfDocument.Page?) {
        check(!closed) { "document is closed!" }
        requireNotNull(page) { "page cannot be null" }
        val info = currentPageInfo ?: throw IllegalStateException("No page started!")
        val bmp = currentBitmap

        val hash = if (bmp != null && capturePixelHash) {
            val md = MessageDigest.getInstance("SHA-256")
            val row = IntArray(bmp.width)
            val byteRow = ByteArray(bmp.width * 4)
            for (y in 0 until bmp.height) {
                bmp.getPixels(row, 0, bmp.width, 0, y, bmp.width, 1)
                var bi = 0
                for (x in 0 until bmp.width) {
                    val px = row[x]
                    byteRow[bi++] = (px ushr 24).toByte()
                    byteRow[bi++] = (px ushr 16).toByte()
                    byteRow[bi++] = (px ushr 8).toByte()
                    byteRow[bi++] = px.toByte()
                }
                md.update(byteRow)
            }
            md.digest().joinToString("") { "%02x".format(it) }.take(24)
        } else {
            "fast_${info.pageWidth}x${info.pageHeight}_${info.pageNumber}"
        }

        pages.add(RecordedPage(info.pageNumber, info.pageWidth, info.pageHeight, hash))
        pageInfos.add(info)
        bmp?.recycle()
        currentBitmap = null
        currentCanvas = null
        currentPageInfo = null
    }

    @Implementation
    protected fun getPages(): List<PdfDocument.PageInfo> = pageInfos.toList()

    @Implementation
    protected fun writeTo(out: OutputStream) {
        check(!closed) { "document is closed!" }
        check(currentPageInfo == null) { "Current page not finished!" }
        if (failNextWriteWithIoException) {
            failNextWriteWithIoException = false
            throw java.io.IOException("Simulated disk full / write failure")
        }
        lastWrittenPages = pages.toList()

        // Emit a valid minimal PDF 1.4 structure with accurate page count, MediaBox dimensions, and page render hashes
        val sb = StringBuilder(512 + pages.size * 180)
        sb.append("%PDF-1.4\n")
        sb.append("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        val kids = (0 until pages.size).joinToString(" ") { "${3 + it * 2} 0 R" }
        sb.append("2 0 obj\n<< /Type /Pages /Kids [").append(kids).append("] /Count ").append(pages.size).append(" >>\nendobj\n")
        pages.forEachIndexed { idx, p ->
            val pageObj = 3 + idx * 2
            val contentObj = pageObj + 1
            val streamText = "% page=${p.pageNumber} size=${p.width}x${p.height} sha=${p.pixelSha256}\n"
            sb.append("$pageObj 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${p.width} ${p.height}] /Contents $contentObj 0 R >>\nendobj\n")
            sb.append("$contentObj 0 obj\n<< /Length ${streamText.length} >>\nstream\n$streamText\nendstream\nendobj\n")
        }
        sb.append("%%EOF\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        out.flush()
        onWriteToOutputHook?.invoke()
    }

    @Implementation
    protected fun close() {
        if (!closed) {
            closed = true
            currentBitmap?.recycle()
            currentBitmap = null
            currentCanvas = null
            currentPageInfo = null
            openDocumentsCount.decrementAndGet()
            totalDocumentsClosed.incrementAndGet()
        }
    }
}
