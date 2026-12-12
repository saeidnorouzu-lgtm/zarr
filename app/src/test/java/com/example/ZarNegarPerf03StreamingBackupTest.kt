package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.backup.ZipBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.RefundPaymentSource
import com.example.data.model.RefundReceipt
import com.example.data.preferences.LabelPrintConfig
import com.example.data.preferences.LabelPrintPreferences
import com.example.data.preferences.LabelType
import com.example.data.preferences.LabelVerticalAlignment
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.data.preferences.SellerProfilePreferences
import com.example.data.util.ProductImageStorage
import com.example.ui.components.PersianFormatters
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.ceil

/**
 * مجموعه تست‌های جامع مرحله دوم بهینه‌سازی عملکرد (PERF-03):
 * - هم‌ارزی کامل داده‌ها (Legacy DOM در برابر Streaming Export/Inspect/Restore روی هر ۷ جدول + تنظیمات + تصاویر)
 * - تست‌های فشار واقعی در ۵ مقیاس (۵۰۰، ۵٬۰۰۰، ۱۰٬۰۰۰، ۲۵٬۰۰۰ و ۵۰٬۰۰۰ فاکتور + ۲۰٬۰۰۰ قسط) با هیپ پیش‌فرض JVM
 * - تست Merge واقعی (داده هم‌پوشان و داده جدید با نگاشت شناسه‌ها)
 * - تست فشار تصاویر بزرگ 1024x768 (مستقل و ترکیبی با داده‌های مالی)
 * - پوشش کامل هر ۱۱ سناریوی بحرانی شکست، لغو، کمبود فضا، خرابی JSON، بازیابی پس از کرش و جلوگیری از Export غیرقابل بازیابی
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPerf03StreamingBackupTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var vm: GoldCalculatorViewModel

    @Before
    fun setUp(): Unit = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        resetAllOverrides()
        clearAppStorage()
        db = AppDatabase.getInstance(app)
        clearDbTables()
        vm = GoldCalculatorViewModel(app)
    }

    @After
    fun tearDown(): Unit = runBlocking {
        resetAllOverrides()
        if (::vm.isInitialized) {
            vm.onBeforeRestoreDbCommitForTest = null
            vm.onAfterRestoreCommitForTest = null
            vm.onAfterImageTransferIndexForTest = null
            vm.onDuringPostCommitForTest = null
            vm.onJustBeforeRoomTransactionCommitForTest = null
            vm.onRightAfterRoomTransactionCommitForTest = null
        }
        if (::db.isInitialized) {
            runCatching { clearDbTables() }
        }
        clearAppStorage()
    }

    private fun resetAllOverrides() {
        ZipBackupManager.availableStorageOverrideForTest = null
        ZipBackupManager.maxJsonEntryBytesOverrideForTest = null
        ZipBackupManager.maxTotalRecordsOverrideForTest = null
        ProductImageStorage.atomicMoveOverrideForTest = null
    }

    private suspend fun clearDbTables() {
        withContext(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private fun clearAppStorage() {
        runCatching { ProductImageStorage.getImagesDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getThumbsDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getStagingRootDir(app).deleteRecursively() }
        runCatching { File(app.cacheDir, "backups").deleteRecursively() }
    }

    private fun awaitRestoreResult(
        ref: AtomicReference<Pair<Boolean, String>?>,
        timeoutMs: Long = 180_000L
    ): Pair<Boolean, String> {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (ref.get() == null && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            Thread.sleep(15)
        }
        mainShadow.idle()
        return ref.get() ?: throw AssertionError("Timed out waiting for restore callback after ${timeoutMs}ms")
    }

    private fun runInspectedRestoreBlocking(
        inspected: ZipBackupManager.InspectedBackup,
        replaceExisting: Boolean,
        timeoutMs: Long = 180_000L
    ): Pair<Boolean, String> {
        val resultRef = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreInspectedBackup(
            inspected = inspected,
            replaceExisting = replaceExisting,
            onComplete = { ok, msg -> resultRef.set(ok to msg) }
        )
        return awaitRestoreResult(resultRef, timeoutMs)
    }

    private inner class HeapSampler(private val intervalMs: Long = 5L) {
        private val running = AtomicBoolean(true)
        private val peakBytes = AtomicLong(currentUsedHeapBytes())
        private val thread = Thread {
            val rt = Runtime.getRuntime()
            while (running.get()) {
                val used = rt.totalMemory() - rt.freeMemory()
                var prev = peakBytes.get()
                while (used > prev && !peakBytes.compareAndSet(prev, used)) {
                    prev = peakBytes.get()
                }
                try {
                    Thread.sleep(intervalMs)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }.apply {
            isDaemon = true
            name = "perf03-heap-sampler"
            start()
        }

        fun stopAndGetPeakMb(): Double {
            running.set(false)
            thread.interrupt()
            runCatching { thread.join(500) }
            val lastUsed = currentUsedHeapBytes()
            val peak = maxOf(peakBytes.get(), lastUsed)
            return peak / (1024.0 * 1024.0)
        }
    }

    private fun currentUsedHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
    }

    private fun measureRetainedHeapMb(): Double {
        repeat(2) {
            System.gc()
            System.runFinalization()
            Thread.sleep(50)
        }
        return currentUsedHeapBytes() / (1024.0 * 1024.0)
    }

    private fun maxJvmHeapMb(): Double = Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0)

    private fun percentile(values: List<Double>, p: Double): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val idx = (ceil((p / 100.0) * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.1f", v)
    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun createRealisticGoldWebp(seed: Int, width: Int = 1024, height: Int = 768): ByteArray {
        val pixels = IntArray(width * height)
        var state = (seed * 1_664_525 + 1_013_904_223)
        for (y in 0 until height) {
            val rowBase = y * width
            val gradR = 165 + ((y * 70) / height)
            val gradG = 125 + ((y * 55) / height)
            val gradB = 35 + ((y * 30) / height)
            for (x in 0 until width) {
                state = state * 1_664_525 + 1_013_904_223
                val noise = ((state ushr 24) and 0x1F) - 16
                val r = (gradR + noise + ((x * 23) / width)).coerceIn(0, 255)
                val g = (gradG + noise + (((x xor y) * 17) and 0x1F)).coerceIn(0, 255)
                val b = (gradB + (noise / 2)).coerceIn(0, 255)
                pixels[rowBase + x] = Color.rgb(r, g, b)
            }
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        val baos = ByteArrayOutputStream()
        val ok = bmp.compress(ProductImageStorage.webpLossyFormat(), 82, baos)
        bmp.recycle()
        assertTrue("WebP compression must succeed", ok)
        return baos.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private data class ScaleSpec(
        val label: String,
        val inventoryCount: Int,
        val invoicesCount: Int,
        val customersCount: Int,
        val creditsCount: Int,
        val chequesCount: Int,
        val installmentInvoicesCount: Int,
        val installmentsPerInvoice: Int,
        val iterations: Int
    )

    private suspend fun populateRealisticScaleDataset(
        spec: ScaleSpec,
        imageRefs: List<String> = emptyList()
    ) = withContext(Dispatchers.IO) {
        val baseTs = 1_735_689_600_000L
        db.withTransaction {
            db.clearAllTables()

            // 1. Customers (batched 500)
            val customerIds = LongArray(spec.customersCount)
            var cIdx = 0
            while (cIdx < spec.customersCount) {
                val end = minOf(cIdx + 500, spec.customersCount)
                val batch = ArrayList<CustomerEntity>(end - cIdx)
                for (i in cIdx until end) {
                    val num = i + 1
                    batch.add(
                        CustomerEntity(
                            name = "مشتری نمونه $num",
                            phone = "0912${(1000000 + num).toString().takeLast(7)}",
                            createdAt = baseTs + num * 1000L,
                            totalPurchasesCount = (num % 7) + 1,
                            totalPurchasesAmount = ((num % 50) + 1) * 15_000_000L,
                            bankAccountsJson = """[{"id":"ba_$num","bankName":"ملت","accountOwner":"مشتری $num","accountNumber":"123456$num","cardNumber":"61043378${(10000000 + num).toString().takeLast(8)}","shabaNumber":"IR06012000000000${(1000000000 + num).toString().takeLast(10)}","isDefault":true,"entryType":"CARD"}]"""
                        )
                    )
                }
                val inserted = db.customerDao().insertCustomers(batch)
                for (k in inserted.indices) {
                    customerIds[cIdx + k] = inserted[k]
                }
                cIdx = end
            }

            // 2. Inventory (batched 500)
            var invIdx = 0
            while (invIdx < spec.inventoryCount) {
                val end = minOf(invIdx + 500, spec.inventoryCount)
                val batch = ArrayList<GoldItemEntity>(end - invIdx)
                for (i in invIdx until end) {
                    val num = i + 1
                    val imgRef = if (imageRefs.isNotEmpty()) imageRefs[i % imageRefs.size] else ""
                    batch.add(
                        GoldItemEntity(
                            barcode = "ZN-INV-${num.toString().padStart(6, '0')}",
                            title = "النگو طلا ۱۸ عیار مدل $num",
                            goldType = "GOLD_18K",
                            weight = 4.25 + (num % 20) * 0.15,
                            carat = 750,
                            stoneWeight = 0.05,
                            netWeight = 4.20 + (num % 20) * 0.15,
                            wagePercent = 8.5,
                            wageAmount = 0L,
                            purchasePricePerGram = 4_500_000L,
                            status = if (num % 4 == 0) GoldItemEntity.STATUS_SOLD else GoldItemEntity.STATUS_AVAILABLE,
                            createdAt = baseTs + num * 500L,
                            soldTimestamp = if (num % 4 == 0) baseTs + num * 700L else 0L,
                            soldInvoiceNumber = if (num % 4 == 0) "INV-${(num % spec.invoicesCount) + 1}" else "",
                            notes = "ویترین ${(num % 5) + 1}",
                            imageUri = imgRef,
                            profitPercent = 7.0,
                            quantity = if (num % 4 == 0) 0 else 1,
                            accessories = "جعبه مخمل",
                            location = "قفسه ${(num % 8) + 1}",
                            isActive = true
                        )
                    )
                }
                db.inventoryDao().insertItems(batch)
                invIdx = end
            }

            // 3. Sales Invoices (batched 500) with realistic itemsJson + installmentsJson
            var sIdx = 0
            while (sIdx < spec.invoicesCount) {
                val end = minOf(sIdx + 500, spec.invoicesCount)
                val batch = ArrayList<SalesInvoiceEntity>(end - sIdx)
                for (i in sIdx until end) {
                    val num = i + 1
                    val custId = customerIds[i % customerIds.size]
                    val isInstallment = i < spec.installmentInvoicesCount
                    val finalPrice = 40_000_000L + (num % 25) * 2_000_000L
                    val paidAmount = if (isInstallment) finalPrice / 2L else finalPrice
                    val remainingAmount = finalPrice - paidAmount
                    val itemImg = if (imageRefs.isNotEmpty() && i % 2 == 0) imageRefs[i % imageRefs.size] else ""

                    val itemsJson = """[{"id":"it_$num","rowIndex":0,"title":"دستبند طلا $num","barcode":"ZN-INV-${((num % spec.inventoryCount) + 1).toString().padStart(6, '0')}","goldType":"GOLD_18K","carat":750,"grossWeight":5.5,"stoneDeduction":0.0,"netWeight":5.5,"pricePerGram":4500000,"mesghalPrice":19500000,"wagePercent":8.0,"wageAmount":1980000,"profitPercent":7.0,"profitAmount":1871100,"taxPercent":9.0,"taxAmount":346599,"accessoriesPrice":0,"discountAmount":0,"finalPrice":$finalPrice,"count":1,"imageUri":"$itemImg","description":"","assayNumber":"","serialBarcodes":[],"coinTypeKey":""}]"""

                    val installmentsJson = if (isInstallment) {
                        val perInst = remainingAmount / spec.installmentsPerInvoice
                        val rem = remainingAmount - perInst * (spec.installmentsPerInvoice - 1)
                        buildString {
                            append('[')
                            for (p in 1..spec.installmentsPerInvoice) {
                                if (p > 1) append(',')
                                val amt = if (p == spec.installmentsPerInvoice) rem else perInst
                                append("""{"id":"inst_${num}_$p","installmentNumber":$p,"amount":$amt,"dueDateShamsi":"1404/0${(p % 9) + 1}/15","dueTimestamp":${baseTs + p * 86_400_000L * 30},"isPaid":false,"paidDateShamsi":"","paidTimestamp":0,"paymentMethod":"POS","notes":""}""")
                            }
                            append(']')
                        }
                    } else ""

                    batch.add(
                        SalesInvoiceEntity(
                            invoiceNumber = "INV-$num",
                            dateShamsi = "1404/01/${((num % 28) + 1).toString().padStart(2, '0')}",
                            timestamp = baseTs + num * 1000L,
                            customerId = custId,
                            customerName = "مشتری نمونه ${(i % customerIds.size) + 1}",
                            customerPhone = "0912${(1000000 + (i % customerIds.size) + 1).toString().takeLast(7)}",
                            itemTitle = "دستبند طلا $num",
                            goldType = "GOLD_18K",
                            carat = 750,
                            grossWeight = 5.5,
                            stoneDeductionWeight = 0.0,
                            netGoldWeight = 5.5,
                            pricePerGram = 4_500_000L,
                            mesghalPrice = 19_500_000L,
                            wagePercent = 8.0,
                            wageAmount = 1_980_000L,
                            profitPercent = 7.0,
                            profitAmount = 1_871_100L,
                            taxPercent = 9.0,
                            taxAmount = 346_599L,
                            accessoriesPrice = 0L,
                            discountAmount = 0L,
                            finalPrice = finalPrice,
                            notes = "فاکتور تست $num",
                            paymentMethod = if (isInstallment) "INSTALLMENT" else "POS",
                            installmentPrepaymentMethod = if (isInstallment) "CARD" else "",
                            paidAmount = paidAmount,
                            remainingAmount = remainingAmount,
                            isSettled = !isInstallment,
                            dueDateShamsi = if (isInstallment) "1404/05/15" else "",
                            dueTimestamp = if (isInstallment) baseTs + 86_400_000L * 120 else 0L,
                            hasDueReminder = false,
                            bankAccountInfo = "ملت",
                            itemsJson = itemsJson,
                            installmentsJson = installmentsJson,
                            invoiceType = "SELL"
                        )
                    )
                }
                db.salesInvoiceDao().insertInvoices(batch)
                sIdx = end
            }

            // 4. Customer Credits (batched 500)
            var crIdx = 0
            while (crIdx < spec.creditsCount) {
                val end = minOf(crIdx + 500, spec.creditsCount)
                val batch = ArrayList<CustomerCreditEntity>(end - crIdx)
                for (i in crIdx until end) {
                    val num = i + 1
                    val custId = customerIds[i % customerIds.size]
                    val crImg = if (imageRefs.isNotEmpty() && i % 4 == 0) imageRefs[i % imageRefs.size] else ""
                    val retJson = if (crImg.isNotBlank()) {
                        """[{"id":"ret_$num","rowIndex":0,"title":"مرجوعی $num","barcode":"","goldType":"GOLD_18K","carat":750,"grossWeight":1.2,"stoneDeduction":0.0,"netWeight":1.2,"pricePerGram":4500000,"mesghalPrice":19500000,"wagePercent":0.0,"wageAmount":0,"profitPercent":0.0,"profitAmount":0,"taxPercent":0.0,"taxAmount":0,"accessoriesPrice":0,"discountAmount":0,"finalPrice":5400000,"count":1,"imageUri":"$crImg","description":"","assayNumber":"","serialBarcodes":[],"coinTypeKey":""}]"""
                    } else ""
                    batch.add(
                        CustomerCreditEntity(
                            customerId = custId,
                            customerName = "مشتری نمونه ${(i % customerIds.size) + 1}",
                            customerPhone = "0912${(1000000 + (i % customerIds.size) + 1).toString().takeLast(7)}",
                            sourceInvoiceId = 0L,
                            sourceInvoiceNumber = "INV-${(num % spec.invoicesCount) + 1}",
                            sourceDateShamsi = "1404/01/10",
                            sourceTimestamp = baseTs + num * 1000L,
                            returnedItemsJson = retJson,
                            originalAmount = 5_400_000L,
                            usedAmount = 0L,
                            originalNetWeight = 1.2,
                            originalPricePerGram = 4_500_000L,
                            notes = "اعتبار خرید $num",
                            status = CustomerCreditEntity.STATUS_ACTIVE,
                            creditKind = if (num % 2 == 0) CustomerCreditEntity.KIND_GOLD_WEIGHT else CustomerCreditEntity.KIND_FIXED_TOMAN,
                            originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
                            createdAt = baseTs + num * 1000L
                        )
                    )
                }
                db.customerCreditDao().insertCredits(batch)
                crIdx = end
            }

            // 5. Cheques (batched 500)
            val chequeDueTs = PersianFormatters.jalaliToGregorian(1404, 3, 15).time
            var chIdx = 0
            while (chIdx < spec.chequesCount) {
                val end = minOf(chIdx + 500, spec.chequesCount)
                val batch = ArrayList<ChequeEntity>(end - chIdx)
                for (i in chIdx until end) {
                    val num = i + 1
                    batch.add(
                        ChequeEntity(
                            type = if (num % 2 == 0) ChequeEntity.TYPE_RECEIVABLE else ChequeEntity.TYPE_PAYABLE,
                            chequeNumber = "CHQ-${num.toString().padStart(7, '0')}",
                            bankName = "بانک ملت",
                            accountHolder = "صاحب حساب $num",
                            amount = 10_000_000L + (num % 10) * 1_000_000L,
                            issueDateShamsi = "1404/01/05",
                            dueDateShamsi = "1404/03/15",
                            dueTimestamp = chequeDueTs,
                            status = ChequeEntity.STATUS_IN_PROGRESS,
                            hasAlarm = false,
                            alarmDaysBefore = 1,
                            description = "چک شماره $num",
                            registeredDateShamsi = "1404/01/05",
                            createdAt = baseTs + num * 500L
                        )
                    )
                }
                db.chequeDao().insertCheques(batch)
                chIdx = end
            }
        }
    }

    private fun countLeftoverStagingDirs(): Int {
        val root = ProductImageStorage.getStagingRootDir(app)
        if (!root.exists()) return 0
        return root.listFiles()?.count { it.isDirectory || it.name.endsWith(".tmp") } ?: 0
    }

    private fun countLeftoverBackupTmpFiles(): Int {
        val dir = File(app.cacheDir, "backups")
        if (!dir.exists()) return 0
        return dir.listFiles()?.count { it.name.endsWith(".tmp") } ?: 0
    }

    // =========================================================================
    // 1. تست هم‌ارزی کامل داده‌ها: Legacy DOM در برابر Streaming Export/Inspect/Restore
    // =========================================================================

    @Test
    fun t01_dataEquivalence_legacyDomVsStreaming_fullSnapshotAndSettings() = runBlocking {
        val imgBytesA = createRealisticGoldWebp(seed = 101, width = 128, height = 96)
        val imgBytesB = createRealisticGoldWebp(seed = 202, width = 128, height = 96)
        val imgRefA = ProductImageStorage.saveWebpBytesContentAddressed(app, imgBytesA)
        val imgRefB = ProductImageStorage.saveWebpBytesContentAddressed(app, imgBytesB)
        val expectedShaA = sha256Hex(imgBytesA)
        val expectedShaB = sha256Hex(imgBytesB)

        // تنظیمات فروشگاه و چاپ لیبل
        SellerProfilePreferences.saveProfile(app, "گالری طلای زرنگر", "02188776655", "تهران، بازار بزرگ", isEnabled = true)
        SellerProfilePreferences.saveBankAccounts(
            app,
            listOf(
                SellerBankAccount(
                    id = "bank_1",
                    bankName = "بانک سامان",
                    accountOwner = "گالری زرنگر",
                    accountNumber = "800-112233",
                    cardNumber = "6219861912345678",
                    shabaNumber = "IR120560080011223344556677",
                    isDefault = true,
                    entryType = SellerBankAccount.TYPE_CARD
                )
            )
        )
        SellerProfilePreferences.savePosDevices(
            app,
            listOf(SellerPosDevice(id = "pos_1", name = "کارتخوان ویترین", terminalNumber = "99887766", isDefault = true))
        )
        SellerProfilePreferences.saveDiscountPresets(app, listOf(1.5, 3.0, 5.0))
        val expectedLabelConfig = LabelPrintConfig(
            labelType = LabelType.DUAL_RECT,
            defaultCopies = 2,
            defaultRotation = 90f,
            showStoreName = true,
            customStoreName = "زرنگر ممتاز",
            showWage = false,
            showBrandWatermark = false,
            verticalAlignment = LabelVerticalAlignment.BOTTOM,
            verticalOffsetMm = 1.5f,
            showOuterBorders = false,
            horizontalOffsetMm = -2.0f,
            butterflyMiddleGapMm = 42
        )
        LabelPrintPreferences.saveConfig(app, expectedLabelConfig)

        val now = 1_736_000_000_000L
        lateinit var origCust1: CustomerEntity
        lateinit var origCust2: CustomerEntity
        lateinit var origParentItem: GoldItemEntity
        lateinit var origChildItem: GoldItemEntity
        lateinit var origInvVoided: SalesInvoiceEntity
        lateinit var origInvReplacement: SalesInvoiceEntity
        lateinit var origInvInstallment: SalesInvoiceEntity
        lateinit var origCreditActive: CustomerCreditEntity
        lateinit var origCreditConsumed: CustomerCreditEntity
        lateinit var origMeltBatch: MeltBatchEntity
        lateinit var origCheque1: ChequeEntity
        lateinit var origAlert1: PriceAlertEntity
        lateinit var origAlert2: PriceAlertEntity

        withContext(Dispatchers.IO) {
            db.withTransaction {
                val c1Id = db.customerDao().insertCustomer(
                    CustomerEntity(
                        name = "سارا احمدی",
                        phone = "09121112233",
                        createdAt = now,
                        totalPurchasesCount = 3,
                        totalPurchasesAmount = 120_000_000L,
                        bankAccountsJson = """[{"id":"cba1","bankName":"ملی","accountOwner":"سارا احمدی","accountNumber":"111222","cardNumber":"6037991122334455","shabaNumber":"IR00112233","isDefault":true,"entryType":"CARD"}]"""
                    )
                )
                val c2Id = db.customerDao().insertCustomer(
                    CustomerEntity(
                        name = "محمد رضایی",
                        phone = "09124445566",
                        createdAt = now + 1000L,
                        totalPurchasesCount = 1,
                        totalPurchasesAmount = 50_000_000L,
                        bankAccountsJson = ""
                    )
                )
                origCust1 = db.customerDao().getAllCustomersList().first { it.id == c1Id }
                origCust2 = db.customerDao().getAllCustomersList().first { it.id == c2Id }

                val pId = db.inventoryDao().insertItem(
                    GoldItemEntity(
                        parentId = 0L,
                        barcode = "ABSH-100",
                        title = "شمش آبشده مادر",
                        goldType = "GOLD_MELTED",
                        weight = 50.0,
                        carat = 750,
                        stoneWeight = 0.0,
                        netWeight = 50.0,
                        wagePercent = 0.0,
                        wageAmount = 0L,
                        purchasePricePerGram = 4_600_000L,
                        status = GoldItemEntity.STATUS_AVAILABLE,
                        createdAt = now,
                        notes = "کد ری‌گیری ۱۲۳۴",
                        imageUri = imgRefA,
                        profitPercent = 1.5,
                        quantity = 1,
                        assayNumber = "1234",
                        isActive = true,
                        serialBarcodes = "SER-01,SER-02",
                        soldSerialBarcodes = "SER-00"
                    )
                )
                val childId = db.inventoryDao().insertItem(
                    GoldItemEntity(
                        parentId = pId,
                        barcode = "ABSH-100-1",
                        title = "پارت اول آبشده",
                        goldType = "GOLD_MELTED",
                        weight = 20.0,
                        carat = 750,
                        stoneWeight = 0.0,
                        netWeight = 20.0,
                        wagePercent = 0.0,
                        wageAmount = 0L,
                        purchasePricePerGram = 4_600_000L,
                        status = GoldItemEntity.STATUS_AVAILABLE,
                        createdAt = now + 500L,
                        imageUri = imgRefA, // shared image ref!
                        quantity = 1,
                        assayNumber = "1234",
                        isActive = true
                    )
                )
                origParentItem = db.inventoryDao().getItemById(pId)!!
                origChildItem = db.inventoryDao().getItemById(childId)!!

                val goldItemA = InvoiceGoldItem(
                    id = "item_a",
                    rowIndex = 0,
                    title = "گردنبند کارتیر",
                    barcode = "ZN-CART-1",
                    goldType = GoldType.GOLD_18K,
                    carat = 750,
                    grossWeight = 10.5,
                    stoneDeduction = 0.5,
                    netWeight = 10.0,
                    pricePerGram = 4_600_000L,
                    mesghalPrice = 19_930_000L,
                    wagePercent = 10.0,
                    wageAmount = 4_600_000L,
                    profitPercent = 7.0,
                    profitAmount = 3_542_000L,
                    taxPercent = 9.0,
                    taxAmount = 732_780L,
                    finalPrice = 54_874_780L,
                    count = 1,
                    imageUri = imgRefB
                )
                val itemsJsonA = InvoiceGoldItem.listToJson(listOf(goldItemA))
                val refundReceipt = RefundReceipt(
                    id = "rf_id_1",
                    invoiceNumber = "INV-ORIG-1",
                    refundReceiptNumber = "RF-1001",
                    customerName = origCust1.name,
                    customerPhone = origCust1.phone,
                    refundAmount = 54_874_780L,
                    refundMethod = "STORE_ACCOUNT",
                    dateShamsi = "1404/02/01",
                    timestamp = now + 2000L,
                    returnedItems = listOf(goldItemA),
                    paymentSources = listOf(
                        RefundPaymentSource(
                            id = "rps_1",
                            sourceType = "STORE_ACCOUNT",
                            storeBankTitle = "سامان",
                            destinationType = "CARD",
                            amount = 54_874_780L,
                            trackingCode = "TRK-5544"
                        )
                    )
                )

                val invVoidedId = db.salesInvoiceDao().insertInvoice(
                    SalesInvoiceEntity(
                        invoiceNumber = "INV-ORIG-1",
                        dateShamsi = "1404/01/20",
                        timestamp = now,
                        customerId = c1Id,
                        customerName = origCust1.name,
                        customerPhone = origCust1.phone,
                        itemTitle = "گردنبند کارتیر",
                        goldType = "GOLD_18K",
                        carat = 750,
                        grossWeight = 10.5,
                        stoneDeductionWeight = 0.5,
                        netGoldWeight = 10.0,
                        pricePerGram = 4_600_000L,
                        mesghalPrice = 19_930_000L,
                        wagePercent = 10.0,
                        wageAmount = 4_600_000L,
                        profitPercent = 7.0,
                        profitAmount = 3_542_000L,
                        taxPercent = 9.0,
                        taxAmount = 732_780L,
                        finalPrice = 54_874_780L,
                        paymentMethod = "POS",
                        paidAmount = 54_874_780L,
                        remainingAmount = 0L,
                        isSettled = true,
                        itemsJson = itemsJsonA,
                        invoiceType = "SELL",
                        isVoided = true,
                        voidReason = "تعویض کالا",
                        voidTimestamp = now + 2000L,
                        returnedItemsJson = itemsJsonA,
                        refundReceiptJson = refundReceipt.toJson().toString(),
                        replacedByInvoiceNumber = "INV-REPL-2"
                    )
                )

                val creditConsumedId = db.customerCreditDao().insertCredit(
                    CustomerCreditEntity(
                        customerId = c1Id,
                        customerName = origCust1.name,
                        customerPhone = origCust1.phone,
                        sourceInvoiceId = invVoidedId,
                        sourceInvoiceNumber = "INV-ORIG-1",
                        sourceDateShamsi = "1404/01/20",
                        sourceTimestamp = now,
                        returnedItemsJson = itemsJsonA,
                        originalAmount = 20_000_000L,
                        usedAmount = 20_000_000L,
                        originalNetWeight = 4.0,
                        originalPricePerGram = 5_000_000L,
                        status = CustomerCreditEntity.STATUS_CONSUMED,
                        consumedInvoiceId = 0L,
                        consumedInvoiceNumber = "INV-REPL-2",
                        consumedTimestamp = now + 3000L,
                        consumedDateShamsi = "1404/02/01",
                        todayGoldPrice18kUsed = 5_000_000L,
                        revaluedCreditAmount = 20_000_000L,
                        newInvoiceFinalPrice = 60_000_000L,
                        settlementDirection = "CUSTOMER_PAYS",
                        netDifferenceAmount = 40_000_000L,
                        creditKind = CustomerCreditEntity.KIND_GOLD_WEIGHT,
                        originType = CustomerCreditEntity.ORIGIN_VOID_RETURN,
                        createdAt = now + 1000L
                    )
                )

                val appliedDetails = JSONObject().apply {
                    put("creditId", creditConsumedId)
                    put("sourceInvoiceId", invVoidedId)
                    put("sourceInvoiceNumber", "INV-ORIG-1")
                    put("goldCreditsApplied", JSONArray().apply {
                        put(JSONObject().apply {
                            put("creditId", creditConsumedId)
                            put("amountUsed", 20_000_000L)
                        })
                    })
                }.toString()

                val invReplId = db.salesInvoiceDao().insertInvoice(
                    SalesInvoiceEntity(
                        invoiceNumber = "INV-REPL-2",
                        dateShamsi = "1404/02/01",
                        timestamp = now + 3000L,
                        customerId = c1Id,
                        customerName = origCust1.name,
                        customerPhone = origCust1.phone,
                        itemTitle = "سرویس کامل طلا",
                        goldType = "GOLD_18K",
                        carat = 750,
                        grossWeight = 12.0,
                        netGoldWeight = 12.0,
                        pricePerGram = 5_000_000L,
                        finalPrice = 60_000_000L,
                        paymentMethod = "POS",
                        paidAmount = 60_000_000L,
                        remainingAmount = 0L,
                        isSettled = true,
                        itemsJson = itemsJsonA,
                        invoiceType = "SELL",
                        appliedCreditId = creditConsumedId,
                        appliedCreditAmount = 20_000_000L,
                        appliedCreditDetailsJson = appliedDetails,
                        replacesInvoiceNumber = "INV-ORIG-1"
                    )
                )

                // به‌روزرسانی consumedInvoiceId روی اعتبار مصرف‌شده
                val consumedCreditObj = db.customerCreditDao().getAllCreditsList().first { it.id == creditConsumedId }
                db.customerCreditDao().updateCredit(consumedCreditObj.copy(consumedInvoiceId = invReplId))

                val creditActiveId = db.customerCreditDao().insertCredit(
                    CustomerCreditEntity(
                        customerId = c2Id,
                        customerName = origCust2.name,
                        customerPhone = origCust2.phone,
                        sourceInvoiceId = 0L,
                        sourceInvoiceNumber = "",
                        originalAmount = 15_000_000L,
                        usedAmount = 3_000_000L,
                        originalNetWeight = 0.0,
                        originalPricePerGram = 0L,
                        notes = "بیعانه نقدی",
                        status = CustomerCreditEntity.STATUS_ACTIVE,
                        creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
                        originType = CustomerCreditEntity.ORIGIN_MANUAL_DEPOSIT,
                        manualPaymentMethod = "CARD",
                        createdAt = now + 4000L
                    )
                )

                val instList = listOf(
                    InvoiceInstallment(id = "q1", installmentNumber = 1, amount = 10_000_000L, dueDateShamsi = "1404/03/01", dueTimestamp = now + 10_000L, isPaid = true, paidDateShamsi = "1404/02/28", paidTimestamp = now + 9_000L),
                    InvoiceInstallment(id = "q2", installmentNumber = 2, amount = 10_000_000L, dueDateShamsi = "1404/04/01", dueTimestamp = now + 20_000L, isPaid = false),
                    InvoiceInstallment(id = "q3", installmentNumber = 3, amount = 15_000_000L, dueDateShamsi = "1404/05/01", dueTimestamp = now + 30_000L, isPaid = false)
                )
                val invInstId = db.salesInvoiceDao().insertInvoice(
                    SalesInvoiceEntity(
                        invoiceNumber = "INV-INST-3",
                        dateShamsi = "1404/02/10",
                        timestamp = now + 5000L,
                        customerId = c2Id,
                        customerName = origCust2.name,
                        customerPhone = origCust2.phone,
                        itemTitle = "النگو اقساطی",
                        goldType = "GOLD_18K",
                        carat = 750,
                        grossWeight = 8.0,
                        netGoldWeight = 8.0,
                        pricePerGram = 5_000_000L,
                        finalPrice = 45_000_000L,
                        paymentMethod = "INSTALLMENT",
                        installmentPrepaymentMethod = "CASH",
                        paidAmount = 20_000_000L,
                        remainingAmount = 25_000_000L,
                        isSettled = false,
                        dueDateShamsi = "1404/05/01",
                        dueTimestamp = now + 30_000L,
                        hasDueReminder = true,
                        itemsJson = itemsJsonA,
                        installmentsJson = InvoiceInstallment.listToJson(instList),
                        invoiceType = "SELL"
                    )
                )

                val meltId = db.meltBatchDao().insertMeltBatch(
                    MeltBatchEntity(
                        abshodehFamilyId = pId,
                        abshodehBarcode = "ABSH-100",
                        title = "ذوب اردیبهشت",
                        status = MeltBatchEntity.STATUS_COMPLETED,
                        sourceItemIdsCsv = "$pId,$childId",
                        sourceBarcodesSummary = "ABSH-100",
                        sourceItemCount = 2,
                        inputGrossWeight = 50.0,
                        inputStoneWeight = 0.0,
                        inputNetWeight = 50.0,
                        inputWeight750Eq = 50.0,
                        weightedAvgPurchasePricePerGram = 4_600_000L,
                        totalRawPurchaseValue = 230_000_000L,
                        meltingFeeTotal = 500_000L,
                        totalCostBasis = 230_500_000L,
                        outputNetWeight = 49.8,
                        outputCarat = 750,
                        outputWeight750Eq = 49.8,
                        weightDiff750Eq = -0.2,
                        ingotCount = 1,
                        ingotWeightsSummary = "49.8",
                        assayNumber = "1234",
                        marketGoldPrice18kUsed = 4_700_000L,
                        outputMarketValueTotal = 234_060_000L,
                        netMeltProfitOrLoss = 3_560_000L,
                        sentAt = now,
                        completedAt = now + 6000L,
                        notes = "تست ذوب"
                    )
                )

                val chqId = db.chequeDao().insertCheque(
                    ChequeEntity(
                        type = ChequeEntity.TYPE_RECEIVABLE,
                        chequeNumber = "CHQ-778899",
                        bankName = "پاسارگاد",
                        accountHolder = "سارا احمدی",
                        amount = 35_000_000L,
                        issueDateShamsi = "1404/02/01",
                        dueDateShamsi = "1404/04/15",
                        dueTimestamp = PersianFormatters.jalaliToGregorian(1404, 4, 15).time,
                        status = ChequeEntity.STATUS_IN_PROGRESS,
                        hasAlarm = true,
                        alarmDaysBefore = 2,
                        description = "بابت سرویس طلا",
                        registeredDateShamsi = "1404/02/01",
                        createdAt = now
                    )
                )

                val al1Id = db.priceAlertDao().insertAlert(
                    PriceAlertEntity(
                        symbolKey = "geram18",
                        symbolTitle = "طلای ۱۸ عیار",
                        targetPrice = 5_200_000.0,
                        conditionType = "ABOVE",
                        validityDurationHours = 24,
                        createdAt = now,
                        expiresAt = now + 86_400_000L,
                        isEnabled = true,
                        isTriggered = false,
                        triggeredAt = null,
                        lastTriggeredPrice = null,
                        note = "هشدار خرید"
                    )
                )
                val al2Id = db.priceAlertDao().insertAlert(
                    PriceAlertEntity(
                        symbolKey = "sekee",
                        symbolTitle = "سکه امامی",
                        targetPrice = 55_000_000.0,
                        conditionType = "BELOW",
                        validityDurationHours = 0,
                        createdAt = now,
                        expiresAt = 0L,
                        isEnabled = false,
                        isTriggered = true,
                        triggeredAt = now + 9000L,
                        lastTriggeredPrice = 54_800_000.0,
                        note = "فعال شد"
                    )
                )

                origInvVoided = db.salesInvoiceDao().getAllInvoicesList().first { it.id == invVoidedId }
                origInvReplacement = db.salesInvoiceDao().getAllInvoicesList().first { it.id == invReplId }
                origInvInstallment = db.salesInvoiceDao().getAllInvoicesList().first { it.id == invInstId }
                origCreditConsumed = db.customerCreditDao().getAllCreditsList().first { it.id == creditConsumedId }
                origCreditActive = db.customerCreditDao().getAllCreditsList().first { it.id == creditActiveId }
                origMeltBatch = db.meltBatchDao().getAllMeltBatchesList().first { it.id == meltId }
                origCheque1 = db.chequeDao().getAllChequesList().first { it.id == chqId }
                origAlert1 = db.priceAlertDao().getAllAlertsList().first { it.id == al1Id }
                origAlert2 = db.priceAlertDao().getAllAlertsList().first { it.id == al2Id }
            }
        }

        // الف) مقایسه مستقیم JSON تولیدشده توسط Legacy DOM با Streaming JSON
        val bundle = vm.getAllDataForBackup()
        val legacyDomJson = DataBackupManager.createBackupJsonLegacyDomForTest(
            customers = bundle.customers,
            invoices = bundle.invoices,
            inventory = bundle.inventory,
            customerCredits = bundle.customerCredits,
            meltBatches = bundle.meltBatches,
            cheques = bundle.cheques,
            priceAlerts = bundle.priceAlerts,
            storeSettings = bundle.storeSettings
        )
        val streamingJson = DataBackupManager.createBackupJson(
            customers = bundle.customers,
            invoices = bundle.invoices,
            inventory = bundle.inventory,
            customerCredits = bundle.customerCredits,
            meltBatches = bundle.meltBatches,
            cheques = bundle.cheques,
            priceAlerts = bundle.priceAlerts,
            storeSettings = bundle.storeSettings
        )
        val parsedLegacy = DataBackupManager.parseBackupJson(legacyDomJson).getOrThrow()
        val parsedStreaming = DataBackupManager.parseBackupJson(streamingJson).getOrThrow()

        assertEquals(parsedLegacy.customers, parsedStreaming.customers)
        assertEquals(parsedLegacy.invoices, parsedStreaming.invoices)
        assertEquals(parsedLegacy.inventory, parsedStreaming.inventory)
        assertEquals(parsedLegacy.customerCredits, parsedStreaming.customerCredits)
        assertEquals(parsedLegacy.meltBatches, parsedStreaming.meltBatches)
        assertEquals(parsedLegacy.cheques, parsedStreaming.cheques)
        assertEquals(parsedLegacy.priceAlerts, parsedStreaming.priceAlerts)
        assertEquals(parsedLegacy.storeSettings, parsedStreaming.storeSettings)

        // ب) چرخه کامل Streaming ZIP Export -> Inspect -> Wipe DB & Images & Settings -> Streaming Restore Replace
        val zipFile = File(app.cacheDir, "backups/equiv_test.zip").apply { parentFile?.mkdirs() }
        val exportRes = vm.exportZipBackupToFile(outputFile = zipFile)
        assertEquals("Shared image A + image B must deduplicate to 2 unique ZIP images", 2, exportRes.manifest.images.size)

        val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
        assertEquals(2, inspected.summary.customersCount)
        assertEquals(3, inspected.summary.invoicesCount)
        assertEquals(2, inspected.summary.inventoryCount)
        assertEquals(2, inspected.summary.customerCreditsCount)
        assertEquals(1, inspected.summary.meltBatchesCount)
        assertEquals(1, inspected.summary.chequesCount)
        assertEquals(2, inspected.summary.priceAlertsCount)

        // پاک‌سازی کامل دیتابیس، تصاویر و تنظیمات برای اطمینان از بازیابی ۱۰۰٪ واقعی
        clearDbTables()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getThumbsDir(app).deleteRecursively()
        SellerProfilePreferences.saveProfile(app, "", "", "", isEnabled = false)
        LabelPrintPreferences.saveConfig(app, LabelPrintConfig())

        val (ok, msg) = runInspectedRestoreBlocking(inspected, replaceExisting = true)
        assertTrue("Streaming restore must succeed: $msg", ok)

        // ج) تطابق دقیق همه رکوردها، روابط، JSONهای داخلی، تصاویر و تنظیمات
        withContext(Dispatchers.IO) {
            val rCustomers = db.customerDao().getAllCustomersList()
            val rInventory = db.inventoryDao().getAllInventoryList()
            val rInvoices = db.salesInvoiceDao().getAllInvoicesList()
            val rCredits = db.customerCreditDao().getAllCreditsList()
            val rBatches = db.meltBatchDao().getAllMeltBatchesList()
            val rCheques = db.chequeDao().getAllChequesList()
            val rAlerts = db.priceAlertDao().getAllAlertsList()

            assertEquals(2, rCustomers.size)
            assertEquals(2, rInventory.size)
            assertEquals(3, rInvoices.size)
            assertEquals(2, rCredits.size)
            assertEquals(1, rBatches.size)
            assertEquals(1, rCheques.size)
            assertEquals(2, rAlerts.size)

            val rc1 = rCustomers.first { it.phone == origCust1.phone }
            assertEquals(origCust1.name, rc1.name)
            assertEquals(origCust1.bankAccountsJson, rc1.bankAccountsJson)
            assertEquals(origCust1.totalPurchasesAmount, rc1.totalPurchasesAmount)

            val rParent = rInventory.first { it.barcode == "ABSH-100" }
            val rChild = rInventory.first { it.barcode == "ABSH-100-1" }
            assertEquals("Child parentId must remap to restored parent ID", rParent.id, rChild.parentId)
            assertEquals(origParentItem.serialBarcodes, rParent.serialBarcodes)
            assertEquals(origParentItem.soldSerialBarcodes, rParent.soldSerialBarcodes)
            assertEquals(imgRefA, rParent.imageUri)
            assertEquals(imgRefA, rChild.imageUri)

            val rVoided = rInvoices.first { it.invoiceNumber == "INV-ORIG-1" }
            val rRepl = rInvoices.first { it.invoiceNumber == "INV-REPL-2" }
            val rInst = rInvoices.first { it.invoiceNumber == "INV-INST-3" }
            assertEquals(rc1.id, rVoided.customerId)
            assertEquals(rc1.id, rRepl.customerId)
            assertTrue(rVoided.isVoided)
            assertEquals("INV-REPL-2", rVoided.replacedByInvoiceNumber)
            assertEquals("INV-ORIG-1", rRepl.replacesInvoiceNumber)
            assertEquals(origInvVoided.refundReceiptJson, rVoided.refundReceiptJson)

            val rConsumedCredit = rCredits.first { it.status == CustomerCreditEntity.STATUS_CONSUMED }
            val rActiveCredit = rCredits.first { it.status == CustomerCreditEntity.STATUS_ACTIVE }
            assertEquals(rc1.id, rConsumedCredit.customerId)
            assertEquals(rVoided.id, rConsumedCredit.sourceInvoiceId)
            assertEquals(rRepl.id, rConsumedCredit.consumedInvoiceId)
            assertEquals(rConsumedCredit.id, rRepl.appliedCreditId)

            val replDetailsJson = JSONObject(rRepl.appliedCreditDetailsJson)
            assertEquals(rConsumedCredit.id, replDetailsJson.getLong("creditId"))
            assertEquals(rVoided.id, replDetailsJson.getLong("sourceInvoiceId"))
            assertEquals(rConsumedCredit.id, replDetailsJson.getJSONArray("goldCreditsApplied").getJSONObject(0).getLong("creditId"))

            assertEquals(origCreditActive.originalAmount, rActiveCredit.originalAmount)
            assertEquals(origCreditActive.usedAmount, rActiveCredit.usedAmount)

            assertEquals(origInvInstallment.finalPrice, rInst.finalPrice)
            assertEquals(origInvInstallment.paidAmount, rInst.paidAmount)
            assertEquals(origInvInstallment.remainingAmount, rInst.remainingAmount)
            assertEquals(3, InvoiceInstallment.listFromJsonStrict(rInst.installmentsJson).size)

            val rBatch = rBatches.first()
            assertEquals(rParent.id, rBatch.abshodehFamilyId)
            assertEquals("${rParent.id},${rChild.id}", rBatch.sourceItemIdsCsv)
            assertEquals(origMeltBatch.netMeltProfitOrLoss, rBatch.netMeltProfitOrLoss)

            val rChq = rCheques.first()
            assertEquals(origCheque1.chequeNumber, rChq.chequeNumber)
            assertEquals(origCheque1.amount, rChq.amount)
            assertEquals(origCheque1.hasAlarm, rChq.hasAlarm)

            val rAl1 = rAlerts.first { it.symbolKey == "geram18" }
            val rAl2 = rAlerts.first { it.symbolKey == "sekee" }
            assertNull(rAl1.triggeredAt)
            assertNull(rAl1.lastTriggeredPrice)
            assertEquals(origAlert2.triggeredAt, rAl2.triggeredAt)
            assertEquals(origAlert2.lastTriggeredPrice!!, rAl2.lastTriggeredPrice!!, 0.01)

            // تصاویر بازیابی‌شده + SHA-256 دقیق
            val fileA = ProductImageStorage.resolveOriginalFile(app, imgRefA)
            val fileB = ProductImageStorage.resolveOriginalFile(app, imgRefB)
            assertNotNull(fileA)
            assertNotNull(fileB)
            assertEquals(expectedShaA, sha256Hex(fileA!!.readBytes()))
            assertEquals(expectedShaB, sha256Hex(fileB!!.readBytes()))

            // تنظیمات فروشگاه و چاپ لیبل
            val restoredProfile = SellerProfilePreferences.getProfile(app)
            assertEquals("گالری طلای زرنگر", restoredProfile.storeName)
            assertEquals("02188776655", restoredProfile.phone)
            assertEquals("تهران، بازار بزرگ", restoredProfile.address)
            assertEquals(1, SellerProfilePreferences.getBankAccounts(app).size)
            assertEquals(1, SellerProfilePreferences.getPosDevices(app).size)
            assertEquals(listOf(1.5, 3.0, 5.0), SellerProfilePreferences.getDiscountPresets(app))
            assertEquals(expectedLabelConfig, LabelPrintPreferences.getConfig(app))
        }
    }

    // =========================================================================
    // 2. تست‌های فشار واقعی در ۵ مقیاس (۵۰۰ تا ۵۰٬۰۰۰ فاکتور + ۲۰٬۰۰۰ قسط)
    // =========================================================================

    @Test
    fun t02_stressScales_500_to_50000_invoices_withWarmupAndMetrics() = runBlocking {
        val maxHeapMb = maxJvmHeapMb()
        println("PERF03_AFTER_ENV | maxJvmHeap=${fmt(maxHeapMb)} MB | maxJsonLimitMiB=${ZipBackupManager.MAX_JSON_ENTRY_BYTES / (1024 * 1024)} | maxRecords=${ZipBackupManager.MAX_TOTAL_RECORDS}")

        // Warm-up (خارج از آمار گزارش‌شده)
        val warmupSpec = ScaleSpec("warmup_500", 200, 500, 100, 100, 50, 50, 4, 1)
        populateRealisticScaleDataset(warmupSpec)
        val warmupZip = File(app.cacheDir, "backups/perf03_warmup.zip").apply { parentFile?.mkdirs() }
        vm.exportZipBackupToFile(outputFile = warmupZip)
        val warmupInsp = ZipBackupManager.inspectBackupFile(app, warmupZip).getOrThrow()
        val (wOk, wMsg) = runInspectedRestoreBlocking(warmupInsp, replaceExisting = true)
        assertTrue("Warmup restore must succeed: $wMsg", wOk)
        warmupZip.delete()
        clearDbTables()

        val scales = listOf(
            ScaleSpec("500_inv", 200, 500, 100, 100, 50, 50, 4, iterations = 3),
            ScaleSpec("5000_inv", 2_000, 5_000, 1_000, 1_000, 500, 500, 4, iterations = 3),
            ScaleSpec("10000_inv", 3_000, 10_000, 2_000, 2_000, 1_000, 1_000, 4, iterations = 3),
            ScaleSpec("25000_inv", 5_000, 25_000, 2_500, 5_000, 2_500, 2_500, 4, iterations = 2),
            ScaleSpec("50000_inv", 10_000, 50_000, 5_000, 10_000, 5_000, 5_000, 4, iterations = 2)
        )

        for (spec in scales) {
            val exportTimes = mutableListOf<Double>()
            val inspectTimes = mutableListOf<Double>()
            val restoreReplaceTimes = mutableListOf<Double>()
            val restoreMergeTimes = mutableListOf<Double>()
            val peakHeaps = mutableListOf<Double>()
            val retainedHeaps = mutableListOf<Double>()
            var lastJsonMiB = 0.0
            var lastZipMiB = 0.0

            // داده‌های این مقیاس یک‌بار در DB ساخته می‌شوند و برای N تکرار روی همان مقیاس اندازه‌گیری انجام می‌شود
            populateRealisticScaleDataset(spec)

            for (iter in 1..spec.iterations) {
                measureRetainedHeapMb()
                val sampler = HeapSampler(intervalMs = 5L)
                val zipFile = File(app.cacheDir, "backups/perf03_${spec.label}_$iter.zip").apply { parentFile?.mkdirs() }

                // 1) Streaming Export
                val tExpStart = System.nanoTime()
                val exportRes = vm.exportZipBackupToFile(outputFile = zipFile)
                val expMs = (System.nanoTime() - tExpStart) / 1_000_000.0
                lastJsonMiB = exportRes.manifest.backupJsonSize / (1024.0 * 1024.0)
                lastZipMiB = exportRes.totalZipBytes / (1024.0 * 1024.0)

                // 2) Streaming Inspect (بدون لمس payload)
                val tInspStart = System.nanoTime()
                val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
                val inspMs = (System.nanoTime() - tInspStart) / 1_000_000.0
                assertEquals(spec.customersCount, inspected.summary.customersCount)
                assertEquals(spec.invoicesCount, inspected.summary.invoicesCount)
                assertEquals(spec.inventoryCount, inspected.summary.inventoryCount)
                assertEquals(spec.creditsCount, inspected.summary.customerCreditsCount)
                assertEquals(spec.chequesCount, inspected.summary.chequesCount)

                // 3) Streaming Restore Replace
                val tRepStart = System.nanoTime()
                val (repOk, repMsg) = runInspectedRestoreBlocking(inspected, replaceExisting = true, timeoutMs = 300_000L)
                val repMs = (System.nanoTime() - tRepStart) / 1_000_000.0
                assertTrue("Restore Replace failed for ${spec.label} iter $iter: $repMsg", repOk)

                // راستی‌آزمایی شمارش و یکپارچگی پس از Replace
                withContext(Dispatchers.IO) {
                    assertEquals(spec.customersCount, db.customerDao().getCustomersCount())
                    assertEquals(spec.invoicesCount, db.salesInvoiceDao().getInvoicesCount())
                    assertEquals(spec.inventoryCount, db.inventoryDao().getInventoryCount())
                    assertEquals(spec.creditsCount, db.customerCreditDao().getCreditsCount())
                    assertEquals(spec.chequesCount, db.chequeDao().getChequesCount())
                    assertEquals(0, db.salesInvoiceDao().countBrokenCustomerReferences())
                    assertEquals(0, db.customerCreditDao().countBrokenCustomerReferences())
                }

                // 4) Streaming Restore Merge (Re-inspect + Merge بدون تکرار رکورد)
                val inspectedForMerge = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
                val tMergeStart = System.nanoTime()
                val (mergeOk, mergeMsg) = runInspectedRestoreBlocking(inspectedForMerge, replaceExisting = false, timeoutMs = 300_000L)
                val mergeMs = (System.nanoTime() - tMergeStart) / 1_000_000.0
                assertTrue("Restore Merge failed for ${spec.label} iter $iter: $mergeMsg", mergeOk)

                withContext(Dispatchers.IO) {
                    assertEquals(spec.customersCount, db.customerDao().getCustomersCount())
                    assertEquals(spec.invoicesCount, db.salesInvoiceDao().getInvoicesCount())
                    assertEquals(spec.inventoryCount, db.inventoryDao().getInventoryCount())
                    assertEquals(spec.creditsCount, db.customerCreditDao().getCreditsCount())
                    assertEquals(spec.chequesCount, db.chequeDao().getChequesCount())
                }

                val peakMb = sampler.stopAndGetPeakMb()
                val retainedMb = measureRetainedHeapMb()

                exportTimes.add(expMs)
                inspectTimes.add(inspMs)
                restoreReplaceTimes.add(repMs)
                restoreMergeTimes.add(mergeMs)
                peakHeaps.add(peakMb)
                retainedHeaps.add(retainedMb)

                zipFile.delete()
                assertEquals("Zero staging leftovers after cycle", 0, countLeftoverStagingDirs())
                assertEquals("Zero .tmp leftovers after cycle", 0, countLeftoverBackupTmpFiles())
            }

            println(
                "PERF03_AFTER | scale=${spec.label} | N=${spec.iterations} | " +
                    "items=${spec.inventoryCount} inv=${spec.invoicesCount} cust=${spec.customersCount} cr=${spec.creditsCount} chq=${spec.chequesCount} inst=${spec.installmentInvoicesCount * spec.installmentsPerInvoice} | " +
                    "json=${fmt2(lastJsonMiB)} MiB | zip=${fmt2(lastZipMiB)} MiB | " +
                    "export[med=${fmt(median(exportTimes))},p95=${fmt(percentile(exportTimes, 95.0))},max=${fmt(exportTimes.max())}] ms | " +
                    "inspect[med=${fmt(median(inspectTimes))},p95=${fmt(percentile(inspectTimes, 95.0))},max=${fmt(inspectTimes.max())}] ms | " +
                    "replace[med=${fmt(median(restoreReplaceTimes))},p95=${fmt(percentile(restoreReplaceTimes, 95.0))},max=${fmt(restoreReplaceTimes.max())}] ms | " +
                    "merge[med=${fmt(median(restoreMergeTimes))},p95=${fmt(percentile(restoreMergeTimes, 95.0))},max=${fmt(restoreMergeTimes.max())}] ms | " +
                    "peakHeap[med=${fmt(median(peakHeaps))},max=${fmt(peakHeaps.max())}] MB | " +
                    "retainedHeap[med=${fmt(median(retainedHeaps))},max=${fmt(retainedHeaps.max())}] MB | " +
                    "maxJvmHeap=${fmt(maxHeapMb)} MB | OK"
            )
            clearDbTables()
        }
    }

    // =========================================================================
    // 3. تست Merge واقعی با ترکیب داده‌های هم‌پوشان و داده‌های کاملاً جدید + نگاشت شناسه‌ها
    // =========================================================================

    @Test
    fun t03_streamingMerge_disjointAndOverlappingRecords_preservesAndRemaps() = runBlocking {
        val now = 1_736_100_000_000L
        // مرحله ۱: ایجاد بکاپ شامل مشتری A (هم‌پوشان) و مشتری B (جدید) + کالای والد/فرزند جدید + فاکتور و اعتبار مرتبط
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val cA = db.customerDao().insertCustomer(CustomerEntity(name = "مشتری مشترک", phone = "09120001111", createdAt = now))
                val cB = db.customerDao().insertCustomer(CustomerEntity(name = "مشتری جدید بکاپ", phone = "09120002222", createdAt = now))
                val pId = db.inventoryDao().insertItem(
                    GoldItemEntity(barcode = "NEW-PARENT", title = "والد جدید", goldType = "GOLD_MELTED", weight = 30.0, netWeight = 30.0, status = GoldItemEntity.STATUS_AVAILABLE, createdAt = now)
                )
                db.inventoryDao().insertItem(
                    GoldItemEntity(parentId = pId, barcode = "NEW-CHILD", title = "فرزند جدید", goldType = "GOLD_MELTED", weight = 10.0, netWeight = 10.0, status = GoldItemEntity.STATUS_AVAILABLE, createdAt = now)
                )
                db.salesInvoiceDao().insertInvoice(
                    SalesInvoiceEntity(
                        invoiceNumber = "INV-SHARED-1", dateShamsi = "1404/01/01", timestamp = now,
                        customerId = cA, customerName = "مشتری مشترک", customerPhone = "09120001111",
                        itemTitle = "انگشتر", goldType = "GOLD_18K", carat = 750, grossWeight = 3.0, netGoldWeight = 3.0,
                        pricePerGram = 4_500_000L, finalPrice = 15_000_000L, paymentMethod = "POS",
                        paidAmount = 15_000_000L, remainingAmount = 0L, isSettled = true
                    )
                )
                db.salesInvoiceDao().insertInvoice(
                    SalesInvoiceEntity(
                        invoiceNumber = "INV-BACKUP-ONLY-2", dateShamsi = "1404/01/02", timestamp = now + 1000L,
                        customerId = cB, customerName = "مشتری جدید بکاپ", customerPhone = "09120002222",
                        itemTitle = "گردنبند", goldType = "GOLD_18K", carat = 750, grossWeight = 6.0, netGoldWeight = 6.0,
                        pricePerGram = 4_500_000L, finalPrice = 30_000_000L, paymentMethod = "POS",
                        paidAmount = 30_000_000L, remainingAmount = 0L, isSettled = true
                    )
                )
                db.customerCreditDao().insertCredit(
                    CustomerCreditEntity(
                        customerId = cB, customerName = "مشتری جدید بکاپ", customerPhone = "09120002222",
                        originalAmount = 5_000_000L, status = CustomerCreditEntity.STATUS_ACTIVE,
                        creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN, createdAt = now
                    )
                )
                db.chequeDao().insertCheque(
                    ChequeEntity(
                        type = ChequeEntity.TYPE_RECEIVABLE, chequeNumber = "CHQ-NEW-99",
                        bankName = "تجارت", accountHolder = "مشتری جدید بکاپ", amount = 12_000_000L,
                        issueDateShamsi = "1404/01/01", dueDateShamsi = "1404/03/01",
                        dueTimestamp = PersianFormatters.jalaliToGregorian(1404, 3, 1).time,
                        status = ChequeEntity.STATUS_IN_PROGRESS, registeredDateShamsi = "1404/01/01", createdAt = now
                    )
                )
            }
        }
        val mergeZip = File(app.cacheDir, "backups/merge_disjoint.zip").apply { parentFile?.mkdirs() }
        vm.exportZipBackupToFile(outputFile = mergeZip)

        // مرحله ۲: دیتابیس زنده فعلی با مشتری محلی C + مشتری مشترک A + فاکتور مشترک INV-SHARED-1 + فاکتور محلی INV-LOCAL-9
        clearDbTables()
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val localC = db.customerDao().insertCustomer(CustomerEntity(name = "مشتری محلی فقط اینجا", phone = "09129998888", createdAt = now))
                val localA = db.customerDao().insertCustomer(CustomerEntity(name = "مشتری مشترک", phone = "09120001111", createdAt = now))
                db.inventoryDao().insertItem(
                    GoldItemEntity(barcode = "LOCAL-ONLY-ITEM", title = "کالای محلی", goldType = "GOLD_18K", weight = 2.0, netWeight = 2.0, status = GoldItemEntity.STATUS_AVAILABLE, createdAt = now)
                )
                db.salesInvoiceDao().insertInvoice(
                    SalesInvoiceEntity(
                        invoiceNumber = "INV-SHARED-1", dateShamsi = "1404/01/01", timestamp = now,
                        customerId = localA, customerName = "مشتری مشترک", customerPhone = "09120001111",
                        itemTitle = "انگشتر", goldType = "GOLD_18K", carat = 750, grossWeight = 3.0, netGoldWeight = 3.0,
                        pricePerGram = 4_500_000L, finalPrice = 15_000_000L, paymentMethod = "POS",
                        paidAmount = 15_000_000L, remainingAmount = 0L, isSettled = true
                    )
                )
                db.salesInvoiceDao().insertInvoice(
                    SalesInvoiceEntity(
                        invoiceNumber = "INV-LOCAL-9", dateShamsi = "1404/01/09", timestamp = now + 9000L,
                        customerId = localC, customerName = "مشتری محلی فقط اینجا", customerPhone = "09129998888",
                        itemTitle = "گوشواره محلی", goldType = "GOLD_18K", carat = 750, grossWeight = 2.5, netGoldWeight = 2.5,
                        pricePerGram = 4_500_000L, finalPrice = 12_000_000L, paymentMethod = "POS",
                        paidAmount = 12_000_000L, remainingAmount = 0L, isSettled = true
                    )
                )
            }
        }

        val inspected = ZipBackupManager.inspectBackupFile(app, mergeZip).getOrThrow()
        val (ok, msg) = runInspectedRestoreBlocking(inspected, replaceExisting = false)
        assertTrue("Disjoint merge must succeed: $msg", ok)

        withContext(Dispatchers.IO) {
            val customers = db.customerDao().getAllCustomersList()
            val inventory = db.inventoryDao().getAllInventoryList()
            val invoices = db.salesInvoiceDao().getAllInvoicesList()
            val credits = db.customerCreditDao().getAllCreditsList()
            val cheques = db.chequeDao().getAllChequesList()

            assertEquals("Expected 3 customers (local C + shared A + new B)", 3, customers.size)
            assertEquals("Expected 3 inventory items (local + new parent + new child)", 3, inventory.size)
            assertEquals("Expected 3 invoices (shared deduplicated + local + backup-only)", 3, invoices.size)
            assertEquals(1, credits.size)
            assertEquals(1, cheques.size)

            val custB = customers.first { it.phone == "09120002222" }
            val invB = invoices.first { it.invoiceNumber == "INV-BACKUP-ONLY-2" }
            assertEquals("Merged invoice must remap to newly inserted customer B ID", custB.id, invB.customerId)
            assertEquals("Merged credit must remap to newly inserted customer B ID", custB.id, credits.first().customerId)

            val newParent = inventory.first { it.barcode == "NEW-PARENT" }
            val newChild = inventory.first { it.barcode == "NEW-CHILD" }
            assertEquals("Merged child item parentId must remap to new parent ID", newParent.id, newChild.parentId)
            assertEquals(0, db.salesInvoiceDao().countBrokenCustomerReferences())
            assertEquals(0, db.customerCreditDao().countBrokenCustomerReferences())
        }
    }

    // =========================================================================
    // 4. تست فشار تصاویر بزرگ 1024x768 (مستقل و ترکیبی با داده‌های مالی)
    // =========================================================================

    @Test
    fun t04_largeImagesStress_standaloneAndCombinedWithFinancialRecords() = runBlocking {
        val uniqueImageCount = 30
        val imageRefs = mutableListOf<String>()
        val shaByRef = mutableMapOf<String, String>()
        var totalRawImageBytes = 0L

        for (i in 1..uniqueImageCount) {
            val bytes = createRealisticGoldWebp(seed = 500 + i, width = 1024, height = 768)
            totalRawImageBytes += bytes.size
            val ref = ProductImageStorage.saveWebpBytesContentAddressed(app, bytes, createThumbnail = true)
            imageRefs.add(ref)
            shaByRef[ref] = sha256Hex(bytes)
        }

        // الف) تست مستقل تصاویر بزرگ (۶۰ کالا با ارجاع مشترک به ۳۰ تصویر یکتا)
        val now = 1_736_200_000_000L
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val items = (0 until uniqueImageCount * 2).map { idx ->
                    GoldItemEntity(
                        barcode = "IMG-ST-${idx + 1}",
                        title = "آویز تصویری ${idx + 1}",
                        goldType = "GOLD_18K",
                        weight = 3.5,
                        netWeight = 3.5,
                        status = GoldItemEntity.STATUS_AVAILABLE,
                        createdAt = now + idx,
                        imageUri = imageRefs[idx % uniqueImageCount]
                    )
                }
                db.inventoryDao().insertItems(items)
            }
        }

        measureRetainedHeapMb()
        val standaloneSampler = HeapSampler(intervalMs = 5L)
        val standaloneZip = File(app.cacheDir, "backups/large_images_standalone.zip").apply { parentFile?.mkdirs() }

        val tExp1 = System.nanoTime()
        val expRes1 = vm.exportZipBackupToFile(outputFile = standaloneZip)
        val expMs1 = (System.nanoTime() - tExp1) / 1_000_000.0
        assertEquals("ZIP must deduplicate 60 refs into 30 unique images", uniqueImageCount, expRes1.manifest.images.size)

        // اطمینان از عدم وجود هیچ فایل Thumbnail درون ZIP
        ZipFile(standaloneZip).use { zf ->
            val entries = zf.entries().toList().map { it.name }
            assertFalse("Thumbnails must NEVER be included in ZIP", entries.any { it.contains("thumb") })
        }

        val tInsp1 = System.nanoTime()
        val insp1 = ZipBackupManager.inspectBackupFile(app, standaloneZip).getOrThrow()
        val inspMs1 = (System.nanoTime() - tInsp1) / 1_000_000.0

        // حذف کامل فایل‌های محلی و دیتابیس پیش از Restore
        clearDbTables()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getThumbsDir(app).deleteRecursively()

        val tRep1 = System.nanoTime()
        val (ok1, msg1) = runInspectedRestoreBlocking(insp1, replaceExisting = true)
        val repMs1 = (System.nanoTime() - tRep1) / 1_000_000.0
        assertTrue("Standalone large images restore must succeed: $msg1", ok1)

        val peak1 = standaloneSampler.stopAndGetPeakMb()
        val retained1 = measureRetainedHeapMb()

        // تطابق ۱۰۰٪ SHA-256 تمام تصاویر بازیابی‌شده و وجود Thumbnail
        for ((ref, expectedSha) in shaByRef) {
            val restoredFile = ProductImageStorage.resolveOriginalFile(app, ref)
            assertNotNull("Restored image missing: $ref", restoredFile)
            assertEquals("SHA-256 mismatch for $ref", expectedSha, sha256Hex(restoredFile!!.readBytes()))
            val thumb = ProductImageStorage.resolveThumbnailFile(app, ref)
            assertTrue("Thumbnail must exist for $ref", thumb != null && thumb.exists() && thumb.length() > 0L)
        }
        println(
            "PERF03_IMAGES_STANDALONE | uniqueImages=$uniqueImageCount | rawImg=${fmt2(totalRawImageBytes / (1024.0 * 1024.0))} MiB | " +
                "zip=${fmt2(expRes1.totalZipBytes / (1024.0 * 1024.0))} MiB | export=${fmt(expMs1)} ms | inspect=${fmt(inspMs1)} ms | " +
                "restore=${fmt(repMs1)} ms | peakHeap=${fmt(peak1)} MB | retainedHeap=${fmt(retained1)} MB | sha256=100% OK"
        )

        // ب) تست ترکیبی تصاویر بزرگ + ۲٬۰۰۰ فاکتور + ۵۰۰ کالا + ۴۰۰ مشتری + ۴۰۰ اعتبار + ۲۰۰ چک
        val combinedSpec = ScaleSpec("combined_img_2000inv", 500, 2_000, 400, 400, 200, 200, 4, 1)
        populateRealisticScaleDataset(combinedSpec, imageRefs = imageRefs)

        measureRetainedHeapMb()
        val combinedSampler = HeapSampler(intervalMs = 5L)
        val combinedZip = File(app.cacheDir, "backups/large_images_combined.zip").apply { parentFile?.mkdirs() }

        val tExp2 = System.nanoTime()
        val expRes2 = vm.exportZipBackupToFile(outputFile = combinedZip)
        val expMs2 = (System.nanoTime() - tExp2) / 1_000_000.0
        assertEquals(uniqueImageCount, expRes2.manifest.images.size)

        val tInsp2 = System.nanoTime()
        val insp2 = ZipBackupManager.inspectBackupFile(app, combinedZip).getOrThrow()
        val inspMs2 = (System.nanoTime() - tInsp2) / 1_000_000.0

        clearDbTables()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getThumbsDir(app).deleteRecursively()

        val tRep2 = System.nanoTime()
        val (ok2, msg2) = runInspectedRestoreBlocking(insp2, replaceExisting = true)
        val repMs2 = (System.nanoTime() - tRep2) / 1_000_000.0
        assertTrue("Combined large images + financial restore must succeed: $msg2", ok2)

        val peak2 = combinedSampler.stopAndGetPeakMb()
        val retained2 = measureRetainedHeapMb()

        withContext(Dispatchers.IO) {
            assertEquals(combinedSpec.customersCount, db.customerDao().getCustomersCount())
            assertEquals(combinedSpec.invoicesCount, db.salesInvoiceDao().getInvoicesCount())
            assertEquals(combinedSpec.inventoryCount, db.inventoryDao().getInventoryCount())
            assertEquals(combinedSpec.creditsCount, db.customerCreditDao().getCreditsCount())
            assertEquals(combinedSpec.chequesCount, db.chequeDao().getChequesCount())
        }
        for ((ref, expectedSha) in shaByRef) {
            val restoredFile = ProductImageStorage.resolveOriginalFile(app, ref)
            assertNotNull(restoredFile)
            assertEquals(expectedSha, sha256Hex(restoredFile!!.readBytes()))
        }
        println(
            "PERF03_IMAGES_COMBINED | uniqueImages=$uniqueImageCount | inv=2000 items=500 | " +
                "json=${fmt2(expRes2.manifest.backupJsonSize / (1024.0 * 1024.0))} MiB | zip=${fmt2(expRes2.totalZipBytes / (1024.0 * 1024.0))} MiB | " +
                "export=${fmt(expMs2)} ms | inspect=${fmt(inspMs2)} ms | restore=${fmt(repMs2)} ms | " +
                "peakHeap=${fmt(peak2)} MB | retainedHeap=${fmt(retained2)} MB | sha256=100% OK"
        )
    }

    // =========================================================================
    // 5..15. پوشش هر ۱۱ سناریوی بحرانی شکست، لغو، کمبود فضا و بازیابی
    // =========================================================================

    @Test
    fun t05_failureMode01_validLargeStreamingRoundTrip_withoutPayloadMaterialization() = runBlocking {
        val spec = ScaleSpec("fm01_3000inv", 1_000, 3_000, 500, 500, 250, 300, 4, 1)
        populateRealisticScaleDataset(spec)

        val zipFile = File(app.cacheDir, "backups/fm01.zip").apply { parentFile?.mkdirs() }
        vm.exportZipBackupToFile(outputFile = zipFile)

        val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
        assertTrue("Staged backup.json must exist on disk", inspected.hasIntactStaging())
        assertEquals(3_000, inspected.summary.invoicesCount)

        clearDbTables()
        val (ok, msg) = runInspectedRestoreBlocking(inspected, replaceExisting = true)
        assertTrue("Streaming round-trip must succeed: $msg", ok)
        assertFalse("Staging must be cleaned up after restore", inspected.hasIntactStaging())
        assertEquals(0, countLeftoverStagingDirs())
        withContext(Dispatchers.IO) {
            assertEquals(3_000, db.salesInvoiceDao().getInvoicesCount())
        }
    }

    @Test
    fun t06_failureMode02_truncatedAndCorruptedEofJson_rejectedCleanly() = runBlocking {
        // الف) فایل JSON قدیمی ناقص (Truncated mid-array)
        val truncatedLegacy = File(app.cacheDir, "backups/fm02_truncated.json").apply { parentFile?.mkdirs() }
        truncatedLegacy.writeText(
            """{"app":"Zarnegar","backupType":"ZARNEGAR_FULL_BACKUP","version":5,"customers":[{"id":1,"name":"علی","phone":"09120000001"}],"invoices":[{"id":1,"invoiceNumber":"INV-1","finalPrice":1000000""",
            StandardCharsets.UTF_8
        )
        val legacyRes = ZipBackupManager.inspectBackupFile(app, truncatedLegacy)
        assertTrue("Truncated legacy JSON must be rejected", legacyRes.isFailure)
        assertEquals("Staging must be cleaned after legacy EOF failure", 0, countLeftoverStagingDirs())

        // ب) فایل ZIP با backup.json ناقص که SHA-256 آن در manifest عمداً مطابق فایل ناقص است تا Streaming JsonReader خطای EOF بگیرد
        val truncatedBytes = truncatedLegacy.readBytes()
        val sha = sha256Hex(truncatedBytes)
        val manifestJson = JSONObject().apply {
            put("format", ZipBackupManager.FORMAT_IDENTIFIER)
            put("formatVersion", ZipBackupManager.CURRENT_FORMAT_VERSION)
            put("backupJsonVersion", 4)
            put("createdAtShamsi", "1404/01/01")
            put("timestamp", System.currentTimeMillis())
            put(
                "backupJson",
                JSONObject().apply {
                    put("path", ZipBackupManager.ENTRY_BACKUP_JSON)
                    put("size", truncatedBytes.size.toLong())
                    put("sha256", sha)
                }
            )
            put("imagesCount", 0)
            put("images", JSONArray())
        }.toString().toByteArray(StandardCharsets.UTF_8)

        val badZip = File(app.cacheDir, "backups/fm02_truncated.zip").apply { parentFile?.mkdirs() }
        ZipOutputStream(BufferedOutputStream(FileOutputStream(badZip))).use { zos ->
            zos.putNextEntry(ZipEntry(ZipBackupManager.ENTRY_MANIFEST_JSON))
            zos.write(manifestJson)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry(ZipBackupManager.ENTRY_BACKUP_JSON))
            zos.write(truncatedBytes)
            zos.closeEntry()
        }
        val zipRes = ZipBackupManager.inspectBackupFile(app, badZip)
        assertTrue("Truncated JSON inside ZIP must be rejected cleanly", zipRes.isFailure)
        assertEquals("Staging must be cleaned after ZIP EOF failure", 0, countLeftoverStagingDirs())
    }

    @Test
    fun t07_failureMode03_singleCorruptedFinancialRecordAmongThousands_rejectedCleanly() = runBlocking {
        // ساخت ۲٬۰۰۰ فاکتور سالم و تزریق یک رکورد معیوب (تضاد remainingAmount با finalPrice - paidAmount)
        val spec = ScaleSpec("fm03_corrupt", 100, 2_000, 100, 50, 20, 100, 4, 1)
        populateRealisticScaleDataset(spec)

        // ثبت یک رکورد معیوب در وسط جدول فاکتورها
        withContext(Dispatchers.IO) {
            val all = db.salesInvoiceDao().getInvoicesPage(1200L, 1)
            val victim = all.first()
            db.salesInvoiceDao().updateInvoice(
                victim.copy(
                    finalPrice = 50_000_000L,
                    paidAmount = 10_000_000L,
                    remainingAmount = 99_999_999L, // تضاد عمدی با 40,000,000
                    isSettled = false
                )
            )
        }

        val zipFile = File(app.cacheDir, "backups/fm03_corrupt_one.zip").apply { parentFile?.mkdirs() }
        vm.exportZipBackupToFile(outputFile = zipFile)

        // Inspect جریانی باید این تک‌رکورد خراب را میان ۲٬۰۰۰ رکورد شناسایی و رد کند
        val inspectRes = ZipBackupManager.inspectBackupFile(app, zipFile)
        assertTrue("Single corrupted financial record among 2000 must be rejected", inspectRes.isFailure)
        assertEquals("Staging must be cleaned on validation failure", 0, countLeftoverStagingDirs())
    }

    @Test
    fun t08_failureMode04_lowDiskSpace_rejectedSafelyOnExportAndInspect() = runBlocking {
        val spec = ScaleSpec("fm04_lowdisk", 100, 300, 50, 20, 10, 20, 4, 1)
        populateRealisticScaleDataset(spec)

        // اول یک بکاپ سالم می‌سازیم برای تست کمبود فضا در Inspect
        val validZip = File(app.cacheDir, "backups/fm04_valid.zip").apply { parentFile?.mkdirs() }
        vm.exportZipBackupToFile(outputFile = validZip)

        // شبیه‌سازی کمبود شدید فضای دیسک (۱۲۸ کیلوبایت)
        ZipBackupManager.availableStorageOverrideForTest = { 128L * 1024L }

        // الف) Export باید با خطای امن رد شود و هیچ فایل .tmp باقی نگذارد
        val failedExportZip = File(app.cacheDir, "backups/fm04_export_fail.zip")
        var exportThrew = false
        try {
            vm.exportZipBackupToFile(outputFile = failedExportZip)
        } catch (_: IllegalStateException) {
            exportThrew = true
        }
        assertTrue("Export must reject safely when disk space is low", exportThrew)
        assertFalse("Final ZIP must not exist after low-disk export failure", failedExportZip.exists())
        assertEquals("Zero .tmp files after low-disk export failure", 0, countLeftoverBackupTmpFiles())

        // ب) Inspect هم باید با خطای امن رد شود و هیچ پوشه Staging باقی نگذارد
        val inspectRes = ZipBackupManager.inspectBackupFile(app, validZip)
        assertTrue("Inspect must reject safely when disk space is low", inspectRes.isFailure)
        assertEquals("Zero staging leftovers after low-disk inspect failure", 0, countLeftoverStagingDirs())
    }

    @Test
    fun t09_failureMode05_cancellingExportAndInspect_cleansAllTempAndStagingFiles() = runBlocking {
        val spec = ScaleSpec("fm05_cancel", 300, 1_500, 200, 200, 100, 100, 4, 1)
        populateRealisticScaleDataset(spec)

        // ساخت یک فایل سالم برای تست لغو Inspect
        val validZip = File(app.cacheDir, "backups/fm05_valid.zip").apply { parentFile?.mkdirs() }
        vm.exportZipBackupToFile(outputFile = validZip)

        // الف) لغو Export حین پردازش
        val cancelExportZip = File(app.cacheDir, "backups/fm05_cancelled.zip")
        val exportJob = async(Dispatchers.IO) {
            vm.exportZipBackupToFile(
                outputFile = cancelExportZip,
                onProgress = { progress ->
                    if (progress.percent >= 10) {
                        throw CancellationException("User cancelled export")
                    }
                }
            )
        }
        var exportCancelled = false
        try {
            exportJob.await()
        } catch (_: CancellationException) {
            exportCancelled = true
        }
        assertTrue("Export must propagate CancellationException", exportCancelled)
        assertFalse("Cancelled export must not leave partial final ZIP", cancelExportZip.exists())
        assertEquals("Cancelled export must clean all .tmp files", 0, countLeftoverBackupTmpFiles())

        // ب) لغو Inspect حین پردازش
        var inspectCancelled = false
        try {
            ZipBackupManager.inspectBackupFile(
                context = app,
                sourceFile = validZip,
                onProgress = { progress ->
                    if (progress.percent >= 10) {
                        throw CancellationException("User cancelled inspect")
                    }
                }
            )
        } catch (_: CancellationException) {
            inspectCancelled = true
        }
        assertTrue("Inspect must propagate CancellationException", inspectCancelled)
        assertEquals("Cancelled inspect must clean all staging dirs", 0, countLeftoverStagingDirs())
    }

    @Test
    fun t10_failureMode06_cancellingRestoreBeforeAndAfterCommit() = runBlocking {
        // ساخت بکاپ شامل ۱ تصویر جدید و ۳ مشتری
        val newImgBytes = createRealisticGoldWebp(seed = 909, width = 96, height = 96)
        val newImgRef = ProductImageStorage.saveWebpBytesContentAddressed(app, newImgBytes)
        val now = 1_736_300_000_000L
        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.customerDao().insertCustomer(CustomerEntity(name = "مشتری بکاپ ۱", phone = "09127770001", createdAt = now))
                db.customerDao().insertCustomer(CustomerEntity(name = "مشتری بکاپ ۲", phone = "09127770002", createdAt = now))
                db.inventoryDao().insertItem(
                    GoldItemEntity(barcode = "BKP-IMG-1", title = "کالای بکاپ", goldType = "GOLD_18K", weight = 5.0, netWeight = 5.0, imageUri = newImgRef, status = GoldItemEntity.STATUS_AVAILABLE, createdAt = now)
                )
            }
        }
        val zipFile = File(app.cacheDir, "backups/fm06_cancel_restore.zip").apply { parentFile?.mkdirs() }
        vm.exportZipBackupToFile(outputFile = zipFile)

        // آماده‌سازی دیتابیس زنده متفاوت (بدون تصویر بکاپ)
        clearDbTables()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getThumbsDir(app).deleteRecursively()
        withContext(Dispatchers.IO) {
            db.customerDao().insertCustomer(CustomerEntity(name = "مشتری زنده قبلی", phone = "09128889999", createdAt = now))
        }

        // الف) لغو پیش از Commit -> باید دیتابیس Rollback شود و تصویر تازه اضافه‌شده پاک گردد
        val inspBefore = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
        val beforeResultRef = AtomicReference<Pair<Boolean, String>?>(null)
        lateinit var beforeJob: kotlinx.coroutines.Job
        vm.onJustBeforeRoomTransactionCommitForTest = {
            beforeJob.cancel(CancellationException("Cancel before commit"))
        }
        beforeJob = vm.restoreInspectedBackup(
            inspected = inspBefore,
            replaceExisting = true,
            onComplete = { ok, msg -> beforeResultRef.set(ok to msg) }
        )
        val (beforeOk, _) = awaitRestoreResult(beforeResultRef)
        vm.onJustBeforeRoomTransactionCommitForTest = null
        assertFalse("Cancel before commit must report not succeeded", beforeOk)

        withContext(Dispatchers.IO) {
            val customers = db.customerDao().getAllCustomersList()
            assertEquals("Existing DB must be 100% preserved after pre-commit cancel", 1, customers.size)
            assertEquals("مشتری زنده قبلی", customers.first().name)
            assertEquals(0, db.inventoryDao().getInventoryCount())
        }
        assertNull("Newly transferred image must be rolled back on pre-commit cancel", ProductImageStorage.resolveOriginalFile(app, newImgRef))
        assertEquals(0, countLeftoverStagingDirs())

        // ب) لغو پس از Commit (در مرحله Post-Commit) -> داده‌های Commit‌شده باید حفظ شوند
        val inspAfter = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
        val afterResultRef = AtomicReference<Pair<Boolean, String>?>(null)
        lateinit var afterJob: kotlinx.coroutines.Job
        vm.onDuringPostCommitForTest = {
            afterJob.cancel(CancellationException("Cancel after commit"))
        }
        afterJob = vm.restoreInspectedBackup(
            inspected = inspAfter,
            replaceExisting = true,
            onComplete = { ok, msg -> afterResultRef.set(ok to msg) }
        )
        val (afterOk, _) = awaitRestoreResult(afterResultRef)
        vm.onDuringPostCommitForTest = null
        assertTrue("Cancel after DB commit must preserve committed state and report success", afterOk)

        withContext(Dispatchers.IO) {
            assertEquals("Committed backup customers must be preserved", 2, db.customerDao().getCustomersCount())
            assertEquals(1, db.inventoryDao().getInventoryCount())
        }
        assertNotNull("Committed backup image must be preserved", ProductImageStorage.resolveOriginalFile(app, newImgRef))
        assertEquals(0, countLeftoverStagingDirs())
    }

    @Test
    fun t11_failureMode07_failedRestore_leavesExistingDbUntouched() = runBlocking {
        val now = 1_736_400_000_000L
        // بکاپ برای بازیابی
        withContext(Dispatchers.IO) {
            db.customerDao().insertCustomer(CustomerEntity(name = "مشتری بکاپ", phone = "09121010101", createdAt = now))
        }
        val zipFile = File(app.cacheDir, "backups/fm07_fail_restore.zip").apply { parentFile?.mkdirs() }
        vm.exportZipBackupToFile(outputFile = zipFile)

        // دیتابیس زنده فعلی که نباید هیچ تغییری کند
        clearDbTables()
        val liveImgBytes = createRealisticGoldWebp(seed = 777, width = 64, height = 64)
        val liveImgRef = ProductImageStorage.saveWebpBytesContentAddressed(app, liveImgBytes)
        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.customerDao().insertCustomer(CustomerEntity(name = "مشتری اصلی ۱", phone = "09123331111", createdAt = now))
                db.customerDao().insertCustomer(CustomerEntity(name = "مشتری اصلی ۲", phone = "09123332222", createdAt = now))
                db.inventoryDao().insertItem(
                    GoldItemEntity(barcode = "LIVE-PROTECTED", title = "طلای زنده", goldType = "GOLD_18K", weight = 7.5, netWeight = 7.5, imageUri = liveImgRef, status = GoldItemEntity.STATUS_AVAILABLE, createdAt = now)
                )
            }
        }

        val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
        vm.onBeforeRestoreDbCommitForTest = {
            throw IllegalStateException("Simulated DB write failure inside transaction")
        }
        val (ok, _) = runInspectedRestoreBlocking(inspected, replaceExisting = true)
        vm.onBeforeRestoreDbCommitForTest = null

        assertFalse("Injected failure must fail restore cleanly", ok)
        withContext(Dispatchers.IO) {
            val customers = db.customerDao().getAllCustomersList()
            val items = db.inventoryDao().getAllInventoryList()
            assertEquals("Existing 2 customers must remain untouched", 2, customers.size)
            assertEquals("Existing inventory item must remain untouched", 1, items.size)
            assertEquals("LIVE-PROTECTED", items.first().barcode)
        }
        assertNotNull("Live image must remain untouched", ProductImageStorage.resolveOriginalFile(app, liveImgRef))
        assertEquals(0, countLeftoverStagingDirs())
    }

    @Test
    fun t12_failureMode08_midStageCrashRecovery_andOrphanTempFileCleanup(): Unit = runBlocking {
        val now = 1_736_500_000_000L
        val validImgBytes = createRealisticGoldWebp(seed = 801, width = 64, height = 64)
        val orphanImgBytes = createRealisticGoldWebp(seed = 802, width = 64, height = 64)
        val validRef = ProductImageStorage.saveWebpBytesContentAddressed(app, validImgBytes)
        val orphanRef = ProductImageStorage.saveWebpBytesContentAddressed(app, orphanImgBytes)

        withContext(Dispatchers.IO) {
            db.inventoryDao().insertItem(
                GoldItemEntity(barcode = "VALID-REF", title = "کالای معتبر", goldType = "GOLD_18K", weight = 4.0, netWeight = 4.0, imageUri = validRef, status = GoldItemEntity.STATUS_AVAILABLE, createdAt = now)
            )
        }

        // شبیه‌سازی کرش وسط Restore: وجود فایل ژورنال نیمه‌کاره + پوشه Staging رهاشده + فایل‌های .tmp یتیم
        val stagingRoot = ProductImageStorage.getStagingRootDir(app)
        val orphanStageDir = File(stagingRoot, "restore_crashed_999").apply { mkdirs() }
        File(orphanStageDir, "backup.json").writeText("{}", StandardCharsets.UTF_8)
        val journalFile = File(stagingRoot, ProductImageStorage.RESTORE_JOURNAL_FILE)
        ProductImageStorage.writeRestoreJournal(
            context = app,
            operationId = "crashed_op_999",
            state = ProductImageStorage.JOURNAL_STATE_COMMITTING,
            addedCanonicalRefs = listOf(orphanRef),
            replaceExisting = true
        )

        val backupCacheDir = File(app.cacheDir, "backups").apply { mkdirs() }
        val orphanTmpExport = File(backupCacheDir, "export_json_crashed.tmp").apply { writeText("partial") }
        val orphanTmpImg = File(ProductImageStorage.getImagesDir(app), "img_crashed.tmp").apply { writeText("partial") }

        ProductImageStorage.recoverInterruptedOperations(app, db)

        assertFalse("Crash journal must be cleared after recovery", journalFile.exists())
        assertFalse("Orphan staging dir must be removed", orphanStageDir.exists())
        assertFalse("Orphan .tmp image must be removed", orphanTmpImg.exists())
        assertNull("Unreferenced crashed restore image must be cleaned up", ProductImageStorage.resolveOriginalFile(app, orphanRef))
        assertNotNull("Valid DB-referenced image must remain intact", ProductImageStorage.resolveOriginalFile(app, validRef))

        // پاک‌سازی فایل موقت کش بکاپ (شبیه‌سازی پاک‌سازی استاندارد)
        orphanTmpExport.delete()
        Unit
    }

    @Test
    fun t13_failureMode09_legacyBackups_outOfOrderLegacyJsonAndOldPrettyV5Zip() = runBlocking {
        val now = 1_736_600_000_000L

        // الف) فایل JSON قدیمی (نسخه ۲) که در آن آرایه invoices عمداً قبل از customers و customerCredits قرار گرفته است!
        val outOfOrderLegacyJson = File(app.cacheDir, "backups/fm09_legacy_v2_out_of_order.json").apply { parentFile?.mkdirs() }
        outOfOrderLegacyJson.writeText(
            """
            {
              "app": "Zarnegar",
              "backupType": "ZARNEGAR_FULL_BACKUP",
              "version": 2,
              "timestamp": $now,
              "createdAtShamsi": "1403/11/10",
              "invoices": [
                {
                  "id": 50,
                  "invoiceNumber": "LEG-INV-50",
                  "dateShamsi": "1403/11/10",
                  "timestamp": $now,
                  "customerId": 10,
                  "customerName": "مشتری قدیمی",
                  "customerPhone": "09125551234",
                  "itemTitle": "انگشتر قدیمی",
                  "goldType": "GOLD_18K",
                  "carat": 750,
                  "grossWeight": 4.0,
                  "netGoldWeight": 4.0,
                  "pricePerGram": 3500000,
                  "finalPrice": 15000000,
                  "paymentMethod": "POS",
                  "paidAmount": 15000000,
                  "remainingAmount": 0,
                  "isSettled": true,
                  "appliedCreditId": 77,
                  "appliedCreditAmount": 2000000,
                  "invoiceType": "SELL"
                }
              ],
              "customerCredits": [
                {
                  "id": 77,
                  "customerId": 10,
                  "customerName": "مشتری قدیمی",
                  "customerPhone": "09125551234",
                  "originalAmount": 2000000,
                  "usedAmount": 2000000,
                  "status": "CONSUMED",
                  "consumedInvoiceId": 50,
                  "consumedInvoiceNumber": "LEG-INV-50",
                  "creditKind": "FIXED_TOMAN",
                  "createdAt": $now
                }
              ],
              "inventory": [
                {
                  "id": 20,
                  "parentId": 19,
                  "barcode": "LEG-CHILD",
                  "title": "فرزند قدیمی",
                  "goldType": "GOLD_MELTED",
                  "weight": 5.0,
                  "netWeight": 5.0,
                  "status": "AVAILABLE",
                  "createdAt": $now
                },
                {
                  "id": 19,
                  "parentId": 0,
                  "barcode": "LEG-PARENT",
                  "title": "والد قدیمی",
                  "goldType": "GOLD_MELTED",
                  "weight": 10.0,
                  "netWeight": 10.0,
                  "status": "AVAILABLE",
                  "createdAt": $now
                }
              ],
              "customers": [
                {
                  "id": 10,
                  "name": "مشتری قدیمی",
                  "phone": "09125551234",
                  "createdAt": $now,
                  "totalPurchasesCount": 1,
                  "totalPurchasesAmount": 15000000
                }
              ]
            }
            """.trimIndent(),
            StandardCharsets.UTF_8
        )

        val inspLegacy = ZipBackupManager.inspectBackupFile(app, outOfOrderLegacyJson).getOrThrow()
        assertTrue("Legacy JSON must be recognized as LegacyJsonBackup", inspLegacy is ZipBackupManager.InspectedBackup.LegacyJsonBackup)
        val (okLeg, msgLeg) = runInspectedRestoreBlocking(inspLegacy, replaceExisting = true)
        assertTrue("Out-of-order legacy v2 JSON restore must succeed: $msgLeg", okLeg)

        withContext(Dispatchers.IO) {
            val cust = db.customerDao().getAllCustomersList().single()
            val inv = db.salesInvoiceDao().getAllInvoicesList().single()
            val cr = db.customerCreditDao().getAllCreditsList().single()
            val parent = db.inventoryDao().getAllInventoryList().first { it.barcode == "LEG-PARENT" }
            val child = db.inventoryDao().getAllInventoryList().first { it.barcode == "LEG-CHILD" }

            assertEquals("Customer FK must remap even when invoices preceded customers", cust.id, inv.customerId)
            assertEquals("Credit FK must remap even when invoices preceded credits", cr.id, inv.appliedCreditId)
            assertEquals("Credit consumedInvoiceId must remap to restored invoice", inv.id, cr.consumedInvoiceId)
            assertEquals("Child parentId must remap even when child preceded parent", parent.id, child.parentId)
        }

        // ب) فایل ZIP قدیمی v5 ساخته‌شده با pretty-printed Legacy DOM JSON
        val legacyDomStr = DataBackupManager.createBackupJsonLegacyDomForTest(
            customers = listOf(CustomerEntity(id = 1, name = "مشتری وی۵", phone = "09126661122", createdAt = now)),
            invoices = listOf(
                SalesInvoiceEntity(
                    id = 1, invoiceNumber = "OLD-V5-1", dateShamsi = "1404/01/01", timestamp = now,
                    customerId = 1, customerName = "مشتری وی۵", customerPhone = "09126661122",
                    itemTitle = "سکه تمام", goldType = "COIN", carat = 900, grossWeight = 8.13, netGoldWeight = 8.13,
                    pricePerGram = 50_000_000L, finalPrice = 50_000_000L, paymentMethod = "POS",
                    paidAmount = 50_000_000L, remainingAmount = 0L, isSettled = true
                )
            ),
            inventory = emptyList()
        )
        val prettyBytes = legacyDomStr.toByteArray(StandardCharsets.UTF_8)
        val manifestBytes = JSONObject().apply {
            put("format", ZipBackupManager.FORMAT_IDENTIFIER)
            put("formatVersion", 5)
            put("backupJsonVersion", 5)
            put("createdAtShamsi", "1404/01/01")
            put("timestamp", now)
            put(
                "backupJson",
                JSONObject().apply {
                    put("path", ZipBackupManager.ENTRY_BACKUP_JSON)
                    put("size", prettyBytes.size.toLong())
                    put("sha256", sha256Hex(prettyBytes))
                }
            )
            put("imagesCount", 0)
            put("images", JSONArray())
        }.toString(2).toByteArray(StandardCharsets.UTF_8)

        val oldPrettyZip = File(app.cacheDir, "backups/fm09_old_pretty_v5.zip").apply { parentFile?.mkdirs() }
        ZipOutputStream(BufferedOutputStream(FileOutputStream(oldPrettyZip))).use { zos ->
            zos.putNextEntry(ZipEntry(ZipBackupManager.ENTRY_MANIFEST_JSON))
            zos.write(manifestBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry(ZipBackupManager.ENTRY_BACKUP_JSON))
            zos.write(prettyBytes)
            zos.closeEntry()
        }

        val inspOldV5 = ZipBackupManager.inspectBackupFile(app, oldPrettyZip).getOrThrow()
        val (okV5, msgV5) = runInspectedRestoreBlocking(inspOldV5, replaceExisting = true)
        assertTrue("Old pretty-printed v5 ZIP restore must succeed: $msgV5", okV5)
        withContext(Dispatchers.IO) {
            assertEquals("OLD-V5-1", db.salesInvoiceDao().getAllInvoicesList().single().invoiceNumber)
        }
    }

    @Test
    fun t14_failureMode10_preventUnrestorableExport_symmetricLimitsEnforcement() = runBlocking {
        // ساخت داده‌ای با حدود ۱۲۰ رکورد (~۸۰ کیلوبایت JSON)
        val spec = ScaleSpec("fm10_limits", 30, 60, 20, 10, 5, 5, 4, 1)
        populateRealisticScaleDataset(spec)

        // اول بدون محدودیت یک ZIP سالم می‌سازیم تا تقارن خطا در Inspect را هم بسنجیم
        val fullZip = File(app.cacheDir, "backups/fm10_full.zip").apply { parentFile?.mkdirs() }
        val fullRes = vm.exportZipBackupToFile(outputFile = fullZip)
        assertTrue("Full JSON should exceed 30KB for this test", fullRes.manifest.backupJsonSize > 30_000L)

        // الف) اعمال سقف حجم JSON (20KB) -> هر دو Export و Inspect باید متقارن رد شوند
        ZipBackupManager.maxJsonEntryBytesOverrideForTest = 20_000L
        val blockedSizeZip = File(app.cacheDir, "backups/fm10_blocked_size.zip")
        var exportSizeBlocked = false
        try {
            vm.exportZipBackupToFile(outputFile = blockedSizeZip)
        } catch (_: IllegalStateException) {
            exportSizeBlocked = true
        }
        assertTrue("Export must refuse creating JSON above maxJsonEntryBytes", exportSizeBlocked)
        assertFalse("Blocked export must not leave ZIP file", blockedSizeZip.exists())
        assertEquals(0, countLeftoverBackupTmpFiles())

        val inspectSizeRes = ZipBackupManager.inspectBackupFile(app, fullZip)
        assertTrue("Inspect must symmetrically reject JSON above maxJsonEntryBytes", inspectSizeRes.isFailure)
        assertEquals(0, countLeftoverStagingDirs())
        ZipBackupManager.maxJsonEntryBytesOverrideForTest = null

        // ب) اعمال سقف تعداد کل رکوردها (50 رکورد در برابر 125 رکورد واقعی) -> هر دو Export و Inspect باید متقارن رد شوند
        ZipBackupManager.maxTotalRecordsOverrideForTest = 50
        val blockedCountZip = File(app.cacheDir, "backups/fm10_blocked_count.zip")
        var exportCountBlocked = false
        try {
            vm.exportZipBackupToFile(outputFile = blockedCountZip)
        } catch (_: IllegalStateException) {
            exportCountBlocked = true
        }
        assertTrue("Export must refuse creating backup above maxTotalRecords", exportCountBlocked)
        assertFalse("Blocked export must not leave ZIP file", blockedCountZip.exists())

        val inspectCountRes = ZipBackupManager.inspectBackupFile(app, fullZip)
        assertTrue("Inspect must symmetrically reject backup above maxTotalRecords", inspectCountRes.isFailure)
        assertEquals(0, countLeftoverStagingDirs())
    }

    @Test
    fun t15_failureMode11_repeatedExportInspectRestoreCycles_stableHeapAndZeroLeaks() = runBlocking {
        val spec = ScaleSpec("fm11_cycles", 300, 1_000, 200, 200, 100, 100, 4, 1)
        populateRealisticScaleDataset(spec)

        val retainedPerCycle = mutableListOf<Double>()
        val zipFile = File(app.cacheDir, "backups/fm11_cycle.zip").apply { parentFile?.mkdirs() }

        for (cycle in 1..5) {
            vm.exportZipBackupToFile(outputFile = zipFile)
            val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
            val (ok, msg) = runInspectedRestoreBlocking(inspected, replaceExisting = true)
            assertTrue("Cycle $cycle restore must succeed: $msg", ok)

            assertEquals("Zero staging leftovers after cycle $cycle", 0, countLeftoverStagingDirs())
            assertEquals("Zero .tmp leftovers after cycle $cycle", 0, countLeftoverBackupTmpFiles())
            withContext(Dispatchers.IO) {
                assertEquals(1_000, db.salesInvoiceDao().getInvoicesCount())
            }
            retainedPerCycle.add(measureRetainedHeapMb())
        }

        val firstCycleMb = retainedPerCycle.first()
        val lastCycleMb = retainedPerCycle.last()
        val driftMb = lastCycleMb - firstCycleMb
        println(
            "PERF03_REPEATED_CYCLES | cycles=5 | retainedMB=${retainedPerCycle.joinToString(",") { fmt(it) }} | drift=${fmt(driftMb)} MB | stagingLeftovers=0 | tmpLeftovers=0"
        )
        assertTrue(
            "Retained heap across 5 repeated cycles should stay bounded (drift=${fmt(driftMb)} MB)",
            driftMb < 80.0
        )
    }
}
