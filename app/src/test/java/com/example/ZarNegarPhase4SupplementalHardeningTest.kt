package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.CancellationSignal
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentInfo
import android.print.RecordingLayoutResultCallback
import android.print.RecordingWriteResultCallback
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.db.SalesInvoiceEntity
import com.example.data.util.AtomicExportFileWriter
import com.example.data.util.DocumentExportController
import com.example.data.util.PdfPageSubsetter
import com.example.data.util.PrintUtil
import com.example.data.util.ProductImageStorage
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PdfPrintDocumentAdapter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.SyncFailedException
import java.security.MessageDigest
import java.util.ArrayDeque
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

/**
 * تست‌های سخت‌سازی تکمیلی مرحله چهارم زرنگار:
 * ۱) شمارش واقعی صفحات و زیرمجموعه‌سازی بدون اتلاف (Lossless Vector Subsetting) برای PageRangeهای پیوسته و غیرپیوسته در PdfPrintDocumentAdapter
 * ۲) قرارداد کامل CancellationSignal، تغییر تنظیمات onLayout، لغو پیش از شروع و حفظ Single-Flight تا پایان پاک‌سازی I/O
 * ۳) محافظت از Bitmap/PdfDocument در بسته شدن صفحه چاپ حین onWrite (عدم recycle پیش از اتمام drawBitmap) و خطای نوشتن/بستن
 * ۴) نوشتن کاملاً اتمی (بدون حذف پیش‌دستانه یا copy fallback) و محافظت از فایل `.tmp` فعال در cleanupOrphanTempFiles
 * ۵) حذف Race Condition هم‌زمان میان ساخت Thumbnail و deleteImagesIfUnreferenced / sweepUnreferencedImages
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [TestPdfDocumentShadow::class])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase4SupplementalHardeningTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        TestPdfDocumentShadow.resetCounters()
        ProductImageStorage.resetImageMetricsForTest()
        AtomicExportFileWriter.moveOverrideForTest = null
        AtomicExportFileWriter.syncOverrideForTest = null
        PdfPageSubsetter.parseInvocationCountForTest.set(0)
        cleanAllDirs()
    }

    @After
    fun tearDown() {
        AtomicExportFileWriter.moveOverrideForTest = null
        AtomicExportFileWriter.syncOverrideForTest = null
        PdfPageSubsetter.parseInvocationCountForTest.set(0)
        TestPdfDocumentShadow.resetCounters()
        ProductImageStorage.resetImageMetricsForTest()
        cleanAllDirs()
    }

    private fun cleanAllDirs() {
        listOf("pdf_reports", "excel_reports", "reports", "pdf", "images", "hardening_test").forEach {
            File(app.cacheDir, it).deleteRecursively()
        }
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getThumbsDir(app).deleteRecursively()
    }

    private fun awaitMainLooperUntil(timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            if (System.currentTimeMillis() >= deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                assertTrue("Timed out after ${timeoutMs}ms waiting for condition", condition())
                return
            }
            Thread.sleep(5)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun countTmpFiles(dir: File): Int {
        if (!dir.exists()) return 0
        return dir.walkTopDown().count { it.isFile && it.name.endsWith(".tmp") }
    }

    /**
     * ساخت یک فایل PDF پنج‌صفحه‌ای با ساختار کامل برداری (شامل فونت /Font، استریم محتوای مجزا با /Length غیرمستقیم،
     * ارث‌بری /MediaBox از گره /Pages، جدول xref و trailer) بدون اتکا به Shadow.
     */
    private fun buildRichVector5PagePdf(dest: File): File {
        dest.parentFile?.mkdirs()
        val body = StringBuilder()
        val offsets = LinkedHashMap<Int, Int>()
        fun appendObj(id: Int, content: String) {
            offsets[id] = body.length
            body.append("$id 0 obj\n$content\nendobj\n")
        }

        body.append("%PDF-1.4\n")
        // 1: Catalog (with /Outlines to verify outlines don't pull dropped pages)
        appendObj(1, "<< /Type /Catalog /Pages 2 0 R /Outlines 99 0 R >>")
        // 2: Pages root with inheritable /MediaBox and /Resources
        appendObj(2, "<< /Type /Pages /Kids [10 0 R 11 0 R 12 0 R 13 0 R 14 0 R] /Count 5 /MediaBox [0 0 354 499] /Resources << /Font << /F1 3 0 R >> >> >>")
        // 3: Font resource
        appendObj(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
        // 99: Unused outline referencing page 2
        appendObj(99, "<< /Type /Outlines /Count 1 /First 100 0 R >>")
        appendObj(100, "<< /Title (Page2) /Dest [11 0 R /Fit] >>")

        // 5 pages (10..14), contents (20..24), indirect stream lengths (30..34)
        for (idx in 0 until 5) {
            val pageId = 10 + idx
            val contentId = 20 + idx
            val lenId = 30 + idx
            val vectorPayload = "q 1 0 0 1 10 10 cm 0 0 200 20 re S BT /F1 12 Tf 20 400 Td (VECTOR_PAGE_${idx + 1}_UNIQUE) Tj ET Q\n"
            appendObj(pageId, "<< /Type /Page /Parent 2 0 R /Contents $contentId 0 R >>")
            appendObj(lenId, "${vectorPayload.length}")
            appendObj(contentId, "<< /Length $lenId 0 R >>\nstream\n$vectorPayload\nendstream")
        }

        val xrefOffset = body.length
        val maxId = offsets.keys.max()
        body.append("xref\n0 ${maxId + 1}\n")
        body.append("0000000000 65535 f \n")
        for (id in 1..maxId) {
            val off = offsets[id]
            if (off != null) {
                body.append(String.format("%010d 00000 n \n", off))
            } else {
                body.append("0000000000 65535 f \n")
            }
        }
        body.append("trailer\n<< /Size ${maxId + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        dest.writeBytes(body.toString().toByteArray(Charsets.ISO_8859_1))
        return dest
    }

    private fun buildSampleSalesInvoice(id: Long, itemCount: Int): SalesInvoiceEntity {
        val items = (1..itemCount).map { idx ->
            InvoiceGoldItem(
                id = "IT-$idx",
                title = "النگو طلا ۱۸ عیار کد $idx",
                goldType = GoldType.GOLD_18K,
                carat = 750,
                grossWeight = 3.5,
                netWeight = 3.5,
                pricePerGram = 6_500_000L,
                wagePercent = 12.0,
                profitPercent = 7.0,
                taxPercent = 9.0,
                wageAmount = 2_730_000L,
                profitAmount = 1_783_000L,
                taxAmount = 406_000L,
                finalPrice = 27_669_000L,
                barcode = "BC-$idx",
                count = 1
            )
        }
        return SalesInvoiceEntity(
            id = id,
            invoiceNumber = "INV-HARD-$id",
            customerName = "مشتری سخت‌سازی $id",
            customerPhone = "09123456789",
            dateShamsi = "1404/03/01",
            timestamp = 1_748_000_000_000L + id,
            goldType = "طلای ۱۸ عیار",
            itemTitle = items.first().title,
            carat = 750,
            grossWeight = items.sumOf { it.grossWeight },
            netGoldWeight = items.sumOf { it.netWeight },
            pricePerGram = 6_500_000L,
            wagePercent = 12.0,
            profitPercent = 7.0,
            taxPercent = 9.0,
            wageAmount = items.sumOf { it.wageAmount },
            profitAmount = items.sumOf { it.profitAmount },
            taxAmount = items.sumOf { it.taxAmount },
            finalPrice = items.sumOf { it.finalPrice },
            paidAmount = items.sumOf { it.finalPrice },
            remainingAmount = 0L,
            isSettled = true,
            itemsJson = InvoiceGoldItem.listToJson(items),
            invoiceType = "SELL"
        )
    }

    @Test
    fun t01_pdfPrintAdapter_pageCountDiscovery_partialAndNonContiguousRanges_andCancellation() {
        val workDir = File(app.cacheDir, "hardening_test").apply { mkdirs() }
        val vectorPdf = buildRichVector5PagePdf(File(workDir, "rich_5pages.pdf"))
        assertEquals(5, PdfPageSubsetter.countPages(vectorPdf))

        // 1. Unknown pageCount in PdfPrintDocumentAdapter discovers real count (5) asynchronously in onLayout
        val adapter = PdfPrintDocumentAdapter(pdfFile = vectorPdf, documentName = "چاپ_برداری")
        val layoutCb = RecordingLayoutResultCallback()
        val b6Attrs = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_B6).build()
        adapter.onLayout(null, b6Attrs, CancellationSignal(), layoutCb, null)
        awaitMainLooperUntil { layoutCb.finishedCount.get() + layoutCb.cancelledCount.get() + layoutCb.failedCount.get() >= 1 }
        assertEquals(1, layoutCb.finishedCount.get())
        assertEquals("تعداد صفحات واقعی در PrintDocumentInfo باید ۵ گزارش شود", 5, layoutCb.lastInfo?.pageCount)
        assertTrue(layoutCb.callbackOnMainThread.all { it })

        // 2. Non-contiguous PageRange selection [0..0, 2..2, 4..4] -> lossless vector subset with 3 pages
        val outNonContig = File(workDir, "subset_non_contig.pdf")
        val pfdNonContig = ParcelFileDescriptor.open(
            outNonContig,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
        )
        val writeCbNonContig = RecordingWriteResultCallback()
        adapter.onWrite(
            arrayOf(PageRange(0, 0), PageRange(2, 2), PageRange(4, 4)),
            pfdNonContig,
            CancellationSignal(),
            writeCbNonContig
        )
        awaitMainLooperUntil { writeCbNonContig.totalCallbacks >= 1 }
        pfdNonContig.close()

        assertEquals(1, writeCbNonContig.finishedCount.get())
        assertEquals(1, writeCbNonContig.totalCallbacks)
        assertTrue(writeCbNonContig.callbackOnMainThread.all { it })
        assertArrayEquals(
            arrayOf(PageRange(0, 0), PageRange(2, 2), PageRange(4, 4)),
            writeCbNonContig.lastPages
        )
        assertEquals("خروجی زیرمجموعه باید دقیقاً ۳ صفحه داشته باشد", 3, PdfPageSubsetter.countPages(outNonContig))
        val nonContigRaw = String(outNonContig.readBytes(), Charsets.ISO_8859_1)
        assertTrue(nonContigRaw.contains("VECTOR_PAGE_1_UNIQUE"))
        assertFalse(nonContigRaw.contains("VECTOR_PAGE_2_UNIQUE"))
        assertTrue(nonContigRaw.contains("VECTOR_PAGE_3_UNIQUE"))
        assertFalse(nonContigRaw.contains("VECTOR_PAGE_4_UNIQUE"))
        assertTrue(nonContigRaw.contains("VECTOR_PAGE_5_UNIQUE"))
        assertTrue("ابعاد ارث‌بری‌شده /MediaBox باید حفظ شود", nonContigRaw.contains("/MediaBox [0 0 354 499]"))
        assertTrue("فونت برداری /Helvetica باید حفظ شود", nonContigRaw.contains("/BaseFont /Helvetica"))
        assertFalse("نباید PDF به تصویر Raster تبدیل شود", nonContigRaw.contains("/Subtype /Image"))

        // 3. Contiguous partial PageRange [1..2] on multi-page invoice PDF produced by PdfExportHelper
        val multiPageInvoice = buildSampleSalesInvoice(901L, 65)
        val invoicePdf = PdfExportHelper.buildSalesInvoicePdfFile(app, multiPageInvoice)
        assertNotNull(invoicePdf)
        val totalInvoicePages = PdfPageSubsetter.countPages(invoicePdf!!)
        assertTrue("فاکتور ۶۵ قلمی باید حداقل ۳ صفحه باشد ($totalInvoicePages)", totalInvoicePages >= 3)

        val invAdapter = PdfPrintDocumentAdapter(pdfFile = invoicePdf, documentName = "فاکتور_چندصفحه")
        val invLayoutCb = RecordingLayoutResultCallback()
        invAdapter.onLayout(null, b6Attrs, CancellationSignal(), invLayoutCb, null)
        awaitMainLooperUntil { invLayoutCb.finishedCount.get() >= 1 }
        assertEquals(totalInvoicePages, invLayoutCb.lastInfo?.pageCount)

        val outContig = File(workDir, "invoice_subset_1_2.pdf")
        val pfdContig = ParcelFileDescriptor.open(
            outContig,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
        )
        val writeCbContig = RecordingWriteResultCallback()
        invAdapter.onWrite(arrayOf(PageRange(1, 2)), pfdContig, CancellationSignal(), writeCbContig)
        awaitMainLooperUntil { writeCbContig.totalCallbacks >= 1 }
        pfdContig.close()

        assertEquals(1, writeCbContig.finishedCount.get())
        assertEquals(1, writeCbContig.totalCallbacks)
        assertArrayEquals(arrayOf(PageRange(1, 2)), writeCbContig.lastPages)
        assertEquals(2, PdfPageSubsetter.countPages(outContig))

        // 4. Cancelled CancellationSignal even on cached-count fast path + subsequent layout with new attributes
        val layoutSig1 = CancellationSignal()
        layoutSig1.cancel()
        val rapidLayoutCb1 = RecordingLayoutResultCallback()
        val rapidLayoutCb2 = RecordingLayoutResultCallback()
        adapter.onLayout(b6Attrs, b6Attrs, layoutSig1, rapidLayoutCb1, null)
        val a4Attrs = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
        adapter.onLayout(b6Attrs, a4Attrs, CancellationSignal(), rapidLayoutCb2, null)
        awaitMainLooperUntil {
            (rapidLayoutCb1.finishedCount.get() + rapidLayoutCb1.cancelledCount.get() >= 1) &&
                (rapidLayoutCb2.finishedCount.get() >= 1)
        }
        assertEquals(1, rapidLayoutCb1.cancelledCount.get())
        assertEquals(1, rapidLayoutCb2.finishedCount.get())
        assertEquals(5, rapidLayoutCb2.lastInfo?.pageCount)

        val writeSignal = CancellationSignal()
        writeSignal.cancel()
        val outCancelled = File(workDir, "write_cancelled.pdf")
        val pfdCancel = ParcelFileDescriptor.open(
            outCancelled,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
        )
        val writeCancelCb = RecordingWriteResultCallback()
        adapter.onWrite(arrayOf(PageRange.ALL_PAGES), pfdCancel, writeSignal, writeCancelCb)
        awaitMainLooperUntil { writeCancelCb.totalCallbacks >= 1 }
        pfdCancel.close()
        assertEquals(1, writeCancelCb.cancelledCount.get())
        assertEquals(1, writeCancelCb.totalCallbacks)

        adapter.onFinish()
        invAdapter.onFinish()
    }

    @Test
    fun t02_documentExportController_singleFlightDuringCleanup_preStartCancel_and_uniqueFilenames() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val controller = DocumentExportController(scope = scope)

            // 1. Pre-start cancellation before MainLooper executes the coroutine body
            val preStartController = DocumentExportController(
                scope = scope,
                mainDispatcher = Dispatchers.Main
            )
            val preStartProducerRan = AtomicBoolean(false)
            val preStartCancelFired = AtomicBoolean(false)
            val preStartCancelCount = AtomicInteger(0)
            assertTrue(
                preStartController.launchFileExport(
                    key = "pre_start_job",
                    producer = {
                        preStartProducerRan.set(true)
                        null
                    },
                    onReady = {},
                    onCancel = {
                        preStartCancelCount.incrementAndGet()
                        preStartCancelFired.set(true)
                    }
                )
            )
            // Cancel immediately before idling MainLooper so the coroutine never enters its body
            preStartController.cancelActive(notifyCancel = true)
            awaitMainLooperUntil { preStartCancelFired.get() && !preStartController.isExporting && !preStartController.isCancelling }
            assertFalse("در لغو پیش از شروع، producer نباید اجرا شود", preStartProducerRan.get())
            assertEquals("onCancel باید دقیقاً ۱ بار فراخوانی شود", 1, preStartCancelCount.get())
            assertFalse(preStartController.isRunning())

            // 2. Mid-flight cancel keeps Single-Flight active until background producer + IO cleanup finish
            val started = CountDownLatch(1)
            val releaseWorker = CountDownLatch(1)
            val undeliveredFile = File(File(app.cacheDir, "pdf_reports"), "cleanup_hold_test.pdf")
            val onCancelDelivered = AtomicBoolean(false)

            assertTrue(
                controller.launchFileExport(
                    key = "cleanup_hold",
                    producer = { isCancelled ->
                        started.countDown()
                        releaseWorker.await(3, TimeUnit.SECONDS)
                        assertTrue(isCancelled())
                        undeliveredFile.parentFile?.mkdirs()
                        undeliveredFile.writeText("temp output to be cleaned")
                        undeliveredFile
                    },
                    onReady = {},
                    onCancel = { onCancelDelivered.set(true) }
                )
            )
            assertTrue(started.await(3, TimeUnit.SECONDS))
            controller.cancelActive(notifyCancel = true)
            // While worker is still running cleanup, isCancelling & isRunning remain true and duplicate launches are rejected!
            assertTrue("در حین پاک‌سازی پس از لغو، isCancelling باید true باشد", controller.isCancelling)
            assertTrue("در حین پاک‌سازی پس از لغو، مالکیت Single-Flight نباید آزاد شود", controller.isRunning())
            val rejectedOverlap = controller.launchFileExport(
                key = "overlap_attempt",
                producer = { null },
                onReady = {}
            )
            assertFalse("پیش از پایان پاک‌سازی لغو، شروع عملیات جدید باید رد شود", rejectedOverlap)

            releaseWorker.countDown()
            awaitMainLooperUntil { onCancelDelivered.get() && !controller.isExporting && !controller.isCancelling }
            assertFalse("فایل عملیات لغوشده باید روی IO حذف شده باشد", undeliveredFile.exists())
            assertFalse(controller.isRunning())

            // 3. Immediate restart produces unique non-colliding filenames for identical invoice
            val inv = buildSampleSalesInvoice(902L, 3)
            var fileA: File? = null
            var fileB: File? = null
            assertTrue(
                controller.launchFileExport(
                    key = "restart_a",
                    producer = { isC -> PdfExportHelper.buildSalesInvoicePdfFile(app, inv, isC) },
                    onReady = { fileA = it }
                )
            )
            awaitMainLooperUntil { fileA != null && !controller.isExporting }
            assertTrue(
                controller.launchFileExport(
                    key = "restart_b",
                    producer = { isC -> PdfExportHelper.buildSalesInvoicePdfFile(app, inv, isC) },
                    onReady = { fileB = it }
                )
            )
            awaitMainLooperUntil { fileB != null && !controller.isExporting }
            assertNotNull(fileA); assertNotNull(fileB)
            assertNotEquals("نام فایل دو خروجی پیاپی نباید هم‌نام و جایگزین‌شونده باشد", fileA!!.name, fileB!!.name)
            assertTrue(fileA!!.exists() && fileB!!.exists())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun t03_printUtil_screenCloseDuringOnWrite_defersRecycle_and_writeFailureStillClosesAndNotifies() {
        val workDir = File(app.cacheDir, "hardening_test").apply { mkdirs() }
        val ownedBmp = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        Canvas(ownedBmp).drawColor(Color.WHITE)

        val enteredDraw = CountDownLatch(1)
        val allowDrawContinue = CountDownLatch(1)
        val finishInvoked = AtomicInteger(0)

        val adapter = PrintUtil.createStreamingLabelPrintAdapter(
            jobName = "چاپ_تست_چرخه_حیات",
            pageCount = 2,
            bitmapProvider = { idx ->
                if (idx == 0) {
                    enteredDraw.countDown()
                    allowDrawContinue.await(3, TimeUnit.SECONDS)
                }
                ownedBmp to false
            },
            onAdapterFinished = {
                finishInvoked.incrementAndGet()
                if (!ownedBmp.isRecycled) ownedBmp.recycle()
            }
        )

        val layoutCb = RecordingLayoutResultCallback()
        adapter.onLayout(
            null,
            PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape()).build(),
            CancellationSignal(),
            layoutCb,
            null
        )
        assertTrue(layoutCb.await())

        val outFile = File(workDir, "label_close_mid_write.pdf")
        val pfd = ParcelFileDescriptor.open(
            outFile,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
        )
        val writeCb = RecordingWriteResultCallback()
        adapter.onWrite(arrayOf(PageRange.ALL_PAGES), pfd, CancellationSignal(), writeCb)

        // Wait until onWrite is actively inside bitmapProvider/drawing, then simulate screen closing (onFinish)
        assertTrue(enteredDraw.await(3, TimeUnit.SECONDS))
        adapter.onFinish()

        assertFalse("ownedCopy نباید پیش از پایان کامل onWrite در onFinish آزاد (recycle) شود", ownedBmp.isRecycled)
        assertEquals("onAdapterFinished نباید حین اجرای onWrite صدا زده شود", 0, finishInvoked.get())

        allowDrawContinue.countDown()
        awaitMainLooperUntil { writeCb.totalCallbacks >= 1 && finishInvoked.get() == 1 }
        pfd.close()

        assertEquals(1, writeCb.cancelledCount.get())
        assertEquals(1, writeCb.totalCallbacks)
        assertTrue(writeCb.callbackOnMainThread.all { it })
        assertTrue("پس از اتمام onWrite، ownedCopy باید آزاد شود", ownedBmp.isRecycled)
        assertEquals(0, TestPdfDocumentShadow.openDocumentsCount.get())

        // Write failure on streaming adapter still closes PdfDocument and delivers single Main callback
        TestPdfDocumentShadow.failNextWriteWithIoException = true
        val tmpBmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        try {
            val failAdapter = PrintUtil.createStreamingLabelPrintAdapter(
                jobName = "چاپ_خطای_نوشتن",
                pageCount = 1,
                bitmapProvider = { tmpBmp to false }
            )
            val outFail = File(workDir, "label_fail.pdf")
            val pfdFail = ParcelFileDescriptor.open(
                outFail,
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
            )
            val failCb = RecordingWriteResultCallback()
            failAdapter.onWrite(arrayOf(PageRange.ALL_PAGES), pfdFail, CancellationSignal(), failCb)
            awaitMainLooperUntil { failCb.totalCallbacks >= 1 }
            pfdFail.close()
            failAdapter.onFinish()

            assertEquals(1, failCb.failedCount.get())
            assertEquals(1, failCb.totalCallbacks)
            assertTrue(failCb.callbackOnMainThread.all { it })
            assertEquals(0, TestPdfDocumentShadow.openDocumentsCount.get())
        } finally {
            if (!tmpBmp.isRecycled) tmpBmp.recycle()
        }
    }

    @Test
    fun t04_atomicExportFileWriter_preservesExistingOnFailureOrCancel_and_sparesActiveTemp() {
        val reportsDir = File(app.cacheDir, "pdf_reports").apply { mkdirs() }
        val existingFinal = File(reportsDir, "important_report.pdf")
        val originalText = "VALID_PREVIOUS_REPORT_CONTENT"
        existingFinal.writeText(originalText)

        // 1. Writer exception leaves existing finalFile intact and cleans .tmp
        val resErr = runCatching {
            AtomicExportFileWriter.writeAtomically(existingFinal) { tmp ->
                tmp.writeText("CORRUPT_HALF_WRITE")
                throw IllegalStateException("simulated mid-write failure")
            }
        }
        assertTrue(resErr.isFailure)
        assertEquals(originalText, existingFinal.readText())
        assertEquals(0, countTmpFiles(reportsDir))

        // 2. Cancellation before move leaves existing finalFile intact and cleans .tmp
        var cancelFlag = false
        val resCancel = AtomicExportFileWriter.writeAtomically(
            finalFile = existingFinal,
            isCancelled = { cancelFlag }
        ) { tmp ->
            tmp.writeText("CANCELLED_TEMP_CONTENT")
            cancelFlag = true
        }
        assertNull(resCancel)
        assertEquals(originalText, existingFinal.readText())
        assertEquals(0, countTmpFiles(reportsDir))

        // 3. Atomic move failure leaves existing finalFile untouched (no pre-delete, no copy fallback!)
        AtomicExportFileWriter.moveOverrideForTest = { _, _ -> false }
        val resMoveFail = AtomicExportFileWriter.writeAtomically(existingFinal) { tmp ->
            tmp.writeText("NEW_DATA_MOVE_FAIL")
        }
        AtomicExportFileWriter.moveOverrideForTest = null
        assertNull(resMoveFail)
        assertEquals("در شکست انتقال اتمی، فایل قبلی باید دست‌نخورده بماند", originalText, existingFinal.readText())
        assertEquals(0, countTmpFiles(reportsDir))

        // 4. cleanupOrphanTempFiles deletes abandoned .tmp while sparing active .tmp in activeTempPaths
        val abandonedTmp = File(reportsDir, "abandoned_old.pdf.123.tmp").apply {
            writeText("orphan")
            setLastModified(System.currentTimeMillis() - 120_000L)
        }
        val activeTarget = File(reportsDir, "concurrent_active.pdf")
        var activeTmpFile: File? = null
        val ok = AtomicExportFileWriter.writeAtomically(activeTarget) { tmp ->
            activeTmpFile = tmp
            tmp.writeText("ACTIVE_IN_FLIGHT_DATA")
            val deletedCount = AtomicExportFileWriter.cleanupOrphanTempFiles(app, maxAgeMs = 0L)
            assertEquals("فقط فایل .tmp یتیم باید حذف شود، نه فایل .tmp فعال", 1, deletedCount)
            assertFalse(abandonedTmp.exists())
            assertTrue("فایل .tmp فعال حین نگارش نباید حذف شود", tmp.exists())
        }
        assertNotNull(ok)
        assertNotNull(activeTmpFile)
        assertEquals("ACTIVE_IN_FLIGHT_DATA", activeTarget.readText())
        assertEquals(0, countTmpFiles(reportsDir))
    }

    @Test
    fun t05_productImageStorage_concurrentThumbVsDeleteAndSweep_zeroOrphansOrStaleCache() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val bmp = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
            val webpBytes = try {
                Canvas(bmp).drawColor(Color.rgb(212, 175, 55))
                ByteArrayOutputStream().use { baos ->
                    bmp.compress(ProductImageStorage.webpLossyFormat(), 75, baos)
                    baos.toByteArray()
                }
            } finally {
                bmp.recycle()
            }

            repeat(10) { iter ->
                ProductImageStorage.resetImageMetricsForTest()
                val ref = ProductImageStorage.saveWebpBytesContentAddressed(
                    context = app,
                    webpBytes = webpBytes,
                    createThumbnail = false
                )
                assertNotNull(ProductImageStorage.resolveOriginalFile(app, ref))
                assertNull(ProductImageStorage.resolveThumbnailFile(app, ref))

                val barrier = CountDownLatch(1)
                val uiResolveJob = async(Dispatchers.IO) {
                    barrier.await(2, TimeUnit.SECONDS)
                    ProductImageStorage.resolveOrGenerateDisplayModelAsync(app, ref, preferThumbnail = true)
                }
                val thumbJob = async(Dispatchers.IO) {
                    barrier.await(2, TimeUnit.SECONDS)
                    ProductImageStorage.ensureThumbnailExistsAsync(app, ref)
                }
                val deleteJob = async(Dispatchers.IO) {
                    barrier.await(2, TimeUnit.SECONDS)
                    if (iter % 2 == 0) {
                        ProductImageStorage.deleteImagesIfUnreferenced(app, db, listOf(ref))
                    } else {
                        ProductImageStorage.sweepUnreferencedImages(app, db)
                    }
                }
                barrier.countDown()
                awaitAll(uiResolveJob, thumbJob, deleteJob)

                assertNull("تصویر اصلی پس از حذف نباید وجود داشته باشد", ProductImageStorage.resolveOriginalFile(app, ref))
                assertNull("هیچ تامبنیل یتیمی نباید پس از حذف روی دیسک بماند (iter=$iter)", ProductImageStorage.resolveThumbnailFile(app, ref))
                assertEquals(
                    "فایل .tmp نباید در پوشه تامبنیل باقی بماند",
                    0,
                    ProductImageStorage.getThumbsDir(app).listFiles()?.count { it.name.endsWith(".tmp") } ?: 0
                )
                assertNull("کش مدل نمایشی برای تصویر حذف‌شده باید خالی بماند", ProductImageStorage.peekCachedDisplayModel(ref, preferThumbnail = true))
                assertNull("کش مدل اصلی برای تصویر حذف‌شده باید خالی بماند", ProductImageStorage.peekCachedDisplayModel(ref, preferThumbnail = false))
                assertNull(ProductImageStorage.resolveDisplayModelAsync(app, ref, preferThumbnail = true))
            }
        } finally {
            db.close()
        }
    }

    /**
     * Dispatcher کاملاً کنترل‌شده که کارهای ارسالی را در صف نگه می‌دارد تا پیش از شروع Worker بتوانیم
     * لغو یا `onFinish` یا تغییر سریع تنظیمات را به‌صورت قطعی تزریق کنیم.
     */
    private class ControlledQueueDispatcher : CoroutineDispatcher() {
        private val queue = ArrayDeque<Runnable>()
        val dispatchedCount = AtomicInteger(0)

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            synchronized(queue) {
                queue.addLast(block)
                dispatchedCount.incrementAndGet()
            }
        }

        fun pendingCount(): Int = synchronized(queue) { queue.size }

        fun drainAll() {
            while (true) {
                val next = synchronized(queue) {
                    if (queue.isEmpty()) null else queue.removeFirst()
                } ?: break
                next.run()
            }
        }
    }

    private fun fileSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun buildLargeMultiPageVectorPdf(dest: File, pageCount: Int, streamPaddingBytesPerPage: Int): File {
        dest.parentFile?.mkdirs()
        val offsets = LinkedHashMap<Int, Long>()
        val chunkPad = "Q ".repeat((streamPaddingBytesPerPage / 2).coerceAtLeast(32))
        var pos = 0L
        dest.outputStream().buffered(32 * 1024).use { out ->
            fun writeAscii(s: String) {
                val b = s.toByteArray(Charsets.ISO_8859_1)
                out.write(b)
                pos += b.size
            }
            fun writeObj(id: Int, body: String) {
                offsets[id] = pos
                writeAscii("$id 0 obj\n$body\nendobj\n")
            }

            writeAscii("%PDF-1.4\n")
            writeObj(1, "<< /Type /Catalog /Pages 2 0 R >>")
            val pageRefs = (0 until pageCount).joinToString(" ") { "${10 + it} 0 R" }
            writeObj(2, "<< /Type /Pages /Kids [$pageRefs] /Count $pageCount /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> >>")
            writeObj(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")

            for (idx in 0 until pageCount) {
                val pageId = 10 + idx
                val contentId = 10 + pageCount + idx
                val lenId = 10 + (pageCount * 2) + idx
                val payload = "BT /F1 11 Tf 20 700 Td (LARGE_PAGE_${idx + 1}) Tj ET\n% $chunkPad\n"
                writeObj(pageId, "<< /Type /Page /Parent 2 0 R /Contents $contentId 0 R >>")
                writeObj(lenId, "${payload.length}")
                writeObj(contentId, "<< /Length $lenId 0 R >>\nstream\n$payload\nendstream")
            }

            val xrefOffset = pos
            val maxId = offsets.keys.max()
            writeAscii("xref\n0 ${maxId + 1}\n")
            writeAscii("0000000000 65535 f \n")
            for (id in 1..maxId) {
                val off = offsets[id]
                if (off != null) {
                    writeAscii(String.format("%010d 00000 n \n", off))
                } else {
                    writeAscii("0000000000 65535 f \n")
                }
            }
            writeAscii("trailer\n<< /Size ${maxId + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
            out.flush()
        }
        return dest
    }

    @Test
    fun t06_controlledDispatcher_preStartCancel_rapidSettingsChange_and_onFinishBeforeWorkerStart() {
        val workDir = File(app.cacheDir, "hardening_test").apply { mkdirs() }
        val vectorPdf = buildRichVector5PagePdf(File(workDir, "controlled_5pages.pdf"))
        val b6Attrs = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_B6).build()
        val a4Attrs = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()

        // ۱) لغو onLayout پیش از شروع Worker روی Dispatcher کنترل‌شده
        run {
            val pausedIo = ControlledQueueDispatcher()
            val finishedCount = AtomicInteger(0)
            val adapter = PdfPrintDocumentAdapter(
                pdfFile = vectorPdf,
                documentName = "prestart_layout_cancel",
                ioDispatcher = pausedIo,
                mainDispatcher = Dispatchers.Main,
                onAdapterFinished = { finishedCount.incrementAndGet() }
            )
            val sig = CancellationSignal()
            val cb = RecordingLayoutResultCallback()
            adapter.onLayout(null, b6Attrs, sig, cb, null)
            assertEquals(1, pausedIo.pendingCount())
            sig.cancel()
            pausedIo.drainAll()
            awaitMainLooperUntil { cb.totalCallbacks >= 1 }
            assertEquals(1, cb.cancelledCount.get())
            assertEquals(1, cb.totalCallbacks)
            // شمارنده باید به صفر برگشته باشد تا onFinish بلافاصله آزاد شود
            adapter.onFinish()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, finishedCount.get())
        }

        // ۲) لغو onWrite پیش از شروع Worker + فراخوانی onFinish پیش از اجرای Worker
        run {
            val pausedIo = ControlledQueueDispatcher()
            val adapterFinished = AtomicInteger(0)
            val adapter = PdfPrintDocumentAdapter(
                pdfFile = vectorPdf,
                documentName = "prestart_write_finish",
                ioDispatcher = pausedIo,
                mainDispatcher = Dispatchers.Main,
                onAdapterFinished = { adapterFinished.incrementAndGet() }
            )
            val outFile = File(workDir, "prestart_write_cancelled.pdf")
            val pfd = ParcelFileDescriptor.open(
                outFile,
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
            )
            val layoutCb = RecordingLayoutResultCallback()
            val writeCb = RecordingWriteResultCallback()
            adapter.onLayout(null, b6Attrs, CancellationSignal(), layoutCb, null)
            adapter.onWrite(arrayOf(PageRange(0, 1)), pfd, CancellationSignal(), writeCb)

            // onFinish پیش از اجرا شدن هر یک از Workerها صدا زده می‌شود؛ نباید پیش از تخلیه/تسویه کامل آزاد شود
            adapter.onFinish()
            assertEquals("تا پیش از تسویه Jobهای در صف، onAdapterFinished نباید زودهنگام اجرا شود", 0, adapterFinished.get())

            pausedIo.drainAll()
            awaitMainLooperUntil { layoutCb.totalCallbacks >= 1 && writeCb.totalCallbacks >= 1 && adapterFinished.get() >= 1 }
            pfd.close()

            assertEquals(1, layoutCb.cancelledCount.get())
            assertEquals(1, writeCb.cancelledCount.get())
            assertEquals(1, writeCb.totalCallbacks)
            assertEquals(1, adapterFinished.get())
            assertEquals("برای فایل با زیرمجموعه لغوشده پیش از شروع، نبایستی نوشتنی انجام شده باشد", 0L, outFile.length())
        }

        // ۳) تعویض سریع تنظیمات چاپ (۳ onLayout متوالی پیش از شروع Worker)
        run {
            val pausedIo = ControlledQueueDispatcher()
            val adapter = PdfPrintDocumentAdapter(
                pdfFile = vectorPdf,
                documentName = "rapid_attrs",
                ioDispatcher = pausedIo,
                mainDispatcher = Dispatchers.Main
            )
            val cb1 = RecordingLayoutResultCallback()
            val cb2 = RecordingLayoutResultCallback()
            val cb3 = RecordingLayoutResultCallback()
            adapter.onLayout(null, b6Attrs, CancellationSignal(), cb1, null)
            adapter.onLayout(b6Attrs, a4Attrs, CancellationSignal(), cb2, null)
            adapter.onLayout(a4Attrs, b6Attrs, CancellationSignal(), cb3, null)

            pausedIo.drainAll()
            awaitMainLooperUntil { cb1.totalCallbacks >= 1 && cb2.totalCallbacks >= 1 && cb3.totalCallbacks >= 1 }

            assertEquals(1, cb1.cancelledCount.get())
            assertEquals(1, cb2.cancelledCount.get())
            assertEquals(1, cb3.finishedCount.get())
            assertEquals(5, cb3.lastInfo?.pageCount)
            adapter.onFinish()
        }

        // ۴) آداپتور لیبل PrintUtil: فراخوانی onFinish پیش از شروع Worker و همچنین لغو حین writeTo
        run {
            val pausedIo = ControlledQueueDispatcher()
            val providerCalls = AtomicInteger(0)
            val adapterFinished = AtomicInteger(0)
            val tmpBmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
            try {
                val adapter = PrintUtil.createStreamingLabelPrintAdapter(
                    jobName = "prestart_label",
                    pageCount = 2,
                    ioDispatcher = pausedIo,
                    mainDispatcher = Dispatchers.Main,
                    bitmapProvider = {
                        providerCalls.incrementAndGet()
                        tmpBmp to false
                    },
                    onAdapterFinished = { adapterFinished.incrementAndGet() }
                )
                val outFile = File(workDir, "label_prestart_cancel.pdf")
                val pfd = ParcelFileDescriptor.open(
                    outFile,
                    ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
                )
                val writeCb = RecordingWriteResultCallback()
                adapter.onWrite(arrayOf(PageRange.ALL_PAGES), pfd, CancellationSignal(), writeCb)
                adapter.onFinish()
                assertEquals(0, adapterFinished.get())

                pausedIo.drainAll()
                awaitMainLooperUntil { writeCb.totalCallbacks >= 1 && adapterFinished.get() >= 1 }
                pfd.close()

                assertEquals("در لغو پیش از شروع Worker نباید provider صدا زده شود", 0, providerCalls.get())
                assertEquals(1, writeCb.cancelledCount.get())
                assertEquals(1, writeCb.totalCallbacks)
                assertEquals(1, adapterFinished.get())
                assertEquals(0, TestPdfDocumentShadow.openDocumentsCount.get())
            } finally {
                if (!tmpBmp.isRecycled) tmpBmp.recycle()
            }
        }

        // ۵) لغو دقیقاً حین writeTo (پس از ترسیم صفحات، هم‌زمان با نوشتن جریان خروجی) هرگز نباید موفقیت چاپ اعلام کند
        run {
            val sig = CancellationSignal()
            val tmpBmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
            var adapterRef: android.print.PrintDocumentAdapter? = null
            try {
                val hookTriggered = AtomicBoolean(false)
                TestPdfDocumentShadow.onWriteToOutputHook = {
                    hookTriggered.set(true)
                    sig.cancel()
                }
                val finishLatch = CountDownLatch(1)
                val adapter = PrintUtil.createStreamingLabelPrintAdapter(
                    jobName = "mid_writeto_cancel",
                    pageCount = 1,
                    mainDispatcher = Dispatchers.Main,
                    bitmapProvider = { tmpBmp to false },
                    onAdapterFinished = { finishLatch.countDown() }
                )
                adapterRef = adapter
                val outFile = File(workDir, "mid_writeto_cancel.pdf")
                val pfd = ParcelFileDescriptor.open(
                    outFile,
                    ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
                )
                val writeCb = RecordingWriteResultCallback()

                adapter.onWrite(arrayOf(PageRange.ALL_PAGES), pfd, sig, writeCb)
                awaitMainLooperUntil { writeCb.totalCallbacks >= 1 }
                pfd.close()

                assertTrue("قلاب لغو حین writeTo باید اجرا شده باشد", hookTriggered.get())
                assertEquals("لغو حین writeTo هرگز نباید موفقیت اعلام کند", 0, writeCb.finishedCount.get())
                assertEquals("لغو حین writeTo باید onWriteCancelled اعلام کند", 1, writeCb.cancelledCount.get())
                assertEquals(1, writeCb.totalCallbacks)

                adapter.onFinish()
                assertTrue(finishLatch.await(2, TimeUnit.SECONDS))
                assertEquals(0, TestPdfDocumentShadow.openDocumentsCount.get())
            } finally {
                TestPdfDocumentShadow.onWriteToOutputHook = null
                adapterRef?.onFinish()
                if (!tmpBmp.isRecycled) tmpBmp.recycle()
            }
        }
    }

    @Test
    fun t07_pdfPageSubsetter_allPagesZeroParseStreaming_largeMultiPageSubset_and_unsupportedErrors() {
        val workDir = File(app.cacheDir, "hardening_test").apply { mkdirs() }
        // ۱) فایل PDF بزرگ ۱۲۰ صفحه‌ای (~۱۲ مگابایت با استریم‌های مجزا، فونت، MediaBox ارث‌بری‌شده و xref)
        val largePdf = buildLargeMultiPageVectorPdf(
            dest = File(workDir, "large_120_pages.pdf"),
            pageCount = 120,
            streamPaddingBytesPerPage = 96 * 1024
        )
        assertTrue("فایل بنچمارک بزرگ باید حداقل ۱۰ مگابایت باشد (${largePdf.length()})", largePdf.length() >= 10L * 1024L * 1024L)
        val expectedSha = fileSha256(largePdf)

        // الف) مسیر ALL_PAGES بدون parsePdf (شمارنده تجزیه = 0) و خروجی بایت‌به‌بایت یکسان
        PdfPageSubsetter.parseInvocationCountForTest.set(0)
        val allPagesOut = File(workDir, "all_pages_streamed.pdf")
        val allResult = allPagesOut.outputStream().use { out ->
            PdfPageSubsetter.writeSubsetPdf(largePdf, arrayOf(PageRange.ALL_PAGES), out)
        }
        assertEquals(
            "مسیر ALL_PAGES نباید هیچ تجزیه یا بارگذاری ساختار PDF انجام دهد",
            0,
            PdfPageSubsetter.parseInvocationCountForTest.get()
        )
        assertEquals(largePdf.length(), allPagesOut.length())
        assertEquals(expectedSha, fileSha256(allPagesOut))
        assertArrayEquals(arrayOf(PageRange.ALL_PAGES), allResult.writtenRanges)

        // ب) شمارش صفحات و زیرمجموعه‌سازی غیرپیوسته [0..0, 59..59, 119..119] با RandomAccessFile
        val counted = PdfPageSubsetter.countPages(largePdf)
        assertEquals(120, counted)

        val subsetOut = File(workDir, "large_subset_3pages.pdf")
        val subsetRes = subsetOut.outputStream().use { out ->
            PdfPageSubsetter.writeSubsetPdf(
                largePdf,
                arrayOf(PageRange(0, 0), PageRange(59, 59), PageRange(119, 119)),
                out
            )
        }
        assertEquals(120, subsetRes.totalPages)
        assertArrayEquals(
            arrayOf(PageRange(0, 0), PageRange(59, 59), PageRange(119, 119)),
            subsetRes.writtenRanges
        )
        assertEquals(3, PdfPageSubsetter.countPages(subsetOut))
        assertTrue("حجم خروجی ۳ صفحه باید بسیار کوچک‌تر از فایل ۱۲۰ صفحه‌ای باشد", subsetOut.length() < largePdf.length() / 10L)
        val subsetText = String(subsetOut.readBytes(), Charsets.ISO_8859_1)
        assertTrue(subsetText.contains("LARGE_PAGE_1"))
        assertFalse(subsetText.contains("LARGE_PAGE_2"))
        assertTrue(subsetText.contains("LARGE_PAGE_60"))
        assertTrue(subsetText.contains("LARGE_PAGE_120"))
        assertTrue(subsetText.contains("/MediaBox [0 0 595 842]"))
        assertTrue(subsetText.contains("/BaseFont /Helvetica"))

        // پ) انتقال تعداد صفحات از تولیدکننده فاکتور بدون شمارش مجدد در onLayout
        val invoicePdf = PdfExportHelper.buildSalesInvoicePdfFile(app, buildSampleSalesInvoice(902L, 65))
        assertNotNull(invoicePdf)
        PdfPageSubsetter.parseInvocationCountForTest.set(0)
        val knownAdapter = PdfPrintDocumentAdapter(pdfFile = invoicePdf!!, documentName = "cached_count_invoice")
        val layoutCb = RecordingLayoutResultCallback()
        knownAdapter.onLayout(null, PrintAttributes.Builder().build(), CancellationSignal(), layoutCb, null)
        assertEquals(1, layoutCb.finishedCount.get())
        assertTrue((layoutCb.lastInfo?.pageCount ?: 0) >= 3)
        assertEquals("با ثبت تعداد صفحات حین تولید، onLayout نباید فایل را دوباره parse کند", 0, PdfPageSubsetter.parseInvocationCountForTest.get())
        knownAdapter.onFinish()

        // ت) PDF رمزگذاری‌شده (/Encrypt) و جدول XRef فشرده (/Type /XRef): ALL_PAGES سالم، انتخاب جزئی خطای روشن می‌دهد
        val encryptedPdf = File(workDir, "encrypted.pdf").apply {
            writeText(
                "%PDF-1.4\n1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n" +
                    "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n" +
                    "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] >>\nendobj\n" +
                    "trailer\n<< /Size 4 /Root 1 0 R /Encrypt 4 0 R >>\n%%EOF\n"
            )
        }
        val encAllOut = File(workDir, "enc_all.pdf")
        PdfPageSubsetter.parseInvocationCountForTest.set(0)
        encAllOut.outputStream().use { PdfPageSubsetter.writeSubsetPdf(encryptedPdf, arrayOf(PageRange.ALL_PAGES), it) }
        assertEquals(0, PdfPageSubsetter.parseInvocationCountForTest.get())
        assertArrayEquals(encryptedPdf.readBytes(), encAllOut.readBytes())

        val encPartialErr = runCatching {
            File(workDir, "enc_partial.pdf").outputStream().use {
                PdfPageSubsetter.writeSubsetPdf(encryptedPdf, arrayOf(PageRange(0, 0)), it)
            }
        }
        assertTrue("انتخاب صفحه جزئی روی PDF رمزگذاری‌شده باید خطای واضح بدهد", encPartialErr.isFailure)

        val xrefStreamPdf = File(workDir, "xref_stream.pdf").apply {
            val body = "%PDF-1.5\n1 0 obj\n<< /Type /XRef /Size 2 /W [1 2 1] /Length 4 >>\nstream\n1234\nendstream\nendobj\n"
            val startXref = body.indexOf("1 0 obj")
            writeText("${body}startxref\n$startXref\n%%EOF\n")
        }
        val xrefPartialErr = runCatching {
            File(workDir, "xref_partial.pdf").outputStream().use {
                PdfPageSubsetter.writeSubsetPdf(xrefStreamPdf, arrayOf(PageRange(0, 0)), it)
            }
        }
        assertTrue("ساختار XRef فشرده باید خطای واضح بدهد", xrefPartialErr.isFailure)
    }

    @Test
    fun t08_atomicExportFileWriter_syncFailureAbortsMovePreservesExistingAndCleansTemp() {
        val reportsDir = File(app.cacheDir, "pdf_reports").apply { mkdirs() }
        val existingFinal = File(reportsDir, "sync_protected.pdf")
        val originalPayload = "ORIGINAL_VERIFIED_SYNCED_PDF"
        existingFinal.writeText(originalPayload)

        val syncCalled = AtomicInteger(0)
        AtomicExportFileWriter.syncOverrideForTest = {
            syncCalled.incrementAndGet()
            throw SyncFailedException("Simulated fsync failure before atomic rename")
        }

        val result = AtomicExportFileWriter.writeAtomically(existingFinal) { tmp ->
            tmp.writeText("UNSYNCED_DIRTY_WRITE")
        }
        AtomicExportFileWriter.syncOverrideForTest = null

        assertEquals(1, syncCalled.get())
        assertNull("در شکست fd.sync نباید انتقال اتمی انجام شود", result)
        assertEquals("فایل قبلی پس از شکست sync باید کاملاً دست‌نخورده بماند", originalPayload, existingFinal.readText())
        assertEquals("فایل موقت متعلق به عملیات ناموفق باید پاک شود", 0, countTmpFiles(reportsDir))
    }
}
