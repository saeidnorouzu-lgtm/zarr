package com.example

import android.app.Application
import android.os.Looper
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupJsonStreamWriter
import com.example.data.backup.StreamingBackupRestoreEngine
import com.example.data.db.AppDatabase
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.DatabaseTargetedQueries
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryLookupResult
import com.example.data.db.InvoicePaginationRepository
import com.example.data.db.SalesInvoiceEntity
import com.example.data.db.SellerInvoicesPaginationController
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.RefundReceipt
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.InventoryStockChecker
import com.example.data.util.InvoicePaymentLogic
import com.example.data.util.SellerInvoicesListProcessor
import com.example.ui.components.ReturnDispositionScenario
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale
import java.util.Random
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * تست‌های هسته‌ای سخت‌سازی تکمیلی فاز ۳:
 * ۱) ایزوله‌سازی کامل بارکدهای قدیمی متداخل (zn-dup-99 و ZN-DUP-99) در فروش، تغییر وضعیت،
 *    قفل/آزادسازی، مرجوعی، جلوگیری از تغییر چندردیفه و سازگاری با Replace/Merge Restore.
 * ۲) اثبات معادل‌بودن ۱۰۰٪ بدون اتلاف (Lossless) برای checkInventoryDeletePermissionTargeted،
 *    hasModelFamilyInvoiceHistoryTargeted و کوئری‌های وابستگی مشتری در حالت‌های مرزی + Fuzz تصادفی.
 * ۳) تست مهاجرت ۳۴ به ۳۵ با حفظ sqlite_sequence (AUTOINCREMENT) پس از حذف رکوردهای انتهایی + حفظ بارکدهای متداخل.
 * ۴) هم‌ارزی جستجوی SQLite و Kotlin برای فارسی، انگلیسی، کاراکترهای خاص و حروف یونیکد دارای Case.
 * ۵) اندازه‌گیری واقعی رشد حافظه صفحه‌بندی و هزینه Refresh در مقیاس‌های ۵۰۰، ۵٬۰۰۰ و ۱۰٬۰۰۰ فاکتور.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarPhase3HardeningCoreTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getInstance(app)
        withContext(Dispatchers.IO) { db.clearAllTables() }
    }

    @After
    fun tearDown() = runBlocking {
        if (::db.isInitialized) {
            runCatching { withContext(Dispatchers.IO) { db.clearAllTables() } }
        }
    }

    private fun waitMain(latch: CountDownLatch, timeoutSec: Long = 10L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutSec * 1000L
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (latch.await(20L, TimeUnit.MILLISECONDS)) return true
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return latch.count == 0L
    }

    private fun waitUntil(timeoutMs: Long = 8_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    private fun makeGoldItem(
        barcode: String,
        title: String,
        weight: Double,
        status: String = GoldItemEntity.STATUS_AVAILABLE,
        quantity: Int = 1,
        soldInvoiceNumber: String = "",
        serialBarcodes: String = "",
        soldSerialBarcodes: String = ""
    ): GoldItemEntity = GoldItemEntity(
        barcode = barcode,
        title = title,
        goldType = "GOLD_18K",
        weight = weight,
        carat = 750,
        stoneWeight = 0.0,
        netWeight = weight,
        wagePercent = 7.0,
        profitPercent = 7.0,
        status = status,
        soldInvoiceNumber = soldInvoiceNumber,
        quantity = quantity,
        location = GoldItemEntity.LOCATION_SHOWCASE,
        isActive = true,
        serialBarcodes = serialBarcodes,
        soldSerialBarcodes = soldSerialBarcodes
    )

    private fun makeInvoice(
        invoiceNumber: String,
        customerName: String = "مشتری تست",
        customerPhone: String = "09120000001",
        customerId: Long = 0L,
        itemTitle: String = "النگو ۱۸ عیار",
        goldType: String = "GOLD_18K",
        grossWeight: Double = 3.0,
        netGoldWeight: Double = 3.0,
        pricePerGram: Long = 4_000_000L,
        finalPrice: Long = 12_000_000L,
        paidAmount: Long = finalPrice,
        remainingAmount: Long = 0L,
        isSettled: Boolean = remainingAmount == 0L,
        isVoided: Boolean = false,
        invoiceType: String = "SELL",
        timestamp: Long = 1_750_000_000_000L,
        itemsJson: String = "",
        returnedItemsJson: String = "",
        replacedByInvoiceNumber: String = ""
    ): SalesInvoiceEntity = SalesInvoiceEntity(
        invoiceNumber = invoiceNumber,
        dateShamsi = "1404/02/10",
        timestamp = timestamp,
        customerId = customerId,
        customerName = customerName,
        customerPhone = customerPhone,
        itemTitle = itemTitle,
        goldType = goldType,
        carat = 750,
        grossWeight = grossWeight,
        netGoldWeight = netGoldWeight,
        pricePerGram = pricePerGram,
        finalPrice = finalPrice,
        paidAmount = paidAmount,
        remainingAmount = remainingAmount,
        isSettled = isSettled,
        isVoided = isVoided,
        invoiceType = invoiceType,
        itemsJson = itemsJson,
        returnedItemsJson = returnedItemsJson,
        replacedByInvoiceNumber = replacedByInvoiceNumber
    )

    private suspend fun exportDbStreaming(targetFile: File): BackupJsonStreamWriter.StreamingWriteResult {
        return db.withTransaction {
            val source = BackupJsonStreamWriter.PagedDatabaseBackupSource(
                db = db,
                customersCount = db.customerDao().getCustomersCount(),
                invoicesCount = db.salesInvoiceDao().getInvoicesCount(),
                inventoryCount = db.inventoryDao().getInventoryCount(),
                customerCreditsCount = db.customerCreditDao().getCreditsCount(),
                meltBatchesCount = db.meltBatchDao().getMeltBatchesCount(),
                chequesCount = db.chequeDao().getChequesCount(),
                priceAlertsCount = db.priceAlertDao().getAlertsCount(),
                storeSettings = null
            )
            BackupJsonStreamWriter.writeBackupJsonToFileStreaming(
                source = source,
                targetFile = targetFile,
                maxJsonBytes = 64L * 1024L * 1024L,
                maxTotalRecords = 500_000
            )
        }
    }

    @Suppress("DEPRECATION")
    @Test
    fun t01_collidingLegacyBarcodesEndToEndIsolationAndRestoreCompatibility(): Unit = runBlocking {
        val invDao = db.inventoryDao()
        val invoiceDao = db.salesInvoiceDao()

        val idLower = invDao.insertItem(
            makeGoldItem(barcode = "zn-dup-99", title = "انگشتر ظریف قدیمی", weight = 4.25)
        )
        val idUpper = invDao.insertItem(
            makeGoldItem(barcode = "ZN-DUP-99", title = "دستبند سنگین قدیمی", weight = 11.80)
        )
        assertTrue(idLower > 0L && idUpper > 0L && idLower != idUpper)

        // ۱) بررسی بازیابی سخت‌گیرانه: تطابق دقیق قطعی است؛ تطابق مبهم هرگز یکی را خودسرانه انتخاب نمی‌کند
        val exactLower = DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerialStrict(invDao, "zn-dup-99")
        assertTrue(exactLower is InventoryLookupResult.Found)
        assertEquals(idLower, (exactLower as InventoryLookupResult.Found).item.id)

        val exactUpper = DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerialStrict(invDao, "ZN-DUP-99")
        assertTrue(exactUpper is InventoryLookupResult.Found)
        assertEquals(idUpper, (exactUpper as InventoryLookupResult.Found).item.id)

        val ambiguous = DatabaseTargetedQueries.resolveInventoryByBarcodeOrSerialStrict(invDao, "Zn-Dup-99")
        assertTrue("Mixed-case query against two colliding rows must return Ambiguous", ambiguous is InventoryLookupResult.Ambiguous)
        assertEquals(2, (ambiguous as InventoryLookupResult.Ambiguous).matches.size)

        // ۲) جلوگیری از تغییر چندردیفه در متدهای قدیمی بارکدی + دقت تک‌ردیفه متدهای id-محور
        assertEquals(0, invDao.lockItemForSale("zn-dup-99"))
        assertEquals(0, invDao.markItemAsSold("zn-dup-99", "SHOULD-NOT-APPLY", 123L))
        invDao.updateStatusByBarcode("zn-dup-99", GoldItemEntity.STATUS_SOLD)
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, invDao.getItemById(idLower)!!.status)
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, invDao.getItemById(idUpper)!!.status)

        assertEquals(1, invDao.lockItemForSaleById(idLower))
        assertEquals(GoldItemEntity.STATUS_IN_SALE, invDao.getItemById(idLower)!!.status)
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, invDao.getItemById(idUpper)!!.status)
        assertEquals(1, invDao.unlockItemById(idLower))
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, invDao.getItemById(idLower)!!.status)
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, invDao.getItemById(idUpper)!!.status)

        // کنترل یکتایی هنگام افزودن کالای جدید (نباید بارکد متداخل جدید ایجاد شود)
        assertNotNull(
            DatabaseTargetedQueries.findBarcodeOrSerialConflictToken(
                inventoryDao = invDao,
                candidateBaseBarcode = "Zn-Dup-99",
                quantity = 1,
                isPackaged = false
            )
        )

        // ۳) فروش واقعی از طریق GoldCalculatorViewModel روی zn-dup-99 -> نباید ZN-DUP-99 تغییر کند!
        val vm = GoldCalculatorViewModel(app)
        vm.onGoldPriceChanged("4200000")
        val scanLatch = CountDownLatch(1)
        var scanOk = false
        vm.scanAndAddGoldItemToInvoice("zn-dup-99") { ok ->
            scanOk = ok
            scanLatch.countDown()
        }
        assertTrue(waitMain(scanLatch))
        assertTrue(scanOk)
        assertEquals("zn-dup-99", vm.uiState.value.invoiceGoldItems.single().barcode)

        val saleLatch = CountDownLatch(1)
        val savedInvoiceRef = AtomicReference<SalesInvoiceEntity?>(null)
        vm.saveAndIssueInvoice(
            customerName = "خریدار تست برخورد",
            customerPhone = "09123334455",
            itemTitle = "انگشتر ظریف قدیمی",
            paymentMethod = "CASH",
            paidAmount = vm.uiState.value.invoiceGoldItems.sumOf { it.finalPrice },
            isSettled = true,
            onComplete = { inv ->
                savedInvoiceRef.set(inv)
                saleLatch.countDown()
            },
            onError = { saleLatch.countDown() }
        )
        assertTrue(waitMain(saleLatch))
        val soldInvoice = savedInvoiceRef.get()
        assertNotNull("Sale of exact colliding barcode zn-dup-99 must succeed", soldInvoice)

        val lowerAfterSale = invDao.getItemById(idLower)!!
        val upperAfterSale = invDao.getItemById(idUpper)!!
        assertEquals(GoldItemEntity.STATUS_SOLD, lowerAfterSale.status)
        assertEquals(0, lowerAfterSale.quantity)
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, upperAfterSale.status)
        assertEquals(1, upperAfterSale.quantity)
        assertEquals(11.80, upperAfterSale.weight, 0.0001)
        assertEquals("دستبند سنگین قدیمی", upperAfterSale.title)

        // ۴) تلاش برای اسکن و فروش بارکد مبهم ("Zn-Dup-99") -> باید متوقف شود و در صورت ورود به تراکنش Rollback کامل انجام شود
        val ambigScanLatch = CountDownLatch(1)
        var ambigScanOk = true
        vm.scanAndAddGoldItemToInvoice("Zn-Dup-99") { ok ->
            ambigScanOk = ok
            ambigScanLatch.countDown()
        }
        assertTrue(waitMain(ambigScanLatch))
        assertTrue("Ambiguous scan must be rejected", !ambigScanOk)

        // ایجاد دو رکورد دقیقاً هم‌بارکد قدیمی جهت تست Rollback واقعی تراکنش saveAndIssueInvoice هنگام ابهام
        val dupId1 = invDao.insertItem(makeGoldItem(barcode = "LEGACY-AMB-1", title = "تکراری ۱", weight = 3.0))
        val scanDup1Latch = CountDownLatch(1)
        var scanDup1Ok = false
        vm.scanAndAddGoldItemToInvoice("LEGACY-AMB-1") { ok ->
            scanDup1Ok = ok
            scanDup1Latch.countDown()
        }
        assertTrue(waitMain(scanDup1Latch))
        assertTrue(scanDup1Ok)
        // پیش از صدور فاکتور، یک رکورد متداخل دیگر با همان بارکد در دیتابیس وجود دارد
        val dupId2 = invDao.insertItem(makeGoldItem(barcode = "LEGACY-AMB-1", title = "تکراری ۲", weight = 6.0))
        val invoicesBeforeAmbiguous = invoiceDao.getInvoicesCount()
        val ambigSaleLatch = CountDownLatch(1)
        val ambigSaleErr = AtomicReference<String?>(null)
        vm.saveAndIssueInvoice(
            customerName = "تست رول‌بک ابهام",
            customerPhone = "09129998877",
            itemTitle = "تکراری ۱",
            paymentMethod = "CASH",
            paidAmount = vm.uiState.value.invoiceGoldItems.sumOf { it.finalPrice },
            isSettled = true,
            onComplete = { ambigSaleLatch.countDown() },
            onError = { err ->
                ambigSaleErr.set(err)
                ambigSaleLatch.countDown()
            }
        )
        assertTrue(waitMain(ambigSaleLatch))
        assertNotNull("Ambiguous invoice transaction must abort with clear error", ambigSaleErr.get())
        assertEquals("Ambiguous transaction must rollback invoice insert", invoicesBeforeAmbiguous, invoiceDao.getInvoicesCount())
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, invDao.getItemById(dupId1)!!.status)
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, invDao.getItemById(dupId2)!!.status)
        invDao.deleteById(dupId1)
        invDao.deleteById(dupId2)
        vm.clearInvoiceGoldItems()

        // ۵) مرجوعی فاکتور zn-dup-99 -> باید به والد idLower وصل شود و ZN-DUP-99 دست‌نخورده بماند
        val soldItems = InvoiceGoldItem.listFromJson(soldInvoice!!.itemsJson)
        val receipt = RefundReceipt(
            invoiceNumber = soldInvoice.invoiceNumber,
            refundReceiptNumber = "REF-DUP-1",
            dateShamsi = "1404/02/10",
            customerName = soldInvoice.customerName,
            customerPhone = soldInvoice.customerPhone,
            refundAmount = soldInvoice.paidAmount,
            refundMethod = "CASH",
            returnedItems = soldItems,
            notes = "مرجوعی تست برخورد"
        )
        vm.voidAndReturnSalesInvoice(
            invoice = soldInvoice,
            returnedItems = soldItems,
            voidReason = "مرجوعی تست برخورد",
            refundReceipt = receipt,
            scenario = ReturnDispositionScenario.REFUND_MONEY
        )
        waitUntil {
            runBlocking(Dispatchers.IO) {
                invoiceDao.getInvoiceById(soldInvoice.id)?.isVoided == true &&
                    invDao.getAllInventoryList().any { it.status == GoldItemEntity.STATUS_RETURNED }
            }
        }

        val upperAfterReturn = invDao.getItemById(idUpper)!!
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, upperAfterReturn.status)
        assertEquals(11.80, upperAfterReturn.weight, 0.0001)
        val returnedBatch = invDao.getAllInventoryList().firstOrNull { it.status == GoldItemEntity.STATUS_RETURNED }
        assertNotNull(returnedBatch)
        assertEquals("Returned batch must link to zn-dup-99 parent, not ZN-DUP-99", idLower, returnedBatch!!.parentId)

        // ۶) پشتیبان‌گیری و بازیابی Replace و Merge با وجود هر دو بارکد قدیمی متداخل
        val backupFile = File(app.cacheDir, "colliding_barcodes_backup.json")
        val exportMeta = exportDbStreaming(backupFile)

        // Replace Restore -> هر دو رکورد متداخل حفظ شوند
        val replaceSummary = StreamingBackupRestoreEngine.executeRestoreTransaction(
            db = db,
            replaceExisting = true,
            stagedBackupJsonFile = backupFile,
            payloadFallback = null,
            expectedTotalRecords = exportMeta.totalRecords,
            restoreCoroutineJob = null,
            expectedJsonSize = exportMeta.bytesWritten,
            expectedJsonSha256 = exportMeta.sha256Hex
        )
        assertTrue(replaceSummary.restoredInventoryCount >= 2)
        val afterReplace = invDao.getAllInventoryList()
        assertTrue(afterReplace.any { it.barcode == "zn-dup-99" && it.title == "انگشتر ظریف قدیمی" })
        assertTrue(afterReplace.any { it.barcode == "ZN-DUP-99" && it.title == "دستبند سنگین قدیمی" && it.weight == 11.80 })

        // Merge Restore روی دیتابیس دارای هر دو رکورد متداخل + یک کالای محلی جدید -> بدون تخریب رکوردهای موجود
        val extraId = invDao.insertItem(makeGoldItem(barcode = "ZN-EXTRA-ONLY-LOCAL", title = "کالای محلی", weight = 2.5))
        StreamingBackupRestoreEngine.executeRestoreTransaction(
            db = db,
            replaceExisting = false,
            stagedBackupJsonFile = backupFile,
            payloadFallback = null,
            expectedTotalRecords = exportMeta.totalRecords,
            restoreCoroutineJob = null,
            expectedJsonSize = exportMeta.bytesWritten,
            expectedJsonSha256 = exportMeta.sha256Hex
        )
        val afterMerge = invDao.getAllInventoryList()
        assertTrue(afterMerge.any { it.barcode == "zn-dup-99" })
        assertTrue(afterMerge.any { it.barcode == "ZN-DUP-99" && it.weight == 11.80 })
        assertTrue(afterMerge.any { it.id == extraId && it.barcode == "ZN-EXTRA-ONLY-LOCAL" })
        backupFile.delete()
    }

    @Test
    fun t02_losslessDeleteHistoryAndCustomerTargetedEquivalenceWithFuzz() = runBlocking {
        val invDao = db.inventoryDao()
        val invoiceDao = db.salesInvoiceDao()
        val custDao = db.customerDao()
        val creditDao = db.customerCreditDao()

        val edgeItems = listOf(
            makeGoldItem(barcode = "ZN123", title = "آیتم فاصله داخلی JSON", weight = 3.0),
            makeGoldItem(barcode = "ZN-NBSP-7", title = "آیتم فاصله یونیکد NBSP", weight = 4.0),
            makeGoldItem(barcode = "ZN-TAB-9", title = "آیتم تب و ارقام فارسی", weight = 5.0),
            makeGoldItem(barcode = "OLD/12/34", title = "آیتم اسلش JSON", weight = 6.0),
            makeGoldItem(barcode = "ZN-ESC-5", title = "آیتم یونیکد اسکیپ JSON", weight = 2.5),
            makeGoldItem(barcode = "ZN-CASE-INV", title = "آیتم شماره فاکتور حروف کوچک", weight = 7.0, status = GoldItemEntity.STATUS_SOLD, quantity = 0, soldInvoiceNumber = "  inv-ab-42  "),
            makeGoldItem(barcode = "PKG-50", title = "سکه تمام", weight = 8.13, quantity = 2, serialBarcodes = "PKG-50-S1,PKG-50-S2"),
            makeGoldItem(barcode = "ZN-ID-PREFIX", title = "آیتم پیشوند id", weight = 3.2),
            makeGoldItem(barcode = "ZN-PARTIAL-REM", title = "آیتم مرجوعی جزئی باقیمانده", weight = 4.5),
            makeGoldItem(barcode = "ZN-FULL-VOID", title = "آیتم باطل‌شده کامل", weight = 4.5, status = GoldItemEntity.STATUS_SOLD, quantity = 0, soldInvoiceNumber = "INV-VOID-FULL"),
            makeGoldItem(barcode = "ZN-FREE-SAFE", title = "آیتم آزاد بدون فاکتور", weight = 1.5)
        )
        val savedEdgeItems = edgeItems.map { it.copy(id = invDao.insertItem(it)) }

        val edgeInvoices = listOf(
            makeInvoice(
                invoiceNumber = "E-1", customerName = "ع1", customerPhone = "09121111111",
                itemsJson = """[{"id":"x1","title":"t","barcode":"ZN 123","goldType":"GOLD_18K","carat":750,"grossWeight":3.0,"netWeight":3.0,"finalPrice":1000000,"count":1}]"""
            ),
            makeInvoice(
                invoiceNumber = "E-2", customerName = "ع2", customerPhone = "09121111112",
                itemsJson = """[{"id":"x2","title":"t","barcode":"zn-\u00A0nbsp - 7","goldType":"GOLD_18K","carat":750,"grossWeight":4.0,"netWeight":4.0,"finalPrice":1000000,"count":1}]"""
            ),
            makeInvoice(
                invoiceNumber = "E-3", customerName = "ع3", customerPhone = "09121111113",
                itemsJson = """[{"id":"x3","title":"t","barcode":"zn-tab-\t۹","goldType":"GOLD_18K","carat":750,"grossWeight":5.0,"netWeight":5.0,"finalPrice":1000000,"count":1}]"""
            ),
            makeInvoice(
                invoiceNumber = "E-4", customerName = "ع4", customerPhone = "09121111114",
                itemsJson = """[{"id":"x4","title":"t","barcode":"OLD\/12\/34","goldType":"GOLD_18K","carat":750,"grossWeight":6.0,"netWeight":6.0,"finalPrice":1000000,"count":1}]"""
            ),
            makeInvoice(
                invoiceNumber = "E-5", customerName = "ع5", customerPhone = "09121111115",
                itemsJson = """[{"id":"x5","title":"t","barcode":"\u005AN-ESC-5","goldType":"GOLD_18K","carat":750,"grossWeight":2.5,"netWeight":2.5,"finalPrice":1000000,"count":1}]"""
            ),
            makeInvoice(
                invoiceNumber = " INV-AB-42 ", customerName = "ع6", customerPhone = "09121111116",
                itemsJson = """[]"""
            ),
            makeInvoice(
                invoiceNumber = "E-7", customerName = "ع7", customerPhone = "09121111117", itemTitle = "سکه",
                itemsJson = """[{"id":"x7","title":"سکه","barcode":"pkg - ٥٠ - s2","goldType":"COIN","carat":900,"grossWeight":1.0,"netWeight":0.0,"finalPrice":1000000,"count":1}]"""
            ),
            makeInvoice(
                invoiceNumber = "E-8", customerName = "ع8", customerPhone = "09121111118",
                itemsJson = """[{"id":"zn-id-prefix_uuid99","title":"تست","barcode":"","goldType":"GOLD_18K","carat":750,"grossWeight":3.2,"netWeight":3.2,"finalPrice":1000000,"count":1}]"""
            ),
            makeInvoice(
                invoiceNumber = "E-9", customerName = "ع9", customerPhone = "09121111119", isVoided = true,
                itemsJson = """[{"id":"p1","title":"ت1","barcode":"ZN-PARTIAL-REM","goldType":"GOLD_18K","carat":750,"grossWeight":4.5,"netWeight":4.5,"finalPrice":1000000,"count":1},{"id":"p2","title":"ت2","barcode":"ZN-RET-OTHER","goldType":"GOLD_18K","carat":750,"grossWeight":2.0,"netWeight":2.0,"finalPrice":1000000,"count":1}]""",
                returnedItemsJson = """[{"id":"p2","title":"ت2","barcode":"ZN-RET-OTHER","goldType":"GOLD_18K","carat":750,"grossWeight":2.0,"netWeight":2.0,"finalPrice":1000000,"count":1}]"""
            ),
            makeInvoice(
                invoiceNumber = "INV-VOID-FULL", customerName = "ع10", customerPhone = "09121111120", isVoided = true,
                itemsJson = """[{"id":"vf","title":"ت","barcode":"ZN-FULL-VOID","goldType":"GOLD_18K","carat":750,"grossWeight":4.5,"netWeight":4.5,"finalPrice":1000000,"count":1}]"""
            )
        )
        invoiceDao.insertInvoices(edgeInvoices)

        // Fuzz تصادفی: ۱۰۰ کالا در برابر ۲۰۰ فاکتور با فاصله/ارقام/حالات مختلف
        val rnd = Random(20260403L)
        val fuzzItems = (1..100).map { i ->
            val bc = "FZ-%03d".format(i)
            val status = when {
                i % 17 == 0 -> GoldItemEntity.STATUS_SOLD
                i % 19 == 0 -> GoldItemEntity.STATUS_RETURNED
                else -> GoldItemEntity.STATUS_AVAILABLE
            }
            makeGoldItem(
                barcode = bc,
                title = "کالای فازی $i",
                weight = 1.0 + (i % 10),
                status = status,
                quantity = if (status == GoldItemEntity.STATUS_SOLD) 0 else 2,
                soldInvoiceNumber = if (status == GoldItemEntity.STATUS_SOLD) "FZ-INV-$i" else ""
            )
        }.map { it.copy(id = invDao.insertItem(it)) }

        val fuzzInvoices = (1..200).map { j ->
            val targetIdx = rnd.nextInt(100) + 1
            val rawCode = when (j % 5) {
                0 -> "fz - %03d".format(targetIdx)
                1 -> "FZ-%03d".format(targetIdx).replace('0', '۰').replace('1', '۱')
                2 -> "FZ-\u00A0%03d".format(targetIdx)
                3 -> "FZ-%03d".format(targetIdx)
                else -> "UNRELATED-$j"
            }
            val isBuy = j % 7 == 0
            val isVoided = j % 6 == 0
            makeInvoice(
                invoiceNumber = if (j % 11 == 0) "fz-inv-$targetIdx" else "FZ-RND-$j",
                customerName = "مشتری $j",
                customerPhone = "0912%07d".format(j),
                invoiceType = if (isBuy) "BUY" else "SELL",
                isVoided = isVoided,
                itemsJson = """[{"id":"f$j","title":"ت","barcode":"$rawCode","goldType":"GOLD_18K","carat":750,"grossWeight":2.0,"netWeight":2.0,"finalPrice":2000000,"count":1}]"""
            )
        }
        invoiceDao.insertInvoices(fuzzInvoices)

        val allInvoicesFullScan = invoiceDao.getAllInvoicesList()
        for (item in savedEdgeItems + fuzzItems) {
            val expected = InventoryStockChecker.checkDeletePermission(
                item = item,
                activeInvoiceCartItems = emptyList(),
                allSalesInvoices = allInvoicesFullScan
            )
            val actual = DatabaseTargetedQueries.checkInventoryDeletePermissionTargeted(
                salesInvoiceDao = invoiceDao,
                item = item,
                activeInvoiceCartItems = emptyList()
            )
            assertEquals("DeleteDecision mismatch for barcode=${item.barcode}", expected, actual)
        }

        // رفتار محافظه‌کارانه هنگام JSON خراب در hasModelFamilyInvoiceHistoryTargeted
        val corruptInvId = invoiceDao.insertInvoice(
            makeInvoice(
                invoiceNumber = "CORRUPT-99",
                customerName = "خراب",
                customerPhone = "",
                itemTitle = "نامربوط",
                itemsJson = "{not_valid_json!!!"
            )
        )
        assertTrue(
            "Corrupt JSON must conservatively lock model family edit",
            DatabaseTargetedQueries.hasModelFamilyInvoiceHistoryTargeted(
                salesInvoiceDao = invoiceDao,
                familyBatches = listOf(savedEdgeItems.last())
            )
        )
        invoiceDao.deleteInvoice(invoiceDao.getInvoiceById(corruptInvId)!!)

        // --- معادل‌بودن ۱۰۰٪ کوئری‌های وابستگی مشتری ---
        val edgeCustomers = listOf(
            CustomerEntity(name = "مشتری بدون تلفن", phone = ""),
            CustomerEntity(name = "Élodie Dupont", phone = ""),
            CustomerEntity(name = "زهرا کریمی", phone = "09127778899"),
            CustomerEntity(name = "رضا محمدی", phone = " ۰۹۱۳۴۴۴۵۵۶۶ ")
        ).map { it.copy(id = custDao.insertCustomer(it)) }

        val custEdgeInvoices = listOf(
            makeInvoice(
                invoiceNumber = "C-EDGE-1",
                customerId = 0L,
                customerName = "\tمشتری بدون تلفن\u00A0",
                customerPhone = "09128889900",
                finalPrice = 5_000_000L,
                paidAmount = 3_000_000L,
                remainingAmount = 2_000_000L,
                isSettled = false
            ),
            makeInvoice(
                invoiceNumber = "C-EDGE-2",
                customerId = 0L,
                customerName = "élodie dupont",
                customerPhone = "",
                finalPrice = 3_000_000L,
                paidAmount = 2_000_000L,
                remainingAmount = 1_000_000L,
                isSettled = false
            ),
            makeInvoice(
                invoiceNumber = "C-EDGE-3",
                customerId = 0L,
                customerName = "نام متفاوت",
                customerPhone = " ۰۹۱۲۷۷۷۸۸۹۹ ",
                finalPrice = 4_000_000L,
                paidAmount = 0L,
                remainingAmount = 4_000_000L,
                isSettled = false
            ),
            makeInvoice(
                invoiceNumber = "C-EDGE-4",
                customerId = 0L,
                customerName = "نام دیگر",
                customerPhone = "٠٩١٣٤٤٤٥٥٦٦",
                finalPrice = 6_000_000L,
                paidAmount = 3_000_000L,
                remainingAmount = 3_000_000L,
                isSettled = false
            )
        )
        invoiceDao.insertInvoices(custEdgeInvoices)

        val custEdgeCredits = listOf(
            CustomerCreditEntity(
                customerId = 0L,
                customerName = "\tمشتری بدون تلفن\u00A0",
                customerPhone = "09128889900",
                originalAmount = 1_500_000L,
                status = CustomerCreditEntity.STATUS_ACTIVE,
                creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN
            ),
            CustomerCreditEntity(
                customerId = 0L,
                customerName = "élodie dupont",
                customerPhone = "",
                originalAmount = 2_000_000L,
                status = CustomerCreditEntity.STATUS_ACTIVE,
                creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN
            ),
            CustomerCreditEntity(
                customerId = 0L,
                customerName = "زهرا",
                customerPhone = "۰۹۱۲۷۷۷۸۸۹۹",
                originalAmount = 1_000_000L,
                usedAmount = 1_000_000L,
                status = CustomerCreditEntity.STATUS_ACTIVE,
                creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN
            ),
            CustomerCreditEntity(
                customerId = 0L,
                customerName = "رضا",
                customerPhone = "٠٩١٣٤٤٤٥٥٦٦",
                originalAmount = 2_500_000L,
                status = CustomerCreditEntity.STATUS_ACTIVE,
                creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN
            )
        )
        creditDao.insertCredits(custEdgeCredits)

        val allInvForCust = invoiceDao.getAllInvoicesList()
        val allCredForCust = creditDao.getAllCreditsList()
        for (cust in edgeCustomers) {
            val expLegacyInv = allInvForCust
                .filter { it.customerId == 0L && CustomerCreditCalculator.invoiceBelongsToCustomer(it, cust) }
                .map { it.id }.toSet()
            val actLegacyInv = DatabaseTargetedQueries.findLegacyUnlinkedInvoicesForCustomer(invoiceDao, cust)
                .map { it.id }.toSet()
            assertEquals("Legacy unlinked invoices mismatch for ${cust.name}", expLegacyInv, actLegacyInv)

            val expLegacyCred = allCredForCust
                .filter { it.customerId == 0L && CustomerCreditCalculator.creditBelongsToCustomer(it, cust) }
                .map { it.id }.toSet()
            val actLegacyCred = DatabaseTargetedQueries.findLegacyUnlinkedCreditsForCustomer(creditDao, cust)
                .map { it.id }.toSet()
            assertEquals("Legacy unlinked credits mismatch for ${cust.name}", expLegacyCred, actLegacyCred)

            val expUnsettled = allInvForCust.count {
                !it.isVoided && !it.isSettled &&
                    it.remainingAmount > InvoicePaymentLogic.SETTLEMENT_TOLERANCE &&
                    CustomerCreditCalculator.invoiceBelongsToCustomer(it, cust)
            }
            val actUnsettled = DatabaseTargetedQueries.countUnsettledInvoicesForCustomer(invoiceDao, cust)
            assertEquals("Unsettled count mismatch for ${cust.name}", expUnsettled, actUnsettled)

            val expActiveCred = allCredForCust.count {
                CustomerCreditCalculator.isCreditCurrentlyActive(it) &&
                    CustomerCreditCalculator.creditBelongsToCustomer(it, cust)
            }
            val actActiveCred = DatabaseTargetedQueries.countActiveCreditsForCustomer(creditDao, cust)
            assertEquals("Active credit count mismatch for ${cust.name}", expActiveCred, actActiveCred)
        }
    }

    @Test
    fun t03_migration34To35PreservesSqliteSequenceAndCollidingBarcodes() {
        val dbName = "mig_34_35_seq_test_${System.nanoTime()}.db"
        app.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(app)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(34) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE `inventory` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `parentId` INTEGER NOT NULL,
                                `barcode` TEXT NOT NULL,
                                `title` TEXT NOT NULL,
                                `goldType` TEXT NOT NULL,
                                `weight` REAL NOT NULL,
                                `carat` INTEGER NOT NULL,
                                `stoneWeight` REAL NOT NULL,
                                `netWeight` REAL NOT NULL,
                                `wagePercent` REAL NOT NULL,
                                `wageAmount` INTEGER NOT NULL,
                                `purchasePricePerGram` INTEGER NOT NULL,
                                `status` TEXT NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                `soldTimestamp` INTEGER NOT NULL,
                                `soldInvoiceNumber` TEXT NOT NULL,
                                `notes` TEXT NOT NULL,
                                `imageUri` TEXT NOT NULL,
                                `profitPercent` REAL NOT NULL,
                                `quantity` INTEGER NOT NULL,
                                `accessories` TEXT NOT NULL,
                                `location` TEXT NOT NULL,
                                `meltingFee` INTEGER NOT NULL,
                                `burnedExpense` INTEGER NOT NULL,
                                `assayNumber` TEXT NOT NULL,
                                `isActive` INTEGER NOT NULL,
                                `serialBarcodes` TEXT NOT NULL,
                                `soldSerialBarcodes` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE TABLE `sales_invoices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `invoiceNumber` TEXT NOT NULL, `customerPhone` TEXT NOT NULL, `customerId` INTEGER NOT NULL, `isSettled` INTEGER NOT NULL, `isVoided` INTEGER NOT NULL, `dueTimestamp` INTEGER NOT NULL, `appliedCreditId` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE `customers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `phone` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE `cheques` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `dueTimestamp` INTEGER NOT NULL, `hasAlarm` INTEGER NOT NULL, `status` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE `customer_credits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `customerPhone` TEXT NOT NULL, `customerId` INTEGER NOT NULL, `sourceInvoiceId` INTEGER NOT NULL, `consumedInvoiceId` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE `price_alerts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `isEnabled` INTEGER NOT NULL, `isTriggered` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE `calculation_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        try {
            val rawDb = helper.writableDatabase
            fun insertInvRow(barcode: String, title: String, weight: Double) {
                rawDb.execSQL(
                    """
                    INSERT INTO `inventory` (
                        `parentId`, `barcode`, `title`, `goldType`, `weight`, `carat`,
                        `stoneWeight`, `netWeight`, `wagePercent`, `wageAmount`, `purchasePricePerGram`,
                        `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`, `notes`,
                        `imageUri`, `profitPercent`, `quantity`, `accessories`, `location`,
                        `meltingFee`, `burnedExpense`, `assayNumber`, `isActive`,
                        `serialBarcodes`, `soldSerialBarcodes`
                    ) VALUES (0, ?, ?, 'GOLD_18K', ?, 750, 0.0, ?, 7.0, 0, 0, 'موجود', 1000, 0, '', '', '', 7.0, 1, '', 'ویترین', 0, 0, '', 1, '', '')
                    """.trimIndent(),
                    arrayOf<Any>(barcode, title, weight, weight)
                )
            }

            insertInvRow("zn-dup-99", "قدیمی کوچک", 4.1)
            insertInvRow("ZN-DUP-99", "قدیمی بزرگ", 9.7)
            for (i in 3..50) {
                insertInvRow("ZN-OLD-$i", "کالا $i", 2.0)
            }
            rawDb.execSQL("DELETE FROM `inventory` WHERE `id` >= 45")

            var seqBefore = 0L
            rawDb.query("SELECT seq FROM sqlite_sequence WHERE name = 'inventory'").use { c ->
                assertTrue(c.moveToFirst())
                seqBefore = c.getLong(0)
            }
            assertEquals(50L, seqBefore)

            AppDatabase.MIGRATION_34_35.migrate(rawDb)

            var seqAfter = 0L
            rawDb.query("SELECT seq FROM sqlite_sequence WHERE name = 'inventory'").use { c ->
                assertTrue(c.moveToFirst())
                seqAfter = c.getLong(0)
            }
            assertEquals("sqlite_sequence for inventory must stay 50 after migration", 50L, seqAfter)

            rawDb.query("SELECT COUNT(*) FROM sqlite_sequence WHERE name = 'inventory_v35'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }

            insertInvRow("ZN-AFTER-MIG", "کالای پس از مهاجرت", 3.3)
            var newId = 0L
            rawDb.query("SELECT id FROM inventory WHERE barcode = 'ZN-AFTER-MIG'").use { c ->
                assertTrue(c.moveToFirst())
                newId = c.getLong(0)
            }
            assertEquals("AUTOINCREMENT must NOT reuse deleted ID 45; expected 51", 51L, newId)

            val surviving = mutableListOf<Pair<String, Double>>()
            rawDb.query("SELECT barcode, weight FROM inventory WHERE barcode = 'zn-dup-99' COLLATE NOCASE ORDER BY id ASC").use { c ->
                while (c.moveToNext()) {
                    surviving.add(c.getString(0) to c.getDouble(1))
                }
            }
            assertEquals(listOf("zn-dup-99" to 4.1, "ZN-DUP-99" to 9.7), surviving)
        } finally {
            helper.close()
            app.deleteDatabase(dbName)
        }
    }

    @Test
    fun t04_unicodeAndSpecialCharSearchParityBetweenSqlAndKotlin() = runBlocking {
        val dao = db.salesInvoiceDao()
        val invoices = listOf(
            makeInvoice(invoiceNumber = "INV-100%", customerName = "علی رضایی", customerPhone = "09120000001", itemTitle = "النگو ۱۸ عیار", timestamp = 10_000L),
            makeInvoice(invoiceNumber = "INV_02", customerName = "Élodie Martin", customerPhone = "09120000002", itemTitle = "گوشواره", timestamp = 9_000L),
            makeInvoice(invoiceNumber = "INV\\03", customerName = "Ümit Demir", customerPhone = "09120000003", itemTitle = "زنجیر", timestamp = 8_000L),
            makeInvoice(invoiceNumber = "INV-04", customerName = "Борис Петров", customerPhone = "09120000004", itemTitle = "سکه تمام", timestamp = 7_000L),
            makeInvoice(invoiceNumber = "INV-05", customerName = "Alice Smith", customerPhone = "09120000005", itemTitle = "دستبند", timestamp = 6_000L, itemsJson = """[{"id":"b1","title":"دستبند","barcode":"ZN-αβ-99"}]""")
        )
        dao.insertInvoices(invoices)
        val allOrdered = dao.getAllInvoicesList()

        val queries = listOf(
            "علی",
            "النگو",
            "100%",
            "INV_02",
            "INV\\03",
            "élodie",
            "ÉLODIE",
            "ümit",
            "ÜMIT",
            "борис",
            "БОРИС",
            "alice",
            "ALICE",
            "zn-ΑΒ-99"
        )

        for (q in queries) {
            val expectedIds = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshot(
                allInvoices = allOrdered,
                searchQuery = q,
                selectedFilterTab = 0,
                selectedTypeFilter = "ALL"
            ).items.map { it.invoice.id }

            val pagedIds = mutableListOf<Long>()
            var cursorTs: Long? = null
            var cursorId: Long? = null
            while (true) {
                val page = InvoicePaginationRepository.loadPage(
                    dao = dao,
                    selectedFilterTab = 0,
                    selectedTypeFilter = "ALL",
                    searchQuery = q,
                    cursorTimestamp = cursorTs,
                    cursorId = cursorId,
                    pageSize = 2
                )
                pagedIds.addAll(page.items.map { it.invoice.id })
                if (!page.hasMore) break
                cursorTs = page.lastTimestamp
                cursorId = page.lastId
            }
            assertEquals("Search parity mismatch for query='$q'", expectedIds, pagedIds)
        }
    }

    @Test
    fun t05_paginationMemoryGrowthAndRefreshCostBenchmark() = runBlocking {
        val dao = db.salesInvoiceDao()
        val rt = Runtime.getRuntime()
        fun usedHeapMb(): Double {
            System.gc()
            Thread.sleep(25L)
            return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
        }

        val tiers = listOf(500, 5_000, 10_000)
        for (tier in tiers) {
            dao.deleteAllInvoices()
            val batchSize = 500
            var inserted = 0
            while (inserted < tier) {
                val end = minOf(inserted + batchSize, tier)
                val rows = (inserted + 1..end).map { idx ->
                    makeInvoice(
                        invoiceNumber = "BM-%05d".format(idx),
                        customerName = "مشتری بنچمارک $idx",
                        customerPhone = "0912%07d".format(idx),
                        itemTitle = "النگو ۱۸ عیار مدل $idx",
                        grossWeight = 4.5,
                        netGoldWeight = 4.5,
                        pricePerGram = 4_200_000L,
                        finalPrice = 20_000_000L,
                        paidAmount = 20_000_000L,
                        remainingAmount = 0L,
                        isSettled = idx % 3 != 0,
                        isVoided = idx % 10 == 0,
                        invoiceType = if (idx % 5 == 0) "BUY" else "SELL",
                        timestamp = 1_750_000_000_000L + idx * 1_000L,
                        itemsJson = """[{"id":"ZN-$idx","title":"النگو ۱۸ عیار","barcode":"ZN-%05d","goldType":"GOLD_18K","carat":750,"grossWeight":4.5,"netWeight":4.5,"finalPrice":20000000,"count":1}]""".format(idx)
                    )
                }
                dao.insertInvoices(rows)
                inserted = end
            }

            val baselineHeapMb = usedHeapMb()
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            try {
                val controller = SellerInvoicesPaginationController(
                    scope = scope,
                    pageSize = 40,
                    maxAutoRefreshWindow = SellerInvoicesPaginationController.DEFAULT_MAX_AUTO_REFRESH_WINDOW
                ) { tab, typeFilter, query, cursorTs, cursorId, size ->
                    InvoicePaginationRepository.loadPage(
                        dao = dao,
                        selectedFilterTab = tab,
                        selectedTypeFilter = typeFilter,
                        searchQuery = query,
                        cursorTimestamp = cursorTs,
                        cursorId = cursorId,
                        pageSize = size
                    )
                }

                val tPage1Start = System.nanoTime()
                controller.requestRefresh(0, "ALL", "").join()
                val page1Ms = (System.nanoTime() - tPage1Start) / 1_000_000.0
                val heapAfter40 = usedHeapMb()

                val targetLoaded = minOf(tier, 5_000)
                var heapAt500 = heapAfter40
                var heapAt1000 = heapAfter40
                val tScrollStart = System.nanoTime()
                var pagesLoaded = 1
                while (controller.state.value.items.size < targetLoaded && controller.state.value.hasMore) {
                    controller.requestLoadMore()?.join() ?: break
                    pagesLoaded++
                    val sz = controller.state.value.items.size
                    if (sz in 480..520) heapAt500 = usedHeapMb()
                    if (sz in 980..1020) heapAt1000 = usedHeapMb()
                }
                val totalScrollMs = (System.nanoTime() - tScrollStart) / 1_000_000.0
                val heapAtMaxScrolled = usedHeapMb()
                val loadedCount = controller.state.value.items.size
                assertEquals(targetLoaded, loadedCount)

                val tUnboundedStart = System.nanoTime()
                val unboundedRes = InvoicePaginationRepository.loadPage(
                    dao = dao,
                    selectedFilterTab = 0,
                    selectedTypeFilter = "ALL",
                    searchQuery = "",
                    pageSize = targetLoaded
                )
                val unboundedRefreshMs = (System.nanoTime() - tUnboundedStart) / 1_000_000.0
                assertEquals(targetLoaded, unboundedRes.items.size)

                val tBoundedTopStart = System.nanoTime()
                controller.requestRefresh(0, "ALL", "", visibleEndIndex = 10).join()
                val boundedTopRefreshMs = (System.nanoTime() - tBoundedTopStart) / 1_000_000.0
                val boundedTopItems = controller.state.value.items.size

                val freeItem = makeGoldItem(barcode = "ZN-NOT-SOLD-99999", title = "آزاد", weight = 3.0)
                val tDelStart = System.nanoTime()
                val delDecision = DatabaseTargetedQueries.checkInventoryDeletePermissionTargeted(
                    salesInvoiceDao = dao,
                    item = freeItem,
                    activeInvoiceCartItems = emptyList()
                )
                val losslessDelMs = (System.nanoTime() - tDelStart) / 1_000_000.0
                assertTrue(delDecision is InventoryStockChecker.DeleteDecision.Allowed)

                println(
                    String.format(
                        Locale.US,
                        "HARDENING_BENCH | tier=%d | page1Ms=%.2f | scrollTo=%d(%d pages) totalScrollMs=%.2f | heapBase=%.1fMB heap40=%.1fMB heap500=%.1fMB heap1000=%.1fMB heapMax=%.1fMB | unboundedRefreshMs=%.2f | boundedTopRefresh(%d items)Ms=%.2f | losslessDeleteScanMs=%.2f",
                        tier,
                        page1Ms,
                        loadedCount,
                        pagesLoaded,
                        totalScrollMs,
                        baselineHeapMb,
                        heapAfter40,
                        heapAt500,
                        heapAt1000,
                        heapAtMaxScrolled,
                        unboundedRefreshMs,
                        boundedTopItems,
                        boundedTopRefreshMs,
                        losslessDelMs
                    )
                )
            } finally {
                scope.cancel()
            }
        }
    }

    @Test
    fun t06_asciiQueryMatchesStoredUnicodeEquivalentsWithExactKotlinParity(): Unit = runBlocking {
        // ۱) اثبات ریاضی روی تمام ۶۵٬۵۳۶ کاراکتر BMP: تنها کاراکترهای غیرASCII که تحت Kotlin ignoreCase
        //    معادل حروف ASCII هستند دقیقاً {İ (U+0130), ı (U+0131), ſ (U+017F), K (U+212A)} هستند.
        val discoveredNonAsciiFolds = linkedSetOf<Int>()
        for (code in 128..0xFFFF) {
            val ch = code.toChar()
            for (ascii in 'A'..'Z') {
                if (ch.equals(ascii, ignoreCase = true) || ch.equals(ascii.lowercaseChar(), ignoreCase = true)) {
                    discoveredNonAsciiFolds.add(code)
                    break
                }
            }
        }
        assertEquals(
            "Unexpected non-ASCII BMP char folding to ASCII under Kotlin ignoreCase",
            setOf(0x0130, 0x0131, 0x017F, 0x212A),
            discoveredNonAsciiFolds
        )

        // ۲) درج رکوردهای دارای معادل‌های Unicode (K، ſ، İ، ı) در کنار رکوردهای عادی ASCII/فارسی
        val dao = db.salesInvoiceDao()
        val invoices = listOf(
            makeInvoice(invoiceNumber = "INV-\u212A99", customerName = "\u212Aarat Gold", customerPhone = "09121000001", itemTitle = "سکه \u212A", timestamp = 20_000L, itemsJson = """[{"id":"u1","title":"t","barcode":"%212A_%"}]"""),
            makeInvoice(invoiceNumber = "INV-W1", customerName = "علی", customerPhone = "09121000002", itemTitle = "گردنبند %\u212A_", timestamp = 19_000L, itemsJson = """[{"id":"u2","title":"t","barcode":"ZN-\u212A-18"}]"""),
            makeInvoice(invoiceNumber = "INV-S1", customerName = "\u017Faleh Rezaei", customerPhone = "09121000003", itemTitle = "دستبند \u017F", timestamp = 18_000L, itemsJson = """[{"id":"u3","title":"t","barcode":"ZN-\u017F7"}]"""),
            makeInvoice(invoiceNumber = "INV-\u013012", customerName = "\u0130stanbul Jewel", customerPhone = "09121000004", itemTitle = "النگو", timestamp = 17_000L, itemsJson = """[{"id":"u4","title":"t","barcode":"ZN-\u0130-1"}]"""),
            makeInvoice(invoiceNumber = "INV-\u013134", customerName = "N\u0131da Kaya", customerPhone = "09121000005", itemTitle = "\u0131tem-750", timestamp = 16_000L, itemsJson = """[{"id":"u5","title":"t","barcode":"ZN-\u0131-2"}]"""),
            makeInvoice(invoiceNumber = "INV-ASCII", customerName = "Karat Sale Istanbul Item", customerPhone = "09121000006", itemTitle = "طلای ۱۸ عیار", timestamp = 15_000L, itemsJson = """[{"id":"u6","title":"t","barcode":"ZN-KSI-9"}]"""),
            makeInvoice(invoiceNumber = "INV-FA", customerName = "زهرا کریمی", customerPhone = "09121000007", itemTitle = "انگشتر برلیان", timestamp = 14_000L, itemsJson = """[{"id":"u7","title":"t","barcode":"ZN-FA-1"}]""")
        )
        dao.insertInvoices(invoices)
        val allOrdered = dao.getAllInvoicesList()

        val queries = listOf(
            "K", "k", "karat", "KARAT", "inv-k99", "zn-k-18", "%k_",
            "S", "s", "saleh", "SALEH", "zn-s7",
            "I", "i", "istanbul", "ISTANBUL", "item-750", "ITEM-750", "inv-i12", "inv-i34", "nida", "NIDA",
            "\u212A", "\u212Aarat", "\u017F", "\u0130", "\u0131", "زهرا"
        )

        for (q in queries) {
            val expectedIds = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshot(
                allInvoices = allOrdered,
                searchQuery = q,
                selectedFilterTab = 0,
                selectedTypeFilter = "ALL"
            ).items.map { it.invoice.id }

            val pagedIds = mutableListOf<Long>()
            var cursorTs: Long? = null
            var cursorId: Long? = null
            while (true) {
                val page = InvoicePaginationRepository.loadPage(
                    dao = dao,
                    selectedFilterTab = 0,
                    selectedTypeFilter = "ALL",
                    searchQuery = q,
                    cursorTimestamp = cursorTs,
                    cursorId = cursorId,
                    pageSize = 2
                )
                pagedIds.addAll(page.items.map { it.invoice.id })
                if (!page.hasMore) break
                cursorTs = page.lastTimestamp
                cursorId = page.lastId
            }
            assertEquals("ASCII-to-Unicode search parity mismatch for query='$q'", expectedIds, pagedIds)
        }
    }
}
