package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import android.util.LruCache
import com.example.data.db.AppDatabase
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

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
    const val MAX_IMPORT_IMAGE_DIMENSION = 4096
    const val MAX_IMPORT_IMAGE_PIXELS = 16_777_216L // 16 مگاپیکسل (4096x4096)
    internal const val VALIDATION_DECODE_MAX_SIDE = 512

    private val SAFE_IMAGE_FILENAME_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*\\.(webp|png|jpg|jpeg)$", RegexOption.IGNORE_CASE)
    private val CONTENT_ADDRESSED_FILENAME_REGEX = Regex("^img_[0-9a-f]{64}\\.webp$")

    // هماهنگی سراسری میان پاک‌سازی تصاویر، ثبت ارجاعات و بازیابی (ترتیب قفل: financialMutex -> imageCoordinationMutex -> fileMutationLock)
    val imageCoordinationMutex = Mutex()

    // قفل ارجاعات فعال برای محافظت از تصاویر در حین تهیه هم‌زمان فایل پشتیبان
    private val activeBackupPinnedRefs = ConcurrentHashMap<String, Set<String>>()
    // محافظت موقت از تصاویر فرم‌های ذخیره‌نشده، تصاویر در حال ثبت و تصاویر منتقل‌شده پیش از Commit بازیابی
    private val activeProtectedImageRefs = ConcurrentHashMap<String, Set<String>>()
    // ردیابی پوشه‌های Staging و اسلات یکتای بازیابی فعال در فرآیند جاری (جلوگیری از Restore هم‌زمان و تداخل Recovery)
    private val activeStagingDirNames = ConcurrentHashMap.newKeySet<String>()
    private val activeRestoreSlot = AtomicReference<String?>(null)
    private val fileMutationLock = Any()

    data class ResolvedImageModel(
        val canonicalRef: String,
        val file: File,
        val isThumbnail: Boolean,
        val fileSizeBytes: Long,
        val lastModifiedMs: Long
    ) {
        val cacheKey: String
            get() = "${file.absolutePath}_${fileSizeBytes}_${lastModifiedMs}"
    }

    private const val MAX_DISPLAY_CACHE_ENTRIES = 512
    private val displayModelCache = LruCache<String, ResolvedImageModel>(MAX_DISPLAY_CACHE_ENTRIES)
    private val inFlightThumbGenerations = ConcurrentHashMap<String, CompletableFuture<File?>>()
    private val activeThumbTempPaths = ConcurrentHashMap.newKeySet<String>()
    private val activeImageTempPaths = ConcurrentHashMap.newKeySet<String>()
    private val activeBackupTempFileNames = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var cachedFilesDirAbsPath: String? = null
    @Volatile
    private var cachedImagesCanonicalPrefix: String? = null
    @Volatile
    private var cachedThumbsCanonicalPrefix: String? = null

    @VisibleForTesting
    internal val thumbnailGenerationCount = AtomicInteger(0)

    @VisibleForTesting
    internal var atomicMoveOverrideForTest: ((File, File) -> Boolean)? = null

    @VisibleForTesting
    internal var onThumbTempWrittenBeforeMoveForTest: ((File) -> Unit)? = null

    @VisibleForTesting
    internal var onImageTempWrittenBeforeMoveForTest: ((File) -> Unit)? = null

    private fun ensureContextScope(context: Context) {
        val filesAbs = context.filesDir.absolutePath
        if (cachedFilesDirAbsPath != filesAbs) {
            cachedFilesDirAbsPath = filesAbs
            cachedImagesCanonicalPrefix = null
            cachedThumbsCanonicalPrefix = null
            displayModelCache.evictAll()
        }
    }

    private fun displayCacheKey(canonicalRef: String, preferThumbnail: Boolean): String =
        if (preferThumbnail) "T:$canonicalRef" else "O:$canonicalRef"

    fun invalidateCacheForRef(rawRef: String?) {
        val canonical = normalizeToCanonicalRef(rawRef) ?: return
        displayModelCache.remove(displayCacheKey(canonical, true))
        displayModelCache.remove(displayCacheKey(canonical, false))
    }

    fun clearDisplayCache() {
        displayModelCache.evictAll()
        cachedImagesCanonicalPrefix = null
        cachedThumbsCanonicalPrefix = null
    }

    @VisibleForTesting
    internal fun resetImageMetricsForTest() {
        thumbnailGenerationCount.set(0)
        clearDisplayCache()
    }

    fun registerActiveStagingDir(dir: File) {
        activeStagingDirNames.add(dir.name)
    }

    fun unregisterActiveStagingDir(dir: File) {
        activeStagingDirNames.remove(dir.name)
    }

    fun registerActiveBackupTempFile(file: File) {
        activeBackupTempFileNames.add(file.name)
    }

    fun unregisterActiveBackupTempFile(file: File) {
        activeBackupTempFileNames.remove(file.name)
    }

    fun tryAcquireRestoreSlot(operationId: String): Boolean =
        activeRestoreSlot.compareAndSet(null, operationId)

    fun releaseRestoreSlot(operationId: String) {
        activeRestoreSlot.compareAndSet(operationId, null)
    }

    fun isRestoreInProgress(): Boolean = activeRestoreSlot.get() != null

    fun protectImages(token: String, rawRefs: Collection<String>) {
        val normalized = rawRefs.mapNotNull { normalizeToCanonicalRef(it) }.toSet()
        if (normalized.isEmpty()) {
            activeProtectedImageRefs.remove(token)
        } else {
            activeProtectedImageRefs[token] = normalized
        }
    }

    fun unprotectImages(token: String) {
        activeProtectedImageRefs.remove(token)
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

    private fun isFileStrictlyInsideCachedDir(baseDir: File, candidate: File, isThumbs: Boolean): Boolean {
        return try {
            var prefix = if (isThumbs) cachedThumbsCanonicalPrefix else cachedImagesCanonicalPrefix
            if (prefix == null) {
                val baseCanonical = baseDir.canonicalPath
                prefix = if (baseCanonical.endsWith(File.separator)) baseCanonical else baseCanonical + File.separator
                if (isThumbs) cachedThumbsCanonicalPrefix = prefix else cachedImagesCanonicalPrefix = prefix
            }
            candidate.canonicalPath.startsWith(prefix)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Resolver مرکزی فایل اصلی تصویر (هم برای مسیر نسبی جدید و هم مسیر مطلق قدیمی).
     * مسیرهای خارج از پوشه مجاز `product_images` همیشه null برمی‌گردانند.
     */
    fun resolveOriginalFile(context: Context, rawRef: String?): File? {
        ensureContextScope(context)
        val fileName = extractSafeFileName(rawRef) ?: return null
        val dir = File(context.filesDir, IMAGES_DIR_NAME)
        if (!dir.isDirectory) return null
        val file = File(dir, fileName)
        if (!isFileStrictlyInsideCachedDir(dir, file, isThumbs = false)) return null
        return if (file.isFile && file.length() > 0L) file else null
    }

    /**
     * Resolver مرکزی فایل Thumbnail متناظر با تصویر اصلی.
     */
    fun resolveThumbnailFile(context: Context, rawRef: String?): File? {
        ensureContextScope(context)
        val fileName = extractSafeFileName(rawRef) ?: return null
        val thumbsDir = File(context.filesDir, THUMBS_DIR_NAME)
        if (!thumbsDir.isDirectory) return null
        val thumbName = thumbnailFileNameFor(fileName)
        val file = File(thumbsDir, thumbName)
        if (!isFileStrictlyInsideCachedDir(thumbsDir, file, isThumbs = true)) return null
        return if (file.isFile && file.length() > 0L) file else null
    }

    fun thumbnailFileNameFor(originalFileName: String): String {
        val base = originalFileName.substringBeforeLast('.')
        return "${base}_thumb.webp"
    }

    /**
     * خواندن سریع متادیتای تصویر از کش حافظه (بدون هیچ عملیات دیسک یا syscall روی Main Thread).
     */
    fun peekCachedDisplayModel(rawRef: String?, preferThumbnail: Boolean): ResolvedImageModel? {
        val canonical = normalizeToCanonicalRef(rawRef) ?: return null
        return displayModelCache.get(displayCacheKey(canonical, preferThumbnail))
    }

    private fun resolveAndCacheModelOnIo(
        context: Context,
        rawRef: String?,
        preferThumbnail: Boolean
    ): ResolvedImageModel? {
        ensureContextScope(context)
        val canonical = normalizeToCanonicalRef(rawRef) ?: return null
        val cacheKey = displayCacheKey(canonical, preferThumbnail)
        val cached = displayModelCache.get(cacheKey)
        if (cached != null) {
            val f = cached.file
            val curLen = if (f.isFile) f.length() else 0L
            if (curLen > 0L && curLen == cached.fileSizeBytes && f.lastModified() == cached.lastModifiedMs) {
                return cached
            }
            displayModelCache.remove(cacheKey)
        }

        return synchronized(fileMutationLock) {
            val orig = resolveOriginalFile(context, canonical) ?: run {
                invalidateCacheForRef(canonical)
                return@synchronized null
            }
            if (preferThumbnail) {
                resolveThumbnailFile(context, canonical)?.let { thumb ->
                    val model = ResolvedImageModel(
                        canonicalRef = canonical,
                        file = thumb,
                        isThumbnail = true,
                        fileSizeBytes = thumb.length(),
                        lastModifiedMs = thumb.lastModified()
                    )
                    displayModelCache.put(cacheKey, model)
                    return@synchronized model
                }
            }
            val model = ResolvedImageModel(
                canonicalRef = canonical,
                file = orig,
                isThumbnail = false,
                fileSizeBytes = orig.length(),
                lastModifiedMs = orig.lastModified()
            )
            displayModelCache.put(cacheKey, model)
            model
        }
    }

    /**
     * Resolver واحد جهت نمایش تصویر در Coil و رابط کاربری (با پشتیبانی کش محدود و بدون استفاده روی Main Thread برای اسکرول).
     */
    fun resolveDisplayModel(context: Context, rawRef: String?, preferThumbnail: Boolean): File? {
        return resolveAndCacheModelOnIo(context, rawRef, preferThumbnail)?.file
    }

    suspend fun resolveDisplayModelAsync(
        context: Context,
        rawRef: String?,
        preferThumbnail: Boolean
    ): ResolvedImageModel? = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        resolveAndCacheModelOnIo(context, rawRef, preferThumbnail)
    }

    suspend fun resolveOriginalModelAsync(
        context: Context,
        rawRef: String?
    ): ResolvedImageModel? = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        resolveAndCacheModelOnIo(context, rawRef, preferThumbnail = false)
    }

    /**
     * Resolve + تولید تنبل هم‌گراشده (Coalesced) Thumbnail روی Dispatchers.IO با پشتیبانی از لغو فوری در اسکرول سریع.
     */
    suspend fun resolveOrGenerateDisplayModelAsync(
        context: Context,
        rawRef: String?,
        preferThumbnail: Boolean
    ): ResolvedImageModel? = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val initial = resolveAndCacheModelOnIo(context, rawRef, preferThumbnail)
        if (!preferThumbnail) return@withContext initial
        if (initial != null && initial.isThumbnail) return@withContext initial

        coroutineContext.ensureActive()
        val generatedThumb = ensureThumbnailExistsAsync(context, rawRef)
        coroutineContext.ensureActive()
        if (generatedThumb != null) {
            val canonical = normalizeToCanonicalRef(rawRef) ?: return@withContext null
            val cachedModel = synchronized(fileMutationLock) {
                val origAlive = resolveOriginalFile(context, canonical) != null
                if (origAlive && generatedThumb.isFile && generatedThumb.length() > 0L) {
                    val model = ResolvedImageModel(
                        canonicalRef = canonical,
                        file = generatedThumb,
                        isThumbnail = true,
                        fileSizeBytes = generatedThumb.length(),
                        lastModifiedMs = generatedThumb.lastModified()
                    )
                    displayModelCache.put(displayCacheKey(canonical, true), model)
                    model
                } else {
                    invalidateCacheForRef(canonical)
                    null
                }
            }
            if (cachedModel != null) return@withContext cachedModel
        }
        resolveAndCacheModelOnIo(context, rawRef, preferThumbnail = false)
    }

    private suspend fun awaitThumbFutureCancellably(future: CompletableFuture<File?>): File? =
        suspendCancellableCoroutine { cont ->
            future.whenComplete { file, error ->
                if (!cont.isActive) return@whenComplete
                if (error != null) {
                    cont.resume(null)
                } else {
                    cont.resume(file)
                }
            }
        }

    private fun runThumbGenerationLeader(
        context: Context,
        canonicalRef: String,
        leaderFuture: CompletableFuture<File?>
    ): File? {
        return try {
            val existing = resolveThumbnailFile(context, canonicalRef)
            val result = if (existing != null) {
                existing
            } else {
                val original = resolveOriginalFile(context, canonicalRef)
                val fileName = extractSafeFileName(canonicalRef)
                if (original != null && fileName != null) {
                    val thumbsDir = File(context.filesDir, THUMBS_DIR_NAME)
                    val targetThumb = File(thumbsDir, thumbnailFileNameFor(fileName))
                    if (isFileStrictlyInsideDir(thumbsDir, targetThumb)) {
                        thumbnailGenerationCount.incrementAndGet()
                        generateThumbnailFromOriginalFile(original, targetThumb)?.also {
                            synchronized(fileMutationLock) {
                                invalidateCacheForRef(canonicalRef)
                            }
                        }
                    } else null
                } else null
            }
            leaderFuture.complete(result)
            result
        } catch (t: Throwable) {
            leaderFuture.completeExceptionally(t)
            null
        } finally {
            inFlightThumbGenerations.remove(canonicalRef, leaderFuture)
        }
    }

    /**
     * ساخت یا اطمینان از وجود Thumbnail (حداکثر ضلع ۱۹۲ پیکسل، WebP با کیفیت ۷۵ و حفظ نسبت ابعاد)
     * با تجمیع درخواست‌های هم‌زمان (Single-Flight Coalescing) برای جلوگیری از دکود تکراری روی یک تصویر.
     */
    fun ensureThumbnailExists(context: Context, rawRef: String?): File? {
        resolveThumbnailFile(context, rawRef)?.let { return it }
        val canonicalRef = normalizeToCanonicalRef(rawRef) ?: return null
        val newFuture = CompletableFuture<File?>()
        val existingFuture = inFlightThumbGenerations.putIfAbsent(canonicalRef, newFuture)
        if (existingFuture != null) {
            return runCatching { existingFuture.get() }.getOrNull()
        }
        return runThumbGenerationLeader(context, canonicalRef, newFuture)
    }

    suspend fun ensureThumbnailExistsAsync(context: Context, rawRef: String?): File? =
        withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            resolveThumbnailFile(context, rawRef)?.let { return@withContext it }
            val canonicalRef = normalizeToCanonicalRef(rawRef) ?: return@withContext null
            val existingFuture = inFlightThumbGenerations[canonicalRef]
            if (existingFuture != null) {
                return@withContext awaitThumbFutureCancellably(existingFuture)
            }
            val newFuture = CompletableFuture<File?>()
            val raceWinner = inFlightThumbGenerations.putIfAbsent(canonicalRef, newFuture)
            if (raceWinner != null) {
                return@withContext awaitThumbFutureCancellably(raceWinner)
            }
            runThumbGenerationLeader(context, canonicalRef, newFuture)
        }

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
                    if (!originalFile.isFile || originalFile.length() <= 0L) return null
                    targetThumbFile.parentFile?.mkdirs()
                    val tempFile = File(targetThumbFile.parentFile, "${targetThumbFile.name}.${System.nanoTime()}.tmp")
                    val canonicalTmp = runCatching { tempFile.canonicalPath }.getOrElse { tempFile.absolutePath }
                    activeThumbTempPaths.add(canonicalTmp)
                    try {
                        FileOutputStream(tempFile).use { out ->
                            val ok = thumbBitmap.compress(webpLossyFormat(), THUMB_WEBP_QUALITY, out)
                            if (!ok) {
                                tempFile.delete()
                                return null
                            }
                            out.flush()
                            runCatching { out.fd.sync() }
                        }
                        onThumbTempWrittenBeforeMoveForTest?.invoke(tempFile)
                        synchronized(fileMutationLock) {
                            // بررسی اتمی بقای فایل اصلی زیر قفل fileMutationLock پیش از انتقال تامبنیل (جلوگیری از تامبنیل یتیم)
                            if (!originalFile.exists() || !originalFile.isFile || originalFile.length() <= 0L) {
                                tempFile.delete()
                                return@synchronized null
                            }
                            atomicMoveToDestination(
                                tempFile = tempFile,
                                destFile = targetThumbFile,
                                expectedSha256 = null,
                                preserveExistingIfValid = false
                            )
                            if (targetThumbFile.exists() && targetThumbFile.length() > 0L) targetThumbFile else null
                        }
                    } catch (e: Exception) {
                        tempFile.delete()
                        throw e
                    } finally {
                        activeThumbTempPaths.remove(canonicalTmp)
                        runCatching { if (tempFile.exists()) tempFile.delete() }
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
        createThumbnail: Boolean = true,
        protectToken: String? = null
    ): String {
        require(webpBytes.isNotEmpty() && webpBytes.size <= MAX_SINGLE_IMAGE_BYTES) {
            "حجم فایل تصویر نامعتبر است."
        }
        val sha256 = computeSha256(webpBytes)
        val fileName = "img_${sha256}.webp"
        val canonicalRef = "$IMAGES_DIR_NAME/$fileName"

        synchronized(fileMutationLock) {
            // ثبت محافظت موقت به صورت اتمی پیش از قابل مشاهده شدن فایل روی دیسک (حذف کامل پنجره Race)
            if (!protectToken.isNullOrBlank()) {
                protectImages(protectToken, listOf(canonicalRef))
            }
            val dir = getImagesDir(context)
            val destFile = File(dir, fileName)
            val alreadyValid = destFile.exists() &&
                destFile.isFile &&
                destFile.length() == webpBytes.size.toLong() &&
                computeSha256(destFile) == sha256

            if (!alreadyValid) {
                val tmp = File(dir, "$fileName.${System.nanoTime()}.tmp")
                val canonicalTmp = runCatching { tmp.canonicalPath }.getOrElse { tmp.absolutePath }
                activeImageTempPaths.add(canonicalTmp)
                try {
                    FileOutputStream(tmp).use { fos ->
                        fos.write(webpBytes)
                        fos.flush()
                        runCatching { fos.fd.sync() }
                    }
                    onImageTempWrittenBeforeMoveForTest?.invoke(tmp)
                    atomicMoveToDestination(
                        tempFile = tmp,
                        destFile = destFile,
                        expectedSha256 = sha256,
                        preserveExistingIfValid = true
                    )
                } catch (e: Exception) {
                    tmp.delete()
                    throw e
                } finally {
                    activeImageTempPaths.remove(canonicalTmp)
                }
            }
        }

        invalidateCacheForRef(canonicalRef)
        if (createThumbnail) {
            ensureThumbnailExists(context, canonicalRef)
        }
        return canonicalRef
    }

    /**
     * ذخیره یک فایل تصویر معتبر موجود (مثلاً از staging) به‌صورت Content-Addressed و کاملاً اتمی.
     * در صورت شکست انتقال اتمی، فایل قبلی مقصد دست‌نخورده باقی می‌ماند و فایل موقت پاک می‌شود.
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
            if (!stagedFile.exists() || !stagedFile.isFile || stagedFile.length() <= 0L) {
                throw IllegalArgumentException("فایل تصویر موقت «${stagedFile.name}» در دسترس نیست یا خالی است.")
            }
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
                val stagedSha = computeSha256(stagedFile)
                if (!stagedSha.equals(cleanSha, ignoreCase = true)) {
                    throw IllegalArgumentException(
                        "امضای SHA-256 فایل تصویر موقت «${stagedFile.name}» با مشخصات تاییدشده همخوانی ندارد؛ احتمال دستکاری وجود دارد."
                    )
                }
                return Pair(canonicalRef, false)
            }

            val tmp = File(dir, "$fileName.${System.nanoTime()}.tmp")
            val canonicalTmp = runCatching { tmp.canonicalPath }.getOrElse { tmp.absolutePath }
            activeImageTempPaths.add(canonicalTmp)
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(16 * 1024)
                FileInputStream(stagedFile).use { input ->
                    FileOutputStream(tmp).use { output ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            digest.update(buf, 0, n)
                            output.write(buf, 0, n)
                        }
                        output.flush()
                        runCatching { output.fd.sync() }
                    }
                }
                val copiedSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!copiedSha.equals(cleanSha, ignoreCase = true)) {
                    throw IllegalArgumentException(
                        "امضای SHA-256 فایل تصویر موقت «${stagedFile.name}» با مشخصات تاییدشده همخوانی ندارد؛ احتمال دستکاری وجود دارد."
                    )
                }
                atomicMoveToDestination(
                    tempFile = tmp,
                    destFile = destFile,
                    expectedSha256 = cleanSha,
                    preserveExistingIfValid = true
                )
            } catch (e: Exception) {
                tmp.delete()
                throw e
            } finally {
                activeImageTempPaths.remove(canonicalTmp)
            }
            invalidateCacheForRef(canonicalRef)
            return Pair(canonicalRef, true)
        }
    }

    /**
     * انتقال اتمی فایل موقت به مسیر مقصد در همان فایل‌سیستم بدون بازنویسی مستقیم فایل معتبر:
     * - هرگز از copyTo(overwrite = true) استفاده نمی‌کند.
     * - روی API 26+ از Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING) و روی API 24-25 از renameTo هم‌فایل‌سیستم استفاده می‌کند.
     * - پس از انتقال، در صورت ارائه expectedSha256، صحت کامل فایل نهایی را بررسی می‌کند.
     */
    internal fun atomicMoveToDestination(
        tempFile: File,
        destFile: File,
        expectedSha256: String? = null,
        preserveExistingIfValid: Boolean = true
    ) {
        val tempParent = tempFile.parentFile?.canonicalFile
        val destParent = destFile.parentFile?.canonicalFile
        if (tempParent == null || destParent == null || tempParent != destParent) {
            tempFile.delete()
            throw IOException("فایل موقت باید در همان پوشه/فایل‌سیستم فایل مقصد قرار داشته باشد.")
        }

        if (preserveExistingIfValid && expectedSha256 != null &&
            destFile.exists() && destFile.isFile &&
            computeSha256(destFile).equals(expectedSha256, ignoreCase = true)
        ) {
            tempFile.delete()
            return
        }

        val overrideHook = atomicMoveOverrideForTest
        val moved = if (overrideHook != null) {
            overrideHook.invoke(tempFile, destFile)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                Files.move(
                    tempFile.toPath(),
                    destFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
                true
            } catch (_: Exception) {
                false
            }
        } else {
            tempFile.renameTo(destFile)
        }

        if (!moved) {
            tempFile.delete()
            throw IOException("انتقال اتمی فایل «${destFile.name}» به مقصد با شکست مواجه شد.")
        }

        if (expectedSha256 != null) {
            if (!destFile.exists() || !destFile.isFile || !computeSha256(destFile).equals(expectedSha256, ignoreCase = true)) {
                throw IOException("صحت SHA-256 فایل نهایی «${destFile.name}» پس از انتقال اتمی تأیید نشد.")
            }
        }
    }

    data class ImageValidationResult(
        val isValid: Boolean,
        val reason: String? = null,
        val width: Int = 0,
        val height: Int = 0,
        val decodedWidth: Int = 0,
        val decodedHeight: Int = 0,
        val decodeSampleSize: Int = 1
    )

    /**
     * محاسبه دقیق توان ۲ برای inSampleSize به‌گونه‌ای که هر دو ضلع تصویر Decodeشده
     * (حتی با گرد کردن روبه‌بالای کدک‌های WebP/JPEG) اکیداً از maxSide (۵۱۲ پیکسل) بیشتر نشود
     * و نسبت ابعاد تصویر کاملاً حفظ گردد.
     */
    internal fun computeValidationDecodeSampleSize(
        width: Int,
        height: Int,
        maxSide: Int = VALIDATION_DECODE_MAX_SIDE
    ): Int {
        if (width <= 0 || height <= 0 || maxSide <= 0) return 1
        var sampleSize = 1
        while ((width + sampleSize - 1) / sampleSize > maxSide ||
            (height + sampleSize - 1) / sampleSize > maxSide
        ) {
            sampleSize *= 2
        }
        return sampleSize
    }

    /**
     * اعتبارسنجی کامل سلامت فایل تصویر:
     * ۱) بررسی حجم مجاز و ساختار واقعی کانتینر (WebP RIFF کامل / PNG با IEND / JPEG با EOI) برای کشف فایل‌های ناقص.
     * ۲) بررسی ابعاد و سقف مجاز پیکسل‌ها (حداکثر ۴۰۹۶ پیکسل در هر ضلع و ۱۶ مگاپیکسل کل) برای جلوگیری از Pixel Bomb.
     * ۳) Decode کامل و کنترل‌شده در محدوده حافظه ایمن (inSampleSize تا حداکثر ۵۱۲px) و recycle فوری Bitmap.
     */
    fun validateImageFile(file: File): ImageValidationResult {
        if (!file.exists() || !file.isFile) {
            return ImageValidationResult(false, "فایل تصویر وجود ندارد.")
        }
        val len = file.length()
        if (len < 12L || len > MAX_SINGLE_IMAGE_BYTES) {
            return ImageValidationResult(false, "حجم فایل تصویر خارج از محدوده مجاز است.")
        }

        val header = ByteArray(20)
        val headerRead = try {
            FileInputStream(file).use { it.read(header) }
        } catch (_: Exception) {
            return ImageValidationResult(false, "امکان خواندن هدر تصویر وجود ندارد.")
        }
        if (headerRead < 12) {
            return ImageValidationResult(false, "فایل تصویر ناقص است.")
        }

        val isWebp = header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        val isPng = header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        val isJpeg = header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()

        if (!isWebp && !isPng && !isJpeg) {
            return ImageValidationResult(false, "فرمت فایل تصویر معتبر نیست (فقط WebP/PNG/JPEG مجاز است).")
        }

        // بررسی ساختار واقعی و کامل بودن فایل برای کشف تصاویر بریده‌شده (Truncated) با هدر ظاهراً سالم
        when {
            isWebp -> {
                if (headerRead < 20) {
                    return ImageValidationResult(false, "هدر ساختار WebP ناقص است.")
                }
                val riffSize = ((header[4].toLong() and 0xFFL)) or
                    ((header[5].toLong() and 0xFFL) shl 8) or
                    ((header[6].toLong() and 0xFFL) shl 16) or
                    ((header[7].toLong() and 0xFFL) shl 24)
                val chunkTag = String(header, 12, 4, Charsets.US_ASCII)
                val validChunk = chunkTag == "VP8 " || chunkTag == "VP8L" || chunkTag == "VP8X"
                if (!validChunk || riffSize < 12L || len < riffSize + 8L) {
                    return ImageValidationResult(false, "ساختار داخلی فایل WebP ناقص یا بریده شده است.")
                }
                val chunkSize = ((header[16].toLong() and 0xFFL)) or
                    ((header[17].toLong() and 0xFFL) shl 8) or
                    ((header[18].toLong() and 0xFFL) shl 16) or
                    ((header[19].toLong() and 0xFFL) shl 24)
                if (chunkSize <= 0L || 20L + chunkSize > len) {
                    return ImageValidationResult(false, "داده تصویر WebP ناقص است.")
                }
            }
            isPng -> {
                if (len < 33L || !hasPngIendTrailer(file, len)) {
                    return ImageValidationResult(false, "ساختار فایل PNG ناقص است (پایان‌بندی IEND یافت نشد).")
                }
            }
            isJpeg -> {
                if (len < 20L || !hasJpegEoiTrailer(file, len)) {
                    return ImageValidationResult(false, "ساختار فایل JPEG ناقص است (پایان‌بندی EOI یافت نشد).")
                }
            }
        }

        // بررسی ابعاد و سقف تعداد پیکسل‌ها پیش از Decode واقعی
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        } catch (_: Exception) {
            return ImageValidationResult(false, "خطا در خواندن ابعاد تصویر.")
        }

        val width = boundsOpts.outWidth
        val height = boundsOpts.outHeight
        if (width <= 0 || height <= 0) {
            return ImageValidationResult(false, "ابعاد تصویر نامعتبر یا غیرقابل خواندن است.")
        }
        if (width > MAX_IMPORT_IMAGE_DIMENSION || height > MAX_IMPORT_IMAGE_DIMENSION) {
            return ImageValidationResult(
                false,
                "ابعاد تصویر (${width}×${height}) از حداکثر مجاز (${MAX_IMPORT_IMAGE_DIMENSION} پیکسل) بیشتر است."
            )
        }
        val totalPixels = width.toLong() * height.toLong()
        if (totalPixels > MAX_IMPORT_IMAGE_PIXELS) {
            return ImageValidationResult(false, "تعداد پیکسل‌های تصویر از سقف ایمن حافظه فراتر رفته است.")
        }
        val mime = boundsOpts.outMimeType?.lowercase()
        if (mime != null && mime != "image/webp" && mime != "image/png" && mime != "image/jpeg") {
            return ImageValidationResult(false, "نوع MIME تصویر ($mime) مجاز نیست.")
        }

        // Decode کامل و کنترل‌شده در محدوده حافظه ایمن (اکیداً حداکثر ۵۱۲px در هر ضلع با حفظ نسبت ابعاد)
        val sampleSize = computeValidationDecodeSampleSize(
            width = width,
            height = height,
            maxSide = VALIDATION_DECODE_MAX_SIDE
        )

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return try {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                ?: return ImageValidationResult(false, "محتوای تصویر خراب یا غیرقابل Decode است.")
            try {
                if (bitmap.width <= 0 || bitmap.height <= 0) {
                    ImageValidationResult(false, "بیت‌مپ استخراج‌شده از تصویر نامعتبر است.")
                } else {
                    ImageValidationResult(
                        isValid = true,
                        reason = null,
                        width = width,
                        height = height,
                        decodedWidth = bitmap.width,
                        decodedHeight = bitmap.height,
                        decodeSampleSize = sampleSize
                    )
                }
            } finally {
                bitmap.recycle()
            }
        } catch (_: OutOfMemoryError) {
            ImageValidationResult(false, "تصویر بیش از حد سنگین است و در حافظه ایمن قابل پردازش نیست.")
        } catch (_: Exception) {
            ImageValidationResult(false, "خطا در Decode کامل محتوای تصویر.")
        }
    }

    fun isValidImageFile(file: File): Boolean = validateImageFile(file).isValid

    private fun hasPngIendTrailer(file: File, len: Long): Boolean {
        val tailLen = minOf(len, 64L).toInt()
        val tail = ByteArray(tailLen)
        return try {
            java.io.RandomAccessFile(file, "r").use { raf ->
                raf.seek(len - tailLen)
                raf.readFully(tail)
            }
            // الگوی استاندارد پایان‌بندی PNG: طول 0 (00 00 00 00) + IEND (49 45 4E 44) + CRC (4 بایت)
            for (i in 0..(tail.size - 12)) {
                if (tail[i] == 0.toByte() && tail[i + 1] == 0.toByte() &&
                    tail[i + 2] == 0.toByte() && tail[i + 3] == 0.toByte() &&
                    tail[i + 4] == 'I'.code.toByte() && tail[i + 5] == 'E'.code.toByte() &&
                    tail[i + 6] == 'N'.code.toByte() && tail[i + 7] == 'D'.code.toByte()
                ) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun hasJpegEoiTrailer(file: File, len: Long): Boolean {
        val tailLen = minOf(len, 64L).toInt()
        val tail = ByteArray(tailLen)
        return try {
            java.io.RandomAccessFile(file, "r").use { raf ->
                raf.seek(len - tailLen)
                raf.readFully(tail)
            }
            for (i in (tail.size - 2) downTo 0) {
                if (tail[i] == 0xFF.toByte() && tail[i + 1] == 0xD9.toByte()) {
                    return true
                }
            }
            false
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

    internal fun extractImageRefsFromGoldItemsJson(rawJson: String): List<String> {
        if (rawJson.isBlank() || rawJson.trim() == "[]" || !rawJson.contains("imageUri")) return emptyList()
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

    internal fun rewriteGoldItemsJsonImageRefs(
        rawJson: String,
        transform: (String) -> String
    ): String {
        if (rawJson.isBlank() || rawJson.trim() == "[]" || !rawJson.contains("imageUri")) return rawJson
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
     * استخراج کم‌مصرف (Paged Projection) تمام ارجاعات معتبر تصویر از دیتابیس بدون بارگذاری کامل جداول حجیم در RAM.
     */
    suspend fun collectAllReferencedImageRefsFromDb(
        db: AppDatabase,
        pageSize: Int = 500
    ): Set<String> {
        val refs = LinkedHashSet<String>()
        for (rawUri in db.inventoryDao().getAllNonEmptyImageUris()) {
            normalizeToCanonicalRef(rawUri)?.let { refs.add(it) }
        }
        var lastInvId = 0L
        while (true) {
            val page = db.salesInvoiceDao().getInvoiceImageJsonPage(lastInvId, pageSize)
            if (page.isEmpty()) break
            for (row in page) {
                refs.addAll(extractImageRefsFromGoldItemsJson(row.itemsJson))
                refs.addAll(extractImageRefsFromGoldItemsJson(row.returnedItemsJson))
            }
            lastInvId = page.last().id
            if (page.size < pageSize) break
        }
        var lastCreditId = 0L
        while (true) {
            val page = db.customerCreditDao().getCreditImageJsonPage(lastCreditId, pageSize)
            if (page.isEmpty()) break
            for (row in page) {
                refs.addAll(extractImageRefsFromGoldItemsJson(row.returnedItemsJson))
            }
            lastCreditId = page.last().id
            if (page.size < pageSize) break
        }
        return refs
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

    fun getAllProtectedImageRefs(): Set<String> {
        val protectedSet = HashSet<String>()
        for (set in activeBackupPinnedRefs.values) {
            protectedSet.addAll(set)
        }
        for (set in activeProtectedImageRefs.values) {
            protectedSet.addAll(set)
        }
        return protectedSet
    }

    /**
     * حذف امن یک یا چند تصویر صرفاً در صورتی که هیچ ارجاعی در انبار، فاکتورها، مرجوعی‌ها،
     * اعتبارات، فرم‌های ذخیره‌نشده، Restore در حال انتقال و بکاپ‌های فعال نداشته باشند.
     * خواندن دیتابیس و حذف فایل به‌صورت هماهنگ زیر dbLock (در صورت ارسال) و imageCoordinationMutex انجام می‌شود
     * تا بین خواندن دیتابیس و حذف فایل هیچ Race Condition رخ ندهد.
     */
    suspend fun deleteImagesIfUnreferenced(
        context: Context,
        db: AppDatabase,
        candidateRefs: Collection<String>,
        dbLock: Mutex? = null
    ): Int = withContext(Dispatchers.IO) {
        val normalizedCandidates = candidateRefs.mapNotNull { normalizeToCanonicalRef(it) }.distinct()
        if (normalizedCandidates.isEmpty()) return@withContext 0

        suspend fun runLocked(): Int = imageCoordinationMutex.withLock {
            val liveRefs = collectAllReferencedImageRefsFromDb(db)
            var deletedCount = 0
            synchronized(fileMutationLock) {
                val finalProtected = liveRefs + getAllProtectedImageRefs()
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

        if (dbLock != null) {
            dbLock.withLock { runLocked() }
        } else {
            runLocked()
        }
    }

    /**
     * پاک‌سازی هماهنگ فایل‌های تصویر بدون ارجاع در پوشه `product_images` و Thumbnailهای یتیم
     * با رعایت کامل قفل دیتابیس، محافظت موقت فرم‌ها/بازیابی و پین‌های بکاپ.
     */
    suspend fun sweepUnreferencedImages(
        context: Context,
        db: AppDatabase,
        extraProtectedRefs: Set<String> = emptySet(),
        dbLock: Mutex? = null
    ): Int = withContext(Dispatchers.IO) {
        suspend fun runLocked(): Int = imageCoordinationMutex.withLock {
            val liveRefs = collectAllReferencedImageRefsFromDb(db)
            var deletedCount = 0
            synchronized(fileMutationLock) {
                val allProtected = liveRefs + getAllProtectedImageRefs() + extraProtectedRefs
                val imagesDir = getImagesDir(context)
                imagesDir.listFiles()?.forEach { f ->
                    if (f.isFile) {
                        if (f.name.endsWith(".tmp")) {
                            val canonical = runCatching { f.canonicalPath }.getOrElse { f.absolutePath }
                            if (canonical !in activeImageTempPaths) {
                                f.delete()
                            }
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
                    val canonical = runCatching { tf.canonicalPath }.getOrElse { tf.absolutePath }
                    if (tf.isFile && canonical !in activeThumbTempPaths &&
                        (tf.name.endsWith(".tmp") || tf.name !in existingOriginalThumbNames)
                    ) {
                        tf.delete()
                    }
                }
                clearDisplayCache()
            }
            deletedCount
        }

        if (dbLock != null) {
            dbLock.withLock { runLocked() }
        } else {
            runLocked()
        }
    }

    private fun deleteImageAndThumbFilesLocked(context: Context, canonicalRef: String): Boolean {
        invalidateCacheForRef(canonicalRef)
        val fileName = extractSafeFileName(canonicalRef) ?: return false
        val imagesDir = File(context.filesDir, IMAGES_DIR_NAME)
        val thumbsDir = File(context.filesDir, THUMBS_DIR_NAME)
        val orig = File(imagesDir, fileName)
        val thumbName = thumbnailFileNameFor(fileName)
        val thumb = File(thumbsDir, thumbName)
        var deleted = false
        if (imagesDir.isDirectory && isFileStrictlyInsideDir(imagesDir, orig) && orig.exists()) {
            deleted = orig.delete()
        }
        if (thumbsDir.isDirectory) {
            if (isFileStrictlyInsideDir(thumbsDir, thumb) && thumb.exists()) {
                thumb.delete()
            }
            // پاک‌سازی فایل‌های .tmp هم‌نام تامبنیل در صورت عدم فعالیت هم‌زمان
            thumbsDir.listFiles()?.forEach { tf ->
                val canonical = runCatching { tf.canonicalPath }.getOrElse { tf.absolutePath }
                if (tf.isFile && tf.name.startsWith("$thumbName.") && tf.name.endsWith(".tmp") &&
                    canonical !in activeThumbTempPaths
                ) {
                    tf.delete()
                }
            }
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
        replaceExisting: Boolean,
        plannedCanonicalRefs: Collection<String> = emptyList()
    ) {
        val root = getStagingRootDir(context)
        val journalFile = File(root, RESTORE_JOURNAL_FILE)
        val tmp = File(root, "$RESTORE_JOURNAL_FILE.${System.nanoTime()}.tmp")
        activeStagingDirNames.add(tmp.name)
        val json = JSONObject().apply {
            put("operationId", operationId)
            put("state", state)
            put("replaceExisting", replaceExisting)
            put("timestamp", System.currentTimeMillis())
            put("plannedRefs", JSONArray(plannedCanonicalRefs.distinct()))
            put("addedRefs", JSONArray(addedCanonicalRefs.distinct()))
        }
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(json.toString().toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            atomicMoveToDestination(
                tempFile = tmp,
                destFile = journalFile,
                expectedSha256 = null,
                preserveExistingIfValid = false
            )
        } catch (e: Exception) {
            tmp.delete()
            throw e
        } finally {
            activeStagingDirNames.remove(tmp.name)
        }
    }

    fun clearRestoreJournal(context: Context) {
        val journalFile = File(getStagingRootDir(context), RESTORE_JOURNAL_FILE)
        if (journalFile.exists()) journalFile.delete()
    }

    /**
     * اجرای بازیابی ایمن پس از شروع مجدد برنامه:
     * - اگر بازیابی قبلی قبل یا در میانه انتقال تصاویر/پیش از Commit قطع شده باشد (`STAGING` یا `COMMITTING`)،
     *   اتحاد فهرست فایل‌های برنامه‌ریزی‌شده (`plannedRefs`) و اضافه‌شده (`addedRefs`) با ارجاعات واقعی دیتابیس
     *   مقایسه می‌شود تا هر فایلِ بلااستفاده پاک و هر تصویرِ دارای ارجاع معتبر حفظ گردد.
     * - اگر بازیابی بعد از Commit دیتابیس قطع شده باشد (`COMMITTED`)،
     *   پاک‌سازی فایل‌های بی‌ارجاع قدیمی و پاک‌سازی پوشه‌های موقت انجام می‌شود.
     */
    suspend fun recoverInterruptedOperations(
        context: Context,
        db: AppDatabase,
        dbLock: Mutex? = null
    ): RecoverySummary = withContext(Dispatchers.IO) {
        var cleanedStagingDirs = 0
        var cleanedOrphanImages = 0
        var recoveredState: String? = null

        val stagingRoot = getStagingRootDir(context)
        val journalFile = File(stagingRoot, RESTORE_JOURNAL_FILE)

        if (!isRestoreInProgress() && journalFile.exists() && journalFile.isFile) {
            try {
                val obj = JSONObject(journalFile.readText(Charsets.UTF_8))
                val state = obj.optString("state", "")
                val replaceExisting = obj.optBoolean("replaceExisting", false)
                recoveredState = state
                val plannedRefs = buildList {
                    val arr = obj.optJSONArray("plannedRefs")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                val addedRefs = buildList {
                    val arr = obj.optJSONArray("addedRefs")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            arr.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                    }
                }
                val rollbackCandidates = (plannedRefs + addedRefs).distinct()
                when (state) {
                    JOURNAL_STATE_STAGING, JOURNAL_STATE_COMMITTING -> {
                        // تراکنش دیتابیس انجام نشده یا در میانه انتقال قطع شده: فقط فایل‌های بدون ارجاع واقعی در دیتابیس پاک شوند
                        cleanedOrphanImages = deleteImagesIfUnreferenced(
                            context = context,
                            db = db,
                            candidateRefs = rollbackCandidates,
                            dbLock = dbLock
                        )
                    }
                    JOURNAL_STATE_COMMITTED -> {
                        // دیتابیس با موفقیت Commit شده: در صورت Replace، فایل‌های بی‌ارجاع قدیمی را پاک‌سازی کن
                        if (replaceExisting) {
                            cleanedOrphanImages = sweepUnreferencedImages(
                                context = context,
                                db = db,
                                dbLock = dbLock
                            )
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

        // پاک‌سازی فایل‌های موقت .tmp در پوشه بکاپ کش و پوشه‌های تصاویر/تامبنیل
        val cacheBackupDir = File(context.cacheDir, "backups")
        if (cacheBackupDir.exists()) {
            cacheBackupDir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".tmp") && !activeBackupTempFileNames.contains(f.name)) {
                    f.delete()
                }
            }
        }
        if (!isRestoreInProgress()) {
            suspend fun cleanImageTempFiles() = imageCoordinationMutex.withLock {
                synchronized(fileMutationLock) {
                    getImagesDir(context).listFiles()?.forEach { f ->
                        if (f.isFile && f.name.endsWith(".tmp")) {
                            val canonical = runCatching { f.canonicalPath }.getOrElse { f.absolutePath }
                            if (canonical !in activeImageTempPaths) {
                                f.delete()
                            }
                        }
                    }
                    getThumbsDir(context).listFiles()?.forEach { tf ->
                        if (tf.isFile && tf.name.endsWith(".tmp")) {
                            val canonical = runCatching { tf.canonicalPath }.getOrElse { tf.absolutePath }
                            if (canonical !in activeThumbTempPaths) {
                                tf.delete()
                            }
                        }
                    }
                }
            }
            if (dbLock != null) {
                dbLock.withLock { cleanImageTempFiles() }
            } else {
                cleanImageTempFiles()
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
