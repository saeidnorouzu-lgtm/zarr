package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupJsonStreamWriter
import com.example.data.backup.StreamingBackupRestoreEngine
import com.example.data.db.AppDatabase
import com.example.data.db.InvoicePageResult
import com.example.data.db.SalesInvoiceEntity
import com.example.data.db.SellerInvoicesPaginationController
import com.example.data.util.InvoiceCardUiModel
import com.example.data.util.SellerInvoicesListProcessor
import com.example.ui.screens.SellerInvoicesBottomSheet
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * تست‌های Compose UI و هماهنگ‌سازی صفحه‌بندی برای سخت‌سازی تکمیلی فاز ۳:
 * ۱) تازه‌سازی خودکار کارت‌های SellerInvoicesBottomSheet در تغییرات متوالی دیتابیس
 *    (شامل ویرایش/پرداخت جزئی بدون تغییر تعداد کل یا آمار تب‌ها، تسویه، ابطال، حذف و بازیابی).
 * ۲) صفحه‌بندی بدون Race Condition و بدون خودلغوی LoadMore در اسکرول سریع، تغییر تب/جستجو،
 *    مرز timestamp برابر و تغییر هم‌زمان دیتابیس.
 * ۳) تست قطعی SellerInvoicesPaginationController برای لغو درخواست‌های قدیمی و پاک‌سازی پرچم‌ها در خطا/لغو.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ZarNegarPhase3HardeningUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var vm: GoldCalculatorViewModel

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getInstance(app)
        withContext(Dispatchers.IO) { db.clearAllTables() }
        vm = GoldCalculatorViewModel(app)
    }

    @After
    fun tearDown() = runBlocking {
        if (::db.isInitialized) {
            runCatching { withContext(Dispatchers.IO) { db.clearAllTables() } }
        }
    }

    private fun pumpUiUntil(timeoutMs: Long = 8_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.mainClock.advanceTimeBy(50L)
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()
        if (!condition()) {
            val roots = runCatching {
                composeTestRule.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes()
                    .mapIndexed { idx, n -> "root#$idx bounds=${n.boundsInRoot} children=${n.children.size}" }
                    .joinToString("; ")
            }.getOrDefault("err")
            val tags = runCatching {
                composeTestRule.onAllNodes(
                    androidx.compose.ui.test.SemanticsMatcher("hasTag") {
                        it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.TestTag)
                    }
                ).fetchSemanticsNodes().take(15).joinToString(",") {
                    "${it.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]}@${it.boundsInWindow}"
                }
            }.getOrDefault("err")
            val texts = runCatching {
                composeTestRule.onAllNodes(
                    androidx.compose.ui.test.SemanticsMatcher("hasText") {
                        it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text)
                    }
                ).fetchSemanticsNodes().take(20).joinToString(" | ") {
                    it.config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { s -> s.text }
                }
            }.getOrDefault("err")
            assertTrue("Condition did not become true within ${timeoutMs}ms | roots=[$roots] | tags=[$tags] | texts=[$texts]", false)
        }
    }

    private fun makeInvoice(
        invoiceNumber: String,
        customerName: String,
        timestamp: Long,
        finalPrice: Long = 10_000_000L,
        paidAmount: Long = 2_000_000L,
        isSettled: Boolean = false,
        isVoided: Boolean = false,
        invoiceType: String = "SELL"
    ): SalesInvoiceEntity = SalesInvoiceEntity(
        invoiceNumber = invoiceNumber,
        dateShamsi = "1404/01/15",
        timestamp = timestamp,
        customerName = customerName,
        customerPhone = "09120001122",
        itemTitle = "النگو ۱۸ عیار",
        goldType = "GOLD_18K",
        carat = 750,
        grossWeight = 5.0,
        netGoldWeight = 5.0,
        pricePerGram = 2_000_000L,
        finalPrice = finalPrice,
        paidAmount = paidAmount,
        remainingAmount = if (isSettled || isVoided) 0L else (finalPrice - paidAmount).coerceAtLeast(0L),
        isSettled = isSettled,
        isVoided = isVoided,
        invoiceType = invoiceType,
        itemsJson = """[{"id":"ZN-100_1","title":"النگو ۱۸ عیار","barcode":"ZN-100","goldType":"GOLD_18K","carat":750,"grossWeight":5.0,"netWeight":5.0,"pricePerGram":2000000,"finalPrice":$finalPrice,"count":1}]"""
    )

    private suspend fun exportDbStreaming(targetFile: File): BackupJsonStreamWriter.StreamingWriteResult {
        return db.withTransaction {
            val source = BackupJsonStreamWriter.PagedDatabaseBackupSource(
                db = db,
                customersCount = db.customerDao().getCustomersCount(),
                invoicesCount = db.salesInvoiceDao().getInvoicesCount(),
                inventoryCount = db.inventoryDao().getInventoryCount(),
                customerCreditsCount = db.customerCreditDao().getCreditsCount(),
                meltBatchesCount = db.meltBatchDao().getMeltBatchesCount(),
                chequesCount = db.chequeDao().getChequesCount(),
                priceAlertsCount = db.priceAlertDao().getAlertsCount(),
                storeSettings = null
            )
            BackupJsonStreamWriter.writeBackupJsonToFileStreaming(
                source = source,
                targetFile = targetFile,
                maxJsonBytes = 64L * 1024L * 1024L,
                maxTotalRecords = 500_000
            )
        }
    }

    @Test
    fun t01_uiAutoRefreshesOnConsecutiveDbMutationsIncludingInPlaceEdits() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SellerInvoicesBottomSheet(
                    viewModel = vm,
                    onDismiss = {}
                )
            }
        }

        val dao = db.salesInvoiceDao()
        val baseTs = 1_750_000_000_000L

        // ۱) درج فاکتور اولیه -> باید به‌صورت خودکار در UI ظاهر شود
        val invId = runBlocking(Dispatchers.IO) {
            dao.insertInvoice(
                makeInvoice(
                    invoiceNumber = "INV-UI-100",
                    customerName = "مشتری تستی اول",
                    timestamp = baseTs,
                    finalPrice = 10_000_000L,
                    paidAmount = 2_000_000L,
                    isSettled = false
                )
            )
        }

        pumpUiUntil {
            composeTestRule.onAllNodesWithText("مشتری تستی اول", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        val initialCardNode = composeTestRule.onNodeWithTag("seller_invoice_card_$invId", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue("Invoice card must have positive rendered size", initialCardNode.size.width > 0 && initialCardNode.size.height > 0)

        // ۲) تغییر متوالی اول (پرداخت جزئی / ویرایش درجا بدون تغییر تعداد کل و بدون تغییر آمار تب‌ها!)
        // در باگ قبلی (Set<String> تکراری) این آپدیت در Compose از دست می‌رفت.
        runBlocking(Dispatchers.IO) {
            val current = dao.getInvoiceById(invId)!!
            dao.updateInvoice(
                current.copy(
                    customerName = "مشتری پرداخت‌جزئی مرحله۱",
                    paidAmount = 4_500_000L,
                    remainingAmount = 5_500_000L,
                    isSettled = false,
                    isVoided = false
                )
            )
        }
        pumpUiUntil {
            composeTestRule.onAllNodesWithText("مشتری پرداخت‌جزئی مرحله۱", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        // ۳) تغییر متوالی دوم (ویرایش دوم درجا باز هم با تعداد ثابت)
        runBlocking(Dispatchers.IO) {
            val current = dao.getInvoiceById(invId)!!
            dao.updateInvoice(
                current.copy(
                    customerName = "مشتری پرداخت‌جزئی مرحله۲",
                    paidAmount = 7_000_000L,
                    remainingAmount = 3_000_000L
                )
            )
        }
        pumpUiUntil {
            composeTestRule.onAllNodesWithText("مشتری پرداخت‌جزئی مرحله۲", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        // ۴) تسویه کامل فاکتور -> نمایش خودکار در تب «تسویه شده»
        runBlocking(Dispatchers.IO) {
            val current = dao.getInvoiceById(invId)!!
            dao.updateInvoice(
                current.copy(
                    customerName = "مشتری تسویه‌شده نهایی",
                    paidAmount = current.finalPrice,
                    remainingAmount = 0L,
                    isSettled = true
                )
            )
        }
        composeTestRule.onNodeWithTag("seller_invoices_tab_settled").performClick()
        pumpUiUntil {
            composeTestRule.onAllNodesWithText("مشتری تسویه‌شده نهایی", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        // ۵) ابطال و مرجوعی فاکتور -> انتقال خودکار به تب «ابطال و مرجوعی»
        runBlocking(Dispatchers.IO) {
            val current = dao.getInvoiceById(invId)!!
            dao.updateInvoice(
                current.copy(
                    customerName = "مشتری ابطال‌شده",
                    isVoided = true,
                    voidReason = "مرجوعی کامل"
                )
            )
        }
        composeTestRule.onNodeWithTag("seller_invoices_tab_voided").performClick()
        pumpUiUntil {
            composeTestRule.onAllNodesWithText("مشتری ابطال‌شده", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        // ۶) حذف فاکتور -> ناپدید شدن خودکار کارت در UI
        runBlocking(Dispatchers.IO) {
            val current = dao.getInvoiceById(invId)!!
            dao.deleteInvoice(current)
        }
        composeTestRule.onNodeWithTag("seller_invoices_tab_all").performClick()
        pumpUiUntil {
            composeTestRule.onAllNodesWithTag("seller_invoice_card_$invId", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }

        // ۷) بازیابی از فایل پشتیبان (Streaming Restore) -> تازه‌سازی خودکار لیست با داده بازیابی‌شده
        val backupFile = File(app.cacheDir, "ui_restore_invalidation_test.json")
        val exportMeta = runBlocking(Dispatchers.IO) {
            dao.insertInvoice(
                makeInvoice(
                    invoiceNumber = "INV-REST-777",
                    customerName = "مشتری بازیابی‌شده از بکاپ",
                    timestamp = baseTs + 5_000L,
                    isSettled = true
                )
            )
            val meta = exportDbStreaming(backupFile)
            dao.deleteAllInvoices()
            meta
        }
        pumpUiUntil {
            composeTestRule.onAllNodesWithText("مشتری بازیابی‌شده از بکاپ", substring = true).fetchSemanticsNodes().isEmpty()
        }

        runBlocking(Dispatchers.IO) {
            StreamingBackupRestoreEngine.executeRestoreTransaction(
                db = db,
                replaceExisting = true,
                stagedBackupJsonFile = backupFile,
                payloadFallback = null,
                expectedTotalRecords = exportMeta.totalRecords,
                restoreCoroutineJob = null,
                expectedJsonSize = exportMeta.bytesWritten,
                expectedJsonSha256 = exportMeta.sha256Hex
            )
        }
        pumpUiUntil {
            composeTestRule.onAllNodesWithText("مشتری بازیابی‌شده از بکاپ", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        backupFile.delete()
    }

    @Test
    fun t02_paginationUiFastScrollEqualTimestampsTabSearchAndConcurrentMutation() {
        val dao = db.salesInvoiceDao()
        val sameBoundaryTs = 1_750_000_500_000L

        val insertedIds = runBlocking(Dispatchers.IO) {
            val batch = (1..95).map { idx ->
                // ایجاد گروه هم‌زمان دقیق در مرز صفحه ۱ و ۲ (ردیف‌های ۵۰ تا ۶۲) جهت تست Keyset با timestamp برابر
                val ts = if (idx in 50..62) {
                    sameBoundaryTs
                } else {
                    1_750_000_000_000L + idx * 10_000L
                }
                val settled = idx % 2 == 0
                makeInvoice(
                    invoiceNumber = "INV-PG-%03d".format(idx),
                    customerName = if (idx == 15) "مشتری ویژه جستجو" else "خریدار شماره $idx",
                    timestamp = ts,
                    isSettled = settled
                )
            }
            dao.insertInvoices(batch)
        }
        assertEquals(95, insertedIds.size)

        composeTestRule.setContent {
            MyApplicationTheme {
                SellerInvoicesBottomSheet(
                    viewModel = vm,
                    onDismiss = {}
                )
            }
        }

        val newestId = insertedIds.last()
        pumpUiUntil {
            composeTestRule.onAllNodesWithTag("seller_invoice_card_$newestId", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // اسکرول به نزدیکی انتهای صفحه اول -> LoadMore باید بدون خودلغوی اجرا شده و صفحه ۲ را بارگذاری کند
        composeTestRule.onNodeWithTag("seller_invoices_list", useUnmergedTree = true).performScrollToIndex(36)
        val page2TargetId = runBlocking(Dispatchers.IO) {
            val allOrdered = dao.getAllInvoicesList()
            allOrdered[54].id
        }
        pumpUiUntil {
            runCatching {
                composeTestRule.onNodeWithTag("seller_invoices_list", useUnmergedTree = true).performScrollToIndex(54)
            }.isSuccess &&
                composeTestRule.onAllNodesWithTag("seller_invoice_card_$page2TargetId", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // جابه‌جایی سریع تب‌ها + جستجو + تغییر هم‌زمان دیتابیس -> باید بدون نشت نتیجه قدیمی و بدون گیرکردن همگرا شود
        composeTestRule.onNodeWithTag("seller_invoices_tab_unsettled").performClick()
        composeTestRule.onNodeWithTag("seller_invoices_tab_settled").performClick()
        composeTestRule.onNodeWithTag("seller_invoices_tab_all").performClick()
        composeTestRule.onNodeWithTag("seller_invoices_search_input").performTextInput("ویژه جستجو")

        val specialId = insertedIds[14] // idx == 15
        pumpUiUntil {
            composeTestRule.onAllNodesWithTag("seller_invoice_card_$specialId", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // تغییر هم‌زمان دیتابیس روی همان فاکتور در حین فیلتر جستجو
        runBlocking(Dispatchers.IO) {
            val inv = dao.getInvoiceById(specialId)!!
            dao.updateInvoice(inv.copy(customerName = "مشتری ویژه جستجو - آپدیت هم‌زمان"))
        }
        pumpUiUntil {
            composeTestRule.onAllNodesWithText("آپدیت هم‌زمان", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("seller_invoices_search_input").performTextClearance()
        pumpUiUntil {
            composeTestRule.onAllNodesWithTag("seller_invoice_card_$newestId", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun t03_paginationControllerPreventsStaleLeakageAndAlwaysClearsLoadingFlags() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            fun card(id: Long, ts: Long, name: String): InvoiceCardUiModel =
                SellerInvoicesListProcessor.buildCardUiModel(
                    makeInvoice("INV-$id", name, ts).copy(id = id)
                )

            val gateFilterA = CompletableDeferred<Unit>()
            val gateFilterB = CompletableDeferred<Unit>()
            val gateLoadMore = CompletableDeferred<Unit>()
            val gateRefreshAfterLoadMore = CompletableDeferred<Unit>()
            val callCounter = AtomicInteger(0)

            val controller = SellerInvoicesPaginationController(
                scope = scope,
                pageSize = 2
            ) { tab, _, query, _, cursorId, _ ->
                callCounter.incrementAndGet()
                when {
                    query == "SLOW_A" -> {
                        gateFilterA.await()
                        InvoicePageResult(
                            items = listOf(card(901L, 1000L, "STALE_A")),
                            hasMore = false,
                            lastTimestamp = 1000L,
                            lastId = 901L
                        )
                    }
                    query == "FAST_B" -> {
                        gateFilterB.await()
                        InvoicePageResult(
                            items = listOf(card(10L, 5000L, "FRESH_B1"), card(9L, 5000L, "FRESH_B2")),
                            hasMore = true,
                            lastTimestamp = 5000L,
                            lastId = 9L
                        )
                    }
                    query == "LOADMORE_RACE" && cursorId == null && tab == 0 -> {
                        InvoicePageResult(
                            items = listOf(card(20L, 6000L, "P1_A"), card(19L, 6000L, "P1_B")),
                            hasMore = true,
                            lastTimestamp = 6000L,
                            lastId = 19L
                        )
                    }
                    query == "LOADMORE_RACE" && cursorId != null -> {
                        gateLoadMore.await()
                        InvoicePageResult(
                            items = listOf(card(18L, 6000L, "STALE_P2")),
                            hasMore = false,
                            lastTimestamp = 6000L,
                            lastId = 18L
                        )
                    }
                    query == "LOADMORE_RACE" && tab == 1 -> {
                        gateRefreshAfterLoadMore.await()
                        InvoicePageResult(
                            items = listOf(card(30L, 9000L, "NEW_TAB_ITEM")),
                            hasMore = false,
                            lastTimestamp = 9000L,
                            lastId = 30L
                        )
                    }
                    query == "FAIL_ME" -> {
                        throw IllegalStateException("Simulated IO failure")
                    }
                    else -> InvoicePageResult(emptyList(), false, 0L, 0L)
                }
            }

            // ۱) فیلتر قدیمی (A کند، B سریع) نباید نتیجه B را بازنویسی کند
            controller.requestRefresh(0, "ALL", "SLOW_A")
            val jobB = controller.requestRefresh(0, "ALL", "FAST_B")
            gateFilterB.complete(Unit)
            jobB.join()
            gateFilterA.complete(Unit)

            assertEquals(listOf(10L, 9L), controller.state.value.items.map { it.invoice.id })
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.isLoadingMore)

            // ۲) تداخل LoadMore با Refresh جدید (تغییر تب یا invalidation دیتابیس حین LoadMore)
            controller.requestRefresh(0, "ALL", "LOADMORE_RACE").join()
            assertEquals(listOf(20L, 19L), controller.state.value.items.map { it.invoice.id })

            val loadMoreJob = controller.requestLoadMore()
            assertTrue(loadMoreJob != null)
            assertTrue(controller.state.value.isLoadingMore)

            val refreshJob = controller.requestRefresh(1, "ALL", "LOADMORE_RACE")
            assertFalse("LoadMore flag must clear immediately on new Refresh", controller.state.value.isLoadingMore)
            gateRefreshAfterLoadMore.complete(Unit)
            refreshJob.join()
            gateLoadMore.complete(Unit)
            loadMoreJob!!.join()

            assertEquals(listOf(30L), controller.state.value.items.map { it.invoice.id })
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.isLoadingMore)

            // ۳) خطا در Refresh -> پرچم‌های loading هرگز نباید گیر کنند
            controller.requestRefresh(0, "ALL", "FAIL_ME").join()
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.isLoadingMore)
            assertTrue(controller.state.value.lastErrorMessage?.contains("Simulated IO failure") == true)

            controller.requestRefresh(0, "ALL", "LOADMORE_RACE").join()
            assertEquals(listOf(20L, 19L), controller.state.value.items.map { it.invoice.id })
            assertEquals(null, controller.state.value.lastErrorMessage)
        } finally {
            scope.cancel()
        }
    }
}
