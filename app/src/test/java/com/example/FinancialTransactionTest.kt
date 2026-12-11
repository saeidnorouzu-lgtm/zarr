package com.example

import android.app.Application
import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.util.ChequeValidation
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import android.os.Looper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinancialTransactionTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase

    @Before
    fun setup() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getInstance(app)
        clearDatabase()
    }

    @After
    fun tearDown() = runBlocking {
        clearDatabase()
    }

    private suspend fun clearDatabase() {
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

    private fun sampleCustomer(id: Long = 1L, phone: String = "09123334455"): CustomerEntity {
        return CustomerEntity(
            id = id,
            name = "مشتری نمونه",
            phone = phone,
            totalPurchasesCount = 1,
            totalPurchasesAmount = 10_000_000L
        )
    }

    private fun sampleInvoice(
        id: Long = 0L,
        number: String = "INV-100",
        customerId: Long = 0L,
        finalPrice: Long = 10_000_000L,
        paidAmount: Long = 4_000_000L,
        remainingAmount: Long = 6_000_000L,
        isSettled: Boolean = false,
        installments: List<InvoiceInstallment> = listOf(
            InvoiceInstallment(id = "q1", installmentNumber = 1, amount = 3_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
            InvoiceInstallment(id = "q2", installmentNumber = 2, amount = 3_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
        )
    ): SalesInvoiceEntity {
        return SalesInvoiceEntity(
            id = id,
            invoiceNumber = number,
            dateShamsi = "1405/08/01",
            timestamp = 1_000_000L,
            customerName = "مشتری نمونه",
            customerId = customerId,
            customerPhone = "09123334455",
            itemTitle = "دستبند",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 2.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 2.0,
            pricePerGram = 5_000_000L,
            mesghalPrice = 21_659_000L,
            wagePercent = 0.0,
            wageAmount = 0L,
            profitPercent = 0.0,
            profitAmount = 0L,
            taxPercent = 0.0,
            taxAmount = 0L,
            accessoriesPrice = 0L,
            discountAmount = 0L,
            finalPrice = finalPrice,
            paymentMethod = if (isSettled) "CASH" else "INSTALLMENT",
            paidAmount = paidAmount,
            remainingAmount = remainingAmount,
            isSettled = isSettled,
            dueDateShamsi = installments.firstOrNull { !it.isPaid }?.dueDateShamsi ?: "",
            dueTimestamp = installments.firstOrNull { !it.isPaid }?.dueTimestamp ?: 0L,
            installmentsJson = InvoiceInstallment.listToJson(installments),
            invoiceType = "SELL"
        )
    }

    @Test
    fun `validateBackupPayload rejects empty negative and corrupted json payloads`() {
        val emptyPayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/01",
            timestamp = 1L,
            customers = emptyList(),
            invoices = emptyList(),
            inventory = emptyList()
        )
        var emptyRejected = false
        try {
            DataBackupManager.validateBackupPayload(emptyPayload)
        } catch (_: IllegalArgumentException) {
            emptyRejected = true
        }
        assertTrue(emptyRejected)

        val negativeInvoicePayload = emptyPayload.copy(
            invoices = listOf(sampleInvoice(finalPrice = -500_000L))
        )
        var negativeRejected = false
        try {
            DataBackupManager.validateBackupPayload(negativeInvoicePayload)
        } catch (_: IllegalArgumentException) {
            negativeRejected = true
        }
        assertTrue(negativeRejected)

        val brokenJsonPayload = emptyPayload.copy(
            invoices = listOf(sampleInvoice().copy(itemsJson = "{bad-json"))
        )
        var jsonRejected = false
        try {
            DataBackupManager.validateBackupPayload(brokenJsonPayload)
        } catch (_: IllegalArgumentException) {
            jsonRejected = true
        }
        assertTrue(jsonRejected)

        val validPayload = emptyPayload.copy(
            customers = listOf(sampleCustomer()),
            invoices = listOf(sampleInvoice(customerId = 1L))
        )
        DataBackupManager.validateBackupPayload(validPayload)
    }

    @Test
    fun `room withTransaction rolls back all deletes and inserts cleanly on mid-flight error`() = runBlocking {
        val cId = db.customerDao().insertCustomer(sampleCustomer(id = 0L))
        db.salesInvoiceDao().insertInvoice(sampleInvoice(customerId = cId, number = "INV-KEEP"))
        db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "KEEP-1",
                title = "گردنبند",
                goldType = "GOLD_18K",
                weight = 5.0,
                netWeight = 5.0,
                carat = 750
            )
        )
        db.chequeDao().insertCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "998877",
                bankName = "ملت",
                accountHolder = "مشتری",
                amount = 12_000_000L,
                issueDateShamsi = "1405/08/01",
                dueDateShamsi = "1405/09/01",
                dueTimestamp = 1000L,
                status = ChequeEntity.STATUS_IN_PROGRESS
            )
        )

        var threw = false
        try {
            db.withTransaction {
                db.salesInvoiceDao().deleteAllInvoices()
                db.customerDao().deleteAllCustomers()
                db.inventoryDao().deleteAllInventory()
                db.chequeDao().deleteAllCheques()
                throw IllegalStateException("Simulated restore/financial failure")
            }
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)

        assertEquals(1, db.customerDao().getAllCustomersList().size)
        assertEquals(1, db.salesInvoiceDao().getAllInvoicesList().size)
        assertEquals("INV-KEEP", db.salesInvoiceDao().getAllInvoicesList().first().invoiceNumber)
        assertEquals(1, db.inventoryDao().getAllInventoryList().size)
        assertEquals(1, db.chequeDao().getAllChequesList().size)
    }

    @Test
    fun `restoreBackup rejects invalid payload before wiping existing records and remaps ids atomically on valid replace`() = runBlocking {
        val existingCustomerId = db.customerDao().insertCustomer(sampleCustomer(id = 0L, phone = "09120000001"))
        db.salesInvoiceDao().insertInvoice(sampleInvoice(number = "EXISTING-1", customerId = existingCustomerId))

        val viewModel = GoldCalculatorViewModel(app)

        // 1. Attempt invalid restore (negative amount) -> must preserve EXISTING-1
        val badLatch = CountDownLatch(1)
        val badResult = AtomicBoolean(true)
        val badPayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/02",
            timestamp = 2L,
            customers = listOf(sampleCustomer(id = 55L)),
            invoices = listOf(sampleInvoice(id = 77L, number = "BAD-1", finalPrice = -100_000L)),
            inventory = emptyList()
        )
        viewModel.restoreBackup(badPayload, replaceExisting = true) { ok, _ ->
            badResult.set(ok)
            badLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(badLatch))
        assertFalse(badResult.get())
        assertEquals(listOf("EXISTING-1"), db.salesInvoiceDao().getAllInvoicesList().map { it.invoiceNumber })

        // 2. Valid restore with replaceExisting = true -> replaces data and remaps customerId + inventory parentId
        val okLatch = CountDownLatch(1)
        val okResult = AtomicBoolean(false)
        val validPayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/03",
            timestamp = 3L,
            customers = listOf(sampleCustomer(id = 501L, phone = "09129998877")),
            invoices = listOf(sampleInvoice(id = 801L, number = "RESTORED-1", customerId = 501L)),
            inventory = listOf(
                GoldItemEntity(id = 900L, parentId = 0L, barcode = "ROOT-1", title = "شمش", goldType = "GOLD_INGOT", weight = 10.0, netWeight = 10.0, carat = 995),
                GoldItemEntity(id = 901L, parentId = 900L, barcode = "CHILD-1", title = "پارت", goldType = "GOLD_INGOT", weight = 5.0, netWeight = 5.0, carat = 995)
            )
        )
        viewModel.restoreBackup(validPayload, replaceExisting = true) { ok, _ ->
            okResult.set(ok)
            okLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(okLatch))
        assertTrue(okResult.get())

        val restoredCustomers = db.customerDao().getAllCustomersList()
        val restoredInvoices = db.salesInvoiceDao().getAllInvoicesList()
        val restoredInventory = db.inventoryDao().getAllInventoryList()

        assertEquals(1, restoredCustomers.size)
        assertEquals(1, restoredInvoices.size)
        assertEquals("RESTORED-1", restoredInvoices.first().invoiceNumber)
        assertEquals(restoredCustomers.first().id, restoredInvoices.first().customerId)

        val rootInv = restoredInventory.first { it.barcode == "ROOT-1" }
        val childInv = restoredInventory.first { it.barcode == "CHILD-1" }
        assertEquals(rootInv.id, childInv.parentId)
    }

    @Test
    fun `addPaymentToSalesInvoice validates inputs and updates balance and installments atomically`() = runBlocking {
        val invId = db.salesInvoiceDao().insertInvoice(sampleInvoice(number = "PAY-1"))
        val savedInv = db.salesInvoiceDao().getInvoiceById(invId)!!
        val viewModel = GoldCalculatorViewModel(app)

        // Invalid payments (zero, negative, excess) must leave DB completely untouched
        listOf(0L, -500_000L, 12_000_000L).forEach { bad ->
            viewModel.addPaymentToSalesInvoice(
                invoice = savedInv,
                addedAmount = bad,
                paymentMethod = "CASH",
                bankAccountInfo = ""
            )
        }
        // Give dispatcher a brief moment to process queued coroutines
        Thread.sleep(400)
        val afterInvalid = db.salesInvoiceDao().getInvoiceById(invId)!!
        assertEquals(4_000_000L, afterInvalid.paidAmount)
        assertEquals(6_000_000L, afterInvalid.remainingAmount)

        // Valid partial payment of 3,000,000 -> leaves 3,000,000 remaining
        viewModel.addPaymentToSalesInvoice(
            invoice = savedInv,
            addedAmount = 3_000_000L,
            paymentMethod = "POS",
            bankAccountInfo = "ملت"
        )
        var afterValid = db.salesInvoiceDao().getInvoiceById(invId)!!
        var tries = 0
        while (afterValid.paidAmount < 7_000_000L && tries < 25) {
            Thread.sleep(100)
            afterValid = db.salesInvoiceDao().getInvoiceById(invId)!!
            tries++
        }
        assertEquals(7_000_000L, afterValid.paidAmount)
        assertEquals(3_000_000L, afterValid.remainingAmount)
        assertFalse(afterValid.isSettled)
        val instSum = InvoiceInstallment.listFromJson(afterValid.installmentsJson).filter { !it.isPaid }.sumOf { it.amount }
        assertEquals(3_000_000L, instSum)
    }

    @Test
    fun `saveAndIssueInvoice blocks duplicate concurrent tap and rolls back if stock validation fails`() = runBlocking {
        // Seed 1 piece of inventory matching barcode B-100
        db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "B-100",
                title = "انگشتر",
                goldType = "GOLD_18K",
                weight = 3.0,
                netWeight = 3.0,
                carat = 750,
                quantity = 1,
                status = GoldItemEntity.STATUS_AVAILABLE
            )
        )

        val item = InvoiceGoldItem(
            id = "item-1",
            barcode = "B-100",
            title = "انگشتر",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 3.0,
            stoneDeduction = 0.0,
            netWeight = 3.0,
            pricePerGram = 5_000_000L,
            finalPrice = 15_000_000L,
            count = 1
        )
        val viewModel = GoldCalculatorViewModel(app)
        viewModel.setupNewInvoiceWithItems(
            items = listOf(item),
            customerName = "نگار",
            customerPhone = "09125556677"
        )

        // Attempt issuing excess quantity (5 units when only 1 exists) -> must abort cleanly with 0 invoices saved
        val insufficientItem = item.copy(count = 5, grossWeight = 15.0, netWeight = 15.0, finalPrice = 75_000_000L)
        viewModel.setupNewInvoiceWithItems(
            items = listOf(insufficientItem),
            customerName = "نگار",
            customerPhone = "09125556677"
        )
        val failLatch = CountDownLatch(1)
        val failMsg = AtomicReference<String>("")
        viewModel.saveAndIssueInvoice(
            customerName = "نگار",
            customerPhone = "09125556677",
            itemTitle = "انگشتر",
            paymentMethod = "CASH",
            paidAmount = 75_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = { failLatch.countDown() },
            onError = { msg ->
                failMsg.set(msg)
                failLatch.countDown()
            }
        )
        assertTrue(awaitLatchWithMainLooper(failLatch))
        assertTrue(failMsg.get().isNotBlank())
        assertEquals(0, db.salesInvoiceDao().getAllInvoicesList().size)
        assertEquals(1, db.inventoryDao().getAllInventoryList().first { it.barcode == "B-100" }.quantity)
        Thread.sleep(50) // allow finally block to clear isIssuingInvoiceInFlight

        // Restore valid single-item cart and fire two rapid double-tap saveAndIssueInvoice calls
        viewModel.setupNewInvoiceWithItems(
            items = listOf(item),
            customerName = "نگار",
            customerPhone = "09125556677"
        )
        val doneLatch = CountDownLatch(2)
        val completeCount = java.util.concurrent.atomic.AtomicInteger(0)
        val errorCount = java.util.concurrent.atomic.AtomicInteger(0)

        viewModel.saveAndIssueInvoice(
            customerName = "نگار",
            customerPhone = "09125556677",
            itemTitle = "انگشتر",
            paymentMethod = "CASH",
            paidAmount = 15_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = {
                completeCount.incrementAndGet()
                doneLatch.countDown()
            },
            onError = {
                errorCount.incrementAndGet()
                doneLatch.countDown()
            }
        )
        viewModel.saveAndIssueInvoice(
            customerName = "نگار",
            customerPhone = "09125556677",
            itemTitle = "انگشتر",
            paymentMethod = "CASH",
            paidAmount = 15_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = {
                completeCount.incrementAndGet()
                doneLatch.countDown()
            },
            onError = {
                errorCount.incrementAndGet()
                doneLatch.countDown()
            }
        )

        assertTrue(awaitLatchWithMainLooper(doneLatch, 15_000L))
        assertEquals(1, completeCount.get())
        assertEquals(1, errorCount.get())
        assertEquals(1, db.salesInvoiceDao().getAllInvoicesList().size)
    }

    @Test
    fun `restoreEntities rejects invalid or empty payloads before wiping existing wallet assets and restores atomically`() = runBlocking {
        db.calculationDao().clearAll()
        val existingAsset = com.example.data.db.CalculationEntity(
            goldType = "طلای ۱۸ عیار",
            goldPricePerGram = 5_000_000L,
            weight = 2.5,
            carat = 750,
            finalSellPrice = 14_000_000L,
            finalBuyPrice = 12_500_000L,
            profitAmount = 900_000L,
            wageAmount = 600_000L,
            rawGoldValue = 12_500_000L,
            note = "دارایی قبلی"
        )
        db.calculationDao().insertCalculation(existingAsset)

        val viewModel = GoldCalculatorViewModel(app)

        // 1. Empty payload must preserve existing wallet record and NOT call onComplete
        val emptyCalled = AtomicBoolean(false)
        viewModel.restoreEntities(emptyList(), replaceAll = true) { emptyCalled.set(true) }
        Thread.sleep(250)
        assertFalse(emptyCalled.get())
        assertEquals(listOf("دارایی قبلی"), db.calculationDao().getAllHistoryList().map { it.note })

        // 2. Negative payload must preserve existing wallet record and NOT call onComplete
        val badCalledFlag = AtomicBoolean(false)
        viewModel.restoreEntities(
            listOf(existingAsset.copy(id = 99L, finalSellPrice = -100_000L, note = "خراب")),
            replaceAll = true
        ) { badCalledFlag.set(true) }
        Thread.sleep(250)
        assertFalse(badCalledFlag.get())
        assertEquals(listOf("دارایی قبلی"), db.calculationDao().getAllHistoryList().map { it.note })

        // 3. Valid replaceAll = true replaces existing asset atomically
        val latch = CountDownLatch(1)
        val restoredCount = java.util.concurrent.atomic.AtomicInteger(0)
        viewModel.restoreEntities(
            listOf(existingAsset.copy(id = 77L, weight = 4.0, note = "دارایی بازیابی‌شده")),
            replaceAll = true
        ) { count ->
            restoredCount.set(count)
            latch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch))
        assertEquals(1, restoredCount.get())
        val afterRestore = db.calculationDao().getAllHistoryList()
        assertEquals(1, afterRestore.size)
        assertEquals("دارایی بازیابی‌شده", afterRestore.first().note)
        assertEquals(4.0, afterRestore.first().weight, 0.001)
    }

    @Test
    fun `restoreAssetsFromCloud validates remote payloads and stores valid assets atomically`() = runBlocking {
        db.calculationDao().clearAll()
        db.calculationDao().insertCalculation(
            com.example.data.db.CalculationEntity(
                goldType = "طلای ۱۸ عیار",
                goldPricePerGram = 5_000_000L,
                weight = 1.0,
                carat = 750,
                finalSellPrice = 5_500_000L,
                finalBuyPrice = 5_000_000L,
                profitAmount = 350_000L,
                wageAmount = 150_000L,
                rawGoldValue = 5_000_000L,
                note = "محلی فعلی"
            )
        )

        val viewModel = GoldCalculatorViewModel(app)
        val badRemote = com.example.data.api.ZarAfzarRemoteAsset(
            id = 1L,
            assetType = "GOLD_18K",
            symbol = "طلای ۱۸ عیار",
            amount = Double.POSITIVE_INFINITY,
            purity = 750.0,
            buyPrice = 5_000_000.0,
            makingFee = 0.0,
            sellerProfit = 0.0,
            buyDate = "1405/08/01",
            createdAt = ""
        )
        val badCalled = AtomicBoolean(false)
        viewModel.restoreAssetsFromCloud(listOf(badRemote), replaceAll = true) { badCalled.set(true) }
        Thread.sleep(250)
        assertFalse(badCalled.get())
        assertEquals(listOf("محلی فعلی"), db.calculationDao().getAllHistoryList().map { it.note })

        val goodRemote = badRemote.copy(amount = 3.2)
        val latch = CountDownLatch(1)
        val okCount = java.util.concurrent.atomic.AtomicInteger(0)
        viewModel.restoreAssetsFromCloud(listOf(goodRemote), replaceAll = true) { count ->
            okCount.set(count)
            latch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch))
        assertEquals(1, okCount.get())
        val current = db.calculationDao().getAllHistoryList()
        assertEquals(1, current.size)
        assertEquals(3.2, current.first().weight, 0.001)
    }

    @Test
    fun `cheque operations validate bad amounts and execute inside transaction`() = runBlocking {
        val viewModel = GoldCalculatorViewModel(app)

        // Invalid cheque amount (<= 0) must be ignored before DB insert
        viewModel.addCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "111222",
                bankName = "صادرات",
                accountHolder = "تست",
                amount = -10_000L,
                issueDateShamsi = "1405/08/01",
                dueDateShamsi = "1405/09/01",
                dueTimestamp = ChequeValidation.computeDueTimestamp("1405/09/01"),
                hasAlarm = false
            )
        )
        Thread.sleep(250)
        assertEquals(0, db.chequeDao().getAllChequesList().size)

        val validCheque = ChequeEntity(
            type = ChequeEntity.TYPE_RECEIVABLE,
            chequeNumber = "333444",
            bankName = "ملی",
            accountHolder = "خریدار",
            amount = 25_000_000L,
            issueDateShamsi = "1405/08/01",
            dueDateShamsi = "1405/09/15",
            dueTimestamp = ChequeValidation.computeDueTimestamp("1405/09/15"),
            hasAlarm = false
        )
        viewModel.addCheque(validCheque)
        var saved = db.chequeDao().getAllChequesList()
        var tries = 0
        while (saved.isEmpty() && tries < 25) {
            Thread.sleep(100)
            saved = db.chequeDao().getAllChequesList()
            tries++
        }
        assertEquals(1, saved.size)

        viewModel.updateChequeStatus(saved.first(), ChequeEntity.STATUS_PASSED)
        tries = 0
        while (db.chequeDao().getAllChequesList().first().status != ChequeEntity.STATUS_PASSED && tries < 25) {
            Thread.sleep(100)
            tries++
        }
        assertEquals(ChequeEntity.STATUS_PASSED, db.chequeDao().getAllChequesList().first().status)
    }

    @Test
    fun `validateBackupPayload enforces invoice balance, installment sum, credit bounds, voided invariants, and referential integrity`() {
        val cust = sampleCustomer(id = 10L)
        val validActive = sampleInvoice(id = 100L, number = "V-100", customerId = 10L)
        val basePayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/01",
            timestamp = 1L,
            customers = listOf(cust),
            invoices = listOf(validActive)
        )

        fun assertRejected(payload: DataBackupManager.BackupPayload, reason: String) {
            var threw = false
            try {
                DataBackupManager.validateBackupPayload(payload)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected rejection for: $reason", threw)
        }

        // paidAmount > finalPrice
        assertRejected(
            basePayload.copy(invoices = listOf(validActive.copy(paidAmount = 12_000_000L, remainingAmount = 0L, isSettled = true))),
            "paidAmount > finalPrice"
        )
        // remainingAmount != finalPrice - paidAmount
        assertRejected(
            basePayload.copy(invoices = listOf(validActive.copy(remainingAmount = 5_000_000L))),
            "remainingAmount mismatch"
        )
        // isSettled mismatch
        assertRejected(
            basePayload.copy(invoices = listOf(validActive.copy(isSettled = true))),
            "isSettled mismatch on unsettled invoice"
        )
        // unpaid installments sum != remainingAmount
        assertRejected(
            basePayload.copy(
                invoices = listOf(
                    validActive.copy(
                        installmentsJson = InvoiceInstallment.listToJson(
                            listOf(InvoiceInstallment(id = "q1", installmentNumber = 1, amount = 2_000_000L))
                        )
                    )
                )
            ),
            "installments sum != remainingAmount"
        )
        // over-consumed FIXED_TOMAN credit
        assertRejected(
            basePayload.copy(
                customerCredits = listOf(
                    com.example.data.db.CustomerCreditEntity(
                        id = 1L,
                        customerId = 10L,
                        sourceInvoiceId = 100L,
                        creditKind = com.example.data.db.CustomerCreditEntity.KIND_FIXED_TOMAN,
                        originalAmount = 5_000_000L,
                        usedAmount = 6_000_000L
                    )
                )
            ),
            "over-consumed FIXED_TOMAN credit"
        )
        // orphan customerId reference
        assertRejected(
            basePayload.copy(invoices = listOf(validActive.copy(customerId = 999L))),
            "orphan customerId reference"
        )
        // corrupt appliedCreditDetailsJson
        assertRejected(
            basePayload.copy(invoices = listOf(validActive.copy(appliedCreditDetailsJson = "{bad"))),
            "corrupt appliedCreditDetailsJson"
        )

        // Voided installment invoice retains historical finalPrice & paidAmount with remainingAmount == 0 && isSettled == true -> must PASS
        val validVoided = validActive.copy(
            isVoided = true,
            isSettled = true,
            remainingAmount = 0L
        )
        DataBackupManager.validateBackupPayload(basePayload.copy(invoices = listOf(validVoided)))
    }

    @Test
    fun `restoreBackup separates post-commit side-effect error from DB rollback failure`() = runBlocking {
        val existingCustomerId = db.customerDao().insertCustomer(sampleCustomer(id = 0L, phone = "09120000001"))
        db.salesInvoiceDao().insertInvoice(sampleInvoice(number = "OLD-1", customerId = existingCustomerId))

        val viewModel = GoldCalculatorViewModel(app)
        viewModel.onAfterRestoreCommitForTest = {
            throw RuntimeException("Simulated post-commit alarm scheduling error")
        }

        val payload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/10",
            timestamp = 10L,
            customers = listOf(sampleCustomer(id = 50L, phone = "09127778899")),
            invoices = listOf(sampleInvoice(id = 60L, number = "COMMITTED-AFTER-POST-ERR", customerId = 50L))
        )

        val latch = CountDownLatch(1)
        val okFlag = AtomicBoolean(true)
        val msgRef = AtomicReference("")
        viewModel.restoreBackup(payload, replaceExisting = true) { ok, msg ->
            okFlag.set(ok)
            msgRef.set(msg)
            latch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch))
        assertFalse(okFlag.get())
        assertTrue(msgRef.get().contains("دیتابیس با موفقیت بازیابی و ثبت شد"))
        assertFalse(msgRef.get().contains("بدون تغییر باقی ماندند"))

        // DB commit was genuinely saved
        assertEquals(listOf("COMMITTED-AFTER-POST-ERR"), db.salesInvoiceDao().getAllInvoicesList().map { it.invoiceNumber })
    }

    @Test
    fun `saveAndIssueInvoice and validateBackupPayload reject unsettled INSTALLMENT invoice without unpaid installments while allowing non-installment debt`() = runBlocking {
        val cust = sampleCustomer(id = 10L)
        val validInstallmentInv = sampleInvoice(id = 100L, number = "V-INST-1", customerId = 10L)
        val basePayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/01",
            timestamp = 1L,
            customers = listOf(cust),
            invoices = listOf(validInstallmentInv)
        )

        // Backup: unsettled INSTALLMENT with "" or "[]" or all-paid must be REJECTED
        listOf(
            "",
            "[]",
            InvoiceInstallment.listToJson(
                listOf(InvoiceInstallment(id = "only-paid", installmentNumber = 1, amount = 8_000_000L, isPaid = true))
            )
        ).forEach { badJson ->
            var threw = false
            try {
                DataBackupManager.validateBackupPayload(
                    basePayload.copy(invoices = listOf(validInstallmentInv.copy(installmentsJson = badJson)))
                )
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected validateBackupPayload rejection for INSTALLMENT installmentsJson=$badJson", threw)
        }

        // Backup: non-installment debt invoice (COMBINED) with empty installmentsJson must PASS
        DataBackupManager.validateBackupPayload(
            basePayload.copy(
                invoices = listOf(validInstallmentInv.copy(paymentMethod = "COMBINED", installmentsJson = ""))
            )
        )

        // saveAndIssueInvoice: unsettled INSTALLMENT with empty installmentsJson must fail cleanly and NOT write DB
        val viewModel = GoldCalculatorViewModel(app)
        viewModel.setupNewInvoiceWithItems(
            items = listOf(
                InvoiceGoldItem(
                    title = "انگشتر تست",
                    goldType = GoldType.GOLD_18K,
                    carat = 750,
                    grossWeight = 2.0,
                    stoneDeduction = 0.0,
                    netWeight = 2.0,
                    pricePerGram = 5_000_000L,
                    mesghalPrice = 21_659_000L,
                    finalPrice = 10_000_000L,
                    count = 1
                )
            ),
            customerName = "مشتری اقساطی",
            customerPhone = "09123334455"
        )

        val errLatch = CountDownLatch(1)
        val errorTriggered = AtomicBoolean(false)
        viewModel.saveAndIssueInvoice(
            customerName = "مشتری اقساطی",
            customerPhone = "09123334455",
            itemTitle = "انگشتر تست",
            paymentMethod = "INSTALLMENT",
            paidAmount = 2_000_000L,
            remainingAmount = 8_000_000L,
            isSettled = false,
            installmentsJson = "",
            onComplete = { errLatch.countDown() },
            onError = {
                errorTriggered.set(true)
                errLatch.countDown()
            }
        )
        assertTrue(awaitLatchWithMainLooper(errLatch))
        assertTrue("Expected saveAndIssueInvoice to reject unsettled INSTALLMENT with blank installmentsJson", errorTriggered.get())
        assertTrue("No invoice should be persisted on rejected issuance", db.salesInvoiceDao().getAllInvoicesList().isEmpty())
    }

    @Test
    fun `restoreBackup rejects unmapped credit and melt references without falling back to unrelated local IDs in merge and replace modes`() = runBlocking {
        // Seed local DB with an unrelated customer, unrelated credit (id=1), and unrelated inventory item (id=1)
        val localCustId = db.customerDao().insertCustomer(sampleCustomer(id = 0L, phone = "09120001111"))
        val localInvId = db.salesInvoiceDao().insertInvoice(
            sampleInvoice(id = 0L, number = "LOCAL-1", customerId = localCustId, isSettled = true, paidAmount = 10_000_000L, remainingAmount = 0L, installments = emptyList())
        )
        val localCreditId = db.customerCreditDao().insertCredit(
            com.example.data.db.CustomerCreditEntity(
                id = 0L,
                customerId = localCustId,
                customerName = "مشتری محلی",
                customerPhone = "09120001111",
                sourceInvoiceId = localInvId,
                sourceInvoiceNumber = "LOCAL-1",
                originalAmount = 5_000_000L,
                creditKind = com.example.data.db.CustomerCreditEntity.KIND_FIXED_TOMAN
            )
        )
        val localItemId = db.inventoryDao().insertItem(
            GoldItemEntity(
                id = 0L,
                barcode = "LOCAL-ITEM-1",
                title = "قلم محلی غیرمرتبط",
                weight = 3.0,
                netWeight = 3.0
            )
        )

        val viewModel = GoldCalculatorViewModel(app)

        // Case A (Merge mode): Backup invoice references appliedCreditId == localCreditId,
        // WITHOUT that credit being present in the backup -> must NOT silently attach to localCreditId; must roll back!
        val badMergeCreditPayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/15",
            timestamp = 100L,
            customers = listOf(sampleCustomer(id = 77L, phone = "09129998877")),
            invoices = listOf(
                sampleInvoice(
                    id = 88L,
                    number = "MERGE-BAD-CREDIT",
                    customerId = 77L,
                    isSettled = true,
                    paidAmount = 10_000_000L,
                    remainingAmount = 0L,
                    installments = emptyList()
                ).copy(
                    appliedCreditId = localCreditId,
                    appliedCreditAmount = 2_000_000L,
                    appliedCreditDetailsJson = """{"creditId":$localCreditId,"tomanAmountDeducted":2000000}"""
                )
            )
        )
        val latchA = CountDownLatch(1)
        val okA = AtomicBoolean(true)
        viewModel.restoreBackup(badMergeCreditPayload, replaceExisting = false) { ok, _ ->
            okA.set(ok)
            latchA.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latchA))
        assertFalse("Merge restore must reject unmapped appliedCreditId instead of falling back to local ID", okA.get())
        assertEquals(
            "Local DB invoices must remain unchanged after rollback",
            listOf("LOCAL-1"),
            db.salesInvoiceDao().getAllInvoicesList().map { it.invoiceNumber }
        )
        assertEquals(
            "Unrelated customer from rolled-back merge must not remain in DB",
            1,
            db.customerDao().getAllCustomersList().size
        )

        // Case B (Merge mode): Backup MeltBatch references abshodehFamilyId == localItemId (unrelated local item!)
        val badMergeMeltPayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/16",
            timestamp = 200L,
            customers = emptyList(),
            invoices = emptyList(),
            meltBatches = listOf(
                com.example.data.db.MeltBatchEntity(
                    id = 55L,
                    abshodehFamilyId = localItemId,
                    abshodehBarcode = "MISSING-ABSHODEH",
                    title = "بوته نامعتبر",
                    sourceItemIdsCsv = "$localItemId"
                )
            )
        )
        val latchB = CountDownLatch(1)
        val okB = AtomicBoolean(true)
        viewModel.restoreBackup(badMergeMeltPayload, replaceExisting = false) { ok, _ ->
            okB.set(ok)
            latchB.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latchB))
        assertFalse("Merge restore must reject unmapped meltBatch inventory IDs instead of falling back to local ID", okB.get())
        assertTrue(db.meltBatchDao().getAllMeltBatchesList().isEmpty())

        // Case C (Replace mode): Backup invoice attaches a credit belonging to a DIFFERENT customer -> caught by final pre-commit check and rolled back!
        val crossCustomerCreditPayload = DataBackupManager.BackupPayload(
            version = 4,
            createdAtShamsi = "1405/08/17",
            timestamp = 300L,
            customers = listOf(
                sampleCustomer(id = 10L, phone = "09121110001"),
                sampleCustomer(id = 20L, phone = "09121110002")
            ),
            invoices = listOf(
                sampleInvoice(
                    id = 100L,
                    number = "CROSS-CUST-INV",
                    customerId = 10L,
                    isSettled = true,
                    paidAmount = 10_000_000L,
                    remainingAmount = 0L,
                    installments = emptyList()
                ).copy(
                    appliedCreditId = 500L,
                    appliedCreditAmount = 2_000_000L
                )
            ),
            customerCredits = listOf(
                com.example.data.db.CustomerCreditEntity(
                    id = 500L,
                    customerId = 20L, // belongs to customer 20, NOT customer 10!
                    customerName = "مشتری دیگر",
                    customerPhone = "09121110002",
                    originalAmount = 5_000_000L,
                    creditKind = com.example.data.db.CustomerCreditEntity.KIND_FIXED_TOMAN
                )
            )
        )
        val latchC = CountDownLatch(1)
        val okC = AtomicBoolean(true)
        viewModel.restoreBackup(crossCustomerCreditPayload, replaceExisting = true) { ok, _ ->
            okC.set(ok)
            latchC.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latchC))
        assertFalse("Replace restore must roll back when appliedCredit belongs to a different customer", okC.get())
        // Local data must still be completely intact after rollback
        assertEquals(listOf("LOCAL-1"), db.salesInvoiceDao().getAllInvoicesList().map { it.invoiceNumber })
    }
}
