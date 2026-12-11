package com.example

import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceInstallment
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.InvoicePaymentLogic
import com.example.data.util.InvoiceValidationAction
import com.example.data.util.InvoiceValidationResult
import com.example.ui.components.PersianFormatters
import com.example.ui.screens.BuyPaymentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InvoicePaymentLogicTest {

    @Test
    fun `installment invoice with zero prepayment records zero paidAmount and full remainingAmount`() {
        val settlement = InvoicePaymentLogic.resolveInvoicePaymentSettlement(
            isBuyMode = false,
            hasCreditApplied = false,
            paymentMethod = "INSTALLMENT",
            finalPrice = 10_000_000L,
            passedPaidAmount = 0L,
            passedRemainingAmount = 10_000_000L,
            passedIsSettled = false,
            effectiveAppliedCredit = 0L
        )

        assertEquals(0L, settlement.paidAmount)
        assertEquals(10_000_000L, settlement.remainingAmount)
        assertFalse(settlement.isSettled)
    }

    @Test
    fun `combined cash mode blocks deficit zero and excess payments`() {
        val zeroRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 10_000_000L,
            netCustomerPayable = 10_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 2,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertTrue(zeroRes is InvoiceValidationResult.Invalid)

        val deficitRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 10_000_000L,
            netCustomerPayable = 10_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 2,
            totalCashModePaid = 6_000_000L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertTrue(deficitRes is InvoiceValidationResult.Invalid)

        val exactRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 10_000_000L,
            netCustomerPayable = 10_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 2,
            totalCashModePaid = 10_000_000L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertEquals(InvoiceValidationResult.Valid, exactRes)
    }

    @Test
    fun `buy mode allows pure cash without seller bank account and validates bank transfer source sums`() {
        val pureCashRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = true,
            isCreditFullClosure = false,
            finalPrice = 15_000_000L,
            netCustomerPayable = 15_000_000L,
            buyPaymentMethod = "CASH",
            buyPaymentSources = listOf(BuyPaymentSource()),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 1,
            totalCashModePaid = 15_000_000L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertEquals(InvoiceValidationResult.Valid, pureCashRes)

        val mismatchedSourcesRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = true,
            isCreditFullClosure = false,
            finalPrice = 15_000_000L,
            netCustomerPayable = 15_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = listOf(BuyPaymentSource(amount = "10000000", destinationType = "CARD")),
            sellerCardNumber = "6037991122334455",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 1,
            totalCashModePaid = 15_000_000L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertTrue(mismatchedSourcesRes is InvoiceValidationResult.Invalid)

        val validBankRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = true,
            isCreditFullClosure = false,
            finalPrice = 15_000_000L,
            netCustomerPayable = 15_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = listOf(BuyPaymentSource(amount = "15000000", destinationType = "CARD")),
            sellerCardNumber = "6037991122334455",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 1,
            totalCashModePaid = 15_000_000L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertEquals(InvoiceValidationResult.Valid, validBankRes)
    }

    @Test
    fun `installment tab blocks 100 percent prepayment with switch-to-cash reminder and blocks unbalanced installments`() {
        val fullPrepayRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 12_000_000L,
            netCustomerPayable = 12_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "INSTALLMENT",
            cashCheckedCount = 1,
            totalCashModePaid = 12_000_000L,
            totalInstallmentPrepayment = 12_000_000L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertTrue(fullPrepayRes is InvoiceValidationResult.Invalid)
        assertEquals(
            InvoiceValidationAction.SWITCH_TO_CASH_TAB,
            (fullPrepayRes as InvoiceValidationResult.Invalid).action
        )

        val unbalancedInstallmentsRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 12_000_000L,
            netCustomerPayable = 12_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "INSTALLMENT",
            cashCheckedCount = 1,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 2_000_000L,
            installmentCount = 2,
            installmentsList = listOf(
                InvoiceInstallment(id = "1", installmentNumber = 1, amount = 4_000_000L),
                InvoiceInstallment(id = "2", installmentNumber = 2, amount = 4_000_000L)
            )
        )
        assertTrue(unbalancedInstallmentsRes is InvoiceValidationResult.Invalid)

        val balancedInstallmentsRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 12_000_000L,
            netCustomerPayable = 12_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "INSTALLMENT",
            cashCheckedCount = 1,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 2_000_000L,
            installmentCount = 2,
            installmentsList = listOf(
                InvoiceInstallment(id = "1", installmentNumber = 1, amount = 5_000_000L),
                InvoiceInstallment(id = "2", installmentNumber = 2, amount = 5_000_000L)
            )
        )
        assertEquals(InvoiceValidationResult.Valid, balancedInstallmentsRes)
    }

    @Test
    fun `single installment due timestamp for today uses today instead of 30 days later`() {
        val todayShamsi = PersianFormatters.getShamsiDateDaysFromNow(0)
        val tsToday = InvoicePaymentLogic.computeSingleInstallmentDueTimestamp(todayShamsi)
        val expectedToday = PersianFormatters.getTimestampDaysFromNow(0)

        assertEquals(expectedToday, tsToday)
    }

    @Test
    fun `customer dossier separates sell and buy invoice counts and totals`() {
        val customer = CustomerEntity(id = 1L, name = "سارا احمدی", phone = "09121112233")
        val sellInv = SalesInvoiceEntity(
            id = 1L,
            invoiceNumber = "INV-1",
            dateShamsi = "1405/08/01",
            timestamp = 1000L,
            customerName = "سارا احمدی",
            customerPhone = "09121112233",
            itemTitle = "انگشتر",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 2.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 2.0,
            pricePerGram = 5_000_000L,
            mesghalPrice = 21_659_000L,
            wagePercent = 5.0,
            wageAmount = 500_000L,
            profitPercent = 7.0,
            profitAmount = 735_000L,
            taxPercent = 0.0,
            taxAmount = 0L,
            accessoriesPrice = 0L,
            discountAmount = 0L,
            finalPrice = 11_235_000L,
            paidAmount = 11_235_000L,
            remainingAmount = 0L,
            isSettled = true,
            invoiceType = "SELL"
        )
        val buyInv = sellInv.copy(
            id = 2L,
            invoiceNumber = "BUY-1",
            itemTitle = "طلای متفرقه",
            finalPrice = 8_000_000L,
            paidAmount = 8_000_000L,
            invoiceType = "BUY"
        )

        val dossier = CustomerCreditCalculator.buildCustomerFinancialDossier(
            customer = customer,
            allCredits = emptyList(),
            allInvoices = listOf(sellInv, buyInv),
            marketItems = emptyList()
        )

        assertEquals(1, dossier.activeSellInvoicesCount)
        assertEquals(11_235_000L, dossier.totalActiveSalesAmount)
        assertEquals(1, dossier.storeBuyInvoicesCount)
        assertEquals(8_000_000L, dossier.totalStoreBuyPaid)
    }

    @Test
    fun `excess installment prepayment and excess single cash mode payment are rejected properly`() {
        val excessPrepayRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 10_000_000L,
            netCustomerPayable = 10_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "INSTALLMENT",
            cashCheckedCount = 1,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 12_000_000L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertTrue(excessPrepayRes is InvoiceValidationResult.Invalid)
        assertEquals(
            InvoiceValidationAction.NONE,
            (excessPrepayRes as InvoiceValidationResult.Invalid).action
        )

        val excessSingleCashRes = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 10_000_000L,
            netCustomerPayable = 10_000_000L,
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 1,
            totalCashModePaid = 50_000_000L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 3,
            installmentsList = emptyList()
        )
        assertTrue(excessSingleCashRes is InvoiceValidationResult.Invalid)
    }

    @Test
    fun `resolveBuyPaymentMethod distinguishes cash combined and bank transfer accurately`() {
        val allCash = InvoicePaymentLogic.resolveBuyPaymentMethod(
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = listOf(BuyPaymentSource(destinationType = "CASH", amount = "10000000"))
        )
        assertEquals("CASH", allCash)

        val mixed = InvoicePaymentLogic.resolveBuyPaymentMethod(
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = listOf(
                BuyPaymentSource(destinationType = "CASH", amount = "4000000"),
                BuyPaymentSource(destinationType = "CARD", amount = "6000000")
            )
        )
        assertEquals("COMBINED", mixed)

        val allBank = InvoicePaymentLogic.resolveBuyPaymentMethod(
            buyPaymentMethod = "BANK_TRANSFER",
            buyPaymentSources = listOf(BuyPaymentSource(destinationType = "SHABA", amount = "10000000"))
        )
        assertEquals("BANK_TRANSFER", allBank)
    }

    @Test
    fun `resolveAppliedCreditToInvoice caps applied credit at invoice finalPrice even when gold surplus is refunded`() {
        val applied = InvoicePaymentLogic.resolveAppliedCreditToInvoice(
            hasCreditApplied = true,
            isMultiCreditFlow = true,
            goldAppliedToInvoice = 10_000_000L,
            actualTomanDeducted = 0L,
            revaluedCreditAmount = 15_000_000L,
            finalPrice = 10_000_000L
        )
        assertEquals(10_000_000L, applied)
    }

    @Test
    fun `zero finalPrice invoices are blocked in buy cash and installment modes`() {
        val zeroCash = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 0L,
            netCustomerPayable = 0L,
            buyPaymentMethod = "CASH",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 1,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 1,
            installmentsList = emptyList()
        )
        assertTrue(zeroCash is InvoiceValidationResult.Invalid)

        val zeroInstallment = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 0L,
            netCustomerPayable = 0L,
            buyPaymentMethod = "CASH",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "INSTALLMENT",
            cashCheckedCount = 1,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 2,
            installmentsList = emptyList()
        )
        assertTrue(zeroInstallment is InvoiceValidationResult.Invalid)

        val zeroBuy = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = true,
            isCreditFullClosure = false,
            finalPrice = 0L,
            netCustomerPayable = 0L,
            buyPaymentMethod = "CASH",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "CASH",
            cashCheckedCount = 1,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 0L,
            installmentCount = 1,
            installmentsList = emptyList()
        )
        assertTrue(zeroBuy is InvoiceValidationResult.Invalid)
    }

    private fun buildSampleInstallmentInvoice(
        id: Long = 10L,
        finalPrice: Long = 10_000_000L,
        paidAmount: Long = 2_000_000L,
        remainingAmount: Long = 8_000_000L,
        isSettled: Boolean = false,
        installments: List<InvoiceInstallment> = listOf(
            InvoiceInstallment(id = "i1", installmentNumber = 1, amount = 4_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
            InvoiceInstallment(id = "i2", installmentNumber = 2, amount = 4_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
        )
    ): SalesInvoiceEntity {
        return SalesInvoiceEntity(
            id = id,
            invoiceNumber = "INV-10",
            dateShamsi = "1405/08/01",
            timestamp = 50L,
            customerName = "رضایی",
            customerPhone = "09120001122",
            itemTitle = "النگو",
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
    fun `resolveInvoicePaymentSettlement computes remaining deterministically and ignores tampered passedRemainingAmount`() {
        val settlement = InvoicePaymentLogic.resolveInvoicePaymentSettlement(
            isBuyMode = false,
            hasCreditApplied = false,
            paymentMethod = "INSTALLMENT",
            finalPrice = 10_000_000L,
            passedPaidAmount = 3_000_000L,
            passedRemainingAmount = 999_999L, // forged/stale value must be ignored
            passedIsSettled = true, // forged flag must be overridden
            effectiveAppliedCredit = 0L
        )

        assertEquals(3_000_000L, settlement.paidAmount)
        assertEquals(7_000_000L, settlement.remainingAmount)
        assertFalse(settlement.isSettled)
    }

    @Test
    fun `resolveInvoicePaymentSettlement rejects negatives and excess payments`() {
        val invalidCases = listOf(
            Triple(-1L, 0L, 0L),
            Triple(10_000_000L, -500L, 0L),
            Triple(10_000_000L, 10_500_000L, 0L),
            Triple(10_000_000L, 0L, -100L)
        )
        invalidCases.forEach { (finalP, paidP, passedRem) ->
            var threw = false
            try {
                InvoicePaymentLogic.resolveInvoicePaymentSettlement(
                    isBuyMode = false,
                    hasCreditApplied = false,
                    paymentMethod = "INSTALLMENT",
                    finalPrice = finalP,
                    passedPaidAmount = paidP,
                    passedRemainingAmount = passedRem,
                    passedIsSettled = false,
                    effectiveAppliedCredit = 0L
                )
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected IllegalArgumentException for ($finalP, $paidP, $passedRem)", threw)
        }
    }

    @Test
    fun `applySingleInstallmentPayment settles installments in order and blocks excess installment`() {
        val inv = buildSampleInstallmentInvoice()

        val firstOut = InvoicePaymentLogic.applySingleInstallmentPayment(
            invoice = inv,
            installmentId = "i1",
            paymentMethod = "POS",
            bankAccountInfo = "ملی",
            todayShamsi = "1405/09/01",
            nowTs = 1000L
        )
        assertTrue(firstOut is com.example.data.util.InvoiceMutationOutcome.Success)
        val afterFirst = (firstOut as com.example.data.util.InvoiceMutationOutcome.Success).updatedInvoice
        assertEquals(6_000_000L, afterFirst.paidAmount)
        assertEquals(4_000_000L, afterFirst.remainingAmount)
        assertFalse(afterFirst.isSettled)
        assertEquals("1405/10/01", afterFirst.dueDateShamsi)

        // Pay final installment -> full settlement
        val secondOut = InvoicePaymentLogic.applySingleInstallmentPayment(
            invoice = afterFirst,
            installmentId = "i2",
            paymentMethod = "CASH",
            bankAccountInfo = "",
            todayShamsi = "1405/10/01",
            nowTs = 2000L
        )
        assertTrue(secondOut is com.example.data.util.InvoiceMutationOutcome.Success)
        val afterSecond = (secondOut as com.example.data.util.InvoiceMutationOutcome.Success).updatedInvoice
        assertEquals(10_000_000L, afterSecond.paidAmount)
        assertEquals(0L, afterSecond.remainingAmount)
        assertTrue(afterSecond.isSettled)

        // Excess installment amount > remainingAmount is rejected
        val inflatedInstInv = buildSampleInstallmentInvoice(
            finalPrice = 10_000_000L,
            paidAmount = 7_000_000L,
            remainingAmount = 3_000_000L,
            installments = listOf(
                InvoiceInstallment(id = "big", installmentNumber = 1, amount = 5_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L)
            )
        )
        val rejected = InvoicePaymentLogic.applySingleInstallmentPayment(
            invoice = inflatedInstInv,
            installmentId = "big",
            paymentMethod = "CASH",
            bankAccountInfo = "",
            todayShamsi = "1405/09/01",
            nowTs = 3000L
        )
        assertTrue(rejected is com.example.data.util.InvoiceMutationOutcome.Rejected)
    }

    @Test
    fun `applyAddedPayment rejects zero negative and excess payments and reconciles unpaid installments`() {
        val inv = buildSampleInstallmentInvoice()

        listOf(0L, -1_000L, 9_000_000L).forEach { badAmt ->
            val res = InvoicePaymentLogic.applyAddedPayment(
                invoice = inv,
                addedAmount = badAmt,
                paymentMethod = "CASH",
                bankAccountInfo = "",
                todayShamsi = "1405/08/15",
                nowTs = 500L
            )
            assertTrue(
                "Expected rejection for addedAmount=$badAmt",
                res is com.example.data.util.InvoiceMutationOutcome.Rejected
            )
        }

        // Valid partial payment of 5,000,000 out of 8,000,000 remaining
        val ok = InvoicePaymentLogic.applyAddedPayment(
            invoice = inv,
            addedAmount = 5_000_000L,
            paymentMethod = "DEPOSIT",
            bankAccountInfo = "سامان",
            todayShamsi = "1405/08/15",
            nowTs = 600L
        )
        assertTrue(ok is com.example.data.util.InvoiceMutationOutcome.Success)
        val updated = (ok as com.example.data.util.InvoiceMutationOutcome.Success).updatedInvoice
        assertEquals(7_000_000L, updated.paidAmount)
        assertEquals(3_000_000L, updated.remainingAmount)
        assertFalse(updated.isSettled)

        val updatedInstallments = InvoiceInstallment.listFromJson(updated.installmentsJson)
        val unpaidSum = updatedInstallments.filter { !it.isPaid }.sumOf { it.amount }
        assertEquals(3_000_000L, unpaidSum)
    }

    @Test
    fun `applyFullSettlement marks invoice settled and settles remaining unpaid installments`() {
        val inv = buildSampleInstallmentInvoice()
        val outcome = InvoicePaymentLogic.applyFullSettlement(
            invoice = inv,
            paymentMethod = "CASH",
            bankAccountInfo = "",
            settlementDetailNote = "",
            todayShamsi = "1405/08/20",
            nowTs = 900L
        )
        assertTrue(outcome is com.example.data.util.InvoiceMutationOutcome.Success)
        val settled = (outcome as com.example.data.util.InvoiceMutationOutcome.Success).updatedInvoice
        assertTrue(settled.isSettled)
        assertEquals(10_000_000L, settled.paidAmount)
        assertEquals(0L, settled.remainingAmount)
        val insts = InvoiceInstallment.listFromJson(settled.installmentsJson)
        assertTrue(insts.all { it.isPaid })
    }

    @Test
    fun `applyUpdatedInstallmentsSchedule validates sum equality with remainingAmount`() {
        val inv = buildSampleInstallmentInvoice()
        val mismatched = InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
            invoice = inv,
            updatedInstallments = listOf(
                InvoiceInstallment(id = "i1", installmentNumber = 1, amount = 3_000_000L, dueDateShamsi = "1405/09/10", dueTimestamp = 150L),
                InvoiceInstallment(id = "i2", installmentNumber = 2, amount = 3_000_000L, dueDateShamsi = "1405/10/10", dueTimestamp = 250L)
            )
        )
        assertTrue(mismatched is com.example.data.util.InvoiceMutationOutcome.Rejected)

        val negativeInst = InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
            invoice = inv,
            updatedInstallments = listOf(
                InvoiceInstallment(id = "i1", installmentNumber = 1, amount = -1_000_000L, dueDateShamsi = "1405/09/10", dueTimestamp = 150L),
                InvoiceInstallment(id = "i2", installmentNumber = 2, amount = 9_000_000L, dueDateShamsi = "1405/10/10", dueTimestamp = 250L)
            )
        )
        assertTrue(negativeInst is com.example.data.util.InvoiceMutationOutcome.Rejected)

        val balanced = InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
            invoice = inv,
            updatedInstallments = listOf(
                InvoiceInstallment(id = "i1", installmentNumber = 1, amount = 5_000_000L, dueDateShamsi = "1405/09/12", dueTimestamp = 160L),
                InvoiceInstallment(id = "i2", installmentNumber = 2, amount = 3_000_000L, dueDateShamsi = "1405/10/12", dueTimestamp = 260L)
            )
        )
        assertTrue(balanced is com.example.data.util.InvoiceMutationOutcome.Success)
        assertEquals("1405/09/12", (balanced as com.example.data.util.InvoiceMutationOutcome.Success).updatedInvoice.dueDateShamsi)
    }

    @Test
    fun `resolvePartialReturnReplacementSettlement aligns replacement balance and installments`() {
        val origInstJson = InvoiceInstallment.listToJson(
            listOf(
                InvoiceInstallment(id = "a", installmentNumber = 1, amount = 4_000_000L, dueDateShamsi = "1405/09/01", dueTimestamp = 100L),
                InvoiceInstallment(id = "b", installmentNumber = 2, amount = 4_000_000L, dueDateShamsi = "1405/10/01", dueTimestamp = 200L)
            )
        )
        val (settlement, repInstJson, nextDue) = InvoicePaymentLogic.resolvePartialReturnReplacementSettlement(
            repFinalPrice = 6_000_000L,
            isFullySettledOriginal = false,
            netPaidRemaining = 2_000_000L,
            originalInstallmentsJson = origInstJson
        )
        assertEquals(2_000_000L, settlement.paidAmount)
        assertEquals(4_000_000L, settlement.remainingAmount)
        assertFalse(settlement.isSettled)
        assertEquals("1405/09/01", nextDue)

        val repInst = InvoiceInstallment.listFromJson(repInstJson)
        assertEquals(4_000_000L, repInst.filter { !it.isPaid }.sumOf { it.amount })
    }

    @Test
    fun `applyUpdatedInstallmentsSchedule enforces non-empty unpaid protection, unique IDs, and immutability of paid installments`() {
        val paidInstallment = InvoiceInstallment(
            id = "p1",
            installmentNumber = 1,
            amount = 4_000_000L,
            dueDateShamsi = "1405/09/01",
            dueTimestamp = 100L,
            isPaid = true,
            paidDateShamsi = "1405/09/01",
            paidTimestamp = 100L,
            paymentMethod = "POS"
        )
        val unpaidInstallment = InvoiceInstallment(
            id = "u2",
            installmentNumber = 2,
            amount = 4_000_000L,
            dueDateShamsi = "1405/10/01",
            dueTimestamp = 200L
        )
        val debtInv = buildSampleInstallmentInvoice(
            finalPrice = 10_000_000L,
            paidAmount = 6_000_000L,
            remainingAmount = 4_000_000L,
            isSettled = false,
            installments = listOf(paidInstallment, unpaidInstallment)
        )

        // Deleting all installments on unsettled debt invoice must be rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(debtInv, emptyList())
                is com.example.data.util.InvoiceMutationOutcome.Rejected
        )

        // Duplicate installment IDs must be rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                debtInv,
                listOf(
                    paidInstallment,
                    unpaidInstallment.copy(amount = 2_000_000L),
                    unpaidInstallment.copy(amount = 2_000_000L) // duplicate id "u2"
                )
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )

        // Blank ID must be rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                debtInv,
                listOf(paidInstallment, unpaidInstallment.copy(id = "  "))
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )

        // Removing or mutating an already-paid installment must be rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                debtInv,
                listOf(unpaidInstallment)
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                debtInv,
                listOf(paidInstallment.copy(amount = 3_000_000L), unpaidInstallment)
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )

        // Forging isPaid = true on an unpaid installment via schedule editor must be rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                debtInv,
                listOf(paidInstallment, unpaidInstallment.copy(isPaid = true))
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )

        // Adding unpaid installments to a settled invoice must be rejected
        val settledInv = buildSampleInstallmentInvoice(
            finalPrice = 10_000_000L,
            paidAmount = 10_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            installments = listOf(paidInstallment)
        )
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                settledInv,
                listOf(paidInstallment, unpaidInstallment)
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )
    }

    @Test
    fun `reconcileUnpaidInstallmentsToRemaining blocks empty list, all-paid list for positive remaining, and unauthorized auto-paid`() {
        var threwEmpty = false
        try {
            InvoicePaymentLogic.reconcileUnpaidInstallmentsToRemaining(emptyList(), targetRemaining = 5_000_000L)
        } catch (_: IllegalArgumentException) {
            threwEmpty = true
        }
        assertTrue(threwEmpty)

        val allPaid = listOf(InvoiceInstallment(id = "p1", installmentNumber = 1, amount = 5_000_000L, isPaid = true))
        var threwAllPaid = false
        try {
            InvoicePaymentLogic.reconcileUnpaidInstallmentsToRemaining(allPaid, targetRemaining = 5_000_000L)
        } catch (_: IllegalArgumentException) {
            threwAllPaid = true
        }
        assertTrue(threwAllPaid)

        val unpaidList = listOf(
            InvoiceInstallment(id = "a", installmentNumber = 1, amount = 4_000_000L, isPaid = false),
            InvoiceInstallment(id = "b", installmentNumber = 2, amount = 4_000_000L, isPaid = false)
        )
        var threwAutoZero = false
        try {
            InvoicePaymentLogic.reconcileUnpaidInstallmentsToRemaining(
                installments = unpaidList,
                targetRemaining = 0L,
                allowAutoMarkPaid = false
            )
        } catch (_: IllegalArgumentException) {
            threwAutoZero = true
        }
        assertTrue(threwAutoZero)

        var threwAutoShrink = false
        try {
            InvoicePaymentLogic.reconcileUnpaidInstallmentsToRemaining(
                installments = unpaidList,
                targetRemaining = 2_000_000L,
                allowAutoMarkPaid = false
            )
        } catch (_: IllegalArgumentException) {
            threwAutoShrink = true
        }
        assertTrue(threwAutoShrink)

        val allowedZero = InvoicePaymentLogic.reconcileUnpaidInstallmentsToRemaining(
            installments = unpaidList,
            targetRemaining = 0L,
            allowAutoMarkPaid = true
        )
        assertTrue(allowedZero.all { it.isPaid })
    }

    @Test
    fun `strict JSON parsers reject corrupt installment gold item and refund payloads while protecting voided deletion`() {
        var threwInst = false
        try {
            InvoiceInstallment.listFromJsonStrict("{broken-json")
        } catch (_: IllegalArgumentException) {
            threwInst = true
        }
        assertTrue(threwInst)

        var threwBlankInstId = false
        try {
            InvoiceInstallment.listFromJsonStrict("""[{"id":"","amount":1000}]""")
        } catch (_: IllegalArgumentException) {
            threwBlankInstId = true
        }
        assertTrue(threwBlankInstId)

        var threwGoldItem = false
        try {
            com.example.data.model.InvoiceGoldItem.listFromJsonStrict("""[{"netWeight":"NaN","finalPrice":1000}]""")
        } catch (_: IllegalArgumentException) {
            threwGoldItem = true
        }
        assertTrue(threwGoldItem)

        var threwRefund = false
        try {
            com.example.data.model.RefundReceipt.fromJsonStrict("""{"refundMethod":"CASH","refundAmount":-500}""")
        } catch (_: IllegalArgumentException) {
            threwRefund = true
        }
        assertTrue(threwRefund)

        val corruptVoidInv = buildSampleInstallmentInvoice().copy(
            isVoided = true,
            isSettled = true,
            remainingAmount = 0L,
            refundReceiptJson = "{corrupt-receipt"
        )
        val deleteBlockReason = InvoicePaymentLogic.getVoidedInvoiceDeleteBlockReason(corruptVoidInv, emptyList())
        assertTrue(deleteBlockReason != null && deleteBlockReason.isNotBlank())
    }

    @Test
    fun `unified installment validation blocks empty or all-paid installments on unsettled INSTALLMENT invoices while preserving non-installment debt invoices`() {
        // 1. validateInvoiceSubmission blocks single-installment unsettled INSTALLMENT when list is empty or unbalanced
        val singleEmpty = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 10_000_000L,
            netCustomerPayable = 10_000_000L,
            buyPaymentMethod = "CASH",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "INSTALLMENT",
            cashCheckedCount = 0,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 2_000_000L,
            installmentCount = 1,
            installmentsList = emptyList()
        )
        assertTrue(singleEmpty is InvoiceValidationResult.Invalid)

        val singleAllPaid = InvoicePaymentLogic.validateInvoiceSubmission(
            isBuyMode = false,
            isCreditFullClosure = false,
            finalPrice = 10_000_000L,
            netCustomerPayable = 10_000_000L,
            buyPaymentMethod = "CASH",
            buyPaymentSources = emptyList(),
            sellerCardNumber = "",
            sellerAccountNumber = "",
            sellerShabaNumber = "",
            paymentMainTab = "INSTALLMENT",
            cashCheckedCount = 0,
            totalCashModePaid = 0L,
            totalInstallmentPrepayment = 2_000_000L,
            installmentCount = 1,
            installmentsList = listOf(
                InvoiceInstallment(id = "p1", installmentNumber = 1, amount = 8_000_000L, isPaid = true)
            )
        )
        assertTrue(singleAllPaid is InvoiceValidationResult.Invalid)

        // 2. applyAddedPayment and applyFullSettlement reject unsettled INSTALLMENT invoice with blank/empty/all-paid installments
        val brokenInstallmentInvs = listOf(
            buildSampleInstallmentInvoice().copy(installmentsJson = ""),
            buildSampleInstallmentInvoice().copy(installmentsJson = "[]"),
            buildSampleInstallmentInvoice().copy(
                installmentsJson = InvoiceInstallment.listToJson(
                    listOf(InvoiceInstallment(id = "paid1", installmentNumber = 1, amount = 8_000_000L, isPaid = true))
                )
            )
        )
        brokenInstallmentInvs.forEach { brokenInv ->
            assertTrue(
                InvoicePaymentLogic.applyAddedPayment(
                    invoice = brokenInv,
                    addedAmount = 2_000_000L,
                    paymentMethod = "CASH",
                    bankAccountInfo = "",
                    todayShamsi = "1405/09/01",
                    nowTs = 1000L
                ) is com.example.data.util.InvoiceMutationOutcome.Rejected
            )
            assertTrue(
                InvoicePaymentLogic.applyFullSettlement(
                    invoice = brokenInv,
                    paymentMethod = "CASH",
                    bankAccountInfo = "",
                    settlementDetailNote = "",
                    todayShamsi = "1405/09/01",
                    nowTs = 1000L
                ) is com.example.data.util.InvoiceMutationOutcome.Rejected
            )
            var threwReplacement = false
            try {
                InvoicePaymentLogic.resolvePartialReturnReplacementSettlement(
                    repFinalPrice = 6_000_000L,
                    isFullySettledOriginal = false,
                    netPaidRemaining = 2_000_000L,
                    originalInstallmentsJson = brokenInv.installmentsJson,
                    originalPaymentMethod = "INSTALLMENT"
                )
            } catch (_: IllegalArgumentException) {
                threwReplacement = true
            }
            assertTrue("Expected replacement rejection for installmentsJson=${brokenInv.installmentsJson}", threwReplacement)
        }

        // 3. Non-installment debt invoice (COMBINED / STORE_CREDIT) without installmentsJson MUST still work seamlessly
        val combinedDebtInv = buildSampleInstallmentInvoice().copy(
            paymentMethod = "COMBINED",
            installmentsJson = ""
        )
        InvoicePaymentLogic.validateInvoiceInstallmentsConsistency(
            paymentMethod = combinedDebtInv.paymentMethod,
            remainingAmount = combinedDebtInv.remainingAmount,
            isSettled = combinedDebtInv.isSettled,
            isVoided = combinedDebtInv.isVoided,
            installmentsJson = combinedDebtInv.installmentsJson
        )
        val combinedAddOutcome = InvoicePaymentLogic.applyAddedPayment(
            invoice = combinedDebtInv,
            addedAmount = 3_000_000L,
            paymentMethod = "POS",
            bankAccountInfo = "",
            todayShamsi = "1405/09/01",
            nowTs = 1000L
        )
        assertTrue(combinedAddOutcome is com.example.data.util.InvoiceMutationOutcome.Success)
        val combinedFullOutcome = InvoicePaymentLogic.applyFullSettlement(
            invoice = combinedDebtInv,
            paymentMethod = "CASH",
            bankAccountInfo = "",
            settlementDetailNote = "",
            todayShamsi = "1405/09/01",
            nowTs = 1000L
        )
        assertTrue(combinedFullOutcome is com.example.data.util.InvoiceMutationOutcome.Success)
        val (repSettle, repJson, _) = InvoicePaymentLogic.resolvePartialReturnReplacementSettlement(
            repFinalPrice = 6_000_000L,
            isFullySettledOriginal = false,
            netPaidRemaining = 2_000_000L,
            originalInstallmentsJson = "",
            originalPaymentMethod = "STORE_CREDIT"
        )
        assertEquals(4_000_000L, repSettle.remainingAmount)
        assertEquals("", repJson)
    }

    @Test
    fun `applyUpdatedInstallmentsSchedule locks all fields of paid installments and rejects duplicate or non-positive installment numbers`() {
        val paidInst = InvoiceInstallment(
            id = "p1",
            installmentNumber = 1,
            amount = 4_000_000L,
            dueDateShamsi = "1405/09/01",
            dueTimestamp = 100L,
            isPaid = true,
            paidDateShamsi = "1405/09/01",
            paidTimestamp = 100L,
            paymentMethod = "POS",
            notes = "رسید ۱"
        )
        val unpaidInst = InvoiceInstallment(
            id = "u2",
            installmentNumber = 2,
            amount = 4_000_000L,
            dueDateShamsi = "1405/10/01",
            dueTimestamp = 200L
        )
        val inv = buildSampleInstallmentInvoice(
            finalPrice = 10_000_000L,
            paidAmount = 6_000_000L,
            remainingAmount = 4_000_000L,
            isSettled = false,
            installments = listOf(paidInst, unpaidInst)
        )

        // Mutating dueDateShamsi on paid installment -> Rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                inv,
                listOf(paidInst.copy(dueDateShamsi = "1405/09/15"), unpaidInst)
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )
        // Mutating dueTimestamp on paid installment -> Rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                inv,
                listOf(paidInst.copy(dueTimestamp = 999L), unpaidInst)
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )
        // Mutating notes on paid installment -> Rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                inv,
                listOf(paidInst.copy(notes = "دستکاری"), unpaidInst)
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )
        // Mutating installmentNumber on paid installment -> Rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                inv,
                listOf(paidInst.copy(installmentNumber = 5), unpaidInst)
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )
        // Duplicate installmentNumber with distinct IDs -> Rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                inv,
                listOf(
                    paidInst,
                    unpaidInst.copy(id = "u2a", installmentNumber = 2, amount = 2_000_000L),
                    unpaidInst.copy(id = "u2b", installmentNumber = 2, amount = 2_000_000L)
                )
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )
        // Non-positive installmentNumber -> Rejected
        assertTrue(
            InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
                inv,
                listOf(paidInst, unpaidInst.copy(installmentNumber = 0))
            ) is com.example.data.util.InvoiceMutationOutcome.Rejected
        )
        // Valid edit on UNPAID installment due date/notes while paid installment stays untouched -> Success
        val validEdit = InvoicePaymentLogic.applyUpdatedInstallmentsSchedule(
            inv,
            listOf(paidInst, unpaidInst.copy(dueDateShamsi = "1405/10/20", dueTimestamp = 300L, notes = "تمدید شد"))
        )
        assertTrue(validEdit is com.example.data.util.InvoiceMutationOutcome.Success)
    }
}
