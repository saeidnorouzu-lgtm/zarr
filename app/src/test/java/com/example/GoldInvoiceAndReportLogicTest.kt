package com.example

import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.SalesDetailedReportSummary
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.calculateGoldBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.round

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoldInvoiceAndReportLogicTest {

    @Test
    fun `standard coin and 24k carat raw gold calculations are accurate`() {
        val standardCoin = InvoiceGoldItem(
            id = "c1",
            title = "سکه تمام امامی",
            barcode = "",
            goldType = GoldType.COIN,
            carat = 900,
            grossWeight = 0.0,
            netWeight = 0.0,
            pricePerGram = 45_000_000L,
            count = 3,
            finalPrice = 136_000_000L,
            description = "پلمپ بانکی"
        )
        assertTrue(standardCoin.isStandardCoinItem())
        assertEquals(135_000_000L, standardCoin.computeRawGoldValue())

        val parsianCoin = InvoiceGoldItem(
            id = "p1",
            title = "سکه پارسیان ۱ گرمی",
            barcode = "BAR-PARS-1",
            goldType = GoldType.COIN,
            carat = 750,
            grossWeight = 1.0,
            netWeight = 1.0,
            pricePerGram = 4_500_000L,
            count = 1,
            finalPrice = 4_800_000L
        )
        assertFalse(parsianCoin.isStandardCoinItem())
        assertEquals(4_500_000L, parsianCoin.computeRawGoldValue())

        val gold24k = InvoiceGoldItem(
            id = "g24",
            title = "شمش طلای ۲۴ عیار",
            barcode = "",
            goldType = GoldType.GOLD_24K,
            carat = 999,
            grossWeight = 10.0,
            netWeight = 10.0,
            pricePerGram = 4_500_000L,
            count = 1,
            finalPrice = 61_000_000L,
            description = "شمش سوئیسی بدون بارکد"
        )
        assertFalse(gold24k.isStandardCoinItem())
        assertEquals(59_940_000L, gold24k.computeRawGoldValue())

        val roundTrip = InvoiceGoldItem.listFromJson(InvoiceGoldItem.listToJson(listOf(standardCoin, gold24k)))
        assertEquals(2, roundTrip.size)
        assertEquals("پلمپ بانکی", roundTrip[0].description)
        assertEquals(3, roundTrip[0].count)
        assertEquals(999, roundTrip[1].carat)
        assertEquals("شمش سوئیسی بدون بارکد", roundTrip[1].description)
    }

    @Test
    fun `sales detailed report and gold balance track coins, 24k, and unbarcoded items accurately`() {
        val unbarcodedGold = InvoiceGoldItem(
            id = "u1",
            title = "النگو تمام تراش بدون بارکد",
            barcode = "",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 10.0,
            stoneDeduction = 0.0,
            netWeight = 10.0,
            pricePerGram = 4_500_000L,
            wagePercent = 7.0,
            wageAmount = 3_150_000L,
            profitPercent = 7.0,
            profitAmount = 3_370_500L,
            taxPercent = 9.0,
            taxAmount = 586_845L,
            finalPrice = 52_107_345L,
            description = "سفارشی دست‌ساز ویترین"
        )
        val unbarcodedCoin = InvoiceGoldItem(
            id = "u2",
            title = "ربع سکه بهار آزادی",
            barcode = "",
            goldType = GoldType.COIN,
            carat = 900,
            grossWeight = 0.0,
            netWeight = 0.0,
            pricePerGram = 16_000_000L,
            wageAmount = 0L,
            profitAmount = 400_000L,
            taxAmount = 0L,
            finalPrice = 32_400_000L,
            count = 2,
            description = "۲ عدد ربع سکه بانکی"
        )
        val barcoded24k = InvoiceGoldItem(
            id = "b24",
            title = "شمش ۲۴ عیار انباری",
            barcode = "INV-24K-100",
            goldType = GoldType.GOLD_24K,
            carat = 999,
            grossWeight = 5.0,
            netWeight = 5.0,
            pricePerGram = 4_500_000L,
            wageAmount = 500_000L,
            profitAmount = 1_000_000L,
            finalPrice = 31_470_000L
        )

        val multiItems = listOf(unbarcodedGold, unbarcodedCoin, barcoded24k)
        val sellInvoice = SalesInvoiceEntity(
            invoiceNumber = "1403-101",
            dateShamsi = "1403/09/10",
            customerName = "مریم احمدی",
            customerPhone = "09121112233",
            itemTitle = "النگو تمام تراش بدون بارکد و ۲ قلم دیگر",
            goldType = "GOLD_18K",
            carat = 999,
            grossWeight = 15.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 15.0,
            pricePerGram = 4_500_000L,
            wagePercent = 7.0,
            wageAmount = multiItems.sumOf { it.wageAmount },
            profitPercent = 7.0,
            profitAmount = multiItems.sumOf { it.profitAmount },
            taxPercent = 9.0,
            taxAmount = multiItems.sumOf { it.taxAmount },
            finalPrice = multiItems.sumOf { it.finalPrice },
            notes = "تحویل فوری در مغازه",
            itemsJson = InvoiceGoldItem.listToJson(multiItems),
            invoiceType = "SELL"
        )

        val legacyBuyCoin = SalesInvoiceEntity(
            invoiceNumber = "1403-BUY-1",
            dateShamsi = "1403/09/10",
            customerName = "حسین کریمی",
            customerPhone = "09120001111",
            itemTitle = "سکه امامی خریداری شده",
            goldType = "COIN",
            carat = 900,
            grossWeight = 2.0,
            netGoldWeight = 0.0,
            pricePerGram = 44_000_000L,
            finalPrice = 87_500_000L,
            invoiceType = "BUY"
        )

        val reportSummary = SalesDetailedReportSummary.calculate(
            invoices = listOf(sellInvoice, legacyBuyCoin),
            includeWageInProfit = true
        )

        // Buy invoice is excluded from sell report
        assertEquals(1, reportSummary.totalCount)
        // "النگو تمام تراش" is GOLD_18K even though its title has "تمام", so coins must be ONLY the 2 quarter coins
        assertEquals(2, reportSummary.totalCoinsCount)
        assertEquals(10.0, reportSummary.gold18kWeight, 0.001)
        assertEquals(5.0, reportSummary.otherGoldWeight, 0.001)
        assertTrue(reportSummary.otherGoldTitle.contains("999"))
        assertEquals(15.0, reportSummary.totalNetWeightAll, 0.001)

        // Unbarcoded items in SalesDetailedReportSummary
        assertEquals(2, reportSummary.unbarcodedItemsCount)
        assertEquals(10.0, reportSummary.unbarcodedNetWeightTotal, 0.001)
        assertEquals(2, reportSummary.unbarcodedCoinsCountTotal)
        assertEquals("النگو تمام تراش بدون بارکد", reportSummary.unbarcodedItems[0].title)
        assertTrue(reportSummary.unbarcodedItems[0].description.contains("سفارشی دست‌ساز ویترین"))
        assertTrue(reportSummary.unbarcodedItems[0].description.contains("تحویل فوری در مغازه"))
        assertEquals("ربع سکه بهار آزادی", reportSummary.unbarcodedItems[1].title)

        // GoldBalanceCalculation checks
        val balance = calculateGoldBalance(
            invoices = listOf(sellInvoice, legacyBuyCoin),
            includeWageInProfit = true
        )
        assertEquals(1, balance.activeInvoicesCount)
        assertEquals(15.0, balance.grossWeightTotal, 0.001)
        assertEquals(15.0, balance.netGoldWeightTotal, 0.001)
        assertEquals(2, balance.coinsCountTotal)
        val expectedRawGold =
            unbarcodedGold.computeRawGoldValue() +
                unbarcodedCoin.computeRawGoldValue() +
                barcoded24k.computeRawGoldValue()
        assertEquals(expectedRawGold, balance.rawGoldValueTotal)
        // Weighted average price per gram only considers weight-based items (~4.998M because of 24k), never inflated by coin unit price!
        val expectedAvgGramPrice = com.example.data.util.MoneyMath.averagePricePerGram(
            unbarcodedGold.computeRawGoldValue() + barcoded24k.computeRawGoldValue(),
            15.0
        )
        assertEquals(expectedAvgGramPrice, balance.weightedAvgPricePerGram)
        assertEquals(2, balance.unbarcodedItemsCount)
        assertEquals(10.0, balance.unbarcodedNetWeightTotal, 0.001)
        assertEquals(2, balance.unbarcodedCoinsCountTotal)

        // Verify weight/coin summary helper
        val summaryStr = InvoiceGoldItem.formatWeightOrCoinSummary(
            itemsJson = sellInvoice.itemsJson,
            goldType = sellInvoice.goldType,
            itemTitle = sellInvoice.itemTitle,
            grossWeight = sellInvoice.grossWeight,
            netWeight = sellInvoice.netGoldWeight
        )
        assertTrue(summaryStr.contains("گرم"))
        assertTrue(summaryStr.contains("سکه"))
    }

    @Test
    fun `invoice pdf summary correctly handles sell vat with zero first item, coins, 24k carat, and buy deductions`() {
        val multiSellItems = listOf(
            InvoiceGoldItem(
                id = "s1",
                title = "ربع سکه بانکی",
                barcode = "",
                goldType = GoldType.COIN,
                carat = 900,
                grossWeight = 0.0,
                netWeight = 0.0,
                pricePerGram = 16_000_000L,
                taxPercent = 0.0,
                taxAmount = 0L,
                profitAmount = 500_000L,
                finalPrice = 16_500_000L,
                count = 1,
                description = "بانکی ۱۴۰۳"
            ),
            InvoiceGoldItem(
                id = "s2",
                title = "گردنبند ۲۴ عیار",
                barcode = "",
                goldType = GoldType.GOLD_24K,
                carat = 999,
                grossWeight = 4.0,
                netWeight = 4.0,
                pricePerGram = 4_500_000L,
                wagePercent = 8.0,
                wageAmount = 1_918_080L,
                profitPercent = 7.0,
                profitAmount = 1_812_586L,
                taxPercent = 9.0,
                taxAmount = 335_760L,
                finalPrice = 28_042_426L,
                description = "ثبت آزاد سفارشی"
            )
        )
        // Intentionally simulate legacy saved taxPercent = 0.0 on invoice while item[1] has taxAmount > 0
        val multiSellInvoice = SalesInvoiceEntity(
            invoiceNumber = "1403-201",
            dateShamsi = "1403/09/12",
            customerName = "سارا کاظمی",
            customerPhone = "09123334455",
            itemTitle = "ربع سکه بانکی و ۱ قلم دیگر",
            goldType = "COIN",
            carat = 999,
            grossWeight = 4.0,
            netGoldWeight = 4.0,
            pricePerGram = 4_500_000L,
            wagePercent = 8.0,
            wageAmount = 1_918_080L,
            profitPercent = 7.0,
            profitAmount = 2_312_586L,
            taxPercent = 0.0,
            taxAmount = 335_760L,
            finalPrice = multiSellItems.sumOf { it.finalPrice },
            itemsJson = InvoiceGoldItem.listToJson(multiSellItems),
            invoiceType = "SELL"
        )

        val sellSummary = PdfExportHelper.buildInvoicePdfFinancialSummary(multiSellInvoice)
        val expectedRawGold = multiSellItems[0].computeRawGoldValue() + multiSellItems[1].computeRawGoldValue()
        assertEquals(expectedRawGold, sellSummary.rawGoldTotal)
        assertTrue(sellSummary.shouldShowTax)
        assertTrue(sellSummary.rows.any { it.first.contains("مالیات ارزش افزوده") && it.first.contains("9%") })

        val buyInvoice = SalesInvoiceEntity(
            invoiceNumber = "1403-BUY-9",
            dateShamsi = "1403/09/12",
            customerName = "رضا حسینی",
            customerPhone = "09127778899",
            itemTitle = "طلای آبشده خرید از مشتری",
            goldType = "GOLD_MELTED",
            carat = 750,
            grossWeight = 12.0,
            netGoldWeight = 12.0,
            pricePerGram = 4_500_000L,
            finalPrice = 53_000_000L,
            invoiceType = "BUY"
        )
        val buySummary = PdfExportHelper.buildInvoicePdfFinancialSummary(buyInvoice)
        assertEquals(54_000_000L, buySummary.rawGoldTotal)
        assertEquals(1_000_000L, buySummary.buyDeductionTotal)
        assertFalse(buySummary.shouldShowTax)
        assertTrue(buySummary.rows.any { it.first == "ارزش خام طلا / سکه" })
        assertTrue(buySummary.rows.any { it.first == "کسر کارمزد / افت خرید" })
        assertFalse(buySummary.rows.any { it.first.contains("اجرت ساخت") || it.first.contains("سود فروشگاه") })
    }

    @Test
    fun `pdf installment notes include prepayment bankAccountInfo alongside schedule`() {
        val installments = listOf(
            com.example.data.model.InvoiceInstallment(installmentNumber = 1, amount = 20_000_000L, dueDateShamsi = "1403/10/10"),
            com.example.data.model.InvoiceInstallment(installmentNumber = 2, amount = 20_000_000L, dueDateShamsi = "1403/11/10")
        )
        val invoice = SalesInvoiceEntity(
            invoiceNumber = "1403-INST-1",
            dateShamsi = "1403/09/15",
            customerName = "نگار رحیمی",
            customerPhone = "09128889900",
            itemTitle = "سرویس طلا",
            goldType = "GOLD_18K",
            grossWeight = 10.0,
            netGoldWeight = 10.0,
            pricePerGram = 4_500_000L,
            paymentMethod = "INSTALLMENT",
            installmentsJson = com.example.data.model.InvoiceInstallment.listToJson(installments),
            bankAccountInfo = "پیش‌پرداخت کارتخوان: سامان (۵,۰۰۰,۰۰۰ ت)",
            notes = "تحویل با فاکتور مهر شده",
            finalPrice = 45_000_000L
        )

        val notesText = PdfExportHelper.buildInvoicePdfNotesText(invoice)
        assertTrue(notesText.contains("برنامه اقساط"))
        assertTrue(notesText.contains("پیش‌پرداخت کارتخوان: سامان"))
        assertTrue(notesText.contains("تحویل با فاکتور مهر شده"))
    }

    @Test
    fun `pdf pagination keeps short invoices on 1 page, anchors signature for 12 items, and splits 20+ items cleanly`() {
        // Case 1: 8 rows -> 1 page, natural signature placement
        val eightRows = List(8) { 21f }
        val plan8 = PdfExportHelper.planInvoicePdfPagination(
            rowHeights = eightRows,
            actualItemCount = 8,
            page1StartY = 144f,
            contPageStartY = 72f,
            maxTableBottomY = 662f,
            summaryAndNotesHeight = 120f,
            signatureBlockHeight = 56f,
            summaryContTopY = 54f,
            maxContentBottomY = 668f
        )
        assertEquals(1, plan8.totalPages)
        assertFalse(plan8.summaryOnSeparatePage)
        assertFalse(plan8.anchorSignatureToBottom)

        // Case 2: 12 items (> 10, still fits on 1 page) -> 1 page with signature anchored near footer
        val twelveRows = List(12) { 21f }
        val plan12 = PdfExportHelper.planInvoicePdfPagination(
            rowHeights = twelveRows,
            actualItemCount = 12,
            page1StartY = 144f,
            contPageStartY = 72f,
            maxTableBottomY = 662f,
            summaryAndNotesHeight = 120f,
            signatureBlockHeight = 56f,
            summaryContTopY = 54f,
            maxContentBottomY = 668f
        )
        assertEquals(1, plan12.totalPages)
        assertFalse(plan12.summaryOnSeparatePage)
        assertTrue(plan12.anchorSignatureToBottom)

        // Case 3: 20 items -> table fits page 1, summary + notes + signature move to page 2 without overlap
        val twentyRows = List(20) { 21f }
        val plan20 = PdfExportHelper.planInvoicePdfPagination(
            rowHeights = twentyRows,
            actualItemCount = 20,
            page1StartY = 144f,
            contPageStartY = 72f,
            maxTableBottomY = 662f,
            summaryAndNotesHeight = 120f,
            signatureBlockHeight = 56f,
            summaryContTopY = 54f,
            maxContentBottomY = 668f
        )
        assertEquals(2, plan20.totalPages)
        assertEquals(1, plan20.itemPageRanges.size)
        assertTrue(plan20.summaryOnSeparatePage)
        assertTrue(plan20.anchorSignatureToBottom)

        // Case 4: 55 items -> splits items across multiple pages + contiguous non-overlapping coverage
        val fiftyFiveRows = List(55) { 21f }
        val plan55 = PdfExportHelper.planInvoicePdfPagination(
            rowHeights = fiftyFiveRows,
            actualItemCount = 55,
            page1StartY = 144f,
            contPageStartY = 72f,
            maxTableBottomY = 662f,
            summaryAndNotesHeight = 120f,
            signatureBlockHeight = 56f,
            summaryContTopY = 54f,
            maxContentBottomY = 668f
        )
        assertTrue(plan55.itemPageRanges.size >= 2)
        assertTrue(plan55.totalPages >= 3)
        val coveredIndices = plan55.itemPageRanges.flatMap { it.toList() }
        assertEquals((0 until 55).toList(), coveredIndices)
    }

    @Test
    fun `melted gold assayNumber persists across InvoiceGoldItem JSON round-trip and renders sales pdf`() {
        val meltedItem = InvoiceGoldItem(
            id = "m1",
            title = "طلای آبشده آزمایشگاهی",
            barcode = "AB-101-1",
            goldType = GoldType.GOLD_MELTED,
            carat = 742,
            grossWeight = 25.4,
            netWeight = 25.4,
            pricePerGram = 4_500_000L,
            profitPercent = 1.5,
            profitAmount = 1_700_000L,
            finalPrice = 114_800_000L,
            assayNumber = "1403-8842 / پارس"
        )
        val roundTrip = InvoiceGoldItem.listFromJson(InvoiceGoldItem.listToJson(listOf(meltedItem)))
        assertEquals(1, roundTrip.size)
        assertEquals("1403-8842 / پارس", roundTrip[0].assayNumber)

        val titlePaint = android.graphics.Paint().apply { textSize = 8.5f }
        val titleLines = PdfExportHelper.buildSalesInvoiceItemTitleLines(
            rawTitle = meltedItem.title,
            isStdCoin = meltedItem.isStandardCoinItem(),
            carat = meltedItem.carat,
            description = meltedItem.description,
            returnedSuffix = "",
            assayNumber = meltedItem.assayNumber,
            paint = titlePaint,
            maxWidth = 200f
        )
        assertTrue(titleLines.size >= 2)
        assertTrue(titleLines.first().contains("طلای آبشده آزمایشگاهی"))
        assertTrue(titleLines.last().contains("شماره انگ: ۱۴۰۳-۸۸۴۲ / پارس"))
    }

    @Test
    fun `deactivated model and child parts are excluded from available barcode lookup while preserving uniqueness`() = kotlinx.coroutines.runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.db.AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.inventoryDao()
            val rootId = dao.insertItem(
                com.example.data.db.GoldItemEntity(
                    barcode = "MODEL-100-P1",
                    title = "گردنبند مدل تست",
                    goldType = "GOLD_18K",
                    weight = 5.0,
                    netWeight = 5.0,
                    isActive = true
                )
            )
            val childId = dao.insertItem(
                com.example.data.db.GoldItemEntity(
                    parentId = rootId,
                    barcode = "MODEL-100-P2",
                    title = "گردنبند مدل تست",
                    goldType = "GOLD_18K",
                    weight = 6.2,
                    netWeight = 6.2,
                    isActive = true
                )
            )

            org.junit.Assert.assertNotNull(dao.findAvailableItemByBarcode("MODEL-100-P1", "MODEL-100-P1"))
            org.junit.Assert.assertNotNull(dao.findAvailableItemByBarcode("MODEL-100-P2", "MODEL-100-P2"))

            val familyBatches = dao.getAllInventoryList().filter { (if (it.parentId > 0L) it.parentId else it.id) == rootId }
            assertEquals(2, familyBatches.size)
            familyBatches.forEach { batch ->
                dao.updateItem(batch.copy(isActive = false))
            }

            org.junit.Assert.assertNull(dao.findAvailableItemByBarcode("MODEL-100-P1", "MODEL-100-P1"))
            org.junit.Assert.assertNull(dao.findAvailableItemByBarcode("MODEL-100-P2", "MODEL-100-P2"))

            val storedRoot = dao.getItemByBarcode("MODEL-100-P1")
            val storedChild = dao.getItemByBarcode("MODEL-100-P2")
            org.junit.Assert.assertNotNull(storedRoot)
            org.junit.Assert.assertNotNull(storedChild)
            assertFalse(storedRoot!!.isActive)
            assertFalse(storedChild!!.isActive)
            assertEquals(childId, storedChild.id)

            familyBatches.forEach { batch ->
                dao.updateItem(batch.copy(isActive = true))
            }
            org.junit.Assert.assertNotNull(dao.findAvailableItemByBarcode("MODEL-100-P1", "MODEL-100-P1"))
            org.junit.Assert.assertNotNull(dao.findAvailableItemByBarcode("MODEL-100-P2", "MODEL-100-P2"))
        } finally {
            db.close()
        }
    }
}


