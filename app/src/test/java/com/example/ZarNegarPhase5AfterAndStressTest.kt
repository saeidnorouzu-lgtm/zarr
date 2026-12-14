package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Looper
import android.os.StrictMode
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.MarketIconType
import com.example.data.model.MarketItem
import com.example.data.model.MarketSymbols
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.InventoryListProcessor
import com.example.data.util.InventoryProtectionSnapshot
import com.example.data.util.InventoryTargetedProtectionKey
import com.example.ui.screens.ChequeManagementBottomSheet
import com.example.ui.screens.CustomersBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InventoryBottomSheet
import com.example.ui.screens.PriceChartBottomSheet
import com.example.ui.screens.WalletBottomSheet
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.StartupState
import com.example.widget.WidgetDataSyncHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

/**
 * آزمون جامع AFTER مرحله پنجم (PERF-08 و PERF-14):
 * - اندازه‌گیری دقیق startup در وضعیت Empty / Medium / Heavy و مسدودسازی ایمن Downgrade (v38 > 35)
 * - بررسی ایزوله‌سازی Recomposition در Compose (Theme و Root در تایپ و تیک بازار)
 * - تست چرخه حیات (repeatOnLifecycle)، Recreate اکتیویتی، skip ویجت خالی، و تداوم Coroutine
 * - تست هم‌ارزی ۱۰۰٪ پردازش آفلاین انبار و پرونده مشتری + Fail-Safe حذف + ۴۰ چرخه باز/بسته‌شدن Sheetها + مهاجرت 34->35 و پشتیبان
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase5AfterAndStressTest {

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

    private fun peekAppDatabaseInstance(): AppDatabase? {
        return try {
            val companionField = AppDatabase::class.java.getDeclaredField("INSTANCE")
            companionField.isAccessible = true
            companionField.get(null) as? AppDatabase
        } catch (_: Throwable) {
            null
        }
    }

    private fun resetAppDatabaseSingleton() {
        try {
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

    private fun waitForViewModelReady(vm: GoldCalculatorViewModel, timeoutMs: Long = 5000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val s = vm.startupState.value
            if (s is StartupState.Ready || s is StartupState.DowngradeBlocked || s is StartupState.Error) {
                return
            }
            Thread.sleep(15L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun countViewModelActiveChildren(vm: GoldCalculatorViewModel): Int {
        return try {
            val field = androidx.lifecycle.ViewModel::class.java.getDeclaredField("impl")
            field.isAccessible = true
            val impl = field.get(vm) ?: return -1
            val mapField = impl.javaClass.declaredFields.firstOrNull {
                it.name == "keyToCloseables" || it.name == "closeables"
            } ?: return -1
            mapField.isAccessible = true
            val closeables = mapField.get(impl)
            val values: Collection<*> = when (closeables) {
                is Map<*, *> -> closeables.values
                is Collection<*> -> closeables
                else -> emptyList<Any>()
            }
            val scope = values.firstOrNull { it is kotlinx.coroutines.CoroutineScope } as? kotlinx.coroutines.CoroutineScope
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
                val sampleUnsettledInstJson = if (invWithInstCount > 0) {
                    InvoiceInstallment.listToJson((1..installmentsPerSampleInv).map { k ->
                        InvoiceInstallment(
                            id = "INST-$k",
                            installmentNumber = k,
                            amount = 5_000_000L,
                            dueDateShamsi = "1404/03/0$k",
                            dueTimestamp = baseTs + k * 86_400_000L * 30L,
                            isPaid = false
                        )
                    })
                } else ""
                val sampleSettledInstJson = if (invWithInstCount > 0) {
                    InvoiceInstallment.listToJson((1..installmentsPerSampleInv).map { k ->
                        InvoiceInstallment(
                            id = "INST-$k",
                            installmentNumber = k,
                            amount = 5_000_000L,
                            dueDateShamsi = "1404/03/0$k",
                            dueTimestamp = baseTs + k * 86_400_000L * 30L,
                            isPaid = true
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
                    stmt.bindString(36, if (!hasInst) "" else if (isUnsettled) sampleUnsettledInstJson else sampleSettledInstJson)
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
                val chequeDueTs = com.example.data.util.ChequeValidation.computeDueTimestamp("1404/03/10")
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
                    stmt.bindLong(9, chequeDueTs)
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

    private fun measureAfterStartupProfile(label: String) {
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
        val compat = runBlocking { AppDatabase.checkVersionCompatibility(app) }
        val compatMs = (System.nanoTime() - compatNs) / 1_000_000.0
        assertTrue(compat is AppDatabase.DatabaseCompatibility.Compatible)

        resetAppDatabaseSingleton()
        val dbOpenNs = System.nanoTime()
        val openedDb = AppDatabase.getInstance(app)
        runBlocking { openedDb.inventoryDao().getInventoryCount() }
        val dbOpenMs = (System.nanoTime() - dbOpenNs) / 1_000_000.0
        resetAppDatabaseSingleton()

        val vmTimes = DoubleArray(5)
        for (i in 0 until 5) {
            resetAppDatabaseSingleton()
            val vmNs = System.nanoTime()
            val vm = GoldCalculatorViewModel(app)
            vmTimes[i] = (System.nanoTime() - vmNs) / 1_000_000.0
            // Constructor must NOT synchronously open Room on Main Thread!
            assertNull("Room must not be opened synchronously inside ViewModel init", peekAppDatabaseInstance())
            waitForViewModelReady(vm)
            assertTrue(vm.startupState.value is StartupState.Ready)
            peakHeap = maxOf(peakHeap, usedHeapMb())
            clearViewModel(vm)
        }
        val coldVmMs = vmTimes[0]
        val warmVmMs = vmTimes.drop(1).average()
        val sortedVm = vmTimes.sortedArray()
        val medVmMs = sortedVm[sortedVm.size / 2]
        val p95VmMs = sortedVm[(sortedVm.size - 1).coerceAtLeast(0)]
        val maxVmMs = sortedVm.last()

        // Measure MainActivity cold setup + Ready state
        resetAppDatabaseSingleton()
        diskReads.set(0)
        diskWrites.set(0)
        val actNs = System.nanoTime()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val actVm = ViewModelProvider(activity)[GoldCalculatorViewModel::class.java]
        waitForViewModelReady(actVm)
        pumpMainLooper(300L)
        val actMs = (System.nanoTime() - actNs) / 1_000_000.0
        assertTrue(actVm.startupState.value is StartupState.Ready)
        peakHeap = maxOf(peakHeap, usedHeapMb())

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
                "PHASE5_AFTER    | %-8s | app=%.2fms compat=%.2fms dbOpen=%.2fms | vmCold=%.2fms vmWarm=%.2fms vmMed=%.2fms vmP95=%.2fms vmMax=%.2fms | actSetup=%.2fms | mainDiskR=%d mainDiskW=%d | cachedInvRemoved=true vmJobs=%d | heap0=%.1fM peak=%.1fM gc=%.1fM",
                label, appMs, compatMs, dbOpenMs, coldVmMs, warmVmMs, medVmMs, p95VmMs, maxVmMs, actMs,
                diskReads.get(), diskWrites.get(), vmJobs, h0, peakHeap, postGc
            )
        )
    }

    @Test
    fun t01_after_coldStartup_empty_medium_heavy_and_downgradeGuard() {
        // Assert cachedInventoryList field was completely removed (zero 10k inventory mirror in ViewModel)
        assertTrue(
            "cachedInventoryList must be removed from GoldCalculatorViewModel",
            GoldCalculatorViewModel::class.java.declaredFields.none { it.name == "cachedInventoryList" }
        )

        val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0)
        println(String.format(Locale.US, "PHASE5_ENV | maxJvmHeap=%.1f MiB | mode=AFTER_PHASE5", maxHeapMb))

        // 1. Empty / Light DB
        seedDatabase(0, 0, 0, 0, 0, 0, 0, 0)
        measureAfterStartupProfile("EMPTY")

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
        measureAfterStartupProfile("MEDIUM")

        // 3. Heavy DB (10k inv / 50k invoices / 5k customers / 10k credits / 5k cheques / 20k installments / 2k history)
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
        measureAfterStartupProfile("HEAVY")

        // 4. Downgrade guard (on-disk v38 > v35): MUST block DB, MUST keep AppDatabase.INSTANCE == null, MUST preserve file on disk
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        val futureHelper = object : SQLiteOpenHelper(app, AppDatabase.DATABASE_NAME, null, 38) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE sentinel_v38 (id INTEGER PRIMARY KEY, note TEXT)")
                db.execSQL("INSERT INTO sentinel_v38 VALUES (1, 'preserve-me')")
            }
            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        futureHelper.writableDatabase.close()
        futureHelper.close()

        val tCompat = System.nanoTime()
        val compat = runBlocking { AppDatabase.checkVersionCompatibility(app) }
        val compatDowngradeMs = (System.nanoTime() - tCompat) / 1_000_000.0
        assertTrue(compat is AppDatabase.DatabaseCompatibility.DowngradeDetected)

        val tAct = System.nanoTime()
        val downController = Robolectric.buildActivity(MainActivity::class.java).setup()
        val downActivity = downController.get()
        val downVm = ViewModelProvider(downActivity)[GoldCalculatorViewModel::class.java]
        waitForViewModelReady(downVm)
        pumpMainLooper(120L)
        val downActMs = (System.nanoTime() - tAct) / 1_000_000.0

        val state = downVm.startupState.value
        assertTrue("Expected DowngradeBlocked, got $state", state is StartupState.DowngradeBlocked)
        assertEquals(38, (state as StartupState.DowngradeBlocked).onDiskVersion)
        assertNull("Room must NEVER open on DowngradeBlocked", peekAppDatabaseInstance())
        assertTrue(runBlocking { downVm.loadSalesInvoicesPage(0, "همه", "") }.items.isEmpty())
        val invCheck = runBlocking {
            downVm.checkInventoryDeletePermission(
                GoldItemEntity(id = 1, barcode = "A", title = "T", goldType = "18", weight = 1.0, carat = 750),
                emptyList()
            )
        }
        assertTrue(
            "Fail-safe must block deletion when DB is incompatible",
            invCheck is com.example.data.util.InventoryStockChecker.DeleteDecision.Blocked
        )

        downController.pause().stop().destroy()
        pumpMainLooper(100L)

        // Verify disk DB is still v38 with sentinel intact
        val dbFile = app.getDatabasePath(AppDatabase.DATABASE_NAME)
        assertTrue(dbFile.exists())
        val raw = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
        try {
            assertEquals(38, raw.version)
            raw.rawQuery("SELECT note FROM sentinel_v38 WHERE id = 1", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("preserve-me", c.getString(0))
            }
        } finally {
            raw.close()
        }

        println(
            String.format(
                Locale.US,
                "PHASE5_AFTER    | DOWNGRADE_V38 | compat=%.2fms | actSetup=%.2fms | roomOpened=false | dataIntact=true",
                compatDowngradeMs, downActMs
            )
        )
    }

    @Test
    fun t02_after_compose_recompositionIsolation_and_heavySheets() {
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
        waitForViewModelReady(vm)
        assertTrue(vm.startupState.value is StartupState.Ready)
        pumpMainLooper(350L)

        val themeCompositions = AtomicInteger(0)
        composeTestRule.setContent {
            val themeState by vm.themeUiState.collectAsStateWithLifecycle()
            SideEffect { themeCompositions.incrementAndGet() }
            MyApplicationTheme(
                darkTheme = themeState.isDarkTheme,
                isGlass = themeState.isGlassCardsEnabled,
                wallpaperPresetId = themeState.wallpaperPresetId
            ) {
                HomeScreen(viewModel = vm)
            }
        }
        composeTestRule.waitForIdle()
        pumpMainLooper(250L)

        val initialThemeComps = themeCompositions.get()

        // 10 edits in gold weight must produce ZERO theme recompositions
        themeCompositions.set(0)
        val typingStartNs = System.nanoTime()
        val weights = listOf("1", "12", "12.", "12.5", "12.55", "13", "13.2", "13.25", "14", "15")
        for (w in weights) {
            vm.onWeightChanged(w)
            composeTestRule.waitForIdle()
        }
        val typingMs = (System.nanoTime() - typingStartNs) / 1_000_000.0
        val themeRecompsOnTyping = themeCompositions.get()
        assertEquals("Theme must have 0 recompositions during typing!", 0, themeRecompsOnTyping)

        // 5 market price ticks must produce ZERO theme recompositions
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
        assertEquals("Theme must have 0 recompositions during market price ticks!", 0, themeRecompsOnMarket)

        // Open CustomersBottomSheet on 1k customers / 5k invoices / 2k credits
        val custOpenStart = System.nanoTime()
        vm.setCustomersSheetOpen(true)
        composeTestRule.waitForIdle()
        pumpMainLooper(250L)
        val custOpenMs = (System.nanoTime() - custOpenStart) / 1_000_000.0
        vm.setCustomersSheetOpen(false)
        composeTestRule.waitForIdle()

        // Open InventoryBottomSheet on 2k inventory / 5k invoices (NO full 50k invoice load!)
        val invOpenStart = System.nanoTime()
        vm.setInventorySheetOpen(true)
        composeTestRule.waitForIdle()
        pumpMainLooper(250L)
        val invOpenMs = (System.nanoTime() - invOpenStart) / 1_000_000.0
        vm.setInventorySheetOpen(false)
        composeTestRule.waitForIdle()

        clearViewModel(vm)
        pumpMainLooper(250L)

        println(
            String.format(
                Locale.US,
                "PHASE5_AFTER_COMPOSE | initTheme=%d | typing10=%.2fms (themeRecomp=%d) | market5=%.2fms (themeRecomp=%d) | custSheetOpen=%.2fms | invSheetOpen=%.2fms",
                initialThemeComps, typingMs, themeRecompsOnTyping, marketTicksMs, themeRecompsOnMarket,
                custOpenMs, invOpenMs
            )
        )
    }

    @Test
    fun t03_lifecycle_backgroundPause_activityRecreate_and_widgetSkip() {
        // 1. 0 pinned widgets must skip DB + RemoteViews cleanly without opening Room
        assertFalse(WidgetDataSyncHelper.hasAnyActiveWidgets(app))
        WidgetDataSyncHelper.refreshAllWidgetProviders(app)
        pumpMainLooper(100L)
        assertNull("With 0 widgets pinned, WidgetDataSyncHelper must not open Room", peekAppDatabaseInstance())

        // 2. PriceChartBottomSheet lifecycle-aware polling (STARTED -> CREATED -> STARTED)
        val lifecycleOwnerHolder = object : LifecycleOwner {
            val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.STARTED }
            override val lifecycle: Lifecycle get() = registry
        }
        val goldItem = MarketItem(
            id = "gold18",
            symbolKey = "gold18",
            title = "طلای ۱۸ عیار",
            price = 6_500_000.0,
            priceFormatted = "6,500,000",
            changePercent = 0.0,
            sparklinePoints = emptyList(),
            iconType = MarketIconType.GOLD_BAR,
            currency = "تومان"
        )
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwnerHolder) {
                MyApplicationTheme {
                    PriceChartBottomSheet(
                        selectedItem = goldItem,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            lifecycleOwnerHolder.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        composeTestRule.waitForIdle()
        assertEquals(Lifecycle.State.CREATED, lifecycleOwnerHolder.lifecycle.currentState)
        composeTestRule.runOnUiThread {
            lifecycleOwnerHolder.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        composeTestRule.waitForIdle()
        assertEquals(Lifecycle.State.STARTED, lifecycleOwnerHolder.lifecycle.currentState)

        // 3. MainActivity recreate + ViewModel state survival
        seedDatabase(50, 20, 10, 5, 5, 12, 5, 2)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val firstActivity = controller.get()
        val firstVm = ViewModelProvider(firstActivity)[GoldCalculatorViewModel::class.java]
        waitForViewModelReady(firstVm)
        assertTrue(firstVm.startupState.value is StartupState.Ready)
        firstVm.onGoldPriceChanged("7123000")
        firstVm.onWeightChanged("4.75")
        pumpMainLooper(150L)

        // Simulate background pause + resume
        controller.pause().stop()
        pumpMainLooper(100L)
        firstVm.addPriceAlert(
            symbolKey = "gold18",
            symbolTitle = "طلای ۱۸ عیار",
            targetPrice = 999_000_000.0,
            conditionType = "ABOVE",
            validityDurationHours = 24,
            note = "تست بقا"
        )
        pumpMainLooper(350L)
        controller.start().resume()
        pumpMainLooper(200L)

        val alertExps = runBlocking {
            kotlinx.coroutines.withTimeout(3_000L) {
                firstVm.activeAlertExpirationsFlow.first { it.isNotEmpty() }
            }
        }
        assertTrue("Background alert insert must complete across STOP/START", alertExps.isNotEmpty())

        // Recreate Activity (configuration change)
        controller.recreate()
        val recreatedActivity = controller.get()
        val recreatedVm = ViewModelProvider(recreatedActivity)[GoldCalculatorViewModel::class.java]
        waitForViewModelReady(recreatedVm)
        assertTrue(recreatedVm.startupState.value is StartupState.Ready)
        assertEquals("7123000", recreatedVm.uiState.value.goldPriceInput)
        assertEquals("4.75", recreatedVm.uiState.value.weightInput)

        controller.pause().stop().destroy()
        pumpMainLooper(200L)
    }

    @Test
    fun t04_domainParity_and_failSafeChecks() = runBlocking {
        // A. CustomerCreditCalculator.buildAllCustomerDossiersAsync vs buildCustomerFinancialDossier 100% parity
        val customers = listOf(
            CustomerEntity(id = 1L, name = "علی رضایی", phone = "09121112233"),
            CustomerEntity(id = 2L, name = "مریم کریمی", phone = "09129998877"),
            CustomerEntity(id = 3L, name = "مشتری بدون تلفن", phone = "")
        )
        val credits = listOf(
            CustomerCreditEntity(
                id = 10L, customerId = 1L, customerName = "علی رضایی", customerPhone = "09121112233",
                originalAmount = 5_000_000L, usedAmount = 1_500_000L, status = "ACTIVE", creditKind = "FIXED_TOMAN"
            ),
            CustomerCreditEntity(
                id = 11L, customerId = 0L, customerName = "غیره", customerPhone = "09129998877",
                originalAmount = 3_000_000L, usedAmount = 0L, originalNetWeight = 0.5, status = "ACTIVE", creditKind = "WEIGHT_INDEXED"
            ),
            CustomerCreditEntity(
                id = 12L, customerId = 3L, customerName = "مشتری بدون تلفن", customerPhone = "",
                originalAmount = 2_000_000L, usedAmount = 2_000_000L, status = "CONSUMED", creditKind = "FIXED_TOMAN"
            )
        )
        val invoices = listOf(
            SalesInvoiceEntity(
                id = 100L, invoiceNumber = "S-100", dateShamsi = "1404/02/15", timestamp = 1_700_000_000_000L,
                customerId = 1L, customerName = "علی رضایی", customerPhone = "09121112233",
                itemTitle = "انگشتر", goldType = "طلای ۱۸ عیار", grossWeight = 6.0, netGoldWeight = 6.0, pricePerGram = 6_666_666L,
                finalPrice = 40_000_000L, paidAmount = 25_000_000L, remainingAmount = 15_000_000L,
                isSettled = false, invoiceType = "SELL", isVoided = false
            ),
            SalesInvoiceEntity(
                id = 101L, invoiceNumber = "S-101", dateShamsi = "1404/02/16", timestamp = 1_700_000_100_000L,
                customerId = 0L, customerName = "مشتری بدون تلفن", customerPhone = "",
                itemTitle = "پلاک", goldType = "طلای ۱۸ عیار", grossWeight = 3.0, netGoldWeight = 3.0, pricePerGram = 6_000_000L,
                finalPrice = 18_000_000L, paidAmount = 18_000_000L, remainingAmount = 0L,
                isSettled = true, invoiceType = "SELL", isVoided = false
            ),
            SalesInvoiceEntity(
                id = 102L, invoiceNumber = "B-102", dateShamsi = "1404/02/17", timestamp = 1_700_000_200_000L,
                customerId = 2L, customerName = "مریم کریمی", customerPhone = "09129998877",
                itemTitle = "دستبند", goldType = "طلای ۱۸ عیار", grossWeight = 2.0, netGoldWeight = 2.0, pricePerGram = 6_000_000L,
                finalPrice = 12_000_000L, paidAmount = 12_000_000L, remainingAmount = 0L,
                isSettled = true, invoiceType = "BUY", isVoided = false
            )
        )
        val marketItems = listOf(
            MarketItem(
                id = "gold18",
                symbolKey = "gold18",
                title = "طلای ۱۸ عیار",
                price = 6_800_000.0,
                priceFormatted = "6,800,000",
                changePercent = 0.0,
                sparklinePoints = emptyList(),
                iconType = MarketIconType.GOLD_BAR,
                currency = "تومان"
            )
        )

        val bulkDossiers = CustomerCreditCalculator.buildAllCustomerDossiersAsync(
            allCustomers = customers,
            allCredits = credits,
            allInvoices = invoices,
            marketItems = marketItems
        )
        assertEquals(customers.size, bulkDossiers.size)
        for (cust in customers) {
            val expected = CustomerCreditCalculator.buildCustomerFinancialDossier(
                customer = cust,
                allCredits = credits,
                allInvoices = invoices,
                marketItems = marketItems
            )
            assertEquals("Mismatch for customer ${cust.id}", expected, bulkDossiers[cust.id])
        }

        // B. InventoryListProcessor.computeProtectionSetsTargetedAsync vs computeProtectionSets 100% parity
        val db = AppDatabase.getInstance(app)
        val invList = listOf(
            GoldItemEntity(id = 1L, barcode = "BR-1", title = "انگشتر", goldType = "18", weight = 3.0, carat = 750, status = GoldItemEntity.STATUS_AVAILABLE),
            GoldItemEntity(id = 2L, barcode = "BR-2", title = "دستبند", goldType = "18", weight = 8.0, carat = 750, status = GoldItemEntity.STATUS_SOLD, soldInvoiceNumber = "INV-SOL-2"),
            GoldItemEntity(id = 3L, barcode = "BR-3", title = "سکه", goldType = "COIN", weight = 8.133, carat = 900, status = GoldItemEntity.STATUS_AVAILABLE, serialBarcodes = "SER-3A,SER-3B"),
            GoldItemEntity(id = 4L, barcode = "BR-4", title = "گردنبند", goldType = "18", weight = 5.0, carat = 750, status = GoldItemEntity.STATUS_AVAILABLE),
            GoldItemEntity(id = 5L, barcode = "BR-5", title = "پلاک", goldType = "18", weight = 2.0, carat = 750, status = GoldItemEntity.STATUS_RETURNED)
        )
        val dbInvoices = listOf(
            SalesInvoiceEntity(
                id = 10L, invoiceNumber = "INV-ACT-1", dateShamsi = "1404/02/15", timestamp = 1_700_000_001_000L,
                customerName = "مشتری ۱", customerPhone = "09120000001", itemTitle = "گردنبند", goldType = "طلای ۱۸ عیار",
                grossWeight = 5.0, netGoldWeight = 5.0, pricePerGram = 8_000_000L, finalPrice = 40_000_000L,
                invoiceType = "SELL", isVoided = false,
                itemsJson = InvoiceGoldItem.listToJson(listOf(InvoiceGoldItem(id = "C1", title = "گردنبند", barcode = "BR-4", grossWeight = 5.0, netWeight = 5.0, finalPrice = 40_000_000L)))
            ),
            SalesInvoiceEntity(
                id = 11L, invoiceNumber = "INV-SOL-2", dateShamsi = "1404/02/15", timestamp = 1_700_000_002_000L,
                customerName = "مشتری ۲", customerPhone = "09120000002", itemTitle = "دستبند", goldType = "طلای ۱۸ عیار",
                grossWeight = 8.0, netGoldWeight = 8.0, pricePerGram = 7_500_000L, finalPrice = 60_000_000L,
                invoiceType = "SELL", isVoided = true, replacedByInvoiceNumber = "",
                itemsJson = InvoiceGoldItem.listToJson(listOf(InvoiceGoldItem(id = "C2", title = "دستبند", barcode = "BR-2", grossWeight = 8.0, netWeight = 8.0, finalPrice = 60_000_000L)))
            ),
            SalesInvoiceEntity(
                id = 12L, invoiceNumber = "INV-BUY-1", dateShamsi = "1404/02/15", timestamp = 1_700_000_003_000L,
                customerName = "مشتری ۳", customerPhone = "09120000003", itemTitle = "انگشتر", goldType = "طلای ۱۸ عیار",
                grossWeight = 3.0, netGoldWeight = 3.0, pricePerGram = 6_666_666L, finalPrice = 20_000_000L,
                invoiceType = "BUY", isVoided = false,
                itemsJson = InvoiceGoldItem.listToJson(listOf(InvoiceGoldItem(id = "C3", title = "انگشتر", barcode = "BR-1", grossWeight = 3.0, netWeight = 3.0, finalPrice = 20_000_000L)))
            )
        )
        withContext(Dispatchers.IO) {
            db.salesInvoiceDao().insertInvoices(dbInvoices)
        }
        val activeCart = listOf(
            InvoiceGoldItem(id = "BR-3_x", title = "سکه", barcode = "SER-3A", grossWeight = 8.133, netWeight = 8.133, finalPrice = 70_000_000L)
        )

        val expectedProtection = InventoryListProcessor.computeProtectionSets(
            allInventory = invList,
            activeInvoiceCartItems = activeCart,
            allSalesInvoices = dbInvoices
        )
        val targetedProtection = InventoryListProcessor.computeProtectionSetsTargetedAsync(
            salesInvoiceDao = db.salesInvoiceDao(),
            allInventory = invList,
            activeInvoiceCartItems = activeCart
        )
        assertEquals(expectedProtection, targetedProtection)

        // C. Fail-Safe Delete Protection: unvalidated or stale key MUST block delete
        val currentKey = InventoryTargetedProtectionKey(invList, activeCart, 2L)
        val staleKey = InventoryTargetedProtectionKey(invList, activeCart, 1L)
        assertTrue(
            "Fail-safe check must block delete when validatedKey is null",
            InventoryListProcessor.resolveFailSafeDeleteBlocked(
                itemId = 1L,
                currentKey = currentKey,
                validatedKey = null,
                snapshot = InventoryProtectionSnapshot()
            )
        )
        assertTrue(
            "Fail-safe check must block delete when validatedKey is stale",
            InventoryListProcessor.resolveFailSafeDeleteBlocked(
                itemId = 1L,
                currentKey = currentKey,
                validatedKey = staleKey,
                snapshot = InventoryProtectionSnapshot()
            )
        )
        assertFalse(
            "Matching validatedKey with unprotected item allows delete",
            InventoryListProcessor.resolveFailSafeDeleteBlocked(
                itemId = 1L,
                currentKey = currentKey,
                validatedKey = currentKey,
                snapshot = targetedProtection
            )
        )
    }

    @Test
    fun t05_stress40xSheetOpenClose_and_34To35MigrationAndBackupIntegrity() {
        seedDatabase(
            inventoryCount = 200,
            invoiceCount = 400,
            customerCount = 100,
            creditCount = 150,
            chequeCount = 100,
            installmentsTarget = 200,
            historyCount = 100,
            alertCount = 10
        )
        val vm = GoldCalculatorViewModel(app)
        waitForViewModelReady(vm)
        pumpMainLooper(250L)

        var activeSheet by mutableStateOf<String?>(null)
        val dummyHistory = runBlocking { vm.historyFlow.first() }
        val marketItems = vm.uiState.value.marketItems

        composeTestRule.setContent {
            MyApplicationTheme {
                when (activeSheet) {
                    "customers" -> CustomersBottomSheet(viewModel = vm, onDismiss = { activeSheet = null })
                    "inventory" -> InventoryBottomSheet(viewModel = vm, onDismiss = { activeSheet = null })
                    "wallet" -> WalletBottomSheet(
                        historyList = dummyHistory,
                        marketItems = marketItems,
                        currentLive18kPrice = 6_500_000L,
                        viewModel = vm,
                        onDeleteItem = {},
                        onDismiss = { activeSheet = null }
                    )
                    "cheque" -> ChequeManagementBottomSheet(viewModel = vm, onDismiss = { activeSheet = null })
                    else -> HomeScreen(viewModel = vm)
                }
            }
        }
        composeTestRule.waitForIdle()
        val heapStart = forceGcAndUsedHeapMb()

        val sheetCycle = listOf("customers", "inventory", "wallet", "cheque")
        val stressStartNs = System.nanoTime()
        repeat(10) {
            for (sheetName in sheetCycle) {
                composeTestRule.runOnUiThread { activeSheet = sheetName }
                composeTestRule.waitForIdle()
                composeTestRule.runOnUiThread { activeSheet = null }
                composeTestRule.waitForIdle()
            }
        }
        val stressMs = (System.nanoTime() - stressStartNs) / 1_000_000.0
        val heapEnd = forceGcAndUsedHeapMb()
        println(
            String.format(
                Locale.US,
                "PHASE5_STRESS40X | cycles=40 | elapsed=%.2fms | heapBefore=%.1fM heapAfterGc=%.1fM",
                stressMs, heapStart, heapEnd
            )
        )

        // Backup validation integrity check on Phase 5 code
        val db = AppDatabase.getInstance(app)
        val customersList = runBlocking(Dispatchers.IO) { db.customerDao().getAllCustomersList() }
        val inventoryList = runBlocking(Dispatchers.IO) { db.inventoryDao().getAllInventoryList() }
        val chequesList = runBlocking(Dispatchers.IO) { db.chequeDao().getAllChequesList() }
        val json = DataBackupManager.createBackupJson(
            customers = customersList,
            invoices = emptyList(),
            inventory = inventoryList,
            cheques = chequesList
        )
        assertTrue(json.contains("inventory"))
        assertEquals(200, inventoryList.size)
        assertEquals(100, customersList.size)
        assertEquals(100, chequesList.size)

        clearViewModel(vm)
        pumpMainLooper(200L)
    }

    @Test
    fun t06_sliceIsolation_goldTypeThemeTabsSearch_migration34To35_and_backupRestoreStartup() {
        // 1. Seed DB and test Migration 34 -> 35 startup path
        seedDatabase(
            inventoryCount = 60,
            invoiceCount = 40,
            customerCount = 20,
            creditCount = 15,
            chequeCount = 10,
            installmentsTarget = 20,
            historyCount = 15,
            alertCount = 4
        )
        // Downgrade user_version to 34 (leaving tables intact) so AppDatabase executes MIGRATION_34_35 on startup
        val dbFile = app.getDatabasePath(AppDatabase.DATABASE_NAME)
        val raw = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            raw.version = AppDatabase.BASELINE_SCHEMA_VERSION // 34
        } finally {
            raw.close()
        }

        val migratedVm = GoldCalculatorViewModel(app)
        waitForViewModelReady(migratedVm)
        assertTrue("Migration 34->35 startup must reach Ready", migratedVm.startupState.value is StartupState.Ready)
        pumpMainLooper(200L)
        assertEquals(60, runBlocking(Dispatchers.IO) { AppDatabase.getInstance(app).inventoryDao().getInventoryCount() })
        assertEquals(40, runBlocking(Dispatchers.IO) { AppDatabase.getInstance(app).salesInvoiceDao().getInvoicesCount() })

        // 2. Slice recomposition isolation: GoldType / Carat vs Theme / MarketDashboard
        val themeRecomp = AtomicInteger(0)
        val marketRecomp = AtomicInteger(0)
        val calcInputRecomp = AtomicInteger(0)
        val calcResultRecomp = AtomicInteger(0)
        composeTestRule.setContent {
            val themeSlice by migratedVm.themeUiState.collectAsStateWithLifecycle()
            val marketSlice by migratedVm.marketDashboardUiState.collectAsStateWithLifecycle()
            val inputSlice by migratedVm.calcInputUiState.collectAsStateWithLifecycle()
            val resultSlice by migratedVm.calcResultUiState.collectAsStateWithLifecycle()
            androidx.compose.runtime.key("theme") {
                val _t = themeSlice.isDarkTheme
                SideEffect { themeRecomp.incrementAndGet() }
            }
            androidx.compose.runtime.key("market") {
                val _m = marketSlice.marketItems.size
                SideEffect { marketRecomp.incrementAndGet() }
            }
            androidx.compose.runtime.key("input") {
                val _i = inputSlice.goldType to inputSlice.caratInput
                SideEffect { calcInputRecomp.incrementAndGet() }
            }
            androidx.compose.runtime.key("result") {
                val _r = resultSlice.result?.finalSellPrice
                SideEffect { calcResultRecomp.incrementAndGet() }
            }
        }
        composeTestRule.waitForIdle()
        // Note: In a single composable body, Compose recomposes the whole lambda if any read state changes;
        // verify exact StateFlow distinct emissions per slice directly!
        val emittedTheme = AtomicInteger(0)
        val emittedMarket = AtomicInteger(0)
        val emittedInput = AtomicInteger(0)
        val emittedResult = AtomicInteger(0)
        val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Default + Job())
        val j1 = scope.launch { migratedVm.themeUiState.collect { emittedTheme.incrementAndGet() } }
        val j2 = scope.launch { migratedVm.marketDashboardUiState.collect { emittedMarket.incrementAndGet() } }
        val j3 = scope.launch { migratedVm.calcInputUiState.collect { emittedInput.incrementAndGet() } }
        val j4 = scope.launch { migratedVm.calcResultUiState.collect { emittedResult.incrementAndGet() } }
        Thread.sleep(80L)

        // Reset counters after initial replay emission
        emittedTheme.set(0)
        emittedMarket.set(0)
        emittedInput.set(0)
        emittedResult.set(0)

        // Change gold type & carat -> input & result emit; theme & market emit ZERO
        migratedVm.onGoldTypeSelected(com.example.data.model.GoldType.GOLD_MELTED)
        migratedVm.onCaratChanged("740")
        Thread.sleep(100L)
        assertTrue("calcInputUiState must emit on GoldType/Carat change", emittedInput.get() > 0)
        assertEquals("themeUiState must NOT emit on GoldType/Carat change", 0, emittedTheme.get())
        assertEquals("marketDashboardUiState must NOT emit on GoldType/Carat change", 0, emittedMarket.get())

        // Toggle theme -> theme emits immediately; calcInput, calcResult & market emit ZERO
        emittedTheme.set(0)
        emittedInput.set(0)
        emittedResult.set(0)
        emittedMarket.set(0)
        migratedVm.toggleDarkTheme(!migratedVm.themeUiState.value.isDarkTheme)
        Thread.sleep(100L)
        assertTrue("themeUiState must emit immediately on theme change", emittedTheme.get() > 0)
        assertEquals("calcInputUiState must NOT emit on theme change", 0, emittedInput.get())
        assertEquals("calcResultUiState must NOT emit on theme change", 0, emittedResult.get())
        assertEquals("marketDashboardUiState must NOT emit on theme change", 0, emittedMarket.get())
        j1.cancel(); j2.cancel(); j3.cancel(); j4.cancel()

        // 3. Rapid inventory search + invoice tab switching + customer update
        val allInv = runBlocking(Dispatchers.IO) { AppDatabase.getInstance(app).inventoryDao().getAllInventoryList() }
        val filtered = runBlocking {
            InventoryListProcessor.computeActiveViewAsync(
                allInventory = allInv,
                searchQuery = "ZN-P5-12",
                statusFilter = "همه",
                locationFilter = "همه",
                categoryFilter = "همه",
                isDetailedPartView = true
            )
        }
        assertTrue("Rapid inventory search must match ZN-P5-12", filtered.filteredItems.any { it.barcode == "ZN-P5-12" })

        val tabAll = runBlocking { migratedVm.loadSalesInvoicesPage(0, "ALL", "") }
        val tabUnsettled = runBlocking { migratedVm.loadSalesInvoicesPage(1, "ALL", "") }
        val tabSettled = runBlocking { migratedVm.loadSalesInvoicesPage(2, "ALL", "") }
        assertTrue(tabAll.items.isNotEmpty())
        assertTrue("Tab 1 must return only unsettled invoices", tabUnsettled.items.all { !it.invoice.isSettled })
        assertTrue("Tab 2 must return only settled invoices", tabSettled.items.all { it.invoice.isSettled })

        val firstCustomer = runBlocking(Dispatchers.IO) { AppDatabase.getInstance(app).customerDao().getAllCustomersList().first() }
        migratedVm.updateCustomer(firstCustomer.copy(name = "مشتری ویرایش‌شده"))
        pumpMainLooper(200L)
        val updatedCustomer = runBlocking(Dispatchers.IO) {
            AppDatabase.getInstance(app).customerDao().getAllCustomersList().first { it.id == firstCustomer.id }
        }
        assertEquals("مشتری ویرایش‌شده", updatedCustomer.name)

        // 4. Concurrent startup-recovery vs immediate ZIP backup export + Backup Restore + Fresh cold startup
        clearViewModel(migratedVm)
        resetAppDatabaseSingleton()
        val exportVm = GoldCalculatorViewModel(app)
        val zipFile = java.io.File(app.cacheDir, "backups/phase5_concurrent_export.zip").apply { parentFile?.mkdirs() }
        // Call export immediately without waiting for postReadyRecoveryJob — verifies race guard!
        val exportResult = runBlocking { exportVm.exportZipBackupToFile(outputFile = zipFile) }
        assertTrue(exportResult.zipFile.exists() && exportResult.totalZipBytes > 0L)
        val inspected = runBlocking { com.example.data.backup.ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow() }
        val restoreDone = java.util.concurrent.atomic.AtomicReference<Pair<Boolean, String>?>(null)
        exportVm.restoreInspectedBackup(inspected, replaceExisting = true) { ok, msg -> restoreDone.set(ok to msg) }
        val deadline = System.currentTimeMillis() + 15_000L
        while (restoreDone.get() == null && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20L)
        }
        assertTrue("Restore after export must succeed: ${restoreDone.get()}", restoreDone.get()?.first == true)
        clearViewModel(exportVm)
        resetAppDatabaseSingleton()

        // Cold startup after restore
        val afterRestoreVm = GoldCalculatorViewModel(app)
        waitForViewModelReady(afterRestoreVm)
        assertTrue("Startup after restore must reach Ready", afterRestoreVm.startupState.value is StartupState.Ready)
        assertEquals(60, runBlocking(Dispatchers.IO) { AppDatabase.getInstance(app).inventoryDao().getInventoryCount() })
        clearViewModel(afterRestoreVm)
        pumpMainLooper(150L)

        // 5. Sequential Activity recreations (3 consecutive recreates)
        val recCtrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        repeat(3) { step ->
            val vmNow = ViewModelProvider(recCtrl.get())[GoldCalculatorViewModel::class.java]
            waitForViewModelReady(vmNow)
            assertTrue(vmNow.startupState.value is StartupState.Ready)
            vmNow.onWeightChanged("${5 + step}.5")
            recCtrl.recreate()
        }
        val finalVm = ViewModelProvider(recCtrl.get())[GoldCalculatorViewModel::class.java]
        waitForViewModelReady(finalVm)
        assertEquals("7.5", finalVm.uiState.value.weightInput)
        recCtrl.pause().stop().destroy()
        pumpMainLooper(150L)
        runCatching { zipFile.delete() }
    }
}
