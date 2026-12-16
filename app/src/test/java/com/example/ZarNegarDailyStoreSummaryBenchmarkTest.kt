package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.DailyStoreSummaryRepository
import com.example.data.db.GoldItemEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.StartupState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * بنچمارک واقعی عملکرد نوار خلاصه روزانه فروشگاه روی سه دیتاست Light / Medium / Heavy:
 * - Light:  100 کالا، 500 فاکتور، 100 مشتری
 * - Medium: 1,000 کالا، 5,000 فاکتور، 1,000 مشتری
 * - Heavy:  10,000 کالا، 50,000 فاکتور، 5,000 مشتری + 10,000 اعتبار + 5,000 چک + 20,000 قسط
 *
 * گزارش دقیق: زمان اجرای کوئری‌ها، EXPLAIN QUERY PLAN، تعداد کوئری‌ها، مصرف حافظه،
 * تعداد کوئری در Portrait و ON_STOP، و تأثیر بر Startup.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarDailyStoreSummaryBenchmarkTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAppPrefs()
        DailyStoreSummaryRepository.resetDiagnosticCounters()
    }

    @After
    fun tearDown() {
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAppPrefs()
        DailyStoreSummaryRepository.resetDiagnosticCounters()
    }

    private fun clearAppPrefs() {
        listOf(
            "gold_appearance_settings_prefs",
            "zarringar_security_prefs",
            "seller_profile_prefs",
            "inventory_prefs",
            "store_detection_prefs",
            "gold_rating_prefs",
            "gold_welcome_prefs",
            "gold_news_bookmarks_prefs",
            "news_alert_prefs"
        ).forEach { name ->
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun resetAppDatabaseSingleton() {
        try {
            Thread.sleep(100L)
            val companionField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            companionField.isAccessible = true
            val existing = companionField.get(null) as? AppDatabase
            existing?.close()
            companionField.set(null, null)
        } catch (_: Exception) {
        }
    }

    private fun clearViewModel(vm: GoldCalculatorViewModel) {
        try {
            val store = androidx.lifecycle.ViewModelStore()
            val mapField = androidx.lifecycle.ViewModelStore::class.java.getDeclaredField("map")
            mapField.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val map = mapField.get(store) as MutableMap<String, androidx.lifecycle.ViewModel>
            map["daily_bench"] = vm
            store.clear()
        } catch (_: Throwable) {
        }
    }

    private fun forceGcAndUsedHeapMb(): Double {
        System.gc()
        Thread.sleep(30L)
        System.gc()
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    }

    private fun waitForViewModelReady(vm: GoldCalculatorViewModel, timeoutMs: Long = 5000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val s = vm.startupState.value
            if (s is StartupState.Ready || s is StartupState.DowngradeBlocked || s is StartupState.Error) {
                return
            }
            Thread.sleep(10L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun seedDataset(
        nowMs: Long,
        inventoryCount: Int,
        invoiceCount: Int,
        customerCount: Int,
        creditCount: Int,
        chequeCount: Int,
        installmentsTarget: Int
    ): AppDatabase {
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        val db = AppDatabase.getInstance(app)
        val sqlite = db.openHelper.writableDatabase
        val window = DailyStoreSummaryRepository.computeTimeWindow(nowMs)
        val todayBase = window.startOfTodayMs + 3_600_000L
        val pastBase = window.startOfTodayMs - 90L * 86_400_000L

        sqlite.beginTransaction()
        try {
            if (customerCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO customers (id, name, phone, createdAt, totalPurchasesCount, totalPurchasesAmount, bankAccountsJson) VALUES (?,?,?,?,?,?,?)"
                )
                for (i in 1..customerCount) {
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindString(2, "مشتری $i")
                    stmt.bindString(3, String.format(Locale.US, "0912%07d", i))
                    stmt.bindLong(4, pastBase + i * 1000L)
                    stmt.bindLong(5, 1L)
                    stmt.bindLong(6, 50_000_000L)
                    stmt.bindString(7, "")
                    stmt.executeInsert()
                }
            }

            if (inventoryCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO inventory (id, parentId, barcode, title, goldType, weight, carat, stoneWeight, netWeight, wagePercent, wageAmount, purchasePricePerGram, status, createdAt, soldTimestamp, soldInvoiceNumber, notes, imageUri, profitPercent, quantity, accessories, location, meltingFee, burnedExpense, assayNumber, isActive, serialBarcodes, soldSerialBarcodes) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                for (i in 1..inventoryCount) {
                    val isManualAbshodehToday = (i == inventoryCount)
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindLong(2, 0L)
                    stmt.bindString(3, "ZN-DS-$i")
                    stmt.bindString(4, if (isManualAbshodehToday) "آبشده دستی" else "مدل طلا $i")
                    stmt.bindString(5, if (isManualAbshodehToday) "GOLD_MELTED" else "GOLD_18K")
                    stmt.bindDouble(6, 5.0)
                    stmt.bindLong(7, 750L)
                    stmt.bindDouble(8, 0.0)
                    stmt.bindDouble(9, 5.0)
                    stmt.bindDouble(10, 10.0)
                    stmt.bindLong(11, 0L)
                    stmt.bindLong(12, 10_000_000L)
                    stmt.bindString(13, GoldItemEntity.STATUS_AVAILABLE)
                    stmt.bindLong(14, if (isManualAbshodehToday) todayBase else pastBase + i * 1000L)
                    stmt.bindLong(15, 0L)
                    stmt.bindString(16, "")
                    stmt.bindString(17, "")
                    stmt.bindString(18, "")
                    stmt.bindDouble(19, 7.0)
                    stmt.bindLong(20, 1L)
                    stmt.bindString(21, "")
                    stmt.bindString(22, GoldItemEntity.LOCATION_SHOWCASE)
                    stmt.bindLong(23, if (isManualAbshodehToday) 250_000L else 0L)
                    stmt.bindLong(24, if (isManualAbshodehToday) 150_000L else 0L)
                    stmt.bindString(25, "")
                    stmt.bindLong(26, 1L)
                    stmt.bindString(27, "")
                    stmt.bindString(28, "")
                    stmt.executeInsert()
                }
            }

            if (invoiceCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO sales_invoices (id, invoiceNumber, dateShamsi, timestamp, customerId, customerName, customerPhone, itemTitle, goldType, carat, grossWeight, stoneDeductionWeight, netGoldWeight, pricePerGram, mesghalPrice, wagePercent, wageAmount, profitPercent, profitAmount, taxPercent, taxAmount, accessoriesPrice, discountAmount, finalPrice, notes, paymentMethod, installmentPrepaymentMethod, paidAmount, remainingAmount, isSettled, dueDateShamsi, dueTimestamp, hasDueReminder, bankAccountInfo, itemsJson, installmentsJson, invoiceType, isVoided, voidReason, voidTimestamp, returnedItemsJson, refundReceiptJson, appliedCreditId, appliedCreditAmount, appliedCreditDetailsJson, creditRefundToCustomerAmount, creditRefundToCustomerMethod, creditRefundToCustomerInfo, replacedByInvoiceNumber, replacesInvoiceNumber) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                val todayCount = minOf(30, invoiceCount / 10).coerceAtLeast(10)
                val installmentsPerInv = 4
                val installmentInvoicesTarget = installmentsTarget / installmentsPerInv
                val sampleInstallmentsJson = """[{"id":"i1","installmentNumber":1,"amount":5000000,"dueDateShamsi":"1405/10/01","dueTimestamp":1800000000000,"isPaid":false},{"id":"i2","installmentNumber":2,"amount":5000000,"dueDateShamsi":"1405/11/01","dueTimestamp":1802592000000,"isPaid":false},{"id":"i3","installmentNumber":3,"amount":5000000,"dueDateShamsi":"1405/12/01","dueTimestamp":1805184000000,"isPaid":false},{"id":"i4","installmentNumber":4,"amount":5000000,"dueDateShamsi":"1406/01/01","dueTimestamp":1807776000000,"isPaid":false}]"""

                for (i in 1..invoiceCount) {
                    val isToday = i > (invoiceCount - todayCount)
                    val ts = if (isToday) todayBase + (i - (invoiceCount - todayCount)) * 60_000L else pastBase + (i.toLong() * 120_000L)
                    val isBuy = (i % 4 == 0)
                    val isVoided = !isBuy && (i % 15 == 0)
                    val hasInst = !isBuy && !isVoided && i <= installmentInvoicesTarget
                    val netW = 4.0 + (i % 5) * 0.5
                    val wage = if (isBuy) 0L else 4_000_000L
                    val profit = if (isBuy) 0L else 3_000_000L
                    val finalP = if (isBuy) 40_000_000L else 47_000_000L

                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindString(2, if (isBuy) "BUY-$i" else "INV-$i")
                    stmt.bindString(3, "1405/09/24")
                    stmt.bindLong(4, ts)
                    stmt.bindLong(5, ((i % customerCount.coerceAtLeast(1)) + 1).toLong())
                    stmt.bindString(6, "مشتری $i")
                    stmt.bindString(7, "09120000001")
                    stmt.bindString(8, "طلای ۱۸ عیار")
                    stmt.bindString(9, "GOLD_18K")
                    stmt.bindLong(10, 750L)
                    stmt.bindDouble(11, netW)
                    stmt.bindDouble(12, 0.0)
                    stmt.bindDouble(13, netW)
                    stmt.bindLong(14, 10_000_000L)
                    stmt.bindLong(15, 43_318_000L)
                    stmt.bindDouble(16, if (isBuy) 0.0 else 10.0)
                    stmt.bindLong(17, wage)
                    stmt.bindDouble(18, if (isBuy) 0.0 else 7.0)
                    stmt.bindLong(19, profit)
                    stmt.bindDouble(20, 0.0)
                    stmt.bindLong(21, 0L)
                    stmt.bindLong(22, 0L)
                    stmt.bindLong(23, 0L)
                    stmt.bindLong(24, finalP)
                    stmt.bindString(25, "")
                    stmt.bindString(26, if (hasInst) "INSTALLMENT" else "CASH")
                    stmt.bindString(27, "POS")
                    stmt.bindLong(28, if (hasInst) 27_000_000L else finalP)
                    stmt.bindLong(29, if (hasInst) 20_000_000L else 0L)
                    stmt.bindLong(30, if (hasInst) 0L else 1L)
                    stmt.bindString(31, if (hasInst) "1405/10/01" else "")
                    stmt.bindLong(32, if (hasInst) todayBase + 15L * 86_400_000L else 0L)
                    stmt.bindLong(33, if (hasInst) 1L else 0L)
                    stmt.bindString(34, "")
                    stmt.bindString(35, "")
                    stmt.bindString(36, if (hasInst) sampleInstallmentsJson else "")
                    stmt.bindString(37, if (isBuy) "BUY" else "SELL")
                    stmt.bindLong(38, if (isVoided) 1L else 0L)
                    stmt.bindString(39, "")
                    stmt.bindLong(40, 0L)
                    stmt.bindString(41, "")
                    stmt.bindString(42, "")
                    stmt.bindLong(43, 0L)
                    stmt.bindLong(44, 0L)
                    stmt.bindString(45, "")
                    stmt.bindLong(46, 0L)
                    stmt.bindString(47, "")
                    stmt.bindString(48, "")
                    stmt.bindString(49, "")
                    stmt.bindString(50, "")
                    stmt.executeInsert()
                }
            }

            if (creditCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO customer_credits (id, customerId, customerName, customerPhone, sourceInvoiceId, sourceInvoiceNumber, sourceDateShamsi, sourceTimestamp, returnedItemsJson, originalAmount, usedAmount, originalNetWeight, originalPricePerGram, notes, status, consumedInvoiceId, consumedInvoiceNumber, consumedTimestamp, consumedDateShamsi, todayGoldPrice18kUsed, revaluedCreditAmount, newInvoiceFinalPrice, settlementDirection, netDifferenceAmount, refundToCustomerMethod, refundToCustomerInfo, creditKind, originType, manualPaymentMethod, createdAt) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                for (i in 1..creditCount) {
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindLong(2, ((i % customerCount.coerceAtLeast(1)) + 1).toLong())
                    stmt.bindString(3, "مشتری $i")
                    stmt.bindString(4, "09120000001")
                    stmt.bindLong(5, 0L)
                    stmt.bindString(6, "")
                    stmt.bindString(7, "1405/09/01")
                    stmt.bindLong(8, pastBase + i * 1000L)
                    stmt.bindString(9, "")
                    stmt.bindLong(10, 5_000_000L)
                    stmt.bindLong(11, 0L)
                    stmt.bindDouble(12, 0.0)
                    stmt.bindLong(13, 0L)
                    stmt.bindString(14, "")
                    stmt.bindString(15, "ACTIVE")
                    stmt.bindLong(16, 0L)
                    stmt.bindString(17, "")
                    stmt.bindLong(18, 0L)
                    stmt.bindString(19, "")
                    stmt.bindLong(20, 0L)
                    stmt.bindLong(21, 0L)
                    stmt.bindLong(22, 0L)
                    stmt.bindString(23, "")
                    stmt.bindLong(24, 0L)
                    stmt.bindString(25, "")
                    stmt.bindString(26, "")
                    stmt.bindString(27, "FIXED_TOMAN")
                    stmt.bindString(28, "MANUAL_DEPOSIT")
                    stmt.bindString(29, "CASH")
                    stmt.bindLong(30, pastBase + i * 1000L)
                    stmt.executeInsert()
                }
            }

            if (chequeCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO cheques (id, type, chequeNumber, bankName, accountHolder, amount, issueDateShamsi, dueDateShamsi, dueTimestamp, status, hasAlarm, alarmDaysBefore, description, registeredDateShamsi, createdAt) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                for (i in 1..chequeCount) {
                    val isUpcoming = i <= 7
                    val dueTs = when {
                        isUpcoming -> window.startOfTodayMs + (i - 1) * 86_400_000L + 36_000_000L
                        i % 2 == 0 -> window.startOfTodayMs + (10 + (i % 120)) * 86_400_000L
                        else -> window.startOfTodayMs - (1 + (i % 60)) * 86_400_000L
                    }
                    val status = when {
                        isUpcoming -> ChequeEntity.STATUS_IN_PROGRESS
                        i % 3 == 0 -> ChequeEntity.STATUS_PASSED
                        else -> ChequeEntity.STATUS_IN_PROGRESS
                    }
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindString(2, if (i % 2 == 0) ChequeEntity.TYPE_RECEIVABLE else ChequeEntity.TYPE_PAYABLE)
                    stmt.bindString(3, "CHQ-$i")
                    stmt.bindString(4, "بانک ملی")
                    stmt.bindString(5, "طرف حساب $i")
                    stmt.bindLong(6, 25_000_000L)
                    stmt.bindString(7, "1405/09/01")
                    stmt.bindString(8, "1405/09/25")
                    stmt.bindLong(9, dueTs)
                    stmt.bindString(10, status)
                    stmt.bindLong(11, 1L)
                    stmt.bindLong(12, 1L)
                    stmt.bindString(13, "")
                    stmt.bindString(14, "1405/09/01")
                    stmt.bindLong(15, pastBase + i * 1000L)
                    stmt.executeInsert()
                }
            }

            // ۵۰ بوته ذوب تاریخی + ۱ بوته تکمیل‌شده امروز
            val meltStmt = sqlite.compileStatement(
                "INSERT INTO melt_batches (id, abshodehFamilyId, abshodehBarcode, title, status, sourceItemIdsCsv, sourceBarcodesSummary, sourceItemCount, inputGrossWeight, inputStoneWeight, inputNetWeight, inputWeight750Eq, weightedAvgPurchasePricePerGram, totalRawPurchaseValue, lostPurchaseWageTotal, lostAccessoriesTotal, lostStoneValueTotal, meltingFeeTotal, totalCostBasis, outputNetWeight, outputCarat, outputWeight750Eq, weightDiff750Eq, ingotCount, ingotWeightsSummary, assayNumber, marketGoldPrice18kUsed, outputMarketValueTotal, weightChangeValueToman, totalValueDropToman, netMeltProfitOrLoss, sentAt, completedAt, notes) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
            )
            for (m in 1..50) {
                val isTodayMelt = (m == 50)
                meltStmt.clearBindings()
                meltStmt.bindLong(1, m.toLong())
                meltStmt.bindLong(2, 0L)
                meltStmt.bindString(3, "MLT-$m")
                meltStmt.bindString(4, "بوته ذوب $m")
                meltStmt.bindString(5, MeltBatchEntity.STATUS_COMPLETED)
                meltStmt.bindString(6, "")
                meltStmt.bindString(7, "")
                meltStmt.bindLong(8, 2L)
                meltStmt.bindDouble(9, 10.0)
                meltStmt.bindDouble(10, 0.0)
                meltStmt.bindDouble(11, 10.0)
                meltStmt.bindDouble(12, 10.0)
                meltStmt.bindLong(13, 10_000_000L)
                meltStmt.bindLong(14, 100_000_000L)
                meltStmt.bindLong(15, 0L)
                meltStmt.bindLong(16, 0L)
                meltStmt.bindLong(17, 0L)
                meltStmt.bindLong(18, 200_000L)
                meltStmt.bindLong(19, 100_200_000L)
                meltStmt.bindDouble(20, 9.95)
                meltStmt.bindLong(21, 750L)
                meltStmt.bindDouble(22, 9.95)
                meltStmt.bindDouble(23, -0.05)
                meltStmt.bindLong(24, 1L)
                meltStmt.bindString(25, "")
                meltStmt.bindString(26, "")
                meltStmt.bindLong(27, 10_000_000L)
                meltStmt.bindLong(28, 99_500_000L)
                meltStmt.bindLong(29, -500_000L)
                meltStmt.bindLong(30, 200_000L)
                meltStmt.bindLong(31, -700_000L)
                meltStmt.bindLong(32, if (isTodayMelt) todayBase else pastBase + m * 1000L)
                meltStmt.bindLong(33, if (isTodayMelt) todayBase + 1000L else pastBase + m * 1000L)
                meltStmt.bindString(34, "")
                meltStmt.executeInsert()
            }

            sqlite.setTransactionSuccessful()
        } finally {
            sqlite.endTransaction()
        }
        return db
    }

    private fun explainQueryPlan(db: SupportSQLiteDatabase, sql: String, args: Array<Any>): String {
        val lines = mutableListOf<String>()
        db.query("EXPLAIN QUERY PLAN $sql", args).use { cursor ->
            val detailIdx = cursor.getColumnIndex("detail")
            while (cursor.moveToNext()) {
                val detail = if (detailIdx >= 0) cursor.getString(detailIdx) else cursor.getString(cursor.columnCount - 1)
                lines.add(detail)
            }
        }
        return lines.joinToString(" | ")
    }

    @Test
    fun b01_benchmarkLightMediumHeavyAndExplainQueryPlans() = runBlocking {
        val now = System.currentTimeMillis()
        val window = DailyStoreSummaryRepository.computeTimeWindow(now)

        data class DatasetSpec(
            val name: String,
            val inventory: Int,
            val invoices: Int,
            val customers: Int,
            val credits: Int,
            val cheques: Int,
            val installments: Int
        )

        val specs = listOf(
            DatasetSpec("Light", 100, 500, 100, 100, 50, 200),
            DatasetSpec("Medium", 1_000, 5_000, 1_000, 1_000, 500, 2_000),
            DatasetSpec("Heavy", 10_000, 50_000, 5_000, 10_000, 5_000, 20_000)
        )

        println("=== DAILY_STORE_SUMMARY_BENCHMARK_START ===")
        for (spec in specs) {
            val db = seedDataset(
                nowMs = now,
                inventoryCount = spec.inventory,
                invoiceCount = spec.invoices,
                customerCount = spec.customers,
                creditCount = spec.credits,
                chequeCount = spec.cheques,
                installmentsTarget = spec.installments
            )

            // Warmup 1 pass
            DailyStoreSummaryRepository.loadDailySummarySnapshot(db, nowMs = now)

            DailyStoreSummaryRepository.resetDiagnosticCounters()
            val heapBeforeMb = forceGcAndUsedHeapMb()

            val runs = 5
            var totalNs = 0L
            var qSalesNs = 0L
            var qMeltNs = 0L
            var qInvNs = 0L
            var qChequeNs = 0L
            var lastSnap = DailyStoreSummaryRepository.loadDailySummarySnapshot(db, nowMs = now)
            DailyStoreSummaryRepository.resetDiagnosticCounters()

            repeat(runs) {
                val t0 = System.nanoTime()
                lastSnap = DailyStoreSummaryRepository.loadDailySummarySnapshot(db, nowMs = now)
                totalNs += (System.nanoTime() - t0)
            }

            // تفکیک زمان هر کوئری به‌صورت جداگانه (میانگین ۵ اجرا)
            repeat(runs) {
                var t = System.nanoTime()
                db.salesInvoiceDao().getDailySummaryInvoiceRows(window.startOfTodayMs, window.startOfTomorrowMs)
                qSalesNs += System.nanoTime() - t

                t = System.nanoTime()
                db.meltBatchDao().getCompletedMeltBatchesForDailySummary(window.startOfTodayMs, window.startOfTomorrowMs)
                qMeltNs += System.nanoTime() - t

                t = System.nanoTime()
                db.inventoryDao().getManualAbshodehExpensesForDay(window.startOfTodayMs, window.startOfTomorrowMs)
                qInvNs += System.nanoTime() - t

                t = System.nanoTime()
                db.chequeDao().countUpcomingDueCheques(window.startOfTodayMs, window.endOfNext7DaysExclusiveMs)
                qChequeNs += System.nanoTime() - t
            }

            val heapAfterMb = forceGcAndUsedHeapMb()
            val queriesPerRefresh = DailyStoreSummaryRepository.sqlQueryExecutionCounter.get() / runs

            val avgTotalMs = totalNs / runs / 1_000_000.0
            val avgSalesMs = qSalesNs / runs / 1_000_000.0
            val avgMeltMs = qMeltNs / runs / 1_000_000.0
            val avgInvMs = qInvNs / runs / 1_000_000.0
            val avgChequeMs = qChequeNs / runs / 1_000_000.0

            println(
                String.format(
                    Locale.US,
                    "BENCH[%s]: total=%.3fms (salesRows=%.3fms, melt=%.3fms, manualAbshodeh=%.3fms, cheques=%.3fms) | sqlQueriesPerRefresh=%d | heapBefore=%.2fMB heapAfter=%.2fMB delta=%.2fMB | salesToman=%d buyToman=%d netPnL=%d upcomingCheques=%d",
                    spec.name,
                    avgTotalMs,
                    avgSalesMs,
                    avgMeltMs,
                    avgInvMs,
                    avgChequeMs,
                    queriesPerRefresh,
                    heapBeforeMb,
                    heapAfterMb,
                    heapAfterMb - heapBeforeMb,
                    lastSnap.salesAmountToman,
                    lastSnap.purchaseAmountToman,
                    lastSnap.netProfitOrLossToman,
                    lastSnap.upcomingChequesCount
                )
            )

            assertEquals(4, queriesPerRefresh)
            assertEquals(7, lastSnap.upcomingChequesCount)
            assertTrue("Expected Heavy summary < 100ms, was ${avgTotalMs}ms", avgTotalMs < 100.0)

            if (spec.name == "Heavy") {
                val sqlite = db.openHelper.readableDatabase
                val planSales = explainQueryPlan(
                    sqlite,
                    """
                    SELECT id, invoiceNumber, invoiceType, isVoided, replacedByInvoiceNumber, itemTitle, goldType, carat,
                           grossWeight, netGoldWeight, finalPrice, profitAmount, wageAmount, accessoriesPrice, discountAmount,
                           itemsJson, returnedItemsJson
                    FROM sales_invoices
                    WHERE timestamp >= ? AND timestamp < ?
                    """.trimIndent(),
                    arrayOf(window.startOfTodayMs, window.startOfTomorrowMs)
                )
                val planMelt = explainQueryPlan(
                    sqlite,
                    """
                    SELECT weightDiff750Eq, weightedAvgPurchasePricePerGram, totalValueDropToman, netMeltProfitOrLoss
                    FROM melt_batches
                    WHERE status = ? AND ((completedAt > 0 AND completedAt >= ? AND completedAt < ?) OR (completedAt = 0 AND sentAt >= ? AND sentAt < ?))
                    """.trimIndent(),
                    arrayOf(
                        MeltBatchEntity.STATUS_COMPLETED,
                        window.startOfTodayMs,
                        window.startOfTomorrowMs,
                        window.startOfTodayMs,
                        window.startOfTomorrowMs
                    )
                )
                val planManualAbshodeh = explainQueryPlan(
                    sqlite,
                    """
                    SELECT COALESCE(SUM((CASE WHEN meltingFee > 0 THEN meltingFee ELSE 0 END) + (CASE WHEN burnedExpense > 0 THEN burnedExpense ELSE 0 END)), 0)
                    FROM inventory
                    WHERE createdAt >= ? AND createdAt < ? AND (meltingFee > 0 OR burnedExpense > 0)
                      AND goldType != 'شمش' AND title NOT LIKE 'شمش%'
                      AND (goldType IN ('GOLD_MELTED', 'MELTED', 'آبشده', 'طلا آبشده') OR title LIKE '%آبشده%')
                      AND (CASE WHEN parentId > 0 THEN parentId ELSE id END) NOT IN (SELECT abshodehFamilyId FROM melt_batches WHERE abshodehFamilyId > 0)
                    """.trimIndent(),
                    arrayOf(window.startOfTodayMs, window.startOfTomorrowMs)
                )
                val planCheques = explainQueryPlan(
                    sqlite,
                    "SELECT COUNT(*) FROM cheques WHERE dueTimestamp >= ? AND dueTimestamp < ? AND status = ?",
                    arrayOf(window.startOfTodayMs, window.endOfNext7DaysExclusiveMs, ChequeEntity.STATUS_IN_PROGRESS)
                )

                println("EQP[salesRows]: $planSales")
                println("EQP[melt]: $planMelt")
                println("EQP[manualAbshodeh]: $planManualAbshodeh")
                println("EQP[cheques]: $planCheques")

                assertTrue("salesRows must use index_sales_invoices_timestamp: $planSales", planSales.contains("index_sales_invoices_timestamp"))
                assertTrue("melt must use index_melt_batches_status: $planMelt", planMelt.contains("index_melt_batches_status"))
                assertTrue("cheques must use index_cheques_dueTimestamp_id: $planCheques", planCheques.contains("index_cheques_dueTimestamp_id"))
            }
        }

        // اندازه‌گیری تأثیر بر Startup در Portrait و Landscape
        resetAppDatabaseSingleton()
        DailyStoreSummaryRepository.resetDiagnosticCounters()
        val tPortraitStart = System.nanoTime()
        val vmPortrait = GoldCalculatorViewModel(app)
        waitForViewModelReady(vmPortrait)
        val portraitStartupMs = (System.nanoTime() - tPortraitStart) / 1_000_000.0
        val portraitQueriesAtStartup = DailyStoreSummaryRepository.sqlQueryExecutionCounter.get()
        clearViewModel(vmPortrait)

        println(
            String.format(
                Locale.US,
                "STARTUP_IMPACT: vmStartupToReady=%.2fms | dailySummaryQueriesDuringStartup=%d",
                portraitStartupMs,
                portraitQueriesAtStartup
            )
        )
        assertEquals(0, portraitQueriesAtStartup)
        println("=== DAILY_STORE_SUMMARY_BENCHMARK_END ===")
    }

    @Test
    fun b02_benchmarkTodayVolumeScaling30_100_500_1000() = runBlocking {
        val now = System.currentTimeMillis()
        val window = DailyStoreSummaryRepository.computeTimeWindow(now)
        val todayBase = window.startOfTodayMs + 60_000L

        // نمونه واقعی چندقلمی (طلا + سکه + پارسیان) برای سنجش هزینه واقعی JSON و BigDecimal در حجم بالای فاکتورهای امروز
        val realisticMultiItemsJson = InvoiceGoldItem.listToJson(
            listOf(
                InvoiceGoldItem(
                    id = "r1",
                    title = "انگشتر ۱۸ عیار",
                    goldType = GoldType.GOLD_18K,
                    carat = 750,
                    grossWeight = 3.255,
                    netWeight = 3.255,
                    pricePerGram = 10_000_000L,
                    wageAmount = 3_255_000L,
                    profitAmount = 2_500_000L,
                    finalPrice = 38_305_000L
                ),
                InvoiceGoldItem(
                    id = "r2",
                    title = "سکه تمام امامی",
                    goldType = GoldType.COIN,
                    coinTypeKey = CoinType.EMAMI.name,
                    carat = 900,
                    grossWeight = 1.0,
                    netWeight = 0.0,
                    pricePerGram = 65_000_000L,
                    profitAmount = 500_000L,
                    finalPrice = 65_500_000L,
                    count = 1
                )
            )
        )
        val realisticReturnJson = InvoiceGoldItem.listToJson(
            listOf(
                InvoiceGoldItem(
                    id = "r2",
                    title = "سکه تمام امامی",
                    goldType = GoldType.COIN,
                    coinTypeKey = CoinType.EMAMI.name,
                    carat = 900,
                    grossWeight = 1.0,
                    netWeight = 0.0,
                    pricePerGram = 65_000_000L,
                    profitAmount = 500_000L,
                    finalPrice = 65_500_000L,
                    count = 1
                )
            )
        )

        val todayTiers = listOf(30, 100, 500, 1_000)
        println("=== DAILY_SUMMARY_TODAY_SCALING_START ===")
        for (todayCount in todayTiers) {
            // دیتابیس پایه با ۵٬۰۰۰ فاکتور تاریخی + تعداد دقیق فاکتورهای امروز
            val db = seedDataset(
                nowMs = now,
                inventoryCount = 1_000,
                invoiceCount = 5_000,
                customerCount = 500,
                creditCount = 500,
                chequeCount = 500,
                installmentsTarget = 1_000
            )
            val sqlite = db.openHelper.writableDatabase
            sqlite.beginTransaction()
            try {
                // حذف فاکتورهای امروز پیش‌فرض seedDataset و درج دقیق todayCount فاکتور امروز چندقلمی واقعی
                sqlite.execSQL(
                    "DELETE FROM sales_invoices WHERE timestamp >= ? AND timestamp < ?",
                    arrayOf(window.startOfTodayMs, window.startOfTomorrowMs)
                )
                val stmt = sqlite.compileStatement(
                    "INSERT INTO sales_invoices (id, invoiceNumber, dateShamsi, timestamp, customerId, customerName, customerPhone, itemTitle, goldType, carat, grossWeight, stoneDeductionWeight, netGoldWeight, pricePerGram, mesghalPrice, wagePercent, wageAmount, profitPercent, profitAmount, taxPercent, taxAmount, accessoriesPrice, discountAmount, finalPrice, notes, paymentMethod, installmentPrepaymentMethod, paidAmount, remainingAmount, isSettled, dueDateShamsi, dueTimestamp, hasDueReminder, bankAccountInfo, itemsJson, installmentsJson, invoiceType, isVoided, voidReason, voidTimestamp, returnedItemsJson, refundReceiptJson, appliedCreditId, appliedCreditAmount, appliedCreditDetailsJson, creditRefundToCustomerAmount, creditRefundToCustomerMethod, creditRefundToCustomerInfo, replacedByInvoiceNumber, replacesInvoiceNumber) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                for (i in 1..todayCount) {
                    val isBuy = (i % 5 == 0)
                    val isPartialRet = !isBuy && (i % 20 == 0)
                    val isVoided = !isBuy && !isPartialRet && (i % 25 == 0)
                    val ts = todayBase + i * 10_000L
                    stmt.clearBindings()
                    stmt.bindLong(1, 100_000L + i)
                    stmt.bindString(2, "TD-$todayCount-$i")
                    stmt.bindString(3, "1405/09/24")
                    stmt.bindLong(4, ts)
                    stmt.bindLong(5, ((i % 500) + 1).toLong())
                    stmt.bindString(6, "مشتری امروز $i")
                    stmt.bindString(7, "09120000001")
                    stmt.bindString(8, "ترکیبی طلا و سکه")
                    stmt.bindString(9, "GOLD_18K")
                    stmt.bindLong(10, 750L)
                    stmt.bindDouble(11, 4.255)
                    stmt.bindDouble(12, 0.0)
                    stmt.bindDouble(13, 3.255)
                    stmt.bindLong(14, 10_000_000L)
                    stmt.bindLong(15, 43_318_000L)
                    stmt.bindDouble(16, if (isBuy) 0.0 else 10.0)
                    stmt.bindLong(17, if (isBuy) 0L else 3_255_000L)
                    stmt.bindDouble(18, if (isBuy) 0.0 else 7.0)
                    stmt.bindLong(19, if (isBuy) 0L else 3_000_000L)
                    stmt.bindDouble(20, 0.0)
                    stmt.bindLong(21, 0L)
                    stmt.bindLong(22, 0L)
                    stmt.bindLong(23, 0L)
                    stmt.bindLong(24, if (isBuy) 32_550_000L else 103_805_000L)
                    stmt.bindString(25, "")
                    stmt.bindString(26, "CASH")
                    stmt.bindString(27, "POS")
                    stmt.bindLong(28, if (isBuy) 32_550_000L else 103_805_000L)
                    stmt.bindLong(29, 0L)
                    stmt.bindLong(30, 1L)
                    stmt.bindString(31, "")
                    stmt.bindLong(32, 0L)
                    stmt.bindLong(33, 0L)
                    stmt.bindString(34, "")
                    stmt.bindString(35, realisticMultiItemsJson)
                    stmt.bindString(36, "")
                    stmt.bindString(37, if (isBuy) "BUY" else "SELL")
                    stmt.bindLong(38, if (isVoided) 1L else 0L)
                    stmt.bindString(39, "")
                    stmt.bindLong(40, 0L)
                    stmt.bindString(41, if (isPartialRet) realisticReturnJson else "")
                    stmt.bindString(42, "")
                    stmt.bindLong(43, 0L)
                    stmt.bindLong(44, 0L)
                    stmt.bindString(45, "")
                    stmt.bindLong(46, 0L)
                    stmt.bindString(47, "")
                    stmt.bindString(48, "")
                    stmt.bindString(49, "")
                    stmt.bindString(50, "")
                    stmt.executeInsert()
                }
                sqlite.setTransactionSuccessful()
            } finally {
                sqlite.endTransaction()
            }

            // Warmup
            DailyStoreSummaryRepository.loadDailySummarySnapshot(db, nowMs = now)
            DailyStoreSummaryRepository.resetDiagnosticCounters()
            val heapBeforeMb = forceGcAndUsedHeapMb()

            val runs = 5
            var totalNs = 0L
            var sqlSalesNs = 0L
            var lastSnap = DailyStoreSummaryRepository.loadDailySummarySnapshot(db, nowMs = now)
            DailyStoreSummaryRepository.resetDiagnosticCounters()

            repeat(runs) {
                val t0 = System.nanoTime()
                lastSnap = DailyStoreSummaryRepository.loadDailySummarySnapshot(db, nowMs = now)
                totalNs += System.nanoTime() - t0
            }
            repeat(runs) {
                val t0 = System.nanoTime()
                db.salesInvoiceDao().getDailySummaryInvoiceRows(window.startOfTodayMs, window.startOfTomorrowMs)
                sqlSalesNs += System.nanoTime() - t0
            }

            val heapAfterMb = forceGcAndUsedHeapMb()
            val avgTotalMs = totalNs / runs / 1_000_000.0
            val avgSqlSalesMs = sqlSalesNs / runs / 1_000_000.0
            val queriesPerRefresh = DailyStoreSummaryRepository.sqlQueryExecutionCounter.get() / runs

            println(
                String.format(
                    Locale.US,
                    "TODAY_SCALE[%d_invoices]: total=%.3fms (salesSql=%.3fms, compute+otherSql=%.3fms) | sqlQueries=%d | heapDelta=%.2fMB | sellW=%.3fg buyW=%.3fg sellToman=%d netPnL=%d",
                    todayCount,
                    avgTotalMs,
                    avgSqlSalesMs,
                    (avgTotalMs - avgSqlSalesMs).coerceAtLeast(0.0),
                    queriesPerRefresh,
                    heapAfterMb - heapBeforeMb,
                    lastSnap.salesWeightGrams,
                    lastSnap.purchaseWeightGrams,
                    lastSnap.salesAmountToman,
                    lastSnap.netProfitOrLossToman
                )
            )
            assertEquals(4, queriesPerRefresh)
            assertTrue("Today=$todayCount expected positive sales weight", lastSnap.salesWeightGrams > 0.0)
        }
        println("=== DAILY_SUMMARY_TODAY_SCALING_END ===")
    }
}
