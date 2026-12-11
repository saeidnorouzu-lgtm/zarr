package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import com.example.data.db.AppDatabase
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32

/**
 * مدیریت متمرکز تصاویر کالاهای انبار با نام‌گذاری مبتنی بر محتوا (SHA-256)،
 * تولید و بازسازی Thumbnail، Resolver واحد مسیرهای نسبی/قدیمی، شمارش جامع ارجاعات
 * (انبار، فاکتورها، مرجوعی‌ها و اعتبارات) و بازیابی خودکار عملیات نیمه‌تمام.
 */
object ProductImageStorage {

    private const val TAG = "ProductImageStorage"

    const val IMAGES_DIR_NAME = "product_images"
    const val THUMBS_DIR_NAME = "product_images_thumbs"
    const val STAGING_DIR_NAME = "backup_staging"
    const val RESTORE_JOURNAL_FILE = "restore_journal.json"

    const val MAX_ORIGINAL_DIMENSION = 1024
    const val ORIGINAL_WEBP_QUALITY = 82
    const val MAX_THUMB_DIMENSION = 192
    const val THUMB_WEBP_QUALITY = 75

    const val MAX_SINGLE_IMAGE_BYTES = 25L * 1024L * 1024L

    private val SAFE_IMAGE_FILENAME_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*\\.(webp|png|jpg|jpeg)$", RegexOption.IGNORE_CASE)
    private val CONTENT_ADDRESSED_FILENAME_REGEX = Regex("^img_[0-9a-f]{64}\\.webp$")

    // قفل ارجاعات فعال برای محافظت از تصاویر در حین تهیه هم‌زمان فایل پشتیبان
    private val activeBackupPinnedRefs = ConcurrentHashMap<String, Set<String>>()
    // ردیابی پوشه‌های Staging و عملیات بازیابی فعال در فرآیند جاری (جلوگیری از حذف توسط Recovery هم‌زمان)
    private val activeStagingDirNames = ConcurrentHashMap.newKeySet<String>()
    private val activeRestoreOperationIds = ConcurrentHashMap.newKeySet<String>()
    private val fileMutationLock = Any()

    fun registerActiveStagingDir(dir: File) {
        activeStagingDirNames.add(dir.name)
    }

    fun unregisterActiveStagingDir(dir: File) {
        activeStagingDirNames.remove(dir.name)
    }

    fun registerActiveRestoreOperation(operationId: String) {
        activeRestoreOperationIds.add(operationId)
    }

    fun unregisterActiveRestoreOperation(operationId: String) {
        activeRestoreOperationIds.remove(operationId)
    }

    fun getImagesDir(context: Context): File =
        File(context.filesDir, IMAGES_DIR_NAME).apply { if (!exists()) mkdirs() }

    fun getThumbsDir(context: Context): File =
        File(context.filesDir, THUMBS_DIR_NAME).apply { if (!exists()) mkdirs() }

    fun getStagingRootDir(context: Context): File =
        File(context.filesDir, STAGING_DIR_NAME).apply { if (!exists()) mkdirs() }

    fun isSafeFileName(fileName: String): Boolean {
        if (fileName.isBlank() || fileName.length > 160) return false
        if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..") || fileName.contains('\u0000')) {
            return false
        }
        return SAFE_IMAGE_FILENAME_REGEX.matches(fileName)
    }

    /**
     * تبدیل هر مسیر نسبی معتبر (`product_images/xxx.webp`) یا مسیر مطلق قدیمی
     * (`file:///data/user/0/.../product_images/xxx.webp`) به ارجاع نسبی پایدار.
     * هرگونه مسیر خارج از پوشه مجاز `product_images` یا دارای پیمایش مسیر (`..`) رد می‌شود.
     */
    fun normalizeToCanonicalRef(rawRef: String?): String? {
        val trimmed = rawRef?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains('\u0000') || trimmed.contains('\\') || trimmed.contains("..")) return null

        val lower = trimmed.lowercase()
        // پذیرش مسیر نسبی استاندارد
        if (lower.startsWith("$IMAGES_DIR_NAME/")) {
            val fileName = trimmed.substring(IMAGES_DIR_NAME.length + 1)
            return if (isSafeFileName(fileName)) "$IMAGES_DIR_NAME/$fileName" else null
        }

        // پذیرش مسیر مطلق قدیمی ذخیره‌شده توسط نسخه‌های قبلی (فقط اگر دقیقاً داخل پوشه product_images باشد)
        val marker = "/$IMAGES_DIR_NAME/"
        val markerIdx = trimmed.lastIndexOf(marker)
        if (markerIdx >= 0) {
            val prefix = trimmed.substring(0, markerIdx)
            val isAllowedScheme = prefix.startsWith("file://") || prefix.startsWith("/")
            if (!isAllowedScheme) return null
            val rawLeaf = trimmed.substring(markerIdx + marker.length)
            val cleanLeaf = rawLeaf.substringBefore('?').substringBefore('#')
            return if (isSafeFileName(cleanLeaf)) "$IMAGES_DIR_NAME/$cleanLeaf" else null
        }

        return null
    }

    /**
     * استخراج نام فایل امن از ارجاع نرمال‌شده
     */
    fun extractSafeFileName(rawRef: String?): String? {
        val canonical = normalizeToCanonicalRef(rawRef) ?: return null
        val fileName = canonical.removePrefix("$IMAGES_DIR_NAME/")
        return if (isSafeFileName(fileName)) fileName else null
    }

    /**
     * بررسی امنیتی محصور بودن فایل درون پوشه مجاز (جلوگیری از Path Traversal)
     */
    fun isFileStrictlyInsideDir(baseDir: File, candidate: File): Boolean {
        return try {
            val baseCanonical = baseDir.canonicalPath
            val candidateCanonical = candidate.canonicalPath
            val prefix = if (baseCanonical.endsWith(File.separator)) baseCanonical else baseCanonical + File.separator
            candidateCanonical.startsWith(prefix)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Resolver مرکزی فایل اصلی تصویر (هم برای مسیر نسبی جدید و هم مسیر مطلق قدیمی).
     * مسیرهای خارج از پوشه مجاز `product_images` همیشه null برمی‌گردانند.
     */
    fun resolveOriginalFile(context: Context, rawRef: String?): File? {
        val fileName = extractSafeFileName(rawRef) ?: return null
        val dir = getImagesDir(context)
        val file = File(dir, fileName)
        if (!isFileStrictlyInsideDir(dir, file)) return null
        return if (file.exists() && file.isFile && file.length() > 0L) file else null
    }

    /**
     * Resolver مرکزی فایل Thumbnail متناظر با تصویر اصلی.
     */
    fun resolveThumbnailFile(context: Context, rawRef: String?): File? {
        val fileName = extractSafeFileName(rawRef) ?: return null
        val thumbsDir = getThumbsDir(context)
        val thumbName = thumbnailFileNameFor(fileName)
        val file = File(thumbsDir, thumbName)
        if (!isFileStrictlyInsideDir(thumbsDir, file)) return null
        return if (file.exists() && file.isFile && file.length() > 0L) file else null
    }

    fun thumbnailFileNameFor(originalFileName: String): String {
        val base = originalFileName.substringBeforeLast('.')
        return "${base}_thumb.webp"
    }

    /**
     * Resolver واحد جهت نمایش تصویر در Coil و رابط کاربری.
     * - اگر [preferThumbnail] برابر true باشد ابتدا Thumbnail را برمی‌گرداند و در نبود آن به فایل اصلی برمی‌گردد.
     * - هیچ مسیر محلی خارج از پوشه مجاز `product_images` را نمی‌پذیرد.
     */
    fun resolveDisplayModel(context: Context, rawRef: String?, preferThumbnail: Boolean): File? {
        if (preferThumbnail) {
            resolveThumbnailFile(context, rawRef)?.let { return it }
        }
        return resolveOriginalFile(context, rawRef)
    }

    /**
     * ساخت یا اطمینان از وجود Thumbnail (حداکثر ضلع ۱۹۲ پیکسل، WebP با کیفیت ۷۵ و حفظ نسبت ابعاد)
     */
    fun ensureThumbnailExists(context: Context, rawRef: String?): File? {
        val original = resolveOriginalFile(context, rawRef) ?: return null
        val fileName = extractSafeFileName(rawRef) ?: return null
        val thumbsDir = getThumbsDir(context)
        val targetThumb = File(thumbsDir, thumbnailFileNameFor(fileName))
        if (!isFileStrictlyInsideDir(thumbsDir, targetThumb)) return null
        if (targetThumb.exists() && targetThumb.isFile && targetThumb.length() > 0L) {
            return targetThumb
        }
        return generateThumbnailFromOriginalFile(original, targetThumb)
    }

    suspend fun ensureThumbnailExistsAsync(context: Context, rawRef: String?): File? =
        withContext(Dispatchers.IO) { ensureThumbnailExists(context, rawRef) }

    fun generateThumbnailFromOriginalFile(originalFile: File, targetThumbFile: File): File? {
        return try {
            if (!originalFile.exists() || !originalFile.isFile || originalFile.length() <= 0L) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(originalFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val halfH = bounds.outHeight / 2
            val halfW = bounds.outWidth / 2
            while ((halfH / sampleSize) >= MAX_THUMB_DIMENSION && (halfW / sampleSize) >= MAX_THUMB_DIMENSION) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(originalFile.absolutePath, decodeOpts) ?: return null
            try {
                val (targetW, targetH) = computeAspectPreservingSize(decoded.width, decoded.height, MAX_THUMB_DIMENSION)
                val thumbBitmap = if (targetW != decoded.width || targetH != decoded.height) {
                    Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                } else {
                    decoded
                }
                try {
                    targetThumbFile.parentFile?.mkdirs()
                    val tempFile = File(targetThumbFile.parentFile, "${targetThumbFile.name}.${System.nanoTime()}.tmp")
                    try {
                        FileOutputStream(tempFile).use { out ->
                            val ok = thumbBitmap.compress(webpLossyFormat(), THUMB_WEBP_QUALITY, out)
                            if (!ok) {
                                tempFile.delete()
                                return null
                            }
                            out.flush()
                        }
                        if (!tempFile.renameTo(targetThumbFile)) {
                            tempFile.copyTo(targetThumbFile, overwrite = true)
                            tempFile.delete()
                        }
                        if (targetThumbFile.exists() && targetThumbFile.length() > 0L) targetThumbFile else null
                    } catch (e: Exception) {
                        tempFile.delete()
                        throw e
                    }
                } finally {
                    if (thumbBitmap !== decoded) {
                        thumbBitmap.recycle()
                    }
                }
            } finally {
                decoded.recycle()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail generation failed: ${e::class.java.simpleName}")
            null
        }
    }

    fun computeAspectPreservingSize(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return Pair(1, 1)
        val maxCurrent = maxOf(width, height)
        if (maxCurrent <= maxSide) return Pair(width, height)
        val scale = maxSide.toFloat() / maxCurrent.toFloat()
        val newW = kotlin.math.round(width * scale).toInt().coerceAtLeast(1)
        val newH = kotlin.math.round(height * scale).toInt().coerceAtLeast(1)
        return Pair(newW, newH)
    }

    fun webpLossyFormat(): Bitmap.CompressFormat {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
    }

    /**
     * ذخیره تصویر WebP با نام‌گذاری مبتنی بر محتوا (`img_<sha256>.webp`).
     * در صورت وجود فایل هم‌نام، صحت SHA-256 آن بررسی می‌شود و در صورت خرابی بازنویسی اتمی می‌گردد.
     * همچنین Thumbnail آن به‌طور خودکار ایجاد می‌شود.
     */
    fun saveWebpBytesContentAddressed(
        context: Context,
        webpBytes: ByteArray,
        createThumbnail: Boolean = true
    ): String {
        require(webpBytes.isNotEmpty() && webpBytes.size <= MAX_SINGLE_IMAGE_BYTES) {
            "حجم فایل تصویر نامعتبر است."
        }
        val sha256 = computeSha256(webpBytes)
        val fileName = "img_${sha256}.webp"
        val canonicalRef = "$IMAGES_DIR_NAME/$fileName"

        synchronized(fileMutationLock) {
            val dir = getImagesDir(context)
            val destFile = File(dir, fileName)
            val alreadyValid = destFile.exists() &&
                destFile.isFile &&
                destFile.length() == webpBytes.size.toLong() &&
                computeSha256(destFile) == sha256

            if (!alreadyValid) {
                val tmp = File(dir, "$fileName.${System.nanoTime()}.tmp")
                try {
                    FileOutputStream(tmp).use { fos ->
                        fos.write(webpBytes)
                        fos.flush()
                    }
                    if (!tmp.renameTo(destFile)) {
                        tmp.copyTo(destFile, overwrite = true)
                        tmp.delete()
                    }
                } catch (e: Exception) {
                    tmp.delete()
                    throw e
                }
            }
        }

        if (createThumbnail) {
            ensureThumbnailExists(context, canonicalRef)
        }
        return canonicalRef
    }

    /**
     * ذخیره یک فایل تصویر معتبر موجود (مثلاً از staging) به‌صورت Content-Addressed.
     * بازگشتی: (canonicalRef, wasNewlyCreated)
     */
    fun commitStagedImageFile(
        context: Context,
        stagedFile: File,
        expectedSha256: String
    ): Pair<String, Boolean> {
        val cleanSha = expectedSha256.lowercase()
        val fileName = "img_${cleanSha}.webp"
        val canonicalRef = "$IMAGES_DIR_NAME/$fileName"

        synchronized(fileMutationLock) {
            val dir = getImagesDir(context)
            val destFile = File(dir, fileName)
            if (!isFileStrictlyInsideDir(dir, destFile)) {
                throw SecurityException("مسیر تصویر خارج از پوشه مجاز است.")
            }

            val alreadyValid = destFile.exists() &&
                destFile.isFile &&
                destFile.length() == stagedFile.length() &&
                computeSha256(destFile) == cleanSha

            if (alreadyValid) {
                return Pair(canonicalRef, false)
            }

            val tmp = File(dir, "$fileName.${System.nanoTime()}.tmp")
            try {
                FileInputStream(stagedFile).use { input ->
                    FileOutputStream(tmp).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                        output.flush()
                    }
                }
                if (!tmp.renameTo(destFile)) {
                    tmp.copyTo(destFile, overwrite = true)
                    tmp.delete()
                }
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
            return Pair(canonicalRef, true)
        }
    }

    /**
     * اعتبارسنجی سلامت فایل تصویر (اندازه معتبر، هدر WebP/تصویر سالم و قابلیت دکود ابعاد)
     */
    fun isValidImageFile(file: File): Boolean {
        if (!file.exists() || !file.isFile) return false
        val len = file.length()
        if (len < 12L || len > MAX_SINGLE_IMAGE_BYTES) return false

        // بررسی هدر معتبر فایل (WebP / PNG / JPEG)
        val header = ByteArray(12)
        val read = try {
            FileInputStream(file).use { it.read(header) }
        } catch (_: Exception) {
            return false
        }
        if (read < 12) return false

        val isWebp = header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        val isPng = header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
        val isJpeg = header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        if (!isWebp && !isPng && !isJpeg) return false

        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            opts.outWidth > 0 && opts.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }

    fun isContentAddressedFileName(fileName: String): Boolean =
        CONTENT_ADDRESSED_FILENAME_REGEX.matches(fileName)

    fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().toHexLower()
    }

    fun computeSha256(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).toHexLower()
    }

    fun computeCrc32AndSha256(file: File): Triple<Long, Long, String> {
        val crc = CRC32()
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        var total = 0L
        FileInputStream(file).use { fis ->
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                crc.update(buf, 0, n)
                md.update(buf, 0, n)
                total += n
            }
        }
        return Triple(total, crc.value, md.digest().toHexLower())
    }

    private fun ByteArray.toHexLower(): String {
        val chars = CharArray(size * 2)
        val hex = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    // =========================================================================
    // مدیریت جامع ارجاعات تصویر در کل دیتابیس (انبار، فاکتورها، مرجوعی‌ها و اعتبارات)
    // =========================================================================

    private fun extractImageRefsFromGoldItemsJson(rawJson: String): List<String> {
        if (rawJson.isBlank() || rawJson.trim() == "[]") return emptyList()
        return try {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val raw = obj.optString("imageUri", "").trim()
                    if (raw.isNotEmpty()) {
                        normalizeToCanonicalRef(raw)?.let { add(it) }
                    }
                }
            }
        } catch (_: Exception) {
            // fallback امن با پارسر استاندارد مدل
            InvoiceGoldItem.listFromJson(rawJson)
                .mapNotNull { normalizeToCanonicalRef(it.imageUri) }
        }
    }

    private fun rewriteGoldItemsJsonImageRefs(
        rawJson: String,
        transform: (String) -> String
    ): String {
        if (rawJson.isBlank() || rawJson.trim() == "[]") return rawJson
        return try {
            val arr = JSONArray(rawJson)
            var changed = false
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val current = obj.optString("imageUri", "").trim()
                if (current.isNotEmpty()) {
                    val updated = transform(current)
                    if (updated != current) {
                        obj.put("imageUri", updated)
                        changed = true
                    }
                }
            }
            if (changed) arr.toString() else rawJson
        } catch (_: Exception) {
            rawJson
        }
    }

    /**
     * استخراج مجموعه تمام ارجاعات معتبر تصویر از:
     * 1) جدول انبار (`GoldItemEntity.imageUri`)
     * 2) اقلام فاکتورها (`SalesInvoiceEntity.itemsJson`)
     * 3) اقلام مرجوعی فاکتورها (`SalesInvoiceEntity.returnedItemsJson`)
     * 4) اقلام اعتبارات مشتریان (`CustomerCreditEntity.returnedItemsJson`)
     */
    fun collectAllReferencedImageRefs(
        inventory: List<GoldItemEntity>,
        invoices: List<SalesInvoiceEntity>,
        customerCredits: List<CustomerCreditEntity>
    ): Set<String> {
        val refs = LinkedHashSet<String>()
        for (item in inventory) {
            normalizeToCanonicalRef(item.imageUri)?.let { refs.add(it) }
        }
        for (inv in invoices) {
            refs.addAll(extractImageRefsFromGoldItemsJson(inv.itemsJson))
            refs.addAll(extractImageRefsFromGoldItemsJson(inv.returnedItemsJson))
        }
        for (credit in customerCredits) {
            refs.addAll(extractImageRefsFromGoldItemsJson(credit.returnedItemsJson))
        }
        return refs
    }

    /**
     * شمارش تعداد ارجاعات هر فایل تصویر (برای تشخیص تصاویر مشترک و جلوگیری از حذف آن‌ها)
     */
    fun countImageReferences(
        inventory: List<GoldItemEntity>,
        invoices: List<SalesInvoiceEntity>,
        customerCredits: List<CustomerCreditEntity>
    ): Map<String, Int> {
        val counts = HashMap<String, Int>()
        fun bump(ref: String?) {
            val c = normalizeToCanonicalRef(ref) ?: return
            counts[c] = (counts[c] ?: 0) + 1
        }
        for (item in inventory) bump(item.imageUri)
        for (inv in invoices) {
            extractImageRefsFromGoldItemsJson(inv.itemsJson).forEach { bump(it) }
            extractImageRefsFromGoldItemsJson(inv.returnedItemsJson).forEach { bump(it) }
        }
        for (credit in customerCredits) {
            extractImageRefsFromGoldItemsJson(credit.returnedItemsJson).forEach { bump(it) }
        }
        return counts
    }

    /**
     * بازنویسی یکپارچه `imageUri` در انبار، فاکتورها و اعتبارات (برای نرمال‌سازی یا نگاشت به مسیر نسبی پایدار)
     */
    fun rewriteAllEntityImageRefs(
        inventory: List<GoldItemEntity>,
        invoices: List<SalesInvoiceEntity>,
        customerCredits: List<CustomerCreditEntity>,
        transform: (String) -> String
    ): Triple<List<GoldItemEntity>, List<SalesInvoiceEntity>, List<CustomerCreditEntity>> {
        val newInventory = inventory.map { item ->
            if (item.imageUri.isBlank()) item
            else {
                val mapped = transform(item.imageUri)
                if (mapped == item.imageUri) item else item.copy(imageUri = mapped)
            }
        }
        val newInvoices = invoices.map { inv ->
            val newItems = rewriteGoldItemsJsonImageRefs(inv.itemsJson, transform)
            val newReturned = rewriteGoldItemsJsonImageRefs(inv.returnedItemsJson, transform)
            if (newItems == inv.itemsJson && newReturned == inv.returnedItemsJson) inv
            else inv.copy(itemsJson = newItems, returnedItemsJson = newReturned)
        }
        val newCredits = customerCredits.map { cr ->
            val newReturned = rewriteGoldItemsJsonImageRefs(cr.returnedItemsJson, transform)
            if (newReturned == cr.returnedItemsJson) cr else cr.copy(returnedItemsJson = newReturned)
        }
        return Triple(newInventory, newInvoices, newCredits)
    }

    // =========================================================================
    // محافظت هم‌زمان تصاویر در حین تهیه بکاپ (Snapshot Pinning) و پاک‌سازی امن
    // =========================================================================

    fun pinImagesForBackup(operationId: String, canonicalRefs: Set<String>) {
        if (canonicalRefs.isNotEmpty()) {
            activeBackupPinnedRefs[operationId] = canonicalRefs.toSet()
        }
    }

    fun unpinImagesForBackup(operationId: String) {
        activeBackupPinnedRefs.remove(operationId)
    }

    fun getAllPinnedBackupRefs(): Set<String> {
        val pinned = HashSet<String>()
        for (set in activeBackupPinnedRefs.values) {
            pinned.addAll(set)
        }
        return pinned
    }

    /**
     * حذف امن یک یا چند تصویر صرفاً در صورتی که هیچ ارجاعی در انبار، فاکتورها، مرجوعی‌ها،
     * اعتبارات و بکاپ‌های در حال اجرا نداشته باشند.
     */
    suspend fun deleteImagesIfUnreferenced(
        context: Context,
        db: AppDatabase,
        candidateRefs: Collection<String>
    ): Int = withContext(Dispatchers.IO) {
        val normalizedCandidates = candidateRefs.mapNotNull { normalizeToCanonicalRef(it) }.distinct()
        if (normalizedCandidates.isEmpty()) return@withContext 0

        val liveRefs = collectAllReferencedImageRefs(
            inventory = db.inventoryDao().getAllInventoryList(),
            invoices = db.salesInvoiceDao().getAllInvoicesList(),
            customerCredits = db.customerCreditDao().getAllCreditsList()
        )
        val protectedRefs = liveRefs + getAllPinnedBackupRefs()

        var deletedCount = 0
        synchronized(fileMutationLock) {
            val recheckedPinned = getAllPinnedBackupRefs()
            val finalProtected = protectedRefs + recheckedPinned
            for (ref in normalizedCandidates) {
                if (ref !in finalProtected) {
                    if (deleteImageAndThumbFilesLocked(context, ref)) {
                        deletedCount++
                    }
                }
            }
        }
        deletedCount
    }

    /**
     * پاک‌سازی فایل‌های تصویر بدون ارجاع در پوشه `product_images` و Thumbnailهای یتیم
     */
    suspend fun sweepUnreferencedImages(
        context: Context,
        db: AppDatabase,
        extraProtectedRefs: Set<String> = emptySet()
    ): Int = withContext(Dispatchers.IO) {
        val liveRefs = collectAllReferencedImageRefs(
            inventory = db.inventoryDao().getAllInventoryList(),
            invoices = db.salesInvoiceDao().getAllInvoicesList(),
            customerCredits = db.customerCreditDao().getAllCreditsList()
        )
        val protectedRefs = liveRefs + getAllPinnedBackupRefs() + extraProtectedRefs
        var deletedCount = 0
        synchronized(fileMutationLock) {
            val allProtected = protectedRefs + getAllPinnedBackupRefs()
            val imagesDir = getImagesDir(context)
            imagesDir.listFiles()?.forEach { f ->
                if (f.isFile) {
                    if (f.name.endsWith(".tmp")) {
                        f.delete()
                    } else if (isSafeFileName(f.name)) {
                        val ref = "$IMAGES_DIR_NAME/${f.name}"
                        if (ref !in allProtected) {
                            if (deleteImageAndThumbFilesLocked(context, ref)) {
                                deletedCount++
                            }
                        }
                    }
                }
            }
            // پاک‌سازی تامبنیل‌های بدون فایل اصلی
            val thumbsDir = getThumbsDir(context)
            val existingOriginalThumbNames = imagesDir.listFiles()
                ?.filter { it.isFile && isSafeFileName(it.name) }
                ?.map { thumbnailFileNameFor(it.name) }
                ?.toSet()
                ?: emptySet()
            thumbsDir.listFiles()?.forEach { tf ->
                if (tf.isFile && (tf.name.endsWith(".tmp") || tf.name !in existingOriginalThumbNames)) {
                    tf.delete()
                }
            }
        }
        deletedCount
    }

    private fun deleteImageAndThumbFilesLocked(context: Context, canonicalRef: String): Boolean {
        val fileName = extractSafeFileName(canonicalRef) ?: return false
        val imagesDir = getImagesDir(context)
        val thumbsDir = getThumbsDir(context)
        val orig = File(imagesDir, fileName)
        val thumb = File(thumbsDir, thumbnailFileNameFor(fileName))
        var deleted = false
        if (isFileStrictlyInsideDir(imagesDir, orig) && orig.exists()) {
            deleted = orig.delete()
        }
        if (isFileStrictlyInsideDir(thumbsDir, thumb) && thumb.exists()) {
            thumb.delete()
        }
        return deleted
    }

    // =========================================================================
    // ژورنال و بازیابی خودکار پس از قطع ناگهانی برنامه (Crash Recovery)
    // =========================================================================

    const val JOURNAL_STATE_STAGING = "STAGING"
    const val JOURNAL_STATE_COMMITTING = "COMMITTING"
    const val JOURNAL_STATE_COMMITTED = "COMMITTED"

    fun writeRestoreJournal(
        context: Context,
        operationId: String,
        state: String,
        addedCanonicalRefs: Collection<String>,
        replaceExisting: Boolean
    ) {
        val root = getStagingRootDir(context)
        val journalFile = File(root, RESTORE_JOURNAL_FILE)
        val tmp = File(root, "$RESTORE_JOURNAL_FILE.tmp")
        val json = JSONObject().apply {
            put("operationId", operationId)
            put("state", state)
            put("replaceExisting", replaceExisting)
            put("timestamp", System.currentTimeMillis())
            put("addedRefs", JSONArray(addedCanonicalRefs.distinct()))
        }
        FileOutputStream(tmp).use { fos ->
            fos.write(json.toString().toByteArray(Charsets.UTF_8))
            fos.flush()
        }
        if (!tmp.renameTo(journalFile)) {
            tmp.copyTo(journalFile, overwrite = true)
            tmp.delete()
        }
    }

    fun clearRestoreJournal(context: Context) {
        val journalFile = File(getStagingRootDir(context), RESTORE_JOURNAL_FILE)
        if (journalFile.exists()) journalFile.delete()
    }

    /**
     * اجرای بازیابی ایمن پس از شروع مجدد برنامه:
     * - اگر بازیابی قبلی قبل از Commit دیتابیس قطع شده باشد (`STAGING` یا `COMMITTING`)،
     *   فقط فایل‌های تازه اضافه‌شده بدون ارجاع حذف می‌شوند و داده‌ها و تصاویر قبلی حفظ می‌مانند.
     * - اگر بازیابی بعد از Commit دیتابیس قطع شده باشد (`COMMITTED`)،
     *   پاک‌سازی فایل‌های بی‌ارجاع قدیمی و پاک‌سازی پوشه‌های موقت انجام می‌شود.
     */
    suspend fun recoverInterruptedOperations(
        context: Context,
        db: AppDatabase
    ): RecoverySummary = withContext(Dispatchers.IO) {
        var cleanedStagingDirs = 0
        var cleanedOrphanImages = 0
        var recoveredState: String? = null

        val stagingRoot = getStagingRootDir(context)
        val journalFile = File(stagingRoot, RESTORE_JOURNAL_FILE)

        if (activeRestoreOperationIds.isEmpty() && journalFile.exists() && journalFile.isFile) {
            try {
                val obj = JSONObject(journalFile.readText(Charsets.UTF_8))
                val state = obj.optString("state", "")
                val replaceExisting = obj.optBoolean("replaceExisting", false)
                recoveredState = state
                val addedRefs = buildList {
                    val arr = obj.optJSONArray("addedRefs")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                when (state) {
                    JOURNAL_STATE_STAGING, JOURNAL_STATE_COMMITTING -> {
                        // تراکنش دیتابیس انجام نشده یا نامشخص بوده: فقط فایل‌های جدیدِ بی‌ارجاع را پاک کن
                        cleanedOrphanImages = deleteImagesIfUnreferenced(context, db, addedRefs)
                    }
                    JOURNAL_STATE_COMMITTED -> {
                        // دیتابیس با موفقیت Commit شده: در صورت Replace، فایل‌های بی‌ارجاع قدیمی را پاک‌سازی کن
                        if (replaceExisting) {
                            cleanedOrphanImages = sweepUnreferencedImages(context, db)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed reading restore journal: ${e::class.java.simpleName}")
            } finally {
                journalFile.delete()
            }
        }

        // پاک‌سازی پوشه‌ها و فایل‌های موقت باقی‌مانده در backup_staging (بدون دست زدن به Stagingهای فعال)
        stagingRoot.listFiles()?.forEach { child ->
            if (child.name != RESTORE_JOURNAL_FILE && !activeStagingDirNames.contains(child.name)) {
                if (child.deleteRecursively()) {
                    cleanedStagingDirs++
                }
            }
        }

        // پاک‌سازی فایل‌های موقت .tmp در پوشه بکاپ کش
        val cacheBackupDir = File(context.cacheDir, "backups")
        if (cacheBackupDir.exists()) {
            cacheBackupDir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".tmp")) {
                    f.delete()
                }
            }
        }

        RecoverySummary(
            recoveredJournalState = recoveredState,
            cleanedStagingEntries = cleanedStagingDirs,
            cleanedOrphanImages = cleanedOrphanImages
        )
    }

    data class RecoverySummary(
        val recoveredJournalState: String?,
        val cleanedStagingEntries: Int,
        val cleanedOrphanImages: Int
    )
}
