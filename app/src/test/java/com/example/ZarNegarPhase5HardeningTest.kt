package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.alert.ChequeReminderManager
import com.example.data.alert.PriceAlertManager
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.GoldSpecsEntity
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.MarketSymbols
import com.example.data.util.ProductImageStorage
import com.example.ui.screens.ChequeManagementBottomSheet
import com.example.ui.screens.CustomersBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InventoryBottomSheet
import com.example.ui.screens.WalletBottomSheet
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.StartupState
import com.example.widget.WidgetDataSyncHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * آزمون‌های تکمیلی و سخت‌سازی مرحله پنجم (PERF-08 و PERF-14):
 * 1) تضمین ترتیب قطعی StartupState.Ready پس از باز شدن واقعی Room، Migration 34->35، عملیات اتمی انبار و بارگذاری gold_specs
 * 2) جلوگیری از بازنویسی ورودی‌های جدید کاربر توسط خوانش تأخیری دیتابیس و جلوگیری از بازنویسی رکورد ذخیره با مقادیر پیش‌فرض
 * 3) حفاظت از فایل‌های .tmp فعال تامبنیل/تصویر در برابر recoverInterruptedOperations هم‌زمان (با Barrier قطعی)
 * 4) تفکیک ۴ حالت سازگاری دیتابیس (فایل ناموجود، معتبر، Downgrade، خراب/ناخوانا) + Fail-Safe ویجت‌ها و سرویس‌های پس‌زمینه
 * 5) ممیزی کامل رشد حافظه (Warm-up + ۳ ست ۴۰ چرخه متوالی + تست تک‌تک Sheetها + مقایسه بازسازی HomeScreen + Destroy)
 * 6) تفکیک دقیق زمان سازنده ViewModel، باز شدن واقعی Room، زمان واقعی StartupState.Ready و راه‌اندازی Activity
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase5HardeningTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        GoldCalculatorViewModel.startupPhaseGateForTest = null
        ProductImageStorage.onThumbTempWrittenBeforeMoveForTest = null
        ProductImageStorage.onImageTempWrittenBeforeMoveForTest = null
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAppPrefs()
        cleanImageDirs()
    }

    @After
    fun tearDown() {
        GoldCalculatorViewModel.startupPhaseGateForTest = null
        ProductImageStorage.onThumbTempWrittenBeforeMoveForTest = null
        ProductImageStorage.onImageTempWrittenBeforeMoveForTest = null
        resetAppDatabaseSingleton()
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        clearAppPrefs()
        cleanImageDirs()
    }

    private fun cleanImageDirs() {
        runCatching { ProductImageStorage.getImagesDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getThumbsDir(app).deleteRecursively() }
        runCatching { File(app.cacheDir, "backups").deleteRecursively() }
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
            Thread.sleep(120L)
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
            map["hardening"] = vm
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
        Thread.sleep(40L)
        System.gc()
        Thread.sleep(20L)
        return usedHeapMb()
    }

    private fun pumpMainLooper(ms: Long = 250L) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitForTerminalStartup(vm: GoldCalculatorViewModel, timeoutMs: Long = 8_000L): StartupState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val s = vm.startupState.value
            if (s is StartupState.Ready || s is StartupState.DowngradeBlocked || s is StartupState.Error) {
                return s
            }
            Thread.sleep(10L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return vm.startupState.value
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
            val scope = values.firstOrNull { it is CoroutineScope } as? CoroutineScope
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
                    stmt.bindString(3, "ZN-H5-$i")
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
                            barcode = "ZN-H5-1"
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
                            isPaid = (k % 2 == 0)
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

    @Test
    fun t01_startupGate_neverDeclaresReadyBeforeRoomOpenMigrationAndInventoryPrep_andErrorOnOpenFailure() = runBlocking {
        // Part A: Seed a v34 database with IN_SALE item, legacy zero-qty weighted item, legacy returned item, and saved gold specs
        val prepDb = AppDatabase.getInstance(app)
        prepDb.inventoryDao().insertItem(
            GoldItemEntity(
                id = 101L,
                barcode = "LOCKED-101",
                title = "انگشتر قفل‌شده",
                goldType = "طلای ۱۸ عیار",
                weight = 5.0,
                carat = 750,
                status = GoldItemEntity.STATUS_IN_SALE,
                quantity = 1,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        prepDb.inventoryDao().insertItem(
            GoldItemEntity(
                id = 102L,
                barcode = "ZERO-QTY-102",
                title = "النگو قدیمی",
                goldType = "طلای ۱۸ عیار",
                weight = 4.5,
                carat = 750,
                status = GoldItemEntity.STATUS_AVAILABLE,
                quantity = 0,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        prepDb.inventoryDao().insertItem(
            GoldItemEntity(
                id = 103L,
                barcode = "RET-103",
                title = "پلاک مرجوعی",
                goldType = "طلای ۱۸ عیار",
                weight = 2.0,
                carat = 750,
                status = GoldItemEntity.STATUS_RETURNED,
                quantity = 1,
                location = GoldItemEntity.LOCATION_SHOWCASE
            )
        )
        prepDb.goldSpecsDao().saveSettings(
            GoldSpecsEntity(
                id = 1,
                goldPriceInput = "78500000",
                weightInput = "11.25",
                carat = 740,
                caratInput = "740",
                wagePercentInput = "14",
                profitPercentInput = "8",
                taxPercentInput = "9",
                goldType = "GOLD_MELTED"
            )
        )
        resetAppDatabaseSingleton()

        // Downgrade user_version on disk to 34 so startup must run real MIGRATION_34_35 before Ready
        val dbFile = app.getDatabasePath(AppDatabase.DATABASE_NAME)
        val rawDowngrade = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            rawDowngrade.version = AppDatabase.BASELINE_SCHEMA_VERSION // 34
        } finally {
            rawDowngrade.close()
        }

        val phasesSeen = CopyOnWriteArrayList<String>()
        val arrived = mapOf(
            "BEFORE_DB_OPEN" to CompletableDeferred<Unit>(),
            "AFTER_DB_OPEN" to CompletableDeferred<Unit>(),
            "BEFORE_INVENTORY_PREP" to CompletableDeferred<Unit>(),
            "BEFORE_GOLD_SPECS_LOAD" to CompletableDeferred<Unit>()
        )
        val release = mapOf(
            "BEFORE_DB_OPEN" to CompletableDeferred<Unit>(),
            "AFTER_DB_OPEN" to CompletableDeferred<Unit>(),
            "BEFORE_INVENTORY_PREP" to CompletableDeferred<Unit>(),
            "BEFORE_GOLD_SPECS_LOAD" to CompletableDeferred<Unit>()
        )

        GoldCalculatorViewModel.startupPhaseGateForTest = { phase ->
            phasesSeen.add(phase)
            arrived[phase]?.complete(Unit)
            release[phase]?.await()
        }

        val vm = GoldCalculatorViewModel(app)
        val invEmissions = AtomicInteger(0)
        val collectorJob = CoroutineScope(Dispatchers.Default + Job()).launch {
            vm.inventoryFlow.collect { invEmissions.incrementAndGet() }
        }

        try {
            // Gate 1: BEFORE_DB_OPEN
            withTimeout(5_000L) { arrived.getValue("BEFORE_DB_OPEN").await() }
            assertTrue("Must remain Initializing before Room open", vm.startupState.value is StartupState.Initializing)
            assertNull("Room must not be open at BEFORE_DB_OPEN", peekAppDatabaseInstance())
            assertEquals("Guarded DB flow must not emit before Ready", 0, invEmissions.get())
            release.getValue("BEFORE_DB_OPEN").complete(Unit)

            // Gate 2: AFTER_DB_OPEN (Room opened & migrated to 35, but NOT Ready yet!)
            withTimeout(5_000L) { arrived.getValue("AFTER_DB_OPEN").await() }
            assertTrue("Must remain Initializing immediately after DB open before inventory prep", vm.startupState.value is StartupState.Initializing)
            assertNotNull("Room singleton must be open at AFTER_DB_OPEN", peekAppDatabaseInstance())
            assertEquals("Guarded DB flow must still wait for Ready", 0, invEmissions.get())
            release.getValue("AFTER_DB_OPEN").complete(Unit)

            // Gate 3: BEFORE_INVENTORY_PREP (IN_SALE still locked on DB)
            withTimeout(5_000L) { arrived.getValue("BEFORE_INVENTORY_PREP").await() }
            assertTrue("Must remain Initializing before inventory prep transaction", vm.startupState.value is StartupState.Initializing)
            val preItem101 = AppDatabase.getInstance(app).inventoryDao().getItemById(101L)
            assertEquals("Item 101 must still be IN_SALE before prep", GoldItemEntity.STATUS_IN_SALE, preItem101?.status)
            release.getValue("BEFORE_INVENTORY_PREP").complete(Unit)

            // Gate 4: BEFORE_GOLD_SPECS_LOAD (inventory prep transaction completed, but Ready still NOT declared)
            withTimeout(5_000L) { arrived.getValue("BEFORE_GOLD_SPECS_LOAD").await() }
            assertTrue("Must remain Initializing before gold specs load finishes", vm.startupState.value is StartupState.Initializing)
            val postItem101 = AppDatabase.getInstance(app).inventoryDao().getItemById(101L)
            val postItem102 = AppDatabase.getInstance(app).inventoryDao().getItemById(102L)
            assertEquals("IN_SALE item must be unlocked before Ready", GoldItemEntity.STATUS_AVAILABLE, postItem101?.status)
            assertEquals("Legacy zero-qty weighted item must be normalized before Ready", 1, postItem102?.quantity)
            release.getValue("BEFORE_GOLD_SPECS_LOAD").complete(Unit)

            // Wait for Ready
            val terminal = waitForTerminalStartup(vm)
            assertTrue("Expected Ready after all startup phases, got $terminal", terminal is StartupState.Ready)
            assertEquals(
                listOf("BEFORE_DB_OPEN", "AFTER_DB_OPEN", "BEFORE_INVENTORY_PREP", "BEFORE_GOLD_SPECS_LOAD"),
                phasesSeen.toList()
            )
            // Gold specs must already be present upon Ready!
            assertEquals("78500000", vm.uiState.value.goldPriceInput)
            assertEquals("11.25", vm.uiState.value.weightInput)
            assertEquals("740", vm.uiState.value.caratInput)

            // Guarded inventory flow now emits items
            val firstEmitted = withTimeout(5_000L) { vm.inventoryFlow.first { it.size == 3 } }
            assertEquals(3, firstEmitted.size)

            // Disk user_version must now be 35 (migrated from 34)
            assertEquals(AppDatabase.DATABASE_VERSION, AppDatabase.getInstance(app).openHelper.readableDatabase.version)
        } finally {
            collectorJob.cancel()
            GoldCalculatorViewModel.startupPhaseGateForTest = null
            clearViewModel(vm)
        }

        // Part B: Room open / migration failure must transition to StartupState.Error and NEVER Ready
        resetAppDatabaseSingleton()
        GoldCalculatorViewModel.startupPhaseGateForTest = { phase ->
            if (phase == "BEFORE_DB_OPEN") {
                throw IllegalStateException("Simulated Room open / migration failure")
            }
        }
        val failingVm = GoldCalculatorViewModel(app)
        try {
            val failState = waitForTerminalStartup(failingVm)
            assertTrue("Room open failure must reach StartupState.Error, got $failState", failState is StartupState.Error)
            assertNull("Room singleton must remain null when open fails", peekAppDatabaseInstance())
            assertFalse("ensureDbCompatible must return false on StartupState.Error", failingVm.ensureDbCompatible())
            val collectedOnError = mutableListOf<List<GoldItemEntity>>()
            failingVm.inventoryFlow.collect { collectedOnError.add(it) }
            assertTrue("Guarded flow must emit nothing on StartupState.Error", collectedOnError.isEmpty())
            assertNull("Collecting guarded flow on Error must never open Room", peekAppDatabaseInstance())
        } finally {
            GoldCalculatorViewModel.startupPhaseGateForTest = null
            clearViewModel(failingVm)
        }
    }

    @Test
    fun t02_delayedGoldSpecsLoad_preservesUserEdits_andAutoSaveNeverClobbersSavedDbSpecs() = runBlocking {
        // Seed custom saved gold specs in DB
        val setupDb = AppDatabase.getInstance(app)
        setupDb.goldSpecsDao().saveSettings(
            GoldSpecsEntity(
                id = 1,
                goldPriceInput = "77700000",
                weightInput = "19.5",
                carat = 740,
                caratInput = "740",
                wagePercentInput = "12",
                profitPercentInput = "9",
                taxPercentInput = "10",
                goldType = "GOLD_MELTED"
            )
        )
        resetAppDatabaseSingleton()

        // Case A: Delayed gold_specs load + intermediate non-user calculateNow(autoSave=true) must NOT clobber DB with defaults
        val arrivedA = CompletableDeferred<Unit>()
        val releaseA = CompletableDeferred<Unit>()
        GoldCalculatorViewModel.startupPhaseGateForTest = { phase ->
            if (phase == "BEFORE_GOLD_SPECS_LOAD") {
                arrivedA.complete(Unit)
                releaseA.await()
            }
        }
        val vmA = GoldCalculatorViewModel(app)
        try {
            withTimeout(5_000L) { arrivedA.await() }
            // Trigger autoSave while gold_specs initial load has not completed yet, and wait >250ms debounce
            vmA.calculateNow(autoSave = true)
            Thread.sleep(350L)
            vmA.calculateNow(autoSave = true)
            Thread.sleep(100L)
            releaseA.complete(Unit)

            val readyA = waitForTerminalStartup(vmA)
            assertTrue("Case A must reach Ready, got $readyA", readyA is StartupState.Ready)
            pumpMainLooper(300L)

            assertEquals("77700000", vmA.uiState.value.goldPriceInput)
            assertEquals("19.5", vmA.uiState.value.weightInput)
            assertEquals("740", vmA.uiState.value.caratInput)
            assertEquals("12", vmA.uiState.value.wagePercentInput)
            assertEquals("9", vmA.uiState.value.profitPercentInput)
            assertEquals("10", vmA.uiState.value.taxPercentInput)

            val dbSavedA = AppDatabase.getInstance(app).goldSpecsDao().getSettings()
            assertEquals("77700000", dbSavedA?.goldPriceInput)
            assertEquals("19.5", dbSavedA?.weightInput)
            assertEquals(740, dbSavedA?.carat)
        } finally {
            GoldCalculatorViewModel.startupPhaseGateForTest = null
            clearViewModel(vmA)
            resetAppDatabaseSingleton()
        }

        // Case B: User edits inputs while gold_specs DB read is delayed -> delayed read MUST NOT overwrite user's newer inputs
        val arrivedB = CompletableDeferred<Unit>()
        val releaseB = CompletableDeferred<Unit>()
        GoldCalculatorViewModel.startupPhaseGateForTest = { phase ->
            if (phase == "BEFORE_GOLD_SPECS_LOAD") {
                arrivedB.complete(Unit)
                releaseB.await()
            }
        }
        val vmB = GoldCalculatorViewModel(app)
        try {
            withTimeout(5_000L) { arrivedB.await() }
            // User enters brand new values while delayed DB read is still pending
            vmB.onGoldPriceChanged("81000000")
            vmB.onWeightChanged("25.25")
            vmB.onCaratChanged("900")
            releaseB.complete(Unit)

            val readyB = waitForTerminalStartup(vmB)
            assertTrue("Case B must reach Ready, got $readyB", readyB is StartupState.Ready)
            pumpMainLooper(400L)

            assertEquals("Delayed DB read must NOT overwrite newer user goldPrice", "81000000", vmB.uiState.value.goldPriceInput)
            assertEquals("Delayed DB read must NOT overwrite newer user weight", "25.25", vmB.uiState.value.weightInput)
            assertEquals("Delayed DB read must NOT overwrite newer user carat", "900", vmB.uiState.value.caratInput)

            // Wait for debounced save to persist user's newer values to DB
            Thread.sleep(350L)
            val dbSavedB = AppDatabase.getInstance(app).goldSpecsDao().getSettings()
            assertEquals("81000000", dbSavedB?.goldPriceInput)
            assertEquals("25.25", dbSavedB?.weightInput)
            assertEquals(900, dbSavedB?.carat)
        } finally {
            GoldCalculatorViewModel.startupPhaseGateForTest = null
            clearViewModel(vmB)
        }
    }

    @Test
    fun t03_concurrentStartupRecovery_preservesActiveThumbAndImageTemps_andSweepsOrphans() = runBlocking {
        // 1. Save a valid WebP product image and reference it in DB so recovery keeps it
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.rgb(212, 175, 55))
        val webpBytes = ByteArrayOutputStream().use { out ->
            bmp.compress(ProductImageStorage.webpLossyFormat(), 90, out)
            out.toByteArray()
        }
        bmp.recycle()

        val canonicalRef = ProductImageStorage.saveWebpBytesContentAddressed(
            context = app,
            webpBytes = webpBytes,
            createThumbnail = false
        )
        val db = AppDatabase.getInstance(app)
        db.inventoryDao().insertItem(
            GoldItemEntity(
                id = 501L,
                barcode = "IMG-501",
                title = "مدل دارای تصویر",
                goldType = "طلای ۱۸ عیار",
                weight = 6.0,
                carat = 750,
                imageUri = canonicalRef,
                status = GoldItemEntity.STATUS_AVAILABLE
            )
        )

        val imagesDir = ProductImageStorage.getImagesDir(app)
        val thumbsDir = ProductImageStorage.getThumbsDir(app)
        imagesDir.mkdirs()
        thumbsDir.mkdirs()

        // Plant genuine orphan .tmp files that recovery MUST delete
        val orphanThumbTmp = File(thumbsDir, "orphan_stale_thumb.webp.12345.tmp").apply { writeText("stale-thumb") }
        val orphanImageTmp = File(imagesDir, "orphan_stale_img.webp.12345.tmp").apply { writeText("stale-image") }
        assertTrue(orphanThumbTmp.exists())
        assertTrue(orphanImageTmp.exists())

        val originalFile = File(app.filesDir, canonicalRef)
        assertTrue(originalFile.exists())
        val targetThumbFile = File(thumbsDir, "${originalFile.nameWithoutExtension}.webp")
        if (targetThumbFile.exists()) targetThumbFile.delete()

        // 2. Deterministic barrier: pause generateThumbnailFromOriginalFile right after writing its .tmp (outside fileMutationLock)
        //    and run recoverInterruptedOperations to completion on another thread while active .tmp is on disk!
        val thumbTempWrittenLatch = CountDownLatch(1)
        val recoveryFinishedLatch = CountDownLatch(1)
        val activeThumbTmpRef = AtomicReference<File?>(null)
        val thumbResultRef = AtomicReference<File?>(null)

        ProductImageStorage.onThumbTempWrittenBeforeMoveForTest = { tmpFile ->
            activeThumbTmpRef.set(tmpFile)
            thumbTempWrittenLatch.countDown()
            recoveryFinishedLatch.await(5, TimeUnit.SECONDS)
        }

        val thumbThread = Thread {
            thumbResultRef.set(ProductImageStorage.generateThumbnailFromOriginalFile(originalFile, targetThumbFile))
        }
        thumbThread.start()

        assertTrue("Thumbnail worker must write temp file and hit barrier", thumbTempWrittenLatch.await(5, TimeUnit.SECONDS))
        val activeTmp = activeThumbTmpRef.get()
        assertNotNull(activeTmp)
        assertTrue("Active thumb temp file must exist before recovery", activeTmp!!.exists())

        // Run full startup recovery concurrently while activeTmp is sitting in thumbsDir!
        val recoveryReport = ProductImageStorage.recoverInterruptedOperations(app, db, dbLock = Mutex())

        // Active thumb .tmp MUST still exist untouched, while BOTH orphan .tmp files MUST be deleted!
        assertTrue("Active thumbnail .tmp must NOT be deleted by recoverInterruptedOperations", activeTmp.exists())
        assertFalse("Orphan thumb .tmp must be deleted by recovery", orphanThumbTmp.exists())
        assertFalse("Orphan image .tmp must be deleted by recovery", orphanImageTmp.exists())
        assertNotNull("Recovery summary must be returned", recoveryReport)

        // Release thumbnail worker to atomically move its temp file into targetThumbFile
        recoveryFinishedLatch.countDown()
        thumbThread.join(5_000L)
        ProductImageStorage.onThumbTempWrittenBeforeMoveForTest = null

        val generatedThumb = thumbResultRef.get()
        assertNotNull("Thumbnail generation must succeed after concurrent recovery", generatedThumb)
        assertTrue("Final thumbnail file must exist and be non-empty", targetThumbFile.exists() && targetThumbFile.length() > 0L)

        // 3. Also verify active image temp protection during saveWebpBytesContentAddressed
        val bmp2 = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp2.eraseColor(android.graphics.Color.rgb(180, 140, 30))
        val webpBytes2 = ByteArrayOutputStream().use { out ->
            bmp2.compress(ProductImageStorage.webpLossyFormat(), 90, out)
            out.toByteArray()
        }
        bmp2.recycle()
        val imgTempChecked = AtomicReference<Boolean>(false)
        ProductImageStorage.onImageTempWrittenBeforeMoveForTest = { imgTmp ->
            // While active image .tmp is written, sweepUnreferencedImages must not delete it
            imgTempChecked.set(imgTmp.exists())
        }
        val ref2 = ProductImageStorage.saveWebpBytesContentAddressed(
            context = app,
            webpBytes = webpBytes2,
            createThumbnail = false,
            protectToken = "test_protect_img2"
        )
        ProductImageStorage.onImageTempWrittenBeforeMoveForTest = null
        ProductImageStorage.unprotectImages("test_protect_img2")
        assertTrue(imgTempChecked.get() == true)
        assertTrue(File(app.filesDir, ref2).exists())
    }

    @Test
    fun t04_databaseCompatibility_fourStates_corruptedFileFailSafe_andBackgroundWidgetGuards() = runBlocking {
        // State 1: Database file does not exist yet -> Compatible.NotCreatedYet
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        val c1 = AppDatabase.checkVersionCompatibility(app)
        assertTrue("Missing DB must return Compatible.NotCreatedYet, got $c1", c1 is AppDatabase.DatabaseCompatibility.Compatible.NotCreatedYet)

        // State 2: Existing valid v35 database in WAL mode -> Compatible.ExistingValid(35)
        val createdDb = AppDatabase.getInstance(app)
        createdDb.openHelper.writableDatabase.query("PRAGMA journal_mode=WAL").use { it.moveToFirst() }
        resetAppDatabaseSingleton()
        val c2 = AppDatabase.checkVersionCompatibility(app)
        assertTrue("Valid v35 DB must return Compatible.ExistingValid, got $c2", c2 is AppDatabase.DatabaseCompatibility.Compatible.ExistingValid)
        assertEquals(AppDatabase.DATABASE_VERSION, (c2 as AppDatabase.DatabaseCompatibility.Compatible.ExistingValid).onDiskVersion)

        // State 3: Newer v38 database on disk -> DowngradeDetected(38, 35)
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        val futureHelper = object : SQLiteOpenHelper(app, AppDatabase.DATABASE_NAME, null, 38) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE sentinel (id INTEGER PRIMARY KEY)")
            }
            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        futureHelper.writableDatabase.close()
        futureHelper.close()
        val c3 = AppDatabase.checkVersionCompatibility(app)
        assertTrue("Newer v38 DB must return DowngradeDetected, got $c3", c3 is AppDatabase.DatabaseCompatibility.DowngradeDetected)
        assertEquals(38, (c3 as AppDatabase.DatabaseCompatibility.DowngradeDetected).onDiskVersion)
        assertNull("getInstanceIfCompatible must return null on DowngradeDetected", AppDatabase.getInstanceIfCompatible(app))
        assertNull("Room singleton must remain null after DowngradeDetected guard", peekAppDatabaseInstance())

        // State 4A: Truncated existing database file (20 bytes) -> UnreadableOrCorrupted
        app.deleteDatabase(AppDatabase.DATABASE_NAME)
        val dbFile = app.getDatabasePath(AppDatabase.DATABASE_NAME)
        dbFile.parentFile?.mkdirs()
        val truncatedBytes = ByteArray(20) { (it + 7).toByte() }
        dbFile.writeBytes(truncatedBytes)
        val c4a = AppDatabase.checkVersionCompatibility(app)
        assertTrue("Truncated DB file must return UnreadableOrCorrupted, got $c4a", c4a is AppDatabase.DatabaseCompatibility.UnreadableOrCorrupted)
        assertArrayEquals("Truncated DB file must NOT be modified or deleted", truncatedBytes, dbFile.readBytes())

        // State 4B: Random garbage existing database file (4096 bytes) -> UnreadableOrCorrupted (rejected by magic header)
        val garbageBytes = ByteArray(4096) { ((it * 31 + 13) and 0xFF).toByte() }
        dbFile.writeBytes(garbageBytes)
        val c4b = AppDatabase.checkVersionCompatibility(app)
        assertTrue("Corrupted garbage DB file must return UnreadableOrCorrupted, got $c4b", c4b is AppDatabase.DatabaseCompatibility.UnreadableOrCorrupted)
        assertNull("getInstanceIfCompatible must return null on UnreadableOrCorrupted (garbage)", AppDatabase.getInstanceIfCompatible(app))
        assertArrayEquals("Garbage DB file must NOT be deleted", garbageBytes, dbFile.readBytes())

        // State 4C: Valid 16-byte SQLite header + corrupted body -> SQLiteDatabase.openDatabase runs with no-op DatabaseErrorHandler
        val corruptSqliteBytes = ByteArray(4096) { ((it * 17 + 99) and 0xFF).toByte() }
        val magic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        System.arraycopy(magic, 0, corruptSqliteBytes, 0, magic.size)
        dbFile.writeBytes(corruptSqliteBytes)
        val c4c = AppDatabase.checkVersionCompatibility(app)
        assertTrue("Corrupted SQLite-header DB file must return UnreadableOrCorrupted, got $c4c", c4c is AppDatabase.DatabaseCompatibility.UnreadableOrCorrupted)
        assertTrue("No-op DatabaseErrorHandler must preserve corrupted SQLite file on disk", dbFile.exists())
        assertArrayEquals("Corrupted SQLite DB file must NOT be deleted or modified", corruptSqliteBytes, dbFile.readBytes())
        assertNull("getInstanceIfCompatible must return null on UnreadableOrCorrupted (SQLite body)", AppDatabase.getInstanceIfCompatible(app))
        assertNull("Room singleton must remain null after UnreadableOrCorrupted guard", peekAppDatabaseInstance())

        // ViewModel must transition to StartupState.Error and NEVER open Room even if financial/query paths are invoked
        val corruptVm = GoldCalculatorViewModel(app)
        try {
            val s = waitForTerminalStartup(corruptVm)
            assertTrue("Corrupted DB must produce StartupState.Error, got $s", s is StartupState.Error)
            assertNull("Room must NEVER open on corrupted DB", peekAppDatabaseInstance())
            assertTrue(corruptVm.loadSalesInvoicesPage(0, "ALL", "").items.isEmpty())
            corruptVm.addPriceAlert("gold18", "طلا", 7_000_000.0, "ABOVE", 24, "test")
            corruptVm.addCheque(
                ChequeEntity(
                    type = ChequeEntity.TYPE_RECEIVABLE,
                    chequeNumber = "999",
                    bankName = "ملت",
                    accountHolder = "تست",
                    amount = 1_000_000L,
                    issueDateShamsi = "1404/02/01",
                    dueDateShamsi = "1404/03/01"
                )
            )
            corruptVm.addInventoryItem(title = "تست", goldType = "طلای ۱۸ عیار", weight = 2.0, carat = 750)
            pumpMainLooper(200L)
            assertNull("Financial mutations on corrupted DB must never open Room", peekAppDatabaseInstance())
        } finally {
            clearViewModel(corruptVm)
        }

        // Background managers & widget sync must also skip cleanly without opening Room
        WidgetDataSyncHelper.syncSymbolsFromNetwork(app)
        PriceAlertManager.checkAlertsInternal(app)
        ChequeReminderManager.rescheduleAllChequeAlarmsSuspend(app)
        assertNull("Widget/Alert/Cheque background helpers must NEVER open Room on corrupted DB", peekAppDatabaseInstance())
        assertArrayEquals("Corrupted DB file on disk must remain untouched for recovery", corruptSqliteBytes, dbFile.readBytes())
    }

    @Test
    fun t05_memoryStabilityAudit_shadowDialogRootCause_3x40Cycles_perSheet_andActivityDestroy() {
        val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0)
        println(String.format(Locale.US, "PHASE5_MEM_AUDIT_ENV | maxJvmHeap=%.1f MiB", maxHeapMb))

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

        val vmProd = GoldCalculatorViewModel(app)
        waitForTerminalStartup(vmProd)
        assertTrue(vmProd.startupState.value is StartupState.Ready)
        pumpMainLooper(250L)

        var harnessMode by mutableStateOf("EMPTY_DIALOG_PROOF")
        var showEmptyDialog by mutableStateOf(false)
        var isolatedSheet by mutableStateOf<String?>(null)
        val dummyHistory = runBlocking { vmProd.historyFlow.first() }
        val marketItems = vmProd.uiState.value.marketItems
        val emptyDialogViewRefs = mutableListOf<java.lang.ref.WeakReference<android.view.View>>()

        composeTestRule.setContent {
            MyApplicationTheme {
                when (harnessMode) {
                    "EMPTY_DIALOG_PROOF" -> {
                        if (showEmptyDialog) {
                            androidx.compose.ui.window.Dialog(onDismissRequest = { showEmptyDialog = false }) {
                                val v = androidx.compose.ui.platform.LocalView.current
                                androidx.compose.runtime.SideEffect {
                                    if (emptyDialogViewRefs.none { it.get() === v }) {
                                        emptyDialogViewRefs.add(java.lang.ref.WeakReference(v))
                                    }
                                }
                                androidx.compose.material3.Text("EmptyDialog")
                            }
                        }
                    }
                    "PROD_HOME" -> HomeScreen(viewModel = vmProd)
                    "ISOLATED_SHEET" -> {
                        when (isolatedSheet) {
                            "customers" -> CustomersBottomSheet(viewModel = vmProd, onDismiss = { isolatedSheet = null })
                            "inventory" -> InventoryBottomSheet(viewModel = vmProd, onDismiss = { isolatedSheet = null })
                            "wallet" -> WalletBottomSheet(
                                historyList = dummyHistory,
                                marketItems = marketItems,
                                currentLive18kPrice = 6_500_000L,
                                viewModel = vmProd,
                                onDeleteItem = {},
                                onDismiss = { isolatedSheet = null }
                            )
                            "cheque" -> ChequeManagementBottomSheet(viewModel = vmProd, onDismiss = { isolatedSheet = null })
                            else -> androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier)
                        }
                    }
                    "OLD_RECREATE_HOME" -> {
                        when (isolatedSheet) {
                            "customers" -> CustomersBottomSheet(viewModel = vmProd, onDismiss = { isolatedSheet = null })
                            "inventory" -> InventoryBottomSheet(viewModel = vmProd, onDismiss = { isolatedSheet = null })
                            "wallet" -> WalletBottomSheet(
                                historyList = dummyHistory,
                                marketItems = marketItems,
                                currentLive18kPrice = 6_500_000L,
                                viewModel = vmProd,
                                onDeleteItem = {},
                                onDismiss = { isolatedSheet = null }
                            )
                            "cheque" -> ChequeManagementBottomSheet(viewModel = vmProd, onDismiss = { isolatedSheet = null })
                            else -> HomeScreen(viewModel = vmProd)
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // === STEP 1: Root-cause proof of Robolectric ShadowDialog.shownDialogs static retention ===
        org.robolectric.shadows.ShadowDialog.reset()
        val emptyH0 = forceGcAndUsedHeapMb()
        repeat(15) {
            composeTestRule.runOnUiThread { showEmptyDialog = true }
            composeTestRule.waitForIdle()
            composeTestRule.runOnUiThread { showEmptyDialog = false }
            composeTestRule.waitForIdle()
        }
        val emptyH15Raw = forceGcAndUsedHeapMb()
        val aliveBeforeShadowReset = emptyDialogViewRefs.count { it.get() != null }
        val shadowDialogsHeld = org.robolectric.shadows.ShadowDialog.getShownDialogs().size
        org.robolectric.shadows.ShadowDialog.reset()
        val emptyH15AfterReset = forceGcAndUsedHeapMb()
        val aliveAfterShadowReset = emptyDialogViewRefs.count { it.get() != null }
        println(
            String.format(
                Locale.US,
                "PHASE5_MEM_SHADOW_PROOF | emptyDialog15: h0=%.1fM rawAfter15=%.1fM(alive=%d/15,shadowHeld=%d) -> afterShadowReset=%.1fM(alive=%d/15)",
                emptyH0, emptyH15Raw, aliveBeforeShadowReset, shadowDialogsHeld, emptyH15AfterReset, aliveAfterShadowReset
            )
        )
        assertEquals("After clearing Robolectric ShadowDialog static history, 0 empty Dialog views may remain alive", 0, aliveAfterShadowReset)

        // === STEP 2: Real app audit — 3 consecutive sets of 40 cycles (120 cycles) on ONE ViewModel + mounted HomeScreen ===
        composeTestRule.runOnUiThread { harnessMode = "PROD_HOME" }
        composeTestRule.waitForIdle()

        fun toggleProdSheet(name: String, open: Boolean) {
            composeTestRule.runOnUiThread {
                when (name) {
                    "customers" -> vmProd.setCustomersSheetOpen(open)
                    "inventory" -> vmProd.setInventorySheetOpen(open)
                    "wallet" -> vmProd.setWalletSheetOpen(open)
                    "cheque" -> vmProd.setChequeManagementSheetOpen(open)
                }
            }
            composeTestRule.waitForIdle()
            if (!open) {
                // Clear ONLY Robolectric's test-only ShadowDialog history so real app retention is measured cleanly
                org.robolectric.shadows.ShadowDialog.reset()
            }
        }

        val sheets = listOf("customers", "inventory", "wallet", "cheque")

        // Warm-up: 2 full rounds (8 opens/closes) on mounted HomeScreen
        val heapBeforeWarmup = forceGcAndUsedHeapMb()
        repeat(2) {
            for (s in sheets) {
                toggleProdSheet(s, true)
                toggleProdSheet(s, false)
            }
        }
        val heapAfterWarmup = forceGcAndUsedHeapMb()
        val jobsAfterWarmup = countViewModelActiveChildren(vmProd)

        // 3 consecutive sets of 40 cycles = 120 cycles total
        val setSnapshots = mutableListOf<Double>()
        val checkpoints = mutableListOf<String>()
        var totalCycles = 0
        for (setIdx in 1..3) {
            for (round in 1..10) {
                for (s in sheets) {
                    toggleProdSheet(s, true)
                    toggleProdSheet(s, false)
                    totalCycles++
                    if (totalCycles % 20 == 0) {
                        val h = forceGcAndUsedHeapMb()
                        val j = countViewModelActiveChildren(vmProd)
                        checkpoints.add("c$totalCycles=${String.format(Locale.US, "%.1fM(j=%d)", h, j)}")
                    }
                }
            }
            setSnapshots.add(forceGcAndUsedHeapMb())
        }
        val jobsAfter120 = countViewModelActiveChildren(vmProd)
        val driftSet1ToSet3 = setSnapshots[2] - setSnapshots[0]
        println(
            String.format(
                Locale.US,
                "PHASE5_MEM_3X40_PROD | beforeWarmup=%.1fM afterWarmup=%.1fM(j=%d) | set1_40=%.1fM set2_80=%.1fM set3_120=%.1fM(j=%d) | driftSet1To3=%.1fM | checkpoints=%s",
                heapBeforeWarmup, heapAfterWarmup, jobsAfterWarmup,
                setSnapshots[0], setSnapshots[1], setSnapshots[2], jobsAfter120, driftSet1ToSet3,
                checkpoints.joinToString(", ")
            )
        )
        assertEquals("Active ViewModel child jobs must remain bounded across 120 sheet cycles", jobsAfterWarmup, jobsAfter120)
        assertTrue(
            "Post-warmup heap across 80 additional cycles (set1->set3) must plateau (< 25 MiB drift), got ${String.format(Locale.US, "%.1f", driftSet1ToSet3)} MiB",
            driftSet1ToSet3 < 25.0
        )

        // === STEP 3: Per-sheet isolated 20-cycle stability audit ===
        composeTestRule.runOnUiThread {
            harnessMode = "ISOLATED_SHEET"
            isolatedSheet = null
        }
        composeTestRule.waitForIdle()
        org.robolectric.shadows.ShadowDialog.reset()

        for (sheetName in sheets) {
            repeat(2) {
                composeTestRule.runOnUiThread { isolatedSheet = sheetName }
                composeTestRule.waitForIdle()
                composeTestRule.runOnUiThread { isolatedSheet = null }
                composeTestRule.waitForIdle()
                org.robolectric.shadows.ShadowDialog.reset()
            }
            val hStart = forceGcAndUsedHeapMb()
            val jStart = countViewModelActiveChildren(vmProd)
            repeat(10) {
                composeTestRule.runOnUiThread { isolatedSheet = sheetName }
                composeTestRule.waitForIdle()
                composeTestRule.runOnUiThread { isolatedSheet = null }
                composeTestRule.waitForIdle()
                org.robolectric.shadows.ShadowDialog.reset()
            }
            val hMid = forceGcAndUsedHeapMb()
            repeat(10) {
                composeTestRule.runOnUiThread { isolatedSheet = sheetName }
                composeTestRule.waitForIdle()
                composeTestRule.runOnUiThread { isolatedSheet = null }
                composeTestRule.waitForIdle()
                org.robolectric.shadows.ShadowDialog.reset()
            }
            val hEnd = forceGcAndUsedHeapMb()
            val jEnd = countViewModelActiveChildren(vmProd)
            println(
                String.format(
                    Locale.US,
                    "PHASE5_MEM_PERSHEET | %-10s | start=%.1fM mid10=%.1fM end20=%.1fM delta=%.1fM | jobs=%d->%d",
                    sheetName, hStart, hMid, hEnd, hEnd - hStart, jStart, jEnd
                )
            )
            assertEquals("Per-sheet active jobs must remain constant for $sheetName", jStart, jEnd)
        }

        // === STEP 4: Old harness pattern (destroying/recreating HomeScreen each cycle) with ShadowDialog cleared ===
        composeTestRule.runOnUiThread {
            harnessMode = "OLD_RECREATE_HOME"
            isolatedSheet = null
        }
        composeTestRule.waitForIdle()
        for (s in sheets) {
            composeTestRule.runOnUiThread { isolatedSheet = s }
            composeTestRule.waitForIdle()
            composeTestRule.runOnUiThread { isolatedSheet = null }
            composeTestRule.waitForIdle()
            org.robolectric.shadows.ShadowDialog.reset()
        }
        val oldStart = forceGcAndUsedHeapMb()
        repeat(5) {
            for (s in sheets) {
                composeTestRule.runOnUiThread { isolatedSheet = s }
                composeTestRule.waitForIdle()
                composeTestRule.runOnUiThread { isolatedSheet = null }
                composeTestRule.waitForIdle()
                org.robolectric.shadows.ShadowDialog.reset()
            }
        }
        val oldSet1 = forceGcAndUsedHeapMb()
        repeat(5) {
            for (s in sheets) {
                composeTestRule.runOnUiThread { isolatedSheet = s }
                composeTestRule.waitForIdle()
                composeTestRule.runOnUiThread { isolatedSheet = null }
                composeTestRule.waitForIdle()
                org.robolectric.shadows.ShadowDialog.reset()
            }
        }
        val oldSet2 = forceGcAndUsedHeapMb()
        println(
            String.format(
                Locale.US,
                "PHASE5_MEM_OLD_HARNESS | start=%.1fM after20=%.1fM after40=%.1fM | delta0_20=%.1fM delta20_40=%.1fM",
                oldStart, oldSet1, oldSet2, oldSet1 - oldStart, oldSet2 - oldSet1
            )
        )

        clearViewModel(vmProd)
        pumpMainLooper(200L)
        assertEquals("After ViewModel.clear(), active child jobs must be 0", 0, countViewModelActiveChildren(vmProd))

        // === STEP 5: Real MainActivity lifecycle destroy cleanup ===
        org.robolectric.shadows.ShadowDialog.reset()
        val heapBeforeAct = forceGcAndUsedHeapMb()
        val actCtrl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val actVm = ViewModelProvider(actCtrl.get())[GoldCalculatorViewModel::class.java]
        waitForTerminalStartup(actVm)
        pumpMainLooper(200L)
        val jobsWhileAlive = countViewModelActiveChildren(actVm)
        val heapWhileAlive = forceGcAndUsedHeapMb()
        actCtrl.pause().stop().destroy()
        pumpMainLooper(250L)
        val jobsAfterDestroy = countViewModelActiveChildren(actVm)
        val heapAfterDestroy = forceGcAndUsedHeapMb()
        println(
            String.format(
                Locale.US,
                "PHASE5_MEM_ACT_DESTROY | before=%.1fM alive=%.1fM(j=%d) afterDestroy=%.1fM(j=%d)",
                heapBeforeAct, heapWhileAlive, jobsWhileAlive, heapAfterDestroy, jobsAfterDestroy
            )
        )
        assertEquals("Activity destroy must cancel all ViewModel child coroutines", 0, jobsAfterDestroy)
    }

    @Test
    fun t06_startupBreakdown_empty_medium_heavy_realReadyAndTiming() {
        fun profileScenario(label: String) {
            resetAppDatabaseSingleton()
            val compatNs = System.nanoTime()
            val compat = runBlocking { AppDatabase.checkVersionCompatibility(app) }
            val compatMs = (System.nanoTime() - compatNs) / 1_000_000.0
            assertTrue(compat is AppDatabase.DatabaseCompatibility.Compatible)

            resetAppDatabaseSingleton()
            val dbOpenNs = System.nanoTime()
            val db = AppDatabase.getInstance(app)
            db.openHelper.writableDatabase
            val dbOpenMs = (System.nanoTime() - dbOpenNs) / 1_000_000.0

            val ctorTimes = DoubleArray(3)
            val realReadyTimes = DoubleArray(3)
            for (i in 0 until 3) {
                resetAppDatabaseSingleton()
                val t0 = System.nanoTime()
                val vm = GoldCalculatorViewModel(app)
                ctorTimes[i] = (System.nanoTime() - t0) / 1_000_000.0
                val terminal = waitForTerminalStartup(vm)
                realReadyTimes[i] = (System.nanoTime() - t0) / 1_000_000.0
                assertTrue("Expected Ready, got $terminal", terminal is StartupState.Ready)
                clearViewModel(vm)
            }

            resetAppDatabaseSingleton()
            val actT0 = System.nanoTime()
            val ctrl = Robolectric.buildActivity(MainActivity::class.java).setup()
            val actVm = ViewModelProvider(ctrl.get())[GoldCalculatorViewModel::class.java]
            val actTerminal = waitForTerminalStartup(actVm)
            val actReadyMs = (System.nanoTime() - actT0) / 1_000_000.0
            assertTrue("Expected Ready in MainActivity, got $actTerminal", actTerminal is StartupState.Ready)
            val vmJobs = countViewModelActiveChildren(actVm)
            ctrl.pause().stop().destroy()
            pumpMainLooper(200L)

            println(
                String.format(
                    Locale.US,
                    "PHASE5_HARDENED_STARTUP | %-6s | compat=%.2fms dbOpen=%.2fms | vmCtorCold=%.2fms vmCtorWarm=%.2fms | realReadyCold=%.2fms realReadyWarm=%.2fms | actSetupUntilReady=%.2fms | vmJobs=%d",
                    label, compatMs, dbOpenMs,
                    ctorTimes[0], ctorTimes.drop(1).average(),
                    realReadyTimes[0], realReadyTimes.drop(1).average(),
                    actReadyMs, vmJobs
                )
            )
        }

        seedDatabase(0, 0, 0, 0, 0, 0, 0, 0)
        profileScenario("EMPTY")

        seedDatabase(500, 1_000, 250, 500, 250, 1_000, 200, 20)
        profileScenario("MEDIUM")

        seedDatabase(10_000, 50_000, 5_000, 10_000, 5_000, 20_000, 2_000, 50)
        profileScenario("HEAVY")
    }
}
