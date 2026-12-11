package com.example

import com.example.data.db.GoldItemEntity
import com.example.data.util.GoldBarcodeUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoldSerialAndAuditLogicTest {

    @Test
    fun `isPackagedSerialCategory matches parsian coin, ingot, and bank coins only`() {
        assertTrue(GoldBarcodeUtil.isPackagedSerialCategory("سکه", "سکه پارسیان ۱ گرمی", "CP00101"))
        assertTrue(GoldBarcodeUtil.isPackagedSerialCategory("شمش", "شمش ۵ گرمی", "IG00201"))
        assertTrue(GoldBarcodeUtil.isPackagedSerialCategory("سکه", "سکه تمام امامی", "CN00301"))
        assertTrue(GoldBarcodeUtil.isPackagedSerialCategory("سکه بانکی", "ربع سکه", ""))

        assertFalse(GoldBarcodeUtil.isPackagedSerialCategory("طلا آبشده", "آبشده ۱۸ عیار", "AB00101"))
        assertFalse(GoldBarcodeUtil.isPackagedSerialCategory("انگشتر", "انگشتر تک نگین", "RG00101"))
        assertFalse(GoldBarcodeUtil.isPackagedSerialCategory("گردنبند", "گردنبند زنجیر", "NK00101"))
    }

    @Test
    fun `generateBatchSerialList follows base, base-1, base-2 pattern and skips sold serials`() {
        assertEquals(
            listOf("1", "1-1", "1-2", "1-3"),
            GoldBarcodeUtil.generateBatchSerialList(baseBarcode = "1", quantity = 4)
        )

        assertEquals(
            listOf("12", "12-1", "12-2"),
            GoldBarcodeUtil.generateBatchSerialList(baseBarcode = "۱۲", quantity = 3)
        )

        // When unit 1 ("1") and "1-2" are already sold, active list skips them cleanly
        val afterPartialSale = GoldBarcodeUtil.generateBatchSerialList(
            baseBarcode = "1",
            quantity = 3,
            soldSerials = listOf("1", "1-2"),
            existingStoredSerials = listOf("1", "1-1", "1-2", "1-3")
        )
        assertEquals(listOf("1-1", "1-3", "1-4"), afterPartialSale)
    }

    @Test
    fun `resolveActiveSerialBarcodes and serial matching behave accurately across packaged batch states`() {
        val batch = GoldItemEntity(
            id = 42L,
            barcode = "1",
            serialBarcodes = "1,1-1,1-2",
            soldSerialBarcodes = "",
            title = "سکه پارسیان ۱ گرمی",
            goldType = "سکه",
            carat = 750,
            weight = 3.0,
            netWeight = 3.0,
            quantity = 3,
            status = GoldItemEntity.STATUS_AVAILABLE,
            location = GoldItemEntity.LOCATION_SHOWCASE
        )

        assertEquals(listOf("1", "1-1", "1-2"), GoldBarcodeUtil.resolveActiveSerialBarcodes(batch))
        assertTrue(GoldBarcodeUtil.matchesAnyBatchBarcode(batch, "1-1"))
        assertTrue(GoldBarcodeUtil.matchesAnyBatchBarcode(batch, "۱-۲"))
        assertEquals("1-2", GoldBarcodeUtil.resolveMatchedActiveSerial(batch, "۱-۲"))
        assertFalse(GoldBarcodeUtil.isSpecificSerialSold(batch, "1-1"))

        val partiallySoldBatch = batch.copy(
            quantity = 2,
            serialBarcodes = "1,1-2",
            soldSerialBarcodes = "1-1"
        )
        assertEquals(listOf("1", "1-2"), GoldBarcodeUtil.resolveActiveSerialBarcodes(partiallySoldBatch))
        assertEquals(setOf("1", "1-1", "1-2"), GoldBarcodeUtil.resolveAllBatchBarcodes(partiallySoldBatch))
        assertTrue(GoldBarcodeUtil.matchesAnyBatchBarcode(partiallySoldBatch, "1-1"))
        assertNull(GoldBarcodeUtil.resolveMatchedActiveSerial(partiallySoldBatch, "1-1"))
        assertTrue(GoldBarcodeUtil.isSpecificSerialSold(partiallySoldBatch, "1-1"))
        assertFalse(GoldBarcodeUtil.isSpecificSerialSold(partiallySoldBatch, "1-2"))
    }

    @Test
    fun `non-packaged category keeps single batch barcode regardless of quantity`() {
        val ringBatch = GoldItemEntity(
            id = 7L,
            barcode = "RG00701",
            title = "انگشتر خطی",
            goldType = "انگشتر",
            carat = 750,
            weight = 12.0,
            netWeight = 12.0,
            quantity = 4,
            status = GoldItemEntity.STATUS_AVAILABLE,
            location = GoldItemEntity.LOCATION_SAFE
        )
        assertEquals(listOf("RG00701"), GoldBarcodeUtil.resolveActiveSerialBarcodes(ringBatch))
        assertFalse(GoldBarcodeUtil.matchesAnyBatchBarcode(ringBatch, "RG00701-1"))
    }

    @Test
    fun `generateBatchSerialList skips blocked barcodes reserved by other batches`() {
        val result = GoldBarcodeUtil.generateBatchSerialList(
            baseBarcode = "1",
            quantity = 3,
            blockedBarcodes = setOf("1-1", "۱-۳")
        )
        assertEquals(listOf("1", "1-2", "1-4"), result)
    }

    @Test
    fun `findBarcodeOrSerialConflict detects collisions on base, child serials, and sold serials`() {
        val existingBatch = GoldItemEntity(
            id = 10L,
            barcode = "1",
            serialBarcodes = "1,1-2",
            soldSerialBarcodes = "1-1",
            title = "سکه پارسیان ۱ گرمی",
            goldType = "سکه",
            carat = 750,
            weight = 2.0,
            netWeight = 2.0,
            quantity = 2,
            status = GoldItemEntity.STATUS_AVAILABLE,
            location = GoldItemEntity.LOCATION_SHOWCASE
        )

        // New batch with base "1" collides on "1"
        assertEquals(
            "1",
            GoldBarcodeUtil.findBarcodeOrSerialConflict(
                candidateBaseBarcode = "۱",
                quantity = 3,
                isPackaged = true,
                existingOtherItems = listOf(existingBatch)
            )
        )

        // New single item explicitly using sold serial "1-1" collides
        assertEquals(
            "1-1",
            GoldBarcodeUtil.findBarcodeOrSerialConflict(
                candidateBaseBarcode = "1-1",
                quantity = 1,
                isPackaged = true,
                existingOtherItems = listOf(existingBatch)
            )
        )

        // New packaged batch whose generated child "50-1" wouldn't collide, vs base "50" where "50-1" isn't in DB -> null
        assertNull(
            GoldBarcodeUtil.findBarcodeOrSerialConflict(
                candidateBaseBarcode = "50",
                quantity = 4,
                isPackaged = true,
                existingOtherItems = listOf(existingBatch)
            )
        )

        // Another batch holding "50-2" blocks a packaged batch of base "50" qty 4
        val otherBatch = existingBatch.copy(
            id = 11L,
            barcode = "50-2",
            serialBarcodes = "50-2",
            soldSerialBarcodes = "",
            quantity = 1
        )
        assertEquals(
            "50-2",
            GoldBarcodeUtil.findBarcodeOrSerialConflict(
                candidateBaseBarcode = "50",
                quantity = 4,
                isPackaged = true,
                existingOtherItems = listOf(existingBatch, otherBatch)
            )
        )
    }

    @Test
    fun `mergeOrAppendPackagedItem merges matching packaged weights and separates different weights`() {
        val parsian0200_1 = com.example.data.model.InvoiceGoldItem(
            id = "1_a",
            rowIndex = 0,
            title = "سکه پارسیان ۰.۲۰۰ گرمی",
            barcode = "1",
            goldType = com.example.data.model.GoldType.COIN,
            carat = 750,
            grossWeight = 0.200,
            netWeight = 0.200,
            pricePerGram = 23_000_000L,
            profitPercent = 7.0,
            taxPercent = 9.0,
            finalPrice = 5_000_000L,
            count = 1,
            serialBarcodes = listOf("1")
        )
        val parsian0200_2 = parsian0200_1.copy(
            id = "1-1_b",
            rowIndex = 1,
            barcode = "1-1",
            serialBarcodes = listOf("1-1")
        )
        val parsian0200_3 = parsian0200_1.copy(
            id = "1-2_c",
            rowIndex = 2,
            barcode = "1-2",
            serialBarcodes = listOf("1-2")
        )
        val parsian1000 = parsian0200_1.copy(
            id = "2_d",
            rowIndex = 3,
            title = "سکه پارسیان ۱ گرمی",
            barcode = "2",
            grossWeight = 1.0,
            netWeight = 1.0,
            finalPrice = 25_000_000L,
            serialBarcodes = listOf("2")
        )

        var cart = emptyList<com.example.data.model.InvoiceGoldItem>()
        cart = com.example.data.model.InvoiceGoldItem.mergeOrAppendPackagedItem(cart, parsian0200_1, isPackagedSerial = true, isBuyMode = false)
        cart = com.example.data.model.InvoiceGoldItem.mergeOrAppendPackagedItem(cart, parsian0200_2, isPackagedSerial = true, isBuyMode = false)
        cart = com.example.data.model.InvoiceGoldItem.mergeOrAppendPackagedItem(cart, parsian0200_3, isPackagedSerial = true, isBuyMode = false)
        cart = com.example.data.model.InvoiceGoldItem.mergeOrAppendPackagedItem(cart, parsian1000, isPackagedSerial = true, isBuyMode = false)

        assertEquals(2, cart.size)
        val merged0200 = cart[0]
        assertEquals(3, merged0200.count)
        assertEquals(0.600, merged0200.grossWeight, 0.0001)
        assertEquals(0.600, merged0200.netWeight, 0.0001)
        assertEquals(15_000_000L, merged0200.finalPrice)
        assertEquals(listOf("1", "1-1", "1-2"), merged0200.resolvedSerialList())

        val separate1000 = cart[1]
        assertEquals(1, separate1000.count)
        assertEquals(1.0, separate1000.netWeight, 0.0001)
        assertEquals(listOf("2"), separate1000.resolvedSerialList())

        // Verify JSON serialization preserves all serials
        val roundTripped = com.example.data.model.InvoiceGoldItem.listFromJson(
            com.example.data.model.InvoiceGoldItem.listToJson(cart)
        )
        assertEquals(listOf("1", "1-1", "1-2"), roundTripped[0].resolvedSerialList())
    }

    @Test
    fun `partial serial return splits exact serials and preserves remaining serials for customer`() {
        val mergedRow = com.example.data.model.InvoiceGoldItem(
            id = "1_abc",
            rowIndex = 0,
            title = "سکه پارسیان ۰.۲۰۰ گرمی",
            barcode = "1",
            goldType = com.example.data.model.GoldType.COIN,
            carat = 750,
            grossWeight = 0.600,
            netWeight = 0.600,
            pricePerGram = 23_000_000L,
            profitPercent = 7.0,
            taxPercent = 9.0,
            finalPrice = 15_000_000L,
            count = 3,
            serialBarcodes = listOf("1", "1-1", "1-2")
        )

        val partialReturn = com.example.data.model.InvoiceGoldItem.buildPartialSerialReturnItem(
            item = mergedRow,
            selectedSerials = listOf("1-1")
        )
        assertEquals(1, partialReturn.count)
        assertEquals("1-1", partialReturn.barcode)
        assertEquals(listOf("1-1"), partialReturn.resolvedSerialList())
        assertEquals(0.200, partialReturn.netWeight, 0.0001)
        assertEquals(5_000_000L, partialReturn.finalPrice)

        val remaining = com.example.data.model.InvoiceGoldItem.computeRemainingItemsAfterReturn(
            allInvoiceItems = listOf(mergedRow),
            returnedItems = listOf(partialReturn)
        )
        assertEquals(1, remaining.size)
        assertEquals(2, remaining[0].count)
        assertEquals(listOf("1", "1-2"), remaining[0].resolvedSerialList())
        assertEquals(0.400, remaining[0].netWeight, 0.0001)
        assertEquals(10_000_000L, remaining[0].finalPrice)
    }

    @Test
    fun `physically present inventory counts exclude sold and melted items and sum unit quantities`() {
        val presentRings = GoldItemEntity(
            id = 1L,
            barcode = "RG001",
            title = "انگشتر تک نگین",
            goldType = "انگشتر",
            carat = 750,
            weight = 10.0,
            netWeight = 10.0,
            quantity = 4,
            status = GoldItemEntity.STATUS_AVAILABLE
        )
        val presentParsianBatch = GoldItemEntity(
            id = 2L,
            barcode = "1",
            serialBarcodes = "1,1-1,1-2,1-3,1-4,1-5,1-6,1-7",
            soldSerialBarcodes = "",
            title = "سکه پارسیان ۱۰۰ سوتی",
            goldType = "سکه",
            carat = 750,
            weight = 0.8,
            netWeight = 0.8,
            quantity = 8,
            status = GoldItemEntity.STATUS_AVAILABLE
        )
        val returnedRing = GoldItemEntity(
            id = 3L,
            barcode = "RG001-RET1",
            title = "انگشتر مرجوعی",
            goldType = "انگشتر",
            carat = 750,
            weight = 3.2,
            netWeight = 3.2,
            quantity = 2,
            status = GoldItemEntity.STATUS_RETURNED
        )
        val soldBatch = GoldItemEntity(
            id = 4L,
            barcode = "10",
            serialBarcodes = "",
            soldSerialBarcodes = "10,10-1,10-2",
            title = "سکه پارسیان ۵۰۰ سوتی",
            goldType = "سکه",
            carat = 750,
            weight = 0.0,
            netWeight = 0.0,
            quantity = 0,
            status = GoldItemEntity.STATUS_SOLD
        )
        val meltedItem = GoldItemEntity(
            id = 5L,
            barcode = "RG009",
            title = "انگشتر ذوب‌شده",
            goldType = "انگشتر",
            carat = 750,
            weight = 4.0,
            netWeight = 4.0,
            quantity = 1,
            status = GoldItemEntity.STATUS_MELTED
        )
        val inMeltingCrucible = GoldItemEntity(
            id = 6L,
            barcode = "AB001",
            title = "بوته ذوب",
            goldType = "طلا آبشده",
            carat = 750,
            weight = 4.0,
            netWeight = 4.0,
            quantity = 1,
            status = GoldItemEntity.STATUS_IN_MELTING
        )

        val all = listOf(presentRings, presentParsianBatch, returnedRing, soldBatch, meltedItem, inMeltingCrucible)
        val availableOnly = all.filter { com.example.data.util.InventoryStockChecker.isPhysicallyPresent(it) }
        val presentIncludingReturned = all.filter {
            com.example.data.util.InventoryStockChecker.isPhysicallyPresent(it, includeReturned = true)
        }

        assertEquals(2, availableOnly.size)
        assertEquals(
            12,
            availableOnly.sumOf { com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(it) }
        )

        assertEquals(3, presentIncludingReturned.size)
        assertEquals(
            14,
            presentIncludingReturned.sumOf { com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(it) }
        )
        assertEquals(
            14.0,
            presentIncludingReturned.sumOf { com.example.data.util.InventoryStockChecker.resolveEffectiveNetWeight(it) },
            0.001
        )
        assertEquals(3, com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(soldBatch))
    }

    @Test
    fun `non-bank-coin items require positive quantity and positive weight while bank coins require positive quantity`() {
        val legacyZeroQtyMelted = GoldItemEntity(
            id = 10L,
            barcode = "AB100",
            title = "طلای آبشده",
            goldType = "GOLD_MELTED",
            carat = 750,
            weight = 12.5,
            netWeight = 12.5,
            quantity = 0,
            status = GoldItemEntity.STATUS_AVAILABLE
        )
        val validMelted = legacyZeroQtyMelted.copy(id = 11L, barcode = "AB101", quantity = 1)
        val validBankCoin = GoldItemEntity(
            id = 12L,
            barcode = "CM100",
            title = "سکه تمام امامی",
            goldType = "COIN",
            carat = 750,
            weight = 0.0,
            netWeight = 0.0,
            quantity = 2,
            status = GoldItemEntity.STATUS_AVAILABLE
        )
        val zeroQtyBankCoin = validBankCoin.copy(id = 13L, barcode = "CM101", quantity = 0)

        assertFalse(com.example.data.util.InventoryStockChecker.isPhysicallyPresent(legacyZeroQtyMelted))
        assertEquals(0, com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(legacyZeroQtyMelted))
        val legacyStock = com.example.data.util.InventoryStockChecker.checkStock(legacyZeroQtyMelted)
        assertTrue(legacyStock.isOutOfStock)
        assertTrue(legacyStock.isCountZero)

        assertTrue(com.example.data.util.InventoryStockChecker.isPhysicallyPresent(validMelted))
        assertEquals(1, com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(validMelted))
        assertEquals(12.5, com.example.data.util.InventoryStockChecker.resolveEffectiveNetWeight(validMelted), 0.001)
        assertFalse(com.example.data.util.InventoryStockChecker.checkStock(validMelted).isOutOfStock)

        assertTrue(com.example.data.util.InventoryStockChecker.isPhysicallyPresent(validBankCoin))
        assertEquals(2, com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(validBankCoin))
        assertEquals(0.0, com.example.data.util.InventoryStockChecker.resolveEffectiveNetWeight(validBankCoin), 0.001)
        assertFalse(com.example.data.util.InventoryStockChecker.checkStock(validBankCoin).isOutOfStock)

        assertFalse(com.example.data.util.InventoryStockChecker.isPhysicallyPresent(zeroQtyBankCoin))
        assertEquals(0, com.example.data.util.InventoryStockChecker.resolveInventoryUnitCount(zeroQtyBankCoin))
        assertTrue(com.example.data.util.InventoryStockChecker.checkStock(zeroQtyBankCoin).isOutOfStock)
    }

    @Test
    fun `inventory and audit csv reports exclude bank coin weight and carat 750`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val bankCoin = GoldItemEntity(
            id = 20L,
            barcode = "CM200",
            title = "سکه تمام امامی",
            goldType = "COIN",
            carat = 750,
            weight = 8.13, // حتی در صورت باقی ماندن وزن قدیمی، در گزارش‌ها نباید جمع شود
            netWeight = 8.13,
            quantity = 2,
            status = GoldItemEntity.STATUS_AVAILABLE
        )
        val ring = GoldItemEntity(
            id = 21L,
            barcode = "RG200",
            title = "انگشتر تک نگین",
            goldType = "انگشتر",
            carat = 750,
            weight = 5.0,
            netWeight = 5.0,
            quantity = 1,
            status = GoldItemEntity.STATUS_AVAILABLE
        )

        val invCsv = com.example.data.util.InventoryReportUtil.exportToExcelCsv(
            context = context,
            items = listOf(bankCoin, ring),
            reportDateText = "1404/01/01"
        )
        val auditCsv = com.example.data.util.InventoryReportUtil.exportAuditReportToExcelCsv(
            context = context,
            targetLocation = "همه",
            expectedItems = listOf(bankCoin, ring),
            scannedItems = listOf(bankCoin),
            missingItems = listOf(ring),
            excessBarcodes = emptyList(),
            reportDateText = "1404/01/01",
            scannedUnitsByItemId = mapOf(20L to 2, 21L to 0)
        )

        val invText = invCsv!!.readText()
        val auditText = auditCsv!!.readText()

        assertTrue(invText.contains("\"CM200\",\"سکه تمام امامی\""))
        assertTrue(invText.contains("\"عددی (بانکی)\",0.0,0.0,0.0,2"))
        assertTrue(invText.contains(",5,0,5,3,"))

        assertTrue(auditText.contains("کل اقلام مورد انتظار,3 عدد,5 گرم"))
        assertTrue(auditText.contains("اقلام شمارش‌شده و مطابقت‌یافته,2 عدد,0 گرم"))
        assertTrue(auditText.contains("مغایرت و کسری‌های شناسایی‌شده,1 عدد,5 گرم"))
        assertTrue(auditText.contains("\"CM200\",\"سکه تمام امامی\",\"ویترین\",\"عددی (بانکی)\",0.0,2"))
    }

    @Test
    fun `delete permission blocks in-melting in-sale active-cart and active-invoice items and allows free or voided items`() {
        val meltingCrucible = GoldItemEntity(
            id = 101L,
            barcode = "MLT-1",
            title = "بوته ذوب",
            goldType = "GOLD_MELTED",
            weight = 10.0,
            netWeight = 10.0,
            quantity = 1,
            status = GoldItemEntity.STATUS_IN_MELTING
        )
        val meltingDecision = com.example.data.util.InventoryStockChecker.checkDeletePermission(meltingCrucible)
        assertTrue(meltingDecision is com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked)
        assertTrue((meltingDecision as com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked).canCancelMelting)

        val inSaleItem = GoldItemEntity(
            id = 102L,
            barcode = "SL-1",
            title = "النگو",
            weight = 6.0,
            netWeight = 6.0,
            quantity = 1,
            status = GoldItemEntity.STATUS_IN_SALE
        )
        val inSaleDecision = com.example.data.util.InventoryStockChecker.checkDeletePermission(inSaleItem)
        assertTrue(inSaleDecision is com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked)
        assertFalse((inSaleDecision as com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked).canCancelMelting)

        val availableInCart = GoldItemEntity(
            id = 103L,
            barcode = "AV-1",
            title = "انگشتر",
            weight = 4.0,
            netWeight = 4.0,
            quantity = 1,
            status = GoldItemEntity.STATUS_AVAILABLE
        )
        val cartEntry = com.example.data.model.InvoiceGoldItem(
            title = "انگشتر",
            barcode = "AV-1",
            count = 1
        )
        val cartDecision = com.example.data.util.InventoryStockChecker.checkDeletePermission(
            item = availableInCart,
            activeInvoiceCartItems = listOf(cartEntry)
        )
        assertTrue(cartDecision is com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked)

        val freeAvailDecision = com.example.data.util.InventoryStockChecker.checkDeletePermission(availableInCart)
        assertTrue(freeAvailDecision is com.example.data.util.InventoryStockChecker.DeleteDecision.Allowed)

        val freeReturned = availableInCart.copy(id = 104L, barcode = "RET-1", status = GoldItemEntity.STATUS_RETURNED)
        assertTrue(
            com.example.data.util.InventoryStockChecker.checkDeletePermission(freeReturned)
                is com.example.data.util.InventoryStockChecker.DeleteDecision.Allowed
        )

        val soldItem = GoldItemEntity(
            id = 105L,
            barcode = "SD-1",
            title = "سرویس",
            weight = 0.0,
            netWeight = 0.0,
            quantity = 0,
            status = GoldItemEntity.STATUS_SOLD,
            soldInvoiceNumber = "INV-500"
        )
        val activeInvoice = com.example.data.db.SalesInvoiceEntity(
            id = 1L,
            invoiceNumber = "INV-500",
            dateShamsi = "1404/01/01",
            customerName = "مشتری",
            customerPhone = "09120000000",
            itemTitle = "سرویس",
            invoiceType = "SELL",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 12.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 12.0,
            pricePerGram = 4_000_000L,
            wagePercent = 10.0,
            wageAmount = 4_800_000L,
            profitPercent = 7.0,
            profitAmount = 3_696_000L,
            taxPercent = 0.0,
            taxAmount = 0L,
            finalPrice = 56_496_000L,
            itemsJson = com.example.data.model.InvoiceGoldItem.listToJson(
                listOf(com.example.data.model.InvoiceGoldItem(title = "سرویس", barcode = "SD-1", count = 1))
            ),
            isVoided = false
        )
        assertTrue(
            com.example.data.util.InventoryStockChecker.checkDeletePermission(
                item = soldItem,
                allSalesInvoices = listOf(activeInvoice)
            ) is com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked
        )

        val voidedInvoice = activeInvoice.copy(
            isVoided = true,
            returnedItemsJson = activeInvoice.itemsJson
        )
        val afterVoidDecision = com.example.data.util.InventoryStockChecker.checkDeletePermission(
            item = soldItem,
            allSalesInvoices = listOf(voidedInvoice)
        )
        assertTrue(afterVoidDecision is com.example.data.util.InventoryStockChecker.DeleteDecision.Allowed)

        val afterDeleteInvoiceDecision = com.example.data.util.InventoryStockChecker.checkDeletePermission(
            item = soldItem,
            allSalesInvoices = emptyList()
        )
        assertTrue(afterDeleteInvoiceDecision is com.example.data.util.InventoryStockChecker.DeleteDecision.Allowed)
    }

    @Test
    fun `edit permission protects items in open invoice cart from incompatible edits`() {
        val batchItem = GoldItemEntity(
            id = 201L,
            barcode = "GLD-R10",
            title = "انگشتر پارت",
            goldType = "انگشتر",
            weight = 10.0,
            netWeight = 10.0,
            quantity = 3,
            status = GoldItemEntity.STATUS_AVAILABLE,
            isActive = true
        )
        val cartEntry = com.example.data.model.InvoiceGoldItem(
            title = "انگشتر پارت",
            barcode = "GLD-R10",
            grossWeight = 6.0,
            netWeight = 6.0,
            count = 2
        )

        assertTrue(
            com.example.data.util.InventoryStockChecker.checkEditPermission(
                existingItem = batchItem,
                updatedItem = batchItem.copy(barcode = "GLD-NEW"),
                activeInvoiceCartItems = listOf(cartEntry)
            ) is com.example.data.util.InventoryStockChecker.EditDecision.Blocked
        )
        assertTrue(
            com.example.data.util.InventoryStockChecker.checkEditPermission(
                existingItem = batchItem,
                updatedItem = batchItem.copy(isActive = false),
                activeInvoiceCartItems = listOf(cartEntry)
            ) is com.example.data.util.InventoryStockChecker.EditDecision.Blocked
        )
        assertTrue(
            com.example.data.util.InventoryStockChecker.checkEditPermission(
                existingItem = batchItem,
                updatedItem = batchItem.copy(quantity = 1),
                activeInvoiceCartItems = listOf(cartEntry)
            ) is com.example.data.util.InventoryStockChecker.EditDecision.Blocked
        )
        assertTrue(
            com.example.data.util.InventoryStockChecker.checkEditPermission(
                existingItem = batchItem,
                updatedItem = batchItem.copy(weight = 4.0, netWeight = 4.0),
                activeInvoiceCartItems = listOf(cartEntry)
            ) is com.example.data.util.InventoryStockChecker.EditDecision.Blocked
        )
        assertTrue(
            com.example.data.util.InventoryStockChecker.checkEditPermission(
                existingItem = batchItem,
                updatedItem = batchItem.copy(notes = "یادداشت جدید", quantity = 3, weight = 10.0),
                activeInvoiceCartItems = listOf(cartEntry)
            ) is com.example.data.util.InventoryStockChecker.EditDecision.Allowed
        )
    }

    @Test
    fun `jalali calendar month days and parsing handle leap and non-leap years accurately`() {
        assertEquals(31, com.example.ui.components.PersianFormatters.getJalaliMonthDays(1404, 1))
        assertEquals(31, com.example.ui.components.PersianFormatters.getJalaliMonthDays(1404, 6))
        assertEquals(30, com.example.ui.components.PersianFormatters.getJalaliMonthDays(1404, 8))
        assertTrue(com.example.ui.components.PersianFormatters.isJalaliLeapYear(1403))
        assertFalse(com.example.ui.components.PersianFormatters.isJalaliLeapYear(1404))
        assertEquals(30, com.example.ui.components.PersianFormatters.getJalaliMonthDays(1403, 12))
        assertEquals(29, com.example.ui.components.PersianFormatters.getJalaliMonthDays(1404, 12))

        val parsed = com.example.ui.components.PersianFormatters.parseShamsiDateTriple("۱۴۰۴/۰۸/۳۰")
        assertEquals(com.example.ui.components.PersianFormatters.JalaliDate(1404, 8, 30), parsed)
        assertNull(com.example.ui.components.PersianFormatters.parseShamsiDateTriple("۱۴۰۴/۱۲/۳۰"))
    }

    @Test
    fun `inventory report date filter isolates physical stock and scopes sales stats per date`() {
        val tsDay1 = com.example.ui.components.PersianFormatters.jalaliToGregorian(1404, 6, 10).time
        val tsDay2 = com.example.ui.components.PersianFormatters.jalaliToGregorian(1404, 6, 15).time

        val ringDay1 = GoldItemEntity(
            id = 1L,
            barcode = "RG00101",
            title = "انگشتر",
            goldType = "انگشتر",
            weight = 5.0,
            netWeight = 5.0,
            quantity = 1,
            status = GoldItemEntity.STATUS_AVAILABLE,
            createdAt = tsDay1
        )
        val ringDay2SoldOtherBatch = GoldItemEntity(
            id = 2L,
            barcode = "RG00201",
            title = "انگشتر",
            goldType = "انگشتر",
            weight = 0.0,
            netWeight = 0.0,
            quantity = 0,
            status = GoldItemEntity.STATUS_SOLD,
            soldTimestamp = tsDay2,
            soldInvoiceNumber = "INV-D2",
            createdAt = tsDay2
        )
        val meltedSameDay = GoldItemEntity(
            id = 3L,
            barcode = "AB00301",
            title = "ذوب‌شده",
            goldType = "النگو",
            weight = 12.0,
            netWeight = 12.0,
            quantity = 2,
            status = GoldItemEntity.STATUS_MELTED,
            createdAt = tsDay1
        )
        val bankCoinDay1 = GoldItemEntity(
            id = 4L,
            barcode = "CM00401",
            title = "سکه تمام امامی",
            goldType = "سکه",
            weight = 8.133,
            netWeight = 8.133,
            quantity = 2,
            status = GoldItemEntity.STATUS_AVAILABLE,
            createdAt = tsDay1
        )
        val parsianPartialBatch = GoldItemEntity(
            id = 5L,
            barcode = "CP00501",
            title = "سکه پارسیان ۱ گرمی",
            goldType = "سکه پارسیان",
            weight = 1.0,
            netWeight = 1.0,
            quantity = 1,
            status = GoldItemEntity.STATUS_AVAILABLE,
            serialBarcodes = "CP00501",
            soldSerialBarcodes = "CP00501-1",
            createdAt = tsDay2
        )

        val invoiceDay2 = com.example.data.db.SalesInvoiceEntity(
            id = 10L,
            invoiceNumber = "INV-D2",
            dateShamsi = "۱۴۰۴/۰۶/۱۵",
            timestamp = tsDay2,
            customerName = "خریدار ۱",
            customerPhone = "09120000001",
            itemTitle = "انگشتر",
            goldType = "GOLD_18K",
            carat = 750,
            grossWeight = 6.0,
            netGoldWeight = 6.0,
            pricePerGram = 4_000_000L,
            finalPrice = 24_000_000L,
            itemsJson = com.example.data.model.InvoiceGoldItem.listToJson(
                listOf(
                    com.example.data.model.InvoiceGoldItem(
                        title = "انگشتر",
                        barcode = "RG00201",
                        count = 1
                    ),
                    com.example.data.model.InvoiceGoldItem(
                        title = "سکه پارسیان ۱ گرمی",
                        barcode = "CP00501-1",
                        serialBarcodes = listOf("CP00501-1"),
                        count = 1
                    )
                )
            ),
            isVoided = false
        )

        val buyInvoiceDay1 = invoiceDay2.copy(
            id = 11L,
            invoiceNumber = "BUY-D1",
            dateShamsi = "۱۴۰۴/۰۶/۱۰",
            timestamp = tsDay1,
            invoiceType = "BUY",
            itemTitle = "طلای خریدی",
            itemsJson = ""
        )

        val allItems = listOf(ringDay1, ringDay2SoldOtherBatch, meltedSameDay, bankCoinDay1, parsianPartialBatch)
        val allInvoices = listOf(invoiceDay2, buyInvoiceDay1)

        // 1. فیلتر روی روز اول (۱۰ شهریور ۱۴۰۴): ذوب‌شده حذف می‌شود، سکه بانکی بدون وزن جمع می‌شود، فروش فقط باید ۰ باشد
        val day1Report = com.example.data.util.InventoryReportUtil.buildInventoryReport(
            allItems = allItems,
            allInvoices = allInvoices,
            dateFilter = Triple(10, 6, 1404),
            applyFilter = true,
            todayJalaliYear = 1404
        )
        assertEquals(setOf("RG00101", "CM00401"), day1Report.filteredItems.map { it.barcode }.toSet())
        assertEquals(5.0, day1Report.totalAvailableWeight, 0.001)
        assertEquals(3, day1Report.totalAvailableCount) // 1 ring + 2 coins
        assertEquals(0, day1Report.totalSoldCount)
        assertTrue(day1Report.bestSellingTitles.isEmpty())
        assertTrue(day1Report.worstSellingItems.any { it.barcode == "RG00101" })

        // 2. فیلتر روی روز دوم (۱۵ شهریور ۱۴۰۴): فقط پارسیان موجود ثبت‌شده آن روز در لیست موجودی و ۲ فروش آن روز در آمار فروش است
        val day2Report = com.example.data.util.InventoryReportUtil.buildInventoryReport(
            allItems = allItems,
            allInvoices = allInvoices,
            dateFilter = Triple(15, 6, 1404),
            applyFilter = true,
            todayJalaliYear = 1404
        )
        assertEquals(listOf("CP00501"), day2Report.filteredItems.map { it.barcode })
        assertEquals(2, day2Report.totalSoldCount)
        // RG00101 با وجود عنوان مشترک «انگشتر» نباید به اشتباه فروخته‌شده فرض شود و همچنان در لیست راکد است
        assertTrue(day2Report.worstSellingItems.any { it.barcode == "RG00101" })
        // پارت پارسیان CP00501 چون فروش سریالی CP00501-1 داشته در تاریخ ۱۵ ام راکد محسوب نمی‌شود
        assertFalse(day2Report.worstSellingItems.any { it.barcode == "CP00501" })

        // 3. گزارش جامع (تمام تاریخ‌ها): فقط اقلام فیزیکی موجود می‌آیند و وزن سکه بانکی 0 حساب می‌شود
        val allReport = com.example.data.util.InventoryReportUtil.buildInventoryReport(
            allItems = allItems,
            allInvoices = allInvoices,
            dateFilter = Triple(15, 6, 1404),
            applyFilter = false,
            todayJalaliYear = 1404
        )
        assertEquals(3, allReport.filteredItems.size)
        assertEquals(6.0, allReport.totalAvailableWeight, 0.001) // 5.0 ring + 1.0 parsian
        assertEquals(4, allReport.totalAvailableCount) // 1 ring + 2 bank coins + 1 parsian
        assertEquals(2, allReport.totalSoldCount)
        assertTrue(1404 in allReport.availableYears)
    }
}
