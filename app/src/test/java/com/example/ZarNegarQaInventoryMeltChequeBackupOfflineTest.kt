package com.example

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.MarketPriceEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.RefundReceipt
import com.example.data.util.ChequeValidation
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.NetworkUtils
import com.example.ui.components.ReturnDispositionScenario
import com.example.ui.components.SplitIngotSpec
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Automated QA Suite (Part 2):
 * Covers Scenarios 5 (Inventory & Barcodes), 6 (Full & Partial Returns),
 * 7 (Batch Gold Melting), 8 (Cheque Management), 9 (Backup Export/Restore/Integrity),
 * and 11 (Offline Mode & Error Handling) end-to-end against real Room SQLite DB.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarQaInventoryMeltChequeBackupOfflineTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getInstance(app)
        clearAllTables()
    }

    @After
    fun tearDown() = runBlocking {
        clearAllTables()
    }

    private suspend fun clearAllTables() {
        db.salesInvoiceDao().deleteAllInvoices()
        db.customerDao().deleteAllCustomers()
        db.inventoryDao().deleteAllInventory()
        db.customerCreditDao().deleteAllCredits()
        db.meltBatchDao().deleteAll()
        db.chequeDao().deleteAllCheques()
        db.priceAlertDao().deleteAllAlerts()
    }

    private fun awaitLatchWithMainLooper(latch: CountDownLatch, timeoutMs: Long = 10_000L): Boolean {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            Thread.sleep(25)
        }
        mainShadow.idle()
        return latch.count == 0L
    }

    private suspend fun waitUntil(timeoutMs: Long = 6_000L, condition: suspend () -> Boolean): Boolean {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            if (condition()) return true
            Thread.sleep(40)
        }
        mainShadow.idle()
        return condition()
    }

    private suspend fun awaitNextToast(
        vm: GoldCalculatorViewModel,
        timeoutMs: Long = 5_000L,
        action: () -> Unit
    ): String? {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val received = AtomicReference<String?>(null)
        val collectorJob = CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
            vm.toastEvents.collect { msg ->
                if (received.compareAndSet(null, msg)) {
                    cancel()
                }
            }
        }
        try {
            action()
            val deadline = System.currentTimeMillis() + timeoutMs
            while (received.get() == null && System.currentTimeMillis() < deadline) {
                mainShadow.idle()
                delay(15)
            }
            mainShadow.idle()
            return received.get()
        } finally {
            collectorJob.cancel()
        }
    }

    // =========================================================================
    // SCENARIO 5: مدیریت موجودی و بارکد کالا
    // =========================================================================

    @Test
    fun scenario5_inventoryAdd_packagedSerials_duplicateRejection_and_stockDeductionOnSell() = runBlocking {
        val vm = GoldCalculatorViewModel(app)

        // 1. Add single jewelry item with custom barcode
        vm.addInventoryItem(
            category = "انگشتر",
            title = "انگشتر برلیان",
            goldType = GoldType.GOLD_18K.name,
            weight = 4.2,
            stoneWeight = 0.2,
            carat = 750,
            wagePercent = 10.0,
            purchasePricePerGram = 5_800_000L,
            customBarcode = "ZN-QA-101",
            quantity = 1
        )
        assertTrue(waitUntil { db.inventoryDao().getAllInventoryList().size == 1 })
        val addedRing = db.inventoryDao().getAllInventoryList().single()
        assertEquals("ZN-QA-101", addedRing.barcode)
        assertEquals(4.0, addedRing.netWeight, 0.001)
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, addedRing.status)

        // 2. Reject duplicate custom barcode
        vm.addInventoryItem(
            category = "انگشتر",
            title = "انگشتر تکراری",
            goldType = GoldType.GOLD_18K.name,
            weight = 3.0,
            carat = 750,
            customBarcode = "zn-qa-101", // case-insensitive normalized duplicate
            quantity = 1
        )
        Thread.sleep(350)
        assertEquals("Duplicate barcode must be rejected", 1, db.inventoryDao().getAllInventoryList().size)

        // 3. Add packaged coin batch (quantity = 3) -> generates 3 unique serial barcodes
        vm.addInventoryItem(
            category = "سکه",
            title = "سکه تمام امامی",
            goldType = GoldType.COIN.name,
            weight = 8.133,
            carat = 900,
            customBarcode = "COIN-QA-50",
            quantity = 3
        )
        assertTrue(waitUntil { db.inventoryDao().getAllInventoryList().size == 2 })
        val coinBatch = db.inventoryDao().getAllInventoryList().first { it.barcode == "COIN-QA-50" }
        val serials = GoldBarcodeUtil.resolveAllBatchBarcodes(coinBatch)
        assertEquals(3, serials.size)
        assertEquals(setOf("COIN-QA-50", "COIN-QA-50-1", "COIN-QA-50-2"), serials)

        // 4. Reject conflicting serial barcode from existing packaged batch
        vm.addInventoryItem(
            category = "سکه",
            title = "سکه متداخل",
            goldType = GoldType.COIN.name,
            weight = 8.133,
            carat = 900,
            customBarcode = "COIN-QA-50-2",
            quantity = 1
        )
        Thread.sleep(350)
        assertEquals("Serial conflict must be rejected", 2, db.inventoryDao().getAllInventoryList().size)

        // 5. Sell ZN-QA-101 -> status flips to SOLD and quantity becomes 0
        val invoiceItem = InvoiceGoldItem(
            id = "inv-ring-1",
            barcode = "ZN-QA-101",
            title = "انگشتر برلیان",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 4.2,
            stoneDeduction = 0.2,
            netWeight = 4.0,
            pricePerGram = 6_000_000L,
            finalPrice = 26_000_000L,
            count = 1
        )
        vm.setupNewInvoiceWithItems(listOf(invoiceItem), "مشتری بارکد", "09121231234")
        val latch = CountDownLatch(1)
        vm.saveAndIssueInvoice(
            customerName = "مشتری بارکد",
            customerPhone = "09121231234",
            itemTitle = "انگشتر برلیان",
            paymentMethod = "CASH",
            paidAmount = 26_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = { latch.countDown() },
            onError = { latch.countDown() }
        )
        assertTrue(awaitLatchWithMainLooper(latch))
        val ringAfterSell = db.inventoryDao().getAllInventoryList().first { it.barcode == "ZN-QA-101" }
        assertEquals(GoldItemEntity.STATUS_SOLD, ringAfterSell.status)
        assertEquals(0, ringAfterSell.quantity)
        assertTrue(ringAfterSell.soldInvoiceNumber.isNotBlank())
    }

    // =========================================================================
    // SCENARIO 6: مرجوعی کامل و جزئی فاکتور
    // =========================================================================

    @Test
    fun scenario6_fullReturn_partialReturnOnInstallments_and_buyInvoiceReturnRejection() = runBlocking {
        val vm = GoldCalculatorViewModel(app)

        // Seed 2 available items for a multi-item installment sale
        db.inventoryDao().insertItem(
            GoldItemEntity(barcode = "RET-A", title = "النگو الف", goldType = GoldType.GOLD_18K.name, weight = 2.0, netWeight = 2.0, carat = 750, quantity = 1, status = GoldItemEntity.STATUS_AVAILABLE)
        )
        db.inventoryDao().insertItem(
            GoldItemEntity(barcode = "RET-B", title = "گوشواره ب", goldType = GoldType.GOLD_18K.name, weight = 1.5, netWeight = 1.5, carat = 750, quantity = 1, status = GoldItemEntity.STATUS_AVAILABLE)
        )

        val itemA = InvoiceGoldItem(id = "ra", barcode = "RET-A", title = "النگو الف", goldType = GoldType.GOLD_18K, carat = 750, grossWeight = 2.0, netWeight = 2.0, pricePerGram = 6_000_000L, finalPrice = 12_000_000L, count = 1)
        val itemB = InvoiceGoldItem(id = "rb", barcode = "RET-B", title = "گوشواره ب", goldType = GoldType.GOLD_18K, carat = 750, grossWeight = 1.5, netWeight = 1.5, pricePerGram = 5_333_333L, finalPrice = 8_000_000L, count = 1)
        val initialInstallments = listOf(
            InvoiceInstallment(id = "p1", installmentNumber = 1, amount = 8_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
            InvoiceInstallment(id = "p2", installmentNumber = 2, amount = 8_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
        )

        // Issue 20M installment invoice: paid=4M, remaining=16M (8M + 8M)
        vm.setupNewInvoiceWithItems(listOf(itemA, itemB), "فاطمه حسینی", "09129008070")
        val issueLatch = CountDownLatch(1)
        val origRef = AtomicReference<SalesInvoiceEntity?>(null)
        vm.saveAndIssueInvoice(
            customerName = "فاطمه حسینی",
            customerPhone = "09129008070",
            itemTitle = "۲ قلم طلا",
            paymentMethod = "INSTALLMENT",
            paidAmount = 4_000_000L,
            remainingAmount = 16_000_000L,
            isSettled = false,
            installmentsJson = InvoiceInstallment.listToJson(initialInstallments),
            onComplete = {
                origRef.set(it)
                issueLatch.countDown()
            },
            onError = { issueLatch.countDown() }
        )
        assertTrue(awaitLatchWithMainLooper(issueLatch))
        val originalInvoice = db.salesInvoiceDao().getAllInvoicesList().single()

        // Partial Return: return ONLY itemA (12M); kept itemB = 8M; already paid = 4M -> replacement remaining = 4M
        val replaceLatch = CountDownLatch(1)
        val replacementRef = AtomicReference<SalesInvoiceEntity?>(null)
        vm.voidAndReturnSalesInvoice(
            invoice = originalInvoice,
            returnedItems = listOf(itemA),
            voidReason = "تعویض سایز النگو",
            refundReceipt = null,
            scenario = ReturnDispositionScenario.REFUND_MONEY,
            onReplacementInvoiceCreated = { rep ->
                replacementRef.set(rep)
                replaceLatch.countDown()
            }
        )
        assertTrue("Partial return must create a replacement invoice", awaitLatchWithMainLooper(replaceLatch))
        val replacement = replacementRef.get()
        assertNotNull(replacement)

        val origAfter = db.salesInvoiceDao().getInvoiceById(originalInvoice.id)!!
        assertTrue(origAfter.isVoided)
        assertTrue(origAfter.isSettled)
        assertEquals(0L, origAfter.remainingAmount)
        assertEquals(replacement!!.invoiceNumber, origAfter.replacedByInvoiceNumber)

        // Independent accounting oracle for replacement invoice:
        // kept finalPrice = 8,000,000; paid carried over = 4,000,000; remaining = 4,000,000
        val repPersisted = db.salesInvoiceDao().getAllInvoicesList().first { it.invoiceNumber == replacement.invoiceNumber }
        assertEquals(originalInvoice.invoiceNumber, repPersisted.replacesInvoiceNumber)
        assertEquals(8_000_000L, repPersisted.finalPrice)
        assertEquals(4_000_000L, repPersisted.paidAmount)
        assertEquals(4_000_000L, repPersisted.remainingAmount)
        assertFalse(repPersisted.isSettled)
        val repUnpaidSum = InvoiceInstallment.listFromJsonStrict(repPersisted.installmentsJson)
            .filter { !it.isPaid }
            .sumOf { it.amount }
        assertEquals("Replacement invoice unpaid installments must sum exactly to remainingAmount", 4_000_000L, repUnpaidSum)

        // Inventory check: original RET-A stays archived as SOLD, a new returned batch RET-A-RET is created with STATUS_RETURNED,
        // and kept RET-B stays SOLD with its soldInvoiceNumber transferred to the replacement invoice!
        val allInvAfterPartial = db.inventoryDao().getAllInventoryList()
        val returnedBatchA = allInvAfterPartial.firstOrNull { it.barcode == "RET-A-RET" }
        assertNotNull("Returned item must be registered as a new RETURNED batch (RET-A-RET)", returnedBatchA)
        assertEquals(GoldItemEntity.STATUS_RETURNED, returnedBatchA!!.status)
        val invB = allInvAfterPartial.first { it.barcode == "RET-B" }
        assertEquals(GoldItemEntity.STATUS_SOLD, invB.status)
        assertEquals(repPersisted.invoiceNumber, invB.soldInvoiceNumber)

        // Full return on the replacement invoice with REGISTER_STORE_CREDIT
        vm.voidAndReturnSalesInvoice(
            invoice = repPersisted,
            returnedItems = listOf(itemB),
            voidReason = "مرجوعی کامل فاکتور جایگزین",
            refundReceipt = RefundReceipt(
                invoiceNumber = repPersisted.invoiceNumber,
                customerName = repPersisted.customerName,
                customerPhone = repPersisted.customerPhone,
                refundMethod = "CASH",
                refundAmount = 4_000_000L,
                dateShamsi = "1405/08/16"
            ),
            scenario = ReturnDispositionScenario.REGISTER_STORE_CREDIT
        )
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(repPersisted.id)?.isVoided == true })
        val returnedBatchB = db.inventoryDao().getAllInventoryList().firstOrNull { it.barcode == "RET-B-RET" }
        assertNotNull("Returned item B must be registered as RET-B-RET", returnedBatchB)
        assertEquals(GoldItemEntity.STATUS_RETURNED, returnedBatchB!!.status)
        assertEquals(1, db.customerCreditDao().getAllCreditsList().size)

        // Reject voiding a BUY invoice
        val buyId = db.salesInvoiceDao().insertInvoice(
            SalesInvoiceEntity(
                invoiceNumber = "BUY-NO-VOID",
                dateShamsi = "1405/08/16",
                timestamp = 2000L,
                customerName = "فروشنده",
                customerPhone = "09121110000",
                itemTitle = "طلای خریداری شده",
                goldType = GoldType.GOLD_18K.name,
                carat = 750,
                grossWeight = 2.0,
                stoneDeductionWeight = 0.0,
                netGoldWeight = 2.0,
                pricePerGram = 6_000_000L,
                mesghalPrice = 25_990_000L,
                wagePercent = 0.0,
                wageAmount = 0L,
                profitPercent = 0.0,
                profitAmount = 0L,
                taxPercent = 0.0,
                taxAmount = 0L,
                accessoriesPrice = 0L,
                discountAmount = 0L,
                finalPrice = 12_000_000L,
                paymentMethod = "CASH",
                paidAmount = 12_000_000L,
                remainingAmount = 0L,
                isSettled = true,
                invoiceType = "BUY"
            )
        )
        val buyInv = db.salesInvoiceDao().getInvoiceById(buyId)!!
        vm.voidAndReturnSalesInvoice(buyInv, listOf(itemB), "تلاش ابطال خرید", null, ReturnDispositionScenario.REFUND_MONEY)
        Thread.sleep(350)
        assertFalse("BUY invoice must NEVER be voided via sales return flow", db.salesInvoiceDao().getInvoiceById(buyId)!!.isVoided)
    }

    // =========================================================================
    // SCENARIO 7: ذوب طلا (Batch Melting + Split Ingots + Independent Math Oracle)
    // =========================================================================

    @Test
    fun scenario7_batchMelting_sendReturnedItemsAndCompleteSplitIngots_independentMathOracle() = runBlocking {
        // Seed 2 returned items + 1 non-returned available item (which must be ignored/rejected if passed alone)
        val r1Id = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "MELT-SRC-1",
                title = "النگو مرجوعی ۱",
                goldType = GoldType.GOLD_18K.name,
                weight = 10.5,
                stoneWeight = 0.5,
                netWeight = 10.0,
                carat = 750,
                purchasePricePerGram = 5_000_000L,
                status = GoldItemEntity.STATUS_RETURNED,
                location = GoldItemEntity.LOCATION_RETURNED
            )
        )
        val r2Id = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "MELT-SRC-2",
                title = "سکه مرجوعی ۲",
                goldType = GoldType.COIN.name,
                weight = 6.0,
                stoneWeight = 0.0,
                netWeight = 6.0,
                carat = 900,
                purchasePricePerGram = 6_000_000L,
                status = GoldItemEntity.STATUS_RETURNED,
                location = GoldItemEntity.LOCATION_RETURNED
            )
        )
        val availId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "NOT-RETURNED-1",
                title = "کالای ویترین",
                goldType = GoldType.GOLD_18K.name,
                weight = 5.0,
                netWeight = 5.0,
                carat = 750,
                status = GoldItemEntity.STATUS_AVAILABLE
            )
        )

        val r1 = db.inventoryDao().getItemById(r1Id)!!
        val r2 = db.inventoryDao().getItemById(r2Id)!!
        val avail = db.inventoryDao().getItemById(availId)!!
        val vm = GoldCalculatorViewModel(app)

        // Invalid melting attempts: negative fee & non-returned item -> must leave melt_batches empty
        vm.sendReturnedItemsToBatchMelt(listOf(r1), emptyMap(), emptyMap(), emptyMap(), meltingFeeTotal = -50_000L, furnaceNotes = "بد")
        vm.sendReturnedItemsToBatchMelt(listOf(avail), emptyMap(), emptyMap(), emptyMap(), meltingFeeTotal = 100_000L, furnaceNotes = "نامعتبر")
        Thread.sleep(350)
        assertEquals(0, db.meltBatchDao().getAllMeltBatchesList().size)

        // Valid Step 1: Send r1 (10.0g @ 750) + r2 (6.0g @ 900) to furnace with meltingFee = 500,000
        // Independent hand calculation:
        // inputNetWeight = 10.0 + 6.0 = 16.0g
        // inputWeight750Eq = 10.0*(750/750) + 6.0*(900/750) = 10.0 + 7.2 = 17.2g
        vm.sendReturnedItemsToBatchMelt(
            selectedItems = listOf(r1, r2),
            stoneWeightsByItemId = mapOf(r1.id to 0.5, r2.id to 0.0),
            caratsByItemId = mapOf(r1.id to 750, r2.id to 900),
            accessoriesByItemId = emptyMap(),
            meltingFeeTotal = 500_000L,
            furnaceNotes = "ری‌گیری تستی"
        )
        assertTrue(waitUntil { db.meltBatchDao().getAllMeltBatchesList().size == 1 })

        val batchInProgress = db.meltBatchDao().getAllMeltBatchesList().single()
        assertEquals(MeltBatchEntity.STATUS_IN_MELTING, batchInProgress.status)
        assertEquals(16.0, batchInProgress.inputNetWeight, 0.001)
        assertEquals(17.2, batchInProgress.inputWeight750Eq, 0.001)
        assertEquals(500_000L, batchInProgress.meltingFeeTotal)

        // Source items must now be STATUS_MELTED
        assertEquals(GoldItemEntity.STATUS_MELTED, db.inventoryDao().getItemById(r1Id)!!.status)
        assertEquals(GoldItemEntity.STATUS_MELTED, db.inventoryDao().getItemById(r2Id)!!.status)

        val crucible = db.inventoryDao().getAllInventoryList().single { it.status == GoldItemEntity.STATUS_IN_MELTING }

        // Reject invalid completion (zero output weight & negative fee)
        vm.completeBatchMelting(
            crucibleRootItemId = crucible.id,
            outputNetWeight = 0.0,
            outputCarat = 800,
            finalMeltingFeeTotal = 600_000L,
            marketGoldPrice18kUsed = 6_000_000L,
            assayNumber = "ASSAY-BAD",
            targetLocation = GoldItemEntity.LOCATION_SAFE,
            ingotSpecs = emptyList(),
            completionNotes = ""
        )
        Thread.sleep(300)
        assertEquals(MeltBatchEntity.STATUS_IN_MELTING, db.meltBatchDao().getAllMeltBatchesList().single().status)

        // Valid Step 2: Complete melting with outputNet = 16.0g @ carat 800, final fee = 600,000, split into 2 ingots (10g + 6g)
        // Independent hand calculation:
        // outputWeight750Eq = 16.0 * (800 / 750) = 17.066666...g
        // weightDiff750Eq = 17.066666... - 17.2 = -0.133333...g (weight loss)
        vm.completeBatchMelting(
            crucibleRootItemId = crucible.id,
            outputNetWeight = 16.0,
            outputCarat = 800,
            finalMeltingFeeTotal = 600_000L,
            marketGoldPrice18kUsed = 6_000_000L,
            assayNumber = "ENG-9944",
            targetLocation = GoldItemEntity.LOCATION_SAFE,
            ingotSpecs = listOf(
                SplitIngotSpec(weight = 10.0, assayNumber = "ENG-9944-1", notes = "شمش اول"),
                SplitIngotSpec(weight = 6.0, assayNumber = "ENG-9944-2", notes = "شمش دوم")
            ),
            completionNotes = "ری‌گیری کامل شد"
        )
        assertTrue(waitUntil { db.meltBatchDao().getAllMeltBatchesList().single().status == MeltBatchEntity.STATUS_COMPLETED })

        val completedBatch = db.meltBatchDao().getAllMeltBatchesList().single()
        assertEquals(16.0, completedBatch.outputNetWeight, 0.001)
        assertEquals(800, completedBatch.outputCarat)
        assertEquals(17.0667, completedBatch.outputWeight750Eq, 0.01)
        assertEquals(-0.1333, completedBatch.weightDiff750Eq, 0.01)
        assertEquals(600_000L, completedBatch.meltingFeeTotal)

        // Verify 2 available abshodeh ingots totaling 16.0g and exact allocated meltingFee = 600,000
        val meltedIngots = db.inventoryDao().getAllInventoryList().filter {
            it.status == GoldItemEntity.STATUS_AVAILABLE && it.barcode != "NOT-RETURNED-1"
        }
        assertEquals(2, meltedIngots.size)
        assertEquals(16.0, meltedIngots.sumOf { it.netWeight }, 0.001)
        assertTrue(meltedIngots.all { it.carat == 800 })
        assertEquals(600_000L, meltedIngots.sumOf { it.meltingFee })
    }

    // =========================================================================
    // SCENARIO 8: مدیریت چک‌ها
    // =========================================================================

    @Test
    fun scenario8_chequeManagement_addReceivablePayable_statusTransitions_delete_and_zeroAmountRejection() = runBlocking {
        val vm = GoldCalculatorViewModel(app)

        // Zero/negative cheque amount must be rejected
        vm.addCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "111222",
                bankName = "ملت",
                accountHolder = "مشتری",
                amount = 0L,
                issueDateShamsi = "1405/08/01",
                dueDateShamsi = "1405/09/01",
                dueTimestamp = 1000L
            )
        )
        vm.addCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_PAYABLE,
                chequeNumber = "333444",
                bankName = "ملی",
                accountHolder = "تامین‌کننده",
                amount = -5_000_000L,
                issueDateShamsi = "1405/08/01",
                dueDateShamsi = "1405/09/01",
                dueTimestamp = 1000L
            )
        )
        Thread.sleep(350)
        assertEquals(0, db.chequeDao().getAllChequesList().size)

        // Add valid receivable & payable cheques
        vm.addCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "SAYAD-1001",
                bankName = "ملت",
                accountHolder = "احمد زارعی",
                amount = 45_000_000L,
                issueDateShamsi = "1405/08/01",
                dueDateShamsi = "1405/09/15",
                dueTimestamp = ChequeValidation.computeDueTimestamp("1405/09/15"),
                hasAlarm = false
            )
        )
        vm.addCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_PAYABLE,
                chequeNumber = "SAYAD-2002",
                bankName = "سامان",
                accountHolder = "بنکدار طلا",
                amount = 80_000_000L,
                issueDateShamsi = "1405/08/02",
                dueDateShamsi = "1405/10/01",
                dueTimestamp = ChequeValidation.computeDueTimestamp("1405/10/01"),
                hasAlarm = false
            )
        )
        assertTrue(waitUntil { db.chequeDao().getAllChequesList().size == 2 })

        val rec = db.chequeDao().getAllChequesList().first { it.chequeNumber == "SAYAD-1001" }
        val pay = db.chequeDao().getAllChequesList().first { it.chequeNumber == "SAYAD-2002" }
        assertEquals(ChequeEntity.STATUS_IN_PROGRESS, rec.status)
        assertEquals(ChequeEntity.STATUS_IN_PROGRESS, pay.status)

        // Transition statuses: PASSED and BOUNCED
        vm.updateChequeStatus(rec, ChequeEntity.STATUS_PASSED)
        vm.updateChequeStatus(pay, ChequeEntity.STATUS_BOUNCED)
        assertTrue(waitUntil {
            db.chequeDao().getChequeById(rec.id)?.status == ChequeEntity.STATUS_PASSED &&
                db.chequeDao().getChequeById(pay.id)?.status == ChequeEntity.STATUS_BOUNCED
        })

        // Delete bounced cheque
        vm.deleteCheque(pay)
        assertTrue(waitUntil { db.chequeDao().getAllChequesList().size == 1 })
        assertEquals("SAYAD-1001", db.chequeDao().getAllChequesList().single().chequeNumber)
    }

    /**
     * QA Validation Check (Scenario 8):
     * addCheque must reject a cheque with blank required fields (accountHolder / dueDateShamsi / invalid dueTimestamp).
     */
    @Test
    fun scenario8_chequeManagement_mustRejectBlankRequiredChequeFields() = runBlocking {
        val vm = GoldCalculatorViewModel(app)
        val rejectionToast = awaitNextToast(vm) {
            vm.addCheque(
                ChequeEntity(
                    type = ChequeEntity.TYPE_PAYABLE,
                    chequeNumber = "",
                    bankName = "",
                    accountHolder = "",
                    amount = 15_000_000L,
                    issueDateShamsi = "1405/08/01",
                    dueDateShamsi = "",
                    dueTimestamp = 0L,
                    hasAlarm = false
                )
            )
        }
        assertNotNull("addCheque must emit a validation rejection toast", rejectionToast)
        val saved = db.chequeDao().getAllChequesList()
        assertEquals(
            "addCheque must reject cheques with blank chequeNumber/bankName/accountHolder/dueDateShamsi, but persisted: $saved",
            0,
            saved.size
        )
    }

    @Test
    fun scenario8_addCheque_preservesOptionalNumberAndBank_and_rejectsInvalidDatesTimestampsTypesStatusesAlarms() = runBlocking {
        val vm = GoldCalculatorViewModel(app)
        val validDueDate = "1405/09/20"
        val validDueTs = ChequeValidation.computeDueTimestamp(validDueDate)
        val otherDueTs = ChequeValidation.computeDueTimestamp("1405/10/05")

        // 1. Optional chequeNumber & bankName blank MUST succeed (aligned with ChequeManagementBottomSheet UI)
        vm.addCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "",
                bankName = "",
                accountHolder = "محمد رضایی",
                amount = 18_000_000L,
                issueDateShamsi = "1405/08/10",
                dueDateShamsi = validDueDate,
                dueTimestamp = validDueTs,
                hasAlarm = false
            )
        )
        assertTrue(waitUntil { db.chequeDao().getAllChequesList().size == 1 })

        // 2. Short regular cheque serial (not a 16-digit Sayad ID) MUST succeed
        vm.addCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_PAYABLE,
                chequeNumber = "84521",
                bankName = "تجارت",
                accountHolder = "کارگاه طلاسازی",
                amount = 22_000_000L,
                issueDateShamsi = "",
                dueDateShamsi = validDueDate,
                dueTimestamp = validDueTs,
                hasAlarm = false
            )
        )
        assertTrue(waitUntil { db.chequeDao().getAllChequesList().size == 2 })

        // 3. Invalid cheques MUST all be rejected without inserting into DB
        val baseValid = ChequeEntity(
            type = ChequeEntity.TYPE_RECEIVABLE,
            chequeNumber = "9001",
            bankName = "ملی",
            accountHolder = "مشتری معتبر",
            amount = 10_000_000L,
            issueDateShamsi = "1405/08/10",
            dueDateShamsi = validDueDate,
            dueTimestamp = validDueTs,
            status = ChequeEntity.STATUS_IN_PROGRESS,
            hasAlarm = false,
            alarmDaysBefore = 1
        )
        val invalidCases = listOf(
            "blank accountHolder" to baseValid.copy(accountHolder = "   "),
            "invalid Shamsi dueDate" to baseValid.copy(dueDateShamsi = "1405/13/45"),
            "mismatched dueTimestamp" to baseValid.copy(dueTimestamp = otherDueTs),
            "invalid type" to baseValid.copy(type = "UNKNOWN_TYPE"),
            "invalid status" to baseValid.copy(status = "INVALID_STATUS"),
            "negative alarmDaysBefore" to baseValid.copy(alarmDaysBefore = -1),
            "excessive alarmDaysBefore" to baseValid.copy(alarmDaysBefore = 31)
        )
        invalidCases.forEach { (label, badCheque) ->
            val toast = awaitNextToast(vm) { vm.addCheque(badCheque) }
            assertNotNull("addCheque must emit error toast for $label", toast)
            assertEquals("DB count must remain unchanged for $label", 2, db.chequeDao().getAllChequesList().size)
        }
    }

    @Test
    fun scenario8_updateCheque_rejectsInvalidFieldsAndPreservesOriginalInDb() = runBlocking {
        val vm = GoldCalculatorViewModel(app)
        val initialDue = "1405/09/15"
        val initialTs = ChequeValidation.computeDueTimestamp(initialDue)
        val updatedDue = "1405/10/12"
        val updatedTs = ChequeValidation.computeDueTimestamp(updatedDue)

        vm.addCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "77441",
                bankName = "ملت",
                accountHolder = "صاحب حساب اصلی",
                amount = 30_000_000L,
                issueDateShamsi = "1405/08/01",
                dueDateShamsi = initialDue,
                dueTimestamp = initialTs,
                status = ChequeEntity.STATUS_IN_PROGRESS,
                hasAlarm = false,
                alarmDaysBefore = 2
            )
        )
        assertTrue(waitUntil { db.chequeDao().getAllChequesList().size == 1 })
        val original = db.chequeDao().getAllChequesList().single()

        val invalidUpdates = listOf(
            "zero amount" to original.copy(amount = 0L),
            "negative amount" to original.copy(amount = -1_000_000L),
            "blank accountHolder" to original.copy(accountHolder = " "),
            "invalid Shamsi dueDate" to original.copy(dueDateShamsi = "1405/14/01"),
            "mismatched dueTimestamp" to original.copy(dueDateShamsi = updatedDue, dueTimestamp = initialTs),
            "invalid type" to original.copy(type = "BOGUS"),
            "invalid status" to original.copy(status = "BOGUS"),
            "negative alarmDaysBefore" to original.copy(alarmDaysBefore = -2),
            "excessive alarmDaysBefore" to original.copy(alarmDaysBefore = 45)
        )
        invalidUpdates.forEach { (label, badUpdate) ->
            val toast = awaitNextToast(vm) { vm.updateCheque(badUpdate) }
            assertNotNull("updateCheque must emit error toast for $label", toast)
            assertEquals("Original cheque in DB must remain unchanged after rejected $label", original, db.chequeDao().getChequeById(original.id))
        }

        // Valid update (including optional blank chequeNumber/bankName + matching updated dueTimestamp) MUST succeed
        val validUpdated = original.copy(
            chequeNumber = "",
            bankName = "",
            accountHolder = "صاحب حساب جدید",
            amount = 35_000_000L,
            dueDateShamsi = updatedDue,
            dueTimestamp = updatedTs,
            alarmDaysBefore = 5
        )
        vm.updateCheque(validUpdated)
        assertTrue(waitUntil { db.chequeDao().getChequeById(original.id)?.amount == 35_000_000L })
        val persisted = db.chequeDao().getChequeById(original.id)!!
        assertEquals("صاحب حساب جدید", persisted.accountHolder)
        assertEquals("", persisted.chequeNumber)
        assertEquals("", persisted.bankName)
        assertEquals(updatedDue, persisted.dueDateShamsi)
        assertEquals(updatedTs, persisted.dueTimestamp)
        assertEquals(5, persisted.alarmDaysBefore)
    }

    // =========================================================================
    // SCENARIO 9: پشتیبان‌گیری، بازیابی و اعتبارسنجی داده‌ها
    // =========================================================================

    @Test
    fun scenario9_backupExportParseRestore_roundTripReplaceAndMerge_and_tamperedRejection() = runBlocking {
        // Populate rich relational data across all core tables
        val custId = db.customerDao().insertCustomer(
            CustomerEntity(name = "مشتری بکاپ", phone = "09125550011", totalPurchasesCount = 1, totalPurchasesAmount = 15_000_000L)
        )
        val rootInvItemId = db.inventoryDao().insertItem(
            GoldItemEntity(barcode = "BK-ROOT", title = "شمش مرجع", goldType = GoldType.GOLD_INGOT.name, weight = 10.0, netWeight = 10.0, carat = 995)
        )
        db.inventoryDao().insertItem(
            GoldItemEntity(parentId = rootInvItemId, barcode = "BK-CHILD", title = "پارت اول", goldType = GoldType.GOLD_INGOT.name, weight = 5.0, netWeight = 5.0, carat = 995)
        )
        val instList = listOf(
            InvoiceInstallment(id = "bk-q1", installmentNumber = 1, amount = 5_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
            InvoiceInstallment(id = "bk-q2", installmentNumber = 2, amount = 5_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
        )
        val invId = db.salesInvoiceDao().insertInvoice(
            SalesInvoiceEntity(
                invoiceNumber = "BK-INV-1",
                dateShamsi = "1405/08/10",
                timestamp = 1_700_000_000_000L,
                customerName = "مشتری بکاپ",
                customerId = custId,
                customerPhone = "09125550011",
                itemTitle = "النگو",
                goldType = GoldType.GOLD_18K.name,
                carat = 750,
                grossWeight = 2.5,
                stoneDeductionWeight = 0.0,
                netGoldWeight = 2.5,
                pricePerGram = 6_000_000L,
                mesghalPrice = 25_990_000L,
                wagePercent = 0.0,
                wageAmount = 0L,
                profitPercent = 0.0,
                profitAmount = 0L,
                taxPercent = 0.0,
                taxAmount = 0L,
                accessoriesPrice = 0L,
                discountAmount = 0L,
                finalPrice = 15_000_000L,
                paymentMethod = "INSTALLMENT",
                paidAmount = 5_000_000L,
                remainingAmount = 10_000_000L,
                isSettled = false,
                installmentsJson = InvoiceInstallment.listToJson(instList),
                invoiceType = "SELL"
            )
        )
        db.customerCreditDao().insertCredit(
            CustomerCreditEntity(
                customerId = custId,
                customerName = "مشتری بکاپ",
                customerPhone = "09125550011",
                sourceInvoiceId = invId,
                sourceInvoiceNumber = "BK-INV-1",
                creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
                originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
                originalAmount = 2_000_000L,
                status = CustomerCreditEntity.STATUS_ACTIVE
            )
        )
        db.chequeDao().insertCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "BK-CHQ-9",
                bankName = "تجارت",
                accountHolder = "مشتری بکاپ",
                amount = 10_000_000L,
                issueDateShamsi = "1405/08/10",
                dueDateShamsi = "1405/10/10",
                dueTimestamp = ChequeValidation.computeDueTimestamp("1405/10/10")
            )
        )
        db.priceAlertDao().insertAlert(
            PriceAlertEntity(
                symbolKey = "IR_GOLD_18K",
                symbolTitle = "طلای ۱۸ عیار",
                targetPrice = 6_500_000.0,
                conditionType = "ABOVE",
                isEnabled = true
            )
        )

        // Export JSON backup
        val json = DataBackupManager.createBackupJson(
            customers = db.customerDao().getAllCustomersList(),
            invoices = db.salesInvoiceDao().getAllInvoicesList(),
            inventory = db.inventoryDao().getAllInventoryList(),
            customerCredits = db.customerCreditDao().getAllCreditsList(),
            meltBatches = db.meltBatchDao().getAllMeltBatchesList(),
            cheques = db.chequeDao().getAllChequesList(),
            priceAlerts = db.priceAlertDao().getAllAlertsList()
        )
        val parsed = DataBackupManager.parseBackupJson(json).getOrThrow()
        DataBackupManager.validateBackupPayload(parsed)

        // Wipe DB completely and restore with replaceExisting = true
        clearAllTables()
        assertEquals(0, db.salesInvoiceDao().getAllInvoicesList().size)

        val vm = GoldCalculatorViewModel(app)
        val replaceLatch = CountDownLatch(1)
        val replaceOk = AtomicBoolean(false)
        vm.restoreBackup(parsed, replaceExisting = true) { ok, _ ->
            replaceOk.set(ok)
            replaceLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(replaceLatch))
        assertTrue(replaceOk.get())

        // Verify relational IDs and accounting totals after restore
        val restoredCustomer = db.customerDao().getAllCustomersList().single()
        val restoredInvoice = db.salesInvoiceDao().getAllInvoicesList().single()
        val restoredCredit = db.customerCreditDao().getAllCreditsList().single()
        val restoredRoot = db.inventoryDao().getAllInventoryList().first { it.barcode == "BK-ROOT" }
        val restoredChild = db.inventoryDao().getAllInventoryList().first { it.barcode == "BK-CHILD" }

        assertEquals(restoredCustomer.id, restoredInvoice.customerId)
        assertEquals(restoredCustomer.id, restoredCredit.customerId)
        assertEquals(restoredInvoice.id, restoredCredit.sourceInvoiceId)
        assertEquals(restoredRoot.id, restoredChild.parentId)
        assertEquals(15_000_000L, restoredInvoice.finalPrice)
        assertEquals(10_000_000L, restoredInvoice.remainingAmount)
        assertEquals(1, db.chequeDao().getAllChequesList().size)
        assertEquals(1, db.priceAlertDao().getAllAlertsList().size)

        // Reject tampered backup (paid + remaining != finalPrice) without touching live DB
        val tamperedPayload = parsed.copy(
            invoices = parsed.invoices.map { it.copy(paidAmount = 3_000_000L, remainingAmount = 8_000_000L, finalPrice = 10_000_000L) }
        )
        val badLatch = CountDownLatch(1)
        val badOk = AtomicBoolean(true)
        vm.restoreBackup(tamperedPayload, replaceExisting = true) { ok, _ ->
            badOk.set(ok)
            badLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(badLatch))
        assertFalse("Tampered accounting backup must be rejected", badOk.get())
        assertEquals("Live DB must remain intact after rejected restore", 15_000_000L, db.salesInvoiceDao().getAllInvoicesList().single().finalPrice)

        // Merge restore (replaceExisting = false) preserves existing unrelated customer
        db.customerDao().insertCustomer(CustomerEntity(name = "مشتری محلی اضافه", phone = "09127770099"))
        val mergeLatch = CountDownLatch(1)
        val mergeOk = AtomicBoolean(false)
        vm.restoreBackup(parsed, replaceExisting = false) { ok, _ ->
            mergeOk.set(ok)
            mergeLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(mergeLatch))
        assertTrue(mergeOk.get())
        assertEquals(2, db.customerDao().getAllCustomersList().size)
    }

    @Test
    fun scenario9_backupValidationAndRestore_rejectsInvalidChequesAndPreservesLiveDb() = runBlocking {
        // Seed live DB records that MUST remain completely untouched when bad backup restore is rejected
        val liveCustomerId = db.customerDao().insertCustomer(
            CustomerEntity(name = "مشتری زنده", phone = "09120009988")
        )
        val liveDueTs = ChequeValidation.computeDueTimestamp("1405/11/01")
        val liveChequeId = db.chequeDao().insertCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "LIVE-1",
                bankName = "سامان",
                accountHolder = "مشتری زنده",
                amount = 12_000_000L,
                issueDateShamsi = "1405/08/10",
                dueDateShamsi = "1405/11/01",
                dueTimestamp = liveDueTs
            )
        )
        val liveChequeBefore = db.chequeDao().getChequeById(liveChequeId)!!

        val validBackupDue = "1405/10/15"
        val validBackupTs = ChequeValidation.computeDueTimestamp(validBackupDue)
        val mismatchedBackupTs = ChequeValidation.computeDueTimestamp("1405/10/20")
        val validBackupCheque = ChequeEntity(
            id = 50L,
            type = ChequeEntity.TYPE_PAYABLE,
            chequeNumber = "BK-50",
            bankName = "ملت",
            accountHolder = "طرف حساب بکاپ",
            amount = 20_000_000L,
            issueDateShamsi = "1405/08/05",
            dueDateShamsi = validBackupDue,
            dueTimestamp = validBackupTs,
            status = ChequeEntity.STATUS_IN_PROGRESS,
            hasAlarm = false,
            alarmDaysBefore = 1
        )
        val validPayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/10",
            timestamp = 1_700_000_000_000L,
            customers = emptyList(),
            invoices = emptyList(),
            cheques = listOf(validBackupCheque)
        )
        // Sanity check: valid payload passes
        DataBackupManager.validateBackupPayload(validPayload)

        val invalidBackupCheques = listOf(
            "zero amount" to validBackupCheque.copy(amount = 0L),
            "negative amount" to validBackupCheque.copy(amount = -10_000L),
            "blank accountHolder" to validBackupCheque.copy(accountHolder = ""),
            "invalid Shamsi dueDate" to validBackupCheque.copy(dueDateShamsi = "1405/00/10"),
            "mismatched dueTimestamp" to validBackupCheque.copy(dueTimestamp = mismatchedBackupTs),
            "invalid type" to validBackupCheque.copy(type = "UNKNOWN"),
            "invalid status" to validBackupCheque.copy(status = "INVALID"),
            "negative alarmDaysBefore" to validBackupCheque.copy(alarmDaysBefore = -1),
            "excessive alarmDaysBefore" to validBackupCheque.copy(alarmDaysBefore = 35)
        )

        val vm = GoldCalculatorViewModel(app)
        invalidBackupCheques.forEach { (label, badCheque) ->
            val badPayload = validPayload.copy(cheques = listOf(badCheque))

            var threw = false
            try {
                DataBackupManager.validateBackupPayload(badPayload)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("validateBackupPayload must reject invalid cheque ($label)", threw)

            val latch = CountDownLatch(1)
            val restoreOk = AtomicBoolean(true)
            vm.restoreBackup(badPayload, replaceExisting = true) { ok, _ ->
                restoreOk.set(ok)
                latch.countDown()
            }
            assertTrue("restoreBackup timed out for $label", awaitLatchWithMainLooper(latch))
            assertFalse("restoreBackup must reject invalid cheque ($label)", restoreOk.get())

            // Live DB must remain 100% intact
            assertEquals("Live customer must remain intact after $label", liveCustomerId, db.customerDao().getAllCustomersList().single().id)
            assertEquals("Live cheque must remain intact after $label", liveChequeBefore, db.chequeDao().getAllChequesList().single())
        }
    }

    // =========================================================================
    // SCENARIO 11: رفتار برنامه در حالت آفلاین / قطع اینترنت و مدیریت خطا
    // =========================================================================

    @Test
    fun scenario11_offlineMode_networkUnavailable_preservesCachedPricesAndReportsOfflineGracefully() = runBlocking {
        // Seed cached market price in Room DB
        db.marketPriceDao().insertOrUpdatePrices(
            listOf(
                MarketPriceEntity(
                    symbolKey = "IR_GOLD_18K",
                    title = "طلای ۱۸ عیار",
                    price = 6_250_000.0,
                    priceFormatted = "6,250,000",
                    changePercent = 1.25,
                    sparklinePoints = "6.1,6.2,6.25",
                    currency = "تومان",
                    lastUpdatedTimestamp = System.currentTimeMillis()
                )
            )
        )

        // Simulate complete offline state via Robolectric ShadowConnectivityManager (no NET_CAPABILITY_INTERNET)
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val activeNet = cm.activeNetwork
        if (activeNet != null) {
            val offlineCaps = ShadowNetworkCapabilities.newInstance()
            Shadows.shadowOf(offlineCaps).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowCm.setNetworkCapabilities(activeNet, offlineCaps)
        }
        assertFalse("NetworkUtils must detect offline state", NetworkUtils.isNetworkAvailable(app))

        val vm = GoldCalculatorViewModel(app)
        val toastDeferred = async {
            withTimeoutOrNull(3_000L) { vm.toastEvents.first() }
        }

        val fetched = vm.fetchLivePricesFromServer()
        assertFalse("fetchLivePricesFromServer must return false when offline", fetched)
        assertFalse(vm.uiState.value.isNetworkConnected)
        assertFalse(vm.uiState.value.isMarketLive)
        assertFalse(vm.uiState.value.isMarketUpdating)

        // Manual refresh while offline must emit user-friendly offline feedback without crashing
        vm.refreshMarketPricesManual()
        val offlineToast = toastDeferred.await()
        assertNotNull("Offline manual refresh should emit a toast message", offlineToast)

        // Cached Room market price must remain completely preserved
        val cached = db.marketPriceDao().getAllPrices()
        val cached18k = cached.first { it.symbolKey == "IR_GOLD_18K" }
        assertEquals(6_250_000.0, cached18k.price, 0.01)
    }

    @Test
    fun scenario11_corruptedBackupJson_and_corruptedInstallmentsJson_throwExplicitErrorsWithoutSilentLoss() {
        val parsedCorrupt = DataBackupManager.parseBackupJson("{not valid json")
        assertTrue("Corrupted backup JSON must return Result.failure", parsedCorrupt.isFailure)

        var instThrew = false
        try {
            InvoiceInstallment.listFromJsonStrict("[{\"id\":\"q1\", broken")
        } catch (_: IllegalArgumentException) {
            instThrew = true
        }
        assertTrue("Corrupted installments JSON must fail explicitly in strict parser", instThrew)
    }
}
