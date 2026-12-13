package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.backup.ZipBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.CalculationEntity
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.ImageCompressorUtil
import com.example.data.util.InventoryReportUtil
import com.example.data.util.InventoryStockChecker
import com.example.data.util.InvoiceMutationOutcome
import com.example.data.util.InvoicePaymentLogic
import com.example.data.util.ProductImageStorage
import com.example.data.model.SalesDetailedReportSummary
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.PersianFormatters
import com.example.ui.components.calculateGoldBalance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

/**
 * مجموعه بنچمارک‌های عملکردی، تحلیل Query Plan دیتابیس و مقیاس‌پذیری (Light / Medium / Heavy)
 * برای ممیزی جامع عملکرد اپلیکیشن زرنگار.
 *
 * تمام تست‌ها از دیتابیس مستقل و پوشه‌های موقت ایزوله استفاده می‌کنند و هیچ تغییری
 * در کد اصلی یا داده‌های کاربر ایجاد نمی‌کنند.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPerformanceAuditBenchmarkTest {

    private lateinit var app: Application
    private lateinit var isolatedDb: AppDatabase
    private lateinit var isolatedDbName: String

    private data class TimingStats(
        val name: String,
        val iterations: Int,
        val coldMs: Double,
        val medianMs: Double,
        val p95Ms: Double,
        val maxMs: Double
    ) {
        fun format(): String = String.format(
            Locale.US,
            "PERF_METRIC | %-46s | N=%2d | cold=%8.2f ms | median=%8.2f ms | p95=%8.2f ms | max=%8.2f ms",
            name, iterations, coldMs, medianMs, p95Ms, maxMs
        )
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        isolatedDbName = "perf_audit_${UUID.randomUUID()}.db"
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
        File(app.cacheDir, "perf_audit_tmp").deleteRecursively()
        File(app.cacheDir, "pdf_reports").deleteRecursively()
        File(app.cacheDir, "backups").deleteRecursively()
    }

    private inline fun measureTiming(
        name: String,
        warmup: Int = 2,
        iterations: Int = 7,
        block: () -> Unit
    ): TimingStats {
        val coldStart = System.nanoTime()
        block()
        val coldMs = (System.nanoTime() - coldStart) / 1_000_000.0

        repeat((warmup - 1).coerceAtLeast(0)) {
            block()
        }

        val samples = DoubleArray(iterations)
        for (i in 0 until iterations) {
            val s = System.nanoTime()
            block()
            samples[i] = (System.nanoTime() - s) / 1_000_000.0
        }
        samples.sort()
        val median = samples[iterations / 2]
        val p95Index = (ceil(iterations * 0.95).toInt() - 1).coerceIn(0, iterations - 1)
        val p95 = samples[p95Index]
        val max = samples[iterations - 1]
        val stats = TimingStats(name, iterations, coldMs, median, p95, max)
        println(stats.format())
        return stats
    }

    private suspend fun seedDataset(
        db: AppDatabase,
        inventoryCount: Int,
        invoiceCount: Int,
        customerCount: Int,
        creditCount: Int,
        chequeCount: Int,
        installmentInvoicesTarget: Int = invoiceCount / 10,
        installmentsPerInvoice: Int = 4
    ) {
        val baseTs = 1_735_000_000_000L
        val categories = arrayOf("النگو", "انگشتر", "دستبند", "زنجیر", "مدال", "گوشواره", "آبشده")
        val locations = arrayOf(
            GoldItemEntity.LOCATION_SHOWCASE,
            GoldItemEntity.LOCATION_SAFE,
            GoldItemEntity.LOCATION_WORKSHOP,
            GoldItemEntity.LOCATION_BACKSTOCK
        )

        val customers = ArrayList<CustomerEntity>(customerCount)
        for (i in 1..customerCount) {
            customers.add(
                CustomerEntity(
                    id = i.toLong(),
                    name = "مشتری نمونه $i",
                    phone = String.format(Locale.US, "0912%07d", i),
                    createdAt = baseTs + i * 1_000L,
                    totalPurchasesCount = (i % 5) + 1,
                    totalPurchasesAmount = 15_000_000L * ((i % 5) + 1)
                )
            )
        }

        val inventory = ArrayList<GoldItemEntity>(inventoryCount)
        for (i in 1..inventoryCount) {
            val status = when {
                i % 10 == 0 -> GoldItemEntity.STATUS_SOLD
                i % 25 == 0 -> GoldItemEntity.STATUS_RETURNED
                else -> GoldItemEntity.STATUS_AVAILABLE
            }
            val weight = 2.5 + (i % 15) * 0.45
            val stone = if (i % 4 == 0) 0.15 else 0.0
            val net = weight - stone
            inventory.add(
                GoldItemEntity(
                    id = i.toLong(),
                    parentId = if (i > 5 && i % 5 == 0) (i - 1).toLong() else 0L,
                    barcode = String.format(Locale.US, "ZN-%06d", i),
                    title = "${categories[i % categories.size]} مدل $i",
                    goldType = "GOLD_18K",
                    weight = weight,
                    carat = 750,
                    stoneWeight = stone,
                    netWeight = net,
                    wagePercent = 8.0 + (i % 6),
                    wageAmount = 0L,
                    purchasePricePerGram = 5_800_000L,
                    status = status,
                    createdAt = baseTs + i * 60_000L,
                    soldTimestamp = if (status == GoldItemEntity.STATUS_SOLD) baseTs + i * 120_000L else 0L,
                    soldInvoiceNumber = if (status == GoldItemEntity.STATUS_SOLD) "INV-${(i % invoiceCount.coerceAtLeast(1)) + 1}" else "",
                    notes = if (i % 3 == 0) "کد کارگاه ${(i % 50) + 1}" else "",
                    profitPercent = 7.0,
                    quantity = 1,
                    location = locations[i % locations.size],
                    isActive = i % 20 != 0
                )
            )
        }

        val invoices = ArrayList<SalesInvoiceEntity>(invoiceCount)
        val installmentCap = installmentInvoicesTarget.coerceAtMost(invoiceCount)
        for (i in 1..invoiceCount) {
            val custIdx = ((i - 1) % customerCount) + 1
            val invIdx = ((i - 1) % inventoryCount) + 1
            val barcode = String.format(Locale.US, "ZN-%06d", invIdx)
            val title = "${categories[invIdx % categories.size]} مدل $invIdx"
            val netW = 3.25
            val pricePerGram = 6_200_000L
            val rawGold = 20_150_000L
            val wage = 2_015_000L
            val profit = 1_551_550L
            val tax = 321_000L
            val finalPrice = rawGold + wage + profit + tax

            val isInstallment = i <= installmentCap
            val isVoided = !isInstallment && (i % 40 == 0)
            val paidAmount = if (isInstallment) 4_037_550L else finalPrice
            val remaining = if (isInstallment) finalPrice - paidAmount else 0L

            val itemObj = InvoiceGoldItem(
                id = "${barcode}_1",
                title = title,
                goldType = GoldType.GOLD_18K,
                carat = 750,
                grossWeight = netW,
                stoneDeduction = 0.0,
                netWeight = netW,
                pricePerGram = pricePerGram,
                wagePercent = 10.0,
                wageAmount = wage,
                profitPercent = 7.0,
                profitAmount = profit,
                taxPercent = 9.0,
                taxAmount = tax,
                finalPrice = finalPrice,
                barcode = barcode,
                count = 1
            )
            val itemsJson = InvoiceGoldItem.listToJson(listOf(itemObj))

            val installmentsJson = if (isInstallment) {
                val perInst = remaining / installmentsPerInvoice
                val lastInst = remaining - perInst * (installmentsPerInvoice - 1)
                val list = (1..installmentsPerInvoice).map { n ->
                    InvoiceInstallment(
                        id = "inst_${i}_$n",
                        installmentNumber = n,
                        amount = if (n == installmentsPerInvoice) lastInst else perInst,
                        dueDateShamsi = "1404/0${(n % 9) + 1}/15",
                        dueTimestamp = baseTs + (i + n * 30L) * 86_400_000L,
                        isPaid = false
                    )
                }
                InvoiceInstallment.listToJson(list)
            } else {
                ""
            }

            invoices.add(
                SalesInvoiceEntity(
                    id = i.toLong(),
                    invoiceNumber = "INV-$i",
                    dateShamsi = "1403/11/${String.format(Locale.US, "%02d", (i % 28) + 1)}",
                    timestamp = baseTs + i * 30_000L,
                    customerId = custIdx.toLong(),
                    customerName = "مشتری نمونه $custIdx",
                    customerPhone = String.format(Locale.US, "0912%07d", custIdx),
                    itemTitle = title,
                    goldType = "GOLD_18K",
                    carat = 750,
                    grossWeight = netW,
                    stoneDeductionWeight = 0.0,
                    netGoldWeight = netW,
                    pricePerGram = pricePerGram,
                    wagePercent = 10.0,
                    wageAmount = wage,
                    profitPercent = 7.0,
                    profitAmount = profit,
                    taxPercent = 9.0,
                    taxAmount = tax,
                    finalPrice = finalPrice,
                    paymentMethod = if (isInstallment) "INSTALLMENT" else "POS",
                    paidAmount = paidAmount,
                    remainingAmount = remaining,
                    isSettled = !isInstallment,
                    dueDateShamsi = if (isInstallment) "1404/02/15" else "",
                    dueTimestamp = if (isInstallment) baseTs + i * 86_400_000L else 0L,
                    itemsJson = itemsJson,
                    installmentsJson = installmentsJson,
                    invoiceType = if (!isInstallment && !isVoided && i % 15 == 0) "BUY" else "SELL",
                    isVoided = isVoided,
                    returnedItemsJson = if (isVoided) itemsJson else ""
                )
            )
        }

        val credits = ArrayList<CustomerCreditEntity>(creditCount)
        for (i in 1..creditCount) {
            val custIdx = ((i - 1) % customerCount) + 1
            credits.add(
                CustomerCreditEntity(
                    id = i.toLong(),
                    customerId = custIdx.toLong(),
                    customerName = "مشتری نمونه $custIdx",
                    customerPhone = String.format(Locale.US, "0912%07d", custIdx),
                    sourceInvoiceId = ((i - 1) % invoiceCount + 1).toLong(),
                    sourceInvoiceNumber = "INV-${(i - 1) % invoiceCount + 1}",
                    sourceDateShamsi = "1403/11/10",
                    sourceTimestamp = baseTs + i * 5_000L,
                    originalAmount = 5_000_000L,
                    originalNetWeight = 0.85,
                    originalPricePerGram = 6_000_000L,
                    status = if (i % 3 == 0) CustomerCreditEntity.STATUS_CONSUMED else CustomerCreditEntity.STATUS_ACTIVE,
                    createdAt = baseTs + i * 5_000L
                )
            )
        }

        val chequeDueDateShamsi = "1404/02/01"
        val chequeDueTs = com.example.data.util.ChequeValidation.computeDueTimestamp(chequeDueDateShamsi)
        val cheques = ArrayList<ChequeEntity>(chequeCount)
        for (i in 1..chequeCount) {
            cheques.add(
                ChequeEntity(
                    id = i.toLong(),
                    type = if (i % 2 == 0) ChequeEntity.TYPE_RECEIVABLE else ChequeEntity.TYPE_PAYABLE,
                    chequeNumber = String.format(Locale.US, "CHQ%013d", i),
                    bankName = "بانک ملت",
                    accountHolder = "مشتری نمونه ${((i - 1) % customerCount) + 1}",
                    amount = 25_000_000L,
                    issueDateShamsi = "1403/10/01",
                    dueDateShamsi = chequeDueDateShamsi,
                    dueTimestamp = chequeDueTs,
                    status = if (i % 4 == 0) ChequeEntity.STATUS_PASSED else ChequeEntity.STATUS_IN_PROGRESS,
                    hasAlarm = i % 4 != 0,
                    createdAt = baseTs + i * 1_000L
                )
            )
        }

        db.withTransaction {
            customers.chunked(1000).forEach { db.customerDao().insertCustomers(it) }
            inventory.chunked(1000).forEach { db.inventoryDao().insertItems(it) }
            invoices.chunked(1000).forEach { db.salesInvoiceDao().insertInvoices(it) }
            credits.chunked(1000).forEach { db.customerCreditDao().insertCredits(it) }
            cheques.chunked(1000).forEach { db.chequeDao().insertCheques(it) }
        }
    }

    @Test
    fun audit01_explainQueryPlanForAllKeyQueries() = runBlocking {
        seedDataset(
            db = isolatedDb,
            inventoryCount = 500,
            invoiceCount = 1_000,
            customerCount = 200,
            creditCount = 200,
            chequeCount = 100
        )
        isolatedDb.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "gold18",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 7_000_000.0,
                conditionType = "ABOVE",
                isEnabled = true,
                isTriggered = false
            )
        )
        isolatedDb.calculationDao().insertCalculation(
            CalculationEntity(
                goldType = "طلای ۱۸ عیار",
                goldPricePerGram = 6_200_000L,
                weight = 5.0,
                carat = 750,
                wagePercent = 8.0,
                profitPercent = 7.0,
                taxPercent = 9.0,
                finalSellPrice = 35_000_000L,
                finalBuyPrice = 30_000_000L,
                profitAmount = 2_000_000L,
                wageAmount = 2_480_000L,
                rawGoldValue = 31_000_000L,
                taxAmount = 400_000L
            )
        )

        val queries = listOf(
            "InventoryDao.getItemByBarcode (COLLATE NOCASE)" to
                "SELECT * FROM inventory WHERE barcode = 'ZN-000250' COLLATE NOCASE LIMIT 1",
            "InventoryDao.getItemByBarcode (EXACT BINARY)" to
                "SELECT * FROM inventory WHERE barcode = 'ZN-000250' LIMIT 1",
            "InventoryDao.findAvailableItemByBarcode" to
                "SELECT * FROM inventory WHERE isActive = 1 AND (barcode = 'ZN-000250' COLLATE NOCASE OR barcode = 'ZN000250' COLLATE NOCASE) ORDER BY CASE WHEN status = 'در حال فروش' THEN 0 WHEN status = 'موجود' THEN 1 ELSE 2 END, quantity DESC, id DESC LIMIT 1",
            "InventoryDao.getAllInventoryFlow" to
                "SELECT * FROM inventory ORDER BY id DESC",
            "InventoryDao.getInventoryByStatusFlow" to
                "SELECT * FROM inventory WHERE status = 'موجود' ORDER BY id DESC",
            "InventoryDao.searchInventoryFlow (LIKE)" to
                "SELECT * FROM inventory WHERE barcode LIKE '%0250%' OR title LIKE '%النگو%' ORDER BY id DESC",
            "InventoryDao.getAvailableCountFlow" to
                "SELECT COALESCE(SUM(quantity), 0) FROM inventory WHERE isActive = 1 AND status = 'موجود' AND quantity > 0",
            "SalesInvoiceDao.getAllInvoices" to
                "SELECT * FROM sales_invoices ORDER BY timestamp DESC",
            "SalesInvoiceDao.getUnsettledInvoices" to
                "SELECT * FROM sales_invoices WHERE isSettled = 0 AND isVoided = 0 ORDER BY dueTimestamp ASC, timestamp DESC",
            "SalesInvoiceDao.getInvoicesByCustomerPhone" to
                "SELECT * FROM sales_invoices WHERE customerPhone = '09120000050' ORDER BY timestamp DESC",
            "SalesInvoiceDao.searchInvoices (LIKE)" to
                "SELECT * FROM sales_invoices WHERE customerName LIKE '%50%' OR customerPhone LIKE '%50%' OR invoiceNumber LIKE '%50%' ORDER BY timestamp DESC",
            "CustomerDao.getCustomerByPhone" to
                "SELECT * FROM customers WHERE phone = '09120000050' LIMIT 1",
            "CustomerDao.searchCustomers (LIKE)" to
                "SELECT * FROM customers WHERE name LIKE '%50%' OR phone LIKE '%50%' ORDER BY name ASC",
            "CustomerCreditDao.getActiveCreditsFlow" to
                "SELECT * FROM customer_credits WHERE status = 'ACTIVE' ORDER BY createdAt DESC, id DESC",
            "ChequeDao.getChequesByTypeFlow" to
                "SELECT * FROM cheques WHERE type = 'دریافتی' ORDER BY dueTimestamp ASC, id DESC",
            "ChequeDao.getActiveAlarmsCheques" to
                "SELECT * FROM cheques WHERE hasAlarm = 1 AND status = 'در جریان'",
            "PriceAlertDao.getActiveAlerts" to
                "SELECT * FROM price_alerts WHERE isEnabled = 1 AND isTriggered = 0",
            "CalculationDao.getAllHistory" to
                "SELECT * FROM calculation_history ORDER BY timestamp DESC"
        )

        val sqldb = isolatedDb.openHelper.readableDatabase
        val plans = mutableMapOf<String, String>()
        println("========== SQLITE EXPLAIN QUERY PLAN ==========")
        for ((label, sql) in queries) {
            val detailLines = mutableListOf<String>()
            sqldb.query("EXPLAIN QUERY PLAN $sql").use { cursor ->
                val detailIdx = cursor.getColumnIndex("detail")
                while (cursor.moveToNext()) {
                    val detail = if (detailIdx >= 0) cursor.getString(detailIdx) else cursor.getString(cursor.columnCount - 1)
                    detailLines.add(detail)
                }
            }
            val joined = detailLines.joinToString(" -> ")
            plans[label] = joined
            println("EXPLAIN_PLAN | %-48s | %s".format(Locale.US, label, joined))
        }

        // اثبات قطعی پس از فاز سوم (نسخه ۳۵ - PERF-02, PERF-06, PERF-16):
        // در Baseline نسخه ۳۴ موارد زیر وارد SCAN یا TEMP B-TREE می‌شدند؛ اکنون باید از ایندکس‌ها استفاده کنند.
        assertTrue(
            "Expected indexed SEARCH for COLLATE NOCASE barcode lookup, got: ${plans["InventoryDao.getItemByBarcode (COLLATE NOCASE)"]}",
            plans["InventoryDao.getItemByBarcode (COLLATE NOCASE)"]!!.contains("SEARCH") &&
                plans["InventoryDao.getItemByBarcode (COLLATE NOCASE)"]!!.contains("index_inventory_barcode")
        )
        assertTrue(
            "Expected indexed SEARCH for exact barcode lookup, got: ${plans["InventoryDao.getItemByBarcode (EXACT BINARY)"]}",
            plans["InventoryDao.getItemByBarcode (EXACT BINARY)"]!!.contains("SEARCH") &&
                plans["InventoryDao.getItemByBarcode (EXACT BINARY)"]!!.contains("index_inventory_barcode")
        )
        assertTrue(
            "Expected SalesInvoiceDao.getAllInvoices to avoid TEMP B-TREE, got: ${plans["SalesInvoiceDao.getAllInvoices"]}",
            !plans["SalesInvoiceDao.getAllInvoices"]!!.contains("TEMP B-TREE") &&
                plans["SalesInvoiceDao.getAllInvoices"]!!.contains("index_sales_invoices_timestamp")
        )
        assertTrue(
            "Expected indexed SEARCH for CustomerDao.getCustomerByPhone, got: ${plans["CustomerDao.getCustomerByPhone"]}",
            plans["CustomerDao.getCustomerByPhone"]!!.contains("SEARCH") &&
                plans["CustomerDao.getCustomerByPhone"]!!.contains("index_customers_phone")
        )
        assertTrue(
            "Expected indexed SEARCH without TEMP B-TREE for CustomerCreditDao.getActiveCreditsFlow, got: ${plans["CustomerCreditDao.getActiveCreditsFlow"]}",
            plans["CustomerCreditDao.getActiveCreditsFlow"]!!.contains("SEARCH") &&
                !plans["CustomerCreditDao.getActiveCreditsFlow"]!!.contains("TEMP B-TREE")
        )
        assertTrue(
            "Expected indexed SEARCH without TEMP B-TREE for ChequeDao.getChequesByTypeFlow, got: ${plans["ChequeDao.getChequesByTypeFlow"]}",
            plans["ChequeDao.getChequesByTypeFlow"]!!.contains("SEARCH") &&
                !plans["ChequeDao.getChequesByTypeFlow"]!!.contains("TEMP B-TREE")
        )
        assertTrue(
            "Expected indexed SEARCH for PriceAlertDao.getActiveAlerts, got: ${plans["PriceAlertDao.getActiveAlerts"]}",
            plans["PriceAlertDao.getActiveAlerts"]!!.contains("SEARCH")
        )
        assertTrue(
            "Expected CalculationDao.getAllHistory to avoid TEMP B-TREE, got: ${plans["CalculationDao.getAllHistory"]}",
            !plans["CalculationDao.getAllHistory"]!!.contains("TEMP B-TREE")
        )
    }

    @Test
    fun audit02_scalabilityLightMediumHeavy() = runBlocking {
        println("========== SCALABILITY BENCHMARK: LIGHT / MEDIUM / HEAVY ==========")

        // ۱. مجموعه داده سبک (Light: 100 items, 500 invoices, 100 customers)
        runTierBenchmark(
            tier = "LIGHT",
            inventoryCount = 100,
            invoiceCount = 500,
            customerCount = 100,
            creditCount = 100,
            chequeCount = 50,
            installmentInvoices = 50,
            runBackupRestore = true,
            runInventoryReport = true,
            runPdfSingle = true
        )

        // ۲. مجموعه داده متوسط (Medium: 1,000 items, 5,000 invoices, 1,000 customers)
        runTierBenchmark(
            tier = "MEDIUM",
            inventoryCount = 1_000,
            invoiceCount = 5_000,
            customerCount = 1_000,
            creditCount = 1_000,
            chequeCount = 500,
            installmentInvoices = 500,
            runBackupRestore = true,
            runInventoryReport = true,
            runPdfSingle = false
        )

        // ۳. مجموعه داده سنگین (Heavy: 10,000 items, 50,000 invoices, 5,000 customers, 10,000 credits, 5,000 cheques, 20,000 installments)
        runTierBenchmark(
            tier = "HEAVY",
            inventoryCount = 10_000,
            invoiceCount = 50_000,
            customerCount = 5_000,
            creditCount = 10_000,
            chequeCount = 5_000,
            installmentInvoices = 5_000, // 5,000 * 4 = 20,000 installments
            runBackupRestore = false, // زیرمجموعه بکاپ Heavy در ادامه با JSON/ZIP جداگانه تست می‌شود تا سقف 64MB/حافظه بررسی شود
            runInventoryReport = false, // O(N*M) روی 10k*50k در زیرمجموعه کنترل‌شده اندازه‌گیری می‌شود
            runPdfSingle = false
        )
    }

    private suspend fun runTierBenchmark(
        tier: String,
        inventoryCount: Int,
        invoiceCount: Int,
        customerCount: Int,
        creditCount: Int,
        chequeCount: Int,
        installmentInvoices: Int,
        runBackupRestore: Boolean,
        runInventoryReport: Boolean,
        runPdfSingle: Boolean
    ) {
        val dbName = "perf_${tier.lowercase(Locale.US)}_${UUID.randomUUID()}.db"
        val tierDb = Room.databaseBuilder(app, AppDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            val seedStart = System.nanoTime()
            seedDataset(
                db = tierDb,
                inventoryCount = inventoryCount,
                invoiceCount = invoiceCount,
                customerCount = customerCount,
                creditCount = creditCount,
                chequeCount = chequeCount,
                installmentInvoicesTarget = installmentInvoices,
                installmentsPerInvoice = 4
            )
            val seedMs = (System.nanoTime() - seedStart) / 1_000_000.0
            println("PERF_TIER | $tier | items=$inventoryCount invoices=$invoiceCount customers=$customerCount credits=$creditCount cheques=$chequeCount installments=${installmentInvoices * 4} | seed=${String.format(Locale.US, "%.1f", seedMs)} ms")

            val iters = if (tier == "HEAVY") 5 else 7
            val warmup = if (tier == "HEAVY") 1 else 2

            // ۱. خواندن کل انبار
            var loadedInventory: List<GoldItemEntity> = emptyList()
            measureTiming("$tier.inventory.getAllInventoryList", warmup, iters) {
                loadedInventory = runBlocking { tierDb.inventoryDao().getAllInventoryList() }
            }
            assertEquals(inventoryCount, loadedInventory.size)

            // ۲. جستجوی SQL انبار و جستجوی بارکد (COLLATE NOCASE)
            val targetBarcode = String.format(Locale.US, "ZN-%06d", inventoryCount - 1)
            measureTiming("$tier.inventory.getItemByBarcode(NOCASE)", warmup, iters) {
                val found = runBlocking { tierDb.inventoryDao().getItemByBarcode(targetBarcode) }
                assertNotNull(found)
            }
            measureTiming("$tier.inventory.searchInventoryFlow(LIKE)", warmup, iters) {
                val res = runBlocking { tierDb.inventoryDao().searchInventoryFlow("مدل ${inventoryCount / 2}").first() }
                assertTrue(res.isNotEmpty())
            }

            // ۳. شبیه‌سازی دقیق فیلتر + دسته‌بندی UI در InventoryBottomSheet روی Main Thread
            measureTiming("$tier.uiSim.inventoryFilterAndGroupBy", warmup, iters) {
                val q = "النگو"
                val filtered = loadedInventory.filter { item ->
                    InventoryStockChecker.isPhysicallyPresent(item) &&
                        (item.title.contains(q, ignoreCase = true) ||
                            item.barcode.contains(q, ignoreCase = true) ||
                            GoldBarcodeUtil.resolveAllBatchBarcodes(item).any { it.contains(q, ignoreCase = true) })
                }
                val grouped = loadedInventory.groupBy { if (it.parentId > 0L) it.parentId else it.id }
                assertTrue(filtered.isNotEmpty() && grouped.isNotEmpty())
            }

            // ۴. جستجوی مشتری (شماره موبایل بدون ایندکس + LIKE)
            val targetPhone = String.format(Locale.US, "0912%07d", customerCount - 1)
            measureTiming("$tier.customer.getCustomerByPhone", warmup, iters) {
                val c = runBlocking { tierDb.customerDao().getCustomerByPhone(targetPhone) }
                assertNotNull(c)
            }
            measureTiming("$tier.customer.searchCustomers(LIKE)", warmup, iters) {
                val cs = runBlocking { tierDb.customerDao().searchCustomers("${customerCount / 2}").first() }
                assertTrue(cs.isNotEmpty())
            }

            // ۵. خواندن و جستجوی فاکتورها
            val heavyListIters = if (tier == "HEAVY") 3 else iters
            var loadedInvoices: List<SalesInvoiceEntity> = emptyList()
            measureTiming("$tier.invoice.getAllInvoicesList(ORDER BY ts)", warmup, heavyListIters) {
                loadedInvoices = runBlocking { tierDb.salesInvoiceDao().getAllInvoicesList() }
            }
            assertEquals(invoiceCount, loadedInvoices.size)

            measureTiming("$tier.invoice.getAllUnsettledInvoicesSync", warmup, iters) {
                val unsettled = runBlocking { tierDb.salesInvoiceDao().getAllUnsettledInvoicesSync() }
                assertEquals(installmentInvoices, unsettled.size)
            }
            measureTiming("$tier.invoice.searchInvoices(LIKE)", warmup, iters) {
                val found = runBlocking { tierDb.salesInvoiceDao().searchInvoices("INV-${invoiceCount - 5}").first() }
                assertTrue(found.isNotEmpty())
            }

            // ۶. ثبت فاکتور جدید + به‌روزرسانی کالا در تراکنش
            var seqCounter = 0L
            measureTiming("$tier.invoice.insertAndUpdateInventoryTx", warmup, iters) {
                seqCounter++
                runBlocking {
                    tierDb.withTransaction {
                        val invId = tierDb.salesInvoiceDao().insertInvoice(
                            loadedInvoices.first().copy(
                                id = 0L,
                                invoiceNumber = "PERF-NEW-$tier-$seqCounter",
                                timestamp = System.currentTimeMillis()
                            )
                        )
                        val sampleItem = loadedInventory.first()
                        tierDb.inventoryDao().updateItem(sampleItem.copy(notes = "perf_$seqCounter"))
                        assertTrue(invId > 0L)
                    }
                }
            }

            // ۷. پرداخت قسط + اعتبارسنجی حسابداری + به‌روزرسانی DB
            val sampleInstInvoice = loadedInvoices.first { it.paymentMethod == "INSTALLMENT" && !it.isSettled }
            val sampleInstId = InvoiceInstallment.listFromJson(sampleInstInvoice.installmentsJson).first().id
            measureTiming("$tier.payment.paySingleInstallment+DB", warmup, iters) {
                val outcome = InvoicePaymentLogic.applySingleInstallmentPayment(
                    invoice = sampleInstInvoice,
                    installmentId = sampleInstId,
                    paymentMethod = "POS",
                    bankAccountInfo = "کارتخوان ۱",
                    todayShamsi = "1404/01/20",
                    nowTs = 1_745_000_000_000L
                )
                assertTrue(outcome is InvoiceMutationOutcome.Success)
                val updated = (outcome as InvoiceMutationOutcome.Success).updatedInvoice
                runBlocking {
                    tierDb.salesInvoiceDao().updateInvoice(updated)
                    // بازگرداندن وضعیت برای تکرار یکسان بنچمارک
                    tierDb.salesInvoiceDao().updateInvoice(sampleInstInvoice)
                }
            }

            // ۸. محاسبه گزارش فروش (SalesDetailedReportSummary) و ترازنامه طلا (calculateGoldBalance)
            val reportIters = if (tier == "HEAVY") 3 else 5
            measureTiming("$tier.report.SalesDetailedReportSummary", 1, reportIters) {
                val summary = SalesDetailedReportSummary.calculate(loadedInvoices, includeWageInProfit = true)
                assertTrue(summary.totalCount > 0)
            }
            measureTiming("$tier.report.calculateGoldBalance", 1, reportIters) {
                val balance = calculateGoldBalance(invoices = loadedInvoices, includeWageInProfit = true)
                assertTrue(balance.totalRevenue >= 0L)
            }

            // ۹. گزارش موجودی و پرفروش/کم‌فروش (InventoryReportUtil - دارای حلقه O(N*M))
            if (runInventoryReport) {
                val invRepIters = if (tier == "MEDIUM") 2 else 5
                measureTiming("$tier.report.InventoryReportUtil(O(N*M))", 1, invRepIters) {
                    val rep = InventoryReportUtil.buildInventoryReport(
                        allItems = loadedInventory,
                        allInvoices = loadedInvoices,
                        dateFilter = null,
                        applyFilter = false
                    )
                    assertTrue(rep.totalAvailableCount > 0)
                }
            } else if (tier == "HEAVY") {
                // اندازه‌گیری مقیاس کنترل‌شده Heavy-Slice (2,000 کالا × 10,000 فاکتور) جهت اثبات رشد درجه‌دوم بدون Timeout
                val sliceItems = loadedInventory.take(2_000)
                val sliceInvoices = loadedInvoices.take(10_000)
                measureTiming("HEAVY_SLICE(2k*10k).InventoryReportUtil", 0, 1) {
                    val rep = InventoryReportUtil.buildInventoryReport(
                        allItems = sliceItems,
                        allInvoices = sliceInvoices,
                        dateFilter = null,
                        applyFilter = false
                    )
                    assertTrue(rep.totalAvailableCount > 0)
                }
            }

            // ۱۰. جریان مرجوعی (محاسبه اقلام باقی‌مانده + ارزیابی اعتبار مشتری + DB Update)
            val returnTarget = loadedInvoices.first { !it.isVoided && it.invoiceType == "SELL" }
            val parsedTargetItems = InvoiceGoldItem.listFromJson(returnTarget.itemsJson)
            measureTiming("$tier.return.computeAndPersistReturn", warmup, iters) {
                val remainingItems = InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedTargetItems, parsedTargetItems)
                val creditEval = CustomerCreditCalculator.evaluateActiveCreditValue(
                    credit = CustomerCreditEntity(
                        originalAmount = returnTarget.finalPrice,
                        originalNetWeight = returnTarget.netGoldWeight,
                        originalPricePerGram = returnTarget.pricePerGram
                    ),
                    today18kPrice = 6_500_000L
                )
                assertTrue(remainingItems.isEmpty() && creditEval > 0L)
                runBlocking {
                    tierDb.salesInvoiceDao().updateInvoice(returnTarget.copy(isVoided = true))
                    tierDb.salesInvoiceDao().updateInvoice(returnTarget)
                }
            }

            // ۱۱. بکاپ ZIP و بازیابی (Inspect + Validate)
            val loadedCustomers = tierDb.customerDao().getAllCustomersList()
            val loadedCredits = tierDb.customerCreditDao().getAllCreditsList()
            val loadedCheques = tierDb.chequeDao().getAllChequesList()
            if (runBackupRestore) {
                val tmpDir = File(app.cacheDir, "perf_audit_tmp/$tier").apply { mkdirs() }
                var exportedZip: File? = null
                val backupIters = if (tier == "MEDIUM") 2 else 3
                measureTiming("$tier.backup.exportZipBackupToFile", 1, backupIters) {
                    val out = File(tmpDir, "backup_${System.nanoTime()}.zip")
                    val res = runBlocking {
                        ZipBackupManager.exportZipBackupToFile(
                            context = app,
                            customers = loadedCustomers,
                            invoices = loadedInvoices,
                            inventory = loadedInventory,
                            customerCredits = loadedCredits,
                            cheques = loadedCheques,
                            outputFile = out
                        )
                    }
                    exportedZip = res.zipFile
                    assertTrue(res.totalZipBytes > 0L)
                }
                val zipFile = exportedZip!!
                println("PERF_SIZE | $tier.backup.zipBytes = ${zipFile.length()} bytes (${String.format(Locale.US, "%.2f", zipFile.length() / 1024.0)} KB)")

                measureTiming("$tier.backup.inspectBackupFile(Validate)", 1, backupIters) {
                    val inspected = runBlocking { ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow() }
                    assertEquals(invoiceCount, inspected.payload.invoices.size)
                    if (inspected is ZipBackupManager.InspectedBackup.ZipBackup) {
                        inspected.cleanupStaging()
                    }
                }
            } else if (tier == "HEAVY") {
                // اندازه‌گیری JSON Serialization روی زیرمجموعه ۲۰٪ از Heavy (10,000 فاکتور، 2,000 کالا، 1,000 مشتری، 2,000 اعتبار، 1,000 چک)
                // توجه: اجرای کامل 50,000 فاکتور در DataBackupManager.createBackupJson (JSONObject.toString با 2-space indent)
                // پیش‌تر باعث OutOfMemoryError: Java heap space در JVM تست (512MB) شد که به‌عنوان ایراد Critical ثبت می‌گردد.
                val subCustomers = loadedCustomers.take(1_000)
                val subInvoices = loadedInvoices.take(10_000)
                val subInventory = loadedInventory.take(2_000)
                val subCredits = loadedCredits.take(2_000)
                val subCheques = loadedCheques.take(1_000)
                val s = System.nanoTime()
                val jsonString = DataBackupManager.createBackupJson(
                    customers = subCustomers,
                    invoices = subInvoices,
                    inventory = subInventory,
                    customerCredits = subCredits,
                    cheques = subCheques
                )
                val jsonMs = (System.nanoTime() - s) / 1_000_000.0
                val jsonBytes = jsonString.toByteArray(Charsets.UTF_8).size
                assertTrue(jsonBytes > 0)
                println("PERF_HEAVY_JSON | createBackupJson_20pct(10k inv, 2k items, 1k cust, 2k cred, 1k chq) | time=${String.format(Locale.US, "%.1f", jsonMs)} ms | bytes=$jsonBytes (${String.format(Locale.US, "%.2f", jsonBytes / (1024.0 * 1024.0))} MB) | projected50kMB=${String.format(Locale.US, "%.2f", (jsonBytes * 5.0) / (1024.0 * 1024.0))} MB | limit64MB=${ZipBackupManager.MAX_JSON_ENTRY_BYTES / (1024 * 1024)} MB")
            }

            // ۱۲. اندازه‌گیری هزینه هم‌زمان Decode منابع گرافیکی PDF (drawBottomCornerFlowers) و نگارش فایل گزارش
            // توجه: در Robolectric SDK 36، android.graphics.pdf.PdfDocument بومی (Skia) وجود ندارد (mNativeDocument == 0)،
            // بنابراین هزینه واقعی بخش غیربومی (decodeResource گل‌های گوشه + نگارش CSV گزارش) اندازه‌گیری می‌شود.
            if (runPdfSingle) {
                measureTiming("PDF.syncDecodeCornerBitmaps(MainThread)", 1, 7) {
                    val leftBmp = BitmapFactory.decodeResource(app.resources, R.drawable.invoice_corner_left)
                        ?: BitmapFactory.decodeResource(app.resources, R.drawable.flower_corner_gold)
                    val rightBmp = BitmapFactory.decodeResource(app.resources, R.drawable.invoice_corner_right)
                    val flowerBmp = BitmapFactory.decodeResource(app.resources, R.drawable.flower_corner_gold)
                    assertNotNull(flowerBmp)
                    leftBmp?.recycle()
                    rightBmp?.recycle()
                    flowerBmp?.recycle()
                }
                val csvReportDir = File(app.cacheDir, "perf_audit_tmp/reports").apply { mkdirs() }
                measureTiming("REPORT.syncCsvWrite(500_invoices)", 1, 5) {
                    val out = File(csvReportDir, "sales_report_${System.nanoTime()}.csv")
                    out.bufferedWriter(Charsets.UTF_8).use { w ->
                        w.write("\uFEFFشماره فاکتور,تاریخ,مشتری,مبلغ نهایی,مانده\n")
                        for (inv in loadedInvoices) {
                            w.write("${inv.invoiceNumber},${inv.dateShamsi},${inv.customerName},${inv.finalPrice},${inv.remainingAmount}\n")
                        }
                    }
                    assertTrue(out.length() > 0L)
                }
            }
        } finally {
            tierDb.close()
            app.deleteDatabase(dbName)
        }
    }

    @Test
    fun audit03_imagePipelineScalability() = runBlocking {
        println("========== IMAGE PIPELINE BENCHMARK ==========")
        val tmpDir = File(app.cacheDir, "perf_audit_tmp/images").apply { mkdirs() }

        // بخش الف: تعداد زیاد فایل کوچک (500 فایل WebP یکتا 64x48)
        val smallRefs = ArrayList<String>(500)
        val save500Start = System.nanoTime()
        for (i in 1..500) {
            val bytes = createDistinctWebpBytes(seed = i, width = 64, height = 48)
            val saved = ProductImageStorage.saveWebpBytesContentAddressed(app, bytes, createThumbnail = true)
            smallRefs.add(saved)
        }
        val save500Ms = (System.nanoTime() - save500Start) / 1_000_000.0
        println("PERF_IMG | small_500_save_sha256_thumb | total=${String.format(Locale.US, "%.1f", save500Ms)} ms | avg=${String.format(Locale.US, "%.2f", save500Ms / 500.0)} ms/img")

        // شبیه‌سازی فایل stat روی Main Thread در ProductImageViewerDialog (resolveDisplayModel + length + lastModified)
        measureTiming("IMG.small500.mainThreadStatLoop(x500)", 1, 5) {
            var totalLen = 0L
            for (ref in smallRefs) {
                val f = ProductImageStorage.resolveDisplayModel(app, ref, preferThumbnail = true)
                if (f != null && f.exists()) {
                    totalLen += f.length() + (f.lastModified() and 1L)
                }
            }
            assertTrue(totalLen > 0L)
        }

        // زمان Sweep پاکسازی فایل‌های بدون ارجاع برای 500 فایل (همه بدون ارجاع در DB خالی)
        val sweepStart = System.nanoTime()
        val sweptCount = ProductImageStorage.sweepUnreferencedImages(app, isolatedDb)
        val sweepMs = (System.nanoTime() - sweepStart) / 1_000_000.0
        println("PERF_IMG | small_500_sweepUnreferencedImages | deleted=$sweptCount | total=${String.format(Locale.US, "%.1f", sweepMs)} ms")
        assertEquals(500, sweptCount)

        // بخش ب: تصاویر واقعی غیرتکراری 1024x768 (40 تصویر غیرتکراری)
        val realisticCount = 40
        val realisticRefs = ArrayList<String>(realisticCount)
        val sourceFiles = ArrayList<File>(realisticCount)
        for (i in 1..realisticCount) {
            val rawFile = File(tmpDir, "photo_1024_$i.webp")
            FileOutputStream(rawFile).use { it.write(createDistinctWebpBytes(seed = 10_000 + i, width = 1024, height = 768)) }
            sourceFiles.add(rawFile)
        }

        val compressTimes = DoubleArray(realisticCount)
        var totalOrigBytes = 0L
        var totalThumbBytes = 0L
        for (i in 0 until realisticCount) {
            val s = System.nanoTime()
            val ref = ImageCompressorUtil.compressAndSaveImageToInternalStorage(app, Uri.fromFile(sourceFiles[i]))
            compressTimes[i] = (System.nanoTime() - s) / 1_000_000.0
            assertNotNull(ref)
            realisticRefs.add(ref!!)
            totalOrigBytes += ProductImageStorage.resolveOriginalFile(app, ref)?.length() ?: 0L
            totalThumbBytes += ProductImageStorage.resolveThumbnailFile(app, ref)?.length() ?: 0L
        }
        compressTimes.sort()
        println(
            String.format(
                Locale.US,
                "PERF_IMG | realistic_1024x768_compressAndSave (N=%d) | median=%.2f ms | p95=%.2f ms | max=%.2f ms | avgOrigKB=%.1f | avgThumbKB=%.1f",
                realisticCount,
                compressTimes[realisticCount / 2],
                compressTimes[(ceil(realisticCount * 0.95).toInt() - 1).coerceIn(0, realisticCount - 1)],
                compressTimes[realisticCount - 1],
                (totalOrigBytes / realisticCount.toDouble()) / 1024.0,
                (totalThumbBytes / realisticCount.toDouble()) / 1024.0
            )
        )

        // مقایسه Decode اصلی 1024x768 در برابر Thumbnail 192px (Cold vs Warm thumbnail ensure)
        val sampleRef = realisticRefs.first()
        val origFile = ProductImageStorage.resolveOriginalFile(app, sampleRef)!!
        val thumbFile = ProductImageStorage.resolveThumbnailFile(app, sampleRef)!!

        // حذف Thumbnail برای اندازه‌گیری Cold generation
        thumbFile.delete()
        val coldThumbStart = System.nanoTime()
        val regenerated = ProductImageStorage.ensureThumbnailExists(app, sampleRef)
        val coldThumbMs = (System.nanoTime() - coldThumbStart) / 1_000_000.0
        assertNotNull(regenerated)
        val warmThumbStart = System.nanoTime()
        ProductImageStorage.ensureThumbnailExists(app, sampleRef)
        val warmThumbMs = (System.nanoTime() - warmThumbStart) / 1_000_000.0
        println("PERF_IMG | ensureThumbnailExists(1024->192) | cold=${String.format(Locale.US, "%.2f", coldThumbMs)} ms | warm=${String.format(Locale.US, "%.3f", warmThumbMs)} ms")

        var origAllocBytes = 0
        measureTiming("IMG.decodeBitmap.original(1024x768)", 1, 7) {
            val bmp = BitmapFactory.decodeFile(origFile.absolutePath)
            assertNotNull(bmp)
            origAllocBytes = bmp.allocationByteCount
            bmp.recycle()
        }
        var thumbAllocBytes = 0
        measureTiming("IMG.decodeBitmap.thumbnail(192px)", 1, 7) {
            val bmp = BitmapFactory.decodeFile(thumbFile.absolutePath)
            assertNotNull(bmp)
            thumbAllocBytes = bmp.allocationByteCount
            bmp.recycle()
        }
        println("PERF_IMG | bitmapPixelRam | original=${origAllocBytes / 1024} KB | thumbnail=${thumbAllocBytes / 1024} KB | ratio=${String.format(Locale.US, "%.1fx", origAllocBytes.toDouble() / thumbAllocBytes.coerceAtLeast(1))}")

        // بکاپ و بازیابی ۴۰ تصویر غیرتکراری 1024px در ZIP
        val itemsWithImgs = realisticRefs.mapIndexed { idx, ref ->
            GoldItemEntity(
                id = (idx + 1).toLong(),
                barcode = "IMG-${idx + 1}",
                title = "کالا با عکس $idx",
                weight = 4.0,
                netWeight = 4.0,
                imageUri = ref
            )
        }
        val zipOut = File(tmpDir, "realistic_40_images.zip")
        val exportStart = System.nanoTime()
        val exportRes = ZipBackupManager.exportZipBackupToFile(
            context = app,
            customers = emptyList(),
            invoices = emptyList(),
            inventory = itemsWithImgs,
            outputFile = zipOut
        )
        val exportMs = (System.nanoTime() - exportStart) / 1_000_000.0

        val inspectStart = System.nanoTime()
        val inspected = ZipBackupManager.inspectBackupFile(app, exportRes.zipFile).getOrThrow()
        val inspectMs = (System.nanoTime() - inspectStart) / 1_000_000.0
        if (inspected is ZipBackupManager.InspectedBackup.ZipBackup) {
            inspected.cleanupStaging()
        }
        println(
            String.format(
                Locale.US,
                "PERF_IMG | zipBackup40Realistic1024px | zipSizeKB=%.1f | exportMs=%.1f | inspectExtractShaMs=%.1f",
                exportRes.totalZipBytes / 1024.0,
                exportMs,
                inspectMs
            )
        )
    }

    private fun createDistinctWebpBytes(seed: Int, width: Int, height: Int): ByteArray {
        val pixels = IntArray(width * height)
        val baseR = (seed * 37 + 40) and 0xFF
        val baseG = ((seed * 73) + (seed shr 8) * 53 + 80) and 0xFF
        val baseB = ((seed * 113) + (seed shr 6) * 97 + 120) and 0xFF
        val bg = Color.rgb(baseR, baseG, baseB)
        pixels.fill(bg)
        val stripeY = (seed * 7) % height
        for (x in 0 until width) {
            pixels[stripeY * width + x] = Color.rgb((seed * 13 + x) and 0xFF, (seed shr 2) and 0xFF, (seed * 29 + x) and 0xFF)
        }
        for (y in 0 until height step 4) {
            val rowOff = y * width
            for (x in 0 until width step 4) {
                val r = (baseR + x + seed * 3) and 0xFF
                val g = (baseG + y + (seed shr 4) * 7) and 0xFF
                val b = (baseB + x + y + seed * 11) and 0xFF
                pixels[rowOff + x] = Color.rgb(r, g, b)
            }
        }
        val bmp = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        val baos = ByteArrayOutputStream()
        bmp.compress(ProductImageStorage.webpLossyFormat(), 82, baos)
        bmp.recycle()
        return baos.toByteArray()
    }
}
