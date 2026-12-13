package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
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
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryReportUtil
import com.example.data.util.PrintUtil
import com.example.data.util.ProductImageStorage
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.calculateGoldBalance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.Random
import kotlin.math.ceil

/**
 * بنچمارک و ثبت Baseline واقعی مرحله چهارم (PERF-04 / PERF-11 / PERF-18)
 * با دیتاست قطعی (Seed=40404) جهت مقایسه دقیق قبل و بعد از بهینه‌سازی.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [TestPdfDocumentShadow::class])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase4BaselineBenchmarkTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        TestPdfDocumentShadow.resetCounters()
        cleanExportDirs()
    }

    @After
    fun tearDown() {
        cleanExportDirs()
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

    private fun inspectPdfFile(file: File?): Triple<Long, Int, String> {
        if (file == null || !file.exists()) return Triple(0L, 0, "MISSING")
        val bytes = file.readBytes()
        val raw = String(bytes, Charsets.ISO_8859_1)
        val hasPdfHeader = raw.startsWith("%PDF-")
        val pageMatches = Regex("/Type\\s*/Page\\b(?!s)").findAll(raw).count()
        val mediaBox = Regex("/MediaBox\\s*\\[[^\\]]+\\]").find(raw)?.value ?: "NONE"
        val firstHash = TestPdfDocumentShadow.lastWrittenPages.firstOrNull()?.pixelSha256?.take(12) ?: "none"
        val lastHash = TestPdfDocumentShadow.lastWrittenPages.lastOrNull()?.pixelSha256?.take(12) ?: "none"
        return Triple(bytes.size.toLong(), pageMatches, "hdr=$hasPdfHeader|$mediaBox|p1=$firstHash|pN=$lastHash")
    }

    private fun newestFileIn(dirName: String, suffix: String? = null): File? {
        val dir = File(app.cacheDir, dirName)
        if (!dir.exists()) return null
        return dir.listFiles()
            ?.filter { it.isFile && (suffix == null || it.name.endsWith(suffix)) }
            ?.maxByOrNull { it.lastModified() }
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
                "PHASE4_BENCH | %-40s | warm=%d N=%d | cold=%7.2fms | med=%7.2fms | p95=%7.2fms | max=%7.2fms | heap0=%5.1fM peak=%5.1fM gc=%5.1fM",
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

    @Test
    fun t01_baseline_pdfAndExcel_allCorePaths() {
        val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0)
        println(String.format(Locale.US, "PHASE4_ENV | maxJvmHeap=%.1f MiB | mode=BEFORE_BASELINE", maxHeapMb))

        // 1. Sales Invoices (1, 10, 50 items, installment, partial/full return, buy)
        val inv1 = buildSalesInvoice(1, 1)
        val inv10 = buildSalesInvoice(2, 10)
        val inv50 = buildSalesInvoice(3, 50)
        val invInst = buildSalesInvoice(4, 5, installmentCount = 6)
        val invPartialRet = buildSalesInvoice(5, 4, partialReturn = true)
        val invFullRet = buildSalesInvoice(6, 3, fullReturn = true)
        val invBuy = buildSalesInvoice(7, 4, invoiceType = "BUY")

        var lastFile: File? = null
        runBench("sales_invoice_pdf_1_item") { lastFile = PdfExportHelper.buildSalesInvoicePdfFile(app, inv1) }
        val (s1, p1, m1) = inspectPdfFile(lastFile)
        println("PHASE4_DOC | sales_invoice_1 | bytes=$s1 | pages=$p1 | $m1")
        assertNotNull(lastFile); assertTrue(s1 > 0)

        runBench("sales_invoice_pdf_10_items") { lastFile = PdfExportHelper.buildSalesInvoicePdfFile(app, inv10) }
        val (s10, p10, m10) = inspectPdfFile(lastFile)
        println("PHASE4_DOC | sales_invoice_10 | bytes=$s10 | pages=$p10 | $m10")
        assertNotNull(lastFile); assertTrue(s10 > 0)

        runBench("sales_invoice_pdf_50_items") { lastFile = PdfExportHelper.buildSalesInvoicePdfFile(app, inv50) }
        val (s50, p50, m50) = inspectPdfFile(lastFile)
        println("PHASE4_DOC | sales_invoice_50 | bytes=$s50 | pages=$p50 | $m50")
        assertNotNull(lastFile); assertTrue(s50 > 0)

        runBench("sales_invoice_pdf_installments") { lastFile = PdfExportHelper.buildSalesInvoicePdfFile(app, invInst) }
        println("PHASE4_DOC | sales_invoice_inst | ${inspectPdfFile(lastFile)}")

        runBench("sales_invoice_pdf_partial_return") { lastFile = PdfExportHelper.buildSalesInvoicePdfFile(app, invPartialRet) }
        println("PHASE4_DOC | sales_invoice_part_ret | ${inspectPdfFile(lastFile)}")

        runBench("sales_invoice_pdf_full_return") { lastFile = PdfExportHelper.buildSalesInvoicePdfFile(app, invFullRet) }
        println("PHASE4_DOC | sales_invoice_full_ret | ${inspectPdfFile(lastFile)}")

        runBench("buy_invoice_pdf_4_items") { lastFile = PdfExportHelper.buildSalesInvoicePdfFile(app, invBuy) }
        println("PHASE4_DOC | buy_invoice_4 | ${inspectPdfFile(lastFile)}")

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
        runBench("refund_receipt_pdf") { lastFile = PdfExportHelper.buildRefundReceiptPdfFile(app, receipt) }
        println("PHASE4_DOC | refund_receipt | ${inspectPdfFile(lastFile)}")
        assertNotNull(lastFile)

        // 3. Sales Report PDF & Excel (500 and 5000)
        val invoices500 = (1..500).map { buildSalesInvoice(100L + it, 1) }
        val invoices5000 = (1..5000).map { buildSalesInvoice(1000L + it, 1) }

        runBench("sales_report_pdf_500", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareSalesReportPdf(app, invoices500, "گزارش ۵۰۰ فاکتور")
        }
        val srPdf500 = newestFileIn("pdf_reports", ".pdf")
        println("PHASE4_DOC | sales_report_pdf_500 | ${inspectPdfFile(srPdf500)}")

        runBench("sales_report_excel_500", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareSalesReportExcel(app, invoices500, "گزارش ۵۰۰ فاکتور")
        }
        val srXls500 = newestFileIn("excel_reports", ".xls")
        println("PHASE4_DOC | sales_report_excel_500 | bytes=${srXls500?.length() ?: 0} | sha=${srXls500?.let { sha256Hex(it.readBytes()).take(16) }}")

        runBench("sales_report_pdf_5000", warmup = 0, iterations = 2) {
            PdfExportHelper.generateAndShareSalesReportPdf(app, invoices5000, "گزارش ۵۰۰۰ فاکتور")
        }
        val srPdf5000 = newestFileIn("pdf_reports", ".pdf")
        println("PHASE4_DOC | sales_report_pdf_5000 | ${inspectPdfFile(srPdf5000)}")

        runBench("sales_report_excel_5000", warmup = 0, iterations = 2) {
            PdfExportHelper.generateAndShareSalesReportExcel(app, invoices5000, "گزارش ۵۰۰۰ فاکتور")
        }
        val srXls5000 = newestFileIn("excel_reports", ".xls")
        println("PHASE4_DOC | sales_report_excel_5000 | bytes=${srXls5000?.length() ?: 0}")

        // 4. Gold Balance PDF & Excel (Light=50, Medium=500, Heavy=5000)
        val inv50List = invoices500.take(50)
        val calcLight = calculateGoldBalance(invoices = inv50List, includeWageInProfit = true, fallback18kMarketPrice = 6_500_000L)
        val calcMed = calculateGoldBalance(invoices = invoices500, includeWageInProfit = true, fallback18kMarketPrice = 6_500_000L)
        val calcHeavy = calculateGoldBalance(invoices = invoices5000, includeWageInProfit = true, fallback18kMarketPrice = 6_500_000L)

        runBench("gold_balance_pdf_light_50", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareGoldBalancePdf(app, inv50List, calcLight, "ترازنامه سبک")
        }
        runBench("gold_balance_excel_light_50", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareGoldBalanceExcel(app, inv50List, calcLight, "ترازنامه سبک")
        }
        val gbCsvLight = newestFileIn("excel_reports", ".csv")
        println("PHASE4_DOC | gold_balance_csv_50 | bytes=${gbCsvLight?.length() ?: 0} | sha=${gbCsvLight?.let { sha256Hex(it.readBytes()).take(16) }}")

        runBench("gold_balance_pdf_medium_500", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareGoldBalancePdf(app, invoices500, calcMed, "ترازنامه متوسط")
        }
        runBench("gold_balance_excel_medium_500", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareGoldBalanceExcel(app, invoices500, calcMed, "ترازنامه متوسط")
        }

        runBench("gold_balance_pdf_heavy_5000", warmup = 0, iterations = 2) {
            PdfExportHelper.generateAndShareGoldBalancePdf(app, invoices5000, calcHeavy, "ترازنامه سنگین")
        }
        runBench("gold_balance_excel_heavy_5000", warmup = 0, iterations = 2) {
            PdfExportHelper.generateAndShareGoldBalanceExcel(app, invoices5000, calcHeavy, "ترازنامه سنگین")
        }

        // 5. Inventory & Audit Reports
        val inventory500 = buildInventoryItems(500)
        runBench("inventory_report_pdf_500", warmup = 1, iterations = 3) {
            lastFile = InventoryReportUtil.exportToPdf(app, inventory500, "1404/02/15")
        }
        println("PHASE4_DOC | inventory_pdf_500 | ${inspectPdfFile(lastFile)}")

        runBench("inventory_report_csv_500", warmup = 1, iterations = 3) {
            lastFile = InventoryReportUtil.exportToExcelCsv(app, inventory500, "1404/02/15")
        }
        println("PHASE4_DOC | inventory_csv_500 | bytes=${lastFile?.length() ?: 0} | sha=${lastFile?.let { sha256Hex(it.readBytes()).take(16) }}")

        runBench("audit_report_pdf_500", warmup = 1, iterations = 3) {
            lastFile = InventoryReportUtil.exportAuditReportToPdf(
                app, "ویترین", inventory500, inventory500.take(450), inventory500.drop(450), listOf("EXTRA-1", "EXTRA-2"), "1404/02/15"
            )
        }
        println("PHASE4_DOC | audit_pdf_500 | ${inspectPdfFile(lastFile)}")

        // 6. News, Chart, Single Calculation, All Wallet Invoices
        val newsItem = NewsItem(
            id = "N-1",
            title = "تحلیل بازار جهانی طلا و انس",
            content = "متن کامل خبر اقتصادی بازار طلا و سکه در معاملات امروز. ".repeat(40),
            aiAnalysis = "تحلیل کوتاه‌مدت نشان‌دهنده نوسان محدود در کانال مقاومتی است.",
            source = "ecoiran_webtv",
            date = "1404/02/15"
        )
        runBench("news_pdf", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareNewsPdf(app, newsItem)
        }

        val chartPoints = (1..120).map { 6_400_000f + (it * 1500f) + ((it % 7) * 2000f) }
        runBench("chart_pdf", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareChartPdf(
                app, "طلای ۱۸ عیار", "تومان", "1404/02/15", chartPoints, 6_580_000.0, 6_600_000.0, 6_400_000.0
            )
        }

        val calcRes = GoldCalculationResult(
            finalSellPrice = 75_000_000L, finalBuyPrice = 64_000_000L, rawGoldValue = 65_000_000L,
            wageAmount = 6_500_000L, profitAmount = 2_500_000L, taxAmount = 1_000_000L,
            rawGoldPricePerGram = 6_500_000L, weight = 10.0, wagePercent = 10.0, profitPercent = 7.0, taxPercent = 9.0
        )
        runBench("single_calc_pdf", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndSharePdf(app, GoldType.GOLD_18K, 6_500_000L, 10.0, 750, 10.0, 7.0, 9.0, calcRes)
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
        runBench("wallet_all_invoices_pdf_50", warmup = 1, iterations = 3) {
            PdfExportHelper.generateAndShareAllInvoicesPdf(app, walletEntries, emptyList(), 6_500_000L)
        }
    }

    @Test
    fun t02_baseline_labels_and_repeatedCycles() {
        val config = LabelPrintConfig()
        val labelCounts = listOf(1, 10, 50, 100)
        for (count in labelCounts) {
            var outFile: File? = null
            runBench("labels_pdf_${count}_serials", warmup = 0, iterations = if (count <= 10) 3 else 2) {
                val bitmaps = (1..count).map { idx ->
                    val bmp = GoldBarcodeUtil.generateLabelByConfig(
                        itemTitle = "سکه پارسیان ۱ گرمی",
                        barcode = "CP-404-$idx",
                        weight = 1.0,
                        carat = 18,
                        wagePercent = 4.0,
                        accessories = "",
                        storeName = "گالری طلای زرنگار",
                        config = config
                    )
                    PrintUtil.rotateBitmap(bmp, 90f).also { rotated ->
                        if (rotated !== bmp && !bmp.isRecycled) bmp.recycle()
                    }
                }
                outFile = PrintUtil.createMultiLabelPdfFile(
                    context = app,
                    bitmaps = bitmaps,
                    filenamePrefix = "bench_labels_$count",
                    alignment = LabelVerticalAlignment.CENTER
                )
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }
            println("PHASE4_DOC | labels_$count | ${inspectPdfFile(outFile)}")
            assertNotNull(outFile)
        }

        // 30 repeated cycles of 50-item multi-page invoice
        val inv50 = buildSalesInvoice(901, 50)
        val h0 = forceGcAndUsedHeapMb()
        var peak = h0
        val t0 = System.nanoTime()
        repeat(30) {
            val f = PdfExportHelper.buildSalesInvoicePdfFile(app, inv50)
            assertNotNull(f)
            peak = maxOf(peak, usedHeapMb())
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
        val postGc = forceGcAndUsedHeapMb()
        println(
            String.format(
                Locale.US,
                "PHASE4_STRESS | invoice_50items_30_cycles | total=%.1fms | heap0=%.1fM peak=%.1fM gc=%.1fM",
                elapsedMs, h0, peak, postGc
            )
        )
    }

    @Test
    fun t03_baseline_images_100_500_1000_and_concurrentThumbnails() = runBlocking {
        val uniqueRefs = ArrayList<String>(1000)
        val genStart = System.nanoTime()
        val bmp = Bitmap.createBitmap(1024, 768, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        // Generate 1000 unique 1024x768 WebP files directly via ProductImageStorage (no thumbnails initially for first 100)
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
                    createThumbnail = i >= 100 // first 100 lack thumbnails to benchmark lazy thumbnail generation
                )
                uniqueRefs.add(ref)
            }
        } finally {
            bmp.recycle()
        }
        val genMs = (System.nanoTime() - genStart) / 1_000_000.0
        println(String.format(Locale.US, "PHASE4_IMG_SETUP | created=%d unique 1024x768 WebPs in %.1fms", uniqueRefs.size, genMs))

        // Resolve timing for 100, 500, 1000 images
        for (scale in listOf(100, 500, 1000)) {
            val subset = uniqueRefs.take(scale)
            runBench("image_resolve_display_${scale}", warmup = 1, iterations = 5) {
                var found = 0
                for (ref in subset) {
                    if (ProductImageStorage.resolveDisplayModel(app, ref, preferThumbnail = true) != null) {
                        found++
                    }
                }
                assertTrue(found == scale)
            }
        }

        // Lazy thumbnail generation for 100 unique 1024x768 images
        val missingThumbRefs = uniqueRefs.take(100)
        val h0 = forceGcAndUsedHeapMb()
        var peak = h0
        val t0 = System.nanoTime()
        for (ref in missingThumbRefs) {
            val thumb = ProductImageStorage.ensureThumbnailExists(app, ref)
            assertNotNull(thumb)
            peak = maxOf(peak, usedHeapMb())
        }
        val thumb100Ms = (System.nanoTime() - t0) / 1_000_000.0
        val postGc = forceGcAndUsedHeapMb()
        println(
            String.format(
                Locale.US,
                "PHASE4_IMG_THUMB | ensureThumb_100_unique | total=%.1fms | avg=%.2fms | heap0=%.1fM peak=%.1fM gc=%.1fM",
                thumb100Ms, thumb100Ms / 100.0, h0, peak, postGc
            )
        )

        // Concurrent thumbnail generation for the SAME missing thumbnail (16 concurrent coroutines)
        val targetRef = uniqueRefs[0]
        val thumbFile = ProductImageStorage.resolveThumbnailFile(app, targetRef)
        thumbFile?.delete()
        val cStart = System.nanoTime()
        val results = (1..16).map {
            async(Dispatchers.IO) {
                ProductImageStorage.ensureThumbnailExists(app, targetRef)
            }
        }.awaitAll()
        val cMs = (System.nanoTime() - cStart) / 1_000_000.0
        println(
            String.format(
                Locale.US,
                "PHASE4_IMG_CONCURRENT | 16_parallel_same_thumb | total=%.2fms | nonNull=%d/16",
                cMs, results.count { it != null }
            )
        )
    }
}
