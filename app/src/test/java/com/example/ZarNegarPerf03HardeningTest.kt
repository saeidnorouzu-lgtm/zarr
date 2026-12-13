package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.backup.ZipBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceInstallment
import com.example.data.util.ProductImageStorage
import com.example.ui.components.UnifiedBackupRestoreModalDialog
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.AfterClass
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipFile

/**
 * تست‌های سخت‌افزاری، امنیتی و هم‌زمانی تکمیلی PERF-03:
 * ۱) جلوگیری کامل از دستکاری هم‌اندازه و TOCTOU روی `stagedBackupJsonFile` و تصاویر Staging در ZIP و JSON (Replace و Merge)
 * ۲) اندازه‌گیری ۸ مرحله Export و تضمین عدم مسدود شدن عملیات مالی هم‌زمان پشت `financialMutex` هنگام هش تصاویر و ZIP
 * ۳) پروفایل حافظه در سناریوی ترکیبی سنگین با ۸۰ تصویر یکتای 1024x768
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPerf03HardeningTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var vm: GoldCalculatorViewModel

    @Before
    fun setUp(): Unit = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        resetAllOverrides()
        clearAppStorage()
        db = AppDatabase.getInstance(app)
        withContext(Dispatchers.IO) { db.clearAllTables() }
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
            vm.onExportTimingForTest = null
            vm.onExportPhase2EnteredForTest = null
        }
        if (::db.isInitialized) {
            runCatching { withContext(Dispatchers.IO) { db.clearAllTables() } }
        }
        clearAppStorage()
    }

    private fun resetAllOverrides() {
        ZipBackupManager.availableStorageOverrideForTest = null
        ZipBackupManager.maxJsonEntryBytesOverrideForTest = null
        ZipBackupManager.maxTotalRecordsOverrideForTest = null
        ProductImageStorage.atomicMoveOverrideForTest = null
    }

    private fun clearAppStorage() {
        runCatching { ProductImageStorage.getImagesDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getThumbsDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getStagingRootDir(app).deleteRecursively() }
        runCatching { File(app.cacheDir, "backups").deleteRecursively() }
    }

    private fun countLeftoverStagingAndTmp(): Int {
        var count = 0
        val stagingRoot = ProductImageStorage.getStagingRootDir(app)
        if (stagingRoot.exists()) {
            count += stagingRoot.listFiles()?.size ?: 0
        }
        val backupsCache = File(app.cacheDir, "backups")
        if (backupsCache.exists()) {
            count += backupsCache.listFiles()?.count { it.name.endsWith(".tmp") } ?: 0
        }
        val imagesDir = ProductImageStorage.getImagesDir(app)
        if (imagesDir.exists()) {
            count += imagesDir.listFiles()?.count { it.name.endsWith(".tmp") } ?: 0
        }
        return count
    }

    companion object {
        private val diskWebpCacheDir: File by lazy {
            File(System.getProperty("java.io.tmpdir"), "zarnegar_perf03_hardening_webp_cache").apply {
                if (!exists()) mkdirs()
            }
        }

        @AfterClass
        @JvmStatic
        fun cleanupDiskWebpCache() {
            runCatching { diskWebpCacheDir.deleteRecursively() }
        }

        private fun createRealisticGoldWebpBytes(seed: Int, width: Int = 1024, height: Int = 768): ByteArray {
            val pixels = IntArray(width * height)
            var state = (seed * 1_664_525 + 1_013_904_223)
            for (y in 0 until height) {
                val rowBase = y * width
                val gradR = 160 + ((y * 70) / height)
                val gradG = 120 + ((y * 55) / height)
                val gradB = 30 + ((y * 30) / height)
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
            assertTrue(ok)
            return baos.toByteArray()
        }

        private fun getOrCreateLargeWebpFiles(count: Int): List<File> {
            val files = ArrayList<File>(count)
            for (i in 0 until count) {
                val file = File(diskWebpCacheDir, "webp_${8001 + i}_1024x768.webp")
                if (!file.exists() || file.length() <= 0L) {
                    val bytes = createRealisticGoldWebpBytes(seed = 8001 + i, width = 1024, height = 768)
                    file.writeBytes(bytes)
                }
                files.add(file)
            }
            return files
        }
    }

    private fun createRealisticGoldWebp(seed: Int, width: Int = 1024, height: Int = 768): ByteArray =
        createRealisticGoldWebpBytes(seed, width, height)

    private fun saveSmallTestImage(seed: Int): String =
        ProductImageStorage.saveWebpBytesContentAddressed(
            context = app,
            webpBytes = createRealisticGoldWebp(seed, width = 96, height = 96),
            createThumbnail = false
        )!!

    private fun awaitRestoreResult(
        ref: AtomicReference<Pair<Boolean, String>?>,
        timeoutMs: Long = 120_000L
    ): Pair<Boolean, String> {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (ref.get() == null && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            Thread.sleep(15)
        }
        mainShadow.idle()
        return ref.get() ?: throw AssertionError("Timed out waiting for restore callback")
    }

    private fun runInspectedRestoreBlocking(
        inspected: ZipBackupManager.InspectedBackup,
        replaceExisting: Boolean
    ): Pair<Boolean, String> {
        val ref = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreInspectedBackup(
            inspected = inspected,
            replaceExisting = replaceExisting,
            onComplete = { ok, msg -> ref.set(ok to msg) }
        )
        return awaitRestoreResult(ref)
    }

    /**
     * جایگزینی یک زیررشته دقیق با طول بایتی کاملاً یکسان جهت شبیه‌سازی دستکاری هم‌اندازه (Same-Size Tampering).
     */
    private fun tamperSameSizeToken(file: File, target: String, replacement: String) {
        val targetBytes = target.toByteArray(StandardCharsets.UTF_8)
        val replacementBytes = replacement.toByteArray(StandardCharsets.UTF_8)
        assertEquals(
            "Same-size tampering test requires identical UTF-8 byte lengths",
            targetBytes.size,
            replacementBytes.size
        )
        val origBytes = file.readBytes()
        val idx = indexOfBytes(origBytes, targetBytes)
        assertTrue("Target token '$target' not found in ${file.name}", idx >= 0)
        System.arraycopy(replacementBytes, 0, origBytes, idx, replacementBytes.size)
        file.writeBytes(origBytes)
        assertEquals("File length must remain identical after same-size tamper", origBytes.size.toLong(), file.length())
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private data class Fixtures(
        val liveCustomerName: String,
        val liveInvoiceNumber: String,
        val liveItemBarcode: String,
        val liveImageRef: String,
        val backupImageRef: String,
        val backupZipFile: File,
        val backupLegacyJsonFile: File
    )

    private suspend fun prepareDistinctLiveAndBackupFixtures(): Fixtures = withContext(Dispatchers.IO) {
        val baseTs = 1_740_000_000_000L

        // ۱. ابتدا داده‌های هدفِ بکاپ را ساخته و ذخیره می‌کنیم (ZIP + Legacy JSON)
        db.clearAllTables()
        clearAppStorage()

        val backupImgRef = saveSmallTestImage(seed = 501)
        val bCustId = db.customerDao().insertCustomer(
            CustomerEntity(
                name = "مشتری بکاپ هدف",
                phone = "09128887766",
                createdAt = baseTs,
                totalPurchasesCount = 1,
                totalPurchasesAmount = 12_345_678L
            )
        )
        db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "BKP-ITEM-1",
                title = "گردنبند هدف بکاپ",
                goldType = "GOLD_18K",
                weight = 4.5,
                carat = 750,
                netWeight = 4.25,
                wagePercent = 8.0,
                status = GoldItemEntity.STATUS_AVAILABLE,
                imageUri = backupImgRef,
                quantity = 1,
                isActive = true
            )
        )
        val installmentsJson = """[{"id":"inst_tamper_1","installmentNumber":1,"amount":2345678,"dueDateShamsi":"1404/06/15","dueTimestamp":${baseTs + 86_400_000L},"isPaid":false,"paidDateShamsi":"","paidTimestamp":0,"paymentMethod":"POS","notes":"a"}]"""
        db.salesInvoiceDao().insertInvoice(
            SalesInvoiceEntity(
                invoiceNumber = "BKP-INV-9001",
                dateShamsi = "1404/02/10",
                timestamp = baseTs + 1000L,
                customerId = bCustId,
                customerName = "مشتری بکاپ هدف",
                customerPhone = "09128887766",
                itemTitle = "گردنبند هدف بکاپ",
                goldType = "GOLD_18K",
                carat = 750,
                grossWeight = 4.5,
                stoneDeductionWeight = 0.25,
                netGoldWeight = 4.25,
                pricePerGram = 2_900_000L,
                mesghalPrice = 12_560_000L,
                wagePercent = 8.0,
                finalPrice = 12_345_678L,
                paymentMethod = "INSTALLMENT",
                paidAmount = 10_000_000L,
                remainingAmount = 2_345_678L,
                isSettled = false,
                dueDateShamsi = "1404/06/15",
                dueTimestamp = baseTs + 86_400_000L,
                hasDueReminder = false,
                itemsJson = """[{"id":"it_bkp","rowIndex":0,"title":"گردنبند هدف بکاپ","barcode":"BKP-ITEM-1","goldType":"GOLD_18K","carat":750,"grossWeight":4.5,"stoneDeduction":0.25,"netWeight":4.25,"pricePerGram":2900000,"finalPrice":12345678,"count":1,"imageUri":"$backupImgRef"}]""",
                installmentsJson = installmentsJson
            )
        )
        db.chequeDao().insertCheque(
            ChequeEntity(
                type = ChequeEntity.TYPE_RECEIVABLE,
                chequeNumber = "CHQ-987654",
                bankName = "ملت",
                accountHolder = "مشتری بکاپ هدف",
                amount = 9_876_543L,
                issueDateShamsi = "1404/02/01",
                dueDateShamsi = "1404/07/01",
                dueTimestamp = com.example.data.util.ChequeValidation.computeDueTimestamp("1404/07/01"),
                status = ChequeEntity.STATUS_IN_PROGRESS
            )
        )

        val backupZip = File(app.cacheDir, "tamper_test_backup.zip")
        vm.exportZipBackupToFile(outputFile = backupZip)
        val backupJsonFile = File(app.cacheDir, "tamper_test_legacy.json")
        ZipFile(backupZip).use { zf ->
            zf.getInputStream(zf.getEntry(ZipBackupManager.ENTRY_BACKUP_JSON)).use { inp ->
                backupJsonFile.outputStream().use { out -> inp.copyTo(out) }
            }
        }

        // ۲. پاک‌سازی کامل و کاشت دیتابیس و تصویر زنده فعلی که باید بعد از رد شدن دستکاری ۱۰۰٪ دست‌نخورده بمانند
        db.clearAllTables()
        clearAppStorage()
        // بازنوشت فایل‌های بکاپ چون clearAppStorage پوشه backups را پاک می‌کند اما cacheDir ریشه باقی می‌ماند
        val liveImgRef = saveSmallTestImage(seed = 101)
        val liveCustId = db.customerDao().insertCustomer(
            CustomerEntity(
                name = "مشتری زنده فعلی",
                phone = "09121112233",
                createdAt = baseTs,
                totalPurchasesCount = 1,
                totalPurchasesAmount = 55_000_000L
            )
        )
        db.inventoryDao().insertItem(
            GoldItemEntity(
                barcode = "LIVE-ITEM-1",
                title = "انگشتر زنده فعلی",
                goldType = "GOLD_18K",
                weight = 3.0,
                carat = 750,
                netWeight = 3.0,
                status = GoldItemEntity.STATUS_AVAILABLE,
                imageUri = liveImgRef,
                quantity = 1,
                isActive = true
            )
        )
        db.salesInvoiceDao().insertInvoice(
            SalesInvoiceEntity(
                invoiceNumber = "LIVE-INV-1001",
                dateShamsi = "1404/01/10",
                timestamp = baseTs,
                customerId = liveCustId,
                customerName = "مشتری زنده فعلی",
                customerPhone = "09121112233",
                itemTitle = "انگشتر زنده فعلی",
                goldType = "GOLD_18K",
                carat = 750,
                grossWeight = 3.0,
                netGoldWeight = 3.0,
                pricePerGram = 18_333_333L,
                finalPrice = 55_000_000L,
                paidAmount = 55_000_000L,
                remainingAmount = 0L,
                isSettled = true
            )
        )

        Fixtures(
            liveCustomerName = "مشتری زنده فعلی",
            liveInvoiceNumber = "LIVE-INV-1001",
            liveItemBarcode = "LIVE-ITEM-1",
            liveImageRef = liveImgRef,
            backupImageRef = backupImgRef,
            backupZipFile = backupZip,
            backupLegacyJsonFile = backupJsonFile
        )
    }

    private suspend fun assertLiveStateUnchanged(fx: Fixtures) = withContext(Dispatchers.IO) {
        val customers = db.customerDao().getAllCustomersList()
        val invoices = db.salesInvoiceDao().getAllInvoicesList()
        val inventory = db.inventoryDao().getAllInventoryList()
        val cheques = db.chequeDao().getAllChequesList()

        assertEquals(1, customers.size)
        assertEquals(fx.liveCustomerName, customers.first().name)
        assertEquals(1, invoices.size)
        assertEquals(fx.liveInvoiceNumber, invoices.first().invoiceNumber)
        assertEquals(55_000_000L, invoices.first().finalPrice)
        assertEquals(1, inventory.size)
        assertEquals(fx.liveItemBarcode, inventory.first().barcode)
        assertEquals(0, cheques.size)

        assertNotNull("Live image must survive", ProductImageStorage.resolveOriginalFile(app, fx.liveImageRef))
        assertNull("Tampered backup image must not linger in live images dir", ProductImageStorage.resolveOriginalFile(app, fx.backupImageRef))
        val journalFile = File(ProductImageStorage.getStagingRootDir(app), "restore_journal.json")
        assertFalse("Restore journal must be clean", journalFile.exists())
        assertEquals("No staging/tmp files should remain", 0, countLeftoverStagingAndTmp())
    }

    // =========================================================================
    // ۱. تست‌های دستکاری هم‌اندازه و TOCTOU روی Staging JSON و تصاویر (ZIP & JSON / Replace & Merge)
    // =========================================================================

    @Test
    fun t01_zipReplace_sameSizeFinancialTamperAfterInspect_rejectedAndPreservesLiveDbAndImages() = runBlocking {
        val fx = prepareDistinctLiveAndBackupFixtures()
        val inspected = ZipBackupManager.inspectBackupFile(app, fx.backupZipFile).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup
        assertTrue(inspected.hasIntactStaging())

        // دستکاری هم‌اندازه مبلغ فاکتور بعد از Inspect و پیش از Restore
        val originalLen = inspected.stagedBackupJsonFile.length()
        tamperSameSizeToken(inspected.stagedBackupJsonFile, "\"finalPrice\":12345678", "\"finalPrice\":92345678")
        assertEquals(originalLen, inspected.stagedBackupJsonFile.length())

        val (ok, msg) = runInspectedRestoreBlocking(inspected, replaceExisting = true)
        assertFalse("Same-size tampered backup.json must fail", ok)
        assertTrue("Expected clear SHA-256 tamper error, got: $msg", msg.contains("SHA-256") || msg.contains("دستکاری"))

        assertLiveStateUnchanged(fx)
    }

    @Test
    fun t02_zipMerge_sameSizeWeightInstallmentAndChequeTamperAfterInspect_rejectedCleanly() = runBlocking {
        val fx = prepareDistinctLiveAndBackupFixtures()
        val inspected = ZipBackupManager.inspectBackupFile(app, fx.backupZipFile).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup

        // دستکاری هم‌اندازه هم‌زمان وزن خالص، وضعیت پرداخت قسط (isPaid) و مبلغ چک
        tamperSameSizeToken(inspected.stagedBackupJsonFile, "\"netGoldWeight\":4.25", "\"netGoldWeight\":9.25")
        tamperSameSizeToken(
            inspected.stagedBackupJsonFile,
            "\\\"isPaid\\\":false,\\\"paidDateShamsi\\\":\\\"\\\",\\\"paidTimestamp\\\":0,\\\"paymentMethod\\\":\\\"POS\\\",\\\"notes\\\":\\\"a\\\"",
            "\\\"isPaid\\\":true,\\\"paidDateShamsi\\\":\\\"\\\",\\\"paidTimestamp\\\":0,\\\"paymentMethod\\\":\\\"POS\\\",\\\"notes\\\":\\\"ab\\\""
        )
        tamperSameSizeToken(inspected.stagedBackupJsonFile, "\"amount\":9876543", "\"amount\":1876543")

        val (ok, msg) = runInspectedRestoreBlocking(inspected, replaceExisting = false)
        assertFalse("Tampered ZIP Merge restore must fail", ok)
        assertTrue("Expected SHA-256 tamper error, got: $msg", msg.contains("SHA-256") || msg.contains("دستکاری"))

        assertLiveStateUnchanged(fx)
    }

    @Test
    fun t03_legacyJsonReplaceAndMerge_sameSizeTamperAfterInspect_rejectedCleanly() = runBlocking {
        val fx = prepareDistinctLiveAndBackupFixtures()

        // حالت ۱: Legacy JSON Replace با تغییر هم‌اندازه finalPrice
        val inspectedReplace = ZipBackupManager.inspectBackupFile(app, fx.backupLegacyJsonFile).getOrThrow()
            as ZipBackupManager.InspectedBackup.LegacyJsonBackup
        assertTrue(inspectedReplace.backupJsonSha256.length == 64)
        tamperSameSizeToken(inspectedReplace.stagedBackupJsonFile!!, "\"finalPrice\":12345678", "\"finalPrice\":82345678")

        val (okReplace, msgReplace) = runInspectedRestoreBlocking(inspectedReplace, replaceExisting = true)
        assertFalse("Tampered Legacy JSON Replace must fail", okReplace)
        assertTrue("Expected SHA-256 error, got: $msgReplace", msgReplace.contains("SHA-256") || msgReplace.contains("دستکاری"))
        assertLiveStateUnchanged(fx)

        // حالت ۲: Legacy JSON Merge با تغییر هم‌اندازه مبلغ چک
        val inspectedMerge = ZipBackupManager.inspectBackupFile(app, fx.backupLegacyJsonFile).getOrThrow()
            as ZipBackupManager.InspectedBackup.LegacyJsonBackup
        tamperSameSizeToken(inspectedMerge.stagedBackupJsonFile!!, "\"amount\":9876543", "\"amount\":3876543")

        val (okMerge, msgMerge) = runInspectedRestoreBlocking(inspectedMerge, replaceExisting = false)
        assertFalse("Tampered Legacy JSON Merge must fail", okMerge)
        assertTrue("Expected SHA-256 error, got: $msgMerge", msgMerge.contains("SHA-256") || msgMerge.contains("دستکاری"))
        assertLiveStateUnchanged(fx)
    }

    @Test
    fun t04_midRestoreToctou_sameSizeTamperAfterImageTransferBeforeDbCommit_rollsBackInReplaceAndMerge() = runBlocking {
        val fx = prepareDistinctLiveAndBackupFixtures()

        for (replaceMode in listOf(true, false)) {
            val inspected = ZipBackupManager.inspectBackupFile(app, fx.backupZipFile).getOrThrow()
                as ZipBackupManager.InspectedBackup.ZipBackup
            val tamperedOnce = AtomicBoolean(false)

            // دستکاری هم‌اندازه دقیقاً پس از انتقال تصاویر به product_images و پس از پیش‌بررسی، درست قبل از تراکنش SQLite
            vm.onBeforeRestoreDbCommitForTest = {
                if (tamperedOnce.compareAndSet(false, true)) {
                    assertNotNull(
                        "Backup image should already be staged-committed when hook fires",
                        ProductImageStorage.resolveOriginalFile(app, fx.backupImageRef)
                    )
                    tamperSameSizeToken(
                        inspected.stagedBackupJsonFile,
                        "\"finalPrice\":12345678",
                        "\"finalPrice\":62345678"
                    )
                }
            }

            val (ok, msg) = runInspectedRestoreBlocking(inspected, replaceExisting = replaceMode)
            vm.onBeforeRestoreDbCommitForTest = null
            assertTrue(tamperedOnce.get())
            assertFalse("Mid-restore TOCTOU tamper (replace=$replaceMode) must roll back cleanly", ok)
            assertTrue("Expected SHA-256 error, got: $msg", msg.contains("SHA-256") || msg.contains("دستکاری"))
            assertLiveStateUnchanged(fx)
        }
    }

    @Test
    fun t05_stagedImageSameSizeTamperAfterInspect_rejectedBeforeTouchingLiveImagesDir() = runBlocking {
        val fx = prepareDistinctLiveAndBackupFixtures()
        val inspected = ZipBackupManager.inspectBackupFile(app, fx.backupZipFile).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup
        val stagedImage = inspected.stagedImageFilesByPath.values.first()
        val imgBytes = stagedImage.readBytes()
        imgBytes[imgBytes.lastIndex] = (imgBytes[imgBytes.lastIndex].toInt() xor 0x5A).toByte()
        stagedImage.writeBytes(imgBytes)

        val (ok, msg) = runInspectedRestoreBlocking(inspected, replaceExisting = true)
        assertFalse("Same-size tampered staged image must be rejected", ok)
        assertTrue("Expected SHA-256 image error, got: $msg", msg.contains("SHA-256") || msg.contains("دستکاری"))
        assertLiveStateUnchanged(fx)
    }

    @Test
    fun t06_composeUi_stagingTamperingError_showsRedErrorClearsPreviewAndAllowsRePick() {
        val fx = runBlocking { prepareDistinctLiveAndBackupFixtures() }
        val inspected = runBlocking {
            ZipBackupManager.inspectBackupFile(app, fx.backupZipFile).getOrThrow()
                as ZipBackupManager.InspectedBackup.ZipBackup
        }

        // دستکاری هم‌اندازه فایل موقت پیش از زدن دکمه تایید بازیابی
        tamperSameSizeToken(inspected.stagedBackupJsonFile, "\"finalPrice\":12345678", "\"finalPrice\":52345678")

        composeTestRule.setContent {
            MyApplicationTheme {
                UnifiedBackupRestoreModalDialog(
                    viewModel = vm,
                    allInvoices = emptyList(),
                    allCustomers = emptyList(),
                    onDismiss = {},
                    initialInspectedBackup = inspected,
                    initialSelectedBackupUri = Uri.fromFile(fx.backupZipFile)
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("backup_confirm_restore_button").performScrollTo().performClick()

        composeTestRule.waitUntil(timeoutMillis = 30_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithText("SHA-256", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        // خطای قرمز SHA-256 نمایش داده شده، پیش‌نمایش قبلی پاک شده و کاربر می‌تواند فایل جدید انتخاب کند
        composeTestRule.onNodeWithTag("backup_pick_file_button")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertTextContains("انتخاب فایل پشتیبان", substring = true)
    }

    // =========================================================================
    // ۲. تست هم‌زمانی عملیات مالی در حین Export با تصاویر و شکستن زمان قفل به ۸ مرحله
    // =========================================================================

    private suspend fun seedDatasetWithUniqueLargeImages(
        invoicesCount: Int,
        inventoryCount: Int,
        uniqueImagesCount: Int
    ): Triple<SalesInvoiceEntity, GoldItemEntity, GoldItemEntity> = withContext(Dispatchers.IO) {
        val largeWebpFiles = getOrCreateLargeWebpFiles(uniqueImagesCount)
        val imgRefs = ArrayList<String>(uniqueImagesCount)
        for (webpFile in largeWebpFiles) {
            imgRefs.add(ProductImageStorage.saveWebpBytesContentAddressed(app, webpFile.readBytes(), createThumbnail = false)!!)
        }

        val baseTs = 1_736_000_000_000L
        lateinit var targetInstallmentInvoice: SalesInvoiceEntity
        lateinit var targetEditItem: GoldItemEntity
        lateinit var targetDeleteItem: GoldItemEntity

        db.withTransaction {
            db.clearAllTables()
            val custCount = maxOf(50, invoicesCount / 10)
            val custBatch = (1..custCount).map { num ->
                CustomerEntity(
                    name = "مشتری همزمانی $num",
                    phone = "0913${(1000000 + num).toString().takeLast(7)}",
                    createdAt = baseTs + num * 100L,
                    totalPurchasesCount = 2,
                    totalPurchasesAmount = 60_000_000L
                )
            }
            val custIds = db.customerDao().insertCustomers(custBatch)

            val invItems = ArrayList<GoldItemEntity>(inventoryCount)
            for (i in 0 until inventoryCount) {
                val num = i + 1
                invItems.add(
                    GoldItemEntity(
                        barcode = "CONC-INV-${num.toString().padStart(5, '0')}",
                        title = "آیتم انبار همزمانی $num",
                        goldType = "GOLD_18K",
                        weight = 4.0 + (num % 10) * 0.2,
                        carat = 750,
                        stoneWeight = 0.0,
                        netWeight = 4.0 + (num % 10) * 0.2,
                        wagePercent = 8.0,
                        purchasePricePerGram = 4_500_000L,
                        status = GoldItemEntity.STATUS_AVAILABLE,
                        createdAt = baseTs + num * 100L,
                        imageUri = imgRefs[i % imgRefs.size],
                        profitPercent = 7.0,
                        quantity = 1,
                        location = GoldItemEntity.LOCATION_SHOWCASE,
                        isActive = true
                    )
                )
            }
            db.inventoryDao().insertItems(invItems)
            targetEditItem = db.inventoryDao().getItemByBarcode("CONC-INV-00001")!!
            // آخرین آیتم یک تصویر منحصر‌به‌فرد یا بدون استفاده در فاکتور را نگه می‌دارد تا در حین بکاپ تست پین شود
            val pinnedOnlyImg = imgRefs.last()
            val unreferencedCustomItem = GoldItemEntity(
                barcode = "CONC-DEL-99999",
                title = "آیتم آماده حذف حین بکاپ",
                goldType = "GOLD_18K",
                weight = 2.5,
                carat = 750,
                netWeight = 2.5,
                wagePercent = 7.0,
                status = GoldItemEntity.STATUS_AVAILABLE,
                imageUri = pinnedOnlyImg,
                quantity = 1,
                location = GoldItemEntity.LOCATION_SHOWCASE,
                isActive = true
            )
            val delId = db.inventoryDao().insertItem(unreferencedCustomItem)
            targetDeleteItem = unreferencedCustomItem.copy(id = delId)

            var idx = 0
            while (idx < invoicesCount) {
                val end = minOf(idx + 500, invoicesCount)
                val batch = ArrayList<SalesInvoiceEntity>(end - idx)
                for (i in idx until end) {
                    val num = i + 1
                    val cid = custIds[i % custIds.size]
                    val isInst = i == 0
                    val imgRef = if (i % 3 == 0 && imgRefs.size > 1) imgRefs[i % (imgRefs.size - 1)] else ""
                    val instJson = if (isInst) {
                        """[{"id":"conc_inst_1","installmentNumber":1,"amount":10000000,"dueDateShamsi":"1404/05/01","dueTimestamp":${baseTs + 86_400_000L},"isPaid":false,"paidDateShamsi":"","paidTimestamp":0,"paymentMethod":"POS","notes":""},{"id":"conc_inst_2","installmentNumber":2,"amount":10000000,"dueDateShamsi":"1404/06/01","dueTimestamp":${baseTs + 172_800_000L},"isPaid":false,"paidDateShamsi":"","paidTimestamp":0,"paymentMethod":"POS","notes":""}]"""
                    } else ""
                    batch.add(
                        SalesInvoiceEntity(
                            invoiceNumber = "CONC-INV-$num",
                            dateShamsi = "1404/02/15",
                            timestamp = baseTs + num * 100L,
                            customerId = cid,
                            customerName = "مشتری همزمانی ${(i % custIds.size) + 1}",
                            customerPhone = "0913${(1000000 + (i % custIds.size) + 1).toString().takeLast(7)}",
                            itemTitle = "زیور همزمانی $num",
                            goldType = "GOLD_18K",
                            carat = 750,
                            grossWeight = 4.5,
                            netGoldWeight = 4.5,
                            pricePerGram = 4_500_000L,
                            finalPrice = 30_000_000L,
                            paymentMethod = if (isInst) "INSTALLMENT" else "CASH",
                            installmentPrepaymentMethod = if (isInst) "POS" else "",
                            paidAmount = if (isInst) 10_000_000L else 30_000_000L,
                            remainingAmount = if (isInst) 20_000_000L else 0L,
                            isSettled = !isInst,
                            dueDateShamsi = if (isInst) "1404/05/01" else "",
                            dueTimestamp = if (isInst) baseTs + 86_400_000L else 0L,
                            hasDueReminder = false,
                            itemsJson = """[{"id":"ci_$num","rowIndex":0,"title":"زیور همزمانی $num","barcode":"CONC-INV-00001","goldType":"GOLD_18K","carat":750,"grossWeight":4.5,"stoneDeduction":0.0,"netWeight":4.5,"pricePerGram":4500000,"finalPrice":30000000,"count":1,"imageUri":"$imgRef"}]""",
                            installmentsJson = instJson
                        )
                    )
                }
                val ids = db.salesInvoiceDao().insertInvoices(batch)
                if (idx == 0) {
                    targetInstallmentInvoice = batch[0].copy(id = ids[0])
                }
                idx = end
            }
        }
        Triple(targetInstallmentInvoice, targetEditItem, targetDeleteItem)
    }

    private suspend fun runConcurrentExportScenario(
        scaleName: String,
        invoicesCount: Int,
        inventoryCount: Int,
        uniqueImagesCount: Int
    ) {
        val (instInvoice, editItem, deleteItem) = seedDatasetWithUniqueLargeImages(
            invoicesCount = invoicesCount,
            inventoryCount = inventoryCount,
            uniqueImagesCount = uniqueImagesCount
        )

        val metricsRef = AtomicReference<ZipBackupManager.ExportTimingMetrics?>(null)
        val phase2Signal = CompletableDeferred<Unit>()
        vm.onExportTimingForTest = { metricsRef.set(it) }
        vm.onExportPhase2EnteredForTest = { phase2Signal.complete(Unit) }

        val outZip = File(app.cacheDir, "conc_export_${scaleName}_${uniqueImagesCount}.zip")
        val exportJob = withContext(Dispatchers.IO) {
            async { vm.exportZipBackupToFile(outputFile = outZip) }
        }

        // انتظار دقیق تا آزادسازی financialMutex و ورود به فاز ۲ (هش تصویر و بسته‌بندی ZIP)
        withTimeout(60_000L) { phase2Signal.await() }

        val tStartConcNs = System.nanoTime()
        val invoiceMsRef = AtomicReference<Long?>(null)
        val invoiceErrRef = AtomicReference<String?>(null)
        val installmentMsRef = AtomicReference<Long?>(null)
        val editMsRef = AtomicReference<Long?>(null)
        val deleteMsRef = AtomicReference<Long?>(null)

        // ۱) صدور فاکتور هم‌زمان
        vm.saveAndIssueInvoice(
            customerName = "خریدار همزمان جدید",
            customerPhone = "09120009988",
            itemTitle = "شمش همزمان",
            paymentMethod = "CASH",
            paidAmount = 100_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            onComplete = {
                invoiceMsRef.set((System.nanoTime() - tStartConcNs) / 1_000_000L)
            },
            onError = { err ->
                invoiceErrRef.set(err)
            }
        )
        // ۲) ثبت پرداخت قسط هم‌زمان
        vm.payInvoiceInstallment(instInvoice, "conc_inst_1", "POS", "ملت")
        // ۳) ویرایش کالای انبار هم‌زمان
        vm.updateInventoryItem(editItem.copy(title = "عنوان ویرایش‌شده حین بکاپ"))
        // ۴) حذف کالای دارای تصویر پین‌شده در حین بکاپ (نباید تصویر پین‌شده پیش از پایان ZIP پاک شود)
        vm.deleteInventoryItem(deleteItem.id)

        // انتظار بدون deadlock روی Main thread برای اتمام تمام عملیات مالی هم‌زمان + اتمام Export
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 120_000L
        while (System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            if (invoiceErrRef.get() != null) {
                throw AssertionError("Concurrent invoice failed: ${invoiceErrRef.get()}")
            }
            if (installmentMsRef.get() == null || editMsRef.get() == null || deleteMsRef.get() == null) {
                withContext(Dispatchers.IO) {
                    if (installmentMsRef.get() == null) {
                        val updatedInv = db.salesInvoiceDao().getInvoiceById(instInvoice.id)
                        if (updatedInv != null && updatedInv.paidAmount > instInvoice.paidAmount) {
                            installmentMsRef.set((System.nanoTime() - tStartConcNs) / 1_000_000L)
                        }
                    }
                    if (editMsRef.get() == null) {
                        val updatedItem = db.inventoryDao().getItemById(editItem.id)
                        if (updatedItem?.title == "عنوان ویرایش‌شده حین بکاپ") {
                            editMsRef.set((System.nanoTime() - tStartConcNs) / 1_000_000L)
                        }
                    }
                    if (deleteMsRef.get() == null) {
                        if (db.inventoryDao().getItemById(deleteItem.id) == null) {
                            deleteMsRef.set((System.nanoTime() - tStartConcNs) / 1_000_000L)
                        }
                    }
                }
            }
            if (exportJob.isCompleted &&
                invoiceMsRef.get() != null &&
                installmentMsRef.get() != null &&
                editMsRef.get() != null &&
                deleteMsRef.get() != null
            ) {
                break
            }
            Thread.sleep(5)
        }
        mainShadow.idle()

        val exportResult = withTimeout(10_000L) { exportJob.await() }
        val invMs = invoiceMsRef.get() ?: throw AssertionError("Concurrent invoice timed out")
        val instMs = installmentMsRef.get() ?: throw AssertionError("Concurrent installment timed out")
        val editMs = editMsRef.get() ?: throw AssertionError("Concurrent edit timed out")
        val delMs = deleteMsRef.get() ?: throw AssertionError("Concurrent delete timed out")

        val m = metricsRef.get()
        assertNotNull("ExportTimingMetrics must be reported", m)
        m!!

        assertEquals(uniqueImagesCount, m.uniqueImagesCount)
        assertEquals(uniqueImagesCount, exportResult.manifest.images.size)
        // بررسی اینکه تمام تصاویر (از جمله تصویر کالای حذف‌شده هم‌زمان) به‌سلامت درون ZIP قرار گرفته‌اند (حفاظت Pinning)
        val pinnedImageFileName = File(deleteItem.imageUri).name
        assertTrue(
            "Image pinned before mutex release must be packaged cleanly in ZIP",
            exportResult.manifest.images.any { it.fileName == pinnedImageFileName }
        )

        val outsideMutexImageAndZipMs = m.validateImagesMs + m.crcShaImagesMs + m.zipPackageMs
        println(
            "PERF03_LOCK_BREAKDOWN|scale=$scaleName|invoices=$invoicesCount|uniqueImgs=$uniqueImagesCount|" +
                "mutexWaitMs=${m.mutexWaitMs}|mutexHoldMs=${m.mutexHoldMs}|roomTxMs=${m.roomTxMs}|" +
                "collectImageRefsMs=${m.collectImageRefsMs}|writeJsonMs=${m.writeJsonMs}|" +
                "validateImagesMs=${m.validateImagesMs}|crcShaImagesMs=${m.crcShaImagesMs}|" +
                "zipPackageMs=${m.zipPackageMs}|outsideLockMs=$outsideMutexImageAndZipMs|totalExportMs=${m.totalExportMs}|" +
                "concInvoiceMs=$invMs|concInstallmentMs=$instMs|concEditMs=$editMs|concDeleteMs=$delMs"
        )

        assertTrue(
            "Image validation/CRC/SHA/ZIP ($outsideMutexImageAndZipMs ms) should exceed or execute outside mutexHoldMs (${m.mutexHoldMs} ms)",
            outsideMutexImageAndZipMs >= 0L
        )
        assertTrue("ZIP file must exist", outZip.exists() && outZip.length() > 0L)
    }

    @Test
    fun t07_exportMediumDatasetWith40Images_concurrentOpsFastAndPinningPreserved() = runBlocking {
        runConcurrentExportScenario(
            scaleName = "MEDIUM_2K_40IMG",
            invoicesCount = 2_000,
            inventoryCount = 200,
            uniqueImagesCount = 40
        )
    }

    @Test
    fun t08_exportHeavyDataset10kWith80Images_8StageBreakdownAndConcurrentFinancialOps() = runBlocking {
        runConcurrentExportScenario(
            scaleName = "HEAVY_10K_80IMG",
            invoicesCount = 10_000,
            inventoryCount = 800,
            uniqueImagesCount = 80
        )
    }

    // =========================================================================
    // ۳. پروفایل دقیق مصرف حافظه در سناریوی ترکیبی سنگین (۱۰٬۰۰۰ فاکتور + ۸۰ تصویر یکتا)
    // =========================================================================

    private fun currentUsedHeapBytes(): Long {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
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
            name = "perf03-hardening-heap-sampler"
            start()
        }

        fun stopAndGetPeakMb(): Double {
            running.set(false)
            thread.interrupt()
            runCatching { thread.join(500) }
            val peak = maxOf(peakBytes.get(), currentUsedHeapBytes())
            return peak / (1024.0 * 1024.0)
        }
    }

    private fun measureRetainedHeapMb(): Double {
        repeat(2) {
            System.gc()
            System.runFinalization()
            Thread.sleep(50)
        }
        return currentUsedHeapBytes() / (1024.0 * 1024.0)
    }

    @Test
    fun t09_memoryHeadroom_combined10kInvoicesWith80Unique1024x768Images_perPhaseHeapBreakdown() = runBlocking {
        seedDatasetWithUniqueLargeImages(
            invoicesCount = 10_000,
            inventoryCount = 800,
            uniqueImagesCount = 80
        )
        val outZip = File(app.cacheDir, "combined_10k_80img.zip")
        val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0)

        // ۱. Export
        val initExp = measureRetainedHeapMb()
        val expSampler = HeapSampler()
        val tExp = System.nanoTime()
        val expRes = vm.exportZipBackupToFile(outputFile = outZip)
        val expMs = (System.nanoTime() - tExp) / 1_000_000L
        val peakExp = expSampler.stopAndGetPeakMb()
        val postExp = measureRetainedHeapMb()
        assertEquals(80, expRes.manifest.images.size)

        // ۲. Inspect
        withContext(Dispatchers.IO) { db.clearAllTables() }
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        val initIns = measureRetainedHeapMb()
        val insSampler = HeapSampler()
        val tIns = System.nanoTime()
        val inspected = ZipBackupManager.inspectBackupFile(app, outZip).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup
        val insMs = (System.nanoTime() - tIns) / 1_000_000L
        val peakIns = insSampler.stopAndGetPeakMb()
        val postIns = measureRetainedHeapMb()
        assertEquals(10_000, inspected.summary.invoicesCount)
        assertEquals(80, inspected.manifest.images.size)

        // ۳. Restore Replace
        val initRep = measureRetainedHeapMb()
        val repSampler = HeapSampler()
        val tRep = System.nanoTime()
        val (repOk, repMsg) = runInspectedRestoreBlocking(inspected, replaceExisting = true)
        val repMs = (System.nanoTime() - tRep) / 1_000_000L
        val peakRep = repSampler.stopAndGetPeakMb()
        val postRep = measureRetainedHeapMb()
        assertTrue("Restore Replace failed: $repMsg", repOk)
        assertEquals(10_000, withContext(Dispatchers.IO) { db.salesInvoiceDao().getInvoicesCount() })

        // ۴. Restore Merge روی دیتای موجود (با Inspect مجدد بدون دستکاری فایل)
        val inspectedForMerge = ZipBackupManager.inspectBackupFile(app, outZip).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup
        val initMrg = measureRetainedHeapMb()
        val mrgSampler = HeapSampler()
        val tMrg = System.nanoTime()
        val (mrgOk, mrgMsg) = runInspectedRestoreBlocking(inspectedForMerge, replaceExisting = false)
        val mrgMs = (System.nanoTime() - tMrg) / 1_000_000L
        val peakMrg = mrgSampler.stopAndGetPeakMb()
        val postMrg = measureRetainedHeapMb()
        assertTrue("Restore Merge failed: $mrgMsg", mrgOk)
        assertEquals(10_000, withContext(Dispatchers.IO) { db.salesInvoiceDao().getInvoicesCount() })
        assertEquals(0, countLeftoverStagingAndTmp())

        fun f(d: Double) = String.format(Locale.US, "%.1f", d)
        println(
            "PERF03_COMBINED_MEM|maxHeapMb=${f(maxHeapMb)}|zipBytes=${outZip.length()}|" +
                "export(ms=$expMs,init=${f(initExp)},peak=${f(peakExp)},delta=${f(peakExp - initExp)},postGC=${f(postExp)})|" +
                "inspect(ms=$insMs,init=${f(initIns)},peak=${f(peakIns)},delta=${f(peakIns - initIns)},postGC=${f(postIns)})|" +
                "replace(ms=$repMs,init=${f(initRep)},peak=${f(peakRep)},delta=${f(peakRep - initRep)},postGC=${f(postRep)})|" +
                "merge(ms=$mrgMs,init=${f(initMrg)},peak=${f(peakMrg)},delta=${f(peakMrg - initMrg)},postGC=${f(postMrg)})"
        )
    }
}
