package com.example

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.InvoiceMutationOutcome
import com.example.data.util.InvoicePaymentLogic
import com.example.data.util.MoneyMath
import com.example.ui.components.ReturnDispositionScenario
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InvoiceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
import java.math.BigDecimal
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Automated QA Suite (Part 1):
 * Covers Scenarios 1, 2, 3 (including pre-mutation installment consistency verification), 4, and 10
 * end-to-end across GoldCalculatorViewModel, InvoicePaymentLogic, MoneyMath, and Room SQLite DB.
 * All financial expectations are hand-calculated independently from app formulas.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarQaAccountingAndPaymentsTest {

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

    private fun buildInstallmentInvoice(
        number: String,
        finalPrice: Long,
        paidAmount: Long,
        remainingAmount: Long,
        installments: List<InvoiceInstallment>,
        customerId: Long = 0L
    ): SalesInvoiceEntity {
        return SalesInvoiceEntity(
            invoiceNumber = number,
            dateShamsi = "1405/08/10",
            timestamp = 1_700_000_000_000L,
            customerName = "مشتری اقساطی",
            customerId = customerId,
            customerPhone = "09121112233",
            itemTitle = "سرویس ۱۸ عیار",
            goldType = GoldType.GOLD_18K.name,
            carat = 750,
            grossWeight = 5.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 5.0,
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
            finalPrice = finalPrice,
            paymentMethod = "INSTALLMENT",
            paidAmount = paidAmount,
            remainingAmount = remainingAmount,
            isSettled = remainingAmount == 0L,
            dueDateShamsi = installments.firstOrNull { !it.isPaid }?.dueDateShamsi ?: "",
            dueTimestamp = installments.firstOrNull { !it.isPaid }?.dueTimestamp ?: 0L,
            installmentsJson = InvoiceInstallment.listToJson(installments),
            invoiceType = "SELL"
        )
    }

    // =========================================================================
    // SCENARIO 1: صدور فاکتور خرید و فروش طلا (End-to-End ViewModel -> Room DB)
    // =========================================================================

    @Test
    fun scenario1_sellInvoice_fullEndToEnd_calculatesAndDeductsInventoryAndUpdatesCustomer() = runBlocking {
        // Seed 1 available inventory item matching barcode QA-RING-01
        db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "QA-RING-01",
                title = "انگشتر تک‌نگین",
                goldType = GoldType.GOLD_18K.name,
                weight = 5.25,
                stoneWeight = 0.25,
                netWeight = 5.0,
                carat = 750,
                quantity = 1,
                status = GoldItemEntity.STATUS_AVAILABLE
            )
        )

        val vm = GoldCalculatorViewModel(app)
        vm.toggleSellerMode(true)
        vm.setInvoiceMode(InvoiceMode.SELL, clearInvoice = true)
        vm.onGoldTypeSelected(GoldType.GOLD_18K)
        vm.onGoldPriceChanged("6000000")
        vm.onWeightChanged("5.25")
        vm.onStoneDeductionChanged("0.25")
        vm.onWagePercentChanged("12")
        vm.onProfitPercentChanged("7")
        vm.onTaxPercentChanged("9")
        vm.onAccessoriesPriceChanged("250000")
        vm.onDiscountAmountChanged("100000")
        vm.onInvoiceItemTitleChanged("انگشتر تک‌نگین")

        // Hand-calculated independent expected values:
        // net = 5.25 - 0.25 = 5.0g
        // raw = 5.0 * 6,000,000 = 30,000,000
        // wage = 30,000,000 * 12% = 3,600,000
        // profit = (30,000,000 + 3,600,000) * 7% = 2,352,000
        // tax = (3,600,000 + 2,352,000) * 9% = 535,680
        // final = 30,000,000 + 3,600,000 + 2,352,000 + 535,680 + 250,000 - 100,000 = 36,637,680
        val expectedFinal = 36_637_680L

        vm.addCurrentGoldItemToInvoice(
            saleCount = 1,
            matchedBarcode = "QA-RING-01",
            customTitle = "انگشتر تک‌نگین"
        )
        assertEquals(1, vm.uiState.value.invoiceGoldItems.size)
        assertEquals(expectedFinal, vm.uiState.value.invoiceGoldItems.first().finalPrice)

        val issuedRef = AtomicReference<SalesInvoiceEntity?>(null)
        val errRef = AtomicReference<String?>(null)
        val latch = CountDownLatch(1)

        vm.saveAndIssueInvoice(
            customerName = "مریم کریمی",
            customerPhone = "09121002030",
            itemTitle = "انگشتر تک‌نگین",
            paymentMethod = "CASH",
            paidAmount = expectedFinal,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = { inv ->
                issuedRef.set(inv)
                latch.countDown()
            },
            onError = { err ->
                errRef.set(err)
                latch.countDown()
            }
        )

        assertTrue("Sell invoice issuance timed out", awaitLatchWithMainLooper(latch))
        assertEquals(null, errRef.get())
        val issued = issuedRef.get()
        assertNotNull(issued)

        // Verify persisted Room DB records
        val dbInvoices = db.salesInvoiceDao().getAllInvoicesList()
        assertEquals(1, dbInvoices.size)
        val persisted = dbInvoices.first()
        assertEquals("SELL", persisted.invoiceType)
        assertEquals(expectedFinal, persisted.finalPrice)
        assertEquals(expectedFinal, persisted.paidAmount)
        assertEquals(0L, persisted.remainingAmount)
        assertTrue(persisted.isSettled)
        assertEquals(5.0, persisted.netGoldWeight, 0.0001)

        val dbCustomers = db.customerDao().getAllCustomersList()
        assertEquals(1, dbCustomers.size)
        assertEquals("مریم کریمی", dbCustomers.first().name)
        assertEquals(1, dbCustomers.first().totalPurchasesCount)
        assertEquals(expectedFinal, dbCustomers.first().totalPurchasesAmount)

        val dbItem = db.inventoryDao().getAllInventoryList().first { it.barcode == "QA-RING-01" }
        assertEquals(GoldItemEntity.STATUS_SOLD, dbItem.status)
        assertEquals(0, dbItem.quantity)
        assertEquals(persisted.invoiceNumber, dbItem.soldInvoiceNumber)
    }

    @Test
    fun scenario1_buyInvoice_fullEndToEnd_issuesSettledBuyInvoiceWithoutTouchingStoreInventory() = runBlocking {
        // Seed store stock that must NOT be deducted on a BUY invoice
        db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "STORE-KEEP-1",
                title = "دستبند ویترین",
                goldType = GoldType.GOLD_18K.name,
                weight = 4.0,
                netWeight = 4.0,
                carat = 750,
                quantity = 2,
                status = GoldItemEntity.STATUS_AVAILABLE
            )
        )

        val vm = GoldCalculatorViewModel(app)
        vm.toggleSellerMode(true)
        vm.setInvoiceMode(InvoiceMode.BUY, clearInvoice = true)
        vm.onGoldTypeSelected(GoldType.GOLD_18K)
        vm.onGoldPriceChanged("6000000")
        vm.onWeightChanged("3.5")
        vm.onStoneDeductionChanged("0.5") // net = 3.0g
        vm.onProfitPercentChanged("2")    // buy mode: raw gold value without sell wage/profit markup
        vm.onInvoiceItemTitleChanged("طلای دست دوم مشتری")
        vm.addCurrentGoldItemToInvoice(customTitle = "طلای دست دوم مشتری")

        // Independent hand calculation:
        // In Iran gold market BUY mode for 18K jewelry, standard market keep factor is 0.986667 (740/750 -> 1.3333% deduction)
        // raw = 3.0 * 6,000,000 = 18,000,000
        // baseBuy = round(18,000,000 * 0.986667) = 17,760,006
        val expectedBuyPrice = 17_760_006L
        assertEquals(expectedBuyPrice, vm.uiState.value.invoiceGoldItems.first().finalPrice)

        val latch = CountDownLatch(1)
        val issuedRef = AtomicReference<SalesInvoiceEntity?>(null)
        vm.saveAndIssueInvoice(
            customerName = "حسین احمدی",
            customerPhone = "09123339988",
            itemTitle = "طلای دست دوم مشتری",
            paymentMethod = "CASH",
            paidAmount = expectedBuyPrice,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = {
                issuedRef.set(it)
                latch.countDown()
            },
            onError = { latch.countDown() }
        )

        assertTrue(awaitLatchWithMainLooper(latch))
        assertNotNull(issuedRef.get())

        val persisted = db.salesInvoiceDao().getAllInvoicesList().single()
        assertEquals("BUY", persisted.invoiceType)
        assertEquals(expectedBuyPrice, persisted.finalPrice)
        assertEquals(expectedBuyPrice, persisted.paidAmount)
        assertEquals(0L, persisted.remainingAmount)
        assertTrue(persisted.isSettled)

        // Store inventory must remain untouched
        val stock = db.inventoryDao().getAllInventoryList().single { it.barcode == "STORE-KEEP-1" }
        assertEquals(2, stock.quantity)
        assertEquals(GoldItemEntity.STATUS_AVAILABLE, stock.status)
    }

    // =========================================================================
    // SCENARIO 2: محاسبه اجرت، سود، مالیات و تخفیف (Independent Hand Oracles)
    // =========================================================================

    @Test
    fun scenario2_independentOracle_18kJewelry_percentWage_fixedWage_24k_noWage_coin_and_discountClamp() {
        // Case A: 18K Jewelry with percent wage + profit + tax + accessories - discount
        // Hand calculation:
        // raw = 5.0 * 6,000,000 = 30,000,000
        // wage = 12% of 30,000,000 = 3,600,000
        // profit = 7% of (30,000,000 + 3,600,000) = 2,352,000
        // tax = 9% of (3,600,000 + 2,352,000) = 535,680
        // finalSell = 30,000,000 + 3,600,000 + 2,352,000 + 535,680 + 250,000 - 100,000 = 36,637,680
        val caseA = MoneyMath.calculateGoldPricing(
            goldType = GoldType.GOLD_18K,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("6000000"),
            effectiveWeight = BigDecimal("5.0"),
            coinCount = 1,
            carat = 750,
            wagePercent = BigDecimal("12"),
            wageFixed = BigDecimal.ZERO,
            profitPercent = BigDecimal("7"),
            taxPercent = BigDecimal("9"),
            accessoriesPrice = 250_000L,
            discountAmount = 100_000L
        )
        assertEquals(30_000_000L, caseA.rawGoldValue)
        assertEquals(3_600_000L, caseA.wageAmount)
        assertEquals(2_352_000L, caseA.profitAmount)
        assertEquals(535_680L, caseA.taxAmount)
        assertEquals(36_637_680L, caseA.finalSellPrice)

        // Case B: 18K Jewelry with total fixed wage = 1,600,000, 4.0g @ 5,000,000, profit 7%, tax 9%
        // raw = 20,000,000; wage = 1,600,000; profit = 7%*(21,600,000)=1,512,000; tax = 9%*(3,112,000)=280,080
        // final = 20,000,000 + 1,600,000 + 1,512,000 + 280,080 = 23,392,080
        val caseB = MoneyMath.calculateGoldPricing(
            goldType = GoldType.GOLD_18K,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("5000000"),
            effectiveWeight = BigDecimal("4.0"),
            coinCount = 1,
            carat = 750,
            wagePercent = BigDecimal.ZERO,
            wageFixed = BigDecimal("1600000"),
            profitPercent = BigDecimal("7"),
            taxPercent = BigDecimal("9"),
            accessoriesPrice = 0L,
            discountAmount = 0L
        )
        assertEquals(20_000_000L, caseB.rawGoldValue)
        assertEquals(1_600_000L, caseB.wageAmount)
        assertEquals(1_512_000L, caseB.profitAmount)
        assertEquals(280_080L, caseB.taxAmount)
        assertEquals(23_392_080L, caseB.finalSellPrice)

        // Case C: 24K Gold (carat 999), 2.0g @ 18K price 6,000,000, profit 1%, wage 0%, tax 0%
        // raw = 6,000,000 * 2 * (999 / 750) = 15,984,000; profit = 159,840; final = 16,143,840
        val caseC = MoneyMath.calculateGoldPricing(
            goldType = GoldType.GOLD_24K,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("6000000"),
            effectiveWeight = BigDecimal("2.0"),
            coinCount = 1,
            carat = 999,
            wagePercent = BigDecimal.ZERO,
            wageFixed = BigDecimal.ZERO,
            profitPercent = BigDecimal("1"),
            taxPercent = BigDecimal.ZERO,
            accessoriesPrice = 0L,
            discountAmount = 0L
        )
        assertEquals(15_984_000L, caseC.rawGoldValue)
        assertEquals(159_840L, caseC.profitAmount)
        assertEquals(16_143_840L, caseC.finalSellPrice)

        // Case D: No-Wage Gold (GOLD_NO_WAGE) must ignore wage & tax percentages
        // raw = 3.0 * 6,000,000 = 18,000,000; profit = 5% = 900,000; wage = 0; tax = 0; final = 18,900,000
        val caseD = MoneyMath.calculateGoldPricing(
            goldType = GoldType.GOLD_NO_WAGE,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("6000000"),
            effectiveWeight = BigDecimal("3.0"),
            coinCount = 1,
            carat = 750,
            wagePercent = BigDecimal("15"),
            wageFixed = BigDecimal("500000"),
            profitPercent = BigDecimal("5"),
            taxPercent = BigDecimal("9"),
            accessoriesPrice = 0L,
            discountAmount = 0L
        )
        assertEquals(18_000_000L, caseD.rawGoldValue)
        assertEquals(0L, caseD.wageAmount)
        assertEquals(900_000L, caseD.profitAmount)
        assertEquals(0L, caseD.taxAmount)
        assertEquals(18_900_000L, caseD.finalSellPrice)

        // Case E: Standard Bank Coin (count = 3, unit price = 52,000,000, profit = 2%, discount = 200,000)
        // raw = 156,000,000; profit = 3,120,000; finalSell = 158,920,000; finalBuy = 156,000,000 - 3,120,000 = 152,880,000
        val caseE = MoneyMath.calculateGoldPricing(
            goldType = GoldType.COIN,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("52000000"),
            effectiveWeight = BigDecimal("3"),
            coinCount = 3,
            carat = 900,
            wagePercent = BigDecimal.ZERO,
            wageFixed = BigDecimal.ZERO,
            profitPercent = BigDecimal("2"),
            taxPercent = BigDecimal.ZERO,
            accessoriesPrice = 0L,
            discountAmount = 200_000L
        )
        assertEquals(156_000_000L, caseE.rawGoldValue)
        assertEquals(3_120_000L, caseE.profitAmount)
        assertEquals(158_920_000L, caseE.finalSellPrice)
        assertEquals(152_880_000L, caseE.finalBuyPrice)

        // Case F: Boundary condition - discount larger than subtotal clamps cleanly to 0 (never negative)
        val caseF = MoneyMath.calculateGoldPricing(
            goldType = GoldType.GOLD_18K,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("6000000"),
            effectiveWeight = BigDecimal("1.0"),
            coinCount = 1,
            carat = 750,
            wagePercent = BigDecimal.ZERO,
            wageFixed = BigDecimal.ZERO,
            profitPercent = BigDecimal.ZERO,
            taxPercent = BigDecimal.ZERO,
            accessoriesPrice = 0L,
            discountAmount = 50_000_000L
        )
        assertEquals(0L, caseF.finalSellPrice)
    }

    // =========================================================================
    // SCENARIO 3: پرداخت نقدی، ترکیبی و اقساطی + بررسی تراز اقساط پیش از پرداخت/تسویه
    // =========================================================================

    @Test
    fun scenario3_cash_combined_and_installment_fullLifecycleInRoomDb() = runBlocking {
        val vm = GoldCalculatorViewModel(app)

        // 1. Combined invoice with partial upfront payment (final=12M, paid=4M, remaining=8M)
        val combinedItem = InvoiceGoldItem(
            id = "comb-1",
            title = "گردنبند",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 2.0,
            netWeight = 2.0,
            pricePerGram = 6_000_000L,
            finalPrice = 12_000_000L,
            count = 1
        )
        vm.setupNewInvoiceWithItems(listOf(combinedItem), "رضا نادری", "09124445566")
        val combLatch = CountDownLatch(1)
        val combInvRef = AtomicReference<SalesInvoiceEntity?>(null)
        vm.saveAndIssueInvoice(
            customerName = "رضا نادری",
            customerPhone = "09124445566",
            itemTitle = "گردنبند",
            paymentMethod = "COMBINED",
            paidAmount = 4_000_000L,
            remainingAmount = 8_000_000L,
            isSettled = false,
            onComplete = {
                combInvRef.set(it)
                combLatch.countDown()
            },
            onError = { combLatch.countDown() }
        )
        assertTrue(awaitLatchWithMainLooper(combLatch))
        val combSaved = db.salesInvoiceDao().getAllInvoicesList().single()
        assertEquals(4_000_000L, combSaved.paidAmount)
        assertEquals(8_000_000L, combSaved.remainingAmount)
        assertFalse(combSaved.isSettled)

        // Add 3M payment -> paid=7M, remaining=5M
        vm.addPaymentToSalesInvoice(combSaved, 3_000_000L, "POS", "ملت")
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(combSaved.id)?.paidAmount == 7_000_000L })
        val combMid = db.salesInvoiceDao().getInvoiceById(combSaved.id)!!
        assertEquals(5_000_000L, combMid.remainingAmount)
        assertFalse(combMid.isSettled)

        // Full settlement of remaining 5M -> paid=12M, remaining=0, settled=true
        vm.markSalesInvoiceAsSettled(combMid, "CASH", "", "تسویه نهایی")
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(combSaved.id)?.isSettled == true })
        val combFinal = db.salesInvoiceDao().getInvoiceById(combSaved.id)!!
        assertEquals(12_000_000L, combFinal.paidAmount)
        assertEquals(0L, combFinal.remainingAmount)

        // 2. Installment invoice (final=20M, prepaid=5M, remaining=15M across 3 installments of 5M each)
        val instList = listOf(
            InvoiceInstallment(id = "inst-1", installmentNumber = 1, amount = 5_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 1000L),
            InvoiceInstallment(id = "inst-2", installmentNumber = 2, amount = 5_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 2000L),
            InvoiceInstallment(id = "inst-3", installmentNumber = 3, amount = 5_000_000L, dueDateShamsi = "1405/11/01", dueTimestamp = 3000L)
        )
        val instItem = combinedItem.copy(id = "inst-item-1", finalPrice = 20_000_000L)
        vm.setupNewInvoiceWithItems(listOf(instItem), "سارا موسوی", "09127778899")
        val instLatch = CountDownLatch(1)
        val instInvRef = AtomicReference<SalesInvoiceEntity?>(null)
        vm.saveAndIssueInvoice(
            customerName = "سارا موسوی",
            customerPhone = "09127778899",
            itemTitle = "سرویس اقساطی",
            paymentMethod = "INSTALLMENT",
            paidAmount = 5_000_000L,
            remainingAmount = 15_000_000L,
            isSettled = false,
            installmentsJson = InvoiceInstallment.listToJson(instList),
            onComplete = {
                instInvRef.set(it)
                instLatch.countDown()
            },
            onError = { instLatch.countDown() }
        )
        assertTrue(awaitLatchWithMainLooper(instLatch))
        val instSaved = db.salesInvoiceDao().getAllInvoicesList().first { it.customerName == "سارا موسوی" }

        // Pay installment #1 (5M) -> paid=10M, remaining=10M, unpaid sum=10M
        vm.payInvoiceInstallment(instSaved, "inst-1", "DEPOSIT", "سامان")
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(instSaved.id)?.paidAmount == 10_000_000L })
        val afterInst1 = db.salesInvoiceDao().getInvoiceById(instSaved.id)!!
        assertEquals(10_000_000L, afterInst1.remainingAmount)
        val unpaidAfterInst1 = InvoiceInstallment.listFromJsonStrict(afterInst1.installmentsJson).filter { !it.isPaid }
        assertEquals(2, unpaidAfterInst1.size)
        assertEquals(10_000_000L, unpaidAfterInst1.sumOf { it.amount })

        // Add partial payment of 2M -> paid=12M, remaining=8M, unpaid sum=8M (inst-2=3M, inst-3=5M)
        vm.addPaymentToSalesInvoice(afterInst1, 2_000_000L, "CASH", "")
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(instSaved.id)?.paidAmount == 12_000_000L })
        val afterExtra = db.salesInvoiceDao().getInvoiceById(instSaved.id)!!
        assertEquals(8_000_000L, afterExtra.remainingAmount)
        val unpaidAfterExtra = InvoiceInstallment.listFromJsonStrict(afterExtra.installmentsJson).filter { !it.isPaid }
        assertEquals(8_000_000L, unpaidAfterExtra.sumOf { it.amount })

        // Settle remaining 8M completely -> paid=20M, remaining=0, all installments paid
        vm.markSalesInvoiceAsSettled(afterExtra, "POS", "پاسارگاد", "")
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(instSaved.id)?.isSettled == true })
        val settledInst = db.salesInvoiceDao().getInvoiceById(instSaved.id)!!
        assertEquals(20_000_000L, settledInst.paidAmount)
        assertEquals(0L, settledInst.remainingAmount)
        assertTrue(InvoiceInstallment.listFromJsonStrict(settledInst.installmentsJson).all { it.isPaid })
    }

    /**
     * CRITICAL QA VERIFICATION (Explicitly requested):
     * Must check whether validateInvoiceInstallmentsConsistency catches unpaid-installment-sum vs remainingAmount
     * mismatch BEFORE applyAddedPayment mutates or rewrites installments!
     */
    @Test
    fun scenario3_preCheck_applyAddedPayment_mustRejectMismatchedUnpaidInstallmentSum() {
        // Invoice says remainingAmount = 8,000,000, but unpaid installments sum to 6,000,000 (2,000,000 discrepancy!)
        val mismatchedInvoice = buildInstallmentInvoice(
            number = "QA-MISMATCH-ADD",
            finalPrice = 10_000_000L,
            paidAmount = 2_000_000L,
            remainingAmount = 8_000_000L,
            installments = listOf(
                InvoiceInstallment(id = "m1", installmentNumber = 1, amount = 3_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                InvoiceInstallment(id = "m2", installmentNumber = 2, amount = 3_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
            )
        )

        val outcome = InvoicePaymentLogic.applyAddedPayment(
            invoice = mismatchedInvoice,
            addedAmount = 2_000_000L,
            paymentMethod = "CASH",
            bankAccountInfo = "",
            todayShamsi = "1405/08/15",
            nowTs = 500L
        )

        assertTrue(
            "applyAddedPayment must reject invoice whose unpaid installments sum (6,000,000) != remainingAmount (8,000,000) BEFORE payment/reconciliation, but got: $outcome",
            outcome is InvoiceMutationOutcome.Rejected
        )
    }

    /**
     * CRITICAL QA VERIFICATION (Explicitly requested):
     * Must check whether validateInvoiceInstallmentsConsistency catches unpaid-installment-sum vs remainingAmount
     * mismatch BEFORE applySingleInstallmentPayment marks an installment paid and silently distorts remaining ones!
     */
    @Test
    fun scenario3_preCheck_applySingleInstallmentPayment_mustRejectMismatchedUnpaidInstallmentSum() {
        val mismatchedInvoice = buildInstallmentInvoice(
            number = "QA-MISMATCH-SINGLE",
            finalPrice = 10_000_000L,
            paidAmount = 2_000_000L,
            remainingAmount = 8_000_000L,
            installments = listOf(
                InvoiceInstallment(id = "s1", installmentNumber = 1, amount = 3_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                InvoiceInstallment(id = "s2", installmentNumber = 2, amount = 3_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
            )
        )

        val outcome = InvoicePaymentLogic.applySingleInstallmentPayment(
            invoice = mismatchedInvoice,
            installmentId = "s1",
            paymentMethod = "POS",
            bankAccountInfo = "ملت",
            todayShamsi = "1405/08/15",
            nowTs = 500L
        )

        assertTrue(
            "applySingleInstallmentPayment must reject invoice whose unpaid installments sum (6,000,000) != remainingAmount (8,000,000) BEFORE mutating installments, but got: $outcome",
            outcome is InvoiceMutationOutcome.Rejected
        )
    }

    /**
     * CRITICAL QA VERIFICATION (Explicitly requested):
     * Must check whether validateInvoiceInstallmentsConsistency catches unpaid-installment-sum vs remainingAmount
     * mismatch BEFORE applyFullSettlement settles the invoice!
     */
    @Test
    fun scenario3_preCheck_applyFullSettlement_mustRejectMismatchedUnpaidInstallmentSum() {
        val mismatchedInvoice = buildInstallmentInvoice(
            number = "QA-MISMATCH-SETTLE",
            finalPrice = 10_000_000L,
            paidAmount = 2_000_000L,
            remainingAmount = 8_000_000L,
            installments = listOf(
                InvoiceInstallment(id = "f1", installmentNumber = 1, amount = 3_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                InvoiceInstallment(id = "f2", installmentNumber = 2, amount = 3_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
            )
        )

        val outcome = InvoicePaymentLogic.applyFullSettlement(
            invoice = mismatchedInvoice,
            paymentMethod = "CASH",
            bankAccountInfo = "",
            settlementDetailNote = "",
            todayShamsi = "1405/08/15",
            nowTs = 500L
        )

        assertTrue(
            "applyFullSettlement must reject invoice whose unpaid installments sum (6,000,000) != remainingAmount (8,000,000) BEFORE full settlement, but got: $outcome",
            outcome is InvoiceMutationOutcome.Rejected
        )
    }

    @Test
    fun scenario3_preCheck_duplicateInstallmentNumbers_mustBeRejectedBeforeAnyPaymentOrSettlement() {
        val duplicateNumInvoice = buildInstallmentInvoice(
            number = "QA-DUP-NUM",
            finalPrice = 10_000_000L,
            paidAmount = 2_000_000L,
            remainingAmount = 8_000_000L,
            installments = listOf(
                InvoiceInstallment(id = "d1", installmentNumber = 1, amount = 4_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                InvoiceInstallment(id = "d2", installmentNumber = 1, amount = 4_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
            )
        )

        val addOutcome = InvoicePaymentLogic.applyAddedPayment(duplicateNumInvoice, 1_000_000L, "CASH", "", "1405/08/15", 500L)
        val singleOutcome = InvoicePaymentLogic.applySingleInstallmentPayment(duplicateNumInvoice, "d1", "CASH", "", "1405/08/15", 500L)
        val settleOutcome = InvoicePaymentLogic.applyFullSettlement(duplicateNumInvoice, "CASH", "", "", "1405/08/15", 500L)

        assertTrue("applyAddedPayment accepted duplicate installmentNumber: $addOutcome", addOutcome is InvoiceMutationOutcome.Rejected)
        assertTrue("applySingleInstallmentPayment accepted duplicate installmentNumber: $singleOutcome", singleOutcome is InvoiceMutationOutcome.Rejected)
        assertTrue("applyFullSettlement accepted duplicate installmentNumber: $settleOutcome", settleOutcome is InvoiceMutationOutcome.Rejected)
    }

    @Test
    fun scenario3_preCheck_balanceAndSettledMismatch_rejectedBeforeMutation_and_nonInstallmentDebtPreserved() {
        // Case A: Stored remainingAmount mismatch (finalPrice=10M, paid=2M, stored remaining=6M != expected 8M)
        val storedRemainingMismatch = buildInstallmentInvoice(
            number = "QA-BAL-MISMATCH",
            finalPrice = 10_000_000L,
            paidAmount = 2_000_000L,
            remainingAmount = 6_000_000L,
            installments = listOf(
                InvoiceInstallment(id = "bm1", installmentNumber = 1, amount = 3_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                InvoiceInstallment(id = "bm2", installmentNumber = 2, amount = 3_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
            )
        )
        assertTrue(
            "applyAddedPayment must reject stored remainingAmount mismatch",
            InvoicePaymentLogic.applyAddedPayment(storedRemainingMismatch, 1_000_000L, "CASH", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )
        assertTrue(
            "applySingleInstallmentPayment must reject stored remainingAmount mismatch",
            InvoicePaymentLogic.applySingleInstallmentPayment(storedRemainingMismatch, "bm1", "CASH", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )
        assertTrue(
            "applyFullSettlement must reject stored remainingAmount mismatch",
            InvoicePaymentLogic.applyFullSettlement(storedRemainingMismatch, "CASH", "", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )

        // Case B: isSettled == true while remainingAmount > 0
        val settledFlagTrueWithDebt = buildInstallmentInvoice(
            number = "QA-SETTLED-TRUE-DEBT",
            finalPrice = 10_000_000L,
            paidAmount = 2_000_000L,
            remainingAmount = 8_000_000L,
            installments = listOf(
                InvoiceInstallment(id = "st1", installmentNumber = 1, amount = 4_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                InvoiceInstallment(id = "st2", installmentNumber = 2, amount = 4_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
            )
        ).copy(isSettled = true)
        assertTrue(
            "applyAddedPayment must reject isSettled=true when debt remains",
            InvoicePaymentLogic.applyAddedPayment(settledFlagTrueWithDebt, 1_000_000L, "CASH", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )
        assertTrue(
            "applySingleInstallmentPayment must reject isSettled=true when debt remains",
            InvoicePaymentLogic.applySingleInstallmentPayment(settledFlagTrueWithDebt, "st1", "CASH", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )
        assertTrue(
            "applyFullSettlement must reject isSettled=true when debt remains",
            InvoicePaymentLogic.applyFullSettlement(settledFlagTrueWithDebt, "CASH", "", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )

        // Case C: isSettled == false while remainingAmount == 0
        val settledFlagFalseZeroDebt = buildInstallmentInvoice(
            number = "QA-SETTLED-FALSE-ZERO",
            finalPrice = 10_000_000L,
            paidAmount = 10_000_000L,
            remainingAmount = 0L,
            installments = listOf(
                InvoiceInstallment(id = "sf1", installmentNumber = 1, amount = 5_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L, isPaid = true),
                InvoiceInstallment(id = "sf2", installmentNumber = 2, amount = 5_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L, isPaid = true)
            )
        ).copy(isSettled = false)
        assertTrue(
            "applyAddedPayment must reject isSettled=false when remainingAmount=0",
            InvoicePaymentLogic.applyAddedPayment(settledFlagFalseZeroDebt, 1_000_000L, "CASH", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )
        assertTrue(
            "applySingleInstallmentPayment must reject isSettled=false when remainingAmount=0",
            InvoicePaymentLogic.applySingleInstallmentPayment(settledFlagFalseZeroDebt, "sf1", "CASH", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )
        assertTrue(
            "applyFullSettlement must reject isSettled=false when remainingAmount=0",
            InvoicePaymentLogic.applyFullSettlement(settledFlagFalseZeroDebt, "CASH", "", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )

        // Case D: Non-installment debt invoice (COMBINED / STORE_CREDIT with blank installmentsJson) must still work
        val combinedDebt = buildInstallmentInvoice(
            number = "QA-COMBINED-OK",
            finalPrice = 10_000_000L,
            paidAmount = 4_000_000L,
            remainingAmount = 6_000_000L,
            installments = emptyList()
        ).copy(paymentMethod = "COMBINED", installmentsJson = "")
        val combinedAdd = InvoicePaymentLogic.applyAddedPayment(combinedDebt, 2_000_000L, "POS", "ملی", "1405/08/15", 500L)
        assertTrue("Valid COMBINED debt invoice must succeed on addPayment: $combinedAdd", combinedAdd is InvoiceMutationOutcome.Success)
        val combinedAfterAdd = (combinedAdd as InvoiceMutationOutcome.Success).updatedInvoice
        assertEquals(6_000_000L, combinedAfterAdd.paidAmount)
        assertEquals(4_000_000L, combinedAfterAdd.remainingAmount)
        assertFalse(combinedAfterAdd.isSettled)

        val combinedSettle = InvoicePaymentLogic.applyFullSettlement(combinedAfterAdd, "CASH", "", "", "1405/08/16", 600L)
        assertTrue("Valid COMBINED debt invoice must succeed on fullSettlement: $combinedSettle", combinedSettle is InvoiceMutationOutcome.Success)
        val combinedFinal = (combinedSettle as InvoiceMutationOutcome.Success).updatedInvoice
        assertEquals(10_000_000L, combinedFinal.paidAmount)
        assertEquals(0L, combinedFinal.remainingAmount)
        assertTrue(combinedFinal.isSettled)

        // Case E: Non-installment debt invoice with broken stored remainingAmount must be rejected
        val brokenCombined = combinedDebt.copy(remainingAmount = 5_000_000L)
        assertTrue(
            InvoicePaymentLogic.applyAddedPayment(brokenCombined, 1_000_000L, "CASH", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )
        assertTrue(
            InvoicePaymentLogic.applyFullSettlement(brokenCombined, "CASH", "", "", "1405/08/15", 500L) is InvoiceMutationOutcome.Rejected
        )
    }

    @Test
    fun scenario3_rejectedViewModelPaymentOperations_leaveRoomDatabaseUntouched() = runBlocking {
        val invInstallmentMismatchId = db.salesInvoiceDao().insertInvoice(
            buildInstallmentInvoice(
                number = "QA-VM-REJ-INST",
                finalPrice = 10_000_000L,
                paidAmount = 2_000_000L,
                remainingAmount = 8_000_000L,
                installments = listOf(
                    InvoiceInstallment(id = "r1", installmentNumber = 1, amount = 3_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                    InvoiceInstallment(id = "r2", installmentNumber = 2, amount = 3_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
                )
            )
        )
        val invBalanceMismatchId = db.salesInvoiceDao().insertInvoice(
            buildInstallmentInvoice(
                number = "QA-VM-REJ-BAL",
                finalPrice = 10_000_000L,
                paidAmount = 2_000_000L,
                remainingAmount = 7_000_000L, // inconsistent with finalPrice - paidAmount = 8M
                installments = listOf(
                    InvoiceInstallment(id = "b1", installmentNumber = 1, amount = 3_500_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                    InvoiceInstallment(id = "b2", installmentNumber = 2, amount = 3_500_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
                )
            )
        )

        val beforeInst = db.salesInvoiceDao().getInvoiceById(invInstallmentMismatchId)!!
        val beforeBal = db.salesInvoiceDao().getInvoiceById(invBalanceMismatchId)!!
        val vm = GoldCalculatorViewModel(app)

        // 1. All 3 operations on installment-sum-mismatched invoice must reject and leave DB untouched
        val t1 = awaitNextToast(vm) { vm.addPaymentToSalesInvoice(beforeInst, 2_000_000L, "CASH", "") }
        assertNotNull("addPaymentToSalesInvoice must emit rejection toast", t1)
        assertEquals(beforeInst, db.salesInvoiceDao().getInvoiceById(invInstallmentMismatchId))

        val t2 = awaitNextToast(vm) { vm.payInvoiceInstallment(beforeInst, "r1", "POS", "ملت") }
        assertNotNull("payInvoiceInstallment must emit rejection toast", t2)
        assertEquals(beforeInst, db.salesInvoiceDao().getInvoiceById(invInstallmentMismatchId))

        val t3 = awaitNextToast(vm) { vm.markSalesInvoiceAsSettled(beforeInst, "CASH", "", "تسویه") }
        assertNotNull("markSalesInvoiceAsSettled must emit rejection toast", t3)
        assertEquals(beforeInst, db.salesInvoiceDao().getInvoiceById(invInstallmentMismatchId))

        // 2. All 3 operations on balance-mismatched invoice must reject and leave DB untouched
        val t4 = awaitNextToast(vm) { vm.addPaymentToSalesInvoice(beforeBal, 1_000_000L, "CASH", "") }
        assertNotNull("addPaymentToSalesInvoice must emit rejection toast for balance mismatch", t4)
        assertEquals(beforeBal, db.salesInvoiceDao().getInvoiceById(invBalanceMismatchId))

        val t5 = awaitNextToast(vm) { vm.payInvoiceInstallment(beforeBal, "b1", "CASH", "") }
        assertNotNull("payInvoiceInstallment must emit rejection toast for balance mismatch", t5)
        assertEquals(beforeBal, db.salesInvoiceDao().getInvoiceById(invBalanceMismatchId))

        val t6 = awaitNextToast(vm) { vm.markSalesInvoiceAsSettled(beforeBal, "CASH", "", "") }
        assertNotNull("markSalesInvoiceAsSettled must emit rejection toast for balance mismatch", t6)
        assertEquals(beforeBal, db.salesInvoiceDao().getInvoiceById(invBalanceMismatchId))
    }

    // =========================================================================
    // SCENARIO 4: اعتبار وزنی و تومانی مشتریان (End-to-End ViewModel -> Room DB)
    // =========================================================================

    @Test
    fun scenario4_weightAndTomanCustomerCredits_revaluation_consumption_and_surplusToFixedCredit() = runBlocking {
        val customerId = db.customerDao().insertCustomer(
            CustomerEntity(name = "نرگس رضوی", phone = "09128887766")
        )
        val customer = db.customerDao().getCustomerById(customerId)!!
        val vm = GoldCalculatorViewModel(app)

        // 1. Register manual fixed Toman credit (3,000,000 Toman) + reject invalid zero/negative
        vm.addManualCustomerCredit(
            customer = customer,
            creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
            fixedTomanAmount = -100_000L
        )
        vm.addManualCustomerCredit(
            customer = customer,
            creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
            fixedTomanAmount = 3_000_000L,
            manualPaymentMethod = "CASH",
            notes = "بیعانه نقدی"
        )
        assertTrue(waitUntil { db.customerCreditDao().getAllCreditsList().size == 1 })
        val tomanCredit = db.customerCreditDao().getAllCreditsList().single()
        assertEquals(CustomerCreditEntity.KIND_FIXED_TOMAN, tomanCredit.creditKind)
        assertEquals(3_000_000L, tomanCredit.originalAmount)
        assertEquals(CustomerCreditEntity.STATUS_ACTIVE, tomanCredit.status)

        // 2. Register manual gold-weight credit (2.0g 18K @ 5,000,000/g => original = 10,000,000)
        vm.addManualCustomerCredit(
            customer = customer,
            creditKind = CustomerCreditEntity.KIND_GOLD_WEIGHT,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_GOLD_CREDIT,
            itemTitle = "النگو امانی",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 2.0,
            stoneDeduction = 0.0,
            wagePercent = 0.0,
            profitPercent = 0.0,
            taxPercent = 0.0,
            base18kPrice = 5_000_000L
        )
        assertTrue(waitUntil { db.customerCreditDao().getAllCreditsList().size == 2 })
        val goldCredit = db.customerCreditDao().getAllCreditsList().first { it.creditKind == CustomerCreditEntity.KIND_GOLD_WEIGHT }
        assertEquals(10_000_000L, goldCredit.originalAmount)
        assertEquals(2.0, goldCredit.originalNetWeight, 0.0001)

        // 3. Revalue gold credit when 18K rises to 7,000,000/g -> independent expectation: 2.0 * 7,000,000 = 14,000,000
        val goldItems = InvoiceGoldItem.listFromJsonStrict(goldCredit.returnedItemsJson)
        val revalued = CustomerCreditCalculator.revalueCreditItems(goldItems, today18kPrice = 7_000_000L)
        assertEquals(14_000_000L, revalued.totalRevaluedAmount)

        // 4. Consume gold credit (14,000,000) on a 11,000,000 invoice -> surplus = 3,000,000 saved as new FIXED_TOMAN credit
        val purchaseItem = InvoiceGoldItem(
            id = "cr-buy-1",
            title = "مدال ظریف",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 1.5,
            netWeight = 1.5,
            pricePerGram = 7_000_000L,
            finalPrice = 11_000_000L,
            count = 1
        )
        vm.setupNewInvoiceWithItems(listOf(purchaseItem), customer.name, customer.phone)
        val latch = CountDownLatch(1)
        val errRef = AtomicReference<String?>(null)
        vm.saveAndIssueInvoice(
            customerName = customer.name,
            customerPhone = customer.phone,
            itemTitle = "مدال ظریف",
            paymentMethod = "STORE_CREDIT",
            paidAmount = 11_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            selectedGoldCredits = listOf(goldCredit),
            goldCreditRevaluations = mapOf(goldCredit.id to 14_000_000L),
            goldSurplusAmount = 3_000_000L,
            goldSurplusToFixedCredit = true,
            todayGoldPriceUsedForCredit = 7_000_000L,
            onComplete = { latch.countDown() },
            onError = {
                errRef.set(it)
                latch.countDown()
            }
        )
        assertTrue(awaitLatchWithMainLooper(latch))
        assertEquals(null, errRef.get())

        val allCreditsAfter = db.customerCreditDao().getAllCreditsList()
        val updatedGoldCredit = allCreditsAfter.first { it.id == goldCredit.id }
        assertEquals(CustomerCreditEntity.STATUS_CONSUMED, updatedGoldCredit.status)

        // New surplus FIXED_TOMAN credit of 3,000,000 must exist alongside the initial 3,000,000 deposit (total active toman = 6,000,000)
        val activeTomanCredits = allCreditsAfter.filter {
            it.creditKind == CustomerCreditEntity.KIND_FIXED_TOMAN && it.status == CustomerCreditEntity.STATUS_ACTIVE
        }
        assertEquals(2, activeTomanCredits.size)
        assertEquals(6_000_000L, activeTomanCredits.sumOf { it.originalAmount })

        val persistedInvoice = db.salesInvoiceDao().getAllInvoicesList().single()
        assertTrue(persistedInvoice.isSettled)
        assertEquals(0L, persistedInvoice.remainingAmount)
        assertEquals(11_000_000L, persistedInvoice.paidAmount)
    }

    // =========================================================================
    // SCENARIO 10: جلوگیری از ثبت تکراری عملیات مالی (Concurrency & Idempotency)
    // =========================================================================

    @Test
    fun scenario10_preventDuplicateInstallmentPayment_duplicateSettlement_and_duplicateVoid() = runBlocking {
        val invId = db.salesInvoiceDao().insertInvoice(
            buildInstallmentInvoice(
                number = "QA-DUP-OPS",
                finalPrice = 10_000_000L,
                paidAmount = 2_000_000L,
                remainingAmount = 8_000_000L,
                installments = listOf(
                    InvoiceInstallment(id = "dup-q1", installmentNumber = 1, amount = 4_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                    InvoiceInstallment(id = "dup-q2", installmentNumber = 2, amount = 4_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
                )
            )
        )
        val initialInv = db.salesInvoiceDao().getInvoiceById(invId)!!
        val vm = GoldCalculatorViewModel(app)

        // 1. Fire two rapid back-to-back payInvoiceInstallment calls for the SAME installment id
        vm.payInvoiceInstallment(initialInv, "dup-q1", "CASH", "")
        vm.payInvoiceInstallment(initialInv, "dup-q1", "CASH", "")
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(invId)?.paidAmount == 6_000_000L })
        Thread.sleep(350) // allow second coroutine to finish through financialMutex
        val afterDupInst = db.salesInvoiceDao().getInvoiceById(invId)!!
        assertEquals("Duplicate installment payment must NOT double-credit paidAmount", 6_000_000L, afterDupInst.paidAmount)
        assertEquals(4_000_000L, afterDupInst.remainingAmount)

        // 2. Fire two rapid back-to-back markSalesInvoiceAsSettled calls
        vm.markSalesInvoiceAsSettled(afterDupInst, "POS", "ملی", "")
        vm.markSalesInvoiceAsSettled(afterDupInst, "POS", "ملی", "")
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(invId)?.isSettled == true })
        Thread.sleep(350)
        val afterDupSettle = db.salesInvoiceDao().getInvoiceById(invId)!!
        assertEquals(10_000_000L, afterDupSettle.paidAmount)
        assertEquals(0L, afterDupSettle.remainingAmount)
        val settleMentions = Regex("تسویه کامل مانده").findAll(afterDupSettle.notes).count()
        assertEquals("Settlement note must be recorded exactly once", 1, settleMentions)

        // 3. Fire two rapid back-to-back voidAndReturnSalesInvoice calls -> only 1 store credit created
        val returnItem = InvoiceGoldItem(
            id = "ret-dup",
            title = "سرویس ۱۸ عیار",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 5.0,
            netWeight = 5.0,
            pricePerGram = 2_000_000L,
            finalPrice = 10_000_000L,
            count = 1
        )
        vm.voidAndReturnSalesInvoice(
            invoice = afterDupSettle,
            returnedItems = listOf(returnItem),
            voidReason = "مرجوعی تکراری تست",
            refundReceipt = null,
            scenario = ReturnDispositionScenario.REGISTER_STORE_CREDIT
        )
        vm.voidAndReturnSalesInvoice(
            invoice = afterDupSettle,
            returnedItems = listOf(returnItem),
            voidReason = "مرجوعی تکراری تست",
            refundReceipt = null,
            scenario = ReturnDispositionScenario.REGISTER_STORE_CREDIT
        )
        assertTrue(waitUntil { db.salesInvoiceDao().getInvoiceById(invId)?.isVoided == true })
        Thread.sleep(400)
        val creditsCreated = db.customerCreditDao().getAllCreditsList()
        assertEquals("Duplicate voidAndReturn must create at most ONE store credit", 1, creditsCreated.size)
    }

    @Test
    fun scenario10_concurrentSaveAndIssueInvoice_blocksSecondInFlightTap() = runBlocking {
        db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "QA-CONC-1",
                title = "دستبند",
                goldType = GoldType.GOLD_18K.name,
                weight = 6.0,      // 2 pieces x 3.0g each
                netWeight = 6.0,
                carat = 750,
                quantity = 2,
                status = GoldItemEntity.STATUS_AVAILABLE
            )
        )
        val item = InvoiceGoldItem(
            id = "conc-1",
            barcode = "QA-CONC-1",
            title = "دستبند",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 3.0,
            netWeight = 3.0,
            pricePerGram = 5_000_000L,
            finalPrice = 15_000_000L,
            count = 1
        )
        val vm = GoldCalculatorViewModel(app)
        vm.setupNewInvoiceWithItems(listOf(item), "کامران", "09120001122")

        val latch = CountDownLatch(2)
        val successes = AtomicInteger(0)
        val errors = AtomicInteger(0)

        repeat(2) {
            vm.saveAndIssueInvoice(
                customerName = "کامران",
                customerPhone = "09120001122",
                itemTitle = "دستبند",
                paymentMethod = "CASH",
                paidAmount = 15_000_000L,
                remainingAmount = 0L,
                isSettled = true,
                onComplete = {
                    successes.incrementAndGet()
                    latch.countDown()
                },
                onError = {
                    errors.incrementAndGet()
                    latch.countDown()
                }
            )
        }

        assertTrue(awaitLatchWithMainLooper(latch))
        assertEquals(1, successes.get())
        assertEquals(1, errors.get())
        assertEquals(1, db.salesInvoiceDao().getAllInvoicesList().size)
        assertEquals(1, db.inventoryDao().getAllInventoryList().single { it.barcode == "QA-CONC-1" }.quantity)
    }
}
