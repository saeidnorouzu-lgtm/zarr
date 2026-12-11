package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.DataBackupManager
import com.example.data.backup.ZipBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.data.util.ImageCompressorUtil
import com.example.data.util.ProductImageStorage
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * مجموعه تست‌های خودکار، امنیتی، هم‌زمانی و مقیاس‌پذیری (تا ۵۰۰۰ تصویر)
 * برای سیستم مدیریت تصاویر انبار (1024px + 192px Thumbnail + SHA-256)
 * و پشتیبان‌گیری / بازیابی جامع ZIP در برنامه زرنگار.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarProductImageAndZipBackupTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getInstance(app)
        clearAllTablesAndImageStorage()
    }

    @After
    fun tearDown() = runBlocking {
        clearAllTablesAndImageStorage()
    }

    private suspend fun clearAllTablesAndImageStorage() {
        db.salesInvoiceDao().deleteAllInvoices()
        db.customerDao().deleteAllCustomers()
        db.inventoryDao().deleteAllInventory()
        db.customerCreditDao().deleteAllCredits()
        db.meltBatchDao().deleteAll()
        db.chequeDao().deleteAllCheques()
        db.priceAlertDao().deleteAllAlerts()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        ProductImageStorage.getStagingRootDir(app).deleteRecursively()
        File(app.cacheDir, "backups").deleteRecursively()
    }

    private fun awaitLatch(latch: CountDownLatch, timeoutMs: Long = 15_000L): Boolean {
        val mainShadow = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            mainShadow.idle()
            Thread.sleep(20)
        }
        mainShadow.idle()
        return latch.count == 0L
    }

    /**
     * تولید تصویر واقعی Bitmap با رنگ و الگوی یکتا بر اساس seed و خروجی WebP معتبر
     */
    private fun createDistinctWebpBytes(seed: Int, width: Int = 64, height: Int = 48): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val r = (seed * 37 + 40) % 256
        val g = (seed * 73 + 80) % 256
        val b = (seed * 113 + 120) % 256
        canvas.drawColor(Color.rgb(r, g, b))
        val paint = Paint().apply {
            color = Color.rgb((r + 90) % 256, (g + 130) % 256, (b + 170) % 256)
            strokeWidth = 3f
        }
        canvas.drawLine(0f, (seed % height).toFloat(), width.toFloat(), ((seed * 3) % height).toFloat(), paint)
        canvas.drawRect(
            (seed % (width / 2)).toFloat(),
            (seed % (height / 2)).toFloat(),
            ((seed % (width / 2)) + 10).toFloat(),
            ((seed % (height / 2)) + 10).toFloat(),
            paint
        )
        val baos = ByteArrayOutputStream()
        val ok = bmp.compress(ProductImageStorage.webpLossyFormat(), 82, baos)
        bmp.recycle()
        assertTrue("WebP compression must succeed", ok)
        val bytes = baos.toByteArray()
        assertTrue("Compressed WebP bytes must be non-empty", bytes.isNotEmpty())
        return bytes
    }

    /**
     * ساخت سریع بایت‌های WebP معتبر و منحصربه‌فرد برای بنچمارک ۵۰۰۰ تصویر:
     * یک WebP واقعی کوچک را پایه قرار داده و یک Chunk معتبر XMP/EXIF یا Padding در ساختار RIFF اضافه نمی‌کنیم؛
     * بلکه با رندر سریع Bitmap کوچک 8x8 با رنگ منحصربه‌فرد از seed، یک WebP واقعی و قابل Decode تولید می‌کنیم.
     */
    private fun createFastUniqueValidWebpBytes(seed: Int): ByteArray {
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(seed and 0xFF, (seed shr 8) and 0xFF, ((seed * 31) xor (seed shr 4)) and 0xFF))
        bmp.setPixel(0, 0, Color.rgb((seed * 7) and 0xFF, (seed * 13) and 0xFF, (seed * 29) and 0xFF))
        bmp.setPixel(15, 15, Color.rgb((seed * 19) and 0xFF, (seed * 3) and 0xFF, (seed * 11) and 0xFF))
        val baos = ByteArrayOutputStream(256)
        bmp.compress(ProductImageStorage.webpLossyFormat(), 80, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun createSourceImageFile(name: String, width: Int, height: Int, seed: Int): File {
        val file = File(app.cacheDir, name)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb((seed * 53) % 256, (seed * 97) % 256, (seed * 151) % 256))
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        return file
    }

    private fun makeGoldItem(
        id: Long = 0L,
        barcode: String,
        title: String,
        imageUri: String = ""
    ): GoldItemEntity = GoldItemEntity(
        id = id,
        parentId = 0L,
        barcode = barcode,
        title = title,
        goldType = "طلای ۱۸ عیار",
        weight = 5.0,
        carat = 750,
        stoneWeight = 0.0,
        netWeight = 5.0,
        wagePercent = 10.0,
        wageAmount = 0L,
        purchasePricePerGram = 4_000_000L,
        profitPercent = 7.0,
        quantity = 1,
        accessories = "",
        location = GoldItemEntity.LOCATION_SHOWCASE,
        status = GoldItemEntity.STATUS_AVAILABLE,
        imageUri = imageUri
    )

    private fun makeBalancedInvoice(
        invoiceNumber: String,
        customerId: Long,
        customerName: String,
        items: List<InvoiceGoldItem>,
        returnedItems: List<InvoiceGoldItem> = emptyList()
    ): SalesInvoiceEntity {
        val total = 50_000_000L
        return SalesInvoiceEntity(
            invoiceNumber = invoiceNumber,
            dateShamsi = "1404/02/10",
            timestamp = 1_745_000_000_000L,
            customerId = customerId,
            customerName = customerName,
            customerPhone = "09121112233",
            itemTitle = items.firstOrNull()?.title ?: "طلای ۱۸ عیار",
            goldType = "طلای ۱۸ عیار",
            grossWeight = 5.0,
            netGoldWeight = 5.0,
            pricePerGram = 10_000_000L,
            discountAmount = 0L,
            finalPrice = total,
            paidAmount = total,
            remainingAmount = 0L,
            isSettled = true,
            paymentMethod = "CASH",
            itemsJson = InvoiceGoldItem.listToJson(items),
            returnedItemsJson = if (returnedItems.isEmpty()) "" else InvoiceGoldItem.listToJson(returnedItems)
        )
    }

    // =========================================================================
    // تست ۱: فشرده‌سازی ۱۰۲۴px، تولید Thumbnail ۱۹۲px، حفظ نسبت ابعاد، نام‌گذاری SHA-256 و ترمیم فایل خراب هم‌نام
    // =========================================================================
    @Test
    fun test01_imageCompression_1024pxWebP_192pxThumbnail_aspectRatio_andSha256Repair(): Unit = runBlocking {
        val sourceFile = createSourceImageFile("large_ring_2400x1600.png", 2400, 1600, seed = 11)
        val sourceUri = Uri.fromFile(sourceFile)

        val canonicalRef = ImageCompressorUtil.compressAndSaveImageAsync(app, sourceUri)
        assertNotNull("Compressed ref should not be null", canonicalRef)
        assertTrue(
            "Ref must be canonical relative SHA-256 path: $canonicalRef",
            canonicalRef!!.matches(Regex("^product_images/img_[0-9a-f]{64}\\.webp$"))
        )

        val origFile = ProductImageStorage.resolveOriginalFile(app, canonicalRef)
        val thumbFile = ProductImageStorage.resolveThumbnailFile(app, canonicalRef)
        assertNotNull("Original file must exist", origFile)
        assertNotNull("Thumbnail file must be generated automatically", thumbFile)
        assertTrue(origFile!!.exists())
        assertTrue(thumbFile!!.exists())

        // بررسی ابعاد تصویر اصلی (حداکثر ضلع ۱۰۲۴ با حفظ نسبت ۳:۲)
        val origOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(origFile.absolutePath, origOpts)
        assertEquals("Original max side must be 1024px", 1024, maxOf(origOpts.outWidth, origOpts.outHeight))
        assertTrue("Original aspect ratio 3:2 preserved (682..683)", minOf(origOpts.outWidth, origOpts.outHeight) in 682..683)

        // بررسی ابعاد Thumbnail (حداکثر ضلع ۱۹۲ با حفظ نسبت ۳:۲)
        val thumbOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(thumbFile.absolutePath, thumbOpts)
        assertEquals("Thumbnail max side must be 192px", 192, maxOf(thumbOpts.outWidth, thumbOpts.outHeight))
        assertEquals("Thumbnail aspect ratio 3:2 preserved (128)", 128, minOf(thumbOpts.outWidth, thumbOpts.outHeight))

        // بررسی مطابقت نام فایل با SHA-256 واقعی محتوا
        val actualSha = ProductImageStorage.computeSha256(origFile)
        assertEquals("product_images/img_$actualSha.webp", canonicalRef)

        // تست بررسی صحت فایل هم‌نام در صورت خرابی محتوا (Same-Name Corruption Repair)
        val validBytes = origFile.readBytes()
        origFile.writeBytes("CORRUPTED_GARBAGE_BYTES".toByteArray())
        assertFalse("Corrupted file must not match SHA-256", ProductImageStorage.computeSha256(origFile) == actualSha)

        val repairedRef = ProductImageStorage.saveWebpBytesContentAddressed(app, validBytes, createThumbnail = true)
        assertEquals(canonicalRef, repairedRef)
        assertEquals("Corrupted same-name file must be atomically repaired", actualSha, ProductImageStorage.computeSha256(origFile))

        sourceFile.delete()
        Unit
    }

    // =========================================================================
    // تست ۲: پشتیبانی از تصاویر قدیمی بدون Thumbnail و تولید تنبل خارج از Main Thread
    // =========================================================================
    @Test
    fun test02_legacyImageWithoutThumbnail_autoGeneratesThumbnailOffMainThread(): Unit = runBlocking {
        val dir = ProductImageStorage.getImagesDir(app)
        val legacyFile = File(dir, "gold_img_1700000001.webp")
        legacyFile.writeBytes(createDistinctWebpBytes(seed = 21, width = 600, height = 400))

        val legacyAbsoluteUri = Uri.fromFile(legacyFile).toString()
        assertNotNull(ProductImageStorage.resolveOriginalFile(app, legacyAbsoluteUri))
        assertNull("Legacy image initially has no thumbnail", ProductImageStorage.resolveThumbnailFile(app, legacyAbsoluteUri))

        val generatedThumb = ProductImageStorage.ensureThumbnailExistsAsync(app, legacyAbsoluteUri)
        assertNotNull("Thumbnail must be generated lazily for legacy image", generatedThumb)
        assertTrue(generatedThumb!!.exists())

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(generatedThumb.absolutePath, bounds)
        assertEquals(192, maxOf(bounds.outWidth, bounds.outHeight))
        assertEquals(128, minOf(bounds.outWidth, bounds.outHeight))
    }

    // =========================================================================
    // تست ۳: Resolver مرکزی مسیرها (نسبی جدید + مطلق قدیمی) و مسدودسازی Path Traversal
    // =========================================================================
    @Test
    fun test03_centralPathResolver_supportsCanonicalAndLegacy_blocksOutsidePaths() {
        val dir = ProductImageStorage.getImagesDir(app)
        val f = File(dir, "gold_img_legacy99.webp").apply {
            writeBytes(createDistinctWebpBytes(seed = 31))
        }

        // مسیر نسبی استاندارد
        assertEquals("product_images/gold_img_legacy99.webp", ProductImageStorage.normalizeToCanonicalRef("product_images/gold_img_legacy99.webp"))
        // مسیر مطلق قدیمی file:// از دستگاه دیگر
        assertEquals(
            "product_images/gold_img_legacy99.webp",
            ProductImageStorage.normalizeToCanonicalRef("file:///data/user/0/com.example/files/product_images/gold_img_legacy99.webp")
        )
        assertEquals(
            f.canonicalPath,
            ProductImageStorage.resolveOriginalFile(app, "file:///data/user/0/com.other.device/files/product_images/gold_img_legacy99.webp")?.canonicalPath
        )

        // مسدودسازی مسیرهای نامعتبر و خارج از product_images
        val maliciousRefs = listOf(
            "../secret.webp",
            "product_images/../../etc/passwd",
            "file:///etc/passwd",
            "product_images/thumbs/gold_img_legacy99.webp",
            "product_images/nested/gold_img_legacy99.webp",
            "product_images/malware.sh",
            "content://com.other.provider/secret",
            "product_images/.hidden.webp"
        )
        maliciousRefs.forEach { bad ->
            assertNull("Must reject malicious/outside ref: $bad", ProductImageStorage.normalizeToCanonicalRef(bad))
            assertNull("Must not resolve malicious/outside ref: $bad", ProductImageStorage.resolveOriginalFile(app, bad))
        }
    }

    // =========================================================================
    // تست ۴: بکاپ جامع ZIP (DEFLATED + STORED با CRC32/SHA-256، بدون Thumbnail) و بازیابی روی گوشی جدید
    // =========================================================================
    @Test
    fun test04_zipBackupAndRestore_crossDevicePathMigration_andExactZipStructure(): Unit = runBlocking {
        // شبیه‌سازی فایل تصویر قدیمی با مسیر مطلق دستگاه قبلی
        val dir = ProductImageStorage.getImagesDir(app)
        val oldBytes = createDistinctWebpBytes(seed = 41, width = 320, height = 240)
        val expectedSha = ProductImageStorage.computeSha256(oldBytes)
        val legacyFile = File(dir, "gold_img_old_device.webp").apply { writeBytes(oldBytes) }
        // تولید یک thumbnail تا مطمئن شویم در ZIP قرار نمی‌گیرد
        ProductImageStorage.ensureThumbnailExists(app, Uri.fromFile(legacyFile).toString())

        val oldAbsoluteUri = "file:///data/user/0/com.old.device/files/product_images/gold_img_old_device.webp"
        db.inventoryDao().insertItem(makeGoldItem(barcode = "RG-001", title = "انگشتر سولیتر", imageUri = oldAbsoluteUri))

        val vm = GoldCalculatorViewModel(app)
        val zipOut = File(app.cacheDir, "test04_backup.zip")
        val exportResult = vm.exportZipBackupToFile(outputFile = zipOut)

        assertTrue(zipOut.exists())
        assertEquals(1, exportResult.manifest.images.size)
        assertEquals(0, exportResult.missingLocalImagesCount)

        // بررسی ساختار دقیق ZIP:
        // backup.json -> DEFLATED, manifest.json -> DEFLATED, images -> STORED با CRC32 دقیق و بدون thumbs
        ZipFile(zipOut).use { zf ->
            val entries = zf.entries().toList()
            val names = entries.map { it.name }
            assertTrue(names.contains(ZipBackupManager.ENTRY_BACKUP_JSON))
            assertTrue(names.contains(ZipBackupManager.ENTRY_MANIFEST_JSON))
            assertFalse("Thumbnails MUST NOT be included in ZIP", names.any { it.contains("thumbs") })

            val backupEntry = zf.getEntry(ZipBackupManager.ENTRY_BACKUP_JSON)
            val manifestEntry = zf.getEntry(ZipBackupManager.ENTRY_MANIFEST_JSON)
            assertEquals(ZipEntry.DEFLATED, backupEntry.method)
            assertEquals(ZipEntry.DEFLATED, manifestEntry.method)

            val expectedImgPath = "product_images/img_$expectedSha.webp"
            val imgEntry = zf.getEntry(expectedImgPath)
            assertNotNull("Content-addressed image entry must exist", imgEntry)
            assertEquals("Images MUST be stored uncompressed (STORED)", ZipEntry.STORED, imgEntry.method)
            assertEquals(oldBytes.size.toLong(), imgEntry.size)
            assertEquals(oldBytes.size.toLong(), imgEntry.compressedSize)

            val crc = CRC32().apply { update(oldBytes) }.value
            assertEquals("Exact CRC32 must match", crc, imgEntry.crc)
            assertEquals(expectedSha, exportResult.manifest.images.first().sha256)
        }

        // شبیه‌سازی گوشی جدید: پاکسازی کامل دیتابیس و پوشه تصاویر محلی
        db.inventoryDao().deleteAllInventory()
        ProductImageStorage.getImagesDir(app).deleteRecursively()
        assertTrue(db.inventoryDao().getAllInventoryList().isEmpty())
        assertNull(ProductImageStorage.resolveOriginalFile(app, "product_images/img_$expectedSha.webp"))

        // بررسی و بازیابی روی گوشی جدید
        val inspectRes = ZipBackupManager.inspectBackupFile(app, zipOut)
        assertTrue("Inspect must succeed: ${inspectRes.exceptionOrNull()}", inspectRes.isSuccess)
        val zipBackup = inspectRes.getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup

        val latch = CountDownLatch(1)
        val okRef = AtomicBoolean(false)
        val msgRef = AtomicReference("")
        vm.restoreBackup(
            payload = zipBackup.payload,
            replaceExisting = true,
            stagedZipBackup = zipBackup
        ) { ok, msg ->
            okRef.set(ok)
            msgRef.set(msg)
            latch.countDown()
        }
        assertTrue("Restore should finish", awaitLatch(latch))
        assertTrue("Restore must succeed: ${msgRef.get()}", okRef.get())

        val restoredItems = db.inventoryDao().getAllInventoryList()
        assertEquals(1, restoredItems.size)
        val restoredRef = restoredItems.first().imageUri
        assertEquals("product_images/img_$expectedSha.webp", restoredRef)

        val restoredOrig = ProductImageStorage.resolveOriginalFile(app, restoredRef)
        val restoredThumb = ProductImageStorage.resolveThumbnailFile(app, restoredRef)
        assertNotNull("Restored original image must exist", restoredOrig)
        assertNotNull("Restored thumbnail must be rebuilt after commit", restoredThumb)
        assertEquals(expectedSha, ProductImageStorage.computeSha256(restoredOrig!!))
        assertFalse("Staging dir must be cleaned up", zipBackup.stagingDir.exists())
        zipOut.delete()
        Unit
    }

    // =========================================================================
    // تست ۵: تصویر مشترک بین چند کالا/پارت (ذخیره یک‌بار در ZIP + حفاظت هنگام حذف یک کالا)
    // =========================================================================
    @Test
    fun test05_sharedImage_deduplicatedInZip_andReferenceCountedOnDelete(): Unit = runBlocking {
        val sharedBytes = createDistinctWebpBytes(seed = 51)
        val sharedRef = ProductImageStorage.saveWebpBytesContentAddressed(app, sharedBytes, createThumbnail = true)

        val item1Id = db.inventoryDao().insertItem(makeGoldItem(barcode = "SH-01", title = "النگو مدل آینه پارت ۱", imageUri = sharedRef))
        val item2Id = db.inventoryDao().insertItem(makeGoldItem(barcode = "SH-02", title = "النگو مدل آینه پارت ۲", imageUri = sharedRef))

        val vm = GoldCalculatorViewModel(app)
        val zipFile = File(app.cacheDir, "test05_shared.zip")
        val exportResult = vm.exportZipBackupToFile(outputFile = zipFile)

        // در ZIP فقط یک بار ذخیره شود
        assertEquals("Shared image must appear only ONCE in manifest", 1, exportResult.manifest.images.size)
        ZipFile(zipFile).use { zf ->
            val imgEntries = zf.entries().toList().filter { it.name.startsWith("product_images/") && !it.isDirectory }
            assertEquals("Shared image must appear only ONCE in ZIP archive", 1, imgEntries.size)
        }

        // حذف پارت اول -> تصویر باید برای پارت دوم حفظ شود
        vm.deleteInventoryItem(item1Id)
        Thread.sleep(300)
        assertNotNull("Image MUST survive while item2 still references it", ProductImageStorage.resolveOriginalFile(app, sharedRef))

        // حذف پارت دوم -> حالا تصویر بی‌ارجاع است و باید همراه Thumbnail حذف شود
        vm.deleteInventoryItem(item2Id)
        Thread.sleep(300)
        assertNull("Unreferenced original image must be deleted after last reference removed", ProductImageStorage.resolveOriginalFile(app, sharedRef))
        assertNull("Unreferenced thumbnail must also be deleted", ProductImageStorage.resolveThumbnailFile(app, sharedRef))
        zipFile.delete()
        Unit
    }

    // =========================================================================
    // تست ۶: مدیریت جامع ارجاعات تصویر در انبار، فاکتور فروش، مرجوعی و اعتبار مشتری
    // =========================================================================
    @Test
    fun test06_comprehensiveReferences_invoiceReturnsCredits_preservedOnDeleteAndEdit_andBackedUp(): Unit = runBlocking {
        val imgA = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(61), true)
        val imgB = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(62), true)
        val imgC = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(63), true)
        val imgD = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(64), true)

        val customerId = db.customerDao().insertCustomer(
            CustomerEntity(name = "مریم کریمی", phone = "09121112233")
        )
        val itemId = db.inventoryDao().insertItem(makeGoldItem(barcode = "INV-REF-1", title = "گردنبند مروارید", imageUri = imgA))

        // فاکتور فروش دارای ارجاع به imgA و مرجوعی دارای ارجاع به imgB
        val soldItem = InvoiceGoldItem(
            id = "sold_1",
            title = "گردنبند مروارید",
            barcode = "INV-REF-1",
            grossWeight = 5.0,
            netWeight = 5.0,
            carat = 750,
            finalPrice = 50_000_000L,
            imageUri = imgA
        )
        val returnedItem = InvoiceGoldItem(
            id = "ret_1",
            title = "گوشواره مرجوعی",
            barcode = "RET-1",
            grossWeight = 2.0,
            netWeight = 2.0,
            carat = 750,
            finalPrice = 20_000_000L,
            imageUri = imgB
        )
        db.salesInvoiceDao().insertInvoice(
            makeBalancedInvoice("INV-6001", customerId, "مریم کریمی", listOf(soldItem), listOf(returnedItem))
        )

        // اعتبار مشتری دارای ارجاع به imgC در returnedItemsJson
        val creditItem = InvoiceGoldItem(
            id = "cred_1",
            title = "دستبند اعتبار مرجوعی",
            barcode = "CRED-1",
            grossWeight = 3.0,
            netWeight = 3.0,
            carat = 750,
            finalPrice = 30_000_000L,
            imageUri = imgC
        )
        db.customerCreditDao().insertCredit(
            CustomerCreditEntity(
                customerId = customerId,
                customerName = "مریم کریمی",
                customerPhone = "09121112233",
                sourceInvoiceNumber = "INV-6001",
                sourceDateShamsi = "1404/02/10",
                creditKind = CustomerCreditEntity.KIND_FIXED_TOMAN,
                originalAmount = 10_000_000L,
                usedAmount = 0L,
                status = CustomerCreditEntity.STATUS_ACTIVE,
                returnedItemsJson = InvoiceGoldItem.listToJson(listOf(creditItem))
            )
        )

        val vm = GoldCalculatorViewModel(app)

        // تغییر عکس کالای انبار از imgA به imgD -> imgA نباید حذف شود چون در فاکتور ارجاع دارد!
        val existingItem = db.inventoryDao().getAllInventoryList().first { it.id == itemId }
        vm.updateInventoryItem(existingItem.copy(imageUri = imgD))
        Thread.sleep(300)
        assertNotNull("imgA referenced by historical invoice MUST NOT be deleted when item image changes", ProductImageStorage.resolveOriginalFile(app, imgA))
        assertNotNull("imgD is now active on item", ProductImageStorage.resolveOriginalFile(app, imgD))

        // حذف کالای انبار و بررسی پاکسازی امن بر اساس شمارش ارجاعات
        db.inventoryDao().deleteById(itemId)
        ProductImageStorage.deleteImagesIfUnreferenced(app, db, listOf(imgA, imgB, imgC, imgD))

        assertNull("Unreferenced imgD MUST be deleted", ProductImageStorage.resolveOriginalFile(app, imgD))
        assertNotNull("imgA (in invoice itemsJson) MUST remain", ProductImageStorage.resolveOriginalFile(app, imgA))
        assertNotNull("imgB (in invoice returnedItemsJson) MUST remain", ProductImageStorage.resolveOriginalFile(app, imgB))
        assertNotNull("imgC (in customerCredit returnedItemsJson) MUST remain", ProductImageStorage.resolveOriginalFile(app, imgC))

        // تهیه بکاپ ZIP -> هر سه تصویر A, B, C باید در ZIP باشند
        val zipFile = File(app.cacheDir, "test06_refs.zip")
        val exportRes = vm.exportZipBackupToFile(outputFile = zipFile)
        val manifestPaths = exportRes.manifest.images.map { it.path }.toSet()
        assertEquals(setOf(imgA, imgB, imgC), manifestPaths)

        // پاکسازی کامل و بازیابی -> هر سه تصویر A, B, C باید بازیابی شوند
        clearAllTablesAndImageStorage()
        val inspected = ZipBackupManager.inspectBackupFile(app, zipFile).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        val latch = CountDownLatch(1)
        val okRef = AtomicBoolean(false)
        vm.restoreBackup(inspected.payload, replaceExisting = true, stagedZipBackup = inspected) { ok, _ ->
            okRef.set(ok)
            latch.countDown()
        }
        assertTrue(awaitLatch(latch))
        assertTrue(okRef.get())

        assertNotNull("Restored imgA must exist", ProductImageStorage.resolveOriginalFile(app, imgA))
        assertNotNull("Restored imgB must exist", ProductImageStorage.resolveOriginalFile(app, imgB))
        assertNotNull("Restored imgC must exist", ProductImageStorage.resolveOriginalFile(app, imgC))
        zipFile.delete()
        Unit
    }

    // =========================================================================
    // تست ۷: یکپارچگی Snapshot بکاپ هنگام حذف یا ویرایش هم‌زمان کالا
    // =========================================================================
    @Test
    fun test07_concurrentItemDeletionDuringZipBackup_keepsConsistentSnapshot(): Unit = runBlocking {
        val img1 = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(71), true)
        val img2 = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(72), true)

        val id1 = db.inventoryDao().insertItem(makeGoldItem(barcode = "CONC-1", title = "پلاک قلب", imageUri = img1))
        db.inventoryDao().insertItem(makeGoldItem(barcode = "CONC-2", title = "زنجیر فیگارو", imageUri = img2))

        val vm = GoldCalculatorViewModel(app)
        val opId = "test_concurrent_op"
        val snapshot = vm.captureConsistentBackupSnapshot(opId)

        // حین قفل بودن Snapshot، کاربر کالای اول را از دیتابیس حذف می‌کند و درخواست پاکسازی فایل می‌دهد
        db.inventoryDao().deleteById(id1)
        val deletedWhilePinned = ProductImageStorage.deleteImagesIfUnreferenced(app, db, listOf(img1))
        assertEquals("Pinned backup image MUST NOT be deleted concurrently", 0, deletedWhilePinned)
        assertNotNull("Pinned image must still exist on disk", ProductImageStorage.resolveOriginalFile(app, img1))

        // خروجی ZIP از روی Snapshot باید ۱۰۰٪ سالم و دارای هر دو تصویر باشد
        val zipFile = File(app.cacheDir, "test07_concurrent.zip")
        try {
            val exportRes = ZipBackupManager.exportZipBackupToFile(
                context = app,
                customers = snapshot.customers,
                invoices = snapshot.invoices,
                inventory = snapshot.inventory,
                customerCredits = snapshot.customerCredits,
                meltBatches = snapshot.meltBatches,
                cheques = snapshot.cheques,
                priceAlerts = snapshot.priceAlerts,
                storeSettings = snapshot.storeSettings,
                outputFile = zipFile,
                alreadyPinnedOperationId = opId
            )
            assertEquals(2, exportRes.manifest.images.size)
            assertEquals(0, exportRes.missingLocalImagesCount)

            val verifyRes = ZipBackupManager.inspectBackupFile(app, zipFile)
            assertTrue("Snapshot ZIP must verify cleanly: ${verifyRes.exceptionOrNull()}", verifyRes.isSuccess)
            (verifyRes.getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup).cleanupStaging()
        } finally {
            ProductImageStorage.unpinImagesForBackup(opId)
        }

        // پس از پایان بکاپ و آزاد شدن Pin، تصویر بی‌ارجاع قابل حذف است
        val deletedAfterUnpin = ProductImageStorage.deleteImagesIfUnreferenced(app, db, listOf(img1))
        assertEquals(1, deletedAfterUnpin)
        assertNull(ProductImageStorage.resolveOriginalFile(app, img1))
        zipFile.delete()
        Unit
    }

    // =========================================================================
    // تست ۸: تصاویر خراب، دست‌کاری‌شده یا گم‌شده در ZIP -> رد پیش از Commit و حفظ داده‌های فعلی
    // =========================================================================
    @Test
    fun test08_corruptTamperedOrMissingImagesInZip_rejectedBeforeTouchingLiveData(): Unit = runBlocking {
        val liveImg = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(81), true)
        db.inventoryDao().insertItem(makeGoldItem(barcode = "LIVE-8", title = "کالای سالم فعلی", imageUri = liveImg))

        val vm = GoldCalculatorViewModel(app)
        val cleanZip = File(app.cacheDir, "test08_clean.zip")
        val exportRes = vm.exportZipBackupToFile(outputFile = cleanZip)
        val manifestImg = exportRes.manifest.images.first()

        // الف) دست‌کاری ۱ بایت از فایل تصویر در ZIP (مغایرت SHA-256 / CRC32)
        val tamperedZip = File(app.cacheDir, "test08_tampered.zip")
        rebuildZipModifyingEntry(cleanZip, tamperedZip) { name, bytes ->
            if (name == manifestImg.path) {
                bytes.clone().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 0xFF).toByte() }
            } else bytes
        }
        val tamperedInspect = ZipBackupManager.inspectBackupFile(app, tamperedZip)
        assertTrue("Tampered image ZIP MUST be rejected", tamperedInspect.isFailure)

        // ب) حذف فایل تصویر اعلام‌شده در manifest از داخل ZIP
        val missingFileZip = File(app.cacheDir, "test08_missing.zip")
        rebuildZipModifyingEntry(cleanZip, missingFileZip) { name, bytes ->
            if (name == manifestImg.path) null else bytes
        }
        val missingInspect = ZipBackupManager.inspectBackupFile(app, missingFileZip)
        assertTrue("ZIP missing a manifest/referenced image MUST be rejected", missingInspect.isFailure)

        // ج) تصویر غیرقابل Decode (بایت‌های متنی با نام و SHA-256 هماهنگ در manifest)
        val invalidImageZip = File(app.cacheDir, "test08_nonimage.zip")
        val fakeImageBytes = "NOT_A_REAL_WEBP_IMAGE_AT_ALL_12345".toByteArray(StandardCharsets.UTF_8)
        val fakeSha = ProductImageStorage.computeSha256(fakeImageBytes)
        val fakePath = "product_images/img_$fakeSha.webp"
        val backupJson = DataBackupManager.createBackupJson(
            customers = emptyList(),
            invoices = emptyList(),
            inventory = listOf(makeGoldItem(barcode = "FAKE-1", title = "خراب", imageUri = fakePath)),
            customerCredits = emptyList(),
            meltBatches = emptyList(),
            cheques = emptyList(),
            priceAlerts = emptyList(),
            storeSettings = null
        )
        val backupBytes = backupJson.toByteArray(StandardCharsets.UTF_8)
        val fakeCrc = CRC32().apply { update(fakeImageBytes) }.value
        val fakeManifest = """
            {
              "format": "${ZipBackupManager.FORMAT_IDENTIFIER}",
              "formatVersion": ${ZipBackupManager.CURRENT_FORMAT_VERSION},
              "backupJsonVersion": 4,
              "createdAtShamsi": "1404/02/10",
              "timestamp": 1745000000000,
              "backupJsonSize": ${backupBytes.size},
              "backupJsonSha256": "${ProductImageStorage.computeSha256(backupBytes)}",
              "images": [{
                "path": "$fakePath",
                "fileName": "img_$fakeSha.webp",
                "size": ${fakeImageBytes.size},
                "crc32": $fakeCrc,
                "sha256": "$fakeSha"
              }]
            }
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        ZipOutputStream(FileOutputStream(invalidImageZip)).use { zos ->
            zos.putNextEntry(ZipEntry(ZipBackupManager.ENTRY_BACKUP_JSON)); zos.write(backupBytes); zos.closeEntry()
            zos.putNextEntry(ZipEntry(ZipBackupManager.ENTRY_MANIFEST_JSON)); zos.write(fakeManifest); zos.closeEntry()
            val ie = ZipEntry(fakePath).apply {
                method = ZipEntry.STORED
                size = fakeImageBytes.size.toLong()
                compressedSize = fakeImageBytes.size.toLong()
                crc = fakeCrc
            }
            zos.putNextEntry(ie); zos.write(fakeImageBytes); zos.closeEntry()
        }
        val nonImgInspect = ZipBackupManager.inspectBackupFile(app, invalidImageZip)
        assertTrue("Non-decodable image bytes MUST be rejected", nonImgInspect.isFailure)

        // اطمینان از سالم ماندن ۱۰۰٪ داده‌ها و تصویر فعلی
        assertEquals(1, db.inventoryDao().getAllInventoryList().size)
        assertNotNull(ProductImageStorage.resolveOriginalFile(app, liveImg))

        cleanZip.delete(); tamperedZip.delete(); missingFileZip.delete(); invalidImageZip.delete()
        Unit
    }

    // =========================================================================
    // تست ۹: مقابله با Zip Slip، فایل‌های غیرمجاز و Thumbnail داخل ZIP
    // =========================================================================
    @Test
    fun test09_zipSlipAndDisallowedEntries_blockedWithZeroEscapedFiles(): Unit = runBlocking {
        val maliciousEntryNames = listOf(
            "../evil_escape.webp",
            "product_images/../../escaped.txt",
            "product_images/thumbs/img_abc.webp",
            "evil_script.sh",
            "/absolute/path.webp"
        )
        val dummyBytes = createDistinctWebpBytes(91)
        maliciousEntryNames.forEachIndexed { idx, badName ->
            val badZip = File(app.cacheDir, "test09_malicious_$idx.zip")
            ZipOutputStream(FileOutputStream(badZip)).use { zos ->
                zos.putNextEntry(ZipEntry(badName))
                zos.write(dummyBytes)
                zos.closeEntry()
            }
            val result = ZipBackupManager.inspectBackupFile(app, badZip)
            assertTrue("Malicious ZIP entry '$badName' MUST be rejected", result.isFailure)
            assertFalse("No file must escape to filesDir", File(app.filesDir, "evil_escape.webp").exists())
            assertFalse("No file must escape to filesDir", File(app.filesDir, "escaped.txt").exists())
            badZip.delete()
        }
    }

    // =========================================================================
    // تست ۱۰: شکست بازیابی و شبیه‌سازی کرش (قبل و بعد از Commit) + بازیابی ژورنال در اجرای مجدد
    // =========================================================================
    @Test
    fun test10_failedRestoreAndCrashRecovery_preservesExistingDataAndCleansOrphans(): Unit = runBlocking {
        val origImg = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(101), true)
        db.customerDao().insertCustomer(CustomerEntity(name = "مشتری اصلی فعلی", phone = "09120000101"))
        db.inventoryDao().insertItem(makeGoldItem(barcode = "ORIG-101", title = "کالای اصلی", imageUri = origImg))

        // ساخت یک ZIP پشتیبان جدید با تصویر متفاوت
        val newImgBytes = createDistinctWebpBytes(102)
        val newImgSha = ProductImageStorage.computeSha256(newImgBytes)
        val newImgRef = "product_images/img_$newImgSha.webp"
        val backupDir = ProductImageStorage.getImagesDir(app)
        val tempNewFile = File(backupDir, "img_$newImgSha.webp").apply { writeBytes(newImgBytes) }
        val newZip = File(app.cacheDir, "test10_new.zip")
        ZipBackupManager.exportZipBackupToFile(
            context = app,
            customers = listOf(CustomerEntity(id = 10, name = "مشتری بکاپ جدید", phone = "09129999999")),
            invoices = emptyList(),
            inventory = listOf(makeGoldItem(id = 20, barcode = "NEW-202", title = "کالای بکاپ", imageUri = newImgRef)),
            customerCredits = emptyList(),
            meltBatches = emptyList(),
            cheques = emptyList(),
            priceAlerts = emptyList(),
            storeSettings = null,
            outputFile = newZip
        )
        // حذف فایل موقت از فضای زنده تا فقط origImg در فضای زنده باشد
        tempNewFile.delete()
        assertNull(ProductImageStorage.resolveOriginalFile(app, newImgRef))

        // الف) شبیه‌سازی کرش درست قبل از Commit تراکنش Room
        val inspected = ZipBackupManager.inspectBackupFile(app, newZip).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        val vm = GoldCalculatorViewModel(app)
        vm.onBeforeRestoreDbCommitForTest = {
            throw IllegalStateException("شبیه‌سازی کرش ناگهانی پیش از Commit دیتابیس")
        }

        val latch = CountDownLatch(1)
        val okRef = AtomicBoolean(true)
        vm.restoreBackup(inspected.payload, replaceExisting = true, stagedZipBackup = inspected) { ok, _ ->
            okRef.set(ok)
            latch.countDown()
        }
        assertTrue(awaitLatch(latch))
        assertFalse("Restore must report failure on crash", okRef.get())

        // داده‌ها و تصویر قبلی باید ۱۰۰٪ سالم باقی مانده باشند و تصویر یتیم جدید پاک شده باشد
        assertEquals(listOf("مشتری اصلی فعلی"), db.customerDao().getAllCustomersList().map { it.name })
        assertEquals(listOf("ORIG-101"), db.inventoryDao().getAllInventoryList().map { it.barcode })
        assertNotNull("Original image MUST remain intact after failed restore", ProductImageStorage.resolveOriginalFile(app, origImg))
        assertNull("Newly added orphan image from failed restore MUST be rolled back", ProductImageStorage.resolveOriginalFile(app, newImgRef))

        // ب) شبیه‌سازی کرش ناتمام در وضعیت COMMITTING (با فایل یتیم و پوشه Staging) و اجرای recoverInterruptedOperations
        val orphanRef = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(103), true)
        val fakeStagingDir = File(ProductImageStorage.getStagingRootDir(app), "restore_crashed_123").apply {
            mkdirs()
            File(this, "partial.tmp").writeText("leftover")
        }
        ProductImageStorage.writeRestoreJournal(
            context = app,
            operationId = "crash_op_1",
            state = ProductImageStorage.JOURNAL_STATE_COMMITTING,
            replaceExisting = true,
            addedCanonicalRefs = listOf(orphanRef)
        )
        val recovery1 = ProductImageStorage.recoverInterruptedOperations(app, db)
        assertEquals(ProductImageStorage.JOURNAL_STATE_COMMITTING, recovery1.recoveredJournalState)
        assertEquals(1, recovery1.cleanedOrphanImages)
        assertFalse("Leftover staging dir must be removed", fakeStagingDir.exists())
        assertNull("Orphan image from interrupted COMMITTING must be removed", ProductImageStorage.resolveOriginalFile(app, orphanRef))
        assertNotNull("Live referenced image MUST survive crash recovery", ProductImageStorage.resolveOriginalFile(app, origImg))

        // ج) شبیه‌سازی کرش ناتمام پس از Commit (وضعیت COMMITTED + replaceExisting=true) با تصویر قدیمی بی‌ارجاع
        val staleOldRef = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(104), true)
        ProductImageStorage.writeRestoreJournal(
            context = app,
            operationId = "crash_op_2",
            state = ProductImageStorage.JOURNAL_STATE_COMMITTED,
            replaceExisting = true,
            addedCanonicalRefs = emptyList()
        )
        val recovery2 = ProductImageStorage.recoverInterruptedOperations(app, db)
        assertEquals(ProductImageStorage.JOURNAL_STATE_COMMITTED, recovery2.recoveredJournalState)
        assertNull("Stale unreferenced image must be swept after interrupted post-commit", ProductImageStorage.resolveOriginalFile(app, staleOldRef))
        assertNotNull("Live referenced image MUST still exist", ProductImageStorage.resolveOriginalFile(app, origImg))

        newZip.delete()
        Unit
    }

    // =========================================================================
    // تست ۱۱: بازیابی حالت Merge با تصویر مشترک و متمایز بدون تداخل نام فایل
    // =========================================================================
    @Test
    fun test11_mergeRestore_noFilenameCollisions_preservesExistingAndMergedImages(): Unit = runBlocking {
        val imgExisting = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(111), true)
        val imgShared = ProductImageStorage.saveWebpBytesContentAddressed(app, createDistinctWebpBytes(112), true)
        val imgBackupOnlyBytes = createDistinctWebpBytes(113)
        val imgBackupOnlyRef = ProductImageStorage.saveWebpBytesContentAddressed(app, imgBackupOnlyBytes, true)

        // تهیه فایل ZIP شامل imgBackupOnly و imgShared
        val mergeZip = File(app.cacheDir, "test11_merge.zip")
        ZipBackupManager.exportZipBackupToFile(
            context = app,
            customers = emptyList(),
            invoices = emptyList(),
            inventory = listOf(
                makeGoldItem(id = 1, barcode = "MRG-NEW-1", title = "دستبند جدید بکاپ", imageUri = imgBackupOnlyRef),
                makeGoldItem(id = 2, barcode = "MRG-SH-2", title = "النگو مشترک بکاپ", imageUri = imgShared)
            ),
            customerCredits = emptyList(),
            meltBatches = emptyList(),
            cheques = emptyList(),
            priceAlerts = emptyList(),
            storeSettings = null,
            outputFile = mergeZip
        )

        // پاک کردن imgBackupOnly از دستگاه فعلی و ثبت داده‌های فعلی
        ProductImageStorage.deleteImagesIfUnreferenced(app, db, listOf(imgBackupOnlyRef))
        db.inventoryDao().insertItem(makeGoldItem(barcode = "EX-1", title = "کالای موجود دستگاه", imageUri = imgExisting))
        db.inventoryDao().insertItem(makeGoldItem(barcode = "EX-SH", title = "النگو مشترک دستگاه", imageUri = imgShared))

        val vm = GoldCalculatorViewModel(app)
        val inspected = ZipBackupManager.inspectBackupFile(app, mergeZip).getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
        val latch = CountDownLatch(1)
        val okRef = AtomicBoolean(false)
        val msgRef = AtomicReference("")
        vm.restoreBackup(inspected.payload, replaceExisting = false, stagedZipBackup = inspected) { ok, msg ->
            okRef.set(ok)
            msgRef.set(msg)
            latch.countDown()
        }
        assertTrue(awaitLatch(latch))
        assertTrue("Merge restore must succeed: ${msgRef.get()}", okRef.get())

        val allAfter = db.inventoryDao().getAllInventoryList()
        assertEquals("Merge must preserve existing 2 items + add 2 new items", 4, allAfter.size)
        assertNotNull(ProductImageStorage.resolveOriginalFile(app, imgExisting))
        assertNotNull(ProductImageStorage.resolveOriginalFile(app, imgShared))
        assertNotNull(ProductImageStorage.resolveOriginalFile(app, imgBackupOnlyRef))
        assertNotNull(ProductImageStorage.resolveThumbnailFile(app, imgBackupOnlyRef))
        mergeZip.delete()
        Unit
    }

    // =========================================================================
    // تست ۱۲: بازیابی سازگار با فایل پشتیبان قدیمی JSON و گزارش دقیق تصاویر ناموجود
    // =========================================================================
    @Test
    fun test12_legacyJsonBackupRestore_succeedsAndReportsMissingImagesClearly(): Unit = runBlocking {
        val legacyJson = DataBackupManager.createBackupJson(
            customers = listOf(CustomerEntity(id = 1, name = "حسین رضایی", phone = "09123334455")),
            invoices = emptyList(),
            inventory = listOf(
                makeGoldItem(
                    id = 5,
                    barcode = "LEG-001",
                    title = "زنجیر قدیمی",
                    imageUri = "file:///data/user/0/com.example/files/product_images/gold_img_not_on_disk.webp"
                )
            ),
            customerCredits = emptyList(),
            meltBatches = emptyList(),
            cheques = emptyList(),
            priceAlerts = emptyList(),
            storeSettings = null
        )
        val legacyJsonFile = File(app.cacheDir, "test12_legacy.json").apply { writeText(legacyJson, StandardCharsets.UTF_8) }

        val inspectRes = ZipBackupManager.inspectBackupFile(app, legacyJsonFile)
        assertTrue("Legacy JSON inspect must succeed: ${inspectRes.exceptionOrNull()}", inspectRes.isSuccess)
        val legacyInspect = inspectRes.getOrThrow() as ZipBackupManager.InspectedBackup.LegacyJsonBackup
        assertEquals(1, legacyInspect.referencedImagesCount)
        assertEquals(1, legacyInspect.missingLocalImagesCount)

        val vm = GoldCalculatorViewModel(app)
        val latch = CountDownLatch(1)
        val okRef = AtomicBoolean(false)
        val msgRef = AtomicReference("")
        vm.restoreBackup(legacyInspect.payload, replaceExisting = true, stagedZipBackup = null) { ok, msg ->
            okRef.set(ok)
            msgRef.set(msg)
            latch.countDown()
        }
        assertTrue(awaitLatch(latch))
        assertTrue("Legacy JSON restore must succeed: ${msgRef.get()}", okRef.get())
        assertEquals(1, db.inventoryDao().getAllInventoryList().size)
        assertEquals(1, db.customerDao().getAllCustomersList().size)
        assertEquals("product_images/gold_img_not_on_disk.webp", db.inventoryDao().getAllInventoryList().first().imageUri)
        legacyJsonFile.delete()
        Unit
    }

    // =========================================================================
    // تست ۱۳: تست مقیاس‌پذیری و کارایی با ۱۰۰، ۱۰۰۰ و ۵۰۰۰ تصویر واقعی
    // =========================================================================
    @Test
    fun test13_scaleAndPerformance_100_1000_and_5000_images(): Unit = runBlocking {
        val tiers = listOf(100, 1_000, 5_000)
        val runtime = Runtime.getRuntime()

        for (count in tiers) {
            clearAllTablesAndImageStorage()
            System.gc()
            val memBeforeBytes = runtime.totalMemory() - runtime.freeMemory()

            val genStartMs = System.currentTimeMillis()
            val items = ArrayList<GoldItemEntity>(count)
            for (i in 1..count) {
                val bytes = createFastUniqueValidWebpBytes(seed = i + count * 10)
                // تولید فایل با نام SHA-256 بدون نیاز به تولید ۵۰۰۰ Thumbnail هنگام ساخت داده تست
                val ref = ProductImageStorage.saveWebpBytesContentAddressed(app, bytes, createThumbnail = false)
                items.add(
                    makeGoldItem(
                        id = i.toLong(),
                        barcode = "SC-$count-$i",
                        title = "کالای تست $i",
                        imageUri = ref
                    )
                )
            }
            val genElapsedMs = System.currentTimeMillis() - genStartMs

            val zipFile = File(app.cacheDir, "scale_backup_$count.zip")
            val exportStartMs = System.currentTimeMillis()
            val exportRes = ZipBackupManager.exportZipBackupToFile(
                context = app,
                customers = emptyList(),
                invoices = emptyList(),
                inventory = items,
                customerCredits = emptyList(),
                meltBatches = emptyList(),
                cheques = emptyList(),
                priceAlerts = emptyList(),
                storeSettings = null,
                outputFile = zipFile
            )
            val exportElapsedMs = System.currentTimeMillis() - exportStartMs
            val memAfterExportBytes = runtime.totalMemory() - runtime.freeMemory()

            assertEquals("All $count unique images must be in manifest", count, exportRes.manifest.images.size)
            assertEquals("Zero images missing during $count export", 0, exportRes.missingLocalImagesCount)

            val inspectStartMs = System.currentTimeMillis()
            val inspectRes = ZipBackupManager.inspectBackupFile(app, zipFile)
            val inspectElapsedMs = System.currentTimeMillis() - inspectStartMs
            val memAfterInspectBytes = runtime.totalMemory() - runtime.freeMemory()

            assertTrue("Inspect of $count-image ZIP must succeed: ${inspectRes.exceptionOrNull()}", inspectRes.isSuccess)
            val zipBackup = inspectRes.getOrThrow() as ZipBackupManager.InspectedBackup.ZipBackup
            assertEquals(count, zipBackup.stagedImageFilesByPath.size)
            assertEquals(count, zipBackup.payload.inventory.size)

            // شبیه‌سازی پاکسازی و Commit استیج‌شده برای بررسی صحت انتقال کامل فایل‌ها
            ProductImageStorage.getImagesDir(app).deleteRecursively()
            val commitStartMs = System.currentTimeMillis()
            var committedCount = 0
            for (entry in zipBackup.manifest.images) {
                val staged = zipBackup.stagedImageFilesByPath[entry.path]
                assertNotNull(staged)
                ProductImageStorage.commitStagedImageFile(app, staged!!, entry.sha256)
                committedCount++
            }
            val commitElapsedMs = System.currentTimeMillis() - commitStartMs
            assertEquals(count, committedCount)

            zipBackup.cleanupStaging()
            zipFile.delete()

            val peakDeltaMb = (maxOf(memAfterExportBytes, memAfterInspectBytes) - memBeforeBytes).coerceAtLeast(0L) / (1024.0 * 1024.0)
            println(
                "SCALE_BENCHMARK [$count images]: " +
                    "setup=${genElapsedMs}ms | exportZip=${exportElapsedMs}ms | inspectVerify=${inspectElapsedMs}ms | " +
                    "commitStaged=${commitElapsedMs}ms | zipBytes=${exportRes.totalZipBytes} | heapDeltaMB=${String.format(java.util.Locale.US, "%.2f", peakDeltaMb)}"
            )
        }
    }

    private fun rebuildZipModifyingEntry(
        sourceZip: File,
        targetZip: File,
        transform: (name: String, bytes: ByteArray) -> ByteArray?
    ) {
        ZipFile(sourceZip).use { zf ->
            ZipOutputStream(FileOutputStream(targetZip)).use { zos ->
                val entries = zf.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val rawBytes = zf.getInputStream(entry).use { it.readBytes() }
                    val newBytes = transform(entry.name, rawBytes) ?: continue
                    val outEntry = ZipEntry(entry.name)
                    if (entry.method == ZipEntry.STORED) {
                        outEntry.method = ZipEntry.STORED
                        outEntry.size = newBytes.size.toLong()
                        outEntry.compressedSize = newBytes.size.toLong()
                        outEntry.crc = CRC32().apply { update(newBytes) }.value
                    } else {
                        outEntry.method = ZipEntry.DEFLATED
                    }
                    zos.putNextEntry(outEntry)
                    zos.write(newBytes)
                    zos.closeEntry()
                }
            }
        }
    }
}
