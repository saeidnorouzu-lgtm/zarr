package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.ui.components.EditBatchPartDialog
import com.example.ui.components.LocalExternalBarcodeManager
import com.example.ui.screens.StocktakingAuditDialog
import com.example.ui.screens.applyStocktakingBatchMoveResult
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InventoryItemUpdateResult
import com.example.ui.viewmodel.InvoiceMode
import com.example.ui.viewmodel.LocationTransferResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ZarNegarInventoryLocationTransferTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val createdViewModels = mutableListOf<GoldCalculatorViewModel>()

    private fun createTrackedViewModel(): GoldCalculatorViewModel {
        val vm = GoldCalculatorViewModel(app)
        createdViewModels.add(vm)
        return vm
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        try {
            vm.onBeforeLocationUpdateForTest = null
            vm.onBeforeLocationChunkUpdateForTest = null
            vm.onBeforeInventoryItemUpdateForTest = null
            vm.lastBatchTransferJobForTest = null
            vm.onBatchTransferTxDurationForTest = null
            vm.onAppForegroundChanged(false)
        } catch (_: Exception) {
        }
        try {
            val clearMethod = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("clear\$lifecycle_viewmodel_release")
            clearMethod.isAccessible = true
            clearMethod.invoke(vm)
        } catch (_: Exception) {
            try {
                val m = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("clear")
                m.isAccessible = true
                m.invoke(vm)
            } catch (_: Exception) {
            }
        }
    }

    @Before
    fun setUp() {
        com.example.data.api.GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:1/chart"
        com.example.data.api.NetworkClientProvider.resetForTests()
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            resetAppDatabaseSingleton()
            app.deleteDatabase(AppDatabase.DATABASE_NAME)
            db = AppDatabase.getInstance(app)
            clearDatabase()
        }
    }

    @After
    fun tearDown() {
        createdViewModels.forEach { clearViewModel(it) }
        createdViewModels.clear()
        com.example.data.api.GoldChartApiClient.baseUrlOverride = null
        com.example.data.api.NetworkClientProvider.resetForTests()
        runBlocking {
            clearDatabase()
        }
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    private fun resetAppDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        val existing = field.get(null) as? AppDatabase
        if (existing != null) {
            try {
                existing.close()
            } catch (_: Exception) {
            }
            field.set(null, null)
        }
        try {
            val verifiedField = AppDatabase::class.java.getDeclaredField("isVerifiedOpen")
            verifiedField.isAccessible = true
            verifiedField.setBoolean(null, false)
        } catch (_: Exception) {
        }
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
            Thread.sleep(20)
        }
        mainShadow.idle()
        return latch.count == 0L
    }

    private fun sampleItem(
        barcode: String,
        title: String = "انگشتر تست",
        goldType: String = "GOLD_18K",
        weight: Double = 4.25,
        stoneWeight: Double = 0.25,
        carat: Int = 750,
        quantity: Int = 1,
        location: String = GoldItemEntity.LOCATION_SHOWCASE,
        status: String = GoldItemEntity.STATUS_AVAILABLE,
        isActive: Boolean = true,
        serialBarcodes: String = "",
        soldSerialBarcodes: String = "",
        notes: String = "یادداشت اصلی"
    ): GoldItemEntity {
        return GoldItemEntity(
            barcode = barcode,
            title = title,
            goldType = goldType,
            weight = weight,
            carat = carat,
            stoneWeight = stoneWeight,
            netWeight = (weight - stoneWeight).coerceAtLeast(0.0),
            wagePercent = 12.5,
            wageAmount = 450_000L,
            purchasePricePerGram = 23_000_000L,
            profitPercent = 7.0,
            quantity = quantity,
            accessories = "250000",
            location = location,
            status = status,
            isActive = isActive,
            serialBarcodes = serialBarcodes,
            soldSerialBarcodes = soldSerialBarcodes,
            notes = notes
        )
    }

    @Test
    fun `single item location transfer updates only location column and preserves all other fields`() = runBlocking {
        val id = db.inventoryDao().insertItem(
            sampleItem(
                barcode = "INV01-SINGLE-1",
                title = "گردنبند ویژه",
                weight = 6.75,
                stoneWeight = 0.5,
                quantity = 3,
                location = GoldItemEntity.LOCATION_SHOWCASE,
                serialBarcodes = "SER-1,SER-2,SER-3",
                soldSerialBarcodes = "SER-0",
                notes = "کد کارگاه ۴۲"
            )
        )
        val before = db.inventoryDao().getItemById(id)!!
        val vm = createTrackedViewModel()

        for (targetLoc in listOf(
            GoldItemEntity.LOCATION_SAFE,
            GoldItemEntity.LOCATION_WORKSHOP,
            GoldItemEntity.LOCATION_BACKSTOCK,
            GoldItemEntity.LOCATION_SHOWCASE
        )) {
            val latch = CountDownLatch(1)
            val resultRef = AtomicReference<LocationTransferResult?>()
            vm.updateInventoryItemLocation(id, targetLoc) { res ->
                resultRef.set(res)
                latch.countDown()
            }
            assertTrue(awaitLatchWithMainLooper(latch))
            val res = resultRef.get()!!
            assertTrue(res.succeeded)
            assertEquals(listOf(id), res.movedIds)
            assertTrue(res.alreadyAtTargetIds.isEmpty())

            val after = db.inventoryDao().getItemById(id)!!
            assertEquals(before.copy(location = targetLoc), after)
        }
    }

    @Test
    fun `single item location transfer serializes behind financialMutex and preserves concurrent weight and note edits`() = runBlocking {
        val id = db.inventoryDao().insertItem(
            sampleItem(
                barcode = "INV01-MUTEX-1",
                weight = 5.0,
                stoneWeight = 0.0,
                quantity = 1,
                location = GoldItemEntity.LOCATION_SHOWCASE,
                notes = "قدیمی"
            )
        )
        val vm = createTrackedViewModel()

        val lockAcquired = CompletableDeferred<Unit>()
        val releaseLock = CompletableDeferred<Unit>()
        val moveCompleted = CountDownLatch(1)
        val moveResultRef = AtomicReference<LocationTransferResult?>()

        val concurrentEditJob = launch(Dispatchers.IO) {
            vm.runWithFinancialMutexForTest {
                lockAcquired.complete(Unit)
                releaseLock.await()
                val live = db.inventoryDao().getItemById(id)!!
                db.inventoryDao().updateItem(
                    live.copy(
                        weight = 8.4,
                        netWeight = 8.4,
                        quantity = 2,
                        notes = "ویرایش همزمان"
                    )
                )
            }
        }

        lockAcquired.await()
        vm.updateInventoryItemLocation(id, GoldItemEntity.LOCATION_SAFE) { res ->
            moveResultRef.set(res)
            moveCompleted.countDown()
        }

        Thread.sleep(150)
        assertEquals(
            "Location transfer must wait while financialMutex is locked",
            1L,
            moveCompleted.count
        )

        releaseLock.complete(Unit)
        concurrentEditJob.join()
        assertTrue(awaitLatchWithMainLooper(moveCompleted))

        val res = moveResultRef.get()!!
        assertTrue(res.succeeded)
        assertEquals(listOf(id), res.movedIds)

        val finalEntity = db.inventoryDao().getItemById(id)!!
        assertEquals(GoldItemEntity.LOCATION_SAFE, finalEntity.location)
        assertEquals(8.4, finalEntity.weight, 0.0001)
        assertEquals(8.4, finalEntity.netWeight, 0.0001)
        assertEquals(2, finalEntity.quantity)
        assertEquals("ویرایش همزمان", finalEntity.notes)
    }

    @Test
    fun `single item location transfer rejects invalid destinations, blocked statuses, inactive, and missing ids`() = runBlocking {
        val vm = createTrackedViewModel()
        assertTrue(vm.ensureDbCompatible())

        val availableId = db.inventoryDao().insertItem(sampleItem(barcode = "INV01-VAL-1"))
        val inactiveId = db.inventoryDao().insertItem(sampleItem(barcode = "INV01-INACT", isActive = false))
        val inSaleId = db.inventoryDao().insertItem(sampleItem(barcode = "INV01-INSALE", status = GoldItemEntity.STATUS_IN_SALE))
        val soldId = db.inventoryDao().insertItem(sampleItem(barcode = "INV01-SOLD", status = GoldItemEntity.STATUS_SOLD))
        val returnedId = db.inventoryDao().insertItem(sampleItem(barcode = "INV01-RET", status = GoldItemEntity.STATUS_RETURNED))
        val inRepairId = db.inventoryDao().insertItem(sampleItem(barcode = "INV01-REP", status = GoldItemEntity.STATUS_IN_REPAIR))
        val inMeltingId = db.inventoryDao().insertItem(sampleItem(barcode = "INV01-IMELT", status = GoldItemEntity.STATUS_IN_MELTING))
        val meltedId = db.inventoryDao().insertItem(sampleItem(barcode = "INV01-MELT", status = GoldItemEntity.STATUS_MELTED))

        for (badLoc in listOf(
            "",
            "   ",
            GoldItemEntity.LOCATION_RETURNED,
            GoldItemEntity.LOCATION_MELTING,
            "سازنده: طلای پارس",
            "انبار متفرقه"
        )) {
            val latch = CountDownLatch(1)
            val resRef = AtomicReference<LocationTransferResult?>()
            vm.updateInventoryItemLocation(availableId, badLoc) { res ->
                resRef.set(res)
                latch.countDown()
            }
            assertTrue(awaitLatchWithMainLooper(latch))
            assertFalse("Location '$badLoc' must be rejected", resRef.get()!!.succeeded)
            assertEquals(GoldItemEntity.LOCATION_SHOWCASE, db.inventoryDao().getItemById(availableId)!!.location)
        }

        for (blockedId in listOf(inactiveId, inSaleId, soldId, returnedId, inRepairId, inMeltingId, meltedId)) {
            val latch = CountDownLatch(1)
            val resRef = AtomicReference<LocationTransferResult?>()
            vm.updateInventoryItemLocation(blockedId, GoldItemEntity.LOCATION_SAFE) { res ->
                resRef.set(res)
                latch.countDown()
            }
            assertTrue(awaitLatchWithMainLooper(latch))
            val res = resRef.get()!!
            assertFalse(res.succeeded)
            assertEquals(listOf(blockedId), res.blockedIds)
            assertEquals(GoldItemEntity.LOCATION_SHOWCASE, db.inventoryDao().getItemById(blockedId)!!.location)
        }

        val missingLatch = CountDownLatch(1)
        val missingResRef = AtomicReference<LocationTransferResult?>()
        vm.updateInventoryItemLocation(999_999L, GoldItemEntity.LOCATION_SAFE) { res ->
            missingResRef.set(res)
            missingLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(missingLatch))
        assertFalse(missingResRef.get()!!.succeeded)
        assertEquals(listOf(999_999L), missingResRef.get()!!.missingIds)
    }

    @Test
    fun `single item no-op when already at target does not emit false move success message`() = runBlocking {
        val id = db.inventoryDao().insertItem(
            sampleItem(barcode = "INV01-NOOP-1", title = "سرویس برلیان", location = GoldItemEntity.LOCATION_SAFE)
        )
        val vm = createTrackedViewModel()
        val emittedToasts = mutableListOf<String>()
        val toastCollected = CompletableDeferred<Unit>()
        val toastJob = launch(Dispatchers.Main) {
            vm.toastEvents.take(1).collect { msg ->
                emittedToasts.add(msg)
                toastCollected.complete(Unit)
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val latch = CountDownLatch(1)
        val resRef = AtomicReference<LocationTransferResult?>()
        vm.updateInventoryItemLocation(id, GoldItemEntity.LOCATION_SAFE) { res ->
            resRef.set(res)
            latch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch))
        toastJob.join()

        val res = resRef.get()!!
        assertTrue(res.succeeded)
        assertTrue(res.movedIds.isEmpty())
        assertEquals(listOf(id), res.alreadyAtTargetIds)
        assertFalse(res.message.contains("انتقال یافت"))
        assertEquals(1, emittedToasts.size)
        assertFalse(emittedToasts.first().contains("انتقال یافت"))
    }

    @Test
    fun `active item inside open invoiceGoldItems cart can move location and issuing invoice preserves new location`() = runBlocking {
        val vm = createTrackedViewModel()
        assertTrue(vm.ensureDbCompatible())

        val itemId = db.inventoryDao().insertItem(
            sampleItem(
                barcode = "INV01-CART-1",
                title = "دستبند کارتیه",
                weight = 5.0,
                stoneWeight = 0.0,
                quantity = 1,
                location = GoldItemEntity.LOCATION_SAFE,
                status = GoldItemEntity.STATUS_AVAILABLE
            )
        )
        val inSaleId = db.inventoryDao().insertItem(
            sampleItem(
                barcode = "INV01-CART-LOCKED",
                title = "النگو قفل‌شده",
                location = GoldItemEntity.LOCATION_SAFE,
                status = GoldItemEntity.STATUS_IN_SALE
            )
        )
        val cartItem = InvoiceGoldItem(
            id = "cart-row-1",
            barcode = "INV01-CART-1",
            title = "دستبند کارتیه",
            goldType = GoldType.GOLD_18K,
            carat = 750,
            grossWeight = 5.0,
            stoneDeduction = 0.0,
            netWeight = 5.0,
            pricePerGram = 23_000_000L,
            finalPrice = 115_000_000L,
            count = 1
        )
        vm.setupNewInvoiceWithItems(
            items = listOf(cartItem),
            customerName = "مشتری سبد باز",
            customerPhone = "09121112233"
        )
        assertEquals(1, vm.uiState.value.invoiceGoldItems.size)

        // STATUS_IN_SALE must still be blocked
        val blockedLatch = CountDownLatch(1)
        val blockedRes = AtomicReference<LocationTransferResult?>()
        vm.updateInventoryItemLocation(inSaleId, GoldItemEntity.LOCATION_SHOWCASE) { res ->
            blockedRes.set(res)
            blockedLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(blockedLatch))
        assertFalse(blockedRes.get()!!.succeeded)

        // Active AVAILABLE item in draft invoiceGoldItems MUST be allowed to move
        val moveLatch = CountDownLatch(1)
        val moveRes = AtomicReference<LocationTransferResult?>()
        vm.updateInventoryItemLocation(itemId, GoldItemEntity.LOCATION_SHOWCASE) { res ->
            moveRes.set(res)
            moveLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(moveLatch))
        assertTrue(moveRes.get()!!.succeeded)
        assertEquals(listOf(itemId), moveRes.get()!!.movedIds)
        assertEquals(GoldItemEntity.LOCATION_SHOWCASE, db.inventoryDao().getItemById(itemId)!!.location)

        // Item remains in draft cart cleanly, and issuing invoice must preserve new SHOWCASE location
        assertEquals(1, vm.uiState.value.invoiceGoldItems.size)
        val invoiceLatch = CountDownLatch(1)
        val invoiceError = AtomicReference<String?>(null)
        vm.saveAndIssueInvoice(
            customerName = "مشتری سبد باز",
            customerPhone = "09121112233",
            itemTitle = "دستبند کارتیه",
            paymentMethod = "CASH",
            paidAmount = 115_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = { invoiceLatch.countDown() },
            onError = { msg ->
                invoiceError.set(msg)
                invoiceLatch.countDown()
            }
        )
        assertTrue(awaitLatchWithMainLooper(invoiceLatch, 15_000L))
        assertNull("Invoice issuance should succeed: ${invoiceError.get()}", invoiceError.get())

        val soldItem = db.inventoryDao().getItemById(itemId)!!
        assertEquals(GoldItemEntity.STATUS_SOLD, soldItem.status)
        assertEquals(
            "Issuing invoice must NOT overwrite new location with old SAFE snapshot",
            GoldItemEntity.LOCATION_SHOWCASE,
            soldItem.location
        )
    }

    @Test
    fun `batch location transfer handles mixed moved and no-op items and separates ids in result`() = runBlocking {
        val moved1 = db.inventoryDao().insertItem(sampleItem(barcode = "BATCH-M1", location = GoldItemEntity.LOCATION_SHOWCASE))
        val moved2 = db.inventoryDao().insertItem(sampleItem(barcode = "BATCH-M2", location = GoldItemEntity.LOCATION_WORKSHOP))
        val alreadySafe = db.inventoryDao().insertItem(sampleItem(barcode = "BATCH-NOOP", location = GoldItemEntity.LOCATION_SAFE))

        val vm = createTrackedViewModel()
        val latch = CountDownLatch(1)
        val resRef = AtomicReference<LocationTransferResult?>()
        vm.updateMultipleItemsLocation(listOf(moved1, alreadySafe, moved2), GoldItemEntity.LOCATION_SAFE) { res ->
            resRef.set(res)
            latch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch))

        val res = resRef.get()!!
        assertTrue(res.succeeded)
        assertEquals(listOf(moved1, moved2), res.movedIds)
        assertEquals(listOf(alreadySafe), res.alreadyAtTargetIds)
        assertTrue(res.blockedIds.isEmpty())
        assertTrue(res.missingIds.isEmpty())
        assertEquals(GoldItemEntity.LOCATION_SAFE, db.inventoryDao().getItemById(moved1)!!.location)
        assertEquals(GoldItemEntity.LOCATION_SAFE, db.inventoryDao().getItemById(moved2)!!.location)
        assertEquals(GoldItemEntity.LOCATION_SAFE, db.inventoryDao().getItemById(alreadySafe)!!.location)
    }

    @Test
    fun `batch location transfer all no-op succeeds with empty movedIds and without false transfer message`() = runBlocking {
        val a = db.inventoryDao().insertItem(sampleItem(barcode = "ALLNOOP-1", location = GoldItemEntity.LOCATION_SAFE))
        val b = db.inventoryDao().insertItem(sampleItem(barcode = "ALLNOOP-2", location = GoldItemEntity.LOCATION_SAFE))

        val vm = createTrackedViewModel()
        val emittedToasts = mutableListOf<String>()
        val toastJob = launch(Dispatchers.Main) {
            vm.toastEvents.take(1).collect { emittedToasts.add(it) }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val latch = CountDownLatch(1)
        val resRef = AtomicReference<LocationTransferResult?>()
        vm.updateMultipleItemsLocation(listOf(a, b), GoldItemEntity.LOCATION_SAFE) { res ->
            resRef.set(res)
            latch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch))
        toastJob.join()

        val res = resRef.get()!!
        assertTrue(res.succeeded)
        assertTrue(res.movedIds.isEmpty())
        assertEquals(listOf(a, b), res.alreadyAtTargetIds)
        assertFalse(res.message.contains("منتقل شدند"))
        assertFalse(emittedToasts.first().contains("منتقل شدند"))
    }

    @Test
    fun `batch location transfer rejects and rolls back all items when even one blocked or missing item exists among no-op items`() = runBlocking {
        val vm = createTrackedViewModel()
        assertTrue(vm.ensureDbCompatible())

        val validShowcase = db.inventoryDao().insertItem(sampleItem(barcode = "AON-1", location = GoldItemEntity.LOCATION_SHOWCASE))
        val validSafeNoop = db.inventoryDao().insertItem(sampleItem(barcode = "AON-2", location = GoldItemEntity.LOCATION_SAFE))
        val inactiveNoopAtSafe = db.inventoryDao().insertItem(
            sampleItem(barcode = "AON-BAD-INACT", location = GoldItemEntity.LOCATION_SAFE, isActive = false)
        )
        val inSaleShowcase = db.inventoryDao().insertItem(
            sampleItem(barcode = "AON-BAD-INSALE", location = GoldItemEntity.LOCATION_SHOWCASE, status = GoldItemEntity.STATUS_IN_SALE)
        )

        // Even if the blocked item happens to sit at target location (No-op location), ALL items including No-ops must be validated!
        val latch1 = CountDownLatch(1)
        val res1Ref = AtomicReference<LocationTransferResult?>()
        vm.updateMultipleItemsLocation(
            listOf(validShowcase, validSafeNoop, inactiveNoopAtSafe),
            GoldItemEntity.LOCATION_SAFE
        ) { res ->
            res1Ref.set(res)
            latch1.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch1))
        assertFalse(res1Ref.get()!!.succeeded)
        assertEquals(listOf(inactiveNoopAtSafe), res1Ref.get()!!.blockedIds)
        assertEquals(GoldItemEntity.LOCATION_SHOWCASE, db.inventoryDao().getItemById(validShowcase)!!.location)

        // Mixed with STATUS_IN_SALE and missing ID
        val latch2 = CountDownLatch(1)
        val res2Ref = AtomicReference<LocationTransferResult?>()
        vm.updateMultipleItemsLocation(
            listOf(validShowcase, inSaleShowcase, 888_777L),
            GoldItemEntity.LOCATION_SAFE
        ) { res ->
            res2Ref.set(res)
            latch2.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch2))
        assertFalse(res2Ref.get()!!.succeeded)
        assertEquals(listOf(inSaleShowcase), res2Ref.get()!!.blockedIds)
        assertEquals(listOf(888_777L), res2Ref.get()!!.missingIds)
        assertEquals(GoldItemEntity.LOCATION_SHOWCASE, db.inventoryDao().getItemById(validShowcase)!!.location)
    }

    @Test
    fun `batch location transfer supports over 500 items across chunks and rolls back chunk 0 if chunk 1 fails`() = runBlocking {
        val entities = (1..550).map { idx ->
            sampleItem(
                barcode = "CHUNK-ITEM-$idx",
                title = "قطعه $idx",
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        }
        val insertedIds = db.inventoryDao().insertItemsReturningIds(entities)
        assertEquals(550, insertedIds.size)

        val vm = createTrackedViewModel()

        // First: simulate chunk 1 failure after chunk 0 (500 rows) has already executed UPDATE inside transaction
        val observedChunks = mutableListOf<Int>()
        vm.onBeforeLocationChunkUpdateForTest = { chunkIdx, _ ->
            observedChunks.add(chunkIdx)
            if (chunkIdx == 1) {
                throw IllegalStateException("Simulated SQLite/IO failure on chunk 1")
            }
        }
        val failLatch = CountDownLatch(1)
        val failResRef = AtomicReference<LocationTransferResult?>()
        vm.updateMultipleItemsLocation(insertedIds, GoldItemEntity.LOCATION_SAFE) { res ->
            failResRef.set(res)
            failLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(failLatch, 15_000L))
        assertFalse(failResRef.get()!!.succeeded)
        assertEquals(listOf(0, 1), observedChunks)

        // Verify ALL 550 rows (including chunk 0's 500 rows!) rolled back cleanly to SHOWCASE
        val afterRollback = db.inventoryDao().getAllInventoryList()
        assertEquals(550, afterRollback.size)
        assertTrue(
            "Every single item including first 500-item chunk must roll back on chunk 1 failure",
            afterRollback.all { it.location == GoldItemEntity.LOCATION_SHOWCASE }
        )

        // Now clear test hook and execute full multi-chunk batch transfer -> all 550 move atomically
        vm.onBeforeLocationChunkUpdateForTest = null
        val okLatch = CountDownLatch(1)
        val okResRef = AtomicReference<LocationTransferResult?>()
        vm.updateMultipleItemsLocation(insertedIds, GoldItemEntity.LOCATION_SAFE) { res ->
            okResRef.set(res)
            okLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(okLatch, 15_000L))
        val okRes = okResRef.get()!!
        assertTrue(okRes.succeeded)
        assertEquals(550, okRes.movedIds.size)
        assertTrue(db.inventoryDao().getAllInventoryList().all { it.location == GoldItemEntity.LOCATION_SAFE })
    }

    @Test
    fun `location transfer callback runs on Main after financialMutex unlocks and callback exception does not roll back DB`() = runBlocking {
        val id = db.inventoryDao().insertItem(
            sampleItem(barcode = "CB-SAFETY-1", location = GoldItemEntity.LOCATION_SHOWCASE)
        )
        val vm = createTrackedViewModel()
        val ranOnMain = AtomicBoolean(false)
        val mutexWasUnlocked = AtomicBoolean(false)
        val emittedToast = AtomicReference<String?>(null)
        val toastCollected = CompletableDeferred<Unit>()
        val toastJob = launch(Dispatchers.Main) {
            vm.toastEvents.take(1).collect { msg ->
                emittedToast.set(msg)
                toastCollected.complete(Unit)
            }
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val cbLatch = CountDownLatch(1)
        vm.updateInventoryItemLocation(id, GoldItemEntity.LOCATION_WORKSHOP) { res ->
            ranOnMain.set(Looper.myLooper() == Looper.getMainLooper())
            mutexWasUnlocked.set(!vm.isFinancialMutexLockedForTest())
            cbLatch.countDown()
            assertTrue(res.succeeded)
            throw RuntimeException("Simulated UI callback exception after DB commit")
        }

        assertTrue(awaitLatchWithMainLooper(cbLatch))
        toastJob.join()

        assertTrue("onResult must execute on Main thread", ranOnMain.get())
        assertTrue("financialMutex must be released BEFORE onResult runs", mutexWasUnlocked.get())
        assertEquals(
            "Committed DB location must remain valid despite UI callback exception",
            GoldItemEntity.LOCATION_WORKSHOP,
            db.inventoryDao().getItemById(id)!!.location
        )
        assertNotNull(emittedToast.get())
    }

    @Test
    fun `applyStocktakingBatchMoveResult ignores stale sessions after filter reset or dispose and removes only movedIds on success`() {
        val item1 = sampleItem(barcode = "ST-1", location = GoldItemEntity.LOCATION_SHOWCASE).copy(id = 101L)
        val item2 = sampleItem(barcode = "ST-2", location = GoldItemEntity.LOCATION_SHOWCASE).copy(id = 102L)
        val itemAlreadySafe = sampleItem(barcode = "ST-3", location = GoldItemEntity.LOCATION_SAFE).copy(id = 103L)

        val scannedIds = mutableListOf(101L, 102L, 103L)
        val scannedSerials = mutableMapOf<Long, List<String>>(101L to listOf("ST-1"), 102L to listOf("ST-2"))
        val scannedCounts = mutableMapOf<Long, Int>(101L to 1, 102L to 1, 103L to 1)
        val scannedMap = mutableMapOf("ST-1" to 1, "ST-2" to 1, "ST-3" to 1)
        var revision = 0
        var isMoving = true
        var feedback = ""
        var feedbackColor = Color.Transparent
        var dialogOpen = true

        // 1. Stale session (filter switched or reset bumped currentSession from 1 -> 2): callback MUST be ignored completely!
        val appliedStaleSession = applyStocktakingBatchMoveResult(
            isDialogActive = true,
            requestSession = 1,
            currentSession = 2,
            requestAuditLocation = GoldItemEntity.LOCATION_SHOWCASE,
            requestDestLocation = GoldItemEntity.LOCATION_SAFE,
            moveTargetsSnapshot = listOf(item1, item2),
            result = LocationTransferResult(
                succeeded = true,
                targetLocation = GoldItemEntity.LOCATION_SAFE,
                movedIds = listOf(101L, 102L)
            ),
            scannedItemIds = scannedIds,
            scannedSerialKeys = scannedSerials,
            scannedNonSerialCounts = scannedCounts,
            scannedMap = scannedMap,
            onIncrementScanRevision = { revision++ },
            onSetBatchMoving = { isMoving = it },
            onSetFeedback = { m, c -> feedback = m; feedbackColor = c },
            onCloseBatchMoveDialog = { dialogOpen = false }
        )
        assertFalse(appliedStaleSession)
        assertEquals(listOf(101L, 102L, 103L), scannedIds)
        assertEquals(0, revision)
        assertEquals("", feedback)
        assertTrue(dialogOpen)

        // 2. Disposed dialog: callback MUST be ignored!
        val appliedDisposed = applyStocktakingBatchMoveResult(
            isDialogActive = false,
            requestSession = 2,
            currentSession = 2,
            requestAuditLocation = GoldItemEntity.LOCATION_SHOWCASE,
            requestDestLocation = GoldItemEntity.LOCATION_SAFE,
            moveTargetsSnapshot = listOf(item1),
            result = LocationTransferResult(succeeded = true, targetLocation = GoldItemEntity.LOCATION_SAFE, movedIds = listOf(101L)),
            scannedItemIds = scannedIds,
            scannedSerialKeys = scannedSerials,
            scannedNonSerialCounts = scannedCounts,
            scannedMap = scannedMap,
            onIncrementScanRevision = { revision++ },
            onSetBatchMoving = { isMoving = it },
            onSetFeedback = { m, c -> feedback = m; feedbackColor = c },
            onCloseBatchMoveDialog = { dialogOpen = false }
        )
        assertFalse(appliedDisposed)
        assertEquals(listOf(101L, 102L, 103L), scannedIds)

        // 3. Matching session with failure -> keeps all counted items and shows error feedback
        val appliedFailure = applyStocktakingBatchMoveResult(
            isDialogActive = true,
            requestSession = 2,
            currentSession = 2,
            requestAuditLocation = GoldItemEntity.LOCATION_SHOWCASE,
            requestDestLocation = GoldItemEntity.LOCATION_SAFE,
            moveTargetsSnapshot = listOf(item1, item2),
            result = LocationTransferResult(
                succeeded = false,
                targetLocation = GoldItemEntity.LOCATION_SAFE,
                blockedIds = listOf(102L),
                message = "⛔ خطا در انتقال"
            ),
            scannedItemIds = scannedIds,
            scannedSerialKeys = scannedSerials,
            scannedNonSerialCounts = scannedCounts,
            scannedMap = scannedMap,
            onIncrementScanRevision = { revision++ },
            onSetBatchMoving = { isMoving = it },
            onSetFeedback = { m, c -> feedback = m; feedbackColor = c },
            onCloseBatchMoveDialog = { dialogOpen = false }
        )
        assertTrue(appliedFailure)
        assertFalse(isMoving)
        assertFalse(dialogOpen)
        assertEquals(listOf(101L, 102L, 103L), scannedIds)
        assertEquals("⛔ خطا در انتقال", feedback)

        // 4. Matching session with mixed movedIds (101) + alreadyAtTarget (103) -> removes ONLY movedIds (101)
        dialogOpen = true
        isMoving = true
        val appliedSuccess = applyStocktakingBatchMoveResult(
            isDialogActive = true,
            requestSession = 2,
            currentSession = 2,
            requestAuditLocation = GoldItemEntity.LOCATION_SHOWCASE,
            requestDestLocation = GoldItemEntity.LOCATION_SAFE,
            moveTargetsSnapshot = listOf(item1, itemAlreadySafe),
            result = LocationTransferResult(
                succeeded = true,
                targetLocation = GoldItemEntity.LOCATION_SAFE,
                movedIds = listOf(101L),
                alreadyAtTargetIds = listOf(103L)
            ),
            scannedItemIds = scannedIds,
            scannedSerialKeys = scannedSerials,
            scannedNonSerialCounts = scannedCounts,
            scannedMap = scannedMap,
            onIncrementScanRevision = { revision++ },
            onSetBatchMoving = { isMoving = it },
            onSetFeedback = { m, c -> feedback = m; feedbackColor = c },
            onCloseBatchMoveDialog = { dialogOpen = false }
        )
        assertTrue(appliedSuccess)
        assertEquals(listOf(102L, 103L), scannedIds)
        assertFalse(scannedMap.containsKey("ST-1"))
        assertTrue(scannedMap.containsKey("ST-2"))
        assertTrue(scannedMap.containsKey("ST-3"))
        assertEquals(1, revision)
        assertTrue(feedback.contains("منتقل شد"))
    }

    @Test
    fun `StocktakingAuditDialog UI disables confirm while in-flight, preserves counts on failure, updates after commit, and persists DB if dismissed mid-flight`() {
        val (id1, id2) = runBlocking {
            val firstId = db.inventoryDao().insertItem(
                sampleItem(
                    barcode = "AUDIT-UI-1",
                    title = "دستبند انبارگردانی ۱",
                    location = GoldItemEntity.LOCATION_SHOWCASE
                )
            )
            val secondId = db.inventoryDao().insertItem(
                sampleItem(
                    barcode = "AUDIT-UI-2",
                    title = "دستبند انبارگردانی ۲",
                    location = GoldItemEntity.LOCATION_SHOWCASE
                )
            )
            firstId to secondId
        }
        val vm = createTrackedViewModel()
        var showAudit by mutableStateOf(true)

        val enteredTransferLatch = AtomicReference(CountDownLatch(1))
        val releaseTransferLatch = AtomicReference(CountDownLatch(1))
        var shouldFailChunk = true

        vm.onBeforeLocationChunkUpdateForTest = { _, _ ->
            enteredTransferLatch.get().countDown()
            releaseTransferLatch.get().await(5, TimeUnit.SECONDS)
            if (shouldFailChunk) {
                throw IllegalStateException("Simulated DB failure in Stocktaking UI test")
            }
        }

        composeTestRule.setContent {
            val allInventoryState by vm.inventoryFlow.collectAsState(initial = emptyList())
            MyApplicationTheme(darkTheme = false) {
                CompositionLocalProvider(LocalExternalBarcodeManager provides vm.externalBarcodeManager) {
                    if (showAudit) {
                        StocktakingAuditDialog(
                            viewModel = vm,
                            allInventory = allInventoryState,
                            onDismiss = { showAudit = false }
                        )
                    }
                }
            }
        }

        composeTestRule.waitUntil(5000L) {
            runCatching {
                composeTestRule.onNodeWithText("دستبند انبارگردانی ۱", substring = true).assertIsDisplayed()
            }.isSuccess
        }

        // Filter to ویترین so moving to گاوصندوق removes moved items only after commit
        composeTestRule.onNodeWithText("ویترین (۲)").performClick()
        composeTestRule.waitForIdle()

        // Count first item via manual input
        composeTestRule.onNodeWithText("اسکن با بارکدخوان فیزیکی", substring = true).performTextInput("AUDIT-UI-1")
        composeTestRule.onNodeWithContentDescription("ثبت").performClick()
        composeTestRule.waitForIdle()

        // 1) Open batch move dialog and confirm while DB call is blocked in-flight -> must show loading & disabled confirm button
        composeTestRule.onNodeWithTag("stocktaking_batch_move_open_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("stocktaking_batch_move_confirm_button").performClick()

        assertTrue(enteredTransferLatch.get().await(5, TimeUnit.SECONDS))
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("stocktaking_batch_move_confirm_button").assertIsNotEnabled()
        composeTestRule.onNodeWithText("در حال انتقال...").assertIsDisplayed()
        composeTestRule.onNodeWithText("منتقل شد", substring = true).assertDoesNotExist()

        // Release transfer to FAIL -> error banner shown, counted item preserved, DB unchanged
        releaseTransferLatch.get().countDown()
        composeTestRule.waitUntil(5000L) {
            runCatching {
                composeTestRule.onNodeWithTag("stocktaking_feedback_banner").assertIsDisplayed()
                composeTestRule.onNodeWithTag("stocktaking_batch_move_open_button").assertIsEnabled()
            }.isSuccess
        }
        assertEquals(GoldItemEntity.LOCATION_SHOWCASE, runBlocking { db.inventoryDao().getItemById(id1)!!.location })

        // 2) Retry transfer and let it SUCCEED while dialog stays open -> item 1 moves, banner confirms, movable list empties
        enteredTransferLatch.set(CountDownLatch(1))
        releaseTransferLatch.set(CountDownLatch(1))
        shouldFailChunk = false
        composeTestRule.onNodeWithTag("stocktaking_batch_move_open_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("stocktaking_batch_move_confirm_button").performClick()
        assertTrue(enteredTransferLatch.get().await(5, TimeUnit.SECONDS))
        releaseTransferLatch.get().countDown()

        composeTestRule.waitUntil(5000L) {
            runBlocking { db.inventoryDao().getItemById(id1)!!.location } == GoldItemEntity.LOCATION_SAFE &&
                runCatching {
                    composeTestRule.onNodeWithText("منتقل شد", substring = true).assertIsDisplayed()
                }.isSuccess
        }
        composeTestRule.onNodeWithTag("stocktaking_batch_move_open_button").assertIsNotEnabled()

        // 3) Count item 2, start move, dismiss StocktakingAuditDialog BEFORE commit finishes -> DB must still commit cleanly!
        composeTestRule.onNodeWithText("اسکن با بارکدخوان فیزیکی", substring = true).performTextInput("AUDIT-UI-2")
        composeTestRule.onNodeWithContentDescription("ثبت").performClick()
        composeTestRule.waitForIdle()

        enteredTransferLatch.set(CountDownLatch(1))
        releaseTransferLatch.set(CountDownLatch(1))
        composeTestRule.onNodeWithTag("stocktaking_batch_move_open_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("stocktaking_batch_move_confirm_button").performClick()
        assertTrue(enteredTransferLatch.get().await(5, TimeUnit.SECONDS))

        composeTestRule.runOnUiThread {
            showAudit = false
        }
        composeTestRule.waitForIdle()

        releaseTransferLatch.get().countDown()
        val dbCommittedDeadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < dbCommittedDeadline &&
            runBlocking { db.inventoryDao().getItemById(id2)!!.location } != GoldItemEntity.LOCATION_SAFE
        ) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(GoldItemEntity.LOCATION_SAFE, runBlocking { db.inventoryDao().getItemById(id2)!!.location })
    }

    @Test
    fun `stale EditBatchPartDialog save after concurrent location transfer preserves new DB location and saves weight and notes`() {
        val initialBatch = runBlocking {
            val id = db.inventoryDao().insertItem(
                sampleItem(
                    barcode = "STALE-EDIT-1",
                    title = "دستبند تست ویرایش",
                    weight = 4.0,
                    stoneWeight = 0.0,
                    location = GoldItemEntity.LOCATION_SHOWCASE,
                    notes = "اجرت خرید: 5% | یادداشت قدیم"
                )
            )
            db.inventoryDao().getItemById(id)!!
        }
        val vm = createTrackedViewModel()
        val updateResultRef = AtomicReference<InventoryItemUpdateResult?>()
        val updateLatch = AtomicReference(CountDownLatch(1))

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                EditBatchPartDialog(
                    batch = initialBatch,
                    batchIndex = 1,
                    onDismiss = {},
                    onSave = { updated -> vm.updateInventoryItem(updated) },
                    onSaveWithInitialLocation = { updated, initialLoc ->
                        vm.updateInventoryItem(updated, initialLocation = initialLoc) { res ->
                            updateResultRef.set(res)
                            updateLatch.get().countDown()
                        }
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // While EditBatchPartDialog is open with stale initialBatch (SHOWCASE), transfer item to SAFE
        val transferLatch = CountDownLatch(1)
        val transferResultRef = AtomicReference<LocationTransferResult?>()
        vm.updateInventoryItemLocation(initialBatch.id, GoldItemEntity.LOCATION_SAFE) { res ->
            transferResultRef.set(res)
            transferLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(transferLatch))
        assertTrue(transferResultRef.get()!!.succeeded)

        // User edits weight (4.0 -> 6.25) and purchase wage note WITHOUT touching location chip
        val weightField = composeTestRule.onNode(
            hasSetTextAction() and hasAnyAncestor(hasTestTag("input_${"وزن کل (گرم) *".take(6)}"))
        )
        val purchaseWageField = composeTestRule.onNode(
            hasSetTextAction() and hasAnyAncestor(hasTestTag("input_${"اجرت ساخت خرید".take(6)}"))
        )
        weightField.performScrollTo()
        weightField.performTextClearance()
        weightField.performTextInput("6.25")
        purchaseWageField.performScrollTo()
        purchaseWageField.performTextClearance()
        purchaseWageField.performTextInput("9")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("edit_batch_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_batch_confirm_save_button").performClick()

        assertTrue(awaitLatchWithMainLooper(updateLatch.get()))
        val updateRes = updateResultRef.get()!!
        assertTrue(updateRes.succeeded)
        assertFalse(updateRes.isLocationConflict)
        assertEquals(GoldItemEntity.LOCATION_SAFE, updateRes.resolvedLocation)

        val persisted = runBlocking { db.inventoryDao().getItemById(initialBatch.id)!! }
        assertEquals(GoldItemEntity.LOCATION_SAFE, persisted.location)
        assertEquals(6.25, persisted.weight, 0.001)
        assertEquals(6.25, persisted.netWeight, 0.001)
        assertTrue(persisted.notes.contains("اجرت خرید: 9%"))
        assertTrue(persisted.notes.contains("یادداشت قدیم"))
    }

    @Test
    fun `intentional location change from EditBatchPartDialog succeeds when DB location was not changed concurrently`() {
        val initialBatch = runBlocking {
            val id = db.inventoryDao().insertItem(
                sampleItem(
                    barcode = "INTENT-EDIT-1",
                    title = "مدال انتخاب موقعیت",
                    weight = 3.5,
                    stoneWeight = 0.0,
                    location = GoldItemEntity.LOCATION_SHOWCASE
                )
            )
            db.inventoryDao().getItemById(id)!!
        }
        val vm = createTrackedViewModel()
        val updateResultRef = AtomicReference<InventoryItemUpdateResult?>()
        val updateLatch = CountDownLatch(1)

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                EditBatchPartDialog(
                    batch = initialBatch,
                    batchIndex = 1,
                    onDismiss = {},
                    onSave = { updated -> vm.updateInventoryItem(updated) },
                    onSaveWithInitialLocation = { updated, initialLoc ->
                        vm.updateInventoryItem(updated, initialLocation = initialLoc) { res ->
                            updateResultRef.set(res)
                            updateLatch.countDown()
                        }
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // User intentionally selects کارگاه and changes weight 3.5 -> 5.5
        composeTestRule.onNodeWithTag("edit_batch_location_chip_${GoldItemEntity.LOCATION_WORKSHOP}")
            .performScrollTo()
            .performClick()
        val weightField = composeTestRule.onNode(
            hasSetTextAction() and hasAnyAncestor(hasTestTag("input_${"وزن کل (گرم) *".take(6)}"))
        )
        weightField.performScrollTo()
        weightField.performTextClearance()
        weightField.performTextInput("5.5")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("edit_batch_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("edit_batch_confirm_save_button").performClick()

        assertTrue(awaitLatchWithMainLooper(updateLatch))
        val updateRes = updateResultRef.get()!!
        assertTrue(updateRes.succeeded)
        assertFalse(updateRes.isLocationConflict)
        assertEquals(GoldItemEntity.LOCATION_WORKSHOP, updateRes.resolvedLocation)

        val persisted = runBlocking { db.inventoryDao().getItemById(initialBatch.id)!! }
        assertEquals(GoldItemEntity.LOCATION_WORKSHOP, persisted.location)
        assertEquals(5.5, persisted.weight, 0.001)
    }

    @Test
    fun `concurrent location change in form and DB triggers conflict detection inside financialMutex without silent overwrite`() = runBlocking {
        val id = db.inventoryDao().insertItem(
            sampleItem(
                barcode = "CONFLICT-EDIT-1",
                title = "انگشتر تعارض موقعیت",
                weight = 4.25,
                stoneWeight = 0.25,
                location = GoldItemEntity.LOCATION_SHOWCASE,
                notes = "یادداشت اصلی"
            )
        )
        val staleFormSnapshot = db.inventoryDao().getItemById(id)!!
        val vm = createTrackedViewModel()

        // Concurrent transfer moves DB location from SHOWCASE -> SAFE
        val transferLatch = CountDownLatch(1)
        vm.updateInventoryItemLocation(id, GoldItemEntity.LOCATION_SAFE) {
            transferLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(transferLatch))
        assertEquals(GoldItemEntity.LOCATION_SAFE, db.inventoryDao().getItemById(id)!!.location)

        // Meanwhile user modified form location from SHOWCASE -> WORKSHOP along with weight & notes
        val enteredHook = CountDownLatch(1)
        val releaseHook = CountDownLatch(1)
        var mutexHeldDuringComparison = false
        vm.onBeforeInventoryItemUpdateForTest = { targetId ->
            if (targetId == id) {
                mutexHeldDuringComparison = vm.isFinancialMutexLockedForTest()
                enteredHook.countDown()
                releaseHook.await(5, TimeUnit.SECONDS)
            }
        }

        val conflictResRef = AtomicReference<InventoryItemUpdateResult?>()
        val conflictLatch = CountDownLatch(1)
        val toastCollected = CompletableDeferred<String>()
        val toastJob = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.toastEvents.take(1).collect { msg -> toastCollected.complete(msg) }
        }

        vm.updateInventoryItem(
            item = staleFormSnapshot.copy(
                location = GoldItemEntity.LOCATION_WORKSHOP,
                weight = 9.0,
                netWeight = 8.75,
                notes = "تغییر همزمان"
            ),
            initialLocation = GoldItemEntity.LOCATION_SHOWCASE
        ) { res ->
            conflictResRef.set(res)
            conflictLatch.countDown()
        }

        assertTrue(enteredHook.await(5, TimeUnit.SECONDS))
        assertTrue(mutexHeldDuringComparison)
        releaseHook.countDown()

        assertTrue(awaitLatchWithMainLooper(conflictLatch))
        val res = conflictResRef.get()!!
        assertFalse(res.succeeded)
        assertTrue(res.isLocationConflict)
        assertEquals(GoldItemEntity.LOCATION_SAFE, res.resolvedLocation)
        assertTrue(res.message.contains("تعارض"))

        val toastMsg = kotlinx.coroutines.withTimeout(5_000L) { toastCollected.await() }
        toastJob.cancel()
        assertTrue(toastMsg.contains("تعارض"))

        // DB state must remain completely untouched (location = SAFE, original weight/notes preserved)
        val after = db.inventoryDao().getItemById(id)!!
        assertEquals(GoldItemEntity.LOCATION_SAFE, after.location)
        assertEquals(4.25, after.weight, 0.001)
        assertEquals("یادداشت اصلی", after.notes)
        assertFalse(vm.isFinancialMutexLockedForTest())
    }

    @Test
    fun `real coroutine cancellation mid-batch rolls back chunk 0 updates and releases financialMutex`() = runBlocking {
        val ids = (1..650).map { idx ->
            db.inventoryDao().insertItem(
                sampleItem(
                    barcode = "CANCEL-CHUNK-$idx",
                    title = "قطعه لغو #$idx",
                    location = GoldItemEntity.LOCATION_SHOWCASE
                )
            )
        }
        val vm = createTrackedViewModel()
        assertTrue(vm.ensureDbCompatible())
        val chunk1Reached = CountDownLatch(1)
        val releaseChunk1 = CountDownLatch(1)
        vm.onBeforeLocationChunkUpdateForTest = { chunkIndex, _ ->
            if (chunkIndex == 1) {
                chunk1Reached.countDown()
                releaseChunk1.await(5, TimeUnit.SECONDS)
            }
        }

        val callbackInvoked = AtomicBoolean(false)
        vm.updateMultipleItemsLocation(ids, GoldItemEntity.LOCATION_SAFE) {
            callbackInvoked.set(true)
        }

        // Wait until chunk 0 (500 rows) has executed inside SQLite transaction and paused before chunk 1
        assertTrue(chunk1Reached.await(10, TimeUnit.SECONDS))
        assertTrue(vm.isFinancialMutexLockedForTest())

        val transferJob = vm.lastBatchTransferJobForTest
        assertNotNull(transferJob)
        transferJob!!.cancel()
        releaseChunk1.countDown()
        transferJob.join()

        assertTrue(transferJob.isCancelled)
        assertFalse(callbackInvoked.get())

        // Verify financialMutex was released cleanly (cannot deadlock even if postReadyRecoveryJob briefly touches it)
        vm.onBeforeLocationChunkUpdateForTest = null
        val acquiredAfterCancel = kotlinx.coroutines.withTimeout(5_000L) {
            vm.runWithFinancialMutexForTest { true }
        }
        assertTrue(acquiredAfterCancel)
        assertFalse(vm.isFinancialMutexLockedForTest())

        // Verify full rollback of all 650 rows (including first 500 in chunk 0)
        val locationsAfterCancel = db.inventoryDao().getLocationSnapshotsByIds(ids.take(500)) +
            db.inventoryDao().getLocationSnapshotsByIds(ids.drop(500))
        assertEquals(650, locationsAfterCancel.size)
        assertTrue(locationsAfterCancel.all { it.location == GoldItemEntity.LOCATION_SHOWCASE })

        val followUpLatch = CountDownLatch(1)
        val followUpRef = AtomicReference<LocationTransferResult?>()
        vm.updateInventoryItemLocation(ids.first(), GoldItemEntity.LOCATION_WORKSHOP) { res ->
            followUpRef.set(res)
            followUpLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(followUpLatch))
        assertTrue(followUpRef.get()!!.succeeded)
        assertEquals(GoldItemEntity.LOCATION_WORKSHOP, db.inventoryDao().getItemById(ids.first())!!.location)
    }

    @Test
    fun `file-backed Room reopen simulation after rollback preserves original pre-rollback locations on disk`() = runBlocking {
        // Simulation test for Room persistence across close/reopen of the SQLite DB file (not physical power-loss proof)
        val ids = (1..600).map { idx ->
            db.inventoryDao().insertItem(
                sampleItem(
                    barcode = "REOPEN-RB-$idx",
                    location = GoldItemEntity.LOCATION_SHOWCASE
                )
            )
        }
        val vm = createTrackedViewModel()
        vm.onBeforeLocationChunkUpdateForTest = { chunkIndex, _ ->
            if (chunkIndex == 1) {
                throw IllegalStateException("Forced chunk #1 abort before commit")
            }
        }

        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<LocationTransferResult?>()
        vm.updateMultipleItemsLocation(ids, GoldItemEntity.LOCATION_SAFE) { res ->
            resultRef.set(res)
            latch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch))
        assertFalse(resultRef.get()!!.succeeded)

        // Close ViewModel & file-backed Room instance WITHOUT deleting the SQLite file, then reopen from disk
        clearViewModel(vm)
        createdViewModels.remove(vm)
        resetAppDatabaseSingleton()
        db = AppDatabase.getInstance(app)

        val reopenedSnapshots = ids.chunked(500).flatMap { db.inventoryDao().getLocationSnapshotsByIds(it) }
        assertEquals(600, reopenedSnapshots.size)
        assertTrue(reopenedSnapshots.all { it.location == GoldItemEntity.LOCATION_SHOWCASE })
    }

    @Test
    fun `file-backed Room reopen simulation after commit preserves all transferred locations on disk`() = runBlocking {
        // Simulation test for Room persistence across close/reopen of the SQLite DB file after successful commit
        val ids = (1..650).map { idx ->
            db.inventoryDao().insertItem(
                sampleItem(
                    barcode = "REOPEN-CM-$idx",
                    location = GoldItemEntity.LOCATION_SHOWCASE
                )
            )
        }
        val vm = createTrackedViewModel()
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<LocationTransferResult?>()
        vm.updateMultipleItemsLocation(ids, GoldItemEntity.LOCATION_SAFE) { res ->
            resultRef.set(res)
            latch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(latch, timeoutMs = 15_000L))
        val res = resultRef.get()!!
        assertTrue(res.succeeded)
        assertEquals(650, res.movedIds.size)

        // Close ViewModel & file-backed Room instance WITHOUT deleting the SQLite file, then reopen from disk
        clearViewModel(vm)
        createdViewModels.remove(vm)
        resetAppDatabaseSingleton()
        db = AppDatabase.getInstance(app)

        val reopenedSnapshots = ids.chunked(500).flatMap { db.inventoryDao().getLocationSnapshotsByIds(it) }
        assertEquals(650, reopenedSnapshots.size)
        assertTrue(reopenedSnapshots.all { it.location == GoldItemEntity.LOCATION_SAFE })
    }

    @Test
    fun `concurrent location change to same destination in form and DB succeeds without conflict and saves other edits`() = runBlocking {
        val id = db.inventoryDao().insertItem(
            sampleItem(
                barcode = "SAME-DEST-EDIT-1",
                title = "انگشتر مقصد مشترک",
                weight = 4.25,
                stoneWeight = 0.25,
                location = GoldItemEntity.LOCATION_SHOWCASE,
                notes = "یادداشت اولیه"
            )
        )
        val staleFormSnapshot = db.inventoryDao().getItemById(id)!!
        val vm = createTrackedViewModel()

        // Concurrent transfer moves DB location from SHOWCASE -> SAFE
        val transferLatch = CountDownLatch(1)
        val transferResRef = AtomicReference<LocationTransferResult?>()
        vm.updateInventoryItemLocation(id, GoldItemEntity.LOCATION_SAFE) { res ->
            transferResRef.set(res)
            transferLatch.countDown()
        }
        assertTrue(awaitLatchWithMainLooper(transferLatch))
        assertTrue(transferResRef.get()!!.succeeded)
        assertEquals(GoldItemEntity.LOCATION_SAFE, db.inventoryDao().getItemById(id)!!.location)

        // Meanwhile user also changed location in stale form from SHOWCASE -> SAFE along with weight & notes
        val updateResRef = AtomicReference<InventoryItemUpdateResult?>()
        val updateLatch = CountDownLatch(1)
        val toastCollected = CompletableDeferred<String>()
        val toastJob = launch(start = CoroutineStart.UNDISPATCHED) {
            vm.toastEvents.take(1).collect { msg -> toastCollected.complete(msg) }
        }

        vm.updateInventoryItem(
            item = staleFormSnapshot.copy(
                location = GoldItemEntity.LOCATION_SAFE,
                weight = 7.5,
                stoneWeight = 0.5,
                netWeight = 7.0,
                notes = "یادداشت جدید با مقصد مشترک"
            ),
            initialLocation = GoldItemEntity.LOCATION_SHOWCASE
        ) { res ->
            updateResRef.set(res)
            updateLatch.countDown()
        }

        assertTrue(awaitLatchWithMainLooper(updateLatch))
        val res = updateResRef.get()!!
        assertTrue(res.succeeded)
        assertFalse(res.isLocationConflict)
        assertEquals(GoldItemEntity.LOCATION_SAFE, res.resolvedLocation)
        assertFalse(res.message.contains("تعارض"))

        val toastMsg = kotlinx.coroutines.withTimeout(5_000L) { toastCollected.await() }
        toastJob.cancel()
        assertFalse(toastMsg.contains("تعارض"))

        val persisted = db.inventoryDao().getItemById(id)!!
        assertEquals(GoldItemEntity.LOCATION_SAFE, persisted.location)
        assertEquals(7.5, persisted.weight, 0.001)
        assertEquals(0.5, persisted.stoneWeight, 0.001)
        assertEquals(7.0, persisted.netWeight, 0.001)
        assertEquals("یادداشت جدید با مقصد مشترک", persisted.notes)
        assertFalse(vm.isFinancialMutexLockedForTest())
    }

    private fun awaitLatchWithoutSleep(latch: CountDownLatch, timeoutMs: Long = 30_000L): Boolean {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (latch.count > 0 && System.nanoTime() < deadlineNs) {
            mainShadow.idle()
            Thread.onSpinWait()
        }
        mainShadow.idle()
        return latch.count == 0L
    }

    private fun computeStatsMs(samplesNs: List<Long>): Triple<Double, Double, Double> {
        val sortedMs = samplesNs.sorted().map { it / 1_000_000.0 }
        val minMs = sortedMs.first()
        val maxMs = sortedMs.last()
        val n = sortedMs.size
        val medianMs = if (n % 2 == 1) {
            sortedMs[n / 2]
        } else {
            (sortedMs[n / 2 - 1] + sortedMs[n / 2]) / 2.0
        }
        return Triple(minMs, medianMs, maxMs)
    }

    @Test
    fun `benchmark batch location transfer for 10, 100 and 1000 records`() = runBlocking {
        val vm = createTrackedViewModel()
        assertTrue(vm.ensureDbCompatible())

        val warmupRuns = 2
        val measuredRuns = 10

        for (batchSize in listOf(10, 100, 1000)) {
            // Prepare DB records completely outside timed iterations
            clearDatabase()
            val ids = (1..batchSize).map { idx ->
                db.inventoryDao().insertItem(
                    sampleItem(
                        barcode = "BENCH-$batchSize-$idx",
                        location = GoldItemEntity.LOCATION_SHOWCASE
                    )
                )
            }

            val txSamplesNs = mutableListOf<Long>()
            val callbackSamplesNs = mutableListOf<Long>()
            val latestTxDurationNs = java.util.concurrent.atomic.AtomicLong(-1L)
            vm.onBatchTransferTxDurationForTest = { txNs ->
                latestTxDurationNs.set(txNs)
            }

            var currentLocation = GoldItemEntity.LOCATION_SHOWCASE
            val totalRuns = warmupRuns + measuredRuns
            for (runIndex in 0 until totalRuns) {
                val targetLocation = if (currentLocation == GoldItemEntity.LOCATION_SHOWCASE) {
                    GoldItemEntity.LOCATION_SAFE
                } else {
                    GoldItemEntity.LOCATION_SHOWCASE
                }

                latestTxDurationNs.set(-1L)
                val latch = CountDownLatch(1)
                val resultRef = AtomicReference<LocationTransferResult?>()
                val callbackEndNs = java.util.concurrent.atomic.AtomicLong(0L)

                val startNs = System.nanoTime()
                vm.updateMultipleItemsLocation(ids, targetLocation) { res ->
                    val endNs = System.nanoTime()
                    callbackEndNs.set(endNs)
                    resultRef.set(res)
                    latch.countDown()
                }
                assertTrue(
                    "Timeout on benchmark batchSize=$batchSize run=$runIndex",
                    awaitLatchWithoutSleep(latch, timeoutMs = 30_000L)
                )

                val res = resultRef.get()!!
                assertTrue(res.succeeded)
                assertEquals(batchSize, res.movedIds.size)
                assertTrue("Benchmark iteration must not be No-op", res.alreadyAtTargetIds.isEmpty())

                val txNs = latestTxDurationNs.get()
                assertTrue("DB transaction duration must be captured", txNs > 0L)
                val cbNs = callbackEndNs.get() - startNs
                assertTrue("Callback end-to-end duration must be positive", cbNs > 0L)

                if (runIndex >= warmupRuns) {
                    txSamplesNs.add(txNs)
                    callbackSamplesNs.add(cbNs)
                }
                currentLocation = targetLocation
            }
            vm.onBatchTransferTxDurationForTest = null

            assertEquals(measuredRuns, txSamplesNs.size)
            assertEquals(measuredRuns, callbackSamplesNs.size)

            val (txMin, txMed, txMax) = computeStatsMs(txSamplesNs)
            val (cbMin, cbMed, cbMax) = computeStatsMs(callbackSamplesNs)
            println(
                String.format(
                    java.util.Locale.US,
                    "INV01_BENCHMARK records=%d warmup=%d runs=%d tx_min_ms=%.3f tx_median_ms=%.3f tx_max_ms=%.3f cb_min_ms=%.3f cb_median_ms=%.3f cb_max_ms=%.3f",
                    batchSize, warmupRuns, measuredRuns, txMin, txMed, txMax, cbMin, cbMed, cbMax
                )
            )
        }
    }
}
