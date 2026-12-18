package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.backup.ZipBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryEventActorRef
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.RefundPaymentSource
import com.example.data.model.RefundReceipt
import com.example.data.util.InventoryHistoryFilterCategory
import com.example.data.util.InventoryHistoryUtil
import com.example.ui.components.InventoryGlobalHistoryDialogContent
import com.example.ui.components.InventoryPartHistoryDialogContent
import com.example.ui.components.ReturnDispositionScenario
import com.example.ui.components.SplitIngotSpec
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.InventoryItemUpdateResult
import com.example.ui.viewmodel.LocationTransferResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ZarNegarInventoryHistoryTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val createdViewModels = mutableListOf<GoldCalculatorViewModel>()

    private fun createViewModel(): GoldCalculatorViewModel {
        val vm = GoldCalculatorViewModel(app)
        createdViewModels.add(vm)
        return vm
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        try {
            vm.onAppForegroundChanged(false)
        } catch (_: Exception) {
        }
        try {
            val m = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("clear\$lifecycle_viewmodel_release")
            m.isAccessible = true
            m.invoke(vm)
        } catch (_: Exception) {
            try {
                val m = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("clear")
                m.isAccessible = true
                m.invoke(vm)
            } catch (_: Exception) {
            }
        }
    }

    private fun resetDbSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        (field.get(null) as? AppDatabase)?.let { existing ->
            runCatching { existing.close() }
            field.set(null, null)
        }
        runCatching {
            val verifiedField = AppDatabase::class.java.getDeclaredField("isVerifiedOpen")
            verifiedField.isAccessible = true
            verifiedField.setBoolean(null, false)
        }
    }

    private suspend fun clearAllDbTables() {
        withContext(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private fun awaitCondition(timeoutMs: Long = 10_000L, predicate: () -> Boolean) {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            Thread.sleep(20)
        }
        mainShadow.idle()
        assertTrue("Timed out waiting for condition after ${timeoutMs}ms", predicate())
    }

    private fun awaitLatch(latch: CountDownLatch, timeoutMs: Long = 15_000L): Boolean {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            latch.await(20, TimeUnit.MILLISECONDS)
        }
        mainShadow.idle()
        return latch.count == 0L
    }

    @Before
    fun setUp() {
        com.example.data.api.GoldChartApiClient.baseUrlOverride = "http://127.0.0.1:1/chart"
        com.example.data.api.NetworkClientProvider.resetForTests()
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            resetDbSingleton()
            app.deleteDatabase(AppDatabase.DATABASE_NAME)
            db = AppDatabase.getInstance(app)
            clearAllDbTables()
        }
    }

    @After
    fun tearDown() {
        createdViewModels.forEach { clearViewModel(it) }
        createdViewModels.clear()
        com.example.data.api.GoldChartApiClient.baseUrlOverride = null
        com.example.data.api.NetworkClientProvider.resetForTests()
        runBlocking {
            if (::db.isInitialized) {
                runCatching { clearAllDbTables() }
            }
        }
        resetDbSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun `addInventoryItem logs truthful CREATED events for standard gold serial coins and abshodeh`() = runBlocking {
        val vm = createViewModel()

        vm.addInventoryItem(
            category = "مصنوع طلا",
            title = "دستبند کارتیه",
            goldType = "طلای ۱۸ عیار",
            weight = 8.52,
            carat = 750,
            stoneWeight = 0.0,
            purchasePricePerGram = 7_500_000L,
            customBarcode = "BR-125-03",
            notes = "ساخت تهران",
            location = GoldItemEntity.LOCATION_SAFE
        )
        vm.addInventoryItem(
            category = "سکه",
            title = "سکه امامی",
            goldType = "سکه",
            weight = 8.133,
            carat = 900,
            purchasePricePerGram = 68_000_000L,
            customBarcode = "CN-86-100",
            quantity = 3,
            location = GoldItemEntity.LOCATION_SHOWCASE
        )
        vm.addInventoryItem(
            category = "طلای آبشده",
            title = "آبشده کیفی",
            goldType = "طلای آبشده",
            weight = 24.5,
            carat = 740,
            purchasePricePerGram = 7_400_000L,
            customBarcode = "AB-740-01",
            assayNumber = "ANG-9045",
            location = GoldItemEntity.LOCATION_SAFE
        )

        awaitCondition {
            runBlocking { db.inventoryPartEventDao().getAllEventsList().size >= 3 }
        }

        val items = db.inventoryDao().getAllInventoryList()
        val events = db.inventoryPartEventDao().getAllEventsList()
        assertEquals(3, items.size)
        assertEquals(3, events.size)

        val stdEvent = events.first { it.barcode == "BR-125-03" }
        assertEquals(InventoryPartEventEntity.EVENT_CREATED, stdEvent.eventType)
        assertEquals(GoldItemEntity.LOCATION_SAFE, stdEvent.toLocation)
        assertEquals(8.52, stdEvent.weightAfter, 0.001)
        assertTrue(stdEvent.changeSummary.contains("ساخت تهران"))

        val coinEvent = events.first { it.barcode == "CN-86-100" }
        assertEquals(InventoryPartEventEntity.EVENT_CREATED, coinEvent.eventType)
        assertEquals(3, coinEvent.quantityAfter)
        assertTrue(
            "Expected serials in affectedSerials, got: ${coinEvent.affectedSerials}",
            coinEvent.affectedSerials.contains("CN-86-100") &&
                coinEvent.affectedSerials.contains("CN-86-100-1") &&
                coinEvent.affectedSerials.contains("CN-86-100-2")
        )

        val abshodehEvent = events.first { it.barcode == "AB-740-01" }
        assertEquals(InventoryPartEventEntity.EVENT_CREATED, abshodehEvent.eventType)
        assertEquals(740, abshodehEvent.carat)
        assertEquals("ANG-9045", abshodehEvent.assayNumber)
        assertEquals(24.5, abshodehEvent.weightAfter, 0.001)
    }

    @Test
    fun `single and batch location transfers log events skip no-ops and do not log failures`() = runBlocking {
        val vm = createViewModel()

        val id1 = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "LOC-01",
                title = "النگو موج",
                goldType = "طلای ۱۸ عیار",
                weight = 6.0,
                netWeight = 6.0,
                carat = 750,
                location = GoldItemEntity.LOCATION_SAFE
            )
        )
        val id2 = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "LOC-02",
                title = "گردنبند مروارید",
                goldType = "طلای ۱۸ عیار",
                weight = 9.0,
                netWeight = 9.0,
                carat = 750,
                location = GoldItemEntity.LOCATION_SAFE
            )
        )
        val soldId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "LOC-SOLD",
                title = "انگشتر فروخته‌شده",
                goldType = "طلای ۱۸ عیار",
                weight = 3.0,
                netWeight = 3.0,
                carat = 750,
                status = "فروخته شده",
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )

        // 1. Valid single transfer
        val latch1 = CountDownLatch(1)
        var res1: LocationTransferResult? = null
        vm.updateInventoryItemLocation(id1, GoldItemEntity.LOCATION_SHOWCASE) {
            res1 = it
            latch1.countDown()
        }
        assertTrue(awaitLatch(latch1))
        assertTrue(res1?.succeeded == true)

        // 2. No-op transfer (same location) -> must NOT log an extra event
        val latchNoOp = CountDownLatch(1)
        vm.updateInventoryItemLocation(id1, GoldItemEntity.LOCATION_SHOWCASE) {
            latchNoOp.countDown()
        }
        assertTrue(awaitLatch(latchNoOp))

        // 3. Invalid transfer on sold item -> must fail and log 0 events for soldId
        val latchFail = CountDownLatch(1)
        var resFail: LocationTransferResult? = null
        vm.updateInventoryItemLocation(soldId, GoldItemEntity.LOCATION_SAFE) {
            resFail = it
            latchFail.countDown()
        }
        assertTrue(awaitLatch(latchFail))
        assertFalse(resFail?.succeeded == true)

        // 4. Batch transfer of id1 + id2 to WORKSHOP (id1 was SHOWCASE, id2 was SAFE)
        val latchBatch = CountDownLatch(1)
        vm.updateMultipleItemsLocation(listOf(id1, id2), GoldItemEntity.LOCATION_WORKSHOP) {
            latchBatch.countDown()
        }
        assertTrue(awaitLatch(latchBatch))

        val eventsId1 = db.inventoryPartEventDao().getEventsForItemSync(id1)
        assertEquals(2, eventsId1.size)
        assertEquals(GoldItemEntity.LOCATION_SHOWCASE, eventsId1[0].fromLocation)
        assertEquals(GoldItemEntity.LOCATION_WORKSHOP, eventsId1[0].toLocation)
        assertEquals(GoldItemEntity.LOCATION_SAFE, eventsId1[1].fromLocation)
        assertEquals(GoldItemEntity.LOCATION_SHOWCASE, eventsId1[1].toLocation)

        val eventsId2 = db.inventoryPartEventDao().getEventsForItemSync(id2)
        assertEquals(1, eventsId2.size)
        assertEquals(GoldItemEntity.LOCATION_SAFE, eventsId2[0].fromLocation)
        assertEquals(GoldItemEntity.LOCATION_WORKSHOP, eventsId2[0].toLocation)

        assertEquals(0, db.inventoryPartEventDao().getEventsForItemSync(soldId).size)
    }

    @Test
    fun `edit part and model family log notes diffs skip photo-only edits and classify pure toggles or transfers`() = runBlocking {
        val vm = createViewModel()
        val itemId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "ED-01",
                title = "گوشواره حلقه‌ای",
                goldType = "طلای ۱۸ عیار",
                weight = 4.2,
                netWeight = 4.2,
                carat = 750,
                wagePercent = 8.0,
                profitPercent = 7.0,
                notes = "یادداشت قدیم",
                imageUri = "file:///old_photo.jpg",
                location = GoldItemEntity.LOCATION_SHOWCASE,
                isActive = true
            )
        )
        val original = db.inventoryDao().getItemById(itemId)!!

        // 1. Photo-only edit -> MUST NOT log any event!
        val latchPhoto = CountDownLatch(1)
        var photoRes: InventoryItemUpdateResult? = null
        vm.updateInventoryItem(original.copy(imageUri = "file:///new_photo.jpg")) {
            photoRes = it
            latchPhoto.countDown()
        }
        assertTrue(awaitLatch(latchPhoto))
        assertTrue(photoRes?.succeeded == true)
        assertEquals(0, db.inventoryPartEventDao().getEventsForItemSync(itemId).size)

        // 2. Notes + weight edit -> logs EVENT_EDITED with notes diff
        val afterPhoto = db.inventoryDao().getItemById(itemId)!!
        val latchEdit = CountDownLatch(1)
        vm.updateInventoryItem(
            afterPhoto.copy(weight = 4.5, netWeight = 4.5, notes = "یادداشت جدید اصلاح‌شده")
        ) {
            latchEdit.countDown()
        }
        assertTrue(awaitLatch(latchEdit))

        val eventsAfterEdit = db.inventoryPartEventDao().getEventsForItemSync(itemId)
        assertEquals(1, eventsAfterEdit.size)
        assertEquals(InventoryPartEventEntity.EVENT_EDITED, eventsAfterEdit[0].eventType)
        assertEquals(4.2, eventsAfterEdit[0].weightBefore, 0.001)
        assertEquals(4.5, eventsAfterEdit[0].weightAfter, 0.001)
        assertTrue(
            "Expected notes diff in summary: ${eventsAfterEdit[0].changeSummary}",
            eventsAfterEdit[0].changeSummary.contains("توضیحات") &&
                eventsAfterEdit[0].changeSummary.contains("یادداشت جدید اصلاح‌شده")
        )

        // 3. Pure location change via edit dialog -> classified as EVENT_LOCATION_TRANSFER
        val afterEdit = db.inventoryDao().getItemById(itemId)!!
        val latchLoc = CountDownLatch(1)
        vm.updateInventoryItem(
            afterEdit.copy(location = GoldItemEntity.LOCATION_SAFE),
            initialLocation = afterEdit.location
        ) {
            latchLoc.countDown()
        }
        assertTrue(awaitLatch(latchLoc))
        val latestLocEvent = db.inventoryPartEventDao().getEventsForItemSync(itemId).first()
        assertEquals(InventoryPartEventEntity.EVENT_LOCATION_TRANSFER, latestLocEvent.eventType)
        assertEquals(GoldItemEntity.LOCATION_SHOWCASE, latestLocEvent.fromLocation)
        assertEquals(GoldItemEntity.LOCATION_SAFE, latestLocEvent.toLocation)

        // 4. Pure isActive toggle -> classified as EVENT_STATUS_TOGGLED
        val afterLoc = db.inventoryDao().getItemById(itemId)!!
        val latchToggle = CountDownLatch(1)
        vm.updateInventoryItem(afterLoc.copy(isActive = false)) {
            latchToggle.countDown()
        }
        assertTrue(awaitLatch(latchToggle))
        val toggleEvent = db.inventoryPartEventDao().getEventsForItemSync(itemId).first()
        assertEquals(InventoryPartEventEntity.EVENT_STATUS_TOGGLED, toggleEvent.eventType)

        // 5. Model family edit: photo-only skipped, notes/title edit logged
        val rootBeforeFamily = db.inventoryDao().getItemById(itemId)!!
        val countBeforeFamilyPhoto = db.inventoryPartEventDao().getEventsForItemSync(itemId).size
        vm.updateModelFamilyDetails(
            rootItem = rootBeforeFamily,
            newTitle = rootBeforeFamily.title,
            newImageUri = "file:///another_photo.jpg",
            newCategory = rootBeforeFamily.goldType,
            newNotes = rootBeforeFamily.notes,
            isActive = rootBeforeFamily.isActive
        )
        // Wait briefly for IO coroutine
        Thread.sleep(250)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(countBeforeFamilyPhoto, db.inventoryPartEventDao().getEventsForItemSync(itemId).size)

        vm.updateModelFamilyDetails(
            rootItem = db.inventoryDao().getItemById(itemId)!!,
            newTitle = "گوشواره حلقه‌ای مدل جدید",
            newImageUri = "file:///another_photo.jpg",
            newCategory = rootBeforeFamily.goldType,
            newNotes = "توضیحات جدید خانواده",
            isActive = rootBeforeFamily.isActive
        )
        awaitCondition {
            runBlocking {
                db.inventoryPartEventDao().getEventsForItemSync(itemId).size == countBeforeFamilyPhoto + 1
            }
        }
        val familyEditEvent = db.inventoryPartEventDao().getEventsForItemSync(itemId).first()
        assertEquals(InventoryPartEventEntity.EVENT_EDITED, familyEditEvent.eventType)
        assertTrue(familyEditEvent.changeSummary.contains("توضیحات جدید خانواده"))
    }

    @Test
    fun `partial serial coin sale full sale and invoice void return log truthful events`() = runBlocking {
        val vm = createViewModel()
        val coinBatchId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "SC-200",
                title = "سکه تمام امامی",
                goldType = "سکه",
                weight = 24.399,
                netWeight = 24.399,
                carat = 900,
                quantity = 3,
                serialBarcodes = "SC-200,SC-200-1,SC-200-2",
                purchasePricePerGram = 65_000_000L,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        val stdItemId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "STD-500",
                title = "زنجیر فیگارو",
                goldType = "طلای ۱۸ عیار",
                weight = 10.0,
                netWeight = 10.0,
                carat = 750,
                quantity = 1,
                purchasePricePerGram = 7_000_000L,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )

        // Issue invoice with 1 serial coin (partial sale of SC-200) + full STD-500
        val cartItems = listOf(
            InvoiceGoldItem(
                title = "سکه تمام امامی",
                barcode = "SC-200-1",
                goldType = GoldType.COIN,
                carat = 900,
                grossWeight = 8.133,
                netWeight = 8.133,
                pricePerGram = 68_000_000L,
                finalPrice = 68_000_000L,
                count = 1,
                serialBarcodes = listOf("SC-200-1")
            ),
            InvoiceGoldItem(
                title = "زنجیر فیگارو",
                barcode = "STD-500",
                goldType = GoldType.GOLD_18K,
                carat = 750,
                grossWeight = 10.0,
                netWeight = 10.0,
                pricePerGram = 7_500_000L,
                finalPrice = 80_000_000L,
                count = 1
            )
        )
        vm.setupNewInvoiceWithItems(
            items = cartItems,
            customerName = "علی رضایی",
            customerPhone = "09121112233"
        )

        val invoiceRef = AtomicReference<SalesInvoiceEntity?>(null)
        val saveLatch = CountDownLatch(1)
        vm.saveAndIssueInvoice(
            customerName = "علی رضایی",
            customerPhone = "09121112233",
            itemTitle = "فاکتور تست",
            paidAmount = 148_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = { inv ->
                invoiceRef.set(inv)
                saveLatch.countDown()
            },
            onError = { err ->
                throw AssertionError("Invoice save failed: $err")
            }
        )
        assertTrue(awaitLatch(saveLatch))
        val savedInvoice = invoiceRef.get()!!

        // Verify partial sale on coinBatchId (standard bank coin tracks count, not gram weight)
        val coinEvents = db.inventoryPartEventDao().getEventsForItemSync(coinBatchId)
        assertEquals(1, coinEvents.size)
        assertEquals(InventoryPartEventEntity.EVENT_PARTIAL_SOLD, coinEvents[0].eventType)
        assertEquals(3, coinEvents[0].quantityBefore)
        assertEquals(2, coinEvents[0].quantityAfter)
        assertEquals(0.0, coinEvents[0].weightBefore, 0.0001)
        assertEquals(0.0, coinEvents[0].weightAfter, 0.0001)
        assertEquals(savedInvoice.invoiceNumber, coinEvents[0].invoiceNumber)
        assertTrue(coinEvents[0].affectedSerials.contains("SC-200-1"))

        // Verify full sale on stdItemId (regular piece must not populate affectedSerials)
        val stdEvents = db.inventoryPartEventDao().getEventsForItemSync(stdItemId)
        assertEquals(1, stdEvents.size)
        assertEquals(InventoryPartEventEntity.EVENT_SOLD, stdEvents[0].eventType)
        assertEquals(savedInvoice.invoiceNumber, stdEvents[0].invoiceNumber)
        assertEquals("", stdEvents[0].affectedSerials)

        // Now void and return STD-500
        val savedItems = InvoiceGoldItem.listFromJson(savedInvoice.itemsJson)
        val savedStdItem = savedItems.first { it.barcode.contains("STD-500") }
        vm.voidAndReturnSalesInvoice(
            invoice = savedInvoice,
            returnedItems = listOf(savedStdItem),
            voidReason = "تعویض مدل",
            refundReceipt = RefundReceipt(
                invoiceNumber = savedInvoice.invoiceNumber,
                customerName = savedInvoice.customerName,
                customerPhone = savedInvoice.customerPhone,
                refundAmount = 80_000_000L,
                refundMethod = "CASH",
                cashRefundAmount = 80_000_000L,
                dateShamsi = "1404/09/10"
            ),
            scenario = ReturnDispositionScenario.REFUND_MONEY
        )

        awaitCondition {
            runBlocking {
                db.inventoryDao().getAllInventoryList().any { it.barcode.startsWith("STD-500-RET") } &&
                    db.inventoryPartEventDao().getAllEventsList().any { it.eventType == InventoryPartEventEntity.EVENT_RETURNED }
            }
        }

        // Source part stays cleanly at SOLD (no duplicate/misleading RETURNED row on source part)
        val stdEventsAfterReturn = db.inventoryPartEventDao().getEventsForItemSync(stdItemId)
        assertEquals(1, stdEventsAfterReturn.size)
        assertEquals(InventoryPartEventEntity.EVENT_SOLD, stdEventsAfterReturn[0].eventType)

        // Returned -RET batch owns the single EVENT_RETURNED with source barcode reference and no fake serial box
        val returnedBatch = db.inventoryDao().getAllInventoryList().firstOrNull {
            it.barcode.startsWith("STD-500-RET")
        }
        assertNotNull("Expected -RET batch to be created on return", returnedBatch)
        val retBatchEvents = db.inventoryPartEventDao().getEventsForItemSync(returnedBatch!!.id)
        assertEquals(1, retBatchEvents.size)
        assertEquals(InventoryPartEventEntity.EVENT_RETURNED, retBatchEvents[0].eventType)
        assertEquals(savedInvoice.invoiceNumber, retBatchEvents[0].invoiceNumber)
        assertEquals(stdItemId, retBatchEvents[0].relatedBatchId)
        assertEquals("", retBatchEvents[0].affectedSerials)
        assertTrue(
            "Expected source barcode in -RET summary: ${retBatchEvents[0].changeSummary}",
            retBatchEvents[0].changeSummary.contains("STD-500")
        )

        // Global history contains exactly ONE RETURNED event (never duplicated)
        val globalReturns = vm.loadGlobalInventoryHistoryPage(filterCategory = InventoryHistoryFilterCategory.RETURN)
        assertEquals(1, globalReturns.totalCount)
        assertEquals(returnedBatch.id, globalReturns.events[0].itemId)
    }

    @Test
    fun `manufacturer return workshop repair single melt batch melt split and melt cancel log complete lifecycle`() = runBlocking {
        val vm = createViewModel()

        // A. Return to manufacturer
        val mfgId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "MFG-01",
                title = "انگشتر مرجوعی",
                goldType = "طلای ۱۸ عیار",
                weight = 5.0,
                netWeight = 5.0,
                carat = 750,
                status = "مرجوعی",
                location = GoldItemEntity.LOCATION_SAFE
            )
        )
        vm.returnItemToManufacturer(mfgId, "کارگاه تابان", "نقص لحیم", 5.0, 0.0)
        awaitCondition {
            runBlocking {
                db.inventoryPartEventDao().getEventsForItemSync(mfgId)
                    .any { it.eventType == InventoryPartEventEntity.EVENT_RETURNED_TO_MANUFACTURER }
            }
        }
        val mfgEvent = db.inventoryPartEventDao().getEventsForItemSync(mfgId).first()
        assertTrue(mfgEvent.changeSummary.contains("کارگاه تابان"))

        // B. Send to workshop repair + complete repair (weight 8.52 -> 8.51)
        val repId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "REP-01",
                title = "دستبند نیازمند تعمیر",
                goldType = "طلای ۱۸ عیار",
                weight = 8.52,
                netWeight = 8.52,
                carat = 750,
                status = "مرجوعی",
                location = GoldItemEntity.LOCATION_SAFE
            )
        )
        vm.sendReturnedItemToWorkshop(repId, "کارگاه آریو", "تعمیر قفل", 8.52, 0.0)
        awaitCondition {
            runBlocking {
                db.inventoryPartEventDao().getEventsForItemSync(repId)
                    .any { it.eventType == InventoryPartEventEntity.EVENT_REPAIR_SENT }
            }
        }
        vm.completeWorkshopRepair(
            itemId = repId,
            finalGrossWeight = 8.51,
            finalStoneWeight = 0.0,
            targetLocation = GoldItemEntity.LOCATION_SHOWCASE,
            repairCompletionNotes = "قفل تعویض شد"
        )
        awaitCondition {
            runBlocking {
                db.inventoryPartEventDao().getEventsForItemSync(repId)
                    .any { it.eventType == InventoryPartEventEntity.EVENT_REPAIR_COMPLETED }
            }
        }
        val repEvents = db.inventoryPartEventDao().getEventsForItemSync(repId)
        val repDone = repEvents.first { it.eventType == InventoryPartEventEntity.EVENT_REPAIR_COMPLETED }
        assertEquals(8.52, repDone.weightBefore, 0.001)
        assertEquals(8.51, repDone.weightAfter, 0.001)
        assertEquals(GoldItemEntity.LOCATION_SHOWCASE, repDone.toLocation)

        // C. Single melt to abshodeh
        val singleMeltId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "SM-01",
                title = "شکسته مرجوعی",
                goldType = "طلای ۱۸ عیار",
                weight = 6.0,
                netWeight = 6.0,
                carat = 750,
                status = "مرجوعی",
                purchasePricePerGram = 7_000_000L,
                location = GoldItemEntity.LOCATION_SAFE
            )
        )
        vm.meltReturnedItemToAbshodeh(
            itemId = singleMeltId,
            grossWeight = 5.95,
            stoneWeight = 0.0,
            carat = 745,
            notes = "ذوب تکی",
            newBarcode = "AB-SM-01",
            meltingFee = 120_000L,
            assayNumber = "ANG-111"
        )
        awaitCondition {
            runBlocking {
                db.inventoryDao().getAllInventoryList().any { it.barcode == "AB-SM-01" } &&
                    db.inventoryPartEventDao().getEventsForItemSync(singleMeltId)
                        .any { it.eventType == InventoryPartEventEntity.EVENT_MELT_SENT }
            }
        }
        val newAbshodeh = db.inventoryDao().getAllInventoryList().first { it.barcode == "AB-SM-01" }
        val newAbshodehEvents = db.inventoryPartEventDao().getEventsForItemSync(newAbshodeh.id)
        assertTrue(newAbshodehEvents.any {
            it.eventType == InventoryPartEventEntity.EVENT_MELT_COMPLETED &&
                it.assayNumber == "ANG-111" &&
                it.carat == 745
        })

        // D. Batch melt send + multi-ingot split completion
        val bm1 = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "BM-01",
                title = "قطعه ذوب ۱",
                goldType = "طلای ۱۸ عیار",
                weight = 10.0,
                netWeight = 10.0,
                carat = 750,
                status = "مرجوعی",
                purchasePricePerGram = 7_000_000L
            )
        )
        val bm2 = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "BM-02",
                title = "قطعه ذوب ۲",
                goldType = "طلای ۱۸ عیار",
                weight = 8.0,
                netWeight = 8.0,
                carat = 750,
                status = "مرجوعی",
                purchasePricePerGram = 7_000_000L
            )
        )
        val bmItems = listOf(db.inventoryDao().getItemById(bm1)!!, db.inventoryDao().getItemById(bm2)!!)
        vm.sendReturnedItemsToBatchMelt(
            selectedItems = bmItems,
            stoneWeightsByItemId = mapOf(bm1 to 0.0, bm2 to 0.0),
            caratsByItemId = mapOf(bm1 to 750, bm2 to 750),
            accessoriesByItemId = emptyMap(),
            meltingFeeTotal = 250_000L,
            furnaceNotes = "بوته اول"
        )
        awaitCondition {
            runBlocking {
                db.inventoryDao().getAllInventoryList().any { it.status == "در حال ذوب" }
            }
        }
        val crucible = db.inventoryDao().getAllInventoryList().first { it.status == "در حال ذوب" }
        assertTrue(db.inventoryPartEventDao().getEventsForItemSync(bm1).any { it.eventType == InventoryPartEventEntity.EVENT_MELT_SENT })
        assertTrue(db.inventoryPartEventDao().getEventsForItemSync(crucible.id).any { it.eventType == InventoryPartEventEntity.EVENT_MELT_SENT })

        vm.completeBatchMelting(
            crucibleRootItemId = crucible.id,
            outputNetWeight = 17.8,
            outputCarat = 748,
            finalMeltingFeeTotal = 250_000L,
            marketGoldPrice18kUsed = 7_500_000L,
            assayNumber = "ANG-SPLIT",
            targetLocation = GoldItemEntity.LOCATION_SAFE,
            ingotSpecs = listOf(
                SplitIngotSpec(weight = 10.0, assayNumber = "ANG-S1", notes = "قطعه اول"),
                SplitIngotSpec(weight = 7.8, assayNumber = "ANG-S2", notes = "قطعه دوم")
            ),
            completionNotes = "ذوب دوتکه"
        )
        awaitCondition {
            runBlocking {
                db.inventoryPartEventDao().getEventsForItemSync(crucible.id)
                    .any { it.eventType == InventoryPartEventEntity.EVENT_MELT_COMPLETED }
            }
        }
        val splitSiblings = db.inventoryDao().getAllInventoryList().filter { it.parentId == crucible.id }
        assertEquals(1, splitSiblings.size)
        assertTrue(
            db.inventoryPartEventDao().getEventsForItemSync(splitSiblings[0].id)
                .any { it.eventType == InventoryPartEventEntity.EVENT_MELT_COMPLETED && it.assayNumber == "ANG-S2" }
        )

        // E. Batch melt cancel
        val cancelSrcId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "BMC-01",
                title = "قطعه لغو ذوب",
                goldType = "طلای ۱۸ عیار",
                weight = 5.0,
                netWeight = 5.0,
                carat = 750,
                status = "مرجوعی",
                purchasePricePerGram = 7_000_000L
            )
        )
        vm.sendReturnedItemsToBatchMelt(
            selectedItems = listOf(db.inventoryDao().getItemById(cancelSrcId)!!),
            stoneWeightsByItemId = mapOf(cancelSrcId to 0.0),
            caratsByItemId = mapOf(cancelSrcId to 750),
            accessoriesByItemId = emptyMap(),
            meltingFeeTotal = 50_000L,
            furnaceNotes = "تست لغو"
        )
        awaitCondition {
            runBlocking {
                db.inventoryDao().getAllInventoryList().any { it.status == "در حال ذوب" }
            }
        }
        val crucibleToCancel = db.inventoryDao().getAllInventoryList().first { it.status == "در حال ذوب" }
        vm.cancelMeltingBatch(crucibleToCancel.id)
        awaitCondition {
            runBlocking {
                db.inventoryPartEventDao().getEventsForItemSync(cancelSrcId)
                    .any { it.eventType == InventoryPartEventEntity.EVENT_MELT_CANCELLED }
            }
        }
        assertTrue(
            db.inventoryPartEventDao().getEventsForItemSync(crucibleToCancel.id)
                .any { it.eventType == InventoryPartEventEntity.EVENT_MELT_CANCELLED }
        )
    }

    @Test
    fun `deleteInventoryItem preserves history without cascade and remaps familyId when root is deleted`() = runBlocking {
        val vm = createViewModel()

        val rootId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "FAM-ROOT",
                title = "مدل خانوادگی",
                goldType = "طلای ۱۸ عیار",
                weight = 5.0,
                netWeight = 5.0,
                carat = 750,
                parentId = 0L
            )
        )
        val childId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "FAM-CHILD",
                title = "مدل خانوادگی",
                goldType = "طلای ۱۸ عیار",
                weight = 6.0,
                netWeight = 6.0,
                carat = 750,
                parentId = rootId
            )
        )
        db.inventoryPartEventDao().insertEvent(
            InventoryPartEventEntity(
                itemId = rootId,
                familyId = rootId,
                barcode = "FAM-ROOT",
                itemTitle = "مدل خانوادگی",
                eventType = InventoryPartEventEntity.EVENT_CREATED,
                timestamp = 1_750_000_000_000L,
                weightAfter = 5.0
            )
        )
        db.inventoryPartEventDao().insertEvent(
            InventoryPartEventEntity(
                itemId = childId,
                familyId = rootId,
                barcode = "FAM-CHILD",
                itemTitle = "مدل خانوادگی",
                eventType = InventoryPartEventEntity.EVENT_CREATED,
                timestamp = 1_750_000_100_000L,
                weightAfter = 6.0
            )
        )

        // Delete root -> childId promoted to new family root; all events survive and familyId remaps to childId
        vm.deleteInventoryItem(rootId)
        awaitCondition {
            runBlocking {
                db.inventoryDao().getItemById(rootId) == null &&
                    db.inventoryPartEventDao().getEventsForItemSync(rootId)
                        .any { it.eventType == InventoryPartEventEntity.EVENT_DELETED }
            }
        }

        val promotedChild = db.inventoryDao().getItemById(childId)!!
        assertEquals(0L, promotedChild.parentId)

        val rootEvents = db.inventoryPartEventDao().getEventsForItemSync(rootId)
        assertEquals(2, rootEvents.size)
        assertTrue(rootEvents.any { it.eventType == InventoryPartEventEntity.EVENT_CREATED })
        assertTrue(rootEvents.any { it.eventType == InventoryPartEventEntity.EVENT_DELETED })
        assertTrue("All surviving events must remap familyId to promoted childId", rootEvents.all { it.familyId == childId })

        val childEvents = db.inventoryPartEventDao().getEventsForItemSync(childId)
        assertEquals(1, childEvents.size)
        assertEquals(childId, childEvents[0].familyId)
    }

    @Test
    fun `legacy pre-v36 part baseline returns only real createdAt and soldTimestamp without fabricating history`() {
        val unsoldLegacy = GoldItemEntity(
            id = 77L,
            barcode = "LEG-01",
            title = "دستبند قدیمی",
            goldType = "طلای ۱۸ عیار",
            weight = 7.5,
            netWeight = 7.5,
            carat = 750,
            status = "موجود",
            location = GoldItemEntity.LOCATION_SHOWCASE,
            createdAt = 1_700_000_000_000L,
            soldTimestamp = 0L,
            soldInvoiceNumber = ""
        )
        val baselineUnsold = InventoryHistoryUtil.buildLegacyBaselineEvents(unsoldLegacy)
        assertEquals(1, baselineUnsold.size)
        assertEquals(InventoryPartEventEntity.EVENT_CREATED, baselineUnsold[0].eventType)
        assertEquals(1_700_000_000_000L, baselineUnsold[0].timestamp)

        val soldLegacy = unsoldLegacy.copy(
            status = "فروخته شده",
            soldTimestamp = 1_710_000_000_000L,
            soldInvoiceNumber = "INV-900"
        )
        val baselineSold = InventoryHistoryUtil.buildLegacyBaselineEvents(soldLegacy)
        assertEquals(2, baselineSold.size)
        assertEquals(InventoryPartEventEntity.EVENT_SOLD, baselineSold[0].eventType)
        assertEquals("INV-900", baselineSold[0].invoiceNumber)
        assertEquals(InventoryPartEventEntity.EVENT_CREATED, baselineSold[1].eventType)
    }

    @Test
    fun `global history supports pagination date range category search and seller actor filters`() = runBlocking {
        val vm = createViewModel()
        val dao = db.inventoryPartEventDao()

        val baseTs = 1_750_000_000_000L
        dao.insertEvents(
            listOf(
                InventoryPartEventEntity(
                    itemId = 1L,
                    familyId = 1L,
                    barcode = "BR-100",
                    itemTitle = "النگو کلاسیک",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_CREATED,
                    timestamp = baseTs,
                    actorId = "seller_ali",
                    actorName = "علی احمدی",
                    changeSummary = "ورود اولیه"
                ),
                InventoryPartEventEntity(
                    itemId = 1L,
                    familyId = 1L,
                    barcode = "BR-100",
                    itemTitle = "النگو کلاسیک",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_LOCATION_TRANSFER,
                    timestamp = baseTs + 86_400_000L,
                    fromLocation = "گاوصندوق",
                    toLocation = "ویترین",
                    actorId = "seller_sara",
                    actorName = "سارا کریمی"
                ),
                InventoryPartEventEntity(
                    itemId = 2L,
                    familyId = 2L,
                    barcode = "CN-500",
                    itemTitle = "سکه تمام",
                    goldType = "سکه",
                    eventType = InventoryPartEventEntity.EVENT_PARTIAL_SOLD,
                    timestamp = baseTs + 2 * 86_400_000L,
                    invoiceNumber = "INV-5544",
                    affectedSerials = "CN-500-02",
                    actorId = "seller_ali",
                    actorName = "علی احمدی"
                ),
                InventoryPartEventEntity(
                    itemId = 3L,
                    familyId = 3L,
                    barcode = "AB-900",
                    itemTitle = "آبشده استاندارد",
                    goldType = "طلای آبشده",
                    eventType = InventoryPartEventEntity.EVENT_MELT_COMPLETED,
                    timestamp = baseTs + 3 * 86_400_000L,
                    carat = 742,
                    assayNumber = "ANG-7788",
                    actorId = "seller_sara",
                    actorName = "سارا کریمی"
                )
            )
        )

        // 1. Pagination (limit 2)
        val page1 = vm.loadGlobalInventoryHistoryPage(limit = 2, offset = 0)
        assertEquals(4, page1.totalCount)
        assertEquals(2, page1.events.size)
        assertTrue(page1.hasMore)
        assertEquals("AB-900", page1.events[0].barcode)

        val page2 = vm.loadGlobalInventoryHistoryPage(limit = 2, offset = 2)
        assertEquals(4, page2.totalCount)
        assertEquals(2, page2.events.size)
        assertFalse(page2.hasMore)

        // 2. Date range filter (only middle 2 events)
        val rangePage = vm.loadGlobalInventoryHistoryPage(
            fromTs = baseTs + 86_400_000L,
            toTs = baseTs + 2 * 86_400_000L
        )
        assertEquals(2, rangePage.totalCount)

        // 3. Category filter (TRANSFER)
        val transferPage = vm.loadGlobalInventoryHistoryPage(
            filterCategory = InventoryHistoryFilterCategory.TRANSFER
        )
        assertEquals(1, transferPage.totalCount)
        assertEquals(InventoryPartEventEntity.EVENT_LOCATION_TRANSFER, transferPage.events[0].eventType)

        // 4. Search by serial, invoice, and assay number
        assertEquals(1, vm.loadGlobalInventoryHistoryPage(searchQuery = "CN-500-02").totalCount)
        assertEquals(1, vm.loadGlobalInventoryHistoryPage(searchQuery = "INV-5544").totalCount)
        assertEquals(1, vm.loadGlobalInventoryHistoryPage(searchQuery = "ANG-7788").totalCount)

        // 5. Actor discovery & filtering + setCurrentInventoryActor propagation
        val actors = vm.getInventoryHistoryActors()
        assertEquals(2, actors.size)
        val aliPage = vm.loadGlobalInventoryHistoryPage(actorId = "seller_ali")
        assertEquals(2, aliPage.totalCount)
        assertTrue(aliPage.events.all { it.actorId == "seller_ali" })

        vm.setCurrentInventoryActor("seller_reza", "رضا محمدی")
        vm.addInventoryItem(
            title = "مدال قلب",
            goldType = "طلای ۱۸ عیار",
            weight = 2.1,
            carat = 750,
            customBarcode = "ACT-01"
        )
        awaitCondition {
            runBlocking {
                db.inventoryPartEventDao().getAllEventsList().any { it.barcode == "ACT-01" }
            }
        }
        val rezaEv = db.inventoryPartEventDao().getAllEventsList().first { it.barcode == "ACT-01" }
        assertEquals("seller_reza", rezaEv.actorId)
        assertEquals("رضا محمدی", rezaEv.actorName)
    }

    @Test
    fun `streaming ZIP backup restore preserves events including deleted parts handles merge dedup and supports legacy v4 backups`() = runBlocking {
        val vm = createViewModel()

        val liveId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "BKP-LIVE",
                title = "دستبند بکاپ",
                goldType = "طلای ۱۸ عیار",
                weight = 6.5,
                netWeight = 6.5,
                carat = 750,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        db.inventoryPartEventDao().insertEvents(
            listOf(
                InventoryPartEventEntity(
                    itemId = liveId,
                    familyId = liveId,
                    barcode = "BKP-LIVE",
                    itemTitle = "دستبند بکاپ",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_CREATED,
                    timestamp = 1_750_100_000_000L,
                    toLocation = GoldItemEntity.LOCATION_SHOWCASE,
                    weightAfter = 6.5
                ),
                InventoryPartEventEntity(
                    itemId = 9999L, // already deleted part
                    familyId = 9999L,
                    barcode = "BKP-DEL",
                    itemTitle = "پارت حذف‌شده",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_DELETED,
                    timestamp = 1_750_200_000_000L,
                    fromStatus = "موجود",
                    toStatus = "حذف‌شده",
                    changeSummary = "حذف دستی"
                )
            )
        )

        val zipFile = File(app.cacheDir, "history_backup_test.zip")
        zipFile.delete()
        val exportResult = vm.exportZipBackupToFile(zipFile)
        assertTrue(exportResult.zipFile.exists())

        // Inspect backup
        val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
        assertEquals(2, inspected.summary.inventoryPartEventsCount)

        // 1. Replace restore after clearing DB
        clearAllDbTables()
        assertEquals(0, db.inventoryPartEventDao().getAllEventsList().size)

        val replaceResult = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreInspectedBackup(inspected, replaceExisting = true) { ok, msg ->
            replaceResult.set(ok to msg)
        }
        awaitCondition(15_000L) { replaceResult.get() != null }
        assertTrue("Replace restore failed: ${replaceResult.get()?.second}", replaceResult.get()?.first == true)

        val restoredItems = db.inventoryDao().getAllInventoryList()
        assertEquals(1, restoredItems.size)
        val newLiveId = restoredItems.first().id

        val restoredEvents = db.inventoryPartEventDao().getAllEventsList()
        assertEquals(2, restoredEvents.size)
        val restoredLiveEv = restoredEvents.first { it.barcode == "BKP-LIVE" }
        assertEquals(newLiveId, restoredLiveEv.itemId)
        assertEquals(newLiveId, restoredLiveEv.familyId)
        assertTrue(restoredEvents.any { it.barcode == "BKP-DEL" && it.eventType == InventoryPartEventEntity.EVENT_DELETED })

        // 2. Merge restore of same backup must deduplicate (count stays 2, not 4)
        val inspectedAgain = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
        val mergeResult = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreInspectedBackup(inspectedAgain, replaceExisting = false) { ok, msg ->
            mergeResult.set(ok to msg)
        }
        awaitCondition(15_000L) { mergeResult.get() != null }
        assertTrue("Merge restore failed: ${mergeResult.get()?.second}", mergeResult.get()?.first == true)
        assertEquals(2, db.inventoryPartEventDao().getAllEventsList().size)

        // 3. Backward compatibility: legacy v4 JSON without inventoryPartEvents key restores cleanly
        val legacyInventoryArray = org.json.JSONArray().apply {
            put(
                JSONObject().apply {
                    put("id", 1L)
                    put("barcode", "LEG-V4-01")
                    put("title", "پلاک قدیمی نسخه ۴")
                    put("goldType", "طلای ۱۸ عیار")
                    put("weight", 3.5)
                    put("carat", 750)
                    put("stoneWeight", 0.0)
                    put("netWeight", 3.5)
                    put("wagePercent", 7.0)
                    put("wageAmount", 0L)
                    put("purchasePricePerGram", 7_000_000L)
                    put("status", "موجود")
                    put("createdAt", 1_740_000_000_000L)
                    put("soldTimestamp", 0L)
                    put("soldInvoiceNumber", "")
                    put("notes", "")
                    put("imageUri", "")
                    put("profitPercent", 7.0)
                    put("quantity", 1)
                    put("accessories", "")
                    put("location", "ویترین")
                    put("parentId", 0L)
                    put("meltingFee", 0L)
                    put("burnedExpense", 0L)
                    put("isActive", true)
                    put("assayNumber", "")
                    put("serialBarcodes", "")
                    put("soldSerialBarcodes", "")
                }
            )
        }
        val legacyJson = JSONObject().apply {
            put("type", "ZARNEGAR_UNIFIED_BACKUP")
            put("version", 4)
            put("timestamp", System.currentTimeMillis())
            put("createdAtShamsi", "1404/09/01")
            put("customers", org.json.JSONArray())
            put("salesInvoices", org.json.JSONArray())
            put("inventory", legacyInventoryArray)
            put("customerCredits", org.json.JSONArray())
            put("meltBatches", org.json.JSONArray())
            put("cheques", org.json.JSONArray())
            put("priceAlerts", org.json.JSONArray())
        }.toString()
        val legacyFile = File(app.cacheDir, "legacy_no_events.json")
        legacyFile.writeText(legacyJson)

        val inspectedLegacy = ZipBackupManager.inspectBackupFile(app, legacyFile).getOrThrow()
        assertEquals(1, inspectedLegacy.summary.inventoryCount)
        assertEquals(0, inspectedLegacy.summary.inventoryPartEventsCount)

        val legacyRestoreRef = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreInspectedBackup(inspectedLegacy, replaceExisting = true) { ok, msg ->
            legacyRestoreRef.set(ok to msg)
        }
        awaitCondition(15_000L) { legacyRestoreRef.get() != null }
        assertTrue("Legacy restore failed: ${legacyRestoreRef.get()?.second}", legacyRestoreRef.get()?.first == true)
        assertEquals(1, db.inventoryDao().getAllInventoryList().size)
        assertEquals("LEG-V4-01", db.inventoryDao().getAllInventoryList().first().barcode)
        assertEquals(0, db.inventoryPartEventDao().getAllEventsList().size)

        zipFile.delete()
        legacyFile.delete()
        Unit
    }

    @Test
    fun `part history and global history compose dialogs render real timeline legacy banner actors and load more`() {
        val sampleBatch = GoldItemEntity(
            id = 42L,
            barcode = "BR-125-03",
            title = "دستبند کارتیه",
            goldType = "طلای ۱۸ عیار",
            weight = 8.52,
            netWeight = 8.52,
            carat = 750,
            location = GoldItemEntity.LOCATION_SHOWCASE
        )
        val sampleEvents = listOf(
            InventoryPartEventEntity(
                id = 2L,
                itemId = 42L,
                familyId = 42L,
                barcode = "BR-125-03",
                itemTitle = "دستبند کارتیه",
                goldType = "طلای ۱۸ عیار",
                eventType = InventoryPartEventEntity.EVENT_LOCATION_TRANSFER,
                timestamp = 1_750_086_400_000L,
                fromLocation = "گاوصندوق",
                toLocation = "ویترین",
                actorId = "seller_1",
                actorName = "فروشنده یک"
            ),
            InventoryPartEventEntity(
                id = 1L,
                itemId = 42L,
                familyId = 42L,
                barcode = "BR-125-03",
                itemTitle = "دستبند کارتیه",
                goldType = "طلای ۱۸ عیار",
                eventType = InventoryPartEventEntity.EVENT_CREATED,
                timestamp = 1_750_000_000_000L,
                toLocation = "گاوصندوق",
                weightAfter = 8.52
            )
        )

        val showGlobal = androidx.compose.runtime.mutableStateOf(false)
        var loadMoreClicked = false
        val selectedActor = androidx.compose.runtime.mutableStateOf("")

        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                if (!showGlobal.value) {
                    InventoryPartHistoryDialogContent(
                        batch = sampleBatch,
                        partNumber = 3,
                        events = sampleEvents,
                        isLegacyBaseline = true,
                        onDismiss = {}
                    )
                } else {
                    InventoryGlobalHistoryDialogContent(
                        events = sampleEvents,
                        totalCount = 12,
                        hasMore = true,
                        availableActors = listOf(
                            InventoryEventActorRef("seller_1", "فروشنده یک"),
                            InventoryEventActorRef("seller_2", "فروشنده دو")
                        ),
                        selectedActorId = selectedActor.value,
                        onActorSelected = { selectedActor.value = it },
                        onLoadMore = { loadMoreClicked = true },
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("part_history_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("part_history_legacy_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("part_history_timeline_list").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("انتقال موقعیت", substring = true).onFirst().assertIsDisplayed()

        // Switch to Global History dialog
        composeTestRule.runOnUiThread { showGlobal.value = true }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("global_history_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("global_history_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("global_history_actor_filter_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("global_history_actor_seller_1").performClick()
        assertEquals("seller_1", selectedActor.value)
        composeTestRule.onNodeWithTag("global_history_list")
            .performScrollToNode(hasTestTag("global_history_load_more_button"))
        composeTestRule.onNodeWithTag("global_history_load_more_button").performClick()
        assertTrue(loadMoreClicked)
    }

    @Test
    fun `backup restore isolates deleted part events with negative synthetic ids preventing barcode or id collision`() = runBlocking {
        val vm = createViewModel()
        // Simulate: old part id=1 with barcode REUSED-01 was deleted, and a new live part id=2 reused REUSED-01
        val liveItem = GoldItemEntity(
            barcode = "REUSED-01",
            title = "دستبند جدید",
            goldType = "طلای ۱۸ عیار",
            weight = 5.0,
            netWeight = 5.0,
            carat = 750,
            location = GoldItemEntity.LOCATION_SHOWCASE
        )
        // Insert a dummy id=1 then delete it so liveItem gets id=2
        val dummyId = db.inventoryDao().insertItem(liveItem.copy(barcode = "TEMP-DEL"))
        db.inventoryDao().deleteById(dummyId)
        val liveId = db.inventoryDao().insertItem(liveItem)
        assertTrue(liveId > dummyId)

        db.inventoryPartEventDao().insertEvents(
            listOf(
                // Old deleted part had id=dummyId and same barcode REUSED-01!
                InventoryPartEventEntity(
                    itemId = dummyId,
                    familyId = dummyId,
                    barcode = "REUSED-01",
                    itemTitle = "دستبند قدیمی حذف‌شده",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_CREATED,
                    timestamp = 1_750_000_000_000L,
                    toLocation = GoldItemEntity.LOCATION_SAFE,
                    weightAfter = 9.9
                ),
                InventoryPartEventEntity(
                    itemId = dummyId,
                    familyId = dummyId,
                    barcode = "REUSED-01",
                    itemTitle = "دستبند قدیمی حذف‌شده",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_DELETED,
                    timestamp = 1_750_050_000_000L,
                    fromStatus = "موجود",
                    toStatus = "حذف‌شده"
                ),
                // Live part event
                InventoryPartEventEntity(
                    itemId = liveId,
                    familyId = liveId,
                    barcode = "REUSED-01",
                    itemTitle = "دستبند جدید",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_CREATED,
                    timestamp = 1_750_100_000_000L,
                    toLocation = GoldItemEntity.LOCATION_SHOWCASE,
                    weightAfter = 5.0
                )
            )
        )

        val zipFile = File(app.cacheDir, "deleted_id_isolation_test.zip")
        zipFile.delete()
        vm.exportZipBackupToFile(zipFile)
        val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()

        clearAllDbTables()
        val replaceRef = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreInspectedBackup(inspected, replaceExisting = true) { ok, msg -> replaceRef.set(ok to msg) }
        awaitCondition(15_000L) { replaceRef.get() != null }
        assertTrue("Restore failed: ${replaceRef.get()?.second}", replaceRef.get()?.first == true)

        val restoredLive = db.inventoryDao().getAllInventoryList().single()
        // Live part's personal history MUST contain ONLY its own 1 event (NOT the old deleted part's CREATED/DELETED!)
        val liveHistory = db.inventoryPartEventDao().getEventsForItemSync(restoredLive.id)
        assertEquals(1, liveHistory.size)
        assertEquals("دستبند جدید", liveHistory[0].itemTitle)
        assertEquals(5.0, liveHistory[0].weightAfter, 0.001)

        // Deleted part's 2 events must still exist in global history with a shared negative synthetic itemId
        val allRestoredEvents = db.inventoryPartEventDao().getAllEventsList()
        assertEquals(3, allRestoredEvents.size)
        val deletedEvents = allRestoredEvents.filter { it.itemTitle == "دستبند قدیمی حذف‌شده" }
        assertEquals(2, deletedEvents.size)
        assertTrue("Deleted part events must receive negative synthetic itemId", deletedEvents.all { it.itemId < 0L })
        assertEquals(deletedEvents[0].itemId, deletedEvents[1].itemId)

        // Second Merge Restore of the same backup must remain idempotent (count stays 3, not 5)
        val inspectedAgain = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
        val mergeRef = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreInspectedBackup(inspectedAgain, replaceExisting = false) { ok, msg -> mergeRef.set(ok to msg) }
        awaitCondition(15_000L) { mergeRef.get() != null }
        assertTrue("Merge restore failed: ${mergeRef.get()?.second}", mergeRef.get()?.first == true)
        assertEquals(3, db.inventoryPartEventDao().getAllEventsList().size)
        zipFile.delete()
        Unit
    }

    @Test
    fun `persian digit search cursor pagination bank coin transfer weight and closed sibling edit suppression work accurately`() = runBlocking {
        val vm = createViewModel()

        // 1. Bank coin location transfer logs 0.0 weight (consistent with CREATED/SOLD)
        val coinId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "COIN-W0",
                title = "سکه تمام امامی",
                goldType = "سکه",
                weight = 8.133,
                netWeight = 8.133,
                carat = 900,
                quantity = 1,
                location = GoldItemEntity.LOCATION_SAFE
            )
        )
        val locLatch = CountDownLatch(1)
        vm.updateInventoryItemLocation(coinId, GoldItemEntity.LOCATION_SHOWCASE) { locLatch.countDown() }
        assertTrue(awaitLatch(locLatch))
        val coinTransferEv = db.inventoryPartEventDao().getEventsForItemSync(coinId).single()
        assertEquals(0.0, coinTransferEv.weightBefore, 0.0001)
        assertEquals(0.0, coinTransferEv.weightAfter, 0.0001)
        // Legacy creation anchor detection: part has transfer event but no creation event
        assertFalse(vm.hasPartHistoryCreationEvent(coinId))

        // 2. Closed (SOLD) sibling does NOT receive noisy EVENT_EDITED on updateModelFamilyDetails
        val activeRootId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "FAM-1",
                title = "انگشتر کلاسیک",
                goldType = "طلای ۱۸ عیار",
                weight = 4.0,
                netWeight = 4.0,
                carat = 750,
                status = GoldItemEntity.STATUS_AVAILABLE,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        val soldSiblingId = db.inventoryDao().insertItem(
            GoldItemEntity(
                parentId = activeRootId,
                barcode = "FAM-2",
                title = "انگشتر کلاسیک",
                goldType = "طلای ۱۸ عیار",
                weight = 0.0,
                netWeight = 0.0,
                carat = 750,
                quantity = 0,
                status = GoldItemEntity.STATUS_SOLD,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        val rootEntity = db.inventoryDao().getItemById(activeRootId)!!
        vm.updateModelFamilyDetails(
            rootItem = rootEntity,
            newTitle = "انگشتر کلاسیک جدید",
            newImageUri = "",
            newCategory = "طلای ۱۸ عیار",
            newNotes = "تغییر عنوان خانواده",
            isActive = true
        )
        awaitCondition {
            runBlocking { db.inventoryPartEventDao().getEventsForItemSync(activeRootId).isNotEmpty() }
        }
        assertEquals(1, db.inventoryPartEventDao().getEventsForItemSync(activeRootId).size)
        assertEquals(0, db.inventoryPartEventDao().getEventsForItemSync(soldSiblingId).size)

        // 3. Persian digits search matches ASCII invoice number & cursor pagination skips concurrent inserts without duplicates
        val baseTs = 1_760_000_000_000L
        db.inventoryPartEventDao().insertEvents(
            listOf(
                InventoryPartEventEntity(
                    itemId = 50L,
                    familyId = 50L,
                    barcode = "PS-1025",
                    itemTitle = "النگو تست",
                    goldType = "طلای آبشده",
                    eventType = InventoryPartEventEntity.EVENT_SOLD,
                    timestamp = baseTs + 1000L,
                    invoiceNumber = "INV-1025"
                ),
                InventoryPartEventEntity(
                    itemId = 51L,
                    familyId = 51L,
                    barcode = "PS-1026",
                    itemTitle = "النگو تست ۲",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_CREATED,
                    timestamp = baseTs + 2000L
                ),
                InventoryPartEventEntity(
                    itemId = 52L,
                    familyId = 52L,
                    barcode = "PS-1027",
                    itemTitle = "النگو تست ۳",
                    goldType = "طلای ۱۸ عیار",
                    eventType = InventoryPartEventEntity.EVENT_CREATED,
                    timestamp = baseTs + 3000L
                )
            )
        )
        // Persian digits "۱۰۲۵" must find ASCII "INV-1025" / "PS-1025"
        val persianSearchPage = vm.loadGlobalInventoryHistoryPage(searchQuery = "۱۰۲۵")
        assertEquals(1, persianSearchPage.totalCount)
        assertEquals("INV-1025", persianSearchPage.events.single().invoiceNumber)

        // Keyset cursor pagination: load page 1 (limit=2), insert a brand new event at top, load page 2 via cursor -> zero duplicates
        val firstPage = vm.loadGlobalInventoryHistoryPage(searchQuery = "PS-", limit = 2, offset = 0)
        assertEquals(2, firstPage.events.size)
        assertTrue(firstPage.hasMore)
        val cursorAnchor = firstPage.events.last()

        db.inventoryPartEventDao().insertEvent(
            InventoryPartEventEntity(
                itemId = 53L,
                familyId = 53L,
                barcode = "PS-1028",
                itemTitle = "النگو جدید هم‌زمان",
                goldType = "طلای ۱۸ عیار",
                eventType = InventoryPartEventEntity.EVENT_CREATED,
                timestamp = baseTs + 9000L
            )
        )
        val secondPage = vm.loadGlobalInventoryHistoryPage(
            searchQuery = "PS-",
            limit = 2,
            cursorTs = cursorAnchor.timestamp,
            cursorId = cursorAnchor.id
        )
        assertEquals(1, secondPage.events.size)
        assertEquals("PS-1025", secondPage.events.single().barcode)
        assertFalse(secondPage.hasMore)
        assertTrue("Cursor page must not duplicate page 1 items", secondPage.events.none { ev -> firstPage.events.any { it.id == ev.id } })

        // 4. Abshodeh/bullion Persian goldType helper check
        assertTrue(InventoryHistoryUtil.isAbshodehOrBullionGoldType("طلای آبشده"))
        assertTrue(InventoryHistoryUtil.isAbshodehOrBullionGoldType("شمش طلا"))
        assertTrue(InventoryHistoryUtil.isAbshodehOrBullionGoldType("GOLD_MELTED"))
        assertFalse(InventoryHistoryUtil.isAbshodehOrBullionGoldType("طلای ۱۸ عیار"))
    }

    @Test
    fun `legacy anchor hides mutated fields assayed return preserves assayNumber and multi-serial return lists original serials`() = runBlocking {
        // 1. Legacy pre-v36 anchor with subsequent events must NOT show current mutated location/status/weight/qty/serials
        val mutatedLegacy = GoldItemEntity(
            id = 88L,
            barcode = "LEG-MUT",
            title = "دستبند قدیمی ویرایش‌شده",
            goldType = "طلای ۱۸ عیار",
            weight = 9.5,
            netWeight = 9.5,
            carat = 750,
            quantity = 0,
            status = GoldItemEntity.STATUS_SOLD,
            location = GoldItemEntity.LOCATION_SHOWCASE,
            createdAt = 1_700_000_000_000L,
            serialBarcodes = "LEG-MUT-1"
        )
        val anchor = InventoryHistoryUtil.buildLegacyCreatedBaselineEvent(
            item = mutatedLegacy,
            hasSubsequentEvents = true
        )
        assertNotNull(anchor)
        assertEquals(1_700_000_000_000L, anchor!!.timestamp)
        assertEquals("", anchor.toLocation)
        assertEquals("", anchor.toStatus)
        assertEquals(0, anchor.quantityAfter)
        assertEquals(0.0, anchor.weightAfter, 0.0001)
        assertEquals("", anchor.affectedSerials)
        assertTrue(anchor.changeSummary.contains("مقادیر اولیه ثبت نشده"))

        // 2. Assayed Abshodeh return preserves assayNumber on -RET batch and its EVENT_RETURNED event
        val vm = createViewModel()
        val ingotId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "AB-RET-1",
                title = "آبشده انگ‌دار",
                goldType = "GOLD_MELTED",
                weight = 15.0,
                netWeight = 15.0,
                carat = 740,
                assayNumber = "ANG-4455",
                quantity = 1,
                purchasePricePerGram = 7_000_000L,
                location = GoldItemEntity.LOCATION_SAFE
            )
        )
        // 3. Multi-serial coin batch return includes all original serials in EVENT_RETURNED.changeSummary
        val coinBatchId = db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "SC-RET-1",
                title = "سکه تمام امامی",
                goldType = "سکه",
                weight = 16.266,
                netWeight = 16.266,
                carat = 900,
                quantity = 2,
                serialBarcodes = "SC-RET-1-1,SC-RET-1-2",
                purchasePricePerGram = 65_000_000L,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        vm.setupNewInvoiceWithItems(
            items = listOf(
                InvoiceGoldItem(
                    title = "آبشده انگ‌دار",
                    barcode = "AB-RET-1",
                    goldType = GoldType.GOLD_18K,
                    carat = 740,
                    grossWeight = 15.0,
                    netWeight = 15.0,
                    pricePerGram = 7_500_000L,
                    finalPrice = 112_500_000L,
                    count = 1
                ),
                InvoiceGoldItem(
                    title = "سکه تمام امامی",
                    barcode = "SC-RET-1-1",
                    goldType = GoldType.COIN,
                    carat = 900,
                    grossWeight = 16.266,
                    netWeight = 16.266,
                    pricePerGram = 68_000_000L,
                    finalPrice = 136_000_000L,
                    count = 2,
                    serialBarcodes = listOf("SC-RET-1-1", "SC-RET-1-2")
                )
            ),
            customerName = "مریم نوری",
            customerPhone = "09123334455"
        )
        val invRef = AtomicReference<SalesInvoiceEntity?>(null)
        val saveLatch = CountDownLatch(1)
        vm.saveAndIssueInvoice(
            customerName = "مریم نوری",
            customerPhone = "09123334455",
            itemTitle = "فاکتور مرجوعی تست",
            paidAmount = 248_500_000L,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = { inv ->
                invRef.set(inv)
                saveLatch.countDown()
            },
            onError = { err -> throw AssertionError("Save failed: $err") }
        )
        assertTrue(awaitLatch(saveLatch))
        val savedInv = invRef.get()!!
        val savedItems = InvoiceGoldItem.listFromJson(savedInv.itemsJson)

        vm.voidAndReturnSalesInvoice(
            invoice = savedInv,
            returnedItems = savedItems,
            voidReason = "برگشت مشتری",
            refundReceipt = RefundReceipt(
                invoiceNumber = savedInv.invoiceNumber,
                customerName = savedInv.customerName,
                customerPhone = savedInv.customerPhone,
                refundAmount = 248_500_000L,
                refundMethod = "CASH",
                cashRefundAmount = 248_500_000L,
                dateShamsi = "1404/09/12"
            ),
            scenario = ReturnDispositionScenario.REFUND_MONEY
        )
        awaitCondition {
            runBlocking {
                db.inventoryPartEventDao().getAllEventsList().count {
                    it.eventType == InventoryPartEventEntity.EVENT_RETURNED
                } == 2
            }
        }

        val allInv = db.inventoryDao().getAllInventoryList()
        val abRet = allInv.first { it.barcode.startsWith("AB-RET-1-RET") }
        assertEquals("ANG-4455", abRet.assayNumber)
        val abRetEvent = db.inventoryPartEventDao().getEventsForItemSync(abRet.id).single()
        assertEquals("ANG-4455", abRetEvent.assayNumber)
        assertEquals(ingotId, abRetEvent.relatedBatchId)

        val assaySearch = vm.loadGlobalInventoryHistoryPage(searchQuery = "ANG-4455")
        assertTrue(assaySearch.events.any { it.id == abRetEvent.id })

        val coinRet = allInv.first { it.barcode.startsWith("SC-RET-1-1-RET") }
        val coinRetEvent = db.inventoryPartEventDao().getEventsForItemSync(coinRet.id).single()
        assertEquals(coinBatchId, coinRetEvent.relatedBatchId)
        assertTrue(
            "Expected original serials in changeSummary: ${coinRetEvent.changeSummary}",
            coinRetEvent.changeSummary.contains("SC-RET-1-1") && coinRetEvent.changeSummary.contains("SC-RET-1-2")
        )
        val secondSerialSearch = vm.loadGlobalInventoryHistoryPage(searchQuery = "SC-RET-1-2")
        assertTrue(secondSerialSearch.events.any { it.id == coinRetEvent.id })
        Unit
    }
}
