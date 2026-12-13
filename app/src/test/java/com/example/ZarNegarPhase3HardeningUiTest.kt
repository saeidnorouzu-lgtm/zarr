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

    @Test
    fun t04_slowSameFilterRefreshBlocksLoadMorePreventsFilterLeakageAndSupportsSafeRetry(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            fun card(id: Long, ts: Long, name: String): InvoiceCardUiModel =
                SellerInvoicesListProcessor.buildCardUiModel(
                    makeInvoice("INV-$id", name, ts).copy(id = id)
                )

            val slowSameFilterRefreshGate = CompletableDeferred<Unit>()
            val slowFilterChangeGate = CompletableDeferred<Unit>()
            var refreshRound = 0
            var loadMoreCalls = 0
            var failNextLoadMore = false
            var failNextRefresh = false

            val controller = SellerInvoicesPaginationController(
                scope = scope,
                pageSize = 2
            ) { tab, _, query, _, cursorId, _ ->
                if (cursorId == null) {
                    if (failNextRefresh) {
                        throw IllegalStateException("Transient refresh failure")
                    }
                    when (tab) {
                        0 -> {
                            refreshRound++
                            if (refreshRound == 1) {
                                InvoicePageResult(
                                    items = listOf(card(100L, 10_000L, "اول"), card(99L, 9_000L, "دوم")),
                                    hasMore = true,
                                    lastTimestamp = 9_000L,
                                    lastId = 99L
                                )
                            } else {
                                // Refresh کند با فیلتر ثابت و لیست غیرخالی
                                slowSameFilterRefreshGate.await()
                                InvoicePageResult(
                                    items = listOf(card(101L, 11_000L, "جدید"), card(100L, 10_000L, "اول"), card(99L, 9_000L, "دوم")),
                                    hasMore = true,
                                    lastTimestamp = 9_000L,
                                    lastId = 99L
                                )
                            }
                        }
                        2 -> {
                            slowFilterChangeGate.await()
                            InvoicePageResult(
                                items = listOf(card(200L, 20_000L, "تسویه‌شده")),
                                hasMore = false,
                                lastTimestamp = 20_000L,
                                lastId = 200L
                            )
                        }
                        else -> InvoicePageResult(emptyList(), false, 0L, 0L)
                    }
                } else {
                    loadMoreCalls++
                    if (failNextLoadMore) {
                        throw IllegalStateException("Transient loadMore failure")
                    }
                    if (cursorId == 99L) {
                        InvoicePageResult(
                            items = listOf(card(98L, 8_000L, "سوم"), card(97L, 7_000L, "چهارم")),
                            hasMore = true,
                            lastTimestamp = 7_000L,
                            lastId = 97L
                        )
                    } else {
                        InvoicePageResult(
                            items = listOf(card(96L, 6_000L, "پنجم")),
                            hasMore = false,
                            lastTimestamp = 6_000L,
                            lastId = 96L
                        )
                    }
                }
            }

            // ۱) بارگذاری اولیه لیست غیرخالی
            controller.requestRefresh(0, "ALL", "", visibleEndIndex = -1).join()
            assertEquals(listOf(100L, 99L), controller.state.value.items.map { it.invoice.id })
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.showBlockingLoading)

            // ۲) شروع Refresh کند با فیلتر ثابت و اسکرول نزدیک انتهای لیست (visibleEndIndex = 1)
            val sameFilterRefreshJob = controller.requestRefresh(0, "ALL", "", visibleEndIndex = 1)
            val duringSlowRefresh = controller.state.value
            assertTrue("isRefreshing must be true during same-filter refresh", duringSlowRefresh.isRefreshing)
            assertFalse("showBlockingLoading must stay false on same-filter non-empty refresh to preserve list/scroll", duringSlowRefresh.showBlockingLoading)
            assertEquals("Existing items must stay visible during same-filter refresh", listOf(100L, 99L), duringSlowRefresh.items.map { it.invoice.id })

            // تلاش هم‌زمان LoadMore با Cursor قبلی هنگام اجرای Refresh کند -> باید کاملاً مسدود شود
            val blockedLoadMore = controller.requestLoadMore()
            assertEquals("LoadMore MUST be blocked while same-filter Refresh is in flight", null, blockedLoadMore)
            assertEquals("Loader must NOT execute LoadMore during in-flight Refresh", 0, loadMoreCalls)
            assertFalse(controller.state.value.isLoadingMore)

            // اتمام Refresh کند -> وضعیت تازه می‌شود و سپس LoadMore با Generation جدید و یکتا مجاز می‌شود
            slowSameFilterRefreshGate.complete(Unit)
            sameFilterRefreshJob.join()
            val genAfterRefresh = controller.state.value.activeGeneration
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.showBlockingLoading)
            assertEquals(listOf(101L, 100L, 99L), controller.state.value.items.map { it.invoice.id })

            val validLoadMore = controller.requestLoadMore()
            assertTrue("LoadMore must succeed after Refresh completes", validLoadMore != null)
            validLoadMore!!.join()
            assertEquals(1, loadMoreCalls)
            assertTrue("LoadMore must receive a strictly newer unique generation", controller.state.value.activeGeneration > genAfterRefresh)
            assertEquals(listOf(101L, 100L, 99L, 98L, 97L), controller.state.value.items.map { it.invoice.id })

            // ۳) خطای LoadMore -> جلوگیری از حلقه Retry خودکار بی‌پایان + موفقیت Retry دستی
            failNextLoadMore = true
            controller.requestLoadMore()!!.join()
            assertEquals(2, loadMoreCalls)
            assertFalse(controller.state.value.isLoadingMore)
            assertTrue(controller.state.value.autoLoadMorePaused)
            assertTrue(controller.state.value.lastErrorMessage?.contains("Transient loadMore failure") == true)

            // فراخوانی‌های خودکار مجدد نباید حلقه Retry بی‌پایان بسازند
            assertEquals(null, controller.requestLoadMore(isManualRetry = false))
            assertEquals(null, controller.requestLoadMore(isManualRetry = false))
            assertEquals(2, loadMoreCalls)

            // تلاش مجدد دستی پس از رفع خطا باید صفحه بعدی را بارگذاری کند
            failNextLoadMore = false
            val manualRetryJob = controller.retry()
            assertTrue(manualRetryJob != null)
            manualRetryJob!!.join()
            assertEquals(3, loadMoreCalls)
            assertFalse(controller.state.value.autoLoadMorePaused)
            assertEquals(null, controller.state.value.lastErrorMessage)
            assertEquals(listOf(101L, 100L, 99L, 98L, 97L, 96L), controller.state.value.items.map { it.invoice.id })

            // ۴) تغییر فیلتر -> آیتم‌های فیلتر قبلی فوراً پاک می‌شوند تا زیر عنوان فیلتر جدید نمایش داده نشوند
            val filterChangeJob = controller.requestRefresh(2, "ALL", "")
            val duringFilterChange = controller.state.value
            assertTrue("Previous filter items must NOT remain visible under new filter", duringFilterChange.items.isEmpty())
            assertTrue(duringFilterChange.isRefreshing)
            assertTrue(duringFilterChange.showBlockingLoading)
            assertEquals(0L, duringFilterChange.lastCursorId)
            assertEquals(null, controller.requestLoadMore())

            slowFilterChangeGate.complete(Unit)
            filterChangeJob.join()
            assertEquals(listOf(200L), controller.state.value.items.map { it.invoice.id })
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.showBlockingLoading)

            // ۵) خطای Refresh + تلاش مجدد دستی با retry()
            failNextRefresh = true
            controller.requestRefresh(1, "ALL", "").join()
            assertTrue(controller.state.value.isRefreshError)
            assertTrue(controller.state.value.lastErrorMessage?.contains("Transient refresh failure") == true)
            assertFalse(controller.state.value.isRefreshing)
            assertFalse(controller.state.value.showBlockingLoading)

            failNextRefresh = false
            controller.retry()!!.join()
            assertFalse(controller.state.value.isRefreshError)
            assertEquals(null, controller.state.value.lastErrorMessage)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun t05_sameFilterRefreshFailureOnNonEmptyListBlocksLoadMorePreservesListAndRecoversCleanly(): Unit = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            fun card(id: Long, ts: Long, name: String): InvoiceCardUiModel =
                SellerInvoicesListProcessor.buildCardUiModel(
                    makeInvoice("INV-$id", name, ts).copy(id = id)
                )

            var refreshAttempt = 0
            var loadMoreCalls = 0

            val controller = SellerInvoicesPaginationController(
                scope = scope,
                pageSize = 2
            ) { _, _, _, _, cursorId, _ ->
                if (cursorId == null) {
                    refreshAttempt++
                    when (refreshAttempt) {
                        1 -> InvoicePageResult(
                            items = listOf(card(100L, 10_000L, "اول"), card(99L, 9_000L, "دوم")),
                            hasMore = true,
                            lastTimestamp = 9_000L,
                            lastId = 99L
                        )
                        2 -> throw IllegalStateException("Same-filter refresh DB failure")
                        else -> InvoicePageResult(
                            items = listOf(card(101L, 11_000L, "جدید"), card(100L, 10_000L, "اول"), card(99L, 9_000L, "دوم")),
                            hasMore = true,
                            lastTimestamp = 9_000L,
                            lastId = 99L
                        )
                    }
                } else {
                    loadMoreCalls++
                    when (cursorId) {
                        99L -> InvoicePageResult(
                            items = listOf(card(98L, 8_000L, "سوم"), card(97L, 7_000L, "چهارم")),
                            hasMore = true,
                            lastTimestamp = 7_000L,
                            lastId = 97L
                        )
                        97L -> InvoicePageResult(
                            items = listOf(card(96L, 6_000L, "پنجم")),
                            hasMore = false,
                            lastTimestamp = 6_000L,
                            lastId = 96L
                        )
                        else -> InvoicePageResult(emptyList(), false, 0L, 0L)
                    }
                }
            }

            // ۱) بارگذاری موفق اولیه: لیست غیرخالی با hasMore = true
            controller.requestRefresh(0, "ALL", "", visibleEndIndex = -1).join()
            assertEquals(listOf(100L, 99L), controller.state.value.items.map { it.invoice.id })
            assertTrue(controller.state.value.hasMore)
            assertFalse(controller.state.value.isRefreshError)
            assertFalse(controller.state.value.autoLoadMorePaused)

            // ۲) شکست Refresh با فیلتر ثابت و لیست غیرخالی -> لیست حفظ می‌شود، خطا ثبت می‌شود و LoadMore کاملاً مسدود می‌شود
            controller.requestRefresh(0, "ALL", "", visibleEndIndex = 1).join()
            val failedState = controller.state.value
            assertEquals("Existing list items must be preserved on same-filter Refresh failure", listOf(100L, 99L), failedState.items.map { it.invoice.id })
            assertTrue("hasMore must remain intact", failedState.hasMore)
            assertTrue("isRefreshError must be true", failedState.isRefreshError)
            assertTrue("autoLoadMorePaused must be true after Refresh failure", failedState.autoLoadMorePaused)
            assertTrue(failedState.lastErrorMessage?.contains("Same-filter refresh DB failure") == true)
            assertFalse(failedState.isRefreshing)
            assertFalse(failedState.showBlockingLoading)

            // ۳) تلاش برای LoadMore (هم خودکار و هم دستی) تا پیش از Refresh موفق ممنوع است و خطای Refresh را پاک نمی‌کند
            assertEquals(null, controller.requestLoadMore(isManualRetry = false))
            assertEquals(null, controller.requestLoadMore(isManualRetry = true))
            assertEquals("LoadMore must NOT execute while Refresh is in error state", 0, loadMoreCalls)
            assertTrue("Refresh error must NOT be cleared by blocked LoadMore", controller.state.value.isRefreshError)
            assertTrue(controller.state.value.lastErrorMessage?.contains("Same-filter refresh DB failure") == true)

            // ۴) Retry موفق Refresh -> خطا پاک می‌شود و لیست به‌روزرسانی می‌گردد
            val retryJob = controller.retry()
            assertTrue("retry() must launch Refresh recovery", retryJob != null)
            retryJob!!.join()
            val recoveredState = controller.state.value
            assertFalse(recoveredState.isRefreshError)
            assertFalse(recoveredState.autoLoadMorePaused)
            assertEquals(null, recoveredState.lastErrorMessage)
            assertEquals(listOf(101L, 100L, 99L), recoveredState.items.map { it.invoice.id })
            assertTrue(recoveredState.hasMore)

            // ۵) پس از Retry موفق، ادامه صفحه‌بندی تا انتها بدون رکورد تکراری یا جاافتاده
            controller.requestLoadMore()!!.join()
            controller.requestLoadMore()!!.join()
            assertEquals(2, loadMoreCalls)
            assertFalse(controller.state.value.hasMore)
            assertEquals(listOf(101L, 100L, 99L, 98L, 97L, 96L), controller.state.value.items.map { it.invoice.id })
        } finally {
            scope.cancel()
        }
    }
}
