package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.ZipBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.util.ProductImageStorage
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import android.os.Looper
import kotlinx.coroutines.withContext
import org.robolectric.Shadows
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * مجموعه تست‌های خودکار سخت‌سازی هم‌زمانی، بازیابی پس از کرش، لغو ایمن پیش/پس از Commit،
 * اعتبارسنجی واقعی تصاویر خراب/ناقص/غیراستاندارد، مدیریت تصاویر گم‌شده هنگام بکاپ،
 * جابه‌جایی اتمی واقعی فایل‌ها و ارزیابی عملکرد روی تصاویر واقعی 1024px.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarImageBackupHardeningTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var vm: GoldCalculatorViewModel

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        ProductImageStorage.atomicMoveOverrideForTest = null
        clearAppStorage()
        db = AppDatabase.getInstance(app)
        clearDbTables()
        vm = GoldCalculatorViewModel(app)
    }

    @After
    fun tearDown() = runBlocking {
        ProductImageStorage.atomicMoveOverrideForTest = null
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

    private suspend fun clearDbTables() {
        withContext(Dispatchers.IO) {
            db.clearAllTables()
        }
    }

    private fun awaitResult(ref: AtomicReference<Pair<Boolean, String>?>, timeoutMs: Long = 20_000L): Pair<Boolean, String> {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (ref.get() == null && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            Thread.sleep(15)
        }
        mainShadow.idle()
        return ref.get() ?: fail("Timed out waiting for restoreBackup onComplete callback after ${timeoutMs}ms").let { throw AssertionError() }
    }

    private fun restoreJournalFile(): File =
        File(ProductImageStorage.getStagingRootDir(app), ProductImageStorage.RESTORE_JOURNAL_FILE)

    private fun clearAppStorage() {
        runCatching { ProductImageStorage.getImagesDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getThumbsDir(app).deleteRecursively() }
        runCatching { ProductImageStorage.getStagingRootDir(app).deleteRecursively() }
        runCatching { restoreJournalFile().delete() }
        runCatching { File(app.cacheDir, "backups").deleteRecursively() }
    }

    private fun createDistinctWebpBytes(seed: Int, width: Int = 64, height: Int = 64): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val r = (seed * 53 + 29) and 0xFF
        val g = (seed * 97 + 61) and 0xFF
        val b = (seed * 131 + 19) and 0xFF
        canvas.drawColor(Color.rgb(r, g, b))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255 - r, (g + 80) and 0xFF, (b + 120) and 0xFF)
            strokeWidth = 3f
        }
        canvas.drawCircle(width / 2f, height / 2f, (width / 4f), paint)
        canvas.drawLine(0f, (seed % height).toFloat(), width.toFloat(), ((seed * 7) % height).toFloat(), paint)
        bmp.setPixel(0, 0, Color.rgb((seed * 17) and 0xFF, (seed * 31) and 0xFF, (seed * 47) and 0xFF))
        bmp.setPixel(width - 1, height - 1, Color.rgb((seed * 71) and 0xFF, (seed * 83) and 0xFF, (seed * 101) and 0xFF))
        val baos = ByteArrayOutputStream()
        val ok = bmp.compress(ProductImageStorage.webpLossyFormat(), 82, baos)
        bmp.recycle()
        assertTrue("WebP compression must succeed", ok)
        return baos.toByteArray()
    }

    /**
     * ساخت تصویر واقع‌گرایانه 1024x768 شبیه عکس طلا و جواهرات با بافت غیرتکراری (آنتروپی واقعی پیکسلی)
     * با نوشتن مستقیم پیکسل‌ها در بافر Bitmap (برای جلوگیری از نادیده‌گرفتن Canvas در ShadowCanvas روبولکتریک)
     * و فشرده‌سازی با کدک واقعی WEBP_LOSSY کیفیت ۸۲ (دقیقاً مشابه مسیر تولیدی برنامه).
     */
    private fun createRealistic1024GoldPhotoWebp(seed: Int): ByteArray {
        val width = 1024
        val height = 768
        val pixels = IntArray(width * height)
        var state = seed * 747796405 + 289133645

        // پارامترهای یکتا برای هر محصول (پس‌زمینه مخملی + حلقه/آویز طلایی با درخشش فلزی)
        val bgR0 = 18 + (seed * 13) % 28
        val bgG0 = 16 + (seed * 19) % 24
        val bgB0 = 24 + (seed * 23) % 32
        val bgR1 = 52 + (seed * 29) % 38
        val bgG1 = 38 + (seed * 31) % 30
        val bgB1 = 24 + (seed * 37) % 24

        val cx1 = 360 + (seed * 47) % 304
        val cy1 = 260 + (seed * 53) % 248
        val outerR = 135 + (seed * 17) % 75
        val innerR = outerR - (26 + (seed * 11) % 24)
        val outerR2 = outerR * outerR
        val innerR2 = innerR * innerR

        val cx2 = 240 + (seed * 67) % 544
        val cy2 = 190 + (seed * 71) % 388
        val gemR = 42 + (seed * 13) % 38
        val gemR2 = gemR * gemR

        val stripeFreq = 4 + (seed % 7)
        val phaseShift = (seed * 19) % 64

        for (y in 0 until height) {
            val rowOffset = y * width
            val ny = y * 255 / height
            val dy1 = y - cy1
            val dy1Sq = dy1 * dy1
            val dy2 = y - cy2
            val dy2Sq = dy2 * dy2

            for (x in 0 until width) {
                val nx = x * 255 / width
                val t = (nx + ny) shr 1
                var r = bgR0 + ((bgR1 - bgR0) * t shr 8)
                var g = bgG0 + ((bgG1 - bgG0) * t shr 8)
                var b = bgB0 + ((bgB1 - bgB0) * t shr 8)

                // بافت مخملی بسیار نرم پس‌زمینه (فقط در بلوک‌های ۴×۴ برای فشرده‌سازی طبیعی WebP)
                val blockGrain = (((x shr 2) * 31 + (y shr 2) * 17 + seed) and 0x07) - 3
                r += blockGrain
                g += blockGrain
                b += blockGrain

                // فرم حلقه/النگوی طلایی با نورپردازی جهت‌دار و تراش یکتا
                val dx1 = x - cx1
                val d1Sq = dx1 * dx1 + dy1Sq
                if (d1Sq in innerR2..outerR2) {
                    val facet = ((dx1 * stripeFreq + dy1 + phaseShift) and 31) * 3
                    val highlight = ((dx1 + dy1) shr 2).coerceIn(-35, 55)
                    // نویز ظریف میکرو-بافت فقط روی سطح طلا (شبیه انعکاس واقعی سنسور دوربین)
                    state = state * 1664525 + 1013904223
                    val microNoise = ((state ushr 24) and 0x0F) - 7
                    r = (212 + highlight + (facet shr 2) + microNoise).coerceIn(0, 255)
                    g = (168 + highlight + (facet shr 3) + microNoise).coerceIn(0, 255)
                    b = (52 + (highlight shr 1) + (facet shr 4) + microNoise).coerceIn(0, 255)
                }

                // نگین / پلاک ثانویه با انعکاس یکتا
                val dx2 = x - cx2
                val d2Sq = dx2 * dx2 + dy2Sq
                if (d2Sq <= gemR2) {
                    state = state * 1664525 + 1013904223
                    val sparkle = ((state ushr 24) and 0x1F)
                    r = (230 + (sparkle shr 1) - (d2Sq * 50 / gemR2)).coerceIn(0, 255)
                    g = (205 + (sparkle shr 2) - (d2Sq * 60 / gemR2)).coerceIn(0, 255)
                    b = (120 + sparkle - (d2Sq * 70 / gemR2)).coerceIn(0, 255)
                }

                pixels[rowOffset + x] = (0xFF shl 24) or
                    (r.coerceIn(0, 255) shl 16) or
                    (g.coerceIn(0, 255) shl 8) or
                    b.coerceIn(0, 255)
            }
        }

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        val baos = ByteArrayOutputStream(64 * 1024)
        val ok = bmp.compress(ProductImageStorage.webpLossyFormat(), 82, baos)
        bmp.recycle()
        assertTrue("Realistic 1024px WebP compression must succeed", ok)
        return baos.toByteArray()
    }

    private fun saveWebpAndReturnCanonical(seed: Int): String {
        val bytes = createDistinctWebpBytes(seed)
        val saved = ProductImageStorage.saveWebpBytesContentAddressed(app, bytes)
        assertNotNull("Expected image to be saved", saved)
        return saved!!
    }

    private fun makeInventoryItem(
        title: String,
        barcode: String,
        imageUri: String
    ): GoldItemEntity = GoldItemEntity(
        barcode = barcode,
        title = title,
        goldType = "انگشتر",
        weight = 4.25,
        carat = 750,
        netWeight = 4.25,
        wagePercent = 8.0,
        profitPercent = 7.0,
        status = GoldItemEntity.STATUS_AVAILABLE,
        imageUri = imageUri,
        quantity = 1,
        location = GoldItemEntity.LOCATION_SHOWCASE
    )

    private fun buildSyntheticPngWithDeclaredDimensions(width: Int, height: Int): ByteArray {
        val out = ByteArrayOutputStream()
        // PNG Signature
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        fun writeChunk(type: String, data: ByteArray) {
            val typeBytes = type.toByteArray(StandardCharsets.US_ASCII)
            val lenBuf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(data.size).array()
            out.write(lenBuf)
            out.write(typeBytes)
            out.write(data)
            val crc = CRC32().apply {
                update(typeBytes)
                update(data)
            }.value.toInt()
            val crcBuf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(crc).array()
            out.write(crcBuf)
        }

        // IHDR: 13 bytes
        val ihdr = ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN)
            .putInt(width)
            .putInt(height)
            .put(8) // bit depth
            .put(2) // RGB
            .put(0) // compression
            .put(0) // filter
            .put(0) // interlace
            .array()
        writeChunk("IHDR", ihdr)
        writeChunk("IDAT", byteArrayOf(0x78, 0x9C.toByte(), 0x03, 0x00, 0x00, 0x00, 0x00, 0x01))
        writeChunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun buildZipReplacingImageWithCustomBytes(
        sourceZip: File,
        targetZip: File,
        targetImageEntryPath: String,
        newImageBytes: ByteArray
    ) {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(sourceZip.inputStream()).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                if (!e.isDirectory) {
                    entries[e.name] = zis.readBytes()
                }
                zis.closeEntry()
            }
        }
        // بازنویسی تصویر و بروزرسانی manifest.json تا تست واقعاً وارد مرحله اعتبارسنجی ساختار/دیکد تصویر شود
        entries[targetImageEntryPath] = newImageBytes
        val newSha = ProductImageStorage.computeSha256(newImageBytes)
        val crc = CRC32().apply { update(newImageBytes) }.value
        val manifestStr = String(entries[ZipBackupManager.ENTRY_MANIFEST_JSON]!!, StandardCharsets.UTF_8)
        val manifestJson = org.json.JSONObject(manifestStr)
        val imagesArr = manifestJson.getJSONArray("images")
        for (i in 0 until imagesArr.length()) {
            val imgObj = imagesArr.getJSONObject(i)
            if (imgObj.getString("path") == targetImageEntryPath) {
                imgObj.put("size", newImageBytes.size.toLong())
                imgObj.put("crc32", crc)
                imgObj.put("sha256", newSha)
            }
        }
        entries[ZipBackupManager.ENTRY_MANIFEST_JSON] = manifestJson.toString(2).toByteArray(StandardCharsets.UTF_8)

        ZipOutputStream(BufferedOutputStream(FileOutputStream(targetZip))).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
    }

    // =========================================================================
    // تست ۱: هم‌زمانی پاک‌سازی (Cleanup) با ایجاد ارجاع جدید و تصویر فرم ذخیره‌نشده
    // =========================================================================
    @Test
    fun test01_concurrentCleanupVsNewImageReferenceAndUnsavedFormProtection(): Unit = runBlocking {
        // بخش الف: محافظت از تصویر انتخاب‌شده در فرم پیش از کلیک روی ذخیره
        val unsavedFormRef = saveWebpAndReturnCanonical(101)
        val formToken = "test_unsaved_form"
        ProductImageStorage.protectImages(formToken, listOf(unsavedFormRef))
        try {
            val sweptWhileFormOpen = ProductImageStorage.sweepUnreferencedImages(app, db)
            val deletedWhileFormOpen = ProductImageStorage.deleteImagesIfUnreferenced(
                context = app,
                db = db,
                candidateRefs = listOf(unsavedFormRef)
            )
            assertEquals("Unsaved form image must not be swept", 0, sweptWhileFormOpen)
            assertEquals("Unsaved form image must not be deleted", 0, deletedWhileFormOpen)
            assertNotNull("Unsaved form image file must remain intact", ProductImageStorage.resolveOriginalFile(app, unsavedFormRef))
        } finally {
            ProductImageStorage.unprotectImages(formToken)
        }

        // بخش ب: هم‌زمانی ثبت کالاهای جدید با تصویر در انبار و اجرای مداوم پاک‌سازی موازی
        val sharedDbLock = Mutex()
        val createdRefs = CopyOnWriteArrayList<String>()

        val writerJob = launch(Dispatchers.IO) {
            for (i in 1..15) {
                val token = "add_race_$i"
                try {
                    val bytes = createDistinctWebpBytes(200 + i)
                    // ذخیره‌سازی همراه با protectToken اتمی داخل fileMutationLock (دقیقاً مطابق مسیر تولیدی)
                    val ref = ProductImageStorage.saveWebpBytesContentAddressed(
                        context = app,
                        webpBytes = bytes,
                        createThumbnail = false,
                        protectToken = token
                    )
                    sharedDbLock.lock()
                    try {
                        db.inventoryDao().insertItem(
                            makeInventoryItem(
                                title = "انگشتر هم‌زمان $i",
                                barcode = "RACE-$i",
                                imageUri = ref
                            )
                        )
                    } finally {
                        sharedDbLock.unlock()
                    }
                    createdRefs.add(ref)
                } finally {
                    ProductImageStorage.unprotectImages(token)
                }
            }
        }

        val cleanerJob = launch(Dispatchers.IO) {
            repeat(25) {
                ProductImageStorage.sweepUnreferencedImages(app, db, dbLock = sharedDbLock)
                delay(2)
            }
        }

        writerJob.join()
        cleanerJob.join()

        assertEquals(15, createdRefs.size)
        for (ref in createdRefs) {
            val f = ProductImageStorage.resolveOriginalFile(app, ref)
            assertNotNull("Newly referenced image $ref must NEVER be deleted by concurrent cleanup", f)
            assertTrue("Newly referenced image $ref must exist", f!!.exists())
        }
    }

    // =========================================================================
    // تست ۲: هم‌زمانی پاک‌سازی در میانه Restore (قبل از Commit دیتابیس)
    // =========================================================================
    @Test
    fun test02_concurrentCleanupDuringPreCommitRestoreTransfer_neverDeletesTransferredImages(): Unit = runBlocking {
        // ساخت بکاپ با ۵ تصویر یکتا
        val backupRefs = (1..5).map { idx ->
            val ref = saveWebpAndReturnCanonical(300 + idx)
            db.inventoryDao().insertItem(makeInventoryItem("کالای بکاپ $idx", "BKP-R2-$idx", ref))
            ref
        }
        val zipFile = File(app.cacheDir, "test02_restore_concurrent_cleanup.zip")
        vm.exportZipBackupToFile(outputFile = zipFile)

        // پاک کردن دیتابیس و تصاویر محلی تا شبیه‌سازی گوشی جدید باشد
        clearDbTables()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getThumbsDir(app).deleteRecursively()

        val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup

        var cleanupTriggeredMidTransfer = false
        var deletedDuringTransfer = -1
        var survivedDuringTransfer = false

        vm.onAfterImageTransferIndexForTest = { idx, canonicalRef ->
            if (idx == 2) {
                cleanupTriggeredMidTransfer = true
                // اجرای پاک‌سازی هم‌زمان دقیقاً زمانی که تصویر به product_images رفته اما هنوز در DB نیست!
                deletedDuringTransfer = runBlocking {
                    ProductImageStorage.sweepUnreferencedImages(app, db) +
                        ProductImageStorage.deleteImagesIfUnreferenced(app, db, listOf(canonicalRef))
                }
                survivedDuringTransfer = ProductImageStorage.resolveOriginalFile(app, canonicalRef)?.exists() == true
            }
        }

        val done = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreBackup(
            payload = inspected.payload,
            replaceExisting = true,
            stagedZipBackup = inspected
        ) { ok, msg -> done.set(ok to msg) }

        val (ok, msg) = awaitResult(done, 15_000L)
        assertTrue("Restore must succeed: $msg", ok)
        assertTrue("Cleanup hook must have executed mid-transfer", cleanupTriggeredMidTransfer)
        assertEquals("Concurrent cleanup must NOT delete in-flight restore images", 0, deletedDuringTransfer)
        assertTrue("In-flight image must survive concurrent cleanup", survivedDuringTransfer)

        for (ref in backupRefs) {
            val f = ProductImageStorage.resolveOriginalFile(app, ref)
            assertNotNull("Restored image $ref must exist after commit", f)
            assertTrue(f!!.exists())
        }
    }

    // =========================================================================
    // تست ۳: کرش در میانه انتقال تصاویر (مثلاً بعد از تصویر ۳ از ۱۰) و بازیابی راه‌اندازی
    // =========================================================================
    @Test
    fun test03_crashMidImageTransfer_recoveryDeletesTransferredOrphansAndKeepsLiveImages(): Unit = runBlocking {
        // ۲ کالای زنده فعلی با ۲ تصویر معتبر در دیتابیس
        val liveRef1 = saveWebpAndReturnCanonical(401)
        val liveRef2 = saveWebpAndReturnCanonical(402)
        db.inventoryDao().insertItem(makeInventoryItem("کالای زنده ۱", "LIVE-1", liveRef1))
        db.inventoryDao().insertItem(makeInventoryItem("کالای زنده ۲", "LIVE-2", liveRef2))

        // ۱۰ تصویر جدید که قرار بوده در Restore منتقل شوند (شبیه‌سازی انتقال ۳ تصویر اول و سپس کرش ناگهانی)
        val stagedDir = File(ProductImageStorage.getStagingRootDir(app), "restore_crashed_midway").apply { mkdirs() }
        val plannedRefs = ArrayList<String>(10)
        val transferredFirst3 = ArrayList<String>(3)

        for (i in 0 until 10) {
            val bytes = createDistinctWebpBytes(500 + i)
            val sha = ProductImageStorage.computeSha256(bytes)
            val fileName = "img_${sha}.webp"
            val canonicalRef = "${ProductImageStorage.IMAGES_DIR_NAME}/$fileName"
            plannedRefs.add(canonicalRef)
            val stagedFile = File(stagedDir, fileName).apply { writeBytes(bytes) }
            if (i < 3) {
                val (committedRef, _) = ProductImageStorage.commitStagedImageFile(app, stagedFile, sha)
                transferredFirst3.add(committedRef)
            }
        }

        // نوشتن ژورنال دقیقاً در همان حالتی که پیش از شروع انتقال تصویر ۱ نوشته می‌شود (STAGING + plannedRefs کامل، addedRefs خالی)
        ProductImageStorage.writeRestoreJournal(
            context = app,
            operationId = "crashed_restore_op",
            state = ProductImageStorage.JOURNAL_STATE_STAGING,
            addedCanonicalRefs = emptyList(),
            plannedCanonicalRefs = plannedRefs,
            replaceExisting = true
        )

        // تایید وضعیت پیش از Recovery
        assertTrue(restoreJournalFile().exists())
        transferredFirst3.forEach { ref ->
            assertNotNull("Transferred orphan $ref should exist before crash recovery", ProductImageStorage.resolveOriginalFile(app, ref))
        }

        // اجرای بازیابی راه‌اندازی مجدد برنامه (Startup Recovery)
        ProductImageStorage.recoverInterruptedOperations(app, db)

        // تمام ۳ تصویر منتقل‌شده و بی‌ارجاع باید پاک شده باشند
        for (orphanRef in transferredFirst3) {
            val orphanFile = ProductImageStorage.resolveOriginalFile(app, orphanRef)
            assertTrue("Orphan transferred image $orphanRef MUST be cleaned by crash recovery", orphanFile == null || !orphanFile.exists())
        }
        // هر ۲ تصویر زنده موجود در DB باید کاملاً سالم باقی مانده باشند
        assertNotNull("Live image 1 MUST survive crash recovery", ProductImageStorage.resolveOriginalFile(app, liveRef1))
        assertNotNull("Live image 2 MUST survive crash recovery", ProductImageStorage.resolveOriginalFile(app, liveRef2))
        // ژورنال و پوشه موقت کرش‌شده نیز باید پاک شده باشند
        assertFalse("Restore journal must be cleared after recovery", restoreJournalFile().exists())
        assertFalse("Crashed staging dir must be removed", stagedDir.exists())
    }

    // =========================================================================
    // تست ۴: اجرای هم‌زمان دو عملیات Restore (مسدودسازی دومی بدون آسیب به اولی)
    // =========================================================================
    @Test
    fun test04_concurrentTwoRestores_secondIsRejectedWithoutOverwritingFirstJournalOrStaging(): Unit = runBlocking {
        // ساخت بکاپ A
        val refA = saveWebpAndReturnCanonical(601)
        db.inventoryDao().insertItem(makeInventoryItem("کالای بکاپ A", "CONC-A", refA))
        val zipA = File(app.cacheDir, "test04_zipA.zip")
        vm.exportZipBackupToFile(outputFile = zipA)

        // ساخت بکاپ B
        clearDbTables()
        val refB = saveWebpAndReturnCanonical(602)
        db.inventoryDao().insertItem(makeInventoryItem("کالای بکاپ B", "CONC-B", refB))
        val zipB = File(app.cacheDir, "test04_zipB.zip")
        vm.exportZipBackupToFile(outputFile = zipB)

        clearDbTables()
        ProductImageStorage.getImagesDir(app).deleteRecursively()

        val inspectedA = ZipBackupManager.inspectBackupFile(app, zipA).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup
        val inspectedB = ZipBackupManager.inspectBackupFile(app, zipB).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup

        val firstRestoreEnteredTransfer = CountDownLatch(1)
        val allowFirstRestoreToContinue = CountDownLatch(1)

        vm.onAfterImageTransferIndexForTest = { idx, _ ->
            if (idx == 0) {
                firstRestoreEnteredTransfer.countDown()
                allowFirstRestoreToContinue.await(10, TimeUnit.SECONDS)
            }
        }

        val resultA = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreBackup(
            payload = inspectedA.payload,
            replaceExisting = true,
            stagedZipBackup = inspectedA
        ) { ok, msg -> resultA.set(ok to msg) }

        assertTrue("First restore should reach transfer stage", firstRestoreEnteredTransfer.await(5, TimeUnit.SECONDS))
        val journalBeforeSecond = restoreJournalFile().readText()
        assertTrue("First restore journal must exist", journalBeforeSecond.isNotBlank())
        assertTrue("First restore staging dir must exist", inspectedA.stagingDir.exists())

        // تلاش برای شروع هم‌زمان Restore دوم
        val resultB = AtomicReference<Pair<Boolean, String>?>(null)
        vm.restoreBackup(
            payload = inspectedB.payload,
            replaceExisting = true,
            stagedZipBackup = inspectedB
        ) { ok, msg -> resultB.set(ok to msg) }

        val (okB, msgB) = awaitResult(resultB, 5_000L)
        assertFalse("Second concurrent restore MUST be rejected", okB)
        assertTrue("Error message should indicate active restore: $msgB", msgB.contains("در حال اجرا"))

        // ژورنال و پوشه Staging عملیات اول نباید هیچ تغییری کرده باشند
        assertEquals("First restore journal must NOT be overwritten", journalBeforeSecond, restoreJournalFile().readText())
        assertTrue("First restore staging dir must remain untouched", inspectedA.stagingDir.exists())

        // آزادسازی عملیات اول تا با موفقیت کامل شود
        allowFirstRestoreToContinue.countDown()
        val (okA, msgA) = awaitResult(resultA, 15_000L)
        assertTrue("First restore MUST complete successfully: $msgA", okA)
        assertFalse("Restore slot must be released after completion", ProductImageStorage.isRestoreInProgress())

        val finalItems = db.inventoryDao().getAllInventoryList()
        assertEquals(1, finalItems.size)
        assertEquals("کالای بکاپ A", finalItems.first().title)
        inspectedB.cleanupStaging()
    }

    // =========================================================================
    // تست ۵: لغو پیش از Commit و لغو پس از Commit (تفکیک دقیق رفتار و پیام)
    // =========================================================================
    @Test
    fun test05_cancelRestoreBeforeCommitVsAfterCommit_exactRollbackAndTruthfulMessages(): Unit = runBlocking {
        // ساخت بکاپ جدید (RestoredItem + newRef)
        val newRef = saveWebpAndReturnCanonical(701)
        db.inventoryDao().insertItem(makeInventoryItem("کالای بکاپ جدید", "NEW-CANCEL-1", newRef))
        val newZip = File(app.cacheDir, "test05_cancel.zip")
        vm.exportZipBackupToFile(outputFile = newZip)

        // آماده‌سازی وضعیت زنده فعلی (ExistingItem + existingRef)
        clearDbTables()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        val existingRef = saveWebpAndReturnCanonical(702)
        db.inventoryDao().insertItem(makeInventoryItem("کالای فعلی زنده", "EXISTING-1", existingRef))

        // --- بخش الف: لغو پیش از Commit دیتابیس ---
        val inspectedBefore = ZipBackupManager.inspectBackupFile(app, newZip).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup
        val enteredTransfer = CountDownLatch(1)
        val preCommitResult = AtomicReference<Pair<Boolean, String>?>(null)
        val preCommitPhases = CopyOnWriteArrayList<GoldCalculatorViewModel.RestorePhase>()

        vm.onAfterImageTransferIndexForTest = { _, _ ->
            enteredTransfer.countDown()
            Thread.sleep(250)
        }

        val jobBefore = vm.restoreBackup(
            payload = inspectedBefore.payload,
            replaceExisting = true,
            stagedZipBackup = inspectedBefore,
            onPhaseChange = { preCommitPhases.add(it) }
        ) { ok, msg -> preCommitResult.set(ok to msg) }

        assertTrue(enteredTransfer.await(5, TimeUnit.SECONDS))
        jobBefore.cancel()
        val (okBefore, msgBefore) = awaitResult(preCommitResult, 10_000L)
        jobBefore.join()

        assertFalse("Pre-commit cancel must report success=false", okBefore)
        assertTrue("Pre-commit cancel message must state data unchanged: $msgBefore", msgBefore.contains("بدون تغییر"))
        assertFalse("Should NOT reach AFTER_COMMIT phase", preCommitPhases.contains(GoldCalculatorViewModel.RestorePhase.AFTER_COMMIT))

        // داده‌ها و تصویر فعلی زنده باید کاملاً حفظ و تصویر جدیدِ بی‌ارجاع پاک شده باشد
        val itemsAfterPreCancel = db.inventoryDao().getAllInventoryList()
        assertEquals(1, itemsAfterPreCancel.size)
        assertEquals("کالای فعلی زنده", itemsAfterPreCancel.first().title)
        assertNotNull("Existing live image must survive pre-commit cancel", ProductImageStorage.resolveOriginalFile(app, existingRef))
        val orphanNewAfterPreCancel = ProductImageStorage.resolveOriginalFile(app, newRef)
        assertTrue("New image must be rolled back after pre-commit cancel", orphanNewAfterPreCancel == null || !orphanNewAfterPreCancel.exists())

        // --- بخش ب: لغو پس از Commit دیتابیس (حین عملیات جانبی) ---
        vm.onAfterImageTransferIndexForTest = null
        val inspectedAfter = ZipBackupManager.inspectBackupFile(app, newZip).getOrThrow()
            as ZipBackupManager.InspectedBackup.ZipBackup
        val enteredPostCommit = CountDownLatch(1)
        val postCommitResult = AtomicReference<Pair<Boolean, String>?>(null)
        val postCommitPhases = CopyOnWriteArrayList<GoldCalculatorViewModel.RestorePhase>()

        vm.onDuringPostCommitForTest = {
            enteredPostCommit.countDown()
            delay(5_000L)
        }

        val jobAfter = vm.restoreBackup(
            payload = inspectedAfter.payload,
            replaceExisting = true,
            stagedZipBackup = inspectedAfter,
            onPhaseChange = { postCommitPhases.add(it) }
        ) { ok, msg -> postCommitResult.set(ok to msg) }

        assertTrue("Should enter post-commit phase", enteredPostCommit.await(5, TimeUnit.SECONDS))
        jobAfter.cancel()
        val (okAfter, msgAfter) = awaitResult(postCommitResult, 10_000L)
        jobAfter.join()

        assertTrue("Post-commit cancel MUST report core restore succeeded (true): $msgAfter", okAfter)
        assertTrue("Phases must include AFTER_COMMIT", postCommitPhases.contains(GoldCalculatorViewModel.RestorePhase.AFTER_COMMIT))
        assertTrue("Message must state main restore succeeded: $msgAfter", msgAfter.contains("با موفقیت ثبت شد"))
        assertFalse("Message must NEVER falsely claim data was unchanged: $msgAfter", msgAfter.contains("بدون تغییر"))

        // دیتابیس و تصویر جدید باید واقعاً ثبت شده باشند
        val itemsAfterPostCancel = db.inventoryDao().getAllInventoryList()
        assertEquals(1, itemsAfterPostCancel.size)
        assertEquals("کالای بکاپ جدید", itemsAfterPostCancel.first().title)
        assertNotNull("New image must exist after post-commit cancel", ProductImageStorage.resolveOriginalFile(app, newRef))
    }

    // =========================================================================
    // تست ۶: رد تصاویر ناقص/خراب با هدر معتبر (WebP / PNG / JPEG بریده‌شده)
    // =========================================================================
    @Test
    fun test06_truncatedOrCorruptImagesWithValidHeaders_rejectedByValidatorAndZipInspect(): Unit = runBlocking {
        val tmpDir = File(app.cacheDir, "test06_corrupt_imgs").apply { mkdirs() }

        // ۱. WebP بریده‌شده (هدر RIFF/WEBP معتبر ولی بدنه نصفه)
        val validWebp = createDistinctWebpBytes(801, 256, 256)
        val truncatedWebpBytes = validWebp.copyOf((validWebp.size * 0.55).toInt().coerceAtLeast(32))
        val truncatedWebpFile = File(tmpDir, "trunc.webp").apply { writeBytes(truncatedWebpBytes) }
        val webpValidation = ProductImageStorage.validateImageFile(truncatedWebpFile)
        assertFalse("Truncated WebP MUST be rejected", webpValidation.isValid)

        // ۲. PNG بریده‌شده (هدر PNG و IHDR معتبر ولی بدون IEND)
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.YELLOW) }
        val pngOut = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
        val jpegOut = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, jpegOut)
        bmp.recycle()

        val validPng = pngOut.toByteArray()
        val truncatedPngFile = File(tmpDir, "trunc.png").apply {
            writeBytes(validPng.copyOf((validPng.size * 0.6).toInt().coerceAtLeast(40)))
        }
        val pngValidation = ProductImageStorage.validateImageFile(truncatedPngFile)
        assertFalse("Truncated PNG without IEND MUST be rejected", pngValidation.isValid)

        // ۳. JPEG بریده‌شده (هدر SOI معتبر ولی بدون EOI 0xFFD9)
        val validJpeg = jpegOut.toByteArray()
        val truncatedJpegFile = File(tmpDir, "trunc.jpg").apply {
            writeBytes(validJpeg.copyOf((validJpeg.size * 0.6).toInt().coerceAtLeast(40)))
        }
        val jpegValidation = ProductImageStorage.validateImageFile(truncatedJpegFile)
        assertFalse("Truncated JPEG without EOI MUST be rejected", jpegValidation.isValid)

        // ۴. قرار دادن WebP بریده‌شده در یک ZIP با SHA-256 هماهنگ و اطمینان از رد شدن در inspectBackupFile
        val validRef = saveWebpAndReturnCanonical(802)
        db.inventoryDao().insertItem(makeInventoryItem("کالای سالم", "T06-OK", validRef))
        val cleanZip = File(tmpDir, "clean.zip")
        vm.exportZipBackupToFile(outputFile = cleanZip)

        val corruptedZip = File(tmpDir, "corrupt_trunc_webp.zip")
        buildZipReplacingImageWithCustomBytes(cleanZip, corruptedZip, validRef, truncatedWebpBytes)

        val inspectRes = ZipBackupManager.inspectBackupFile(app, corruptedZip)
        assertTrue("ZIP with truncated WebP image MUST fail inspection before restore", inspectRes.isFailure)
        tmpDir.deleteRecursively()
    }

    // =========================================================================
    // تست ۷: رد تصویر با ابعاد غیراستاندارد / بمب پیکسلی (Pixel Bomb)
    // =========================================================================
    @Test
    fun test07_oversizedDimensionsOrPixelBombImage_rejectedByValidatorAndZipInspect(): Unit = runBlocking {
        val tmpDir = File(app.cacheDir, "test07_pixel_bomb").apply { mkdirs() }

        // بمب پیکسلی 8192x8192 (۶۷ مگاپیکسل > سقف ۱۶ مگاپیکسل و > سقف ۴۰۹۶ پیکسل)
        val bombBytes = buildSyntheticPngWithDeclaredDimensions(8192, 8192)
        val bombFile = File(tmpDir, "bomb_8192.png").apply { writeBytes(bombBytes) }
        val bombValidation = ProductImageStorage.validateImageFile(bombFile)
        assertFalse("8192x8192 pixel bomb MUST be rejected", bombValidation.isValid)

        // تصویر عریض غیرمجاز 5000x100 (> 4096px)
        val wideBytes = buildSyntheticPngWithDeclaredDimensions(5000, 100)
        val wideFile = File(tmpDir, "wide_5000.png").apply { writeBytes(wideBytes) }
        val wideValidation = ProductImageStorage.validateImageFile(wideFile)
        assertFalse("5000x100 oversized dimension image MUST be rejected", wideValidation.isValid)

        // قرار دادن بمب پیکسلی در ZIP با SHA-256 معتبر و بررسی رد شدن در inspectBackupFile
        val validRef = saveWebpAndReturnCanonical(901)
        db.inventoryDao().insertItem(makeInventoryItem("کالای تستی ۷", "T07-1", validRef))
        val cleanZip = File(tmpDir, "clean7.zip")
        vm.exportZipBackupToFile(outputFile = cleanZip)

        val bombZip = File(tmpDir, "bomb.zip")
        buildZipReplacingImageWithCustomBytes(cleanZip, bombZip, validRef, bombBytes)

        val inspectRes = ZipBackupManager.inspectBackupFile(app, bombZip)
        assertTrue("ZIP containing oversized pixel-bomb image MUST be rejected", inspectRes.isFailure)
        tmpDir.deleteRecursively()
    }

    // =========================================================================
    // تست ۸: بکاپ با تصویر گم‌شده (توقف پیش‌فرض + تایید صریح بکاپ ناقص + سقف‌های بازیابی)
    // =========================================================================
    @Test
    fun test08_missingImagesOnExport_throwsByDefault_succeedsWithExplicitOptIn_andEnforcesLimits(): Unit = runBlocking {
        val validRef = saveWebpAndReturnCanonical(1001)
        val missingRef = "${ProductImageStorage.IMAGES_DIR_NAME}/img_missing_9999999999.webp"

        db.inventoryDao().insertItem(makeInventoryItem("کالای با عکس سالم", "T08-OK", validRef))
        db.inventoryDao().insertItem(makeInventoryItem("کالای با عکس گم‌شده", "T08-MISS", missingRef))

        // ۱. حالت پیش‌فرض (allowIncompleteBackup = false): باید متوقف شود و MissingBackupImagesException بدهد
        val blockedOut = File(app.cacheDir, "test08_blocked.zip")
        try {
            vm.exportZipBackupToFile(outputFile = blockedOut)
            fail("Export with missing image MUST throw MissingBackupImagesException by default")
        } catch (ex: ZipBackupManager.MissingBackupImagesException) {
            assertEquals(1, ex.missingCount)
            assertTrue(ex.missingRefs.contains(missingRef))
        }
        assertFalse("Blocked export must not leave a final ZIP file", blockedOut.exists())

        // دیتابیس زنده نباید دست‌کاری شده باشد
        val liveMissingItem = db.inventoryDao().getAllInventoryList().first { it.barcode == "T08-MISS" }
        assertEquals("Live DB imageUri must remain untouched", missingRef, liveMissingItem.imageUri)

        // ۲. با تأیید صریح کاربر (allowIncompleteBackup = true): بکاپ ناقص با ثبت صریح در manifest ساخته می‌شود
        val incompleteOut = File(app.cacheDir, "test08_incomplete.zip")
        val incompleteRes = vm.exportZipBackupToFile(outputFile = incompleteOut, allowIncompleteBackup = true)
        assertEquals(1, incompleteRes.missingLocalImagesCount)
        assertEquals(1, incompleteRes.manifest.missingImagesCount)
        assertEquals(listOf(missingRef), incompleteRes.manifest.missingImages)
        assertEquals(1, incompleteRes.manifest.images.size)

        // بکاپ ناقص ساخته‌شده باید خودش در Restore معتبر و قابل بازیابی باشد
        val inspectIncomplete = ZipBackupManager.inspectBackupFile(app, incompleteOut)
        assertTrue("Confirmed incomplete ZIP must pass inspect", inspectIncomplete.isSuccess)
        val zipInsp = inspectIncomplete.getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        assertEquals(1, zipInsp.manifest.missingImagesCount)
        zipInsp.cleanupStaging()

        // دیتابیس زنده همچنان دست‌نخورده است
        assertEquals(missingRef, db.inventoryDao().getAllInventoryList().first { it.barcode == "T08-MISS" }.imageUri)

        // ۳. بررسی تطابق سقف Export با سقف Restore (تصویر بزرگ‌تر از MAX_SINGLE_IMAGE_BYTES باید در Export رد شود)
        val oversizedRef = "${ProductImageStorage.IMAGES_DIR_NAME}/img_oversized_test.webp"
        val oversizedFile = File(ProductImageStorage.getImagesDir(app), "img_oversized_test.webp")
        RandomAccessFile(oversizedFile, "rw").use { raf ->
            raf.setLength(ZipBackupManager.MAX_SINGLE_IMAGE_BYTES + 1024L)
        }
        db.inventoryDao().insertItem(makeInventoryItem("کالای بیش‌ازحد بزرگ", "T08-HUGE", oversizedRef))
        val limitOut = File(app.cacheDir, "test08_limit.zip")
        var limitRejected = false
        try {
            vm.exportZipBackupToFile(outputFile = limitOut, allowIncompleteBackup = true)
        } catch (ex: IllegalStateException) {
            limitRejected = ex.message?.contains("سقف مجاز") == true
        } finally {
            oversizedFile.delete()
        }
        assertTrue("Export MUST reject files exceeding Restore's MAX_SINGLE_IMAGE_BYTES", limitRejected)
        assertFalse(limitOut.exists())
    }

    // =========================================================================
    // تست ۹: شکست جابه‌جایی اتمی فایل (حفظ فایل قبلی و پاک‌سازی فایل موقت)
    // =========================================================================
    @Test
    fun test09_atomicMoveFailure_preservesExistingFileAndCleansTemp() {
        val dir = File(app.cacheDir, "test09_atomic").apply { mkdirs() }
        val destFile = File(dir, "existing_target.webp")
        val originalContent = "ORIGINAL_SAFE_BYTES_123456".toByteArray(StandardCharsets.UTF_8)
        destFile.writeBytes(originalContent)

        val tempFile = File(dir, "pending_new.tmp")
        tempFile.writeBytes("NEW_UNCOMMITTED_BYTES_999999".toByteArray(StandardCharsets.UTF_8))

        ProductImageStorage.atomicMoveOverrideForTest = { _, _ -> false }
        var threwIo = false
        try {
            ProductImageStorage.atomicMoveToDestination(
                tempFile = tempFile,
                destFile = destFile,
                expectedSha256 = null,
                preserveExistingIfValid = false
            )
        } catch (_: IOException) {
            threwIo = true
        } finally {
            ProductImageStorage.atomicMoveOverrideForTest = null
        }

        assertTrue("Atomic move failure MUST throw IOException instead of copyTo fallback", threwIo)
        assertTrue("Existing destination file MUST remain intact", destFile.exists())
        assertTrue("Existing destination bytes MUST NOT be overwritten", destFile.readBytes().contentEquals(originalContent))
        assertFalse("Temp file MUST be cleaned up on atomic move failure", tempFile.exists())
        dir.deleteRecursively()
    }

    // =========================================================================
    // تست ۱۰: بنچمارک واقع‌گرایانه تصاویر 1024x768 غیرتکراری (تست مقیاس و حافظه)
    // =========================================================================
    @Test
    fun test10_realistic1024pxNonDuplicateGoldPhotos_exportInspectRestoreAndHeapMetrics(): Unit = runBlocking {
        // ۱۰۰ و ۳۰۰ تصویر واقع‌گرایانه 1024x768 غیرتکراری (هر تصویر دارای بافت، رنگ و SHA-256 مستقل)
        val stages = listOf(100, 300)
        val runtime = Runtime.getRuntime()

        for (count in stages) {
            clearDbTables()
            clearAppStorage()

            val imageSizes = ArrayList<Long>(count)
            val items = ArrayList<GoldItemEntity>(count)
            val genStart = System.currentTimeMillis()
            for (i in 1..count) {
                val webpBytes = createRealistic1024GoldPhotoWebp(seed = count * 1000 + i)
                val canonicalRef = ProductImageStorage.saveWebpBytesContentAddressed(
                    context = app,
                    webpBytes = webpBytes,
                    createThumbnail = false
                )
                val actualFile = ProductImageStorage.resolveOriginalFile(app, canonicalRef)!!
                imageSizes.add(actualFile.length())
                items.add(makeInventoryItem("جواهر واقعی $i", "REAL1024-$count-$i", canonicalRef))
            }
            val genMs = System.currentTimeMillis() - genStart
            items.forEach { db.inventoryDao().insertItem(it) }

            val distinctRefs = items.map { it.imageUri }.toSet()
            assertEquals("All $count realistic 1024px images MUST have distinct SHA-256 hashes", count, distinctRefs.size)
            val minKb = (imageSizes.minOrNull() ?: 0L) / 1024.0
            val avgKb = imageSizes.average() / 1024.0
            val maxKb = (imageSizes.maxOrNull() ?: 0L) / 1024.0
            val totalPayloadMb = imageSizes.sum() / (1024.0 * 1024.0)

            // ۱. Export ZIP
            System.gc()
            val heapBeforeExport = runtime.totalMemory() - runtime.freeMemory()
            var peakHeapExport = heapBeforeExport
            val zipOut = File(app.cacheDir, "realistic_1024_$count.zip")

            val exportStart = System.currentTimeMillis()
            val exportRes = vm.exportZipBackupToFile(outputFile = zipOut) { _ ->
                val cur = runtime.totalMemory() - runtime.freeMemory()
                if (cur > peakHeapExport) peakHeapExport = cur
            }
            val exportMs = System.currentTimeMillis() - exportStart
            System.gc()
            val retainedAfterExportMb = ((runtime.totalMemory() - runtime.freeMemory() - heapBeforeExport).coerceAtLeast(0L)) / (1024.0 * 1024.0)
            assertEquals(count, exportRes.manifest.images.size)
            assertEquals(0, exportRes.missingLocalImagesCount)

            // ۲. Inspect + SHA-256 + Full Downsampled Decode Validation
            System.gc()
            val heapBeforeInspect = runtime.totalMemory() - runtime.freeMemory()
            var peakHeapInspect = heapBeforeInspect
            val inspectStart = System.currentTimeMillis()
            val inspectRes = ZipBackupManager.inspectBackupFile(app, zipOut) { _ ->
                val cur = runtime.totalMemory() - runtime.freeMemory()
                if (cur > peakHeapInspect) peakHeapInspect = cur
            }
            val inspectMs = System.currentTimeMillis() - inspectStart
            System.gc()
            val retainedAfterInspectMb = ((runtime.totalMemory() - runtime.freeMemory() - heapBeforeInspect).coerceAtLeast(0L)) / (1024.0 * 1024.0)
            assertTrue("Inspect of $count realistic 1024px photos must succeed", inspectRes.isSuccess)
            val zipInsp = inspectRes.getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup

            // ۳. Restore (Staging -> product_images -> DB Transaction -> Thumbnails)
            clearDbTables()
            ProductImageStorage.getImagesDir(app).deleteRecursively()
            ProductImageStorage.getThumbsDir(app).deleteRecursively()

            System.gc()
            val heapBeforeRestore = runtime.totalMemory() - runtime.freeMemory()
            var peakHeapRestore = heapBeforeRestore
            val restoreDone = AtomicReference<Pair<Boolean, String>?>(null)
            val restoreStart = System.currentTimeMillis()
            vm.restoreBackup(
                payload = zipInsp.payload,
                replaceExisting = true,
                stagedZipBackup = zipInsp,
                onProgress = { _ ->
                    val cur = runtime.totalMemory() - runtime.freeMemory()
                    if (cur > peakHeapRestore) peakHeapRestore = cur
                }
            ) { ok, msg -> restoreDone.set(ok to msg) }

            val (restoreOk, restoreMsg) = awaitResult(restoreDone, 120_000L)
            val restoreMs = System.currentTimeMillis() - restoreStart
            System.gc()
            val retainedAfterRestoreMb = ((runtime.totalMemory() - runtime.freeMemory() - heapBeforeRestore).coerceAtLeast(0L)) / (1024.0 * 1024.0)
            assertTrue("Restore of $count realistic 1024px photos must succeed: $restoreMsg", restoreOk)
            assertEquals(count, db.inventoryDao().getAllInventoryList().size)

            val exportDeltaMb = ((peakHeapExport - heapBeforeExport).coerceAtLeast(0L)) / (1024.0 * 1024.0)
            val inspectDeltaMb = ((peakHeapInspect - heapBeforeInspect).coerceAtLeast(0L)) / (1024.0 * 1024.0)
            val restoreDeltaMb = ((peakHeapRestore - heapBeforeRestore).coerceAtLeast(0L)) / (1024.0 * 1024.0)
            val zipMb = zipOut.length() / (1024.0 * 1024.0)

            println(
                "REALISTIC_1024_BENCHMARK count=$count | genMs=$genMs | " +
                    "imgKB(min/avg/max)=${"%.1f".format(minKb)}/${"%.1f".format(avgKb)}/${"%.1f".format(maxKb)} | " +
                    "payloadMB=${"%.2f".format(totalPayloadMb)} | zipMB=${"%.2f".format(zipMb)} | " +
                    "exportMs=$exportMs (peakDelta=${"%.2f".format(exportDeltaMb)}MB, postGcRetained=${"%.2f".format(retainedAfterExportMb)}MB) | " +
                    "inspectMs=$inspectMs (peakDelta=${"%.2f".format(inspectDeltaMb)}MB, postGcRetained=${"%.2f".format(retainedAfterInspectMb)}MB) | " +
                    "restoreMs=$restoreMs (peakDelta=${"%.2f".format(restoreDeltaMb)}MB, postGcRetained=${"%.2f".format(retainedAfterRestoreMb)}MB)"
            )
            zipOut.delete()
        }
    }

    // =========================================================================
    // تست ۱۱: رعایت دقیق سقف ۵۱۲ پیکسل در محاسبه inSampleSize و حفظ نسبت ابعاد
    // =========================================================================
    @Test
    fun test11_validationDecodeSampleSize_strictlyRespects512pxAcrossEdgeDimensionsAndPreservesAspectRatio() {
        val edgeDimensions = listOf(
            512 to 512,
            513 to 512,
            1000 to 800,
            1023 to 768,
            1024 to 768,
            1025 to 768,
            1500 to 1000,
            2048 to 1536,
            3000 to 2000,
            4096 to 4096
        )
        for ((w, h) in edgeDimensions) {
            val s = ProductImageStorage.computeValidationDecodeSampleSize(w, h, ProductImageStorage.VALIDATION_DECODE_MAX_SIDE)
            assertTrue("sampleSize must be a positive power of two for ${w}x${h}", s >= 1 && (s and (s - 1)) == 0)
            val ceilDecodedW = (w + s - 1) / s
            val ceilDecodedH = (h + s - 1) / s
            assertTrue(
                "Decoded width ($ceilDecodedW) for ${w}x${h} with sampleSize=$s MUST be <= 512",
                ceilDecodedW <= ProductImageStorage.VALIDATION_DECODE_MAX_SIDE
            )
            assertTrue(
                "Decoded height ($ceilDecodedH) for ${w}x${h} with sampleSize=$s MUST be <= 512",
                ceilDecodedH <= ProductImageStorage.VALIDATION_DECODE_MAX_SIDE
            )
        }

        // بررسی عملی روی فایل‌های واقعی WebP با ابعادی که در فرمول قبلی از ۵۱۲ پیکسل عبور می‌کردند (1000x800، 1023x768، 1500x1000)
        val tmpDir = File(app.cacheDir, "test11_sample_size").apply { mkdirs() }
        val realCases = listOf(1000 to 800, 1023 to 768, 1500 to 1000)
        try {
            realCases.forEachIndexed { idx, (w, h) ->
                val bytes = createDistinctWebpBytes(seed = 5100 + idx, width = w, height = h)
                val f = File(tmpDir, "edge_${w}x${h}.webp").apply { writeBytes(bytes) }
                val res = ProductImageStorage.validateImageFile(f)
                assertTrue("Valid ${w}x${h} WebP must pass validation: ${res.reason}", res.isValid)
                assertEquals(w, res.width)
                assertEquals(h, res.height)
                assertTrue(
                    "Actual decodedWidth (${res.decodedWidth}) for ${w}x${h} MUST be <= 512",
                    res.decodedWidth in 1..ProductImageStorage.VALIDATION_DECODE_MAX_SIDE
                )
                assertTrue(
                    "Actual decodedHeight (${res.decodedHeight}) for ${w}x${h} MUST be <= 512",
                    res.decodedHeight in 1..ProductImageStorage.VALIDATION_DECODE_MAX_SIDE
                )
                val origRatio = w.toDouble() / h.toDouble()
                val decodedRatio = res.decodedWidth.toDouble() / res.decodedHeight.toDouble()
                assertTrue(
                    "Aspect ratio must be preserved for ${w}x${h} (orig=$origRatio, decoded=$decodedRatio)",
                    kotlin.math.abs(origRatio - decodedRatio) < 0.03
                )
            }
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    // =========================================================================
    // تست ۱۲: لغو دقیقاً در مرز Commit دیتابیس (قبل از Commit = Rollback / بعد از Commit = ثبت قطعی)
    // =========================================================================
    @Test
    fun test12_restoreCancellationAtExactCommitBoundary_reportsActualTransactionOutcome(): Unit = runBlocking {
        // تهیه یک بکاپ ZIP معتبر با تصویر یکتا
        val newRef = saveWebpAndReturnCanonical(1201)
        db.inventoryDao().insertItem(makeInventoryItem("کالای مرز کامیت", "T12-NEW", newRef))
        val zipOut = File(app.cacheDir, "test12_boundary.zip")
        vm.exportZipBackupToFile(outputFile = zipOut)

        // --- الف) لغو دقیقاً یک لحظه پیش از SQLite COMMIT (درون db.withTransaction، پیش از setTransactionSuccessful) ---
        clearDbTables()
        clearAppStorage()
        val oldRefA = saveWebpAndReturnCanonical(1202)
        db.inventoryDao().insertItem(makeInventoryItem("کالای فعلی الف", "T12-OLD-A", oldRefA))

        val inspA = ZipBackupManager.inspectBackupFile(app, zipOut).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        val slotFreeAtCallbackA = AtomicReference<Boolean?>(null)
        val resultA = AtomicReference<Pair<Boolean, String>?>(null)
        val jobReadyA = CompletableDeferred<kotlinx.coroutines.Job>()

        vm.onJustBeforeRoomTransactionCommitForTest = {
            jobReadyA.await().cancel()
        }
        val jobA = vm.restoreBackup(
            payload = inspA.payload,
            replaceExisting = true,
            stagedZipBackup = inspA
        ) { ok, msg ->
            slotFreeAtCallbackA.set(!ProductImageStorage.isRestoreInProgress())
            resultA.set(ok to msg)
        }
        jobReadyA.complete(jobA)
        val (okA, msgA) = awaitResult(resultA)
        jobA.join()
        vm.onJustBeforeRoomTransactionCommitForTest = null

        assertFalse("Cancel just before SQLite commit MUST report failure (rolled back)", okA)
        assertTrue("Message must state pre-commit cancellation: $msgA", msgA.contains("پیش از ثبت نهایی لغو شد"))
        assertEquals("Restore slot MUST already be released when onComplete runs", true, slotFreeAtCallbackA.get())
        val itemsAfterA = db.inventoryDao().getAllInventoryList()
        assertEquals(1, itemsAfterA.size)
        assertEquals("T12-OLD-A", itemsAfterA.first().barcode)
        assertTrue("Old image must survive pre-commit rollback", ProductImageStorage.resolveOriginalFile(app, oldRefA)!!.exists())
        assertTrue(
            "New image must be cleaned up after pre-commit rollback",
            ProductImageStorage.resolveOriginalFile(app, newRef)?.exists() != true
        )

        // --- ب) لغو دقیقاً در لحظه پس از SQLite COMMIT (پیش از عملیات جانبی) ---
        clearDbTables()
        clearAppStorage()
        val oldRefB = saveWebpAndReturnCanonical(1203)
        db.inventoryDao().insertItem(makeInventoryItem("کالای فعلی ب", "T12-OLD-B", oldRefB))

        val inspB = ZipBackupManager.inspectBackupFile(app, zipOut).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        val slotFreeAtCallbackB = AtomicReference<Boolean?>(null)
        val resultB = AtomicReference<Pair<Boolean, String>?>(null)
        val jobReadyB = CompletableDeferred<kotlinx.coroutines.Job>()

        vm.onRightAfterRoomTransactionCommitForTest = {
            jobReadyB.await().cancel()
        }
        val jobB = vm.restoreBackup(
            payload = inspB.payload,
            replaceExisting = true,
            stagedZipBackup = inspB
        ) { ok, msg ->
            slotFreeAtCallbackB.set(!ProductImageStorage.isRestoreInProgress())
            resultB.set(ok to msg)
        }
        jobReadyB.complete(jobB)
        val (okB, msgB) = awaitResult(resultB)
        jobB.join()
        vm.onRightAfterRoomTransactionCommitForTest = null

        assertTrue("Cancel right after SQLite commit MUST report committed success: $msgB", okB)
        assertTrue("Message MUST state main restore was committed: $msgB", msgB.contains("با موفقیت ثبت شد"))
        assertFalse("Message MUST NOT falsely claim data remained unchanged: $msgB", msgB.contains("بدون تغییر"))
        assertEquals("Restore slot MUST already be released when onComplete runs", true, slotFreeAtCallbackB.get())
        val itemsAfterB = db.inventoryDao().getAllInventoryList()
        assertEquals(1, itemsAfterB.size)
        assertEquals("T12-NEW", itemsAfterB.first().barcode)
        assertTrue("Committed image MUST be preserved on disk", ProductImageStorage.resolveOriginalFile(app, newRef)!!.exists())

        zipOut.delete()
    }

    // =========================================================================
    // تست ۱۳: خواندن کامل تصاویر گم‌شده از manifest بکاپ ZIP ناقص + بازیابی مجدد پس از حذف Staging
    // =========================================================================
    @Test
    fun test13_incompleteZipManifestReadback_andRetryReInspectionAfterStagingDeleted(): Unit = runBlocking {
        val validRef = saveWebpAndReturnCanonical(1301)
        val missingRef1 = "${ProductImageStorage.IMAGES_DIR_NAME}/img_missing_alpha.webp"
        val missingRef2 = "${ProductImageStorage.IMAGES_DIR_NAME}/img_missing_beta.webp"

        db.inventoryDao().insertItem(makeInventoryItem("کالای سالم", "T13-OK", validRef))
        db.inventoryDao().insertItem(makeInventoryItem("کالای ناقص ۱", "T13-M1", missingRef1))
        db.inventoryDao().insertItem(makeInventoryItem("کالای ناقص ۲", "T13-M2", missingRef2))

        val zipOut = File(app.cacheDir, "test13_incomplete_retry.zip")
        vm.exportZipBackupToFile(outputFile = zipOut, allowIncompleteBackup = true)

        clearDbTables()
        clearAppStorage()

        val firstInsp = ZipBackupManager.inspectBackupUri(app, Uri.fromFile(zipOut)).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        assertEquals(2, firstInsp.missingImagesCount)
        assertEquals(2, firstInsp.missingImages.size)
        assertTrue(firstInsp.missingImages.containsAll(listOf(missingRef1, missingRef2)))
        assertTrue("Staging must be intact immediately after inspect", firstInsp.hasIntactStaging())

        // شبیه‌سازی شکست تلاش اول بازیابی (که Staging را پاک می‌کند)
        vm.onBeforeRestoreDbCommitForTest = { throw RuntimeException("Simulated transient restore failure") }
        val failRef = AtomicReference<Pair<Boolean, String>?>(null)
        val failJob = vm.restoreBackup(
            payload = firstInsp.payload,
            replaceExisting = true,
            stagedZipBackup = firstInsp
        ) { ok, msg -> failRef.set(ok to msg) }
        val (failOk, _) = awaitResult(failRef)
        failJob.join()
        vm.onBeforeRestoreDbCommitForTest = null
        assertFalse(failOk)
        assertFalse("Staging MUST be deleted after failed restore", firstInsp.hasIntactStaging())

        // تلاش مجدد با استخراج و اعتبارسنجی مجدد همان فایل ZIP از URI
        val retryInsp = ZipBackupManager.inspectBackupUri(app, Uri.fromFile(zipOut)).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        assertTrue("Re-inspected ZIP must have intact staging for retry", retryInsp.hasIntactStaging())
        assertEquals(2, retryInsp.missingImagesCount)

        val retryRef = AtomicReference<Pair<Boolean, String>?>(null)
        val retryJob = vm.restoreBackup(
            payload = retryInsp.payload,
            replaceExisting = true,
            stagedZipBackup = retryInsp
        ) { ok, msg -> retryRef.set(ok to msg) }
        val (retryOk, retryMsg) = awaitResult(retryRef)
        retryJob.join()
        assertTrue("Retry restore after re-inspection must succeed: $retryMsg", retryOk)
        assertEquals(3, db.inventoryDao().getAllInventoryList().size)
        assertTrue(ProductImageStorage.resolveOriginalFile(app, validRef)!!.exists())

        zipOut.delete()
    }
}
