package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.ZipBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.SalesDetailedReportSummary
import com.example.data.util.InvoiceMutationOutcome
import com.example.data.util.InvoicePaymentLogic
import com.example.data.util.ProductImageStorage
import com.example.ui.components.GoldBalanceAndProfitModalDialog
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.ProductImageViewerDialog
import com.example.ui.components.calculateGoldBalance
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

/**
 * تست‌های استرس حافظه (JVM Heap)، پایداری و باز و بسته کردن مکرر صفحات کلیدی برای ممیزی عملکرد زرنگار.
 *
 * هشدار روش‌شناختی: اعداد حافظه ثبت‌شده مربوط به JVM Heap در محیط Robolectric هستند و معادل
 * Native Heap / Android Graphics Memory (PSS/RSS) روی دستگاه واقعی اندروید نیستند.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarMemoryAndStressAuditTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var isolatedDb: AppDatabase
    private lateinit var isolatedDbName: String

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        isolatedDbName = "stress_audit_${UUID.randomUUID()}.db"
        isolatedDb = Room.databaseBuilder(app, AppDatabase::class.java, isolatedDbName)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        isolatedDb.close()
        app.deleteDatabase(isolatedDbName)
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getStagingRootDir(app).deleteRecursively()
        File(app.cacheDir, "stress_audit_tmp").deleteRecursively()
        File(app.cacheDir, "pdf_reports").deleteRecursively()
        File(app.cacheDir, "backups").deleteRecursively()
    }

    private fun usedHeapMb(): Double {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    }

    private fun forceGcAndMeasureMb(): Double {
        System.gc()
        Thread.sleep(40)
        System.gc()
        Thread.sleep(40)
        return usedHeapMb()
    }

    private fun logHeapAndLatency(
        label: String,
        cycles: Int,
        samplesMs: DoubleArray,
        initialMb: Double,
        peakMb: Double,
        afterGcMb: Double
    ) {
        samplesMs.sort()
        val median = samplesMs[samplesMs.size / 2]
        val p95 = samplesMs[(ceil(samplesMs.size * 0.95).toInt() - 1).coerceIn(0, samplesMs.size - 1)]
        val max = samplesMs[samplesMs.size - 1]
        println(
            String.format(
                Locale.US,
                "STRESS_METRIC | %-40s | cycles=%3d | median=%7.2f ms | p95=%7.2f ms | max=%7.2f ms | heapInit=%6.1f MB | heapPeak=%6.1f MB | heapPostGC=%6.1f MB | retainedDelta=%+5.1f MB",
                label,
                cycles,
                median,
                p95,
                max,
                initialMb,
                peakMb,
                afterGcMb,
                afterGcMb - initialMb
            )
        )
    }

    private fun sampleInvoice(index: Int): SalesInvoiceEntity {
        val item = InvoiceGoldItem(
            id = "ZN-${String.format(Locale.US, "%06d", index)}_1",
            title = "النگو نمونه $index",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 4.2,
            stoneDeduction = 0.0,
            netWeight = 4.2,
            pricePerGram = 6_200_000L,
            wagePercent = 10.0,
            wageAmount = 2_604_000L,
            profitPercent = 7.0,
            profitAmount = 2_005_080L,
            taxPercent = 9.0,
            taxAmount = 414_817L,
            finalPrice = 31_063_897L,
            barcode = String.format(Locale.US, "ZN-%06d", index),
            count = 1
        )
        val installments = listOf(
            InvoiceInstallment(id = "s_${index}_1", installmentNumber = 1, amount = 10_000_000L, dueDateShamsi = "1404/02/01", isPaid = false),
            InvoiceInstallment(id = "s_${index}_2", installmentNumber = 2, amount = 11_063_897L, dueDateShamsi = "1404/03/01", isPaid = false)
        )
        return SalesInvoiceEntity(
            id = index.toLong(),
            invoiceNumber = "STRESS-$index",
            dateShamsi = "1403/11/15",
            timestamp = 1_735_000_000_000L + index * 10_000L,
            customerId = 1L,
            customerName = "مشتری استرس $index",
            customerPhone = String.format(Locale.US, "0912%07d", index),
            itemTitle = item.title,
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 4.2,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 4.2,
            pricePerGram = 6_200_000L,
            wagePercent = 10.0,
            wageAmount = item.wageAmount,
            profitPercent = 7.0,
            profitAmount = item.profitAmount,
            taxPercent = 9.0,
            taxAmount = item.taxAmount,
            finalPrice = item.finalPrice,
            paymentMethod = "INSTALLMENT",
            paidAmount = 10_000_000L,
            remainingAmount = 21_063_897L,
            isSettled = false,
            dueDateShamsi = "1404/02/01",
            dueTimestamp = 1_745_000_000_000L,
            itemsJson = InvoiceGoldItem.listToJson(listOf(item)),
            installmentsJson = InvoiceInstallment.listToJson(installments),
            invoiceType = "SELL"
        )
    }

    private fun createDistinctWebpBytes(seed: Int, width: Int, height: Int): ByteArray {
        val pixels = IntArray(width * height)
        val baseR = (seed * 31 + 50) % 256
        val baseG = (seed * 67 + 90) % 256
        val baseB = (seed * 97 + 130) % 256
        pixels.fill(Color.rgb(baseR, baseG, baseB))
        for (y in 0 until height step 4) {
            val rowOff = y * width
            for (x in 0 until width step 4) {
                pixels[rowOff + x] = Color.rgb((baseR + x + seed) and 0xFF, (baseG + y + seed * 3) and 0xFF, (baseB + x + y) and 0xFF)
            }
        }
        val bmp = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        val baos = ByteArrayOutputStream()
        bmp.compress(ProductImageStorage.webpLossyFormat(), 82, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    @Test
    fun stress01_composeDialogsOpenClose40Cycles() {
        val savedImg = ProductImageStorage.saveWebpBytesContentAddressed(
            app,
            createDistinctWebpBytes(seed = 77, width = 512, height = 384),
            createThumbnail = true
        )
        val invoicesForDialog = (1..120).map { sampleInvoice(it) }

        var openViewer by mutableStateOf(false)
        var openBalance by mutableStateOf(false)
        var cycleTick by mutableIntStateOf(0)

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                if (openViewer) {
                    ProductImageViewerDialog(
                        imageRef = savedImg,
                        title = "تصویر تست استرس #$cycleTick",
                        subtitle = "ZN-000077",
                        onDismiss = { openViewer = false }
                    )
                }
                if (openBalance) {
                    GoldBalanceAndProfitModalDialog(
                        allInvoices = invoicesForDialog,
                        fallback18kMarketPrice = 6_200_000L + cycleTick * 100L,
                        onDismiss = { openBalance = false }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val cycles = 40
        val initHeap = forceGcAndMeasureMb()
        var peakHeap = initHeap
        val samples = DoubleArray(cycles)

        for (i in 0 until cycles) {
            val s = System.nanoTime()
            cycleTick = i + 1
            openViewer = true
            composeTestRule.waitForIdle()
            openViewer = false
            composeTestRule.waitForIdle()

            openBalance = true
            composeTestRule.waitForIdle()
            openBalance = false
            composeTestRule.waitForIdle()

            samples[i] = (System.nanoTime() - s) / 1_000_000.0
            val cur = usedHeapMb()
            if (cur > peakHeap) peakHeap = cur
        }
        val postGc = forceGcAndMeasureMb()
        logHeapAndLatency("Compose.openClose(ImageViewer+Balance)", cycles, samples, initHeap, peakHeap, postGc)
        assertTrue(samples.all { it >= 0.0 })
    }

    @Test
    fun stress02_repeatedFinancialCalculations500x() {
        val batch = (1..200).map { sampleInvoice(it) }
        val sampleInv = batch.first()
        val firstInstId = InvoiceInstallment.listFromJson(sampleInv.installmentsJson).first().id

        val cycles = 500
        val initHeap = forceGcAndMeasureMb()
        var peakHeap = initHeap
        val samples = DoubleArray(cycles)

        for (i in 0 until cycles) {
            val s = System.nanoTime()
            val summary = SalesDetailedReportSummary.calculate(batch, includeWageInProfit = (i % 2 == 0))
            val bal = calculateGoldBalance(batch, includeWageInProfit = (i % 2 == 0))
            val payRes = InvoicePaymentLogic.applySingleInstallmentPayment(
                invoice = sampleInv,
                installmentId = firstInstId,
                paymentMethod = "POS",
                bankAccountInfo = "کارتخوان",
                todayShamsi = "1404/01/20",
                nowTs = 1_745_000_000_000L
            )
            assertTrue(summary.totalCount == 200 && bal.totalRevenue > 0L && payRes is InvoiceMutationOutcome.Success)
            samples[i] = (System.nanoTime() - s) / 1_000_000.0
            if (i % 25 == 0) {
                val cur = usedHeapMb()
                if (cur > peakHeap) peakHeap = cur
            }
        }
        val postGc = forceGcAndMeasureMb()
        logHeapAndLatency("FinancialCalc(Summary+Balance+Pay)", cycles, samples, initHeap, peakHeap, postGc)
    }

    @Test
    fun stress03_sequentialInvoiceInserts200xAndHeavySearches100x() = runBlocking {
        // Seed 2,000 items & 1,000 customers for heavy search stress
        val baseItems = (1..2_000).map { idx ->
            GoldItemEntity(
                id = idx.toLong(),
                barcode = String.format(Locale.US, "ST-%06d", idx),
                title = "انگشتر استرس $idx",
                weight = 3.5,
                netWeight = 3.5
            )
        }
        val baseCustomers = (1..1_000).map { idx ->
            CustomerEntity(
                id = idx.toLong(),
                name = "مشتری $idx",
                phone = String.format(Locale.US, "0913%07d", idx)
            )
        }
        isolatedDb.withTransaction {
            isolatedDb.inventoryDao().insertItems(baseItems)
            isolatedDb.customerDao().insertCustomers(baseCustomers)
        }

        // الف: ۲۰۰ ثبت فاکتور متوالی
        val insertCycles = 200
        val initHeap1 = forceGcAndMeasureMb()
        var peakHeap1 = initHeap1
        val insertSamples = DoubleArray(insertCycles)
        for (i in 0 until insertCycles) {
            val inv = sampleInvoice(i + 1).copy(id = 0L, invoiceNumber = "SEQ-${i + 1}")
            val s = System.nanoTime()
            isolatedDb.withTransaction {
                val id = isolatedDb.salesInvoiceDao().insertInvoice(inv)
                assertTrue(id > 0L)
            }
            insertSamples[i] = (System.nanoTime() - s) / 1_000_000.0
            if (i % 20 == 0) {
                val cur = usedHeapMb()
                if (cur > peakHeap1) peakHeap1 = cur
            }
        }
        val postGc1 = forceGcAndMeasureMb()
        logHeapAndLatency("DB.sequentialInvoiceInserts", insertCycles, insertSamples, initHeap1, peakHeap1, postGc1)

        // ب: ۱۰۰ جستجوی سنگین متوالی
        val searchCycles = 100
        val initHeap2 = forceGcAndMeasureMb()
        var peakHeap2 = initHeap2
        val searchSamples = DoubleArray(searchCycles)
        for (i in 0 until searchCycles) {
            val s = System.nanoTime()
            val item = isolatedDb.inventoryDao().getItemByBarcode(String.format(Locale.US, "ST-%06d", (i % 1999) + 1))
            val invs = isolatedDb.salesInvoiceDao().searchInvoices("SEQ-${(i % 199) + 1}").first()
            val cust = isolatedDb.customerDao().getCustomerByPhone(String.format(Locale.US, "0913%07d", (i % 999) + 1))
            assertNotNull(item)
            assertTrue(invs.isNotEmpty())
            assertNotNull(cust)
            searchSamples[i] = (System.nanoTime() - s) / 1_000_000.0
            if (i % 10 == 0) {
                val cur = usedHeapMb()
                if (cur > peakHeap2) peakHeap2 = cur
            }
        }
        val postGc2 = forceGcAndMeasureMb()
        logHeapAndLatency("DB.heavySearches(Barcode+Inv+Cust)", searchCycles, searchSamples, initHeap2, peakHeap2, postGc2)
    }

    @Test
    fun stress04_repeatedImageDecode50xAndPdfGeneration30x() {
        // الف: ۵۰ بار Decode/Close تصویر 1024x768 و Thumbnail
        val saved = ProductImageStorage.saveWebpBytesContentAddressed(
            app,
            createDistinctWebpBytes(seed = 505, width = 1024, height = 768),
            createThumbnail = true
        )
        val origFile = ProductImageStorage.resolveOriginalFile(app, saved)!!
        val thumbFile = ProductImageStorage.resolveThumbnailFile(app, saved)!!

        val imgCycles = 50
        val initHeap1 = forceGcAndMeasureMb()
        var peakHeap1 = initHeap1
        val imgSamples = DoubleArray(imgCycles)
        for (i in 0 until imgCycles) {
            val s = System.nanoTime()
            val tBmp = BitmapFactory.decodeFile(thumbFile.absolutePath)
            val oBmp = BitmapFactory.decodeFile(origFile.absolutePath)
            assertNotNull(tBmp)
            assertNotNull(oBmp)
            val cur = usedHeapMb()
            if (cur > peakHeap1) peakHeap1 = cur
            tBmp.recycle()
            oBmp.recycle()
            imgSamples[i] = (System.nanoTime() - s) / 1_000_000.0
        }
        val postGc1 = forceGcAndMeasureMb()
        logHeapAndLatency("Image.decodeAndRecycle(1024+192)", imgCycles, imgSamples, initHeap1, peakHeap1, postGc1)

        // ب: ۳۰ بار Decode متوالی منابع گرافیکی PDF (مشابه drawBottomCornerFlowers) و نگارش گزارش در cacheDir
        // (PdfDocument بومی در Robolectric SDK 36 غیرفعال است؛ این آزمون هزینه Decode + انباشت فایل کش را اندازه می‌گیرد)
        val reportCacheDir = File(app.cacheDir, "stress_audit_tmp/pdf_reports_sim").apply {
            deleteRecursively()
            mkdirs()
        }
        val pdfCycles = 30
        val initHeap2 = forceGcAndMeasureMb()
        var peakHeap2 = initHeap2
        val pdfSamples = DoubleArray(pdfCycles)
        for (i in 0 until pdfCycles) {
            val inv = sampleInvoice(i + 1)
            val s = System.nanoTime()
            val leftBmp = BitmapFactory.decodeResource(app.resources, R.drawable.invoice_corner_left)
                ?: BitmapFactory.decodeResource(app.resources, R.drawable.flower_corner_gold)
            val rightBmp = BitmapFactory.decodeResource(app.resources, R.drawable.invoice_corner_right)
            val flowerBmp = BitmapFactory.decodeResource(app.resources, R.drawable.flower_corner_gold)
            val parsedItems = InvoiceGoldItem.listFromJson(inv.itemsJson)
            val parsedInst = InvoiceInstallment.listFromJson(inv.installmentsJson)
            val outFile = File(reportCacheDir, "invoice_${inv.invoiceNumber}_${i}.bin")
            outFile.writeText("${inv.invoiceNumber}|${parsedItems.size}|${parsedInst.size}|${inv.finalPrice}")
            assertTrue(outFile.length() > 0L)
            leftBmp?.recycle()
            rightBmp?.recycle()
            flowerBmp?.recycle()
            pdfSamples[i] = (System.nanoTime() - s) / 1_000_000.0
            val cur = usedHeapMb()
            if (cur > peakHeap2) peakHeap2 = cur
        }
        val postGc2 = forceGcAndMeasureMb()
        val accumulatedFiles = reportCacheDir.listFiles()?.size ?: 0
        val accumulatedBytes = reportCacheDir.listFiles()?.sumOf { it.length() } ?: 0L
        logHeapAndLatency("PDF.syncBitmapDecode+Parse(30x)", pdfCycles, pdfSamples, initHeap2, peakHeap2, postGc2)
        println("STRESS_CACHE | simulated_report_files=$accumulatedFiles | totalBytes=$accumulatedBytes")
        assertEquals(pdfCycles, accumulatedFiles)
    }

    @Test
    fun stress05_repeatedBackupAndRestoreCycles5x() = runBlocking {
        val customers = (1..150).map { i ->
            CustomerEntity(id = i.toLong(), name = "مشتری بکاپ $i", phone = String.format(Locale.US, "0914%07d", i))
        }
        val imgRefs: List<String> = (1..10).map { i ->
            ProductImageStorage.saveWebpBytesContentAddressed(
                app,
                createDistinctWebpBytes(seed = 800 + i, width = 256, height = 192),
                createThumbnail = true
            )
        }
        val items = (1..150).map { i ->
            GoldItemEntity(
                id = i.toLong(),
                barcode = String.format(Locale.US, "BK-%05d", i),
                title = "کالا بکاپ $i",
                weight = 3.0,
                netWeight = 3.0,
                imageUri = imgRefs[i % imgRefs.size]
            )
        }
        val invoices = (1..300).map { i -> sampleInvoice(i) }

        val tmpDir = File(app.cacheDir, "stress_audit_tmp/backup").apply { mkdirs() }
        val cycles = 5
        val initHeap = forceGcAndMeasureMb()
        var peakHeap = initHeap
        val samples = DoubleArray(cycles)

        for (i in 0 until cycles) {
            val s = System.nanoTime()
            val outZip = File(tmpDir, "cycle_$i.zip")
            val exported = ZipBackupManager.exportZipBackupToFile(
                context = app,
                customers = customers,
                invoices = invoices,
                inventory = items,
                outputFile = outZip
            )
            val inspected = ZipBackupManager.inspectBackupFile(app, exported.zipFile).getOrThrow()
            assertEquals(300, inspected.payload.invoices.size)
            assertEquals(150, inspected.payload.inventory.size)
            if (inspected is ZipBackupManager.InspectedBackup.ZipBackup) {
                inspected.cleanupStaging()
            }
            outZip.delete()
            samples[i] = (System.nanoTime() - s) / 1_000_000.0
            val cur = usedHeapMb()
            if (cur > peakHeap) peakHeap = cur
        }
        val postGc = forceGcAndMeasureMb()
        logHeapAndLatency("Backup+RestoreInspect(300inv+10img)", cycles, samples, initHeap, peakHeap, postGc)
    }
}
