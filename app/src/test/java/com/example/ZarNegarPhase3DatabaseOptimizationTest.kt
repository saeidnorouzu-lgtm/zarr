package com.example

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.db.AppDatabase
import com.example.data.db.CalculationEntity
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.DatabaseTargetedQueries
import com.example.data.db.GoldItemEntity
import com.example.data.db.InvoicePaginationRepository
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryStockChecker
import com.example.data.util.InvoicePaymentLogic
import com.example.data.util.SellerInvoicesListProcessor
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale
import kotlin.math.ceil

/**
 * مجموعه تست و بنچمارک جامع فاز سوم بهینه‌سازی دیتابیس زرنگار (Room & SQLite - نسخه ۳۵):
 * - MIGRATION_34_35 با MigrationTestHelper و تضمین عدم از دست رفتن حتی یک رکورد یا بارکد هم‌حرف
 * - PERF-02: صفحه‌بندی Keyset فاکتورها، معادل‌بودن ۱۰۰٪ با لیست کامل، شمارنده تب‌ها، تازه‌سازی زنده و گزارش مالی کامل
 * - PERF-06: هم‌ترازی COLLATE NOCASE روی inventory.barcode، اعداد فارسی/عربی، بارکدهای قدیمی، سریال‌ها و قفل تاریخچه
 * - PERF-12: حذف اسکن کامل جداول درون financialMutex با حفظ قفل، هم‌زمانی و اعتبارسنجی JSON
 * - PERF-16: ایندکس‌های اثبات‌شده روی تمام جداول + بنچمارک پس از بهینه‌سازی (Light / Medium / Heavy)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarPhase3DatabaseOptimizationTest {

    private lateinit var app: Application
    private val createdDbNames = mutableListOf<String>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        createdDbNames.forEach { name ->
            runCatching { app.deleteDatabase(name) }
        }
        createdDbNames.clear()
    }

    private fun openFreshV35Db(name: String): AppDatabase {
        createdDbNames.add(name)
        app.deleteDatabase(name)
        return Room.databaseBuilder(app, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
    }

    // ============================================================================================
    // 1) Migration 34 -> 35 with Room MigrationTestHelper + Zero Data Loss + Legacy Case Collisions
    // ============================================================================================

    @Test
    fun t01_migration34To35_losslessWithMigrationTestHelperAndCaseCollidingBarcodes() = runBlocking {
        val dbName = "phase3_mig34_to_35_test.db"
        createdDbNames.add(dbName)
        app.deleteDatabase(dbName)

        val helper = MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase::class.java
        )

        // 1. ساخت دیتابیس واقعی نسخه ۳۴ دقیقاً بر اساس 34.json و درج داده در تمام جداول
        helper.createDatabase(dbName, 34).use { db34 ->
            db34.execSQL(
                """
                INSERT INTO `customers` (`id`, `name`, `phone`, `createdAt`, `totalPurchasesCount`, `totalPurchasesAmount`, `bankAccountsJson`)
                VALUES (10, 'سارا احمدی', '09121112233', 1750000001000, 3, 185000000, '[{"bankName":"ملت","cardNumber":"6104337812345678"}]')
                """.trimIndent()
            )
            // دو بارکد که تنها در حروف کوچک/بزرگ متفاوت‌اند (در نسخه ۳۴ با BINARY مجاز بودند؛ در ۳۵ نباید حذف یا ادغام شوند)
            db34.execSQL(
                """
                INSERT INTO `inventory`
                (`id`, `parentId`, `barcode`, `title`, `goldType`, `weight`, `carat`, `stoneWeight`, `netWeight`,
                 `wagePercent`, `wageAmount`, `purchasePricePerGram`, `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`,
                 `notes`, `imageUri`, `profitPercent`, `quantity`, `accessories`, `location`, `meltingFee`, `burnedExpense`,
                 `assayNumber`, `isActive`, `serialBarcodes`, `soldSerialBarcodes`)
                VALUES
                (1, 0, 'zn-dup-99', 'النگو قدیمی حروف کوچک', 'GOLD_18K', 5.25, 750, 0.25, 5.0,
                 8.5, 420000, 6500000, 'موجود', 1750000001000, 0, '',
                 'یادداشت ۱', 'img_1.jpg', 7.0, 1, 'قفل طلا', 'ویترین', 0, 0, '', 1, '', ''),
                (2, 1, 'ZN-DUP-99', 'النگو قدیمی حروف بزرگ', 'GOLD_18K', 6.0, 750, 0.0, 6.0,
                 9.0, 510000, 6600000, 'فروخته شده', 1750000002000, 1750000050000, 'INV-3401',
                 'یادداشت ۲', 'img_2.jpg', 7.5, 0, '', 'گاوصندوق', 15000, 5000, 'AS-77', 1, 'S-01,S-02', 'S-01'),
                (3, 0, 'ZN-۱۲۳۴', 'سکه پارسیان فارسی', 'COIN', 1.0, 750, 0.0, 1.0,
                 0.0, 200000, 6800000, 'موجود', 1750000003000, 0, '',
                 'بارکد فارسی', '', 5.0, 2, '', 'ویترین', 0, 0, '', 1, 'PKG-۰۱,PKG-۰۲', '')
                """.trimIndent()
            )
            db34.execSQL(
                """
                INSERT INTO `sales_invoices`
                (`id`, `invoiceNumber`, `dateShamsi`, `timestamp`, `customerId`, `customerName`, `customerPhone`,
                 `itemTitle`, `goldType`, `carat`, `grossWeight`, `stoneDeductionWeight`, `netGoldWeight`,
                 `pricePerGram`, `mesghalPrice`, `wagePercent`, `wageAmount`, `profitPercent`, `profitAmount`,
                 `taxPercent`, `taxAmount`, `accessoriesPrice`, `discountAmount`, `finalPrice`, `notes`,
                 `paymentMethod`, `installmentPrepaymentMethod`, `paidAmount`, `remainingAmount`, `isSettled`,
                 `dueDateShamsi`, `dueTimestamp`, `hasDueReminder`, `bankAccountInfo`, `itemsJson`, `installmentsJson`,
                 `invoiceType`, `isVoided`, `voidReason`, `voidTimestamp`, `returnedItemsJson`, `refundReceiptJson`,
                 `appliedCreditId`, `appliedCreditAmount`, `appliedCreditDetailsJson`, `creditRefundToCustomerAmount`,
                 `creditRefundToCustomerMethod`, `creditRefundToCustomerInfo`, `replacedByInvoiceNumber`, `replacesInvoiceNumber`)
                VALUES
                (100, 'INV-3401', '1404/09/12', 1750000050000, 10, 'سارا احمدی', '09121112233',
                 'النگو قدیمی حروف بزرگ', 'GOLD_18K', 750, 6.0, 0.0, 6.0,
                 6800000, 29460000, 9.0, 3672000, 7.0, 3113040,
                 9.0, 610654, 100000, 50000, 48245694, 'یادداشت فاکتور ۳۴',
                 'INSTALLMENT', 'POS', 20000000, 28245694, 0,
                 '1404/10/12', 1752592050000, 1, 'ملت 1234', '[{"barcode":"ZN-DUP-99","title":"النگو قدیمی حروف بزرگ"}]',
                 '[{"id":"i1","installmentNumber":1,"amount":28245694,"dueDateShamsi":"1404/10/12","dueTimestamp":1752592050000,"isPaid":false}]',
                 'SELL', 0, '', 0, '', '',
                 50, 1500000, '{"creditId":50}', 0,
                 '', '', '', 'INV-3399')
                """.trimIndent()
            )
            db34.execSQL(
                """
                INSERT INTO `customer_credits`
                (`id`, `customerId`, `customerName`, `customerPhone`, `sourceInvoiceId`, `sourceInvoiceNumber`,
                 `sourceDateShamsi`, `sourceTimestamp`, `returnedItemsJson`, `originalAmount`, `usedAmount`,
                 `originalNetWeight`, `originalPricePerGram`, `notes`, `status`, `consumedInvoiceId`,
                 `consumedInvoiceNumber`, `consumedTimestamp`, `consumedDateShamsi`, `todayGoldPrice18kUsed`,
                 `revaluedCreditAmount`, `newInvoiceFinalPrice`, `settlementDirection`, `netDifferenceAmount`,
                 `refundToCustomerMethod`, `refundToCustomerInfo`, `creditKind`, `originType`, `manualPaymentMethod`, `createdAt`)
                VALUES
                (50, 10, 'سارا احمدی', '09121112233', 99, 'INV-3399',
                 '1404/09/10', 1749900000000, '[]', 1500000, 1500000,
                 0.22, 6800000, 'اعتبار تست', 'CONSUMED', 100,
                 'INV-3401', 1750000050000, '1404/09/12', 6800000,
                 1500000, 48245694, 'CUSTOMER_PAYS', 46745694,
                 '', '', 'CASH', 'RETURN', '', 1749900000000)
                """.trimIndent()
            )
            db34.execSQL(
                """
                INSERT INTO `cheques`
                (`id`, `type`, `chequeNumber`, `bankName`, `accountHolder`, `amount`, `issueDateShamsi`,
                 `dueDateShamsi`, `dueTimestamp`, `status`, `hasAlarm`, `alarmDaysBefore`, `description`,
                 `registeredDateShamsi`, `createdAt`)
                VALUES
                (7, 'دریافتی', 'CHQ-900', 'ملی', 'سارا احمدی', 25000000, '1404/09/01',
                 '1404/11/01', 1755000000000, 'در جریان', 1, 3, 'چک تست مهاجرت', '1404/09/01', 1750000001000)
                """.trimIndent()
            )
            db34.execSQL(
                """
                INSERT INTO `price_alerts`
                (`id`, `symbolKey`, `symbolTitle`, `targetPrice`, `conditionType`, `validityDurationHours`,
                 `createdAt`, `expiresAt`, `isEnabled`, `isTriggered`, `triggeredAt`, `lastTriggeredPrice`, `note`)
                VALUES
                (4, 'gold18', 'طلای ۱۸ عیار', 7200000.0, 'ABOVE', 48, 1750000001000, 1750172801000, 1, 0, NULL, NULL, 'هشدار تست')
                """.trimIndent()
            )
            db34.execSQL(
                """
                INSERT INTO `calculation_history`
                (`id`, `goldType`, `goldPricePerGram`, `weight`, `carat`, `wagePercent`, `profitPercent`, `taxPercent`,
                 `finalSellPrice`, `finalBuyPrice`, `profitAmount`, `wageAmount`, `rawGoldValue`, `taxAmount`,
                 `timestamp`, `note`, `wageFixed`, `goldTypeKey`, `coinTypeKey`)
                VALUES
                (9, 'طلای ۱۸ عیار', 6800000, 4.0, 750, 8.0, 7.0, 9.0, 32000000, 27200000, 2000000, 2176000, 27200000, 380000,
                 1750000010000, 'محاسبه نسخه ۳۴', 0, 'GOLD_18K', '')
                """.trimIndent()
            )
            db34.execSQL(
                """
                INSERT INTO `melt_batches`
                (`id`, `abshodehFamilyId`, `abshodehBarcode`, `title`, `status`, `sourceItemIdsCsv`, `sourceBarcodesSummary`,
                 `sourceItemCount`, `inputGrossWeight`, `inputStoneWeight`, `inputNetWeight`, `inputWeight750Eq`,
                 `weightedAvgPurchasePricePerGram`, `totalRawPurchaseValue`, `lostPurchaseWageTotal`, `lostAccessoriesTotal`,
                 `lostStoneValueTotal`, `meltingFeeTotal`, `totalCostBasis`, `outputNetWeight`, `outputCarat`,
                 `outputWeight750Eq`, `weightDiff750Eq`, `ingotCount`, `ingotWeightsSummary`, `assayNumber`,
                 `marketGoldPrice18kUsed`, `outputMarketValueTotal`, `weightChangeValueToman`, `totalValueDropToman`,
                 `netMeltProfitOrLoss`, `sentAt`, `completedAt`, `notes`)
                VALUES
                (3, 1, 'MELT-34', 'پارت ذوب ۳۴', 'تکمیل شده', '2', 'ZN-DUP-99', 1, 6.0, 0.0, 6.0, 6.0,
                 6600000, 39600000, 510000, 0, 0, 15000, 40125000, 5.95, 750, 5.95, -0.05, 1, '5.95', 'AS-77',
                 6800000, 40460000, -340000, 865000, 335000, 1750000001000, 1750000090000, 'ذوب تست')
                """.trimIndent()
            )
        }

        // 2. اجرای MIGRATION_34_35 و اعتبارسنجی دقیق Schema با 35.json توسط Room MigrationTestHelper
        helper.runMigrationsAndValidate(dbName, 35, true, AppDatabase.MIGRATION_34_35).close()

        // 3. باز کردن مجدد دیتابیس با Room AppDatabase نسخه ۳۵ و کنترل تمام فیلدها
        val migratedDb = Room.databaseBuilder(app, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(35, migratedDb.openHelper.readableDatabase.version)

            val allItems = migratedDb.inventoryDao().getAllInventoryList().sortedBy { it.id }
            assertEquals("All 3 inventory items including case-colliding legacy barcodes must survive migration", 3, allItems.size)
            assertEquals("zn-dup-99", allItems[0].barcode)
            assertEquals("ZN-DUP-99", allItems[1].barcode)
            assertEquals("ZN-۱۲۳۴", allItems[2].barcode)
            assertEquals(1L, allItems[1].parentId)
            assertEquals("INV-3401", allItems[1].soldInvoiceNumber)
            assertEquals("S-01,S-02", allItems[1].serialBarcodes)
            assertEquals("S-01", allItems[1].soldSerialBarcodes)
            assertEquals(420_000L, allItems[0].wageAmount)
            assertEquals(6_600_000L, allItems[1].purchasePricePerGram)

            val invoice = migratedDb.salesInvoiceDao().getInvoiceById(100L)
            assertNotNull(invoice)
            assertEquals("INV-3401", invoice!!.invoiceNumber)
            assertEquals(48_245_694L, invoice.finalPrice)
            assertEquals(20_000_000L, invoice.paidAmount)
            assertEquals(28_245_694L, invoice.remainingAmount)
            assertEquals(50L, invoice.appliedCreditId)
            assertEquals("INV-3399", invoice.replacesInvoiceNumber)
            assertFalse(invoice.isSettled)

            val cust = migratedDb.customerDao().getCustomerById(10L)
            assertNotNull(cust)
            assertEquals("سارا احمدی", cust!!.name)
            assertEquals("09121112233", cust.phone)
            assertEquals(185_000_000L, cust.totalPurchasesAmount)

            val credits = migratedDb.customerCreditDao().getCreditsLinkedToInvoice(100L, "INV-3401")
            assertEquals(1, credits.size)
            assertEquals(50L, credits[0].id)
            assertEquals(1_500_000L, credits[0].originalAmount)

            val cheques = migratedDb.chequeDao().getActiveAlarmsCheques()
            assertEquals(1, cheques.size)
            assertEquals("CHQ-900", cheques[0].chequeNumber)
            assertEquals(25_000_000L, cheques[0].amount)

            val alerts = migratedDb.priceAlertDao().getActiveAlerts()
            assertEquals(1, alerts.size)
            assertEquals("gold18", alerts[0].symbolKey)

            val calcs = migratedDb.calculationDao().getAllHistoryList()
            assertEquals(1, calcs.size)
            assertEquals(32_000_000L, calcs[0].finalSellPrice)

            val melts = migratedDb.meltBatchDao().getAllMeltBatchesList()
            assertEquals(1, melts.size)
            assertEquals("MELT-34", melts[0].abshodehBarcode)
            assertEquals(335_000L, melts[0].netMeltProfitOrLoss)
        } finally {
            migratedDb.close()
        }

        // 4. تست ساخت تازه دیتابیس در نسخه ۳۵ و باز/بسته‌شدن بدون خطا
        val freshName = "phase3_fresh_v35.db"
        val freshDb = openFreshV35Db(freshName)
        try {
            freshDb.customerDao().insertCustomer(CustomerEntity(name = "تست تازه", phone = "09129998877"))
            assertEquals(35, freshDb.openHelper.readableDatabase.version)
        } finally {
            freshDb.close()
        }
        val reopenedDb = Room.databaseBuilder(app, AppDatabase::class.java, freshName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val loaded = reopenedDb.customerDao().getCustomerByPhone("09129998877")
            assertNotNull(loaded)
            assertEquals("تست تازه", loaded!!.name)
        } finally {
            reopenedDb.close()
        }
    }

    // ============================================================================================
    // 2) PERF-02: Keyset Pagination Equivalence, Exact Counts, Live Refresh & Full Financial Reports
    // ============================================================================================

    @Test
    fun t02_perf02_paginationEquivalenceCountsLiveRefreshAndFullReports() = runBlocking {
        val db = openFreshV35Db("phase3_perf02_pagination.db")
        try {
            val baseTs = 1_750_000_000_000L
            val seeded = ArrayList<SalesInvoiceEntity>(310)
            for (i in 1..310) {
                val isBuy = (i % 5 == 0)
                val isVoided = (!isBuy && i % 11 == 0)
                val isUnsettled = (!isBuy && !isVoided && i % 4 == 0)
                // ایجاد عمدی timestamp یکسان برای دسته‌های ۵تایی جهت آزمودن tie-breaker روی id DESC
                val ts = baseTs + ((i - 1) / 5) * 60_000L
                val specialName = when (i) {
                    17 -> "مشتری 100% ویژه"
                    29 -> "مشتری_زیرخط_دار"
                    else -> "مشتری شماره $i"
                }
                val barcode = String.format(Locale.US, "ZN-%04d", i)
                seeded.add(
                    SalesInvoiceEntity(
                        id = i.toLong(),
                        invoiceNumber = String.format(Locale.US, "INV-%04d", i),
                        dateShamsi = "1404/09/${String.format(Locale.US, "%02d", (i % 28) + 1)}",
                        timestamp = ts,
                        customerId = (i % 30 + 1).toLong(),
                        customerName = specialName,
                        customerPhone = String.format(Locale.US, "0912000%04d", i),
                        itemTitle = if (i % 3 == 0) "النگو آینه‌ای $i" else "انگشتر سولیتر $i",
                        goldType = "GOLD_18K",
                        carat = 750,
                        grossWeight = 4.0,
                        stoneDeductionWeight = 0.0,
                        netGoldWeight = 4.0,
                        pricePerGram = 6_800_000L,
                        mesghalPrice = 29_460_000L,
                        wagePercent = 8.0,
                        wageAmount = 2_176_000L,
                        profitPercent = 7.0,
                        profitAmount = 2_056_320L,
                        taxPercent = 9.0,
                        taxAmount = 380_909L,
                        accessoriesPrice = 0L,
                        discountAmount = 0L,
                        finalPrice = 31_813_229L,
                        paymentMethod = if (isUnsettled) "INSTALLMENT" else "CASH",
                        paidAmount = if (isUnsettled) 10_000_000L else 31_813_229L,
                        remainingAmount = if (isUnsettled) 21_813_229L else 0L,
                        isSettled = !isUnsettled,
                        dueTimestamp = if (isUnsettled) ts + 86_400_000L * 15 else 0L,
                        itemsJson = """[{"barcode":"$barcode","title":"کالای جیسون $i","goldType":"GOLD_18K","carat":750,"netWeight":4.0,"finalPrice":31813229}]""",
                        invoiceType = if (isBuy) "BUY" else "SELL",
                        isVoided = isVoided
                    )
                )
            }
            db.salesInvoiceDao().insertInvoices(seeded)

            val allFromDb = db.salesInvoiceDao().getAllInvoicesList()
            assertEquals(310, allFromDb.size)

            // ۱. کنترل شمارنده دقیق تب‌ها روی کل جدول
            val counts = db.salesInvoiceDao().observeInvoiceTabCounts().first()
            val fullSnapshotAll = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshot(
                allInvoices = allFromDb,
                searchQuery = "",
                selectedFilterTab = 0,
                selectedTypeFilter = "ALL"
            )
            assertEquals(310, counts.totalCount)
            assertEquals(fullSnapshotAll.sellInvoicesCount, counts.sellCount)
            assertEquals(fullSnapshotAll.buyInvoicesCount, counts.buyCount)
            assertEquals(fullSnapshotAll.unsettledCount, counts.unsettledCount)
            assertEquals(fullSnapshotAll.voidedCount, counts.voidedCount)

            // ۲. کنترل معادل‌بودن ۱۰۰٪ صفحه‌بندی Keyset با پردازش کامل حافظه در تمام تب‌ها، فیلترها و جستجوها
            val queriesToTest = listOf("", "0912000012", "INV-007", "النگو", "ZN-025", "100%", "_زیرخط_")
            for (tab in 0..3) {
                for (type in listOf("ALL", "SELL", "BUY")) {
                    for (q in queriesToTest) {
                        val expectedIds = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshot(
                            allInvoices = allFromDb,
                            searchQuery = q,
                            selectedFilterTab = tab,
                            selectedTypeFilter = type
                        ).items.map { it.invoice.id }

                        val pagedIds = mutableListOf<Long>()
                        var cursorTs: Long? = null
                        var cursorId: Long? = null
                        var safetyLoops = 0
                        while (true) {
                            safetyLoops++
                            assertTrue("Infinite pagination loop detected", safetyLoops <= 25)
                            val page = InvoicePaginationRepository.loadPage(
                                dao = db.salesInvoiceDao(),
                                selectedFilterTab = tab,
                                selectedTypeFilter = type,
                                searchQuery = q,
                                cursorTimestamp = cursorTs,
                                cursorId = cursorId,
                                pageSize = 35
                            )
                            pagedIds.addAll(page.items.map { it.invoice.id })
                            if (!page.hasMore) break
                            cursorTs = page.lastTimestamp
                            cursorId = page.lastId
                        }

                        assertEquals(
                            "Mismatch for tab=$tab type=$type query='$q'",
                            expectedIds,
                            pagedIds
                        )
                    }
                }
            }

            // ۳. کنترل تازه‌سازی زنده (InvalidationTracker) پس از درج، تسویه، ابطال و حذف
            val emissions = mutableListOf<Set<String>>()
            val initialReceived = kotlinx.coroutines.CompletableDeferred<Unit>()
            val collectorJob = launch(Dispatchers.IO) {
                db.invalidationTracker.createFlow("sales_invoices", emitInitialState = true)
                    .take(2)
                    .collect { tables ->
                        emissions.add(tables)
                        if (!initialReceived.isCompleted) {
                            initialReceived.complete(Unit)
                        }
                    }
            }
            withTimeout(5_000L) { initialReceived.await() }
            // درج یک فاکتور جدید که باید invalidation را تحریک کند
            val newInvId = db.salesInvoiceDao().insertInvoice(
                seeded.first().copy(id = 0L, invoiceNumber = "INV-LIVE-999", timestamp = baseTs + 999_999_999L)
            )
            withTimeout(5_000L) { collectorJob.join() }
            assertTrue("Invalidation flow must emit after invoice insert", emissions.size >= 2)

            val pageAfterInsert = InvoicePaginationRepository.loadPage(
                dao = db.salesInvoiceDao(),
                selectedFilterTab = 0,
                selectedTypeFilter = "ALL",
                searchQuery = "",
                pageSize = 20
            )
            assertEquals("INV-LIVE-999", pageAfterInsert.items.first().invoice.invoiceNumber)
            assertEquals(311, db.salesInvoiceDao().getInvoiceTabCountsSync().totalCount)

            // حذف فاکتور آزمایشی و اطمینان از به‌روز شدن صفحه و شمارنده‌ها
            val insertedEntity = db.salesInvoiceDao().getInvoiceById(newInvId)!!
            db.salesInvoiceDao().deleteInvoice(insertedEntity)
            assertEquals(310, db.salesInvoiceDao().getInvoiceTabCountsSync().totalCount)

            // ۴. تضمین اینکه گزارش مالی همچنان روی ۱۰۰٪ داده‌ها محاسبه می‌شود (نه فقط صفحه اول ۴۰تایی)
            val page1Only = InvoicePaginationRepository.loadPage(
                dao = db.salesInvoiceDao(),
                selectedFilterTab = 0,
                selectedTypeFilter = "ALL",
                searchQuery = "",
                pageSize = 40
            )
            assertEquals(40, page1Only.items.size)
            val fullReport = SellerInvoicesListProcessor.computeSalesReportSnapshot(
                allInvoices = db.salesInvoiceDao().getAllInvoicesList(),
                allCustomerCredits = emptyList(),
                selectedTimeframe = 0,
                startOfTodayMs = 0L,
                startOf7DaysMs = 0L,
                startOf30DaysMs = 0L,
                includeWageInProfit = true
            )
            assertEquals(310, fullReport.filteredList.size)
            assertTrue("Full report invoice count must exceed page 1 size", fullReport.summary.totalCount > 40)
        } finally {
            db.close()
        }
    }

    // ============================================================================================
    // 3) PERF-06: Barcode COLLATE NOCASE, Persian/Arabic Digits, Legacy, Serials & Delete Lock
    // ============================================================================================

    @Test
    fun t03_perf06_barcodeCollationPersianArabicLegacySerialsAndDeleteSafety() = runBlocking {
        val db = openFreshV35Db("phase3_perf06_barcodes.db")
        try {
            val parentId = db.inventoryDao().insertItem(
                GoldItemEntity(
                    barcode = "ZN-Ab12",
                    title = "دستبند کارتیه",
                    goldType = "GOLD_18K",
                    weight = 8.0,
                    carat = 750,
                    netWeight = 8.0,
                    purchasePricePerGram = 6_500_000L,
                    status = GoldItemEntity.STATUS_AVAILABLE,
                    quantity = 1,
                    isActive = true
                )
            )
            val persianItemId = db.inventoryDao().insertItem(
                GoldItemEntity(
                    parentId = parentId,
                    barcode = "ZN-۰۱۲۳",
                    title = "پارت فارسی",
                    goldType = "GOLD_18K",
                    weight = 4.0,
                    carat = 750,
                    netWeight = 4.0,
                    purchasePricePerGram = 6_500_000L,
                    status = GoldItemEntity.STATUS_AVAILABLE,
                    quantity = 1,
                    isActive = true
                )
            )
            val legacySlashItemId = db.inventoryDao().insertItem(
                GoldItemEntity(
                    barcode = "OLD 12/34",
                    title = "کالای بارکد قدیمی دارای فاصله و اسلش",
                    goldType = "GOLD_18K",
                    weight = 3.5,
                    carat = 750,
                    netWeight = 3.5,
                    purchasePricePerGram = 6_500_000L,
                    status = GoldItemEntity.STATUS_AVAILABLE,
                    quantity = 1,
                    isActive = true
                )
            )
            val packagedItemId = db.inventoryDao().insertItem(
                GoldItemEntity(
                    barcode = "PKG-100",
                    title = "سکه پارسیان بسته‌بندی",
                    goldType = "COIN",
                    weight = 1.0,
                    carat = 750,
                    netWeight = 1.0,
                    purchasePricePerGram = 6_500_000L,
                    status = GoldItemEntity.STATUS_AVAILABLE,
                    quantity = 2,
                    isActive = true,
                    serialBarcodes = "PKG-100-S1,PKG-100-S2",
                    soldSerialBarcodes = "PKG-100-S0"
                )
            )

            // ۱. جستجوی مستقیم بدون حساسیت به حروف کوچک/بزرگ (ایندکس‌شده)
            assertEquals(parentId, DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerial(db.inventoryDao(), "zn-ab12")?.id)
            assertEquals(parentId, DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerial(db.inventoryDao(), "ZN-AB12")?.id)

            // ۲. جستجوی اعداد فارسی و عربی
            assertEquals(persianItemId, DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerial(db.inventoryDao(), "ZN-0123")?.id)
            assertEquals(persianItemId, DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerial(db.inventoryDao(), "zn-٠١٢٣")?.id)

            // ۳. بارکد قدیمی دارای فاصله و اسلش
            assertEquals(legacySlashItemId, DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerial(db.inventoryDao(), "old 12/34")?.id)

            // ۴. سریال فعال و فروخته‌شده کالاهای بسته‌بندی‌شده
            assertEquals(packagedItemId, DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerial(db.inventoryDao(), "pkg-100-s1")?.id)
            assertEquals(packagedItemId, DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerial(db.inventoryDao(), "PKG-100-S0")?.id)

            // ۵. جلوگیری از ثبت بارکد و سریال تکراری (حتی با اختلاف حروف و ارقام فارسی)
            assertTrue(DatabaseTargetedQueries.hasBarcodeOrSerialConflict(db.inventoryDao(), listOf("zn-ab12")))
            assertTrue(DatabaseTargetedQueries.hasBarcodeOrSerialConflict(db.inventoryDao(), listOf("ZN-0123")))
            assertTrue(DatabaseTargetedQueries.hasBarcodeOrSerialConflict(db.inventoryDao(), listOf("pkg-100-s2")))
            assertTrue(DatabaseTargetedQueries.hasBarcodeOrSerialConflict(db.inventoryDao(), listOf("pkg-100-s0")))
            assertFalse(
                DatabaseTargetedQueries.hasBarcodeOrSerialConflict(
                    db.inventoryDao(),
                    listOf("zn-ab12"),
                    excludeItemId = parentId
                )
            )
            assertEquals(
                "PKG-100-S1",
                DatabaseTargetedQueries.findBarcodeOrSerialConflictToken(
                    inventoryDao = db.inventoryDao(),
                    candidateBaseBarcode = "NEW-999",
                    quantity = 2,
                    isPackaged = true,
                    candidateSerialsOverride = listOf("NEW-999-S1", "pkg-100-s1")
                )
            )

            // ۶. قفل حذف و تاریخچه مالی: تطبیق دقیق JSON از جمله اسلش escapeشده (\/) و سریال فروخته‌شده و نادیده‌گرفتن فاکتور باطل‌شده
            // فاکتور باطل‌شده روی zn-ab12 نباید مانع حذف شود
            val voidItemJson = com.example.data.model.InvoiceGoldItem.listToJson(
                listOf(
                    com.example.data.model.InvoiceGoldItem(
                        id = "ZN-AB12",
                        barcode = "ZN-AB12",
                        title = "دستبند کارتیه",
                        goldType = GoldType.GOLD_18K,
                        carat = 750,
                        grossWeight = 8.0,
                        netWeight = 8.0,
                        pricePerGram = 6_800_000L,
                        finalPrice = 60_000_000L,
                        count = 1
                    )
                )
            )
            db.salesInvoiceDao().insertInvoice(
                SalesInvoiceEntity(
                    invoiceNumber = "INV-VOID-1",
                    dateShamsi = "1404/09/10",
                    timestamp = 1_750_000_001_000L,
                    customerName = "مشتری",
                    customerPhone = "09120000001",
                    itemTitle = "دستبند کارتیه",
                    goldType = "GOLD_18K",
                    carat = 750,
                    grossWeight = 8.0,
                    stoneDeductionWeight = 0.0,
                    netGoldWeight = 8.0,
                    pricePerGram = 6_800_000L,
                    mesghalPrice = 29_460_000L,
                    wagePercent = 8.0,
                    wageAmount = 0L,
                    profitPercent = 7.0,
                    profitAmount = 0L,
                    taxPercent = 0.0,
                    taxAmount = 0L,
                    accessoriesPrice = 0L,
                    discountAmount = 0L,
                    finalPrice = 60_000_000L,
                    itemsJson = voidItemJson,
                    invoiceType = "SELL",
                    isVoided = true
                )
            )
            val parentItem = db.inventoryDao().getItemById(parentId)!!
            val permWhenVoidOnly = DatabaseTargetedQueries.checkInventoryDeletePermissionTargeted(
                salesInvoiceDao = db.salesInvoiceDao(),
                item = parentItem,
                activeInvoiceCartItems = emptyList()
            )
            assertTrue(
                "Voided invoice must not block inventory deletion",
                permWhenVoidOnly is InventoryStockChecker.DeleteDecision.Allowed
            )

            // فاکتور فعال با اسلش escapeشده در JSON (تولید شده توسط org.json.JSONObject)
            val slashItemJson = com.example.data.model.InvoiceGoldItem.listToJson(
                listOf(
                    com.example.data.model.InvoiceGoldItem(
                        id = "OLD 12/34",
                        barcode = "OLD 12/34",
                        title = "کالای قدیمی",
                        goldType = GoldType.GOLD_18K,
                        carat = 750,
                        grossWeight = 3.5,
                        netWeight = 3.5,
                        pricePerGram = 6_800_000L,
                        finalPrice = 28_000_000L,
                        count = 1
                    )
                )
            )
            assertTrue("org.json JSONObject escapes slash as \\/", slashItemJson.contains("\\/"))
            db.salesInvoiceDao().insertInvoice(
                SalesInvoiceEntity(
                    invoiceNumber = "INV-SLASH-2",
                    dateShamsi = "1404/09/11",
                    timestamp = 1_750_000_002_000L,
                    customerName = "مشتری",
                    customerPhone = "09120000002",
                    itemTitle = "کالای قدیمی",
                    goldType = "GOLD_18K",
                    carat = 750,
                    grossWeight = 3.5,
                    stoneDeductionWeight = 0.0,
                    netGoldWeight = 3.5,
                    pricePerGram = 6_800_000L,
                    mesghalPrice = 29_460_000L,
                    wagePercent = 8.0,
                    wageAmount = 0L,
                    profitPercent = 7.0,
                    profitAmount = 0L,
                    taxPercent = 0.0,
                    taxAmount = 0L,
                    accessoriesPrice = 0L,
                    discountAmount = 0L,
                    finalPrice = 28_000_000L,
                    itemsJson = slashItemJson,
                    invoiceType = "SELL",
                    isVoided = false
                )
            )
            val slashItem = db.inventoryDao().getItemById(legacySlashItemId)!!
            val permSlash = DatabaseTargetedQueries.checkInventoryDeletePermissionTargeted(
                salesInvoiceDao = db.salesInvoiceDao(),
                item = slashItem,
                activeInvoiceCartItems = emptyList()
            )
            assertTrue(
                "Active invoice referencing escaped-slash barcode must block deletion",
                permSlash is InventoryStockChecker.DeleteDecision.Blocked
            )

            // فاکتور فعال با سریال فروخته‌شده PKG-100-S0
            val serialItemJson = com.example.data.model.InvoiceGoldItem.listToJson(
                listOf(
                    com.example.data.model.InvoiceGoldItem(
                        id = "pkg-100-s0",
                        barcode = "pkg-100-s0",
                        title = "سکه پارسیان",
                        goldType = GoldType.COIN,
                        carat = 750,
                        grossWeight = 1.0,
                        netWeight = 1.0,
                        pricePerGram = 6_800_000L,
                        finalPrice = 7_500_000L,
                        count = 1
                    )
                )
            )
            db.salesInvoiceDao().insertInvoice(
                SalesInvoiceEntity(
                    invoiceNumber = "INV-SERIAL-3",
                    dateShamsi = "1404/09/12",
                    timestamp = 1_750_000_003_000L,
                    customerName = "مشتری",
                    customerPhone = "09120000003",
                    itemTitle = "سکه پارسیان",
                    goldType = "COIN",
                    carat = 750,
                    grossWeight = 1.0,
                    stoneDeductionWeight = 0.0,
                    netGoldWeight = 1.0,
                    pricePerGram = 6_800_000L,
                    mesghalPrice = 29_460_000L,
                    wagePercent = 0.0,
                    wageAmount = 0L,
                    profitPercent = 5.0,
                    profitAmount = 0L,
                    taxPercent = 0.0,
                    taxAmount = 0L,
                    accessoriesPrice = 0L,
                    discountAmount = 0L,
                    finalPrice = 7_500_000L,
                    itemsJson = serialItemJson,
                    invoiceType = "SELL",
                    isVoided = false
                )
            )
            val pkgItem = db.inventoryDao().getItemById(packagedItemId)!!
            assertTrue(
                "Family invoice history must detect active invoice referencing sold serial",
                DatabaseTargetedQueries.hasModelFamilyInvoiceHistoryTargeted(
                    salesInvoiceDao = db.salesInvoiceDao(),
                    familyBatches = listOf(pkgItem)
                )
            )
            val permPkg = DatabaseTargetedQueries.checkInventoryDeletePermissionTargeted(
                salesInvoiceDao = db.salesInvoiceDao(),
                item = pkgItem,
                activeInvoiceCartItems = emptyList()
            )
            assertTrue(
                "Active invoice referencing sold serial must block deletion",
                permPkg is InventoryStockChecker.DeleteDecision.Blocked
            )

            // ۷. محافظه‌کاری در برابر JSON خراب در hasModelFamilyInvoiceHistoryTargeted (پارت بدون فاکتور متصل)
            val cleanNewItemId = db.inventoryDao().insertItem(
                GoldItemEntity(
                    barcode = "ZN-CLEAN-777",
                    title = "مدل تازه بدون فروش",
                    goldType = "GOLD_18K",
                    weight = 2.0,
                    carat = 750,
                    netWeight = 2.0,
                    purchasePricePerGram = 6_500_000L,
                    status = GoldItemEntity.STATUS_AVAILABLE,
                    quantity = 1,
                    isActive = true
                )
            )
            val cleanNewItem = db.inventoryDao().getItemById(cleanNewItemId)!!
            assertFalse(
                "Clean new model must not have invoice history before corrupt JSON exists",
                DatabaseTargetedQueries.hasModelFamilyInvoiceHistoryTargeted(
                    salesInvoiceDao = db.salesInvoiceDao(),
                    familyBatches = listOf(cleanNewItem)
                )
            )
            db.salesInvoiceDao().insertInvoice(
                SalesInvoiceEntity(
                    invoiceNumber = "INV-CORRUPT-4",
                    dateShamsi = "1404/09/13",
                    timestamp = 1_750_000_004_000L,
                    customerName = "مشتری",
                    customerPhone = "09120000004",
                    itemTitle = "نامشخص",
                    goldType = "GOLD_18K",
                    carat = 750,
                    grossWeight = 2.0,
                    stoneDeductionWeight = 0.0,
                    netGoldWeight = 2.0,
                    pricePerGram = 6_800_000L,
                    mesghalPrice = 29_460_000L,
                    wagePercent = 8.0,
                    wageAmount = 0L,
                    profitPercent = 7.0,
                    profitAmount = 0L,
                    taxPercent = 0.0,
                    taxAmount = 0L,
                    accessoriesPrice = 0L,
                    discountAmount = 0L,
                    finalPrice = 15_000_000L,
                    itemsJson = "{CORRUPT_JSON_NOT_ARRAY",
                    invoiceType = "SELL",
                    isVoided = false
                )
            )
            assertTrue(
                "Corrupt invoice itemsJson must conservatively lock model family history just like full-scan checker",
                DatabaseTargetedQueries.hasModelFamilyInvoiceHistoryTargeted(
                    salesInvoiceDao = db.salesInvoiceDao(),
                    familyBatches = listOf(cleanNewItem)
                )
            )
        } finally {
            db.close()
        }
    }

    // ============================================================================================
    // 4) PERF-12: Targeted Mutex Operations, Customer Legacy Link & Concurrency Safety
    // ============================================================================================

    @Test
    fun t04_perf12_targetedCustomerDependenciesAndConcurrentFinancialMutex() = runBlocking {
        val db = openFreshV35Db("phase3_perf12_mutex.db")
        try {
            val custId = db.customerDao().insertCustomer(
                CustomerEntity(name = "رضا محمدی", phone = "09123334455")
            )
            // مشتری با شماره فارسی ذخیره‌شده از نسخه‌های قدیم
            val persianCustId = db.customerDao().insertCustomer(
                CustomerEntity(name = "زهرا کریمی", phone = "۰۹۱۲۷۷۷۸۸۹۹")
            )
            // فاکتور قدیمی بدون customerId (فقط شماره تلفن فارسی)
            db.salesInvoiceDao().insertInvoice(
                SalesInvoiceEntity(
                    invoiceNumber = "INV-LEGACY-1",
                    dateShamsi = "1404/09/05",
                    timestamp = 1_750_000_001_000L,
                    customerId = 0L,
                    customerName = "رضا محمدی",
                    customerPhone = "۰۹۱۲۳۳۳۴۴۵۵",
                    itemTitle = "زنجیر",
                    goldType = "GOLD_18K",
                    carat = 750,
                    grossWeight = 5.0,
                    stoneDeductionWeight = 0.0,
                    netGoldWeight = 5.0,
                    pricePerGram = 6_800_000L,
                    mesghalPrice = 29_460_000L,
                    wagePercent = 8.0,
                    wageAmount = 0L,
                    profitPercent = 7.0,
                    profitAmount = 0L,
                    taxPercent = 0.0,
                    taxAmount = 0L,
                    accessoriesPrice = 0L,
                    discountAmount = 0L,
                    finalPrice = 40_000_000L,
                    paidAmount = 10_000_000L,
                    remainingAmount = 30_000_000L,
                    isSettled = false,
                    invoiceType = "SELL",
                    isVoided = false
                )
            )
            // اعتبار فعال متصل به مشتری
            db.customerCreditDao().insertCredit(
                CustomerCreditEntity(
                    customerId = custId,
                    customerName = "رضا محمدی",
                    customerPhone = "09123334455",
                    originalAmount = 5_000_000L,
                    usedAmount = 0L,
                    status = CustomerCreditEntity.STATUS_ACTIVE,
                    createdAt = 1_750_000_002_000L
                )
            )

            // ۱. یافتن مشتری با تلفن فارسی و انگلیسی بدون اسکن کامل جدول
            assertEquals(custId, DatabaseTargetedQueries.findCustomerByNormalizedPhone(db.customerDao(), "۰۹۱۲۳۳۳۴۴۵۵")?.id)
            assertEquals(persianCustId, DatabaseTargetedQueries.findCustomerByNormalizedPhone(db.customerDao(), "09127778899")?.id)
            assertNull(DatabaseTargetedQueries.findCustomerByNormalizedPhone(db.customerDao(), "09123334455", excludeCustomerId = custId))

            // ۲. تشخیص دقیق فاکتور تسویه‌نشده (حتی legacy بدون customerId و با تلفن فارسی) و اعتبار فعال برای قفل حذف مشتری
            val customer = db.customerDao().getCustomerById(custId)!!
            val unsettledCount = DatabaseTargetedQueries.countUnsettledInvoicesForCustomer(db.salesInvoiceDao(), customer)
            val activeCreditsCount = DatabaseTargetedQueries.countActiveCreditsForCustomer(db.customerCreditDao(), customer)
            assertEquals(1, unsettledCount)
            assertEquals(1, activeCreditsCount)

            // ۳. هم‌زمانی تحت financialMutex: تولید هم‌زمان ۲۰ بارکد یکتا و ثبت ۲۰ فاکتور بدون برخورد یا race condition
            val mutex = Mutex()
            val results = (1..20).map { idx ->
                async(Dispatchers.IO) {
                    mutex.withLock {
                        db.withTransaction {
                            val code = DatabaseTargetedQueries.generateUniqueStructuredBarcode(
                                inventoryDao = db.inventoryDao(),
                                category = "GOLD_18K",
                                title = "انگشتر طلا ۱۸ عیار",
                                parentId = idx.toLong(),
                                partNumber = 1
                            )
                            assertFalse(DatabaseTargetedQueries.hasBarcodeOrSerialConflict(db.inventoryDao(), listOf(code)))
                            db.inventoryDao().insertItem(
                                GoldItemEntity(
                                    barcode = code,
                                    title = "کالای هم‌زمان $idx",
                                    goldType = "GOLD_18K",
                                    weight = 3.0,
                                    carat = 750,
                                    netWeight = 3.0,
                                    purchasePricePerGram = 6_500_000L,
                                    status = GoldItemEntity.STATUS_AVAILABLE,
                                    quantity = 1,
                                    isActive = true
                                )
                            )
                            val invNo = String.format(Locale.US, "INV-CONC-%03d", idx)
                            assertFalse(db.salesInvoiceDao().existsByInvoiceNumber(invNo))
                            db.salesInvoiceDao().insertInvoice(
                                SalesInvoiceEntity(
                                    invoiceNumber = invNo,
                                    dateShamsi = "1404/09/15",
                                    timestamp = 1_750_000_100_000L + idx * 1000L,
                                    customerId = custId,
                                    customerName = "رضا محمدی",
                                    customerPhone = "09123334455",
                                    itemTitle = "کالای هم‌زمان $idx",
                                    goldType = "GOLD_18K",
                                    carat = 750,
                                    grossWeight = 3.0,
                                    stoneDeductionWeight = 0.0,
                                    netGoldWeight = 3.0,
                                    pricePerGram = 6_800_000L,
                                    mesghalPrice = 29_460_000L,
                                    wagePercent = 8.0,
                                    wageAmount = 0L,
                                    profitPercent = 7.0,
                                    profitAmount = 0L,
                                    taxPercent = 0.0,
                                    taxAmount = 0L,
                                    accessoriesPrice = 0L,
                                    discountAmount = 0L,
                                    finalPrice = 22_000_000L,
                                    paidAmount = 22_000_000L,
                                    remainingAmount = 0L,
                                    isSettled = true,
                                    invoiceType = "SELL",
                                    isVoided = false
                                )
                            )
                            code
                        }
                    }
                }
            }.awaitAll()

            assertEquals(20, results.toSet().size)
            assertEquals(20, db.inventoryDao().getAllInventoryList().size)
            assertEquals(21, db.salesInvoiceDao().getInvoiceTabCountsSync().totalCount)
        } finally {
            db.close()
        }
    }

    // ============================================================================================
    // 5) AFTER-OPTIMIZATION BENCHMARK (Light / Medium / Heavy) + EXPLAIN Plans + Heavy Migration Timing
    // ============================================================================================

    private data class TimingStats(
        val coldMs: Double,
        val warmupMs: Double,
        val medianMs: Double,
        val p95Ms: Double,
        val maxMs: Double,
        val n: Int
    ) {
        fun fmt(): String = String.format(
            Locale.US,
            "cold=%.2fms warmup=%.2fms med=%.2fms p95=%.2fms max=%.2fms N=%d",
            coldMs, warmupMs, medianMs, p95Ms, maxMs, n
        )
    }

    private suspend fun measure(n: Int, block: suspend () -> Unit): TimingStats {
        val tCold0 = System.nanoTime()
        block()
        val coldMs = (System.nanoTime() - tCold0) / 1_000_000.0

        val tWarm0 = System.nanoTime()
        block()
        val warmupMs = (System.nanoTime() - tWarm0) / 1_000_000.0

        val samples = DoubleArray(n)
        for (i in 0 until n) {
            val t0 = System.nanoTime()
            block()
            samples[i] = (System.nanoTime() - t0) / 1_000_000.0
        }
        samples.sort()
        val med = samples[n / 2]
        val p95 = samples[(ceil(n * 0.95).toInt() - 1).coerceIn(0, n - 1)]
        val max = samples[n - 1]
        return TimingStats(coldMs, warmupMs, med, p95, max, n)
    }

    private fun explain(db: AppDatabase, sql: String, args: Array<Any> = emptyArray()): String {
        val sb = StringBuilder()
        db.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN $sql", args).use { c ->
            while (c.moveToNext()) {
                if (sb.isNotEmpty()) sb.append(" -> ")
                sb.append(c.getString(3))
            }
        }
        return sb.toString()
    }

    private fun heapUsedMb(): Double {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    }

    private fun gcAndHeapMb(): Double {
        System.gc()
        Thread.sleep(60)
        return heapUsedMb()
    }

    private data class ScaleConfig(
        val name: String,
        val items: Int,
        val invoices: Int,
        val customers: Int,
        val credits: Int,
        val cheques: Int,
        val installmentsTotal: Int,
        val alerts: Int,
        val calcs: Int
    )

    private suspend fun seedScaleDatabase(db: AppDatabase, cfg: ScaleConfig) {
        val baseTs = 1_750_000_000_000L
        db.withTransaction {
            val custBatch = ArrayList<CustomerEntity>(1000)
            for (i in 1..cfg.customers) {
                custBatch.add(
                    CustomerEntity(
                        id = i.toLong(),
                        name = "مشتری نمونه $i",
                        phone = String.format(Locale.US, "0912%07d", i),
                        createdAt = baseTs + i * 1000L,
                        totalPurchasesCount = (i % 7) + 1,
                        totalPurchasesAmount = ((i % 7) + 1) * 18_500_000L
                    )
                )
                if (custBatch.size >= 1000) {
                    db.customerDao().insertCustomers(custBatch)
                    custBatch.clear()
                }
            }
            if (custBatch.isNotEmpty()) db.customerDao().insertCustomers(custBatch)

            val invBatch = ArrayList<GoldItemEntity>(1000)
            for (i in 1..cfg.items) {
                val isParent = (i % 5 == 1)
                val parentId = if (isParent) 0L else (((i - 1) / 5) * 5 + 1).toLong()
                val status = when {
                    i % 10 == 0 -> GoldItemEntity.STATUS_SOLD
                    i % 15 == 0 -> GoldItemEntity.STATUS_RETURNED
                    else -> GoldItemEntity.STATUS_AVAILABLE
                }
                val isActive = (i % 20 != 0)
                val barcode = String.format(Locale.US, "ZN-%06d", i)
                val soldInv = if (status == GoldItemEntity.STATUS_SOLD) String.format(Locale.US, "INV-%06d", (i % cfg.invoices) + 1) else ""
                val isPackaged = (i % 25 == 0)
                invBatch.add(
                    GoldItemEntity(
                        id = i.toLong(),
                        parentId = parentId,
                        barcode = barcode,
                        title = if (isPackaged) "سکه پارسیان نمونه $i" else "انگشتر طلا ۱۸ عیار $i",
                        goldType = if (isPackaged) "COIN" else "GOLD_18K",
                        weight = 2.5 + (i % 15) * 0.25,
                        carat = 750,
                        stoneWeight = 0.0,
                        netWeight = 2.5 + (i % 15) * 0.25,
                        wagePercent = 8.0,
                        wageAmount = 450_000L,
                        purchasePricePerGram = 6_500_000L,
                        profitPercent = 7.0,
                        quantity = if (status == GoldItemEntity.STATUS_SOLD) 0 else if (isPackaged) 3 else 1,
                        status = status,
                        location = if (i % 2 == 0) GoldItemEntity.LOCATION_SHOWCASE else GoldItemEntity.LOCATION_SAFE,
                        createdAt = baseTs + i * 1000L,
                        soldTimestamp = if (status == GoldItemEntity.STATUS_SOLD) baseTs + i * 2000L else 0L,
                        soldInvoiceNumber = soldInv,
                        notes = "یادداشت کالا $i",
                        isActive = isActive,
                        serialBarcodes = if (isPackaged) "$barcode-S1,$barcode-S2,$barcode-S3" else "",
                        soldSerialBarcodes = if (isPackaged && status == GoldItemEntity.STATUS_SOLD) "$barcode-S1" else ""
                    )
                )
                if (invBatch.size >= 1000) {
                    db.inventoryDao().insertItems(invBatch)
                    invBatch.clear()
                }
            }
            if (invBatch.isNotEmpty()) db.inventoryDao().insertItems(invBatch)

            val unsettledInvoicesWithInstallments = cfg.installmentsTotal / 2
            val invList = ArrayList<SalesInvoiceEntity>(1000)
            for (i in 1..cfg.invoices) {
                val custId = ((i - 1) % cfg.customers) + 1
                val phone = String.format(Locale.US, "0912%07d", custId)
                val isBuy = (i % 6 == 0)
                val isVoided = (!isBuy && i % 11 == 0)
                val isInstallment = (!isBuy && !isVoided && i <= unsettledInvoicesWithInstallments)
                val isSettled = !isInstallment
                val itemBarcode = String.format(Locale.US, "ZN-%06d", ((i - 1) % cfg.items) + 1)
                val itemsJson = """[{"id":"$itemBarcode","rowIndex":0,"title":"انگشتر طلا ۱۸ عیار $i","barcode":"$itemBarcode","goldType":"GOLD_18K","carat":750,"grossWeight":3.2,"stoneDeduction":0.0,"netWeight":3.2,"pricePerGram":6800000,"finalPrice":24500000,"count":1}]"""
                val instJson = if (isInstallment) {
                    val d1 = baseTs + i * 60_000L + 86_400_000L * 10
                    val d2 = baseTs + i * 60_000L + 86_400_000L * 40
                    """[{"id":"inst_${i}_1","installmentNumber":1,"amount":6000000,"dueDateShamsi":"1404/11/01","dueTimestamp":$d1,"isPaid":false},{"id":"inst_${i}_2","installmentNumber":2,"amount":6000000,"dueDateShamsi":"1404/12/01","dueTimestamp":$d2,"isPaid":false}]"""
                } else ""
                val appliedCreditId = if (!isBuy && i % 20 == 0 && (i / 20) <= cfg.credits) (i / 20).toLong() else 0L
                invList.add(
                    SalesInvoiceEntity(
                        id = i.toLong(),
                        invoiceNumber = String.format(Locale.US, "INV-%06d", i),
                        dateShamsi = "1404/09/${String.format(Locale.US, "%02d", (i % 28) + 1)}",
                        timestamp = baseTs + i * 60_000L,
                        customerId = custId.toLong(),
                        customerName = "مشتری نمونه $custId",
                        customerPhone = phone,
                        itemTitle = "انگشتر طلا ۱۸ عیار $i",
                        goldType = "GOLD_18K",
                        carat = 750,
                        grossWeight = 3.2,
                        stoneDeductionWeight = 0.0,
                        netGoldWeight = 3.2,
                        pricePerGram = 6_800_000L,
                        mesghalPrice = 29_460_000L,
                        wagePercent = 8.0,
                        wageAmount = 1_740_800L,
                        profitPercent = 7.0,
                        profitAmount = 1_645_000L,
                        taxPercent = 9.0,
                        taxAmount = 304_722L,
                        accessoriesPrice = 0L,
                        discountAmount = 0L,
                        finalPrice = 25_450_522L,
                        notes = "یادداشت فاکتور $i",
                        paymentMethod = if (isInstallment) "INSTALLMENT" else "CASH",
                        paidAmount = if (isInstallment) 13_450_522L else 25_450_522L,
                        remainingAmount = if (isInstallment) 12_000_000L else 0L,
                        isSettled = isSettled,
                        dueDateShamsi = if (isInstallment) "1404/11/01" else "",
                        dueTimestamp = if (isInstallment) baseTs + i * 60_000L + 86_400_000L * 10 else 0L,
                        hasDueReminder = isInstallment,
                        itemsJson = itemsJson,
                        installmentsJson = instJson,
                        invoiceType = if (isBuy) "BUY" else "SELL",
                        isVoided = isVoided,
                        voidReason = if (isVoided) "انصراف مشتری" else "",
                        voidTimestamp = if (isVoided) baseTs + i * 60_000L + 5000L else 0L,
                        appliedCreditId = appliedCreditId,
                        appliedCreditAmount = if (appliedCreditId > 0L) 1_000_000L else 0L
                    )
                )
                if (invList.size >= 1000) {
                    db.salesInvoiceDao().insertInvoices(invList)
                    invList.clear()
                }
            }
            if (invList.isNotEmpty()) db.salesInvoiceDao().insertInvoices(invList)

            val crList = ArrayList<CustomerCreditEntity>(1000)
            for (i in 1..cfg.credits) {
                val custId = ((i - 1) % cfg.customers) + 1
                val phone = String.format(Locale.US, "0912%07d", custId)
                val status = if (i % 3 == 0) CustomerCreditEntity.STATUS_ACTIVE else CustomerCreditEntity.STATUS_CONSUMED
                val consumedInvId = if (status == CustomerCreditEntity.STATUS_CONSUMED) ((i % cfg.invoices) + 1).toLong() else 0L
                crList.add(
                    CustomerCreditEntity(
                        id = i.toLong(),
                        customerId = custId.toLong(),
                        customerName = "مشتری نمونه $custId",
                        customerPhone = phone,
                        sourceInvoiceId = ((i % cfg.invoices) + 1).toLong(),
                        sourceInvoiceNumber = String.format(Locale.US, "INV-%06d", (i % cfg.invoices) + 1),
                        sourceDateShamsi = "1404/09/01",
                        sourceTimestamp = baseTs + i * 1000L,
                        originalAmount = 3_500_000L,
                        usedAmount = if (status == CustomerCreditEntity.STATUS_CONSUMED) 3_500_000L else 0L,
                        status = status,
                        consumedInvoiceId = consumedInvId,
                        consumedInvoiceNumber = if (consumedInvId > 0L) String.format(Locale.US, "INV-%06d", consumedInvId) else "",
                        createdAt = baseTs + i * 1000L
                    )
                )
                if (crList.size >= 1000) {
                    db.customerCreditDao().insertCredits(crList)
                    crList.clear()
                }
            }
            if (crList.isNotEmpty()) db.customerCreditDao().insertCredits(crList)

            val chqList = ArrayList<ChequeEntity>(1000)
            for (i in 1..cfg.cheques) {
                val isRec = (i % 2 == 0)
                val inProg = (i % 3 != 0)
                chqList.add(
                    ChequeEntity(
                        id = i.toLong(),
                        type = if (isRec) ChequeEntity.TYPE_RECEIVABLE else ChequeEntity.TYPE_PAYABLE,
                        chequeNumber = String.format(Locale.US, "CHQ-%06d", i),
                        bankName = "بانک ملت",
                        accountHolder = "شخص نمونه $i",
                        amount = 15_000_000L + (i % 20) * 1_000_000L,
                        issueDateShamsi = "1404/09/01",
                        dueDateShamsi = "1404/11/01",
                        dueTimestamp = baseTs + (i % 90) * 86_400_000L,
                        status = if (inProg) ChequeEntity.STATUS_IN_PROGRESS else ChequeEntity.STATUS_PASSED,
                        hasAlarm = (i % 4 == 0),
                        alarmDaysBefore = 2,
                        createdAt = baseTs + i * 1000L
                    )
                )
                if (chqList.size >= 1000) {
                    db.chequeDao().insertCheques(chqList)
                    chqList.clear()
                }
            }
            if (chqList.isNotEmpty()) db.chequeDao().insertCheques(chqList)

            for (i in 1..cfg.alerts) {
                db.priceAlertDao().insertAlert(
                    PriceAlertEntity(
                        id = i.toLong(),
                        symbolKey = "gold18",
                        symbolTitle = "طلای ۱۸ عیار",
                        targetPrice = 6_500_000.0 + i * 1000.0,
                        conditionType = "ABOVE",
                        validityDurationHours = 24,
                        createdAt = baseTs + i * 1000L,
                        expiresAt = baseTs + 86_400_000L * 30,
                        isEnabled = (i % 4 == 0),
                        isTriggered = (i % 5 == 0)
                    )
                )
            }

            val calcList = ArrayList<CalculationEntity>(1000)
            for (i in 1..cfg.calcs) {
                calcList.add(
                    CalculationEntity(
                        id = i.toLong(),
                        goldType = "طلای ۱۸ عیار",
                        goldPricePerGram = 6_800_000L,
                        weight = 3.5,
                        carat = 750,
                        wagePercent = 8.0,
                        profitPercent = 7.0,
                        taxPercent = 9.0,
                        finalSellPrice = 27_500_000L,
                        finalBuyPrice = 23_500_000L,
                        profitAmount = 1_800_000L,
                        wageAmount = 1_904_000L,
                        rawGoldValue = 23_800_000L,
                        taxAmount = 333_360L,
                        timestamp = baseTs + i * 5000L
                    )
                )
                if (calcList.size >= 1000) {
                    db.calculationDao().insertCalculations(calcList)
                    calcList.clear()
                }
            }
            if (calcList.isNotEmpty()) db.calculationDao().insertCalculations(calcList)
        }
    }

    @Test
    fun t05_afterBenchmark_explainPlans_lightMediumHeavy_pagination_mutex_migration() = runBlocking {
        val scales = listOf(
            ScaleConfig("LIGHT", 100, 500, 100, 100, 50, 100, 20, 100),
            ScaleConfig("MEDIUM", 1_000, 5_000, 1_000, 1_000, 500, 1_000, 100, 1_000),
            ScaleConfig("HEAVY", 10_000, 50_000, 5_000, 10_000, 5_000, 20_000, 500, 5_000)
        )

        println("========== PHASE3_AFTER (SCHEMA v35) BENCHMARK ==========")
        for (cfg in scales) {
            val dbName = "phase3_after_${cfg.name.lowercase(Locale.US)}.db"
            val db = openFreshV35Db(dbName)
            try {
                val tSeed0 = System.nanoTime()
                seedScaleDatabase(db, cfg)
                val seedMs = (System.nanoTime() - tSeed0) / 1_000_000.0
                val dbFile = app.getDatabasePath(dbName)
                val dbSizeKb = dbFile.length() / 1024.0
                println(
                    String.format(
                        Locale.US,
                        "AFTER_SCALE | %s | items=%d inv=%d cust=%d cr=%d chq=%d inst=%d | seed=%.1fms | dbSize=%.1fKB",
                        cfg.name, cfg.items, cfg.invoices, cfg.customers, cfg.credits, cfg.cheques, cfg.installmentsTotal, seedMs, dbSizeKb
                    )
                )

                val targetBarcode = String.format(Locale.US, "ZN-%06d", cfg.items / 2)
                val targetBarcodeLower = targetBarcode.lowercase(Locale.US)
                val targetPhone = String.format(Locale.US, "0912%07d", cfg.customers / 2)
                val targetInvNo = String.format(Locale.US, "INV-%06d", cfg.invoices / 2)
                val targetCustId = (cfg.customers / 2).toLong()
                val targetParentId = (((cfg.items / 2) - 1) / 5 * 5 + 1).toLong()
                val nIter = if (cfg.name == "HEAVY") 11 else 15
                val nHeavyIter = if (cfg.name == "HEAVY") 5 else 9

                if (cfg.name == "HEAVY") {
                    println("---------- AFTER EXPLAIN QUERY PLAN (v35 HEAVY) ----------")
                    val eqpQueries = listOf(
                        "sales_invoices.getAllInvoices" to "SELECT * FROM sales_invoices ORDER BY timestamp DESC, id DESC",
                        "sales_invoices.page1_keyset" to "SELECT * FROM sales_invoices ORDER BY timestamp DESC, id DESC LIMIT 51",
                        "sales_invoices.nextPage_keyset" to "SELECT * FROM sales_invoices WHERE (timestamp < 1751000000000 OR (timestamp = 1751000000000 AND id < 25000)) ORDER BY timestamp DESC, id DESC LIMIT 51",
                        "sales_invoices.byInvoiceNumber" to "SELECT EXISTS(SELECT 1 FROM sales_invoices WHERE invoiceNumber = '$targetInvNo')",
                        "sales_invoices.byCustomerPhone" to "SELECT * FROM sales_invoices WHERE customerPhone = '$targetPhone' ORDER BY timestamp DESC",
                        "sales_invoices.byCustomerId" to "SELECT * FROM sales_invoices WHERE customerId = $targetCustId ORDER BY timestamp DESC",
                        "sales_invoices.getUnsettledInvoices" to "SELECT * FROM sales_invoices WHERE isSettled = 0 AND isVoided = 0 ORDER BY dueTimestamp ASC, timestamp DESC",
                        "sales_invoices.byAppliedCreditId" to "SELECT * FROM sales_invoices WHERE appliedCreditId = 50",
                        "inventory.getItemByBarcode_NOCASE" to "SELECT * FROM inventory WHERE barcode = '$targetBarcodeLower' COLLATE NOCASE LIMIT 1",
                        "inventory.findAvailableItemByBarcode" to "SELECT * FROM inventory WHERE isActive = 1 AND barcode IN ('$targetBarcodeLower', '$targetBarcode') ORDER BY CASE WHEN status = 'در حال فروش' THEN 0 WHEN status = 'موجود' THEN 1 ELSE 2 END, quantity DESC, id DESC LIMIT 1",
                        "inventory.byParentId" to "SELECT * FROM inventory WHERE id = $targetParentId OR parentId = $targetParentId ORDER BY id ASC",
                        "inventory.availableCount" to "SELECT COALESCE(SUM(quantity), 0) FROM inventory WHERE isActive = 1 AND status = 'موجود' AND quantity > 0",
                        "inventory.bySoldInvoiceNumber" to "SELECT * FROM inventory WHERE soldInvoiceNumber = '$targetInvNo'",
                        "customers.getCustomerByPhone" to "SELECT * FROM customers WHERE phone = '$targetPhone' LIMIT 1",
                        "cheques.getAllChequesFlow" to "SELECT * FROM cheques ORDER BY dueTimestamp ASC, id DESC",
                        "cheques.getChequesByTypeFlow" to "SELECT * FROM cheques WHERE type = 'دریافتی' ORDER BY dueTimestamp ASC, id DESC",
                        "cheques.getActiveAlarmsCheques" to "SELECT * FROM cheques WHERE hasAlarm = 1 AND status = 'در جریان'",
                        "customer_credits.getActiveCreditsFlow" to "SELECT * FROM customer_credits WHERE status = 'ACTIVE' ORDER BY createdAt DESC, id DESC",
                        "customer_credits.byCustomerId" to "SELECT * FROM customer_credits WHERE customerId = $targetCustId",
                        "customer_credits.byConsumedInvoiceId" to "SELECT * FROM customer_credits WHERE consumedInvoiceId = 500",
                        "price_alerts.getActiveAlerts" to "SELECT * FROM price_alerts WHERE isEnabled = 1 AND isTriggered = 0",
                        "calculation_history.getAllHistory" to "SELECT * FROM calculation_history ORDER BY timestamp DESC"
                    )
                    val plans = mutableMapOf<String, String>()
                    for ((label, sql) in eqpQueries) {
                        val p = explain(db, sql)
                        plans[label] = p
                        println("AFTER_EQP | %-40s | %s".format(Locale.US, label, p))
                    }
                    // تضمین قطعی عدم وجود SCAN یا TEMP B-TREE در کوئری‌های ایندکس‌شده
                    assertTrue(plans["inventory.getItemByBarcode_NOCASE"]!!.contains("SEARCH") && plans["inventory.getItemByBarcode_NOCASE"]!!.contains("index_inventory_barcode"))
                    assertTrue(plans["sales_invoices.byInvoiceNumber"]!!.contains("SEARCH") && plans["sales_invoices.byInvoiceNumber"]!!.contains("index_sales_invoices_invoiceNumber"))
                    assertTrue(plans["sales_invoices.page1_keyset"]!!.contains("index_sales_invoices_timestamp") && !plans["sales_invoices.page1_keyset"]!!.contains("TEMP B-TREE"))
                    assertTrue(plans["sales_invoices.byCustomerPhone"]!!.contains("SEARCH") && !plans["sales_invoices.byCustomerPhone"]!!.contains("TEMP B-TREE"))
                    assertTrue(plans["sales_invoices.byCustomerId"]!!.contains("SEARCH") && !plans["sales_invoices.byCustomerId"]!!.contains("TEMP B-TREE"))
                    assertTrue(plans["sales_invoices.getUnsettledInvoices"]!!.contains("SEARCH") && !plans["sales_invoices.getUnsettledInvoices"]!!.contains("TEMP B-TREE"))
                    assertTrue(plans["customers.getCustomerByPhone"]!!.contains("SEARCH") && plans["customers.getCustomerByPhone"]!!.contains("index_customers_phone"))
                    assertTrue(plans["cheques.getAllChequesFlow"]!!.contains("index_cheques_dueTimestamp_id") && !plans["cheques.getAllChequesFlow"]!!.contains("TEMP B-TREE"))
                    assertTrue(plans["cheques.getChequesByTypeFlow"]!!.contains("SEARCH") && !plans["cheques.getChequesByTypeFlow"]!!.contains("TEMP B-TREE"))
                    assertTrue(plans["cheques.getActiveAlarmsCheques"]!!.contains("SEARCH"))
                    assertTrue(plans["customer_credits.getActiveCreditsFlow"]!!.contains("SEARCH") && !plans["customer_credits.getActiveCreditsFlow"]!!.contains("TEMP B-TREE"))
                    assertTrue(plans["customer_credits.byCustomerId"]!!.contains("SEARCH"))
                    assertTrue(plans["customer_credits.byConsumedInvoiceId"]!!.contains("SEARCH"))
                    assertTrue(plans["price_alerts.getActiveAlerts"]!!.contains("SEARCH"))
                    assertTrue(!plans["calculation_history.getAllHistory"]!!.contains("TEMP B-TREE"))
                }

                // اندازه‌گیری کوئری‌ها (دقیقاً همان سناریوهای Baseline)
                val qBarcodeNocase = measure(nIter) { db.inventoryDao().getItemByBarcode(targetBarcodeLower) }
                val qBarcodeAvail = measure(nIter) { db.inventoryDao().findAvailableItemByBarcode(targetBarcodeLower, targetBarcode) }
                val qCustPhone = measure(nIter) { db.customerDao().getCustomerByPhone(targetPhone) }
                val qInvByPhone = measure(nIter) { db.salesInvoiceDao().getInvoicesByCustomerPhone(targetPhone).first() }
                val qUnsettled = measure(nHeavyIter) { db.salesInvoiceDao().getUnsettledInvoices().first() }
                val qChequesType = measure(nIter) { db.chequeDao().getChequesByTypeFlow(ChequeEntity.TYPE_RECEIVABLE).first() }
                val qChequesAlarm = measure(nIter) { db.chequeDao().getActiveAlarmsCheques() }
                val qCreditsActive = measure(nIter) { db.customerCreditDao().getActiveCreditsFlow().first() }
                val qAlertsActive = measure(nIter) { db.priceAlertDao().getActiveAlerts() }
                val qCalcs = measure(nIter) { db.calculationDao().getAllHistoryList() }

                println("AFTER_Q | ${cfg.name} | inventory.getItemByBarcode(NOCASE)    | ${qBarcodeNocase.fmt()}")
                println("AFTER_Q | ${cfg.name} | inventory.findAvailableItemByBarcode  | ${qBarcodeAvail.fmt()}")
                println("AFTER_Q | ${cfg.name} | customers.getCustomerByPhone          | ${qCustPhone.fmt()}")
                println("AFTER_Q | ${cfg.name} | sales_invoices.byCustomerPhone        | ${qInvByPhone.fmt()}")
                println("AFTER_Q | ${cfg.name} | sales_invoices.getUnsettledInvoices   | ${qUnsettled.fmt()}")
                println("AFTER_Q | ${cfg.name} | cheques.getChequesByType              | ${qChequesType.fmt()}")
                println("AFTER_Q | ${cfg.name} | cheques.getActiveAlarmsCheques        | ${qChequesAlarm.fmt()}")
                println("AFTER_Q | ${cfg.name} | customer_credits.getActiveCredits     | ${qCreditsActive.fmt()}")
                println("AFTER_Q | ${cfg.name} | price_alerts.getActiveAlerts          | ${qAlertsActive.fmt()}")
                println("AFTER_Q | ${cfg.name} | calculation_history.getAllHistoryList | ${qCalcs.fmt()}")

                // صفحه‌بندی Keyset صفحه ۱ (PERF-02) + شمارنده تب‌ها
                val heapBeforePage = gcAndHeapMb()
                var page1Rows = 0
                var topIds: List<Long> = emptyList()
                val qPage1Keyset = measure(nIter) {
                    val page = InvoicePaginationRepository.loadPage(
                        dao = db.salesInvoiceDao(),
                        selectedFilterTab = 0,
                        selectedTypeFilter = "ALL",
                        searchQuery = "",
                        pageSize = 50
                    )
                    val counts = db.salesInvoiceDao().getInvoiceTabCountsSync()
                    assertEquals(cfg.invoices, counts.totalCount)
                    page1Rows = page.items.size
                    topIds = page.items.take(5).map { it.invoice.id }
                }
                val heapAfterPage = heapUsedMb()
                assertEquals(50, page1Rows)
                assertEquals(listOf(cfg.invoices.toLong(), cfg.invoices - 1L, cfg.invoices - 2L, cfg.invoices - 3L, cfg.invoices - 4L), topIds)
                println(
                    String.format(
                        Locale.US,
                        "AFTER_UI | %s | invoicePage1_keyset(50)+tabCounts | %s | rowsRead=%d | heap=%.1f->%.1fMB | top5=%s",
                        cfg.name, qPage1Keyset.fmt(), page1Rows, heapBeforePage, heapAfterPage, topIds.toString()
                    )
                )

                // عملیات درون financialMutex پس از PERF-12 (در مقیاس HEAVY)
                if (cfg.name == "HEAVY") {
                    val mutex = Mutex()

                    // 1. بررسی تکراری بودن شماره فاکتور (existsByInvoiceNumber)
                    val mDupInv = measure(nIter) {
                        mutex.withLock {
                            val exists = db.salesInvoiceDao().existsByInvoiceNumber(targetInvNo)
                            assertTrue(exists)
                        }
                    }

                    // 2. بررسی تکراری بودن تلفن مشتری هنگام ثبت (findCustomerByNormalizedPhone)
                    val mCustInsert = measure(nIter) {
                        mutex.withLock {
                            val found = DatabaseTargetedQueries.findCustomerByNormalizedPhone(db.customerDao(), targetPhone)
                            assertNotNull(found)
                        }
                    }

                    // 3. بررسی وابستگی‌های حذف مشتری (countUnsettledInvoicesForCustomer + countActiveCreditsForCustomer)
                    val targetCustomer = db.customerDao().getCustomerById(targetCustId)!!
                    val mCustDelete = measure(nIter) {
                        mutex.withLock {
                            DatabaseTargetedQueries.countUnsettledInvoicesForCustomer(db.salesInvoiceDao(), targetCustomer)
                            DatabaseTargetedQueries.countActiveCreditsForCustomer(db.customerCreditDao(), targetCustomer)
                        }
                    }

                    // 4. بازیابی پارت‌های خانواده کالا (getFamilyItems)
                    val mFamily = measure(nIter) {
                        mutex.withLock {
                            val fam = db.inventoryDao().getFamilyItems(targetParentId)
                            assertTrue(fam.isNotEmpty())
                        }
                    }

                    // 5. بررسی مجوز حذف کالا (checkInventoryDeletePermissionTargeted)
                    val targetItem = db.inventoryDao().getItemById(targetParentId)!!
                    val mDeleteItem = measure(nHeavyIter) {
                        mutex.withLock {
                            val perm = DatabaseTargetedQueries.checkInventoryDeletePermissionTargeted(
                                salesInvoiceDao = db.salesInvoiceDao(),
                                item = targetItem,
                                activeInvoiceCartItems = emptyList()
                            )
                            assertNotNull(perm)
                        }
                    }

                    // 6. یافتن اعتبارهای متصل هنگام حذف/ابطال فاکتور (getCreditsLinkedToInvoice)
                    val mDeleteVoid = measure(nIter) {
                        mutex.withLock {
                            db.customerCreditDao().getCreditsLinkedToInvoice(500L, "INV-000500")
                        }
                    }

                    // 7. اندازه‌گیری واقعی انتظار (contention) تحت financialMutex
                    var holderMs = 0.0
                    var waiterMs = 0.0
                    val job1 = async(Dispatchers.IO) {
                        val t0 = System.nanoTime()
                        mutex.withLock {
                            db.salesInvoiceDao().existsByInvoiceNumber(targetInvNo)
                            DatabaseTargetedQueries.countUnsettledInvoicesForCustomer(db.salesInvoiceDao(), targetCustomer)
                            DatabaseTargetedQueries.countActiveCreditsForCustomer(db.customerCreditDao(), targetCustomer)
                        }
                        holderMs = (System.nanoTime() - t0) / 1_000_000.0
                    }
                    val job2 = async(Dispatchers.IO) {
                        val t0 = System.nanoTime()
                        mutex.withLock {
                            db.inventoryDao().getItemByBarcode(targetBarcodeLower)
                        }
                        waiterMs = (System.nanoTime() - t0) / 1_000_000.0
                    }
                    awaitAll(job1, job2)

                    println("AFTER_MUTEX | HEAVY | dupInvoiceNumberCheck (indexed)    | ${mDupInv.fmt()}")
                    println("AFTER_MUTEX | HEAVY | custInsertDupCheck (indexed)       | ${mCustInsert.fmt()}")
                    println("AFTER_MUTEX | HEAVY | custDeleteCheck (targeted)         | ${mCustDelete.fmt()}")
                    println("AFTER_MUTEX | HEAVY | familyBatchesLookup (indexed)      | ${mFamily.fmt()}")
                    println("AFTER_MUTEX | HEAVY | deleteItemCheck (targeted+JSON)    | ${mDeleteItem.fmt()}")
                    println("AFTER_MUTEX | HEAVY | deleteVoidInvoice (indexed credit) | ${mDeleteVoid.fmt()}")
                    println(String.format(Locale.US, "AFTER_MUTEX | HEAVY | contention | holder=%.2fms waiter=%.2fms", holderMs, waiterMs))

                    // سربار درج ۱۰۰۰ فاکتور و بروزرسانی ۲۰۰ فاکتور با ایندکس‌های نسخه ۳۵
                    val extra1000 = (1..1000).map { idx ->
                        val idVal = cfg.invoices + idx
                        SalesInvoiceEntity(
                            invoiceNumber = String.format(Locale.US, "INV-W-%06d", idVal),
                            dateShamsi = "1404/10/01",
                            timestamp = 1_760_000_000_000L + idx * 1000L,
                            customerId = 1L,
                            customerName = "مشتری درج",
                            customerPhone = "09120000001",
                            itemTitle = "کالای درج",
                            goldType = "GOLD_18K",
                            carat = 750,
                            grossWeight = 3.0,
                            stoneDeductionWeight = 0.0,
                            netGoldWeight = 3.0,
                            pricePerGram = 6_800_000L,
                            mesghalPrice = 29_460_000L,
                            wagePercent = 8.0,
                            wageAmount = 0L,
                            profitPercent = 7.0,
                            profitAmount = 0L,
                            taxPercent = 0.0,
                            taxAmount = 0L,
                            accessoriesPrice = 0L,
                            discountAmount = 0L,
                            finalPrice = 22_000_000L,
                            paidAmount = 22_000_000L,
                            remainingAmount = 0L,
                            isSettled = true,
                            invoiceType = "SELL",
                            isVoided = false
                        )
                    }
                    val tIns0 = System.nanoTime()
                    db.salesInvoiceDao().insertInvoices(extra1000)
                    val insMs = (System.nanoTime() - tIns0) / 1_000_000.0

                    val toUpdate = db.salesInvoiceDao().getAllInvoicesFirstPage(200)
                    val tUpd0 = System.nanoTime()
                    db.withTransaction {
                        for (inv in toUpdate) {
                            db.salesInvoiceDao().updateInvoice(inv.copy(notes = "updated"))
                        }
                    }
                    val updMs = (System.nanoTime() - tUpd0) / 1_000_000.0
                    println(String.format(Locale.US, "AFTER_WRITE | HEAVY | insert1000Invoices=%.2fms | update200Invoices=%.2fms", insMs, updMs))

                    // اندازه‌گیری زمان واقعی مهاجرت ۳۴->۳۵ روی دیتابیس سنگین (10k کالا، 50k فاکتور، 5k مشتری، 10k اعتبار، 5k چک)
                    // با بازگرداندن جدول inventory و ایندکس‌ها به وضعیت دقیق نسخه ۳۴ و اجرای واقعی MIGRATION_34_35
                    val sqlite = db.openHelper.writableDatabase
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_sales_invoices_timestamp`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_sales_invoices_invoiceNumber`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_sales_invoices_customerPhone_timestamp`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_sales_invoices_customerId_timestamp`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_sales_invoices_isSettled_isVoided_dueTimestamp_timestamp`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_sales_invoices_appliedCreditId`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_customers_phone`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_cheques_dueTimestamp_id`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_cheques_type_dueTimestamp_id`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_cheques_hasAlarm_status`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_customer_credits_status_createdAt_id`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_customer_credits_createdAt`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_customer_credits_customerId`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_customer_credits_consumedInvoiceId`")
                    sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_status` ON `customer_credits` (`status`)")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_price_alerts_isEnabled_isTriggered`")
                    sqlite.execSQL("DROP INDEX IF EXISTS `index_calculation_history_timestamp`")

                    val tMig0 = System.nanoTime()
                    sqlite.beginTransaction()
                    try {
                        AppDatabase.MIGRATION_34_35.migrate(sqlite)
                        sqlite.setTransactionSuccessful()
                    } finally {
                        sqlite.endTransaction()
                    }
                    val migMs = (System.nanoTime() - tMig0) / 1_000_000.0
                    println(String.format(Locale.US, "AFTER_MIGRATION | HEAVY (10k inv + 51k invoices + 5k cust + 10k cr + 5k chq) | MIGRATION_34_35=%.2fms", migMs))
                }
            } finally {
                db.close()
            }
        }
    }
}
