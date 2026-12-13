package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.CancellationSignal
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.RecordingLayoutResultCallback
import android.print.RecordingWriteResultCallback
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import coil.ImageLoaderFactory
import com.example.data.db.AppDatabase
import com.example.data.db.CalculationEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldCalculationResult
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.NewsItem
import com.example.data.model.RefundReceipt
import com.example.data.preferences.LabelPrintConfig
import com.example.data.preferences.LabelVerticalAlignment
import com.example.data.preferences.SellerProfilePreferences
import com.example.data.util.AtomicExportFileWriter
import com.example.data.util.DocumentExportController
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryReportUtil
import com.example.data.util.PrintUtil
import com.example.data.util.ProductImageStorage
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PdfPrintDocumentAdapter
import com.example.ui.components.calculateGoldBalance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil

/**
 * مجموعه تست‌های جامع راستی‌آزمایی و بنچمارک AFTER مرحله چهارم (PERF-04 / PERF-11 / PERF-18):
 * 1) هم‌ارزی کامل خروجی Sync vs Async (تعداد صفحات، MediaBox، هش پیکسل صفحه و هش CSV/Excel)
 * 2) نشت صفر منابع PdfDocument و Bitmap (عادی، لغو میانه کار، خطای I/O، محدودسازی سایز لوگو)
 * 3) قراردادهای DocumentExportController (اجرای غیر-Main، deduplication، لغو + حذف tmp، snapshot منقضی، خطا)
 * 4) قراردادهای PdfPrintDocumentAdapter و Streaming Label PrintAdapter (PageRange جزئی، CancellationSignal، Main-thread callback، onFinish)
 * 5) قراردادهای PERF-11 (پیک حافظه‌ای بدون دیسک، هم‌گرایی Single-Flight ۱۶ تردی، ابطال کش، پیکربندی Coil)
 * 6) بنچمارک واقعی AFTER با دیتاست Seed=40404 شامل Main-Thread Dispatch و Streaming Label با مصرف حافظه O(1)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [TestPdfDocumentShadow::class])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase4VerificationAndAfterTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        TestPdfDocumentShadow.resetCounters()
        ProductImageStorage.resetImageMetricsForTest()
        cleanExportDirs()
        SellerProfilePreferences.removeLogo(app)
    }

    @After
    fun tearDown() {
        cleanExportDirs()
        SellerProfilePreferences.removeLogo(app)
        ProductImageStorage.resetImageMetricsForTest()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getThumbsDir(app).deleteRecursively()
    }

    private fun cleanExportDirs() {
        File(app.cacheDir, "pdf_reports").deleteRecursively()
        File(app.cacheDir, "excel_reports").deleteRecursively()
        File(app.cacheDir, "reports").deleteRecursively()
        File(app.cacheDir, "pdf").deleteRecursively()
        File(app.cacheDir, "images").deleteRecursively()
    }

    private fun usedHeapMb(): Double {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    }

    private fun forceGcAndUsedHeapMb(): Double {
        System.gc()
        Thread.sleep(30)
        System.gc()
        return usedHeapMb()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private data class PdfSnapshot(
        val bytes: Long,
        val pageCount: Int,
        val mediaBox: String,
        val pages: List<TestPdfDocumentShadow.RecordedPage>
    )

    private fun capturePdfSnapshot(file: File?): PdfSnapshot {
        assertNotNull("فایل PDF نباید null باشد", file)
        val nonNull = file!!
        assertTrue("فایل PDF باید وجود داشته باشد و غیرخالی باشد", nonNull.exists() && nonNull.length() > 0L)
        val rawBytes = nonNull.readBytes()
        val raw = String(rawBytes, Charsets.ISO_8859_1)
        assertTrue("سربرگ %PDF- باید موجود باشد", raw.startsWith("%PDF-"))
        val pageCount = Regex("/Type\\s*/Page\\b(?!s)").findAll(raw).count()
        val mediaBox = Regex("/MediaBox\\s*\\[[^\\]]+\\]").find(raw)?.value ?: "NONE"
        val pages = TestPdfDocumentShadow.lastWrittenPages.toList()
        assertEquals("تعداد صفحات PDF با Shadow همخوانی ندارد", pages.size, pageCount)
        return PdfSnapshot(rawBytes.size.toLong(), pageCount, mediaBox, pages)
    }

    private fun assertPdfEquivalent(label: String, syncSnap: PdfSnapshot, asyncSnap: PdfSnapshot, sameMinute: Boolean) {
        assertEquals("$label: تعداد صفحات یکسان نیست", syncSnap.pageCount, asyncSnap.pageCount)
        assertEquals("$label: ابعاد /MediaBox یکسان نیست", syncSnap.mediaBox, asyncSnap.mediaBox)
        for (i in syncSnap.pages.indices) {
            val a = syncSnap.pages[i]
            val b = asyncSnap.pages[i]
            assertEquals("$label page ${i + 1} width", a.width, b.width)
            assertEquals("$label page ${i + 1} height", a.height, b.height)
            if (sameMinute) {
                assertEquals("$label page ${i + 1} pixel sha256", a.pixelSha256, b.pixelSha256)
            }
        }
    }

    private fun awaitMainLooperUntil(timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            if (System.currentTimeMillis() >= deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                assertTrue("Timed out after ${timeoutMs}ms waiting for MainLooper condition", condition())
                return
            }
            Thread.sleep(5)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private data class BenchResult(
        val name: String,
        val coldMs: Double,
        val medianMs: Double,
        val p95Ms: Double,
        val maxMs: Double,
        val iterations: Int,
        val warmup: Int,
        val startHeapMb: Double,
        val peakHeapMb: Double,
        val postGcHeapMb: Double
    )

    private inline fun runBench(
        name: String,
        warmup: Int = 1,
        iterations: Int = 5,
        block: () -> Unit
    ): BenchResult {
        val startHeap = forceGcAndUsedHeapMb()
        var peakHeap = startHeap

        val coldStart = System.nanoTime()
        block()
        val coldMs = (System.nanoTime() - coldStart) / 1_000_000.0
        peakHeap = maxOf(peakHeap, usedHeapMb())

        repeat((warmup - 1).coerceAtLeast(0)) {
            block()
            peakHeap = maxOf(peakHeap, usedHeapMb())
        }

        val times = DoubleArray(iterations)
        for (i in 0 until iterations) {
            val t0 = System.nanoTime()
            block()
            times[i] = (System.nanoTime() - t0) / 1_000_000.0
            peakHeap = maxOf(peakHeap, usedHeapMb())
        }
        times.sort()
        val median = times[iterations / 2]
        val p95Idx = (ceil(iterations * 0.95).toInt() - 1).coerceIn(0, iterations - 1)
        val p95 = times[p95Idx]
        val max = times[iterations - 1]
        val postGc = forceGcAndUsedHeapMb()

        val res = BenchResult(name, coldMs, median, p95, max, iterations, warmup, startHeap, peakHeap, postGc)
        println(
            String.format(
                Locale.US,
                "PHASE4_AFTER_BENCH | %-42s | warm=%d N=%d | cold=%7.2fms | med=%7.2fms | p95=%7.2fms | max=%7.2fms | heap0=%5.1fM peak=%5.1fM gc=%5.1fM",
                res.name, res.warmup, res.iterations, res.coldMs, res.medianMs, res.p95Ms, res.maxMs,
                res.startHeapMb, res.peakHeapMb, res.postGcHeapMb
            )
        )
        return res
    }

    private fun buildInvoiceItems(itemCount: Int, seed: Long): List<InvoiceGoldItem> {
        val rng = Random(seed)
        val titles = arrayOf("النگو آینه‌ای کلاسیک", "انگشتر تک‌نگین طلا ۱۸ عیار", "دستبند کارتیه", "زنجیر ونیزی", "مدال قلب", "سرویس کامل عروس")
        return (1..itemCount).map { idx ->
            val weight = 2.5 + (rng.nextInt(90) / 10.0)
            val pricePerGram = 6_500_000L
            val rawGold = (weight * pricePerGram).toLong()
            val wagePct = 12.0 + (idx % 6)
            val profitPct = 7.0
            val taxPct = 9.0
            val wageAmt = (rawGold * wagePct / 100.0).toLong()
            val profitAmt = ((rawGold + wageAmt) * profitPct / 100.0).toLong()
            val taxAmt = ((wageAmt + profitAmt) * taxPct / 100.0).toLong()
            InvoiceGoldItem(
                id = "ITEM-$idx",
                title = "${titles[idx % titles.size]} کد $idx",
                goldType = GoldType.GOLD_18K,
                carat = 750,
                grossWeight = weight,
                netWeight = weight,
                pricePerGram = pricePerGram,
                wagePercent = wagePct,
                profitPercent = profitPct,
                taxPercent = taxPct,
                wageAmount = wageAmt,
                profitAmount = profitAmt,
                taxAmount = taxAmt,
                finalPrice = rawGold + wageAmt + profitAmt + taxAmt,
                barcode = "ZN-${10000 + idx}",
                count = 1
            )
        }
    }

    private fun buildSalesInvoice(
        id: Long,
        itemCount: Int,
        invoiceType: String = "SELL",
        installmentCount: Int = 0,
        partialReturn: Boolean = false,
        fullReturn: Boolean = false
    ): SalesInvoiceEntity {
        val items = buildInvoiceItems(itemCount, 40404L + id)
        val totalWeight = items.sumOf { it.netWeight }
        val wage = items.sumOf { it.wageAmount }
        val profit = items.sumOf { it.profitAmount }
        val tax = items.sumOf { it.taxAmount }
        val finalPrice = items.sumOf { it.finalPrice }
        val installments = if (installmentCount > 0) {
            val per = finalPrice / installmentCount
            (1..installmentCount).map { idx ->
                InvoiceInstallment(
                    id = "INST-$id-$idx",
                    amount = per,
                    dueDateShamsi = "1404/0${(idx % 9) + 1}/15",
                    dueTimestamp = 1_750_000_000_000L + idx * 86_400_000L * 30L,
                    isPaid = idx <= 2,
                    paidDateShamsi = if (idx <= 2) "1404/01/10" else ""
                )
            }
        } else emptyList()
        val returned = when {
            fullReturn -> items
            partialReturn && items.size > 1 -> items.take(1)
            else -> emptyList()
        }
        return SalesInvoiceEntity(
            id = id,
            invoiceNumber = "INV-404-$id",
            customerName = "مشتری نمونه $id",
            customerPhone = "0912000${(1000 + id).toString().takeLast(4)}",
            dateShamsi = "1404/02/${((id % 28) + 1).toString().padStart(2, '0')}",
            timestamp = 1_745_000_000_000L + id * 60_000L,
            goldType = "طلای ۱۸ عیار",
            itemTitle = items.firstOrNull()?.title ?: "طلا",
            carat = 750,
            grossWeight = totalWeight,
            netGoldWeight = totalWeight,
            pricePerGram = 6_500_000L,
            wagePercent = 14.0,
            profitPercent = 7.0,
            taxPercent = 9.0,
            wageAmount = wage,
            profitAmount = profit,
            taxAmount = tax,
            finalPrice = finalPrice,
            paidAmount = if (installmentCount > 0) finalPrice / 3 else finalPrice,
            remainingAmount = if (installmentCount > 0) finalPrice - (finalPrice / 3) else 0L,
            isSettled = installmentCount == 0,
            itemsJson = InvoiceGoldItem.listToJson(items),
            installmentsJson = if (installments.isNotEmpty()) InvoiceInstallment.listToJson(installments) else "",
            returnedItemsJson = if (returned.isNotEmpty()) InvoiceGoldItem.listToJson(returned) else "",
            isVoided = fullReturn,
            invoiceType = invoiceType,
            notes = "توضیحات نمونه فاکتور شماره $id با جزئیات کامل برای تست تولید PDF"
        )
    }

    private fun buildInventoryItems(count: Int): List<GoldItemEntity> {
        val rng = Random(40404L)
        val locs = arrayOf(GoldItemEntity.LOCATION_SHOWCASE, GoldItemEntity.LOCATION_SAFE, GoldItemEntity.LOCATION_WORKSHOP)
        return (1..count).map { idx ->
            val w = 3.0 + (rng.nextInt(150) / 10.0)
            GoldItemEntity(
                id = idx.toLong(),
                barcode = "INV-BC-${10000 + idx}",
                title = "النگو و انگشتر طلا کد $idx",
                goldType = "طلای نو",
                carat = 18,
                weight = w,
                netWeight = w,
                quantity = 1,
                wagePercent = 12.0,
                profitPercent = 7.0,
                location = locs[idx % locs.size],
                status = GoldItemEntity.STATUS_AVAILABLE,
                isActive = true,
                createdAt = 1_740_000_000_000L + idx * 1000L
            )
        }
    }

    private fun currentMinute(): Long = System.currentTimeMillis() / 60_000L

    private fun countTmpFiles(): Int {
        val dirs = listOf("pdf_reports", "excel_reports", "reports", "pdf", "images")
        return dirs.sumOf { name ->
            val d = File(app.cacheDir, name)
            if (d.exists() && d.isDirectory) {
                d.walkTopDown().count { it.isFile && it.name.endsWith(".tmp") }
            } else 0
        }
    }

    @Test
    fun t01_documentEquivalence_syncVsAsync() = runBlocking {
        // 1. Sales Invoices (1, 10, 50, installments, partial/full return, BUY)
        val cases = listOf(
            "inv_1" to buildSalesInvoice(1, 1),
            "inv_10" to buildSalesInvoice(2, 10),
            "inv_50" to buildSalesInvoice(3, 50),
            "inv_inst" to buildSalesInvoice(4, 5, installmentCount = 6),
            "inv_partial_ret" to buildSalesInvoice(5, 4, partialReturn = true),
            "inv_full_ret" to buildSalesInvoice(6, 3, fullReturn = true),
            "inv_buy" to buildSalesInvoice(7, 4, invoiceType = "BUY")
        )
        for ((name, inv) in cases) {
            val m0 = currentMinute()
            val syncSnap = capturePdfSnapshot(PdfExportHelper.buildSalesInvoicePdfFile(app, inv))
            val asyncSnap = capturePdfSnapshot(PdfExportHelper.buildSalesInvoicePdfFileAsync(app, inv))
            assertPdfEquivalent(name, syncSnap, asyncSnap, m0 == currentMinute())
        }

        // 2. Refund Receipt PDF
        val receipt = RefundReceipt(
            invoiceNumber = "INV-404-5",
            refundReceiptNumber = "REF-404001",
            customerName = "مشتری نمونه عودت",
            customerPhone = "09121112233",
            refundAmount = 45_000_000L,
            refundMethod = "CARD_TO_CARD",
            dateShamsi = "1404/02/15",
            returnedItems = buildInvoiceItems(3, 999L),
            notes = "عودت کالا با توافق طرفین"
        )
        run {
            val m0 = currentMinute()
            val syncSnap = capturePdfSnapshot(PdfExportHelper.buildRefundReceiptPdfFile(app, receipt))
            val asyncSnap = capturePdfSnapshot(PdfExportHelper.buildRefundReceiptPdfFileAsync(app, receipt))
            assertPdfEquivalent("refund_receipt", syncSnap, asyncSnap, m0 == currentMinute())
        }

        // 3. Sales Report PDF & Excel (500)
        val invoices500 = (1..500).map { buildSalesInvoice(100L + it, 1) }
        run {
            val m0 = currentMinute()
            val syncPdf = capturePdfSnapshot(PdfExportHelper.buildSalesReportPdfFile(app, invoices500, "گزارش ۵۰۰ فاکتور"))
            val asyncPdf = capturePdfSnapshot(PdfExportHelper.buildSalesReportPdfFileAsync(app, invoices500, "گزارش ۵۰۰ فاکتور"))
            assertPdfEquivalent("sales_report_500", syncPdf, asyncPdf, m0 == currentMinute())

            val mX0 = currentMinute()
            val syncXls = PdfExportHelper.buildSalesReportExcelFile(app, invoices500, "گزارش ۵۰۰ فاکتور")
            val asyncXls = PdfExportHelper.buildSalesReportExcelFileAsync(app, invoices500, "گزارش ۵۰۰ فاکتور")
            assertNotNull(syncXls); assertNotNull(asyncXls)
            if (mX0 == currentMinute()) {
                assertEquals("sales_report_excel_500 sha", sha256Hex(syncXls!!.readBytes()), sha256Hex(asyncXls!!.readBytes()))
            } else {
                assertEquals("sales_report_excel_500 line count", syncXls!!.readLines().size, asyncXls!!.readLines().size)
            }
        }

        // 4. Gold Balance PDF & Excel (50)
        val inv50List = invoices500.take(50)
        val calcLight = calculateGoldBalance(invoices = inv50List, includeWageInProfit = true, fallback18kMarketPrice = 6_500_000L)
        run {
            val m0 = currentMinute()
            val syncPdf = capturePdfSnapshot(PdfExportHelper.buildGoldBalancePdfFile(app, inv50List, calcLight, "ترازنامه سبک"))
            val asyncPdf = capturePdfSnapshot(PdfExportHelper.buildGoldBalancePdfFileAsync(app, inv50List, calcLight, "ترازنامه سبک"))
            assertPdfEquivalent("gold_balance_pdf_50", syncPdf, asyncPdf, m0 == currentMinute())

            val mCsv0 = currentMinute()
            val syncCsv = PdfExportHelper.buildGoldBalanceExcelFile(app, inv50List, calcLight, "ترازنامه سبک")
            val asyncCsv = PdfExportHelper.buildGoldBalanceExcelFileAsync(app, inv50List, calcLight, "ترازنامه سبک")
            assertNotNull(syncCsv); assertNotNull(asyncCsv)
            if (mCsv0 == currentMinute()) {
                assertEquals("gold_balance_csv_50 sha", sha256Hex(syncCsv!!.readBytes()), sha256Hex(asyncCsv!!.readBytes()))
            }
        }

        // 5. Inventory PDF / CSV & Audit PDF (500)
        val inventory500 = buildInventoryItems(500)
        run {
            val syncPdf = capturePdfSnapshot(InventoryReportUtil.exportToPdf(app, inventory500, "1404/02/15"))
            val asyncPdf = capturePdfSnapshot(InventoryReportUtil.exportToPdfAsync(app, inventory500, "1404/02/15"))
            assertPdfEquivalent("inventory_pdf_500", syncPdf, asyncPdf, sameMinute = true)

            val syncCsv = InventoryReportUtil.exportToExcelCsv(app, inventory500, "1404/02/15")
            val asyncCsv = InventoryReportUtil.exportToExcelCsvAsync(app, inventory500, "1404/02/15")
            assertNotNull(syncCsv); assertNotNull(asyncCsv)
            assertEquals("inventory_csv_500 sha", sha256Hex(syncCsv!!.readBytes()), sha256Hex(asyncCsv!!.readBytes()))

            val syncAudit = capturePdfSnapshot(
                InventoryReportUtil.exportAuditReportToPdf(
                    app, "ویترین", inventory500, inventory500.take(450), inventory500.drop(450), listOf("EXTRA-1", "EXTRA-2"), "1404/02/15"
                )
            )
            val asyncAudit = capturePdfSnapshot(
                InventoryReportUtil.exportAuditReportToPdfAsync(
                    app, "ویترین", inventory500, inventory500.take(450), inventory500.drop(450), listOf("EXTRA-1", "EXTRA-2"), "1404/02/15"
                )
            )
            assertPdfEquivalent("audit_pdf_500", syncAudit, asyncAudit, sameMinute = true)
        }

        // 6. News, Chart, Single Calculation, Single Wallet Invoice, All Wallet Invoices
        val newsItem = NewsItem(
            id = "N-1",
            title = "تحلیل بازار جهانی طلا و انس",
            content = "متن کامل خبر اقتصادی بازار طلا و سکه در معاملات امروز. ".repeat(20),
            aiAnalysis = "تحلیل کوتاه‌مدت نشان‌دهنده نوسان محدود در کانال مقاومتی است.",
            source = "ecoiran_webtv",
            date = "1404/02/15"
        )
        run {
            val m0 = currentMinute()
            val s = capturePdfSnapshot(PdfExportHelper.buildNewsPdfFile(app, newsItem))
            val a = capturePdfSnapshot(PdfExportHelper.buildNewsPdfFileAsync(app, newsItem))
            assertPdfEquivalent("news_pdf", s, a, m0 == currentMinute())
        }

        val chartPoints = (1..120).map { 6_400_000f + (it * 1500f) + ((it % 7) * 2000f) }
        run {
            val m0 = currentMinute()
            val s = capturePdfSnapshot(
                PdfExportHelper.buildChartPdfFile(app, "طلای ۱۸ عیار", "تومان", "1404/02/15", chartPoints, 6_580_000.0, 6_600_000.0, 6_400_000.0)
            )
            val a = capturePdfSnapshot(
                PdfExportHelper.buildChartPdfFileAsync(app, "طلای ۱۸ عیار", "تومان", "1404/02/15", chartPoints, 6_580_000.0, 6_600_000.0, 6_400_000.0)
            )
            assertPdfEquivalent("chart_pdf", s, a, m0 == currentMinute())
        }

        val calcRes = GoldCalculationResult(
            finalSellPrice = 75_000_000L, finalBuyPrice = 64_000_000L, rawGoldValue = 65_000_000L,
            wageAmount = 6_500_000L, profitAmount = 2_500_000L, taxAmount = 1_000_000L,
            rawGoldPricePerGram = 6_500_000L, weight = 10.0, wagePercent = 10.0, profitPercent = 7.0, taxPercent = 9.0
        )
        run {
            val m0 = currentMinute()
            val s = capturePdfSnapshot(
                PdfExportHelper.buildSingleCalculationPdfFile(app, GoldType.GOLD_18K, 6_500_000L, 10.0, 750, 10.0, 7.0, 9.0, calcRes)
            )
            val a = capturePdfSnapshot(
                PdfExportHelper.buildSingleCalculationPdfFileAsync(app, GoldType.GOLD_18K, 6_500_000L, 10.0, 750, 10.0, 7.0, 9.0, calcRes)
            )
            assertPdfEquivalent("single_calc_pdf", s, a, m0 == currentMinute())
        }

        val walletEntries = (1..50).map { idx ->
            val rawG = ((5.0 + idx * 0.1) * 6_500_000L).toLong()
            CalculationEntity(
                id = idx.toLong(),
                goldType = "طلای ۱۸ عیار",
                carat = 750,
                weight = 5.0 + idx * 0.1,
                goldPricePerGram = 6_500_000L,
                wagePercent = 10.0,
                profitPercent = 7.0,
                taxPercent = 9.0,
                finalSellPrice = 40_000_000L + idx * 100_000L,
                finalBuyPrice = rawG,
                profitAmount = 2_000_000L,
                wageAmount = 3_000_000L,
                rawGoldValue = rawG,
                taxAmount = 450_000L,
                timestamp = 1_745_000_000_000L + idx * 1000L
            )
        }
        run {
            val m0 = currentMinute()
            val s1 = capturePdfSnapshot(PdfExportHelper.buildSingleWalletInvoicePdfFile(app, walletEntries.first(), 48_000_000L))
            val a1 = capturePdfSnapshot(PdfExportHelper.buildSingleWalletInvoicePdfFileAsync(app, walletEntries.first(), 48_000_000L))
            assertPdfEquivalent("single_wallet_invoice_pdf", s1, a1, m0 == currentMinute())

            val mAll = currentMinute()
            val sAll = capturePdfSnapshot(PdfExportHelper.buildAllInvoicesPdfFile(app, walletEntries, emptyList(), 6_500_000L))
            val aAll = capturePdfSnapshot(PdfExportHelper.buildAllInvoicesPdfFileAsync(app, walletEntries, emptyList(), 6_500_000L))
            assertPdfEquivalent("all_wallet_invoices_50", sAll, aAll, mAll == currentMinute())
        }

        // 7. Multi-label PDF: Batch vs StreamingAsync equivalence (exact page pixels for 10 labels)
        val config = LabelPrintConfig()
        val batchBitmaps = (1..10).map { idx ->
            val raw = GoldBarcodeUtil.generateLabelByConfig(
                itemTitle = "سکه پارسیان ۱ گرمی",
                barcode = "CP-404-$idx",
                weight = 1.0,
                carat = 18,
                wagePercent = 4.0,
                accessories = "",
                storeName = "گالری طلای زرنگار",
                config = config
            )
            PrintUtil.rotateBitmapAndRecycleSource(raw, 90f)
        }
        val batchLabelSnap = capturePdfSnapshot(
            PrintUtil.createMultiLabelPdfFile(
                context = app,
                bitmaps = batchBitmaps,
                filenamePrefix = "eq_batch_10",
                alignment = LabelVerticalAlignment.CENTER
            )
        )
        batchBitmaps.forEach { if (!it.isRecycled) it.recycle() }

        val createdStreamingBitmaps = ArrayList<Bitmap>(10)
        val streamLabelSnap = capturePdfSnapshot(
            PrintUtil.createMultiLabelPdfFileStreamingAsync(
                context = app,
                pageCount = 10,
                filenamePrefix = "eq_stream_10",
                alignment = LabelVerticalAlignment.CENTER
            ) { idx ->
                val raw = GoldBarcodeUtil.generateLabelByConfig(
                    itemTitle = "سکه پارسیان ۱ گرمی",
                    barcode = "CP-404-${idx + 1}",
                    weight = 1.0,
                    carat = 18,
                    wagePercent = 4.0,
                    accessories = "",
                    storeName = "گالری طلای زرنگار",
                    config = config
                )
                PrintUtil.rotateBitmapAndRecycleSource(raw, 90f).also { createdStreamingBitmaps.add(it) }
            }
        )
        assertPdfEquivalent("multi_label_10", batchLabelSnap, streamLabelSnap, sameMinute = true)
        assertTrue("همه بیت‌مپ‌های جریانی باید پس از رسم هر صفحه recycle شده باشند", createdStreamingBitmaps.all { it.isRecycled })
        assertEquals("نشت PdfDocument نباید وجود داشته باشد", 0, TestPdfDocumentShadow.openDocumentsCount.get())
        assertEquals("فایل‌های .tmp یتیم نباید باقی بمانند", 0, countTmpFiles())
    }

    @Test
    fun t02_pdfAndBitmapResourceLeaks_normalCancelError_andLogoDownsample() {
        val inv50 = buildSalesInvoice(77, 50)

        // 1. Mid-generation cancellation closes PdfDocument and leaves no file/.tmp
        var checks = 0
        val cancelledFile = PdfExportHelper.buildSalesInvoicePdfFile(app, inv50) {
            checks++
            checks >= 2
        }
        assertNull("فایل در صورت لغو باید null باشد", cancelledFile)
        assertEquals("PdfDocument پس از لغو میانه کار باید بسته شود", 0, TestPdfDocumentShadow.openDocumentsCount.get())
        assertEquals("نباید فایل .tmp باقی بماند", 0, countTmpFiles())

        // 2. Write I/O failure closes PdfDocument and deletes .tmp
        TestPdfDocumentShadow.failNextWriteWithIoException = true
        val ioFailedFile = PdfExportHelper.buildSalesInvoicePdfFile(app, inv50)
        assertNull("در خطای نوشتن فایل خروجی نباید بازگردانده شود", ioFailedFile)
        assertEquals("PdfDocument در خطای I/O باید در finally بسته شود", 0, TestPdfDocumentShadow.openDocumentsCount.get())
        assertEquals("در خطای I/O نباید فایل .tmp باقی بماند", 0, countTmpFiles())

        // 3. Large logo downsampling via SellerProfilePreferences.getLogoBitmap
        val bigLogoFile = File(app.filesDir, "seller_invoice_logo.png")
        val bigBmp = Bitmap.createBitmap(2048, 2048, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bigBmp).drawColor(Color.rgb(212, 175, 55))
            FileOutputStream(bigLogoFile).use { out ->
                bigBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            bigBmp.recycle()
        }

        val sampled256 = SellerProfilePreferences.getLogoBitmap(app, maxSidePx = 256)
        assertNotNull(sampled256)
        try {
            assertTrue("لوگوی بزرگ باید به <= 256px نمونه‌برداری شود (عرض=${sampled256!!.width})", sampled256.width <= 256 && sampled256.height <= 256)
        } finally {
            sampled256?.recycle()
        }

        val smallBmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        try {
            FileOutputStream(bigLogoFile).use { out ->
                smallBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } finally {
            smallBmp.recycle()
        }
        val sampledSmall = SellerProfilePreferences.getLogoBitmap(app, maxSidePx = 256)
        assertNotNull(sampledSmall)
        try {
            assertEquals(128, sampledSmall!!.width)
            assertEquals(128, sampledSmall.height)
        } finally {
            sampledSmall?.recycle()
        }
    }

    @Test
    fun t03_documentExportController_contracts_dedup_cancel_stale_error() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val controller = DocumentExportController(scope = scope)

            // 1. Background producer + Main delivery + single-flight deduplication
            val inv10 = buildSalesInvoice(201, 10)
            val producerCalls = AtomicInteger(0)
            val producerStarted = CountDownLatch(1)
            val allowProducerFinish = CountDownLatch(1)
            val producerOnMain = AtomicBoolean(false)
            val readyOnMain = AtomicBoolean(false)
            var readyFile: File? = null

            val firstLaunch = controller.launchFileExport(
                key = "sales_inv_201",
                label = "در حال تولید فاکتور...",
                producer = { isCancelled ->
                    producerCalls.incrementAndGet()
                    producerOnMain.set(Looper.getMainLooper().isCurrentThread)
                    producerStarted.countDown()
                    allowProducerFinish.await(3, TimeUnit.SECONDS)
                    PdfExportHelper.buildSalesInvoicePdfFile(app, inv10, isCancelled)
                },
                onReady = { file ->
                    readyOnMain.set(Looper.getMainLooper().isCurrentThread)
                    readyFile = file
                }
            )
            assertTrue("اولین درخواست باید پذیرفته شود", firstLaunch)
            assertTrue(producerStarted.await(3, TimeUnit.SECONDS))
            assertTrue("isExporting هنگام اجرا باید true باشد", controller.isExporting)

            // Duplicate rapid click while active
            val secondLaunch = controller.launchFileExport(
                key = "sales_inv_201",
                producer = {
                    producerCalls.incrementAndGet()
                    null
                },
                onReady = {}
            )
            assertFalse("کلیک تکراری حین اجرا باید نادیده گرفته شود", secondLaunch)

            allowProducerFinish.countDown()
            awaitMainLooperUntil { readyFile != null && !controller.isExporting }
            assertEquals("producer نباید دوباره اجرا شده باشد", 1, producerCalls.get())
            assertFalse("تولید فایل نباید روی Main Thread باشد", producerOnMain.get())
            assertTrue("تحویل فایل باید روی Main Thread باشد", readyOnMain.get())
            assertTrue(readyFile!!.exists() && readyFile!!.length() > 0L)

            // 2. Mid-flight explicit cancellation deletes un-delivered/temp files & invokes onCancel
            val cancelStarted = CountDownLatch(1)
            val cancelRelease = CountDownLatch(1)
            val onReadyCalledAfterCancel = AtomicBoolean(false)
            val onCancelCalled = AtomicBoolean(false)
            val cancelCallbackOnMain = AtomicBoolean(false)
            val flagSeenCancelled = AtomicBoolean(false)
            val unDeliveredTarget = File(File(app.cacheDir, "pdf_reports"), "cancel_test_out.pdf")

            assertTrue(
                controller.launchFileExport(
                    key = "cancel_case",
                    producer = { isCancelled ->
                        cancelStarted.countDown()
                        cancelRelease.await(3, TimeUnit.SECONDS)
                        flagSeenCancelled.set(isCancelled())
                        unDeliveredTarget.parentFile?.mkdirs()
                        unDeliveredTarget.writeText("should be deleted if created")
                        unDeliveredTarget
                    },
                    onReady = { onReadyCalledAfterCancel.set(true) },
                    onCancel = {
                        cancelCallbackOnMain.set(Looper.getMainLooper().isCurrentThread)
                        onCancelCalled.set(true)
                    }
                )
            )
            assertTrue(cancelStarted.await(3, TimeUnit.SECONDS))
            controller.cancelActive(notifyCancel = true)
            cancelRelease.countDown()
            awaitMainLooperUntil { !controller.isExporting && onCancelCalled.get() }
            Thread.sleep(50) // allow coroutine finally cleanup to settle
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertTrue("فلگ لغو باید به producer برسد", flagSeenCancelled.get())
            assertFalse("پس از لغو، onReady نباید فراخوانی شود", onReadyCalledAfterCancel.get())
            assertTrue(cancelCallbackOnMain.get())
            assertFalse("فایل تولیدشده پس از لغو باید حذف شود", unDeliveredTarget.exists())

            // 3. Stale snapshot deletes produced file & triggers onStaleSnapshot
            var snapshotValid = true
            var staleFileRef: File? = null
            val staleCalled = AtomicBoolean(false)
            val readyCalledOnStale = AtomicBoolean(false)
            assertTrue(
                controller.launchFileExport(
                    key = "stale_case",
                    snapshotValidator = { snapshotValid },
                    producer = { isCancelled ->
                        val f = PdfExportHelper.buildSalesInvoicePdfFile(app, inv10, isCancelled)
                        staleFileRef = f
                        snapshotValid = false // filter changed during generation!
                        f
                    },
                    onReady = { readyCalledOnStale.set(true) },
                    onStaleSnapshot = { staleCalled.set(true) }
                )
            )
            awaitMainLooperUntil { !controller.isExporting && staleCalled.get() }
            assertFalse("سند منقضی نباید تحویل داده شود", readyCalledOnStale.get())
            assertNotNull(staleFileRef)
            assertFalse("فایل منقضی باید حذف شود", staleFileRef!!.exists())

            // 4. Silent dispose cancellation (notifyCancel = false)
            val disposeStarted = CountDownLatch(1)
            val disposeRelease = CountDownLatch(1)
            val disposeOnCancelCalled = AtomicBoolean(false)
            assertTrue(
                controller.launchFileExport(
                    key = "dispose_silent",
                    producer = {
                        disposeStarted.countDown()
                        disposeRelease.await(3, TimeUnit.SECONDS)
                        null
                    },
                    onReady = {},
                    onCancel = { disposeOnCancelCalled.set(true) }
                )
            )
            assertTrue(disposeStarted.await(3, TimeUnit.SECONDS))
            controller.cancelActive(notifyCancel = false)
            disposeRelease.countDown()
            awaitMainLooperUntil { !controller.isExporting }
            assertFalse("در cancelActive(notifyCancel = false) نباید onCancel صدا زده شود", disposeOnCancelCalled.get())

            // 5. Exception handling on Main Thread & no .tmp leftover
            val errReceived = AtomicBoolean(false)
            val errOnMain = AtomicBoolean(false)
            assertTrue(
                controller.launchFileExport(
                    key = "error_case",
                    producer = { throw IllegalStateException("خطای شبیه‌سازی شده") },
                    onReady = {},
                    onError = {
                        errOnMain.set(Looper.getMainLooper().isCurrentThread)
                        errReceived.set(true)
                    }
                )
            )
            awaitMainLooperUntil { errReceived.get() && !controller.isExporting }
            assertTrue(errOnMain.get())
            assertEquals(0, countTmpFiles())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun t04_printAdapters_asyncWrite_partialRanges_cancellation_andOnFinish() {
        val sampleInv = buildSalesInvoice(301, 4)
        val sourcePdf = PdfExportHelper.buildSalesInvoicePdfFile(app, sampleInv)
        assertNotNull(sourcePdf)

        // 1. PdfPrintDocumentAdapter normal layout + write
        val adapter = PdfPrintDocumentAdapter(pdfFile = sourcePdf!!, documentName = "تست_چاپ_فاکتور", pageCount = 1)
        val layoutCb = RecordingLayoutResultCallback()
        adapter.onLayout(
            null,
            PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_B6).build(),
            CancellationSignal(),
            layoutCb,
            null
        )
        assertTrue(layoutCb.await())
        assertEquals(1, layoutCb.finishedCount.get())
        assertEquals(1, layoutCb.lastInfo?.pageCount)

        val outFile1 = File(app.cacheDir, "print_out_1.pdf")
        val pfd1 = ParcelFileDescriptor.open(
            outFile1,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
        )
        val writeCb1 = RecordingWriteResultCallback()
        adapter.onWrite(arrayOf(PageRange.ALL_PAGES), pfd1, CancellationSignal(), writeCb1)
        awaitMainLooperUntil { writeCb1.totalCallbacks >= 1 }
        pfd1.close()
        assertEquals("onWriteFinished باید دقیقاً ۱ بار صدا زده شود", 1, writeCb1.finishedCount.get())
        assertEquals(1, writeCb1.totalCallbacks)
        assertTrue("Callback باید روی Main Thread باشد", writeCb1.callbackOnMainThread.all { it })
        assertArrayEquals("فایل خروجی چاپگر باید با PDF مبدأ یکسان باشد", sourcePdf.readBytes(), outFile1.readBytes())

        // 2. Missing file -> onWriteFailed once on Main
        val missingAdapter = PdfPrintDocumentAdapter(pdfFile = File(app.cacheDir, "does_not_exist.pdf"), documentName = "missing")
        val outMissing = File(app.cacheDir, "print_missing.pdf")
        val pfdMissing = ParcelFileDescriptor.open(
            outMissing,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
        )
        val writeCbMissing = RecordingWriteResultCallback()
        missingAdapter.onWrite(arrayOf(PageRange.ALL_PAGES), pfdMissing, CancellationSignal(), writeCbMissing)
        awaitMainLooperUntil { writeCbMissing.totalCallbacks >= 1 }
        pfdMissing.close()
        assertEquals(1, writeCbMissing.failedCount.get())
        assertEquals(1, writeCbMissing.totalCallbacks)
        assertTrue(writeCbMissing.callbackOnMainThread.all { it })
        adapter.onFinish()
        missingAdapter.onFinish()

        // 3. Streaming Label PrintAdapter: partial PageRange [0..1, 3..3] out of 5
        TestPdfDocumentShadow.resetCounters()
        val requestedIndices = CopyOnWriteArrayList<Int>()
        val createdBitmaps = CopyOnWriteArrayList<Bitmap>()
        val adapterFinishedCount = AtomicInteger(0)
        val streamAdapter = PrintUtil.createStreamingLabelPrintAdapter(
            jobName = "چاپ_تست_بازه",
            pageCount = 5,
            bitmapProvider = { idx ->
                requestedIndices.add(idx)
                val b = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888)
                Canvas(b).drawColor(Color.WHITE)
                createdBitmaps.add(b)
                b to true
            },
            onAdapterFinished = { adapterFinishedCount.incrementAndGet() }
        )
        val sLayoutCb = RecordingLayoutResultCallback()
        val attrs4x6 = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape())
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        streamAdapter.onLayout(null, attrs4x6, CancellationSignal(), sLayoutCb, null)
        assertTrue(sLayoutCb.await())
        assertEquals(5, sLayoutCb.lastInfo?.pageCount)

        val outPartial = File(app.cacheDir, "print_partial.pdf")
        val pfdPartial = ParcelFileDescriptor.open(
            outPartial,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
        )
        val sWriteCb = RecordingWriteResultCallback()
        streamAdapter.onWrite(
            arrayOf(PageRange(0, 1), PageRange(3, 3)),
            pfdPartial,
            CancellationSignal(),
            sWriteCb
        )
        awaitMainLooperUntil { sWriteCb.totalCallbacks >= 1 }
        pfdPartial.close()

        assertEquals(1, sWriteCb.finishedCount.get())
        assertEquals(1, sWriteCb.totalCallbacks)
        assertTrue(sWriteCb.callbackOnMainThread.all { it })
        assertEquals(listOf(0, 1, 3), requestedIndices.toList())
        assertEquals(3, TestPdfDocumentShadow.lastWrittenPages.size)
        assertArrayEquals(arrayOf(PageRange(0, 1), PageRange(3, 3)), sWriteCb.lastPages)
        assertTrue("بیت‌مپ‌های موقت لیبل باید recycle شوند", createdBitmaps.all { it.isRecycled })
        assertEquals(0, TestPdfDocumentShadow.openDocumentsCount.get())

        // 4. Mid-write CancellationSignal -> onWriteCancelled once on Main, closes PdfDocument, recycles bitmaps
        val cancelSignal = CancellationSignal()
        val cancelBitmaps = CopyOnWriteArrayList<Bitmap>()
        val cancelAdapter = PrintUtil.createStreamingLabelPrintAdapter(
            jobName = "چاپ_لغو",
            pageCount = 10,
            bitmapProvider = { idx ->
                val b = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888)
                cancelBitmaps.add(b)
                if (idx == 2) {
                    cancelSignal.cancel()
                }
                b to true
            }
        )
        val outCancel = File(app.cacheDir, "print_cancel.pdf")
        val pfdCancel = ParcelFileDescriptor.open(
            outCancel,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE
        )
        val cancelCb = RecordingWriteResultCallback()
        cancelAdapter.onWrite(arrayOf(PageRange.ALL_PAGES), pfdCancel, cancelSignal, cancelCb)
        awaitMainLooperUntil { cancelCb.totalCallbacks >= 1 }
        pfdCancel.close()
        assertEquals("در صورت لغو باید دقیقاً یک بار onWriteCancelled اجرا شود", 1, cancelCb.cancelledCount.get())
        assertEquals(1, cancelCb.totalCallbacks)
        assertTrue(cancelCb.callbackOnMainThread.all { it })
        assertTrue(cancelBitmaps.all { it.isRecycled })
        assertEquals(0, TestPdfDocumentShadow.openDocumentsCount.get())

        streamAdapter.onFinish()
        cancelAdapter.onFinish()
        assertEquals(1, adapterFinishedCount.get())
        outFile1.delete(); outMissing.delete(); outPartial.delete(); outCancel.delete()
    }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    @Test
    fun t05_perf11_imageCoalescing_cacheInvalidation_andCoilConfig() = runBlocking {
        // 1. Verify Application ImageLoaderFactory bounded caches
        val factory = app as? ImageLoaderFactory
        assertNotNull("ZarNegarApplication باید ImageLoaderFactory را پیاده‌سازی کند", factory)
        val loader = factory!!.newImageLoader()
        try {
            assertNotNull("Coil memoryCache نباید null باشد", loader.memoryCache)
            assertTrue("Coil memoryCache باید محدود و > 0 باشد", loader.memoryCache!!.maxSize > 0)
            assertNotNull("Coil diskCache نباید null باشد", loader.diskCache)
            assertEquals("Coil diskCache باید دقیقاً 32 MiB باشد", 32L * 1024L * 1024L, loader.diskCache!!.maxSize)
        } finally {
            loader.shutdown()
        }

        // 2. Create test WebP without thumbnail
        val bmp = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val webpBytes = try {
            Canvas(bmp).drawColor(Color.rgb(218, 165, 32))
            ByteArrayOutputStream().use { baos ->
                bmp.compress(ProductImageStorage.webpLossyFormat(), 75, baos)
                baos.toByteArray()
            }
        } finally {
            bmp.recycle()
        }

        val ref = ProductImageStorage.saveWebpBytesContentAddressed(app, webpBytes, createThumbnail = false)
        // Ensure pure-memory peek is null before resolution
        assertNull("پیش از resolve، کش نباید مدل تصویر را برگرداند", ProductImageStorage.peekCachedDisplayModel(ref, preferThumbnail = true))

        // 3. Single-flight coalescing across 16 parallel IO coroutines for same missing thumbnail
        ProductImageStorage.resetImageMetricsForTest()
        val parallelThumbs = (1..16).map {
            async(Dispatchers.IO) {
                ProductImageStorage.ensureThumbnailExistsAsync(app, ref)
            }
        }.awaitAll()
        assertTrue("هر ۱۶ درخواست باید فایل بندانگشتی یکسان دریافت کنند", parallelThumbs.all { it != null && it.exists() })
        val firstPath = parallelThumbs.first()!!.absolutePath
        assertTrue(parallelThumbs.all { it!!.absolutePath == firstPath })
        assertEquals(
            "تولید هم‌زمان ۱۶ درخواست برای یک تصویر فقط باید ۱ بار دیکود/تولید انجام دهد",
            1,
            ProductImageStorage.thumbnailGenerationCount.get()
        )

        // 4. Resolve async populates LruCache & peekCachedDisplayModel hits purely in-memory
        val resolved = ProductImageStorage.resolveDisplayModelAsync(app, ref, preferThumbnail = true)
        assertNotNull(resolved)
        assertTrue(resolved!!.isThumbnail)
        assertTrue(resolved.cacheKey.isNotBlank())

        val peeked = ProductImageStorage.peekCachedDisplayModel(ref, preferThumbnail = true)
        assertNotNull("پس از resolve، peek باید بدون نیاز به دیسک مدل را برگرداند", peeked)
        assertEquals(resolved.cacheKey, peeked!!.cacheKey)

        // 5. External thumbnail deletion is detected on IO revalidation & updates cache cleanly
        assertTrue(ProductImageStorage.resolveThumbnailFile(app, ref)!!.delete())
        val fallbackResolved = ProductImageStorage.resolveDisplayModelAsync(app, ref, preferThumbnail = true)
        assertNotNull(fallbackResolved)
        assertFalse("پس از حذف تامبنیل، باید به فایل اصلی بازگردد", fallbackResolved!!.isThumbnail)

        // 6. ProductImageStorage deletion invalidates both disk and in-memory LruCache immediately
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val deletedCount = ProductImageStorage.deleteImagesIfUnreferenced(app, db, setOf(ref))
            assertEquals(1, deletedCount)
            assertNull("پس از حذف تصویر، کش حافظه باید فوراً پاک شود", ProductImageStorage.peekCachedDisplayModel(ref, preferThumbnail = true))
            assertNull("پس از حذف تصویر، resolveDisplayModelAsync باید null برگرداند", ProductImageStorage.resolveDisplayModelAsync(app, ref, preferThumbnail = true))
        } finally {
            db.close()
        }
    }

    @Test
    fun t06_after_benchmarks_seed40404() = runBlocking {
        val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0)
        println(String.format(Locale.US, "PHASE4_ENV | maxJvmHeap=%.1f MiB | mode=AFTER_OPTIMIZATION", maxHeapMb))

        // Measure Main-Thread dispatch overhead of DocumentExportController
        val inv10 = buildSalesInvoice(401, 10)
        val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val controller = DocumentExportController(scope = controllerScope)
            val mainDispatchTimes = DoubleArray(5)
            for (i in 0 until 5) {
                var ready = false
                val t0 = System.nanoTime()
                controller.launchFileExport(
                    key = "bench_dispatch_$i",
                    producer = { isCancelled -> PdfExportHelper.buildSalesInvoicePdfFile(app, inv10, isCancelled) },
                    onReady = { ready = true }
                )
                mainDispatchTimes[i] = (System.nanoTime() - t0) / 1_000_000.0
                awaitMainLooperUntil { ready && !controller.isExporting }
            }
            mainDispatchTimes.sort()
            println(
                String.format(
                    Locale.US,
                    "PHASE4_AFTER_MAIN_DISPATCH | DocumentExportController.launchFileExport | med=%.3fms max=%.3fms (off-thread execution)",
                    mainDispatchTimes[2], mainDispatchTimes[4]
                )
            )
            assertTrue("زمان مسدودسازی Main Thread در launchFileExport باید ناچیز (< 20ms) باشد", mainDispatchTimes[2] < 20.0)
        } finally {
            controllerScope.cancel()
        }

        // Core async document benchmarks (Seed=40404)
        val inv1 = buildSalesInvoice(1, 1)
        val inv50 = buildSalesInvoice(3, 50)
        val invoices500 = (1..500).map { buildSalesInvoice(100L + it, 1) }
        val invoices5000 = (1..5000).map { buildSalesInvoice(1000L + it, 1) }
        val inv50List = invoices500.take(50)
        val calcLight = calculateGoldBalance(invoices = inv50List, includeWageInProfit = true, fallback18kMarketPrice = 6_500_000L)
        val calcMed = calculateGoldBalance(invoices = invoices500, includeWageInProfit = true, fallback18kMarketPrice = 6_500_000L)
        val calcHeavy = calculateGoldBalance(invoices = invoices5000, includeWageInProfit = true, fallback18kMarketPrice = 6_500_000L)
        val inventory500 = buildInventoryItems(500)

        runBench("async_sales_invoice_pdf_1_item") {
            runBlocking { assertNotNull(PdfExportHelper.buildSalesInvoicePdfFileAsync(app, inv1)) }
        }
        runBench("async_sales_invoice_pdf_50_items") {
            runBlocking { assertNotNull(PdfExportHelper.buildSalesInvoicePdfFileAsync(app, inv50)) }
        }
        runBench("async_sales_report_pdf_500", warmup = 1, iterations = 3) {
            runBlocking { assertNotNull(PdfExportHelper.buildSalesReportPdfFileAsync(app, invoices500, "گزارش ۵۰۰ فاکتور")) }
        }
        runBench("async_sales_report_excel_500", warmup = 1, iterations = 3) {
            runBlocking { assertNotNull(PdfExportHelper.buildSalesReportExcelFileAsync(app, invoices500, "گزارش ۵۰۰ فاکتور")) }
        }
        runBench("async_sales_report_pdf_5000", warmup = 0, iterations = 2) {
            runBlocking { assertNotNull(PdfExportHelper.buildSalesReportPdfFileAsync(app, invoices5000, "گزارش ۵۰۰۰ فاکتور")) }
        }
        runBench("async_sales_report_excel_5000", warmup = 0, iterations = 2) {
            runBlocking { assertNotNull(PdfExportHelper.buildSalesReportExcelFileAsync(app, invoices5000, "گزارش ۵۰۰۰ فاکتور")) }
        }
        runBench("async_gold_balance_pdf_light_50", warmup = 1, iterations = 3) {
            runBlocking { assertNotNull(PdfExportHelper.buildGoldBalancePdfFileAsync(app, inv50List, calcLight, "ترازنامه سبک")) }
        }
        runBench("async_gold_balance_pdf_heavy_5000", warmup = 0, iterations = 2) {
            runBlocking { assertNotNull(PdfExportHelper.buildGoldBalancePdfFileAsync(app, invoices5000, calcHeavy, "ترازنامه سنگین")) }
        }
        runBench("async_gold_balance_excel_medium_500", warmup = 1, iterations = 3) {
            runBlocking { assertNotNull(PdfExportHelper.buildGoldBalanceExcelFileAsync(app, invoices500, calcMed, "ترازنامه متوسط")) }
        }
        runBench("async_inventory_report_pdf_500", warmup = 1, iterations = 3) {
            runBlocking { assertNotNull(InventoryReportUtil.exportToPdfAsync(app, inventory500, "1404/02/15")) }
        }
        runBench("async_inventory_report_csv_500", warmup = 1, iterations = 3) {
            runBlocking { assertNotNull(InventoryReportUtil.exportToExcelCsvAsync(app, inventory500, "1404/02/15")) }
        }

        // Streaming Multi-Label PDF (O(1) memory) for 1 / 10 / 50 / 100 serials
        val config = LabelPrintConfig()
        for (count in listOf(1, 10, 50, 100)) {
            runBench("streaming_labels_pdf_${count}_serials", warmup = 0, iterations = if (count <= 10) 3 else 2) {
                runBlocking {
                    val out = PrintUtil.createMultiLabelPdfFileStreamingAsync(
                        context = app,
                        pageCount = count,
                        filenamePrefix = "after_stream_$count",
                        alignment = LabelVerticalAlignment.CENTER
                    ) { idx ->
                        val raw = GoldBarcodeUtil.generateLabelByConfig(
                            itemTitle = "سکه پارسیان ۱ گرمی",
                            barcode = "CP-404-${idx + 1}",
                            weight = 1.0,
                            carat = 18,
                            wagePercent = 4.0,
                            accessories = "",
                            storeName = "گالری طلای زرنگار",
                            config = config
                        )
                        PrintUtil.rotateBitmapAndRecycleSource(raw, 90f)
                    }
                    assertNotNull(out)
                }
            }
        }

        // 30 repeated cycles of 50-item invoice
        val h0 = forceGcAndUsedHeapMb()
        var stressPeak = h0
        val sT0 = System.nanoTime()
        repeat(30) {
            val f = PdfExportHelper.buildSalesInvoicePdfFileAsync(app, inv50)
            assertNotNull(f)
            stressPeak = maxOf(stressPeak, usedHeapMb())
        }
        val stressMs = (System.nanoTime() - sT0) / 1_000_000.0
        val stressGc = forceGcAndUsedHeapMb()
        println(
            String.format(
                Locale.US,
                "PHASE4_AFTER_STRESS | async_invoice_50items_30_cycles | total=%.1fms | heap0=%.1fM peak=%.1fM gc=%.1fM | openDocs=%d",
                stressMs, h0, stressPeak, stressGc, TestPdfDocumentShadow.openDocumentsCount.get()
            )
        )
        assertEquals(0, TestPdfDocumentShadow.openDocumentsCount.get())

        // PERF-11 image benchmarks: 100 / 500 / 1000 unique 1024x768 WebPs
        val uniqueRefs = ArrayList<String>(1000)
        val bmp = Bitmap.createBitmap(1024, 768, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        try {
            val baos = ByteArrayOutputStream(32 * 1024)
            for (i in 0 until 1000) {
                canvas.drawColor(Color.rgb((i * 37) % 256, (i * 73) % 256, (i * 131) % 256))
                paint.color = Color.rgb((i * 19) % 256, 200, (i * 53) % 256)
                canvas.drawRect((i % 700).toFloat(), (i % 500).toFloat(), (i % 700) + 220f, (i % 500) + 180f, paint)
                baos.reset()
                bmp.compress(ProductImageStorage.webpLossyFormat(), 50, baos)
                val ref = ProductImageStorage.saveWebpBytesContentAddressed(
                    context = app,
                    webpBytes = baos.toByteArray(),
                    createThumbnail = i >= 100
                )
                uniqueRefs.add(ref)
            }
        } finally {
            bmp.recycle()
        }

        for (scale in listOf(100, 500, 1000)) {
            val subset = uniqueRefs.take(scale)
            // Warm cache via Dispatchers.IO once
            for (ref in subset) {
                assertNotNull(ProductImageStorage.resolveDisplayModelAsync(app, ref, preferThumbnail = true))
            }
            // Benchmark pure-memory Main-Thread peek (zero disk I/O!)
            runBench("image_main_peek_cached_${scale}", warmup = 1, iterations = 5) {
                var hits = 0
                for (ref in subset) {
                    if (ProductImageStorage.peekCachedDisplayModel(ref, preferThumbnail = true) != null) {
                        hits++
                    }
                }
                assertEquals(minOf(scale, 512), hits)
            }
            // Benchmark IO resolution
            runBench("image_resolve_async_${scale}", warmup = 1, iterations = 5) {
                runBlocking {
                    var found = 0
                    for (ref in subset) {
                        if (ProductImageStorage.resolveDisplayModelAsync(app, ref, preferThumbnail = true) != null) {
                            found++
                        }
                    }
                    assertEquals(scale, found)
                }
            }
        }

        // Lazy thumbnail generation (100 unique missing thumbnails)
        val missing100 = uniqueRefs.take(100)
        val ih0 = forceGcAndUsedHeapMb()
        var iPeak = ih0
        val it0 = System.nanoTime()
        for (ref in missing100) {
            val t = ProductImageStorage.ensureThumbnailExistsAsync(app, ref)
            assertNotNull(t)
            iPeak = maxOf(iPeak, usedHeapMb())
        }
        val thumb100Ms = (System.nanoTime() - it0) / 1_000_000.0
        val iPostGc = forceGcAndUsedHeapMb()
        println(
            String.format(
                Locale.US,
                "PHASE4_AFTER_IMG_THUMB | ensureThumbAsync_100_unique | total=%.1fms | avg=%.2fms | heap0=%.1fM peak=%.1fM gc=%.1fM",
                thumb100Ms, thumb100Ms / 100.0, ih0, iPeak, iPostGc
            )
        )

        // 16 parallel requests for the SAME missing thumbnail -> coalesced to 1 decode!
        val targetRef = uniqueRefs[0]
        assertTrue(ProductImageStorage.resolveThumbnailFile(app, targetRef)!!.delete())
        ProductImageStorage.resetImageMetricsForTest()
        val cStart = System.nanoTime()
        val parallelRes = (1..16).map {
            async(Dispatchers.IO) {
                ProductImageStorage.ensureThumbnailExistsAsync(app, targetRef)
            }
        }.awaitAll()
        val cMs = (System.nanoTime() - cStart) / 1_000_000.0
        val genCount = ProductImageStorage.thumbnailGenerationCount.get()
        println(
            String.format(
                Locale.US,
                "PHASE4_AFTER_IMG_COALESCING | 16_parallel_same_thumb | total=%.2fms | nonNull=%d/16 | actualDecodes=%d",
                cMs, parallelRes.count { it != null }, genCount
            )
        )
        assertEquals(16, parallelRes.count { it != null })
        assertEquals(1, genCount)
    }
}
