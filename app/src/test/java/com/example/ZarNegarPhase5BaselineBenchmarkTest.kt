package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Looper
import android.os.StrictMode
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.CalculationEntity
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.MarketPriceEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.MarketSymbols
import com.example.ui.screens.CustomersBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InventoryBottomSheet
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil

/**
 * ثبت Baseline واقعی مرحله پنجم (PERF-08 / PERF-14) قبل از اعمال هرگونه تغییر در کد تولید.
 * تمام اندازه‌گیری‌ها روی JVM/Robolectric انجام می‌شوند و خروجی واقعی با واحدهای ms / MiB / count ثبت می‌گردد.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase5BaselineBenchmarkTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAppPrefs()
    }

    @After
    fun tearDown() {
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAppPrefs()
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
            // Let any transient background IO finish briefly before closing Room
            Thread.sleep(150L)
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
            map["bench"] = vm
            store.clear()
        } catch (_: Throwable) {
        }
    }

    private fun usedHeapMb(): Double {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
    }

    private fun forceGcAndUsedHeapMb(): Double {
        System.gc()
        Thread.sleep(30)
        System.gc()
        return usedHeapMb()
    }

    private fun pumpMainLooper(ms: Long = 350L) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun readCachedInventorySize(vm: GoldCalculatorViewModel): Int {
        return try {
            val f = GoldCalculatorViewModel::class.java.getDeclaredField("cachedInventoryList")
            f.isAccessible = true
            (f.get(vm) as? List<*>)?.size ?: -1
        } catch (_: Throwable) {
            -1
        }
    }

    private fun countViewModelActiveChildren(vm: GoldCalculatorViewModel): Int {
        return try {
            val field = androidx.lifecycle.ViewModel::class.java.getDeclaredField("impl")
            field.isAccessible = true
            val impl = field.get(vm)
            val bagField = impl.javaClass.getDeclaredField("closeables")
            bagField.isAccessible = true
            val closeables = bagField.get(impl) as? Map<*, *>
            val scope = closeables?.values?.firstOrNull { it is kotlinx.coroutines.CoroutineScope } as? kotlinx.coroutines.CoroutineScope
            scope?.coroutineContext?.get(Job)?.children?.count() ?: -1
        } catch (_: Throwable) {
            -1
        }
    }

    private fun seedDatabase(
        inventoryCount: Int,
        invoiceCount: Int,
        customerCount: Int,
        creditCount: Int,
        chequeCount: Int,
        installmentsTarget: Int,
        historyCount: Int,
        alertCount: Int
    ) {
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        val db = AppDatabase.getInstance(app)
        val sqlite = db.openHelper.writableDatabase
        sqlite.beginTransaction()
        try {
            val baseTs = 1_745_000_000_000L
            if (inventoryCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO inventory (id, parentId, barcode, title, goldType, weight, carat, stoneWeight, netWeight, wagePercent, wageAmount, purchasePricePerGram, status, createdAt, soldTimestamp, soldInvoiceNumber, notes, imageUri, profitPercent, quantity, accessories, location, meltingFee, burnedExpense, assayNumber, isActive, serialBarcodes, soldSerialBarcodes) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                for (i in 1..inventoryCount) {
                    val w = 2.0 + (i % 15) * 0.5
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindLong(2, 0L)
                    stmt.bindString(3, "ZN-P5-$i")
                    stmt.bindString(4, "مدل طلا $i")
                    stmt.bindString(5, "طلای ۱۸ عیار")
                    stmt.bindDouble(6, w)
                    stmt.bindLong(7, 750L)
                    stmt.bindDouble(8, 0.0)
                    stmt.bindDouble(9, w)
                    stmt.bindDouble(10, 12.0)
                    stmt.bindLong(11, 0L)
                    stmt.bindLong(12, 6_000_000L)
                    stmt.bindString(13, if (i % 10 == 0) GoldItemEntity.STATUS_SOLD else GoldItemEntity.STATUS_AVAILABLE)
                    stmt.bindLong(14, baseTs + i)
                    stmt.bindLong(15, 0L)
                    stmt.bindString(16, if (i % 10 == 0) "INV-${(i % maxOf(invoiceCount, 1)) + 1}" else "")
                    stmt.bindString(17, "")
                    stmt.bindString(18, "")
                    stmt.bindDouble(19, 7.0)
                    stmt.bindLong(20, 1L)
                    stmt.bindString(21, "")
                    stmt.bindString(22, GoldItemEntity.LOCATION_SHOWCASE)
                    stmt.bindLong(23, 0L)
                    stmt.bindLong(24, 0L)
                    stmt.bindString(25, "")
                    stmt.bindLong(26, 1L)
                    stmt.bindString(27, "")
                    stmt.bindString(28, "")
                    stmt.executeInsert()
                }
            }

            if (customerCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO customers (id, name, phone, createdAt, totalPurchasesCount, totalPurchasesAmount, bankAccountsJson) VALUES (?,?,?,?,?,?,?)"
                )
                for (i in 1..customerCount) {
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindString(2, "مشتری تست $i")
                    stmt.bindString(3, String.format(Locale.US, "0912%07d", i))
                    stmt.bindLong(4, baseTs + i)
                    stmt.bindLong(5, 0L)
                    stmt.bindLong(6, 0L)
                    stmt.bindString(7, "")
                    stmt.executeInsert()
                }
            }

            if (invoiceCount > 0) {
                val sampleItemJson = InvoiceGoldItem.listToJson(
                    listOf(
                        InvoiceGoldItem(
                            id = "ITEM-1",
                            title = "انگشتر ۱۸ عیار",
                            grossWeight = 4.2,
                            netWeight = 4.2,
                            pricePerGram = 6_500_000L,
                            finalPrice = 31_000_000L,
                            barcode = "ZN-P5-1"
                        )
                    )
                )
                val installmentsPerSampleInv = 4
                val invWithInstCount = if (installmentsTarget > 0) (installmentsTarget / installmentsPerSampleInv).coerceAtMost(invoiceCount) else 0
                val sampleInstJson = if (invWithInstCount > 0) {
                    InvoiceInstallment.listToJson((1..installmentsPerSampleInv).map { k ->
                        InvoiceInstallment(
                            id = "INST-$k",
                            installmentNumber = k,
                            amount = 5_000_000L,
                            dueDateShamsi = "1404/03/0$k",
                            dueTimestamp = baseTs + k * 86_400_000L * 30L,
                            isPaid = k == 1
                        )
                    })
                } else ""

                val stmt = sqlite.compileStatement(
                    "INSERT INTO sales_invoices (id, invoiceNumber, dateShamsi, timestamp, customerId, customerName, customerPhone, itemTitle, goldType, carat, grossWeight, stoneDeductionWeight, netGoldWeight, pricePerGram, mesghalPrice, wagePercent, wageAmount, profitPercent, profitAmount, taxPercent, taxAmount, accessoriesPrice, discountAmount, finalPrice, notes, paymentMethod, installmentPrepaymentMethod, paidAmount, remainingAmount, isSettled, dueDateShamsi, dueTimestamp, hasDueReminder, bankAccountInfo, itemsJson, installmentsJson, invoiceType, isVoided, voidReason, voidTimestamp, returnedItemsJson, refundReceiptJson, appliedCreditId, appliedCreditAmount, appliedCreditDetailsJson, creditRefundToCustomerAmount, creditRefundToCustomerMethod, creditRefundToCustomerInfo, replacedByInvoiceNumber, replacesInvoiceNumber) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                val safeCust = maxOf(customerCount, 1)
                for (i in 1..invoiceCount) {
                    val custIdx = ((i - 1) % safeCust) + 1
                    val hasInst = i <= invWithInstCount
                    val isUnsettled = hasInst && (i % 3 == 0)
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindString(2, "INV-$i")
                    stmt.bindString(3, "1404/02/15")
                    stmt.bindLong(4, baseTs + i * 1000L)
                    stmt.bindLong(5, if (customerCount > 0) custIdx.toLong() else 0L)
                    stmt.bindString(6, "مشتری تست $custIdx")
                    stmt.bindString(7, String.format(Locale.US, "0912%07d", custIdx))
                    stmt.bindString(8, "انگشتر ۱۸ عیار")
                    stmt.bindString(9, "طلای ۱۸ عیار")
                    stmt.bindLong(10, 750L)
                    stmt.bindDouble(11, 4.2)
                    stmt.bindDouble(12, 0.0)
                    stmt.bindDouble(13, 4.2)
                    stmt.bindLong(14, 6_500_000L)
                    stmt.bindLong(15, 0L)
                    stmt.bindDouble(16, 10.0)
                    stmt.bindLong(17, 2_730_000L)
                    stmt.bindDouble(18, 7.0)
                    stmt.bindLong(19, 2_100_000L)
                    stmt.bindDouble(20, 0.0)
                    stmt.bindLong(21, 0L)
                    stmt.bindLong(22, 0L)
                    stmt.bindLong(23, 0L)
                    stmt.bindLong(24, 31_000_000L)
                    stmt.bindString(25, "")
                    stmt.bindString(26, if (hasInst) "INSTALLMENT" else "CASH")
                    stmt.bindString(27, "POS")
                    stmt.bindLong(28, if (isUnsettled) 11_000_000L else 31_000_000L)
                    stmt.bindLong(29, if (isUnsettled) 20_000_000L else 0L)
                    stmt.bindLong(30, if (isUnsettled) 0L else 1L)
                    stmt.bindString(31, "1404/03/01")
                    stmt.bindLong(32, baseTs + 86_400_000L * 30L)
                    stmt.bindLong(33, 0L)
                    stmt.bindString(34, "")
                    stmt.bindString(35, sampleItemJson)
                    stmt.bindString(36, if (hasInst) sampleInstJson else "")
                    stmt.bindString(37, "SELL")
                    stmt.bindLong(38, 0L)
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
                val safeCust = maxOf(customerCount, 1)
                for (i in 1..creditCount) {
                    val custIdx = ((i - 1) % safeCust) + 1
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindLong(2, custIdx.toLong())
                    stmt.bindString(3, "مشتری تست $custIdx")
                    stmt.bindString(4, String.format(Locale.US, "0912%07d", custIdx))
                    stmt.bindLong(5, 0L)
                    stmt.bindString(6, "")
                    stmt.bindString(7, "")
                    stmt.bindLong(8, 0L)
                    stmt.bindString(9, "")
                    stmt.bindLong(10, 2_000_000L)
                    stmt.bindLong(11, if (i % 4 == 0) 0L else 2_000_000L)
                    stmt.bindDouble(12, 0.0)
                    stmt.bindLong(13, 0L)
                    stmt.bindString(14, "")
                    stmt.bindString(15, if (i % 4 == 0) "ACTIVE" else "CONSUMED")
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
                    stmt.bindLong(30, baseTs + i)
                    stmt.executeInsert()
                }
            }

            if (chequeCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO cheques (id, type, chequeNumber, bankName, accountHolder, amount, issueDateShamsi, dueDateShamsi, dueTimestamp, status, hasAlarm, alarmDaysBefore, description, registeredDateShamsi, createdAt) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                for (i in 1..chequeCount) {
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindString(2, if (i % 2 == 0) ChequeEntity.TYPE_RECEIVABLE else ChequeEntity.TYPE_PAYABLE)
                    stmt.bindString(3, "CHQ-$i")
                    stmt.bindString(4, "ملت")
                    stmt.bindString(5, "صاحب چک $i")
                    stmt.bindLong(6, 15_000_000L)
                    stmt.bindString(7, "1404/02/01")
                    stmt.bindString(8, "1404/03/10")
                    stmt.bindLong(9, baseTs + i * 3600_000L)
                    stmt.bindString(10, if (i % 3 == 0) ChequeEntity.STATUS_IN_PROGRESS else ChequeEntity.STATUS_PASSED)
                    stmt.bindLong(11, 0L)
                    stmt.bindLong(12, 1L)
                    stmt.bindString(13, "")
                    stmt.bindString(14, "1404/02/01")
                    stmt.bindLong(15, baseTs + i)
                    stmt.executeInsert()
                }
            }

            if (historyCount > 0) {
                val stmt = sqlite.compileStatement(
                    "INSERT INTO calculation_history (id, goldType, goldPricePerGram, weight, carat, wagePercent, profitPercent, taxPercent, finalSellPrice, finalBuyPrice, profitAmount, wageAmount, rawGoldValue, taxAmount, timestamp, note, wageFixed, goldTypeKey, coinTypeKey) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                )
                for (i in 1..historyCount) {
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindString(2, "طلای ۱۸ عیار")
                    stmt.bindLong(3, 6_500_000L)
                    stmt.bindDouble(4, 5.0 + (i % 10))
                    stmt.bindLong(5, 750L)
                    stmt.bindDouble(6, 10.0)
                    stmt.bindDouble(7, 7.0)
                    stmt.bindDouble(8, 0.0)
                    stmt.bindLong(9, 45_000_000L)
                    stmt.bindLong(10, 32_500_000L)
                    stmt.bindLong(11, 2_500_000L)
                    stmt.bindLong(12, 3_500_000L)
                    stmt.bindLong(13, 32_500_000L)
                    stmt.bindLong(14, 0L)
                    stmt.bindLong(15, baseTs + i * 1000L)
                    stmt.bindString(16, "محاسبه $i")
                    stmt.bindLong(17, 0L)
                    stmt.bindString(18, "GOLD_18K")
                    stmt.bindString(19, "EMAMI")
                    stmt.executeInsert()
                }
            }

            if (alertCount > 0) {
                val now = System.currentTimeMillis()
                val stmt = sqlite.compileStatement(
                    "INSERT INTO price_alerts (id, symbolKey, symbolTitle, targetPrice, conditionType, validityDurationHours, createdAt, expiresAt, isEnabled, isTriggered, note) VALUES (?,?,?,?,?,?,?,?,?,?,?)"
                )
                for (i in 1..alertCount) {
                    val active = i <= (alertCount / 3).coerceAtLeast(1)
                    stmt.clearBindings()
                    stmt.bindLong(1, i.toLong())
                    stmt.bindString(2, "gold_18k")
                    stmt.bindString(3, "طلای ۱۸ عیار")
                    stmt.bindDouble(4, 6_600_000.0 + i * 1000)
                    stmt.bindString(5, "ABOVE")
                    stmt.bindLong(6, 72L)
                    stmt.bindLong(7, now - 60_000L)
                    stmt.bindLong(8, if (active) now + 86_400_000L else now - 10_000L)
                    stmt.bindLong(9, if (active) 1L else 0L)
                    stmt.bindLong(10, if (active) 0L else 1L)
                    stmt.bindString(11, "هشدار $i")
                    stmt.executeInsert()
                }
            }

            val marketStmt = sqlite.compileStatement(
                "INSERT OR REPLACE INTO market_prices (symbolKey, title, price, priceFormatted, changePercent, sparklinePoints, currency, lastUpdatedTimestamp, sourceTimestamp, fetchTimestamp) VALUES (?,?,?,?,?,?,?,?,?,?)"
            )
            val now = System.currentTimeMillis()
            for (sym in MarketSymbols.ALL_SYMBOLS) {
                marketStmt.clearBindings()
                marketStmt.bindString(1, sym.key)
                marketStmt.bindString(2, sym.title)
                marketStmt.bindDouble(3, sym.defaultPrice)
                marketStmt.bindString(4, "${sym.defaultPrice.toLong()}")
                marketStmt.bindDouble(5, 0.5)
                marketStmt.bindString(6, "")
                marketStmt.bindString(7, sym.unit)
                marketStmt.bindLong(8, now)
                marketStmt.bindLong(9, now)
                marketStmt.bindLong(10, now)
                marketStmt.executeInsert()
            }

            sqlite.setTransactionSuccessful()
        } finally {
            sqlite.endTransaction()
            resetAppDatabaseSingleton()
        }
    }

    private fun measureColdStartupProfile(label: String) {
        val prevPolicy = StrictMode.getThreadPolicy()
        val diskReads = AtomicInteger(0)
        val diskWrites = AtomicInteger(0)
        val exec = Executors.newSingleThreadExecutor()
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .penaltyListener(exec) { violation ->
                    val name = violation.javaClass.simpleName
                    if (name.contains("DiskRead", ignoreCase = true)) diskReads.incrementAndGet()
                    if (name.contains("DiskWrite", ignoreCase = true)) diskWrites.incrementAndGet()
                }
                .build()
        )

        val h0 = forceGcAndUsedHeapMb()
        var peakHeap = h0

        val appStartNs = System.nanoTime()
        ZarNegarApplication()
        val appMs = (System.nanoTime() - appStartNs) / 1_000_000.0

        val compatNs = System.nanoTime()
        val compat = AppDatabase.checkVersionCompatibility(app)
        val compatMs = (System.nanoTime() - compatNs) / 1_000_000.0
        assertTrue(compat is AppDatabase.DatabaseCompatibility.Compatible)

        resetAppDatabaseSingleton()
        val dbOpenNs = System.nanoTime()
        val openedDb = AppDatabase.getInstance(app)
        runBlocking { openedDb.inventoryDao().getInventoryCount() }
        val dbOpenMs = (System.nanoTime() - dbOpenNs) / 1_000_000.0
        resetAppDatabaseSingleton()

        val vmTimes = DoubleArray(3)
        for (i in 0 until 3) {
            resetAppDatabaseSingleton()
            val vmNs = System.nanoTime()
            val vm = GoldCalculatorViewModel(app)
            vmTimes[i] = (System.nanoTime() - vmNs) / 1_000_000.0
            peakHeap = maxOf(peakHeap, usedHeapMb())
            pumpMainLooper(200L)
            clearViewModel(vm)
        }
        val coldVmMs = vmTimes[0]
        vmTimes.sort()
        val medVmMs = vmTimes[1]

        // Measure MainActivity cold setup + first usable state
        resetAppDatabaseSingleton()
        diskReads.set(0)
        diskWrites.set(0)
        val actNs = System.nanoTime()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        pumpMainLooper(650L)
        val actMs = (System.nanoTime() - actNs) / 1_000_000.0
        peakHeap = maxOf(peakHeap, usedHeapMb())

        val activity = controller.get()
        val actVm = androidx.lifecycle.ViewModelProvider(activity)[GoldCalculatorViewModel::class.java]
        val cachedInvSize = readCachedInventorySize(actVm)
        val vmJobs = countViewModelActiveChildren(actVm)

        controller.pause().stop().destroy()
        pumpMainLooper(250L)
        resetAppDatabaseSingleton()
        StrictMode.setThreadPolicy(prevPolicy)
        exec.shutdownNow()
        val postGc = forceGcAndUsedHeapMb()

        println(
            String.format(
                Locale.US,
                "PHASE5_BASELINE | %-8s | app=%.2fms compat=%.2fms dbOpen=%.2fms | vmCold=%.2fms vmMed=%.2fms | actSetup=%.2fms | mainDiskR=%d mainDiskW=%d | cachedInv=%d vmJobs=%d | heap0=%.1fM peak=%.1fM gc=%.1fM",
                label, appMs, compatMs, dbOpenMs, coldVmMs, medVmMs, actMs,
                diskReads.get(), diskWrites.get(), cachedInvSize, vmJobs, h0, peakHeap, postGc
            )
        )
    }

    @Test
    fun t01_baseline_coldStartup_empty_medium_heavy_and_downgradeGuard() {
        val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0)
        println(String.format(Locale.US, "PHASE5_ENV | maxJvmHeap=%.1f MiB | mode=BEFORE_BASELINE", maxHeapMb))

        // 1. Empty / Light DB
        seedDatabase(0, 0, 0, 0, 0, 0, 0, 0)
        measureColdStartupProfile("EMPTY")

        // 2. Medium DB
        seedDatabase(
            inventoryCount = 500,
            invoiceCount = 1_000,
            customerCount = 250,
            creditCount = 500,
            chequeCount = 250,
            installmentsTarget = 1_000,
            historyCount = 200,
            alertCount = 20
        )
        measureColdStartupProfile("MEDIUM")

        // 3. Heavy DB (10k inventory / 50k invoices / 5k customers / 10k credits / 5k cheques / 20k installments / 2k history)
        seedDatabase(
            inventoryCount = 10_000,
            invoiceCount = 50_000,
            customerCount = 5_000,
            creditCount = 10_000,
            chequeCount = 5_000,
            installmentsTarget = 20_000,
            historyCount = 2_000,
            alertCount = 50
        )
        measureColdStartupProfile("HEAVY")

        // 4. Downgrade guard (>35 -> v38) on MainActivity
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        val futureHelper = object : SQLiteOpenHelper(app, AppDatabase.DATABASE_NAME, null, 38) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE dummy (id INTEGER PRIMARY KEY)")
            }
            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        futureHelper.writableDatabase.close()
        futureHelper.close()

        val tCompat = System.nanoTime()
        val compat = AppDatabase.checkVersionCompatibility(app)
        val compatDowngradeMs = (System.nanoTime() - tCompat) / 1_000_000.0
        assertTrue(compat is AppDatabase.DatabaseCompatibility.DowngradeDetected)
        val tAct = System.nanoTime()
        val downController = Robolectric.buildActivity(MainActivity::class.java).setup()
        pumpMainLooper(100L)
        val downActMs = (System.nanoTime() - tAct) / 1_000_000.0
        downController.pause().stop().destroy()
        pumpMainLooper(100L)
        println(
            String.format(
                Locale.US,
                "PHASE5_BASELINE | DOWNGRADE_V38 | compat=%.2fms | actSetup=%.2fms",
                compatDowngradeMs, downActMs
            )
        )
    }

    @Test
    fun t02_baseline_compose_recompositionAndHeavySheetOpen() {
        // Medium DB for rapid Compose & Sheet baseline
        seedDatabase(
            inventoryCount = 2_000,
            invoiceCount = 5_000,
            customerCount = 1_000,
            creditCount = 2_000,
            chequeCount = 500,
            installmentsTarget = 1_000,
            historyCount = 500,
            alertCount = 30
        )
        val vm = GoldCalculatorViewModel(app)
        pumpMainLooper(450L)

        val themeCompositions = AtomicInteger(0)
        composeTestRule.setContent {
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            SideEffect { themeCompositions.incrementAndGet() }
            MyApplicationTheme(
                darkTheme = uiState.isDarkTheme,
                isGlass = uiState.isGlassCardsEnabled,
                wallpaperPresetId = uiState.wallpaperPresetId
            ) {
                HomeScreen(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()
        pumpMainLooper(250L)

        val initialThemeComps = themeCompositions.get()
        // Measure theme recomposition count while typing 10 chars in gold weight
        themeCompositions.set(0)
        val typingStartNs = System.nanoTime()
        val weights = listOf("1", "12", "12.", "12.5", "12.55", "13", "13.2", "13.25", "14", "15")
        for (w in weights) {
            vm.onWeightChanged(w)
            composeTestRule.waitForIdle()
        }
        val typingMs = (System.nanoTime() - typingStartNs) / 1_000_000.0
        val themeRecompsOnTyping = themeCompositions.get()

        themeCompositions.set(0)
        val uiStateField = GoldCalculatorViewModel::class.java.getDeclaredField("_uiState").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val mutableUiFlow = uiStateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.ui.viewmodel.CalculatorUiState>
        val marketStartNs = System.nanoTime()
        repeat(5) { tick ->
            val currentItems = vm.uiState.value.marketItems.map { item ->
                if (item.id == "gold18") item.copy(price = item.price + 10_000 + tick * 1000) else item
            }
            mutableUiFlow.value = mutableUiFlow.value.copy(marketItems = currentItems)
            composeTestRule.waitForIdle()
        }
        val marketTicksMs = (System.nanoTime() - marketStartNs) / 1_000_000.0
        val themeRecompsOnMarket = themeCompositions.get()

        // Measure opening CustomersBottomSheet on 1k customers / 5k invoices / 2k credits
        val custOpenStart = System.nanoTime()
        vm.setCustomersSheetOpen(true)
        composeTestRule.waitForIdle()
        pumpMainLooper(250L)
        val custOpenMs = (System.nanoTime() - custOpenStart) / 1_000_000.0
        vm.setCustomersSheetOpen(false)
        composeTestRule.waitForIdle()

        // Measure opening InventoryBottomSheet on 2k inventory / 5k invoices
        val invOpenStart = System.nanoTime()
        vm.setInventorySheetOpen(true)
        composeTestRule.waitForIdle()
        pumpMainLooper(250L)
        val invOpenMs = (System.nanoTime() - invOpenStart) / 1_000_000.0
        vm.setInventorySheetOpen(false)
        composeTestRule.waitForIdle()

        val cachedInvSize = readCachedInventorySize(vm)
        clearViewModel(vm)
        pumpMainLooper(250L)

        println(
            String.format(
                Locale.US,
                "PHASE5_BASELINE_COMPOSE | initTheme=%d | typing10=%.2fms (themeRecomp=%d) | market5=%.2fms (themeRecomp=%d) | custSheetOpen=%.2fms | invSheetOpen=%.2fms | cachedInv=%d",
                initialThemeComps, typingMs, themeRecompsOnTyping, marketTicksMs, themeRecompsOnMarket,
                custOpenMs, invOpenMs, cachedInvSize
            )
        )
    }
}
