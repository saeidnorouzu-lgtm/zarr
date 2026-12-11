package com.example

import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.data.util.MoneyMath
import com.example.ui.screens.BankCalculatorEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.math.RoundingMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MoneyMathTest {

    @Test
    fun `unified commercial HALF_UP rounding policy and scale constants are deterministic`() {
        assertEquals(RoundingMode.HALF_UP, MoneyMath.ROUNDING_MODE)
        assertEquals(0, MoneyMath.TOMAN_SCALE)
        assertEquals(3, MoneyMath.WEIGHT_GRAM_SCALE)
        assertEquals(4, MoneyMath.WEIGHT_750_SCALE)
        assertEquals(4, MoneyMath.PERCENT_SCALE)
        assertEquals(750, MoneyMath.CARAT_STANDARD)

        assertEquals(1L, MoneyMath.toToman(BigDecimal("0.5")))
        assertEquals(3L, MoneyMath.toToman(BigDecimal("2.5")))
        assertEquals(1L, MoneyMath.toToman(BigDecimal("1.499999")))
        assertEquals(2L, MoneyMath.toToman(BigDecimal("1.500000")))
        assertEquals(10_000_001L, MoneyMath.toToman(BigDecimal("10000000.5")))
    }

    @Test
    fun `decimal weight and multi-billion toman parsing eliminate IEEE 754 floating point drift`() {
        // Classic 0.1 + 0.2 floating-point trap must equal exact 0.300
        assertEquals(0.3, MoneyMath.addWeights(0.1, 0.2), 0.0)
        assertEquals(0.7, MoneyMath.subtractWeights(1.0, 0.3), 0.0)
        assertEquals(1.0, MoneyMath.sumWeights(listOf(0.1, 0.2, 0.3, 0.4)), 0.0)

        // Milligram roundtrip preserves 3-decimal precision
        assertEquals(4_125L, MoneyMath.toMilligrams(4.125))
        assertEquals(4.125, MoneyMath.fromMilligrams(4_125L), 0.0)

        // Persian digits and multi-billion Toman string parse directly via BigDecimal to exact Long
        assertEquals(12_345_678_901L, MoneyMath.parseToman("۱۲,۳۴۵,۶۷۸,۹۰۱"))
        assertEquals(999_999_999_999L, MoneyMath.parseToman("999,999,999,999"))
        assertEquals(BigDecimal("12.345"), MoneyMath.parseDecimal("۱۲.۳۴۵"))
    }

    @Test
    fun `jsonToToman supports Long, legacy Double, String and rejects NaN or Infinity in strict mode`() {
        val json = JSONObject().apply {
            put("longVal", 45_000_000L)
            put("legacyDouble", 45_000_000.6)
            put("strVal", "۱۲,۵۰۰,۰۰۰")
            put("badStr", "NaN")
        }

        assertEquals(45_000_000L, MoneyMath.jsonToToman(json, "longVal", strict = true))
        assertEquals(45_000_001L, MoneyMath.jsonToToman(json, "legacyDouble", strict = true))
        assertEquals(12_500_000L, MoneyMath.jsonToToman(json, "strVal", strict = true))
        assertEquals(0L, MoneyMath.jsonToToman(json, "badStr", defaultValue = 0L, strict = false))

        var threwOnStrictBadStr = false
        try {
            MoneyMath.jsonToToman(json, "badStr", strict = true)
        } catch (_: IllegalArgumentException) {
            threwOnStrictBadStr = true
        }
        assertTrue(threwOnStrictBadStr)
    }

    @Test
    fun `validateFiniteNonNegativeToman rejects NaN Infinity and negative inputs instead of silently coercing`() {
        listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -100.0).forEach { bad ->
            var threw = false
            try {
                MoneyMath.validateFiniteNonNegativeToman(bad, "مبلغ")
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected IllegalArgumentException for $bad", threw)
        }
        assertEquals(1_250_001L, MoneyMath.validateFiniteNonNegativeToman(1_250_000.5, "مبلغ"))
    }

    @Test
    fun `splitInstallmentsExact preserves exact total sum with remainder on last installment`() {
        val split3 = MoneyMath.splitInstallmentsExact(10_000_000L, 3)
        assertEquals(listOf(3_333_333L, 3_333_333L, 3_333_334L), split3)
        assertEquals(10_000_000L, split3.sum())

        val split7 = MoneyMath.splitInstallmentsExact(100_000_005L, 7)
        assertEquals(7, split7.size)
        assertEquals(100_000_005L, split7.sum())
    }

    @Test
    fun `calculateGoldPricing preserves exact Iranian gold market formulas across all categories`() {
        // 1. 18k Jewelry: 10g @ 5,000,000, wage 8%, profit 7%, tax 9%
        val gold18 = MoneyMath.calculateGoldPricing(
            goldType = GoldType.GOLD_18K,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("5000000"),
            effectiveWeight = BigDecimal("10"),
            coinCount = 1,
            carat = 750,
            wagePercent = BigDecimal("8"),
            wageFixed = BigDecimal.ZERO,
            profitPercent = BigDecimal("7"),
            taxPercent = BigDecimal("9"),
            accessoriesPrice = 500_000L,
            discountAmount = 100_000L
        )
        // raw = 50,000,000; wage = 4,000,000; profit = 7% of 54,000,000 = 3,780,000
        // tax = 9% of (4,000,000 + 3,780,000 = 7,780,000) = 700,200
        // baseSell = 58,480,200; + 500,000 - 100,000 = 58,880,200
        assertEquals(50_000_000L, gold18.rawGoldValue)
        assertEquals(4_000_000L, gold18.wageAmount)
        assertEquals(3_780_000L, gold18.profitAmount)
        assertEquals(700_200L, gold18.taxAmount)
        assertEquals(58_880_200L, gold18.finalSellPrice)
        // buy = 50,000,000 * (1 - 1.3333/100) + 500,000 = 49,333,350 + 500,000 = 49,833,350
        assertEquals(49_833_350L, gold18.finalBuyPrice)

        // 2. Melted gold (no wage, no tax, buy = raw - profit%)
        val melted = MoneyMath.calculateGoldPricing(
            goldType = GoldType.GOLD_MELTED,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("18981000"),
            effectiveWeight = BigDecimal("13"),
            coinCount = 1,
            carat = 750,
            wagePercent = BigDecimal("10"),
            wageFixed = BigDecimal.ZERO,
            profitPercent = BigDecimal("1"),
            taxPercent = BigDecimal("9"),
            accessoriesPrice = 0L,
            discountAmount = 0L
        )
        assertEquals(246_753_000L, melted.rawGoldValue)
        assertEquals(0L, melted.wageAmount)
        assertEquals(2_467_530L, melted.profitAmount)
        assertEquals(0L, melted.taxAmount)
        assertEquals(249_220_530L, melted.finalSellPrice)
        assertEquals(244_285_470L, melted.finalBuyPrice)

        // 3. Bank Coin (Emami x 2 @ 68,500,000, profit 2%, tax 9%)
        val coin = MoneyMath.calculateGoldPricing(
            goldType = GoldType.COIN,
            coinType = CoinType.EMAMI,
            isBuyMode = false,
            pricePerGramOrCoin = BigDecimal("68500000"),
            effectiveWeight = BigDecimal("8.133"),
            coinCount = 2,
            carat = 900,
            wagePercent = BigDecimal.ZERO,
            wageFixed = BigDecimal.ZERO,
            profitPercent = BigDecimal("2"),
            taxPercent = BigDecimal("9"),
            accessoriesPrice = 0L,
            discountAmount = 0L
        )
        // raw = 137,000,000; profit = 2,740,000; tax = 9% of 2,740,000 = 246,600
        assertEquals(137_000_000L, coin.rawGoldValue)
        assertEquals(2_740_000L, coin.profitAmount)
        assertEquals(246_600L, coin.taxAmount)
        assertEquals(139_986_600L, coin.finalSellPrice)
        assertEquals(134_260_000L, coin.finalBuyPrice)
    }

    @Test
    fun `bank calculator engine computes exact BigDecimal loan and deposit results`() {
        val zeroRateLoan = BankCalculatorEngine.calculateLoan(
            amount = 120_000_000L,
            annualRate = 0.0,
            termMonths = 12
        )
        assertEquals(10_000_000L, zeroRateLoan.monthlyPayment)
        assertEquals(120_000_000L, zeroRateLoan.totalPayment)
        assertEquals(0L, zeroRateLoan.totalInterest)

        val standardLoan = BankCalculatorEngine.calculateLoan(
            amount = 100_000_000L,
            annualRate = 18.0,
            termMonths = 12
        )
        // Exact PMT for 100M @ 18% annual (1.5% monthly), 12 months = 9,167,999 Toman
        assertEquals(9_167_999L, standardLoan.monthlyPayment)
        assertEquals(9_167_999L * 12L, standardLoan.totalPayment)
        assertEquals((9_167_999L * 12L) - 100_000_000L, standardLoan.totalInterest)

        // Yearly = 73,000,000; daily = 200,000; 30-day monthly = 6,000,000
        assertEquals(73_000_000L, BankCalculatorEngine.calculateDepositYearlyInterest(365_000_000L, 20.0))
        assertEquals(200_000L, BankCalculatorEngine.calculateDepositDailyInterest(365_000_000L, 20.0))
        assertEquals(6_000_000L, BankCalculatorEngine.calculateDepositInterest(365_000_000L, 20.0, 30))

        val reverseRate = BankCalculatorEngine.calculateDepositRate(
            amount = 365_000_000L,
            monthlyInterestReceived = 6_000_000L,
            daysInMonth = 30
        )
        assertEquals(20.0, reverseRate, 0.0001)
    }

    @Test
    fun `strict MoneyMath weight, json, and pricing helpers reject NaN and Infinity instead of coercing to zero`() {
        listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach { bad ->
            fun assertThrowsBad(block: () -> Unit) {
                var threw = false
                try {
                    block()
                } catch (_: IllegalArgumentException) {
                    threw = true
                }
                assertTrue("Expected IllegalArgumentException for $bad", threw)
            }

            assertThrowsBad { MoneyMath.bdStrict(bad, "وزن") }
            assertThrowsBad { MoneyMath.toMilligrams(bad) }
            assertThrowsBad { MoneyMath.addWeights(1.0, bad) }
            assertThrowsBad { MoneyMath.subtractWeights(1.0, bad) }
            assertThrowsBad { MoneyMath.sumWeights(listOf(1.0, bad)) }
            assertThrowsBad { MoneyMath.weight750Equivalent(bad, 750) }
            assertThrowsBad { MoneyMath.percentOf(10_000_000L, bad) }
            assertThrowsBad { MoneyMath.rawGoldValueToman(5_000_000L, bad, 750) }
            assertThrowsBad { MoneyMath.multiplyQtyByUnitPrice(bad, 1_000_000L) }
            assertThrowsBad { MoneyMath.averagePricePerGram(10_000_000L, bad) }
            assertThrowsBad { MoneyMath.subtractPercent(100_000L, bad) }
        }

        val badWeightJson = JSONObject().put("w", "NaN")
        var threwJson = false
        try {
            MoneyMath.jsonToFiniteDouble(badWeightJson, "w", strict = true)
        } catch (_: IllegalArgumentException) {
            threwJson = true
        }
        assertTrue(threwJson)
        assertEquals(2.5, MoneyMath.jsonToFiniteDouble(badWeightJson, "w", defaultValue = 2.5, strict = false), 0.0)
    }

    @Test
    fun `jsonToToman and jsonToFiniteDouble distinguish required vs optional fields and reject empty strings in strict mode`() {
        fun assertThrowsIae(label: String, block: () -> Unit) {
            var threw = false
            try {
                block()
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected IllegalArgumentException for: $label", threw)
        }

        val missingJson = JSONObject()
        val nullJson = JSONObject().put("amount", JSONObject.NULL).put("weight", JSONObject.NULL)
        val emptyStrJson = JSONObject().put("amount", "   ").put("weight", "")

        // Required fields MUST throw on missing, null, and empty string
        assertThrowsIae("required missing toman") { MoneyMath.jsonToToman(missingJson, "amount", 0L, strict = true, required = true) }
        assertThrowsIae("required null toman") { MoneyMath.jsonToToman(nullJson, "amount", 0L, strict = true, required = true) }
        assertThrowsIae("required empty string toman") { MoneyMath.jsonToToman(emptyStrJson, "amount", 0L, strict = true, required = true) }
        assertThrowsIae("required missing double") { MoneyMath.jsonToFiniteDouble(missingJson, "weight", 0.0, strict = true, required = true) }
        assertThrowsIae("required null double") { MoneyMath.jsonToFiniteDouble(nullJson, "weight", 0.0, strict = true, required = true) }
        assertThrowsIae("required empty string double") { MoneyMath.jsonToFiniteDouble(emptyStrJson, "weight", 0.0, strict = true, required = true) }

        // Optional strict fields return defaultValue when key is absent or null, but reject explicit empty strings
        assertEquals(77L, MoneyMath.jsonToToman(missingJson, "amount", 77L, strict = true, required = false))
        assertEquals(77L, MoneyMath.jsonToToman(nullJson, "amount", 77L, strict = true, required = false))
        assertEquals(1.5, MoneyMath.jsonToFiniteDouble(missingJson, "weight", 1.5, strict = true, required = false), 0.0)
        assertEquals(1.5, MoneyMath.jsonToFiniteDouble(nullJson, "weight", 1.5, strict = true, required = false), 0.0)
        assertThrowsIae("optional strict empty string toman") { MoneyMath.jsonToToman(emptyStrJson, "amount", 0L, strict = true, required = false) }
        assertThrowsIae("optional strict empty string double") { MoneyMath.jsonToFiniteDouble(emptyStrJson, "weight", 0.0, strict = true, required = false) }

        // Financial model strict parsers must reject missing mandatory amounts
        assertThrowsIae("InvoiceInstallment missing amount") {
            com.example.data.model.InvoiceInstallment.listFromJsonStrict("""[{"id":"i1","installmentNumber":1}]""")
        }
        assertThrowsIae("InvoiceGoldItem missing finalPrice") {
            com.example.data.model.InvoiceGoldItem.listFromJsonStrict("""[{"title":"انگشتر","netWeight":2.5}]""")
        }
        assertThrowsIae("RefundReceipt missing refundAmount") {
            com.example.data.model.RefundReceipt.fromJsonStrict("""{"refundMethod":"CASH"}""")
        }
        assertThrowsIae("Backup invoice missing finalPrice") {
            val res = com.example.data.backup.DataBackupManager.parseBackupJson(
                """{"version":4,"invoices":[{"invoiceNumber":"INV-1","paidAmount":0,"remainingAmount":0,"isSettled":true}]}"""
            )
            if (res.isFailure) throw res.exceptionOrNull()!!
        }
    }
}
