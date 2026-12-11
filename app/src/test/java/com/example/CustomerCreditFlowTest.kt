package com.example

import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.MarketIconType
import com.example.data.model.MarketItem
import com.example.data.model.RefundReceipt
import com.example.data.model.SalesDetailedReportSummary
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.CustomerLedgerEntryType
import com.example.ui.components.calculateGoldBalance
import kotlin.math.round
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CustomerCreditFlowTest {

    private fun computeGoldItemFinalPrice(
        netWeight: Double,
        pricePerGram: Long,
        wagePercent: Double,
        profitPercent: Double,
        taxPercent: Double = 0.0,
        accessoriesPrice: Long = 0L,
        discountAmount: Long = 0L
    ): Long {
        val rawGold = com.example.data.util.MoneyMath.rawGoldValueToman(pricePerGram, netWeight, 750)
        val wage = com.example.data.util.MoneyMath.percentOf(rawGold, wagePercent)
        val profit = com.example.data.util.MoneyMath.percentOf(rawGold + wage, profitPercent)
        val tax = com.example.data.util.MoneyMath.percentOf(profit + wage, taxPercent)
        return (rawGold + wage + profit + tax + accessoriesPrice - discountAmount).coerceAtLeast(0L)
    }

    @Test
    fun `revalueCreditItems yields zero delta for identical item even if gold price doubles`() {
        val oldPrice = 5_000_000L
        val todayPrice = 10_000_000L

        val returnedItem = InvoiceGoldItem(
            id = "ret-1",
            title = "النگو طلا",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 8.0,
            stoneDeduction = 1.0,
            netWeight = 7.0,
            pricePerGram = oldPrice,
            wagePercent = 5.0,
            profitPercent = 7.0,
            taxPercent = 0.0,
            accessoriesPrice = 500_000L,
            finalPrice = computeGoldItemFinalPrice(
                netWeight = 7.0,
                pricePerGram = oldPrice,
                wagePercent = 5.0,
                profitPercent = 7.0,
                accessoriesPrice = 500_000L
            )
        )

        val revaluation = CustomerCreditCalculator.revalueCreditItems(
            items = listOf(returnedItem),
            today18kPrice = todayPrice
        )

        val newSameItemPrice = computeGoldItemFinalPrice(
            netWeight = 7.0,
            pricePerGram = todayPrice,
            wagePercent = 5.0,
            profitPercent = 7.0,
            accessoriesPrice = 500_000L
        )

        assertEquals(newSameItemPrice, revaluation.totalRevaluedAmount)
        assertEquals(0L, newSameItemPrice - revaluation.totalRevaluedAmount)
    }

    @Test
    fun `revalueCreditItems calculates positive netCustomerPayable for heavier higher-wage item`() {
        val oldPrice = 6_000_000L
        val todayPrice = 8_000_000L

        val returnedItem = InvoiceGoldItem(
            id = "ret-2",
            title = "النگو مرجوعی",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 8.0,
            stoneDeduction = 1.0,
            netWeight = 7.0,
            pricePerGram = oldPrice,
            wagePercent = 5.0,
            profitPercent = 7.0,
            accessoriesPrice = 500_000L,
            finalPrice = computeGoldItemFinalPrice(7.0, oldPrice, 5.0, 7.0, accessoriesPrice = 500_000L)
        )

        val revaluation = CustomerCreditCalculator.revalueCreditItems(
            items = listOf(returnedItem),
            today18kPrice = todayPrice
        )
        val newItemPrice = computeGoldItemFinalPrice(
            netWeight = 8.0,
            pricePerGram = todayPrice,
            wagePercent = 7.0,
            profitPercent = 7.0
        )

        val netCustomerPayable = newItemPrice - revaluation.totalRevaluedAmount
        assertTrue(netCustomerPayable > 0L)
        val expectedCreditAtToday = computeGoldItemFinalPrice(7.0, todayPrice, 5.0, 7.0, accessoriesPrice = 500_000L)
        assertEquals(expectedCreditAtToday, revaluation.totalRevaluedAmount)
        assertEquals(newItemPrice - expectedCreditAtToday, netCustomerPayable)
    }

    @Test
    fun `revalueCreditItems calculates surplusRefundToCustomer for lighter replacement item`() {
        val todayPrice = 7_500_000L

        val returnedItem = InvoiceGoldItem(
            id = "ret-3",
            title = "دستبند مرجوعی",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 7.0,
            stoneDeduction = 0.0,
            netWeight = 7.0,
            pricePerGram = 5_000_000L,
            wagePercent = 7.0,
            profitPercent = 7.0,
            finalPrice = computeGoldItemFinalPrice(7.0, 5_000_000L, 7.0, 7.0)
        )

        val revaluation = CustomerCreditCalculator.revalueCreditItems(
            items = listOf(returnedItem),
            today18kPrice = todayPrice
        )
        val newLighterItemPrice = computeGoldItemFinalPrice(
            netWeight = 5.0,
            pricePerGram = todayPrice,
            wagePercent = 5.0,
            profitPercent = 7.0
        )

        val surplusRefund = revaluation.totalRevaluedAmount - newLighterItemPrice
        assertTrue(surplusRefund > 0L)
    }

    @Test
    fun `matchesCustomer normalizes Persian digits and handles name fallback`() {
        assertTrue(
            CustomerCreditCalculator.matchesCustomer(
                creditPhone = "۰۹۱۲۳۴۵۶۷۸۹",
                creditName = "علی رضایی",
                inputPhone = "09123456789",
                inputName = "شخص دیگر"
            )
        )
        assertFalse(
            CustomerCreditCalculator.matchesCustomer(
                creditPhone = "09123456789",
                creditName = "علی رضایی",
                inputPhone = "09120000000",
                inputName = "علی رضایی"
            )
        )
        assertTrue(
            CustomerCreditCalculator.matchesCustomer(
                creditPhone = "",
                creditName = "Sara",
                inputPhone = "",
                inputName = "sara"
            )
        )
    }

    @Test
    fun `resolveToday18kPrice prefers gold18 market price`() {
        val price = CustomerCreditCalculator.resolveToday18kPrice(
            marketItems = listOf(
                MarketItem(
                    id = "gold18",
                    title = "طلای ۱۸ عیار",
                    price = 9_250_000.0,
                    priceFormatted = "9,250,000",
                    changePercent = 0.0,
                    sparklinePoints = emptyList(),
                    iconType = MarketIconType.GOLD_BAR,
                    symbolKey = "gold18"
                )
            )
        )
        assertEquals(9_250_000L, price)
    }

    @Test
    fun `calculateGoldBalance and SalesDetailedReportSummary exclude BUY, separate STORE_CREDIT voids, and track credit cashflow`() {
        val voidedItem = InvoiceGoldItem(
            id = "void-row-1",
            rowIndex = 0,
            title = "النگو مرجوعی",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 7.0,
            stoneDeduction = 0.0,
            netWeight = 7.0,
            pricePerGram = 5_000_000L,
            wageAmount = 1_750_000L,
            profitAmount = 2_572_500L,
            finalPrice = 39_322_500L
        )
        val voidedCreditInvoice = SalesInvoiceEntity(
            id = 1,
            invoiceNumber = "INV-1001",
            dateShamsi = "1404/01/10",
            customerName = "مریم کریمی",
            customerPhone = "09121112233",
            itemTitle = "النگو مرجوعی",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 7.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 7.0,
            pricePerGram = 5_000_000L,
            wageAmount = 1_750_000L,
            profitAmount = 2_572_500L,
            finalPrice = 39_322_500L,
            paidAmount = 39_322_500L,
            invoiceType = "SELL",
            isVoided = true,
            itemsJson = InvoiceGoldItem.listToJson(listOf(voidedItem)),
            returnedItemsJson = InvoiceGoldItem.listToJson(listOf(voidedItem)),
            refundReceiptJson = RefundReceipt(
                invoiceNumber = "INV-1001",
                customerName = "مریم کریمی",
                customerPhone = "09121112233",
                refundAmount = 39_322_500L,
                refundMethod = "STORE_CREDIT"
            ).toJson()
        )

        // فاکتور خرید از مشتری (نباید در فروش قطعی و تراز فروش محاسبه شود)
        val buyInvoice = SalesInvoiceEntity(
            id = 2,
            invoiceNumber = "BUY-2001",
            dateShamsi = "1404/01/11",
            customerName = "فروشنده متفرقه",
            customerPhone = "09129998877",
            itemTitle = "طلای خریداری‌شده",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 10.0,
            netGoldWeight = 10.0,
            pricePerGram = 6_000_000L,
            finalPrice = 60_000_000L,
            paidAmount = 60_000_000L,
            invoiceType = "BUY"
        )

        // فاکتور جدید با اعتبار خرید: ارزش روز اعتبار ۵۰ میلیون، فاکتور جدید ۶۲ میلیون => ۱۲ میلیون دریافت نقدی جدید
        val newBiggerInvoice = SalesInvoiceEntity(
            id = 3,
            invoiceNumber = "INV-1002",
            dateShamsi = "1404/01/15",
            customerName = "مریم کریمی",
            customerPhone = "09121112233",
            itemTitle = "سرویس ۸ گرمی",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 8.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 8.0,
            pricePerGram = 6_500_000L,
            wageAmount = 4_000_000L,
            profitAmount = 6_000_000L,
            finalPrice = 62_000_000L,
            paymentMethod = "CASH",
            paidAmount = 62_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            invoiceType = "SELL",
            appliedCreditId = 10L,
            appliedCreditAmount = 50_000_000L,
            creditRefundToCustomerAmount = 0L
        )

        // فاکتور جدید کوچک‌تر از اعتبار: ارزش روز اعتبار ۵۰ میلیون، فاکتور جدید ۳۵ میلیون => ۱۵ میلیون عودت مازاد به مشتری
        val newSmallerInvoice = SalesInvoiceEntity(
            id = 4,
            invoiceNumber = "INV-1003",
            dateShamsi = "1404/01/16",
            customerName = "سهراب نوری",
            customerPhone = "09125554433",
            itemTitle = "انگشتر ۵ گرمی",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 5.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 5.0,
            pricePerGram = 6_000_000L,
            wageAmount = 2_000_000L,
            profitAmount = 3_000_000L,
            finalPrice = 35_000_000L,
            paymentMethod = "STORE_CREDIT",
            paidAmount = 35_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            invoiceType = "SELL",
            appliedCreditId = 11L,
            appliedCreditAmount = 50_000_000L,
            creditRefundToCustomerAmount = 15_000_000L,
            creditRefundToCustomerMethod = "CASH"
        )

        val allInvoices = listOf(voidedCreditInvoice, buyInvoice, newBiggerInvoice, newSmallerInvoice)

        val balance = calculateGoldBalance(allInvoices, includeWageInProfit = true)
        assertEquals(3, balance.invoicesCount) // BUY excluded
        assertEquals(2, balance.activeInvoicesCount)
        assertEquals(1, balance.voidedInvoicesCount)

        // اوزان و سود فروش قطعی (فقط فاکتورهای ۳ و ۴)
        assertEquals(13.0, balance.netGoldWeightTotal, 0.001)
        assertEquals(9_000_000L, balance.profitAmountTotal)
        assertEquals(6_000_000L, balance.wageAmountTotal)
        assertEquals(15_000_000L, balance.netOperatingProfit)

        // تفکیک مرجوعی اعتبار خرید vs عودت نقدی
        assertEquals(39_322_500L, balance.voidedCreditIssuedTotal)
        assertEquals(0L, balance.voidedRefundTotal)

        // جریان نقدی فاکتورهای جدید با اعتبار خرید:
        // روی فاکتور ۳: ۵۰ میلیون اعتبار اعمال شده، ۱۲ میلیون نقد دریافتی
        // روی فاکتور ۴: ۳۵ میلیون اعتبار روی مبلغ فاکتور (coerceAtMost(35M))، ۰ نقد دریافتی، ۱۵ میلیون عودت مازاد به مشتری
        assertEquals(85_000_000L, balance.appliedCreditTotal)
        assertEquals(12_000_000L, balance.cashCollectedTotal)
        assertEquals(15_000_000L, balance.creditSurplusRefundedTotal)
        assertEquals(97_000_000L, balance.totalCollected)
        assertEquals(balance.totalCollected, balance.appliedCreditTotal + balance.cashCollectedTotal)

        val summary = SalesDetailedReportSummary.calculate(allInvoices, includeWageInProfit = true)
        assertEquals(2, summary.totalCount)
        assertEquals(13.0, summary.totalNetWeightAll, 0.001)
        assertEquals(97_000_000L, summary.totalSales)
        assertEquals(85_000_000L, summary.totalCreditApplied)
        assertEquals(12_000_000L, summary.totalCashCollected)
        assertEquals(15_000_000L, summary.totalCreditSurplusRefunded)
        assertEquals(15_000_000L, summary.netOperatingProfit)
    }

    @Test
    fun `buildCustomerFinancialDossier aggregates active credit revaluation, receipts, and store payouts accurately`() {
        val customer = CustomerEntity(
            id = 42L,
            name = "مریم کریمی",
            phone = "09121112233",
            totalPurchasesCount = 2,
            totalPurchasesAmount = 97_000_000L
        )

        val returnedItem = InvoiceGoldItem(
            id = "bangle-7g",
            title = "النگو طلا",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 7.0,
            netWeight = 7.0,
            pricePerGram = 5_000_000L,
            wagePercent = 5.0,
            profitPercent = 7.0,
            finalPrice = computeGoldItemFinalPrice(7.0, 5_000_000L, 5.0, 7.0)
        )

        val activeCredit = CustomerCreditEntity(
            id = 100L,
            customerId = 42L,
            customerName = "مریم کریمی",
            customerPhone = "۰۹۱۲۱۱۱۲۲۳۳", // Persian digits to verify normalization
            sourceInvoiceId = 1L,
            sourceInvoiceNumber = "INV-101",
            sourceDateShamsi = "1404/01/10",
            returnedItemsJson = InvoiceGoldItem.listToJson(listOf(returnedItem)),
            originalAmount = returnedItem.finalPrice,
            originalNetWeight = 7.0,
            originalPricePerGram = 5_000_000L,
            notes = "تعویض با النگو سنگین‌تر در مراجعه بعدی",
            status = CustomerCreditEntity.STATUS_ACTIVE,
            createdAt = 1000L
        )

        val consumedCredit = CustomerCreditEntity(
            id = 101L,
            customerId = 42L,
            customerName = "مریم کریمی",
            customerPhone = "09121112233",
            sourceInvoiceId = 2L,
            sourceInvoiceNumber = "INV-102",
            sourceDateShamsi = "1404/01/12",
            returnedItemsJson = InvoiceGoldItem.listToJson(listOf(returnedItem)),
            originalAmount = 40_000_000L,
            originalNetWeight = 7.0,
            originalPricePerGram = 5_000_000L,
            status = CustomerCreditEntity.STATUS_CONSUMED,
            consumedInvoiceId = 3L,
            consumedInvoiceNumber = "INV-103",
            consumedDateShamsi = "1404/01/14",
            todayGoldPrice18kUsed = 6_000_000L,
            revaluedCreditAmount = 50_000_000L,
            newInvoiceFinalPrice = 35_000_000L,
            settlementDirection = CustomerCreditEntity.DIRECTION_STORE_REFUNDS,
            netDifferenceAmount = 15_000_000L,
            refundToCustomerMethod = "CASH",
            createdAt = 2000L
        )

        val unrelatedCredit = CustomerCreditEntity(
            id = 102L,
            customerId = 999L,
            customerName = "مشتری دیگر",
            customerPhone = "09120000000",
            originalAmount = 10_000_000L,
            originalNetWeight = 2.0,
            status = CustomerCreditEntity.STATUS_ACTIVE
        )

        val sellWithSurplus = SalesInvoiceEntity(
            id = 3L,
            invoiceNumber = "INV-103",
            dateShamsi = "1404/01/14",
            timestamp = 3000L,
            customerName = "مریم کریمی",
            customerPhone = "09121112233",
            itemTitle = "انگشتر ۵ گرمی",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 5.0,
            netGoldWeight = 5.0,
            pricePerGram = 6_000_000L,
            finalPrice = 35_000_000L,
            paymentMethod = "STORE_CREDIT",
            paidAmount = 35_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            invoiceType = "SELL",
            appliedCreditId = 101L,
            appliedCreditAmount = 50_000_000L,
            creditRefundToCustomerAmount = 15_000_000L,
            creditRefundToCustomerMethod = "CASH"
        )

        val activeInstallmentSell = SalesInvoiceEntity(
            id = 4L,
            invoiceNumber = "INV-104",
            dateShamsi = "1404/01/18",
            timestamp = 4000L,
            customerName = "مریم کریمی",
            customerPhone = "09121112233",
            itemTitle = "گردنبند ۶ گرمی",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 6.0,
            netGoldWeight = 6.0,
            pricePerGram = 7_000_000L,
            finalPrice = 50_000_000L,
            paymentMethod = "INSTALLMENT",
            paidAmount = 30_000_000L,
            remainingAmount = 20_000_000L,
            isSettled = false,
            invoiceType = "SELL"
        )

        val voidCashRefundInv = SalesInvoiceEntity(
            id = 5L,
            invoiceNumber = "INV-105",
            dateShamsi = "1404/01/20",
            timestamp = 5000L,
            customerName = "مریم کریمی",
            customerPhone = "09121112233",
            itemTitle = "گوشواره ۲ گرمی",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 2.0,
            netGoldWeight = 2.0,
            pricePerGram = 7_000_000L,
            finalPrice = 16_000_000L,
            paidAmount = 16_000_000L,
            invoiceType = "SELL",
            isVoided = true,
            voidTimestamp = 5100L,
            refundReceiptJson = RefundReceipt(
                invoiceNumber = "INV-105",
                customerName = "مریم کریمی",
                customerPhone = "09121112233",
                refundAmount = 16_000_000L,
                refundMethod = "CASH",
                dateShamsi = "1404/01/20"
            ).toJson()
        )

        val buyFromCustomer = SalesInvoiceEntity(
            id = 6L,
            invoiceNumber = "BUY-106",
            dateShamsi = "1404/01/22",
            timestamp = 6000L,
            customerName = "مریم کریمی",
            customerPhone = "09121112233",
            itemTitle = "طلای متفرقه",
            goldType = "GOLD_NO_WAGE",
            carat = 750,
            grossWeight = 3.0,
            netGoldWeight = 3.0,
            pricePerGram = 7_000_000L,
            finalPrice = 21_000_000L,
            paidAmount = 21_000_000L,
            invoiceType = "BUY",
            paymentMethod = "BANK_TRANSFER"
        )

        val marketItems = listOf(
            MarketItem(
                id = "gold18",
                title = "طلای ۱۸ عیار",
                price = 8_000_000.0,
                priceFormatted = "8,000,000",
                changePercent = 0.0,
                sparklinePoints = emptyList(),
                iconType = MarketIconType.GOLD_BAR,
                symbolKey = "gold18"
            )
        )

        val dossier = CustomerCreditCalculator.buildCustomerFinancialDossier(
            customer = customer,
            allCredits = listOf(activeCredit, consumedCredit, unrelatedCredit),
            allInvoices = listOf(sellWithSurplus, activeInstallmentSell, voidCashRefundInv, buyFromCustomer),
            marketItems = marketItems
        )

        assertEquals(2, dossier.allCredits.size)
        assertEquals(1, dossier.activeCreditCount)
        assertEquals(1, dossier.consumedCredits.size)
        assertEquals(7.0, dossier.activeCreditTotalNetWeight, 0.001)
        val expectedTodayValue = computeGoldItemFinalPrice(7.0, 8_000_000L, 5.0, 7.0)
        assertEquals(expectedTodayValue, dossier.activeCreditRevaluedTotal)

        // دریافتی‌ها و اعتبارها روی فاکتورهای فروش فعال (INV-103 و INV-104)
        assertEquals(2, dossier.activeSellInvoicesCount)
        assertEquals(85_000_000L, dossier.totalActiveSalesAmount)
        assertEquals(30_000_000L, dossier.totalReceivedCashOnSales)
        assertEquals(35_000_000L, dossier.totalCreditAppliedOnSales)
        assertEquals(20_000_000L, dossier.totalCustomerDebtRemaining)

        // پرداختی‌های فروشگاه به مشتری: ۱۵M مازاد اعتبار + ۱۶M عودت نقدی ابطال + ۲۱M خرید طلا از مشتری
        assertEquals(15_000_000L, dossier.totalCreditSurplusRefunded)
        assertEquals(16_000_000L, dossier.totalVoidCashRefunds)
        assertEquals(21_000_000L, dossier.totalStoreBuyPaid)
        assertEquals(52_000_000L, dossier.totalStorePayoutToCustomer)

        // بررسی حضور همه ۵ نوع رویداد در دفترچه تراکنش‌ها
        val types = dossier.ledgerEntries.map { it.type }.toSet()
        assertTrue(CustomerLedgerEntryType.INVOICE_RECEIPT in types)
        assertTrue(CustomerLedgerEntryType.CREDIT_REGISTERED in types)
        assertTrue(CustomerLedgerEntryType.CREDIT_SURPLUS_REFUND in types)
        assertTrue(CustomerLedgerEntryType.VOID_CASH_REFUND in types)
        assertTrue(CustomerLedgerEntryType.STORE_BUY_FROM_CUSTOMER in types)
    }

    @Test
    fun `manual GOLD_WEIGHT credit revalues with market price while FIXED_TOMAN credit stays constant`() {
        val manualGoldItem = CustomerCreditCalculator.buildManualGoldItem(
            title = "اعتبار طلایی ۸ گرمی",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 8.0,
            stoneDeduction = 0.0,
            wagePercent = 8.0,
            profitPercent = 7.0,
            taxPercent = 0.0,
            accessoriesPrice = 0L,
            base18kPrice = 7_000_000L
        )
        assertEquals(8.0, manualGoldItem.netWeight, 0.001)
        val expectedInitial = computeGoldItemFinalPrice(8.0, 7_000_000L, 8.0, 7.0)
        assertEquals(expectedInitial, manualGoldItem.finalPrice)

        val manualGoldCredit = CustomerCreditEntity(
            id = 201L,
            customerId = 55L,
            customerName = "حسین احمدی",
            customerPhone = "09123334455",
            sourceInvoiceNumber = "MAN-201",
            sourceDateShamsi = "1404/02/01",
            returnedItemsJson = InvoiceGoldItem.listToJson(listOf(manualGoldItem)),
            originalAmount = manualGoldItem.finalPrice,
            originalNetWeight = manualGoldItem.netWeight,
            originalPricePerGram = manualGoldItem.pricePerGram,
            creditKind = CustomerCreditEntity.KIND_GOLD_WEIGHT,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_GOLD_CREDIT,
            notes = "توافق ۸ گرم ۱۸ عیار با اجرت ۸ و سود ۷",
            status = CustomerCreditEntity.STATUS_ACTIVE,
            createdAt = 1000L
        )

        val fixedTomanCredit = CustomerCreditEntity(
            id = 202L,
            customerId = 55L,
            customerName = "حسین احمدی",
            customerPhone = "09123334455",
            sourceInvoiceNumber = "MAN-202",
            sourceDateShamsi = "1404/02/02",
            returnedItemsJson = "",
            originalAmount = 15_000_000L,
            originalNetWeight = 0.0,
            originalPricePerGram = 0L,
            creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
            manualPaymentMethod = "POS",
            notes = "بیعانه کارتخوان",
            status = CustomerCreditEntity.STATUS_ACTIVE,
            createdAt = 2000L
        )

        // نرخ طلا از ۷ میلیون به ۱۰ میلیون می‌رسد
        val newTodayRate = 10_000_000L
        val goldEvaluated = CustomerCreditCalculator.evaluateActiveCreditValue(manualGoldCredit, newTodayRate)
        val expectedTodayGold = computeGoldItemFinalPrice(8.0, newTodayRate, 8.0, 7.0)
        assertEquals(expectedTodayGold, goldEvaluated)

        // اعتبار ثابت تومانی دقیقاً ۱۵ میلیون باقی می‌ماند
        val tomanEvaluated = CustomerCreditCalculator.evaluateActiveCreditValue(fixedTomanCredit, newTodayRate)
        assertEquals(15_000_000L, tomanEvaluated)

        val customer = CustomerEntity(id = 55L, name = "حسین احمدی", phone = "09123334455")
        val marketItems = listOf(
            MarketItem(
                id = "gold18",
                title = "طلای ۱۸ عیار",
                price = newTodayRate.toDouble(),
                priceFormatted = "10,000,000",
                changePercent = 0.0,
                sparklinePoints = emptyList(),
                iconType = MarketIconType.GOLD_BAR,
                symbolKey = "gold18"
            )
        )

        val dossier = CustomerCreditCalculator.buildCustomerFinancialDossier(
            customer = customer,
            allCredits = listOf(manualGoldCredit, fixedTomanCredit),
            allInvoices = emptyList(),
            marketItems = marketItems
        )

        assertEquals(2, dossier.activeCreditCount)
        assertEquals(8.0, dossier.activeCreditTotalNetWeight, 0.001)
        assertEquals(expectedTodayGold, dossier.activeGoldCreditRevaluedTotal)
        assertEquals(15_000_000L, dossier.activeFixedTomanTotal)
        assertEquals(expectedTodayGold + 15_000_000L, dossier.activeCreditRevaluedTotal)

        // هیچ‌کدام نباید باعث محاسبه عودت یا فروش جعلی شوند
        assertEquals(0, dossier.activeSellInvoicesCount)
        assertEquals(0L, dossier.totalStorePayoutToCustomer)
        assertEquals(2, dossier.ledgerEntries.size)
        assertTrue(dossier.ledgerEntries.all { it.type == CustomerLedgerEntryType.CREDIT_REGISTERED })
    }

    @Test
    fun `buildManualGoldItem deducts fixed discountAmount alongside wage and profit`() {
        val todayRate = 8_000_000L
        val goldItemWithDiscount = CustomerCreditCalculator.buildManualGoldItem(
            title = "دستبند ۸ گرمی",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 8.0,
            stoneDeduction = 0.0,
            wagePercent = 10.0,
            profitPercent = 7.0,
            taxPercent = 0.0,
            accessoriesPrice = 0L,
            discountAmount = 50_000L,
            base18kPrice = todayRate
        )
        val expected = computeGoldItemFinalPrice(
            netWeight = 8.0,
            pricePerGram = todayRate,
            wagePercent = 10.0,
            profitPercent = 7.0,
            discountAmount = 50_000L
        )
        assertEquals(expected, goldItemWithDiscount.finalPrice)

        // نرخ روز تغییر می‌کند -> کسر ۵۰,۰۰۰ ت در ارزیابی مجدد حفظ می‌شود
        val newTodayRate = 9_500_000L
        val revalued = CustomerCreditCalculator.revalueCreditItems(
            items = listOf(goldItemWithDiscount),
            today18kPrice = newTodayRate
        )
        val expectedAtNewRate = computeGoldItemFinalPrice(
            netWeight = 8.0,
            pricePerGram = newTodayRate,
            wagePercent = 10.0,
            profitPercent = 7.0,
            discountAmount = 50_000L
        )
        assertEquals(expectedAtNewRate, revalued.totalRevaluedAmount)
    }

    @Test
    fun `calculateMultiCreditSettlement handles multiple gold credits, partial Fixed Toman FIFO, and gold surplus without touching Toman balance`() {
        val todayRate = 10_000_000L

        val goldItem1 = CustomerCreditCalculator.buildManualGoldItem(
            title = "اعتبار ۳ گرم ۱۸ عیار",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 3.0,
            stoneDeduction = 0.0,
            wagePercent = 3.0,
            profitPercent = 7.0,
            taxPercent = 0.0,
            accessoriesPrice = 0L,
            discountAmount = 0L,
            base18kPrice = 8_000_000L
        )
        val goldItem2 = CustomerCreditCalculator.buildManualGoldItem(
            title = "اعتبار ۵ گرم ۱۸ عیار با کسر",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 5.0,
            stoneDeduction = 0.0,
            wagePercent = 10.0,
            profitPercent = 7.0,
            taxPercent = 0.0,
            accessoriesPrice = 0L,
            discountAmount = 50_000L,
            base18kPrice = 8_000_000L
        )

        val goldCredit1 = CustomerCreditEntity(
            id = 1L,
            returnedItemsJson = InvoiceGoldItem.listToJson(listOf(goldItem1)),
            originalAmount = goldItem1.finalPrice,
            originalNetWeight = 3.0,
            creditKind = CustomerCreditEntity.KIND_GOLD_WEIGHT,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_GOLD_CREDIT,
            status = CustomerCreditEntity.STATUS_ACTIVE
        )
        val goldCredit2 = CustomerCreditEntity(
            id = 2L,
            returnedItemsJson = InvoiceGoldItem.listToJson(listOf(goldItem2)),
            originalAmount = goldItem2.finalPrice,
            originalNetWeight = 5.0,
            creditKind = CustomerCreditEntity.KIND_GOLD_WEIGHT,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_GOLD_CREDIT,
            status = CustomerCreditEntity.STATUS_ACTIVE
        )

        val toman1 = CustomerCreditEntity(
            id = 3L,
            originalAmount = 20_000_000L,
            usedAmount = 5_000_000L, // ۱۵M مانده فعال
            creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
            status = CustomerCreditEntity.STATUS_ACTIVE
        )
        val toman2 = CustomerCreditEntity(
            id = 4L,
            originalAmount = 10_000_000L,
            usedAmount = 0L,
            creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_PRIOR_BALANCE,
            status = CustomerCreditEntity.STATUS_ACTIVE
        )

        val g1Value = computeGoldItemFinalPrice(3.0, todayRate, 3.0, 7.0)
        val g2Value = computeGoldItemFinalPrice(5.0, todayRate, 10.0, 7.0, discountAmount = 50_000L)
        val combinedGold = g1Value + g2Value
        val combinedToman = 15_000_000L + 10_000_000L // 25,000,000

        // حالت ۱: جمع اعتبار طلایی + تومانی کمتر از فاکتور است -> پرداخت مانده نقدی
        val largeInvoice = combinedGold + combinedToman + 12_000_000L
        val planUnder = CustomerCreditCalculator.calculateMultiCreditSettlement(
            invoiceFinalPrice = largeInvoice,
            isCreditApplied = true,
            isGoldCreditEnabled = true,
            selectedGoldCredits = listOf(goldCredit1, goldCredit2),
            isTomanCreditEnabled = true,
            activeTomanCredits = listOf(toman1, toman2),
            today18kPrice = todayRate
        )
        assertEquals(combinedGold, planUnder.totalGoldCreditValue)
        assertEquals(combinedToman, planUnder.totalAvailableTomanCredit)
        assertEquals(combinedToman, planUnder.tomanAppliedToInvoice)
        assertEquals(0L, planUnder.tomanRemainingInWallet)
        assertEquals(0L, planUnder.goldSurplusAmount)
        assertEquals(12_000_000L, planUnder.netCustomerPayable)

        // حالت ۲: اعتبار طلایی به تنهایی بیشتر از فاکتور است -> مازاد طلا، و اعتبار تومانی اصلاً دست نمی‌خورد!
        val smallInvoice = combinedGold - 8_000_000L
        val planGoldSurplus = CustomerCreditCalculator.calculateMultiCreditSettlement(
            invoiceFinalPrice = smallInvoice,
            isCreditApplied = true,
            isGoldCreditEnabled = true,
            selectedGoldCredits = listOf(goldCredit1, goldCredit2),
            isTomanCreditEnabled = true,
            activeTomanCredits = listOf(toman1, toman2),
            today18kPrice = todayRate
        )
        assertEquals(smallInvoice, planGoldSurplus.goldAppliedToInvoice)
        assertEquals(8_000_000L, planGoldSurplus.goldSurplusAmount)
        assertEquals(0L, planGoldSurplus.tomanAppliedToInvoice)
        assertEquals(combinedToman, planGoldSurplus.tomanRemainingInWallet)
        assertEquals(0L, planGoldSurplus.netCustomerPayable)

        // حالت ۳: اعتبار طلایی کمتر از فاکتور است، اما با تومانی جمعاً بیشتر می‌شود -> کسر جزئی از تومانی و حفظ باقیمانده
        val midInvoice = g1Value + 18_000_000L
        val planPartialToman = CustomerCreditCalculator.calculateMultiCreditSettlement(
            invoiceFinalPrice = midInvoice,
            isCreditApplied = true,
            isGoldCreditEnabled = true,
            selectedGoldCredits = listOf(goldCredit1),
            isTomanCreditEnabled = true,
            activeTomanCredits = listOf(toman1, toman2),
            today18kPrice = todayRate
        )
        assertEquals(g1Value, planPartialToman.goldAppliedToInvoice)
        assertEquals(18_000_000L, planPartialToman.tomanAppliedToInvoice)
        assertEquals(7_000_000L, planPartialToman.tomanRemainingInWallet)
        assertEquals(0L, planPartialToman.goldSurplusAmount)
        assertEquals(0L, planPartialToman.netCustomerPayable)
    }

    @Test
    fun `buildCustomerFinancialDossier sums remaining active Fixed Toman credits and omits surplus refund when converted to credit`() {
        val customer = CustomerEntity(id = 77L, name = "رضا محمدی", phone = "09127778899")
        val partialToman = CustomerCreditEntity(
            id = 301L,
            customerId = 77L,
            customerName = "رضا محمدی",
            customerPhone = "09127778899",
            originalAmount = 20_000_000L,
            usedAmount = 12_000_000L,
            creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
            status = CustomerCreditEntity.STATUS_ACTIVE,
            createdAt = 1000L
        )
        val goldSurplusAsFixedToman = CustomerCreditEntity(
            id = 302L,
            customerId = 77L,
            customerName = "رضا محمدی",
            customerPhone = "09127778899",
            sourceInvoiceNumber = "INV-300",
            originalAmount = 6_500_000L,
            usedAmount = 0L,
            creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
            originType = CustomerCreditEntity.ORIGIN_GOLD_SURPLUS,
            status = CustomerCreditEntity.STATUS_ACTIVE,
            createdAt = 2000L
        )
        val sellWithSurplusConverted = SalesInvoiceEntity(
            id = 300L,
            invoiceNumber = "INV-300",
            dateShamsi = "1404/03/01",
            timestamp = 1900L,
            customerName = "رضا محمدی",
            customerPhone = "09127778899",
            itemTitle = "انگشتر ۴ گرمی",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 4.0,
            netGoldWeight = 4.0,
            pricePerGram = 8_000_000L,
            finalPrice = 35_000_000L,
            paymentMethod = "STORE_CREDIT",
            paidAmount = 35_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            invoiceType = "SELL",
            appliedCreditId = 299L,
            appliedCreditAmount = 35_000_000L,
            creditRefundToCustomerAmount = 0L,
            creditRefundToCustomerMethod = "FIXED_TOMAN_CREDIT"
        )

        val dossier = CustomerCreditCalculator.buildCustomerFinancialDossier(
            customer = customer,
            allCredits = listOf(partialToman, goldSurplusAsFixedToman),
            allInvoices = listOf(sellWithSurplusConverted),
            marketItems = emptyList()
        )

        // مانده تجمیع‌شده: (۲۰M - ۱۲M) + ۶.۵M = ۱۴.۵M (بدون تکرار ردیف)
        assertEquals(14_500_000L, dossier.activeFixedTomanTotal)
        assertEquals(14_500_000L, dossier.activeCreditRevaluedTotal)
        assertEquals(35_000_000L, dossier.totalCreditAppliedOnSales)
        // چون مازاد به اعتبار ثابت تومانی تبدیل شده نه عودت نقدی، خروجی صندوق صفر است
        assertEquals(0L, dossier.totalCreditSurplusRefunded)
        assertEquals(0L, dossier.totalStorePayoutToCustomer)
    }

    @Test
    fun `buildManualGoldItem and revalueCreditItems handle Bank Coin, Parsian Coin spinner, and Ingot spinner with count gt 1`() {
        // ۱) سکه تمام امامی بانکی: ۲ عدد، نرخ روز واحد ۷۰,۰۰۰,۰۰۰ تومان، سود ۵ درصد
        val coinItem = CustomerCreditCalculator.buildManualGoldItem(
            title = "سکه تمام امامی",
            goldType = GoldType.COIN,
            carat = 900,
            grossWeight = 8.133,
            stoneDeduction = 0.0,
            wagePercent = 0.0,
            profitPercent = 5.0,
            taxPercent = 0.0,
            accessoriesPrice = 0L,
            discountAmount = 0L,
            base18kPrice = 70_000_000L,
            count = 2
        )
        assertEquals(2, coinItem.count)
        assertEquals(16.266, coinItem.netWeight, 0.001)
        assertEquals(147_000_000L, coinItem.finalPrice) // (70M * 2) * 1.05

        // ارزیابی مجدد سکه با نرخ روز جدید ۸۰,۰۰۰,۰۰۰ تومان
        val coinRevalued = CustomerCreditCalculator.revalueCreditItems(
            items = listOf(coinItem),
            today18kPrice = 10_000_000L,
            coinUnitPriceOverrides = mapOf(coinItem.id to 80_000_000L)
        )
        assertEquals(168_000_000L, coinRevalued.totalRevaluedAmount) // (80M * 2) * 1.05

        val nimCoin = CustomerCreditCalculator.buildManualGoldItem(
            title = "نیم سکه بهار آزادی",
            goldType = GoldType.COIN,
            carat = 900,
            grossWeight = 4.066,
            stoneDeduction = 0.0,
            wagePercent = 0.0,
            profitPercent = 0.0,
            taxPercent = 0.0,
            accessoriesPrice = 0L,
            base18kPrice = 35_000_000L,
            count = 1
        )
        assertEquals("nim", CustomerCreditCalculator.resolveCoinSymbolKey(nimCoin))

        // ۲) سکه پارسیان (اسپینر ۰.۵ گرمی): ۳ عدد، عیار ۷۵۰، سود ۷ درصد
        val parsianItem = CustomerCreditCalculator.buildManualGoldItem(
            title = "سکه پارسیان",
            goldType = GoldType.COIN,
            carat = 750,
            grossWeight = 0.5,
            stoneDeduction = 0.0,
            wagePercent = 0.0,
            profitPercent = 7.0,
            taxPercent = 0.0,
            accessoriesPrice = 0L,
            discountAmount = 0L,
            base18kPrice = 10_000_000L,
            count = 3
        )
        assertEquals(3, parsianItem.count)
        assertEquals(1.5, parsianItem.netWeight, 0.001)
        // rawGold = 10M * 1.5 = 15M; profit 7% = 1,050,000 -> 16,050,000
        assertEquals(16_050_000L, parsianItem.finalPrice)

        val parsianRevalued = CustomerCreditCalculator.revalueCreditItems(
            items = listOf(parsianItem),
            today18kPrice = 12_000_000L
        )
        // rawGold = 12M * 1.5 = 18M; profit 7% = 1,260,000 -> 19,260,000
        assertEquals(19_260_000L, parsianRevalued.totalRevaluedAmount)

        // ۳) شمش ۲۴ عیار (اسپینر ۵ گرمی): ۲ عدد، عیار ۹۹۹، اجرت ۰، سود ۳ درصد
        val ingotItem = CustomerCreditCalculator.buildManualGoldItem(
            title = "شمش ۲۴ عیار (۹۹۹)",
            goldType = GoldType.GOLD_MELTED,
            carat = 999,
            grossWeight = 5.0,
            stoneDeduction = 0.0,
            wagePercent = 0.0,
            profitPercent = 3.0,
            taxPercent = 0.0,
            accessoriesPrice = 0L,
            discountAmount = 0L,
            base18kPrice = 7_500_000L,
            count = 2
        )
        assertEquals(2, ingotItem.count)
        assertEquals(10.0, ingotItem.netWeight, 0.001)
        // 7.5M * (999/750) = 9,990,000 per gram -> 10g = 99,900,000 -> +3% = 102,897,000
        assertEquals(102_897_000L, ingotItem.finalPrice)

        val ingotRevalued = CustomerCreditCalculator.revalueCreditItems(
            items = listOf(ingotItem),
            today18kPrice = 7_500_000L
        )
        assertEquals(ingotItem.finalPrice, ingotRevalued.totalRevaluedAmount)
    }

    @Test
    fun `manual deposit CARD_TO_CARD origin label and SellerBankAccount card helpers resolve accurately`() {
        val credit = CustomerCreditEntity(
            id = 401L,
            creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
            originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
            manualPaymentMethod = "CARD_TO_CARD",
            originalAmount = 12_000_000L,
            status = CustomerCreditEntity.STATUS_ACTIVE
        )
        val label = CustomerCreditCalculator.creditOriginLabel(credit)
        assertTrue(label.contains("کارت به کارت"))

        val explicitCardBank = com.example.data.preferences.SellerBankAccount(
            bankName = "بانک ملی",
            accountOwner = "گالری طلا",
            accountNumber = "01057891234",
            cardNumber = "6037-9971-1111-2222"
        )
        assertEquals("6037-9971-1111-2222", explicitCardBank.effectiveCardNumber)
        assertTrue(explicitCardBank.cardDisplayTitle.contains("6037-9971-1111-2222"))

        val legacyCardInAccountField = com.example.data.preferences.SellerBankAccount(
            bankName = "بانک ملت",
            accountOwner = "فروشگاه",
            accountNumber = "۶۱۰۴-۳۳۷۸-۱۲۳۴-۵۶۷۸"
        )
        assertEquals("۶۱۰۴-۳۳۷۸-۱۲۳۴-۵۶۷۸", legacyCardInAccountField.effectiveCardNumber)
    }

    @Test
    fun `SellerBankAccount and SellerProfilePreferences separate account, shaba, card, and delete granularly`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

        // ۱) بررسی جداسازی شماره شبا و شماره حساب (از جمله شبای ثبت‌شده در فیلد قدیمی)
        val combinedAccount = com.example.data.preferences.SellerBankAccount(
            id = "acc-combined",
            bankName = "بانک سامان",
            accountOwner = "گالری طلا",
            accountNumber = "8210123456",
            cardNumber = "6219-8610-1234-5678",
            shabaNumber = "IR120560082101000123456789"
        )
        assertEquals("8210123456", combinedAccount.effectiveAccountNumber)
        assertEquals("IR120560082101000123456789", combinedAccount.effectiveShabaNumber)
        assertEquals("6219-8610-1234-5678", combinedAccount.effectiveCardNumber)
        assertTrue(combinedAccount.shabaDisplayTitle.contains("IR120560082101000123456789"))

        val legacyShabaInAccount = com.example.data.preferences.SellerBankAccount(
            id = "acc-legacy-shaba",
            bankName = "بانک ملت",
            accountOwner = "فروشگاه",
            accountNumber = "IR980120000000001122334455"
        )
        assertEquals("", legacyShabaInAccount.effectiveAccountNumber)
        assertEquals("IR980120000000001122334455", legacyShabaInAccount.effectiveShabaNumber)
        assertEquals("", legacyShabaInAccount.effectiveCardNumber)

        // ۲) ذخیره در SharedPreferences و بازیابی JSON همراه با فیلد شبا
        com.example.data.preferences.SellerProfilePreferences.saveBankAccounts(
            context,
            listOf(combinedAccount, legacyShabaInAccount)
        )
        val loaded = com.example.data.preferences.SellerProfilePreferences.getBankAccounts(context)
        assertEquals(2, loaded.size)
        assertEquals("IR120560082101000123456789", loaded.first { it.id == "acc-combined" }.effectiveShabaNumber)

        // ۳) حذف تکی شماره کارت از رکورد ترکیبی نباید شماره حساب یا شبا را پاک کند
        com.example.data.preferences.SellerProfilePreferences.removeCardNumberFromBank(context, "acc-combined")
        val afterCardRemove = com.example.data.preferences.SellerProfilePreferences.getBankAccounts(context)
            .first { it.id == "acc-combined" }
        assertEquals("8210123456", afterCardRemove.effectiveAccountNumber)
        assertEquals("IR120560082101000123456789", afterCardRemove.effectiveShabaNumber)
        assertEquals("", afterCardRemove.effectiveCardNumber)

        // ۴) حذف شماره حساب از رکورد ترکیبی نباید شبا را پاک کند
        com.example.data.preferences.SellerProfilePreferences.removeAccountNumberFromBank(context, "acc-combined")
        val afterAccountRemove = com.example.data.preferences.SellerProfilePreferences.getBankAccounts(context)
            .first { it.id == "acc-combined" }
        assertEquals("", afterAccountRemove.effectiveAccountNumber)
        assertEquals("IR120560082101000123456789", afterAccountRemove.effectiveShabaNumber)

        // ۵) حذف آخرین فیلد باقی‌مانده (شبا) رکورد را حذف می‌کند و لیست باید خالی بماند (بدون بازگشت خودکار پیش‌فرض)
        com.example.data.preferences.SellerProfilePreferences.removeShabaNumberFromBank(context, "acc-combined")
        val afterAllRemoved = com.example.data.preferences.SellerProfilePreferences.getBankAccounts(context)
        assertFalse(afterAllRemoved.any { it.id == "acc-combined" })
        assertTrue(afterAllRemoved.any { it.id == "acc-legacy-shaba" })
    }

    @Test
    fun `deleting last bank account or POS device keeps lists empty instead of restoring defaults`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = context.getSharedPreferences("seller_profile_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        // ۱) در حالت اولیه (بدون کلید ذخیره‌شده) مقادیر پیش‌فرض برگردانده می‌شوند
        val initialBanks = com.example.data.preferences.SellerProfilePreferences.getBankAccounts(context)
        val initialPos = com.example.data.preferences.SellerProfilePreferences.getPosDevices(context)
        assertTrue(initialBanks.isNotEmpty())
        assertTrue(initialPos.isNotEmpty())

        // ۲) حذف تک‌تک حساب‌ها -> لیست باید کاملاً خالی بماند
        initialBanks.forEach { acc ->
            com.example.data.preferences.SellerProfilePreferences.removeBankAccount(context, acc.id)
        }
        assertTrue(com.example.data.preferences.SellerProfilePreferences.getBankAccounts(context).isEmpty())

        // ۳) حذف تک‌تک کارتخوان‌ها -> لیست باید کاملاً خالی بماند
        initialPos.forEach { dev ->
            com.example.data.preferences.SellerProfilePreferences.removePosDevice(context, dev.id)
        }
        assertTrue(com.example.data.preferences.SellerProfilePreferences.getPosDevices(context).isEmpty())
    }

    @Test
    fun `16-digit account number with TYPE_ACCOUNT stays in account list and primaryNumberLabelAndValue formats standalone entries`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

        val account16Digits = com.example.data.preferences.SellerBankAccount(
            id = "acc-16",
            bankName = "بانک سپه",
            accountOwner = "فروشگاه",
            accountNumber = "1234-5678-9012-3456",
            entryType = com.example.data.preferences.SellerBankAccount.TYPE_ACCOUNT
        )
        val standaloneShaba = com.example.data.preferences.SellerBankAccount(
            id = "shaba-only",
            bankName = "بانک سامان",
            accountOwner = "فروشگاه",
            shabaNumber = "IR120560082101000123456789",
            entryType = com.example.data.preferences.SellerBankAccount.TYPE_SHABA
        )
        val standaloneCard = com.example.data.preferences.SellerBankAccount(
            id = "card-only",
            bankName = "بانک ملی",
            accountOwner = "فروشگاه",
            cardNumber = "6037-9971-0000-1111",
            entryType = com.example.data.preferences.SellerBankAccount.TYPE_CARD
        )

        com.example.data.preferences.SellerProfilePreferences.saveBankAccounts(
            context,
            listOf(account16Digits, standaloneShaba, standaloneCard)
        )

        val reloaded = com.example.data.preferences.SellerProfilePreferences.getBankAccounts(context)
        assertEquals(3, reloaded.size)

        val loadedAcc16 = reloaded.first { it.id == "acc-16" }
        assertEquals("1234-5678-9012-3456", loadedAcc16.effectiveAccountNumber)
        assertEquals("", loadedAcc16.effectiveCardNumber)
        assertEquals("", loadedAcc16.effectiveShabaNumber)
        assertEquals("شماره حساب" to "1234-5678-9012-3456", loadedAcc16.primaryNumberLabelAndValue)

        val loadedShaba = reloaded.first { it.id == "shaba-only" }
        assertEquals("", loadedShaba.effectiveAccountNumber)
        assertEquals("IR120560082101000123456789", loadedShaba.effectiveShabaNumber)
        assertEquals("شبا" to "IR120560082101000123456789", loadedShaba.primaryNumberLabelAndValue)

        val loadedCard = reloaded.first { it.id == "card-only" }
        assertEquals("", loadedCard.effectiveAccountNumber)
        assertEquals("6037-9971-0000-1111", loadedCard.effectiveCardNumber)
        assertEquals("شماره کارت" to "6037-9971-0000-1111", loadedCard.primaryNumberLabelAndValue)
    }

    @Test
    fun `computeAdaptiveFontSizeSp keeps base size under 95 percent fill and shrinks cleanly down to min floor`() {
        val boxWidthPx = 200f // 95% = 190f

        // ۱) متن کوتاه و زیر ۹۵٪ (مثلاً ۱۸۸ پیکسل در سایز ۱۴) -> بدون تغییر روی ۱۴ می‌ماند
        val under95 = com.example.ui.components.computeAdaptiveFontSizeSp(
            availableWidthPx = boxWidthPx,
            baseSp = 14f,
            minSp = 9.5f,
            fillThresholdFraction = 0.95f
        ) { sp -> 188f * (sp / 14f) }
        assertEquals(14f, under95, 0.01f)

        // ۲) دقیقاً لب ۹۵٪ (۱۹۰ پیکسل در سایز ۱۴) -> هنوز روی ۱۴ می‌ماند
        val exact95 = com.example.ui.components.computeAdaptiveFontSizeSp(
            availableWidthPx = boxWidthPx,
            baseSp = 14f,
            minSp = 9.5f,
            fillThresholdFraction = 0.95f
        ) { sp -> 190f * (sp / 14f) }
        assertEquals(14f, exact95, 0.01f)

        // ۳) عبور از ۹۵٪ (مثلاً ۲۳۰ پیکسل در سایز ۱۴) -> کوچک می‌شود تا در ۱۹۰ پیکسل جا بگیرد
        val over95 = com.example.ui.components.computeAdaptiveFontSizeSp(
            availableWidthPx = boxWidthPx,
            baseSp = 14f,
            minSp = 9.5f,
            fillThresholdFraction = 0.95f
        ) { sp -> 230f * (sp / 14f) }
        assertTrue(over95 < 14f && over95 >= 9.5f)
        assertTrue(230f * (over95 / 14f) <= 190f)

        // ۴) متن خیلی طولانی -> از کف ۹.۵ کوچکتر نمی‌شود
        val veryLong = com.example.ui.components.computeAdaptiveFontSizeSp(
            availableWidthPx = boxWidthPx,
            baseSp = 14f,
            minSp = 9.5f,
            fillThresholdFraction = 0.95f
        ) { sp -> 500f * (sp / 14f) }
        assertEquals(9.5f, veryLong, 0.01f)
    }

    @Test
    fun `buildCustomerFinancialDossier preserves actual debt and paidAmount on unsettled legacy partial-return invoices`() {
        val customer = CustomerEntity(id = 88L, name = "نیما حسینی", phone = "09128889900")
        val remainingItem = InvoiceGoldItem(
            id = "rem-1",
            title = "دستبند ۵ گرمی",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 5.0,
            netWeight = 5.0,
            pricePerGram = 8_000_000L,
            finalPrice = 45_000_000L
        )
        val returnedItem = InvoiceGoldItem(
            id = "ret-1",
            title = "انگشتر ۲ گرمی",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 2.0,
            netWeight = 2.0,
            pricePerGram = 8_000_000L,
            finalPrice = 18_000_000L
        )
        // فاکتور قدیمی بدون فاکتور جایگزین، با مرجوعی جزئی، اما هنوز تسویه‌نشده (۲۵M پرداخت‌شده از ۴۵M باقیمانده -> ۲۰M بدهی واقعی)
        val legacyPartialUnsettled = SalesInvoiceEntity(
            id = 801L,
            invoiceNumber = "INV-801",
            dateShamsi = "1404/04/05",
            timestamp = 8000L,
            customerName = "نیما حسینی",
            customerPhone = "09128889900",
            itemTitle = "دستبند و انگشتر",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 5.0,
            netGoldWeight = 5.0,
            pricePerGram = 8_000_000L,
            finalPrice = 45_000_000L,
            paidAmount = 25_000_000L,
            remainingAmount = 20_000_000L,
            isSettled = false,
            isVoided = false,
            invoiceType = "SELL",
            paymentMethod = "INSTALLMENT",
            itemsJson = InvoiceGoldItem.listToJson(listOf(remainingItem)),
            returnedItemsJson = InvoiceGoldItem.listToJson(listOf(returnedItem))
        )

        val dossier = CustomerCreditCalculator.buildCustomerFinancialDossier(
            customer = customer,
            allCredits = emptyList(),
            allInvoices = listOf(legacyPartialUnsettled),
            marketItems = emptyList()
        )

        assertEquals(45_000_000L, dossier.totalActiveSalesAmount)
        assertEquals(25_000_000L, dossier.totalReceivedCashOnSales)
        assertEquals(20_000_000L, dossier.totalCustomerDebtRemaining)
    }
}
