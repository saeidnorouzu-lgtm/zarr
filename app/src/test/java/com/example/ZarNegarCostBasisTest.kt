package com.example

import com.example.data.backup.BackupJsonStreamReader
import com.example.data.backup.BackupJsonStreamWriter
import com.example.data.backup.BackupRecordValidator
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.util.InventoryCostBasisUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarCostBasisTest {

    @Test
    fun `18k jewelry with purchase wage tax and accessories`() {
        val bd = InventoryCostBasisUtil.calculateCostBasis(
            goldType = "GOLD_18K",
            title = "گردنبند ۱۸ عیار",
            carat = 750,
            netWeight = 10.0,
            quantity = 1,
            purchasePricePerGram = 10_000_000L,
            purchaseWagePercent = 10.0,
            purchaseTaxPercent = 9.0,
            accessoriesPerUnitOrBatch = 2_000_000L,
            isBatchTotalWeight = true
        )
        // raw = 100,000,000; wage = 10,000,000; tax = 900,000; accessories = 2,000,000
        assertEquals(GoldItemEntity.COST_BASIS_COMPLETE, bd.status)
        assertEquals(100_000_000L, bd.rawGoldPurchase)
        assertEquals(10_000_000L, bd.purchaseWageTotal)
        assertEquals(900_000L, bd.purchaseTaxTotal)
        assertEquals(2_000_000L, bd.accessoriesTotal)
        assertEquals(112_900_000L, bd.initialCostBasis)
    }

    @Test
    fun `no-wage jewelry uses raw gold purchase and accessories only`() {
        val bd = InventoryCostBasisUtil.calculateCostBasis(
            goldType = "GOLD_18K",
            title = "النگو بدون اجرت",
            carat = 750,
            netWeight = 5.0,
            quantity = 1,
            purchasePricePerGram = 12_000_000L,
            purchaseWagePercent = 0.0,
            purchaseTaxPercent = 9.0,
            accessoriesPerUnitOrBatch = 500_000L,
            isBatchTotalWeight = true
        )
        assertEquals(60_000_000L, bd.rawGoldPurchase)
        assertEquals(0L, bd.purchaseWageTotal)
        assertEquals(0L, bd.purchaseTaxTotal)
        assertEquals(60_500_000L, bd.initialCostBasis)
    }

    @Test
    fun `ingot 999 carat with 18k purchase price converts to 750 equivalent`() {
        // Owner confirmed golden example: 10g * 999 / 750 = 13.32g * 15,000,000 = 199,800,000
        val bd = InventoryCostBasisUtil.calculateCostBasis(
            goldType = "GOLD_INGOT",
            title = "شمش ۲۴ عیار",
            carat = 999,
            netWeight = 10.0,
            quantity = 1,
            purchasePricePerGram = 15_000_000L,
            isBatchTotalWeight = true
        )
        assertEquals(GoldItemEntity.COST_BASIS_COMPLETE, bd.status)
        assertEquals(13.32, bd.effectiveWeight750, 0.0001)
        assertEquals(199_800_000L, bd.rawGoldPurchase)
        assertEquals(199_800_000L, bd.initialCostBasis)
    }

    @Test
    fun `melted gold with custom carat melting fee and burned expense`() {
        val bd = InventoryCostBasisUtil.calculateCostBasis(
            goldType = "GOLD_MELTED",
            title = "طلای آبشده",
            carat = 740,
            netWeight = 10.0,
            quantity = 1,
            purchasePricePerGram = 15_000_000L,
            meltingFee = 300_000L,
            burnedExpense = 700_000L,
            isBatchTotalWeight = true
        )
        // weight750 = 10 * 740 / 750 = 9.86666667; raw = 148,000,000; + 300,000 + 700,000 = 149,000,000
        assertEquals(148_000_000L, bd.rawGoldPurchase)
        assertEquals(1_000_000L, bd.extraExpensesTotal)
        assertEquals(149_000_000L, bd.initialCostBasis)
    }

    @Test
    fun `bank coin 1 and N units exclude gram weight and multiply unit price`() {
        val single = InventoryCostBasisUtil.calculateCostBasis(
            goldType = "COIN",
            title = "سکه امامی",
            carat = 900,
            netWeight = 8.133,
            quantity = 1,
            purchasePricePerGram = 70_000_000L,
            isBatchTotalWeight = true
        )
        val batch = InventoryCostBasisUtil.calculateCostBasis(
            goldType = "COIN",
            title = "سکه امامی",
            carat = 900,
            netWeight = 8.133,
            quantity = 5,
            purchasePricePerGram = 70_000_000L,
            isBatchTotalWeight = true
        )
        assertEquals(70_000_000L, single.initialCostBasis)
        assertEquals(350_000_000L, batch.initialCostBasis)
        assertEquals(0.0, batch.effectiveWeight750, 0.0)
    }

    @Test
    fun `parsian 10x1g batch weight is 10g not 100g and selling 4 leaves 6g equivalent cost`() {
        // Saved GoldItemEntity stores total batch weight = 10.0g (10 x 1g)
        val savedBatch = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                barcode = "PAR-100-1",
                title = "سکه پارسیان ۱ گرمی",
                goldType = "PARSIAN",
                weight = 10.0,
                carat = 750,
                stoneWeight = 0.0,
                netWeight = 10.0,
                quantity = 10,
                purchasePricePerGram = 15_000_000L
            )
        )
        assertEquals(150_000_000L, savedBatch.initialCostBasis)
        assertEquals(150_000_000L, savedBatch.remainingCostBasis)

        val uiPreview = InventoryCostBasisUtil.calculateCostBasis(
            goldType = "PARSIAN",
            title = "سکه پارسیان ۱ گرمی",
            carat = 750,
            netWeight = 1.0, // unit weight in Add dialog
            quantity = 10,
            purchasePricePerGram = 15_000_000L,
            isBatchTotalWeight = false
        )
        assertEquals(150_000_000L, uiPreview.initialCostBasis)

        val afterSell4 = InventoryCostBasisUtil.allocateCostForSale(
            item = savedBatch,
            soldQuantity = 4,
            soldNetWeight = 4.0,
            isFullSale = false
        )
        assertEquals(60_000_000L, afterSell4.allocatedCost)
        assertEquals(90_000_000L, afterSell4.remainingCost)
    }

    @Test
    fun `stone weight is excluded via netWeight`() {
        val item = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                barcode = "RNG-100",
                title = "انگشتر با نگین",
                goldType = "GOLD_18K",
                weight = 10.0,
                stoneWeight = 2.0,
                netWeight = 8.0,
                carat = 750,
                quantity = 1,
                purchasePricePerGram = 10_000_000L
            )
        )
        assertEquals(80_000_000L, item.initialCostBasis)
    }

    @Test
    fun `sequential partial sales conserve exact cost with zero rounding drift`() {
        var current = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                barcode = "PAR-SEQ",
                title = "سکه پارسیان",
                goldType = "PARSIAN",
                weight = 3.0,
                carat = 750,
                netWeight = 3.0,
                quantity = 3,
                purchasePricePerGram = 33_333_333L // total = 99,999,999 (odd)
            )
        )
        var allocatedTotal = 0L

        val s1 = InventoryCostBasisUtil.allocateCostForSale(current, soldQuantity = 1, soldNetWeight = 1.0, isFullSale = false)
        allocatedTotal += s1.allocatedCost
        current = current.copy(quantity = 2, netWeight = 2.0, remainingCostBasis = s1.remainingCost)

        val s2 = InventoryCostBasisUtil.allocateCostForSale(current, soldQuantity = 1, soldNetWeight = 1.0, isFullSale = false)
        allocatedTotal += s2.allocatedCost
        current = current.copy(quantity = 1, netWeight = 1.0, remainingCostBasis = s2.remainingCost)

        val s3 = InventoryCostBasisUtil.allocateCostForSale(current, soldQuantity = 1, soldNetWeight = 1.0, isFullSale = true)
        allocatedTotal += s3.allocatedCost

        assertEquals(0L, s3.remainingCost)
        assertEquals(99_999_999L, allocatedTotal)
    }

    @Test
    fun `weighted partial sale allocates by netWeight ratio`() {
        val batch = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                barcode = "CHN-1",
                title = "زنجیر",
                goldType = "GOLD_18K",
                weight = 10.0,
                netWeight = 10.0,
                carat = 750,
                quantity = 1,
                purchasePricePerGram = 10_000_000L
            )
        )
        val alloc = InventoryCostBasisUtil.allocateCostForSale(batch, soldQuantity = 1, soldNetWeight = 2.5, isFullSale = false)
        assertEquals(25_000_000L, alloc.allocatedCost)
        assertEquals(75_000_000L, alloc.remainingCost)
    }

    @Test
    fun `return allocation uses historical sale event cost and never market price`() {
        val source = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                barcode = "RNG-RET-SRC",
                title = "انگشتر",
                goldType = "GOLD_18K",
                weight = 5.0,
                netWeight = 5.0,
                quantity = 1,
                purchasePricePerGram = 10_000_000L
            )
        )
        // Return 1 of 2 sold units from an event carrying 80,000,000 allocated cost
        val partialRet = InventoryCostBasisUtil.allocateCostForReturn(
            sourceItem = source,
            returnedQuantity = 1,
            returnedNetWeight = 2.5,
            saleEventAllocatedCost = 80_000_000L,
            saleEventStatus = GoldItemEntity.COST_BASIS_COMPLETE,
            saleEventQuantity = 2,
            saleEventWeight = 5.0
        )
        assertTrue(partialRet.isKnown)
        assertEquals(40_000_000L, partialRet.allocatedCost)

        // When no source cost and no event cost exist, return UNKNOWN (never fabricate 0)
        val unknownRet = InventoryCostBasisUtil.allocateCostForReturn(
            sourceItem = null,
            returnedQuantity = 1,
            returnedNetWeight = 2.0,
            saleEventAllocatedCost = 0L,
            saleEventStatus = ""
        )
        assertFalse(unknownRet.isKnown)
        assertEquals(GoldItemEntity.COST_BASIS_UNKNOWN, unknownRet.status)
    }

    @Test
    fun `non-financial edits preserve cost basis untouched`() {
        val orig = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                id = 10L,
                barcode = "BR-ORIG",
                title = "دستبند",
                goldType = "GOLD_18K",
                weight = 10.0,
                netWeight = 10.0,
                quantity = 1,
                purchasePricePerGram = 12_000_000L,
                purchaseWagePercent = 5.0,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        val afterNonFinancial = InventoryCostBasisUtil.recomputeAfterEdit(
            existing = orig,
            updated = orig.copy(
                title = "دستبند ویرایش‌شده",
                barcode = "BR-NEW",
                location = GoldItemEntity.LOCATION_SAFE,
                notes = "یادداشت جدید",
                profitPercent = 12.0,
                wagePercent = 18.0,
                imageUri = "img_123"
            )
        )
        assertEquals(orig.initialCostBasis, afterNonFinancial.initialCostBasis)
        assertEquals(orig.remainingCostBasis, afterNonFinancial.remainingCostBasis)
        assertEquals(orig.costBasisStatus, afterNonFinancial.costBasisStatus)
    }

    @Test
    fun `melt split conserves exact total cost basis across multiple ingots`() {
        val shares = InventoryCostBasisUtil.allocateMeltSplitCosts(
            totalCostBasis = 100_000_001L,
            outputWeights750 = listOf(10.0, 10.0, 10.0),
            isKnown = true
        )
        assertEquals(3, shares.size)
        assertEquals(100_000_001L, shares.sum())
    }

    @Test
    fun `missing purchase price yields UNKNOWN never zero complete`() {
        val item = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                barcode = "NO-PRICE",
                title = "طلای بدون قیمت خرید",
                goldType = "GOLD_18K",
                weight = 5.0,
                netWeight = 5.0,
                purchasePricePerGram = 0L
            )
        )
        assertEquals(GoldItemEntity.COST_BASIS_UNKNOWN, item.costBasisStatus)
        assertNull(InventoryCostBasisUtil.resolveRemainingCostBasis(item))
    }

    @Test
    fun `overflow protection marks cost basis UNKNOWN cleanly`() {
        val bd = InventoryCostBasisUtil.calculateCostBasis(
            goldType = "GOLD_18K",
            netWeight = 1_000_000_000.0,
            quantity = 1,
            purchasePricePerGram = Long.MAX_VALUE / 2,
            isBatchTotalWeight = true
        )
        assertTrue(bd.hasOverflow)
        assertEquals(GoldItemEntity.COST_BASIS_UNKNOWN, bd.status)
    }

    @Test
    fun `backup stream writer reader and validator round-trip cost basis fields`() {
        val item = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                id = 77L,
                barcode = "BK-77",
                title = "انگشتر تست",
                goldType = "GOLD_18K",
                weight = 4.0,
                stoneWeight = 0.5,
                netWeight = 3.5,
                carat = 750,
                quantity = 1,
                purchasePricePerGram = 14_000_000L,
                purchaseWagePercent = 8.0,
                purchaseTaxPercent = 9.0,
                accessoriesAmount = 300_000L,
                accessories = "300000"
            )
        )
        val ev = InventoryPartEventEntity(
            id = 99L,
            itemId = 77L,
            familyId = 77L,
            barcode = "BK-77",
            itemTitle = "انگشتر تست",
            goldType = "GOLD_18K",
            eventType = InventoryPartEventEntity.EVENT_PARTIAL_SOLD,
            timestamp = 1_760_000_000_000L,
            quantityBefore = 2,
            quantityAfter = 1,
            costBasisAllocated = 25_000_000L,
            costBasisStatus = GoldItemEntity.COST_BASIS_COMPLETE
        )

        BackupRecordValidator.validateInventoryItem(item, 1)
        BackupRecordValidator.validateInventoryPartEvent(ev, 1)

        val stringWriter = java.io.StringWriter()
        kotlinx.coroutines.runBlocking {
            android.util.JsonWriter(stringWriter).use { jw ->
                BackupJsonStreamWriter.writeBackupJsonBody(
                    writer = jw,
                    source = BackupJsonStreamWriter.ListBackupSource(
                        customers = emptyList(),
                        invoices = emptyList(),
                        inventory = listOf(item),
                        customerCredits = emptyList(),
                        meltBatches = emptyList(),
                        cheques = emptyList(),
                        priceAlerts = emptyList(),
                        storeSettings = null,
                        inventoryPartEvents = listOf(ev)
                    ),
                    now = 1_760_000_000_000L,
                    shamsiDateStr = "1405/09/27"
                )
            }
        }

        val payload = BackupJsonStreamReader.parsePayloadFromReader(
            rawReader = java.io.StringReader(stringWriter.toString()),
            validatePayload = true
        )
        assertEquals(1, payload.inventory.size)
        val restored = payload.inventory.first()
        assertEquals(item.purchaseWagePercent, restored.purchaseWagePercent, 0.0001)
        assertEquals(item.purchaseTaxPercent, restored.purchaseTaxPercent, 0.0001)
        assertEquals(item.accessoriesAmount, restored.accessoriesAmount)
        assertEquals(item.initialQuantity, restored.initialQuantity)
        assertEquals(item.initialNetWeight, restored.initialNetWeight, 0.0001)
        assertEquals(item.initialCostBasis, restored.initialCostBasis)
        assertEquals(item.remainingCostBasis, restored.remainingCostBasis)
        assertEquals(item.costBasisStatus, restored.costBasisStatus)

        assertEquals(1, payload.inventoryPartEvents.size)
        val restoredEv = payload.inventoryPartEvents.first()
        assertEquals(25_000_000L, restoredEv.costBasisAllocated)
        assertEquals(GoldItemEntity.COST_BASIS_COMPLETE, restoredEv.costBasisStatus)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `backup validator rejects negative remainingCostBasis`() {
        BackupRecordValidator.validateInventoryItem(
            GoldItemEntity(barcode = "BAD", remainingCostBasis = -10L),
            1
        )
    }

    @Test
    fun `purchase tax 10 percent on 10 percent wage yields 111M and non-financial edit preserves it`() {
        // مثال دقیق مالک برنامه: خام 100M + اجرت خرید 10% (10M) + مالیات 10% روی اجرت (1M) = 111M
        val saved = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                barcode = "TAX-111",
                title = "انگشتر مالیات‌دار",
                goldType = "انگشتر",
                weight = 10.0,
                netWeight = 10.0,
                carat = 750,
                quantity = 1,
                purchasePricePerGram = 10_000_000L,
                purchaseWagePercent = 10.0,
                purchaseTaxPercent = 10.0
            )
        )
        assertEquals(111_000_000L, saved.initialCostBasis)
        assertEquals(111_000_000L, saved.remainingCostBasis)
        assertEquals(10.0, saved.purchaseTaxPercent, 0.0001)
        assertEquals(GoldItemEntity.COST_BASIS_COMPLETE, saved.costBasisStatus)

        // ویرایش غیرمالی (فقط توضیحات) با حفظ purchaseTaxPercent = 10.0 نباید بهای تمام‌شده را تغییر دهد
        val editedNotesOnly = InventoryCostBasisUtil.recomputeAfterEdit(
            existing = saved,
            updated = saved.copy(notes = "ویرایش توضیحات بدون تغییر مالی")
        )
        assertEquals(111_000_000L, editedNotesOnly.initialCostBasis)
        assertEquals(111_000_000L, editedNotesOnly.remainingCostBasis)
        assertEquals(10.0, editedNotesOnly.purchaseTaxPercent, 0.0001)

        // اثبات حساسیت: اگر مالیات ناخواسته 0 ذخیره شود بها به 110M سقوط می‌کند
        val droppedTax = InventoryCostBasisUtil.recomputeAfterEdit(
            existing = saved,
            updated = saved.copy(purchaseTaxPercent = 0.0)
        )
        assertEquals(110_000_000L, droppedTax.initialCostBasis)
    }

    @Test
    fun `explicit UNKNOWN sale event never falls back to sourceItem initialCostBasis`() {
        val source = InventoryCostBasisUtil.initializeForNewItem(
            GoldItemEntity(
                id = 50L,
                barcode = "SRC-50",
                title = "دستبند",
                goldType = "دستبند",
                weight = 10.0,
                netWeight = 10.0,
                quantity = 1,
                purchasePricePerGram = 10_000_000L
            )
        )
        val alloc = InventoryCostBasisUtil.allocateCostForReturn(
            sourceItem = source,
            returnedQuantity = 1,
            returnedNetWeight = 10.0,
            saleEventAllocatedCost = 0L,
            saleEventStatus = GoldItemEntity.COST_BASIS_UNKNOWN,
            saleEventQuantity = 1,
            saleEventWeight = 10.0
        )
        assertFalse(alloc.isKnown)
        assertEquals(GoldItemEntity.COST_BASIS_UNKNOWN, alloc.status)
        assertEquals(0L, alloc.allocatedCost)
    }

    @Test
    fun `sequential partial returns preserve proportional cost from recorded sale event`() {
        val r1 = InventoryCostBasisUtil.allocateCostForReturn(
            sourceItem = null,
            returnedQuantity = 4,
            returnedNetWeight = 4.0,
            saleEventAllocatedCost = 100_000_000L,
            saleEventStatus = GoldItemEntity.COST_BASIS_COMPLETE,
            saleEventQuantity = 10,
            saleEventWeight = 10.0
        )
        val r2 = InventoryCostBasisUtil.allocateCostForReturn(
            sourceItem = null,
            returnedQuantity = 6,
            returnedNetWeight = 6.0,
            saleEventAllocatedCost = 100_000_000L,
            saleEventStatus = GoldItemEntity.COST_BASIS_COMPLETE,
            saleEventQuantity = 10,
            saleEventWeight = 10.0
        )
        assertEquals(40_000_000L, r1.allocatedCost)
        assertEquals(60_000_000L, r2.allocatedCost)
        assertEquals(100_000_000L, r1.allocatedCost + r2.allocatedCost)
        assertEquals(GoldItemEntity.COST_BASIS_COMPLETE, r1.status)
        assertEquals(GoldItemEntity.COST_BASIS_COMPLETE, r2.status)
    }
}
