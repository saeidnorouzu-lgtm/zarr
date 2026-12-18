package com.example.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.util.Log
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.core.content.FileProvider
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.util.ProductImageStorage
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * موتور پشتیبان‌گیری جامع ZIP (Streaming واقعی برای JSON و تصاویر) و بازیابی Staging ایمن با بررسی کامل:
 * - backup.json (نگارش و خوانش کاملاً جریانی بدون DOM/String/ByteArray در RAM، فشرده با DEFLATED)
 * - manifest.json (DEFLATED) + product_images/ (STORED با CRC32 و اندازه دقیق)
 * - کنترل صحت SHA-256 برای JSON و تمام تصاویر
 * - مقابله با Zip Slip، مسیرهای نامعتبر، فایل‌های غیرمجاز و Zip Bomb
 * - پشتیبانی کامل از بازیابی فایل‌های JSON قدیمی و ZIPهای نسخه‌های قبلی
 * - اعمال متقارن سقف‌های ایمنی (حجم JSON، تعداد رکورد، حجم کل و فضای دیسک) در هر دو مسیر Export و Inspect
 */
object ZipBackupManager {

    private const val TAG = "ZipBackupManager"

    const val FORMAT_IDENTIFIER = "ZARNEGAR_ZIP_BACKUP"
    const val CURRENT_FORMAT_VERSION = 5
    const val MAX_SUPPORTED_FORMAT_VERSION = 5

    const val ENTRY_BACKUP_JSON = "backup.json"
    const val ENTRY_MANIFEST_JSON = "manifest.json"
    const val ENTRY_IMAGES_DIR = "${ProductImageStorage.IMAGES_DIR_NAME}/"

    const val MAX_ZIP_ENTRIES = 20_000
    const val MAX_JSON_ENTRY_BYTES = 256L * 1024L * 1024L
    const val MAX_MANIFEST_ENTRY_BYTES = 16L * 1024L * 1024L
    const val MAX_TOTAL_RECORDS = 500_000
    const val MAX_SINGLE_IMAGE_BYTES = ProductImageStorage.MAX_SINGLE_IMAGE_BYTES
    const val MAX_TOTAL_EXTRACTED_BYTES = 2L * 1024L * 1024L * 1024L
    const val STORAGE_SAFETY_MARGIN_BYTES = 5L * 1024L * 1024L

    private const val STREAM_BUFFER_SIZE = 32 * 1024

    @VisibleForTesting
    @Volatile
    internal var availableStorageOverrideForTest: ((File) -> Long)? = null

    @VisibleForTesting
    @Volatile
    internal var maxJsonEntryBytesOverrideForTest: Long? = null

    @VisibleForTesting
    @Volatile
    internal var maxTotalRecordsOverrideForTest: Int? = null

    internal fun effectiveMaxJsonEntryBytes(): Long = maxJsonEntryBytesOverrideForTest ?: MAX_JSON_ENTRY_BYTES

    internal fun effectiveMaxTotalRecords(): Int = maxTotalRecordsOverrideForTest ?: MAX_TOTAL_RECORDS

    data class BackupProgress(
        val stage: String,
        val percent: Int,
        val processedCount: Int = 0,
        val totalCount: Int = 0
    )

    data class BackupEstimate(
        val uniqueImagesCount: Int,
        val missingLocalImagesCount: Int,
        val totalImagesBytes: Long,
        val estimatedTotalBytes: Long,
        val availableStorageBytes: Long,
        val hasEnoughSpace: Boolean
    )

    data class ManifestImageEntry(
        val path: String,
        val fileName: String,
        val size: Long,
        val crc32: Long,
        val sha256: String
    )

    class MissingBackupImagesException(
        val missingCount: Int,
        val missingRefs: List<String>
    ) : IllegalStateException(
        "تعداد ${PersianFormatters.toPersianDigits(missingCount.toString())} تصویر ارجاع‌شده در داده‌ها روی حافظه دستگاه یافت نشد یا خراب است. برای جلوگیری از ساخت بکاپ ناقص، عملیات متوقف شد."
    )

    data class BackupManifest(
        val format: String,
        val formatVersion: Int,
        val backupJsonVersion: Int,
        val createdAtShamsi: String,
        val timestamp: Long,
        val backupJsonSize: Long,
        val backupJsonSha256: String,
        val images: List<ManifestImageEntry>,
        val missingImagesCount: Int = 0,
        val missingImages: List<String> = emptyList()
    )

    data class ExportResult(
        val zipFile: File,
        val manifest: BackupManifest,
        val missingLocalImagesCount: Int,
        val totalZipBytes: Long
    )

    data class ExportTimingMetrics(
        val mutexWaitMs: Long,
        val mutexHoldMs: Long,
        val roomTxMs: Long,
        val collectImageRefsMs: Long,
        val writeJsonMs: Long,
        val validateImagesMs: Long,
        val crcShaImagesMs: Long,
        val zipPackageMs: Long,
        val totalExportMs: Long,
        val referencedRefsCount: Int,
        val uniqueImagesCount: Int
    )

    internal data class JsonSnapshotResult(
        val tempBackupJsonFile: File,
        val writeResult: BackupJsonStreamWriter.StreamingWriteResult,
        val availableBeforeJson: Long,
        val writeJsonMs: Long
    ) {
        fun cleanupTempFile() {
            ProductImageStorage.unregisterActiveBackupTempFile(tempBackupJsonFile)
            runCatching { tempBackupJsonFile.delete() }
        }
    }

    internal data class PreparedExportBundle(
        val tempBackupJsonFile: File,
        val manifest: BackupManifest,
        val manifestJsonBytes: ByteArray,
        val uniqueImagesBySha: LinkedHashMap<String, Pair<File, ManifestImageEntry>>,
        val missingLocalCount: Int,
        val totalImagesBytes: Long
    ) {
        fun cleanupTempFile() {
            ProductImageStorage.unregisterActiveBackupTempFile(tempBackupJsonFile)
            runCatching { tempBackupJsonFile.delete() }
        }
    }

    sealed class InspectedBackup {
        abstract val summary: DataBackupManager.BackupSummary
        abstract val payload: DataBackupManager.BackupPayload
        abstract val archiveSizeBytes: Long
        abstract val stagedBackupJsonFile: File?

        open fun hasIntactStaging(): Boolean = stagedBackupJsonFile?.let { it.exists() && it.isFile } ?: false

        open fun cleanupStaging() {}

        class ZipBackup(
            override val summary: DataBackupManager.BackupSummary,
            val manifest: BackupManifest,
            val stagingDir: File,
            val stagedImageFilesByPath: Map<String, File>,
            override val archiveSizeBytes: Long,
            override val stagedBackupJsonFile: File,
            private val preloadedPayload: DataBackupManager.BackupPayload? = null
        ) : InspectedBackup() {
            private val lazyPayload: DataBackupManager.BackupPayload by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                preloadedPayload ?: BackupJsonStreamReader.parsePayloadFromFile(
                    jsonFile = stagedBackupJsonFile,
                    validatePayload = false
                )
            }

            override val payload: DataBackupManager.BackupPayload
                get() = lazyPayload

            val missingImagesCount: Int
                get() = maxOf(manifest.missingImagesCount, manifest.missingImages.size)

            val missingImages: List<String>
                get() = manifest.missingImages

            override fun hasIntactStaging(): Boolean {
                if (!stagingDir.exists()) return false
                if (!stagedBackupJsonFile.exists() || !stagedBackupJsonFile.isFile) return false
                if (stagedImageFilesByPath.isEmpty()) return true
                return stagedImageFilesByPath.values.all { it.exists() && it.isFile }
            }

            override fun cleanupStaging() {
                ProductImageStorage.unregisterActiveStagingDir(stagingDir)
                runCatching { stagingDir.deleteRecursively() }
            }
        }

        class LegacyJsonBackup(
            override val summary: DataBackupManager.BackupSummary,
            val referencedImagesCount: Int,
            val missingLocalImagesCount: Int,
            override val archiveSizeBytes: Long,
            val stagingDir: File? = null,
            override val stagedBackupJsonFile: File? = null,
            val backupJsonSize: Long = 0L,
            val backupJsonSha256: String = "",
            private val preloadedPayload: DataBackupManager.BackupPayload? = null
        ) : InspectedBackup() {
            private val lazyPayload: DataBackupManager.BackupPayload by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
                preloadedPayload ?: run {
                    val file = stagedBackupJsonFile
                        ?: throw IllegalStateException("فایل موقت JSON برای خواندن داده‌های پشتیبان در دسترس نیست.")
                    BackupJsonStreamReader.parsePayloadFromFile(jsonFile = file, validatePayload = false)
                }
            }

            override val payload: DataBackupManager.BackupPayload
                get() = lazyPayload

            override fun hasIntactStaging(): Boolean {
                if (preloadedPayload != null) return true
                val dir = stagingDir ?: return false
                val file = stagedBackupJsonFile ?: return false
                return dir.exists() && file.exists() && file.isFile
            }

            override fun cleanupStaging() {
                stagingDir?.let { dir ->
                    ProductImageStorage.unregisterActiveStagingDir(dir)
                    runCatching { dir.deleteRecursively() }
                }
            }
        }
    }

    /**
     * بررسی فضای آزاد دیسک در مسیر داده‌های برنامه
     */
    fun getAvailableStorageBytes(targetDir: File): Long {
        availableStorageOverrideForTest?.let { return it(targetDir) }
        return try {
            val existing = if (targetDir.exists()) targetDir else targetDir.parentFile ?: targetDir
            val statBytes = runCatching { StatFs(existing.absolutePath).availableBytes }.getOrDefault(0L)
            if (statBytes > 0L) statBytes else existing.usableSpace
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    fun formatBytesPersian(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val formatted = when {
            safe < 1024L -> "${safe} بایت"
            safe < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f کیلوبایت", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f مگابایت", safe / (1024.0 * 1024.0))
            else -> String.format(java.util.Locale.US, "%.2f گیگابایت", safe / (1024.0 * 1024.0 * 1024.0))
        }
        return PersianFormatters.toPersianDigits(formatted)
    }

    /**
     * تخمین سبک حجم پشتیبان از روی مجموعه ارجاعات تصویر و شمارش رکوردها (بدون بارگذاری کامل جدول‌ها در RAM).
     */
    fun estimateBackupFromRefs(
        context: Context,
        referencedRefs: Set<String>,
        approxRecordsCount: Int
    ): BackupEstimate {
        var uniqueCount = 0
        var missingCount = 0
        var totalImgBytes = 0L
        val seenCanonicalPaths = HashSet<String>()

        for (ref in referencedRefs) {
            val file = ProductImageStorage.resolveOriginalFile(context, ref)
            if (file != null && file.exists()) {
                val key = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                if (seenCanonicalPaths.add(key)) {
                    uniqueCount++
                    totalImgBytes += file.length()
                }
            } else {
                missingCount++
            }
        }

        val approxJsonBytes = (approxRecordsCount.toLong() * 550L + 16 * 1024L).coerceAtLeast(16 * 1024L)
        val estimatedTotal = totalImgBytes + approxJsonBytes
        val available = getAvailableStorageBytes(context.filesDir)
        val hasSpace = available >= (estimatedTotal + STORAGE_SAFETY_MARGIN_BYTES)

        return BackupEstimate(
            uniqueImagesCount = uniqueCount,
            missingLocalImagesCount = missingCount,
            totalImagesBytes = totalImgBytes,
            estimatedTotalBytes = estimatedTotal,
            availableStorageBytes = available,
            hasEnoughSpace = hasSpace
        )
    }

    /**
     * تخمین تعداد تصاویر یکتا و حجم تقریبی فایل پشتیبان جامع پیش از شروع
     */
    fun estimateBackup(
        context: Context,
        inventory: List<GoldItemEntity>,
        invoices: List<SalesInvoiceEntity>,
        customerCredits: List<CustomerCreditEntity>,
        approxRecordsCount: Int = inventory.size + invoices.size + customerCredits.size
    ): BackupEstimate {
        val refs = ProductImageStorage.collectAllReferencedImageRefs(inventory, invoices, customerCredits)
        return estimateBackupFromRefs(context, refs, approxRecordsCount)
    }

    internal fun resolveDefaultBackupFile(context: Context, outputFile: File?): File {
        val backupDir = outputFile?.parentFile ?: File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
        if (!backupDir.exists()) backupDir.mkdirs()
        return outputFile ?: run {
            val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
            val compactDate = "${jalali.year}${jalali.month.toString().padStart(2, '0')}${jalali.day.toString().padStart(2, '0')}"
            File(backupDir, "پشتیبان_زرنگر_${compactDate}_${System.currentTimeMillis() % 100000}.zip")
        }
    }

    /**
     * بررسی جریانی دقیق اندازه و امضای SHA-256 یک فایل روی دیسک بدون بارگذاری در حافظه (O(1) RAM).
     */
    internal fun verifyFileSizeAndSha256Streaming(
        file: File,
        expectedSize: Long,
        expectedSha256: String,
        entryLabel: String = "backup.json"
    ) {
        if (!file.exists() || !file.isFile) {
            throw IllegalArgumentException(
                "فایل موقت $entryLabel پیش از تکمیل عملیات یافت نشد؛ لطفاً فایل پشتیبان را دوباره انتخاب کنید."
            )
        }
        val cleanExpectedSha = expectedSha256.trim().lowercase()
        if (expectedSize <= 0L || cleanExpectedSha.length != 64) {
            throw IllegalArgumentException(
                "مشخصات امنیتی (اندازه یا امضای SHA-256) فایل $entryLabel نامعتبر است."
            )
        }
        if (file.length() != expectedSize) {
            throw IllegalArgumentException(
                "اندازه فایل موقت $entryLabel با مشخصات تاییدشده همخوانی ندارد؛ احتمال تغییر یا خرابی فایل وجود دارد."
            )
        }
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(STREAM_BUFFER_SIZE)
        var actualRead = 0L
        FileInputStream(file).use { fis ->
            BufferedInputStream(fis, STREAM_BUFFER_SIZE).use { bis ->
                while (true) {
                    val n = bis.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                    actualRead += n
                }
            }
        }
        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        if (actualRead != expectedSize || actualSha != cleanExpectedSha) {
            throw IllegalArgumentException(
                "یکپارچگی و امضای SHA-256 فایل موقت $entryLabel همخوانی ندارد یا فایل پس از بررسی تغییر کرده است."
            )
        }
    }

    /**
     * فاز اول-الف Export جریانی (اجرا درون Snapshot سازگار دیتابیس و `financialMutex`):
     * - نگارش کاملاً جریانی `backup.json` روی فایل موقت دیسک با `JsonWriter` و محاسبه هم‌زمان SHA-256 و اندازه دقیق
     * - نرمال‌سازی مسیر تصاویر در لحظه بدون نگه داشتن لیست‌های سنگین و بدون قفل کردن دیتابیس برای هش تصاویر
     */
    internal suspend fun writeJsonSnapshotPhase(
        source: BackupJsonStreamWriter.StreamingBackupSource,
        workDir: File,
        onProgress: (BackupProgress) -> Unit
    ): JsonSnapshotResult {
        if (!workDir.exists()) workDir.mkdirs()
        val tempBackupJsonFile = File(workDir, "export_backup_${UUID.randomUUID()}.json.tmp")
        ProductImageStorage.registerActiveBackupTempFile(tempBackupJsonFile)
        val t0Ns = System.nanoTime()
        try {
            currentCoroutineContext().ensureActive()
            val availableBeforeJson = getAvailableStorageBytes(workDir)
            if (availableBeforeJson != Long.MAX_VALUE && availableBeforeJson < STORAGE_SAFETY_MARGIN_BYTES) {
                throw IllegalStateException(
                    "فضای ذخیره‌سازی دستگاه برای تهیه فایل پشتیبان کافی نیست. فضای آزاد: ${formatBytesPersian(availableBeforeJson)}"
                )
            }
            onProgress(BackupProgress("تولید جریانی پرونده داده‌های مالی و انبار...", 10))
            val maxJsonBytes = effectiveMaxJsonEntryBytes()
            val maxTotalRecords = effectiveMaxTotalRecords()

            val writeResult = BackupJsonStreamWriter.writeBackupJsonToFileStreaming(
                source = source,
                targetFile = tempBackupJsonFile,
                maxJsonBytes = maxJsonBytes,
                maxTotalRecords = maxTotalRecords,
                availableDiskBytes = availableBeforeJson,
                imageRefMapper = { rawUri ->
                    ProductImageStorage.normalizeToCanonicalRef(rawUri) ?: ""
                },
                onRecordsProgress = { written, total ->
                    if (total > 0) {
                        val pct = 10 + ((written.toLong() * 20L) / total.toLong()).toInt().coerceIn(0, 20)
                        onProgress(BackupProgress("نوشتن جریانی داده‌های مالی ($written از $total)...", pct, written, total))
                    }
                }
            )
            if (writeResult.bytesWritten > maxJsonBytes) {
                throw IllegalStateException(
                    "حجم فایل داده‌های مالی (backup.json) از سقف مجاز بازیابی (${formatBytesPersian(maxJsonBytes)}) بیشتر است."
                )
            }
            val writeJsonMs = (System.nanoTime() - t0Ns) / 1_000_000L
            return JsonSnapshotResult(
                tempBackupJsonFile = tempBackupJsonFile,
                writeResult = writeResult,
                availableBeforeJson = availableBeforeJson,
                writeJsonMs = writeJsonMs
            )
        } catch (e: CancellationException) {
            ProductImageStorage.unregisterActiveBackupTempFile(tempBackupJsonFile)
            runCatching { tempBackupJsonFile.delete() }
            throw e
        } catch (e: Exception) {
            ProductImageStorage.unregisterActiveBackupTempFile(tempBackupJsonFile)
            runCatching { tempBackupJsonFile.delete() }
            throw e
        }
    }

    /**
     * فاز اول-ب Export جریانی (قابل اجرا کاملاً خارج از `financialMutex` و تراکنش Room با حفاظت `pinImagesForBackup`):
     * - بررسی سلامت، Decode کنترل‌شده و هش‌گیری CRC32/SHA-256 تصاویر
     * - حذف تکرار تصاویر هم‌محتوا (Content-Addressed Deduplication)
     * - در صورت نیاز (تصویر مفقود در حالت allowIncompleteBackup یا مسیر قدیمی)، بازنویسی جریانی ارجاعات روی دیسک با O(1) RAM
     * - اعمال سقف‌های متقارن بازیابی
     */
    internal suspend fun finalizeExportBundleWithImagesPhase(
        context: Context,
        snapshot: JsonSnapshotResult,
        referencedRefs: Set<String>,
        workDir: File,
        allowIncompleteBackup: Boolean,
        onProgress: (BackupProgress) -> Unit,
        onImageStageMetrics: ((validateImagesMs: Long, crcShaImagesMs: Long, uniqueImagesCount: Int, rewriteJsonMs: Long) -> Unit)? = null
    ): PreparedExportBundle {
        var activeJsonFile = snapshot.tempBackupJsonFile
        var activeJsonSize = snapshot.writeResult.bytesWritten
        var activeJsonSha256 = snapshot.writeResult.sha256Hex
        var validateImagesNs = 0L
        var crcShaImagesNs = 0L
        var rewriteJsonMs = 0L

        try {
            currentCoroutineContext().ensureActive()
            onProgress(BackupProgress("بررسی سلامت و امضای تصاویر کالاها...", 30, 0, referencedRefs.size))

            val refToCanonicalEntryPath = HashMap<String, String>()
            val uniqueImagesBySha = LinkedHashMap<String, Pair<File, ManifestImageEntry>>()
            val missingRefs = ArrayList<String>()
            var totalImagesBytes = 0L

            val refList = referencedRefs.toList()
            for ((idx, ref) in refList.withIndex()) {
                currentCoroutineContext().ensureActive()
                val tValStart = System.nanoTime()
                val file = ProductImageStorage.resolveOriginalFile(context, ref)
                if (file == null || !file.exists() || !file.isFile || file.length() <= 0L) {
                    validateImagesNs += (System.nanoTime() - tValStart)
                    missingRefs.add(ref)
                    continue
                }
                if (file.length() > MAX_SINGLE_IMAGE_BYTES) {
                    validateImagesNs += (System.nanoTime() - tValStart)
                    throw IllegalStateException(
                        "حجم تصویر «${file.name}» (${formatBytesPersian(file.length())}) از سقف مجاز بازیابی (${formatBytesPersian(MAX_SINGLE_IMAGE_BYTES)}) بیشتر است."
                    )
                }
                val validation = ProductImageStorage.validateImageFile(file)
                validateImagesNs += (System.nanoTime() - tValStart)
                if (!validation.isValid) {
                    missingRefs.add(ref)
                    continue
                }

                val tHashStart = System.nanoTime()
                val (size, crc32, sha256) = ProductImageStorage.computeCrc32AndSha256(file)
                crcShaImagesNs += (System.nanoTime() - tHashStart)
                if (size > MAX_SINGLE_IMAGE_BYTES) {
                    throw IllegalStateException(
                        "حجم تصویر «${file.name}» از سقف مجاز بازیابی بیشتر است."
                    )
                }
                val normalizedFileName = "img_${sha256}.webp"
                val entryPath = "$ENTRY_IMAGES_DIR$normalizedFileName"
                refToCanonicalEntryPath[ref] = entryPath

                if (!uniqueImagesBySha.containsKey(sha256)) {
                    uniqueImagesBySha[sha256] = file to ManifestImageEntry(
                        path = entryPath,
                        fileName = normalizedFileName,
                        size = size,
                        crc32 = crc32,
                        sha256 = sha256
                    )
                    totalImagesBytes += size
                }
                if (refList.isNotEmpty() && (idx % 25 == 0 || idx == refList.lastIndex)) {
                    val pct = 30 + ((idx + 1) * 20 / refList.size)
                    onProgress(BackupProgress("محاسبه صحت تصاویر (${idx + 1}/${refList.size})...", pct, idx + 1, refList.size))
                }
            }

            if (missingRefs.isNotEmpty() && !allowIncompleteBackup) {
                throw MissingBackupImagesException(
                    missingCount = missingRefs.size,
                    missingRefs = missingRefs.toList()
                )
            }
            val missingLocalCount = missingRefs.size

            val plannedZipEntries = 2 + uniqueImagesBySha.size
            if (plannedZipEntries > MAX_ZIP_ENTRIES) {
                throw IllegalStateException(
                    "تعداد فایل‌های پشتیبان (${PersianFormatters.toPersianDigits(plannedZipEntries.toString())}) از سقف مجاز بازیابی (${PersianFormatters.toPersianDigits(MAX_ZIP_ENTRIES.toString())}) فراتر رفته است."
                )
            }

            val maxJsonBytes = effectiveMaxJsonEntryBytes()
            val needsRewrite = referencedRefs.any { ref -> refToCanonicalEntryPath[ref] != ref }
            if (needsRewrite) {
                val tRewriteStart = System.nanoTime()
                val rewrittenTempFile = File(workDir, "export_backup_rewritten_${UUID.randomUUID()}.json.tmp")
                ProductImageStorage.registerActiveBackupTempFile(rewrittenTempFile)
                try {
                    val availRewrite = getAvailableStorageBytes(workDir)
                    val diskAllowanceForRewrite = if (availRewrite == Long.MAX_VALUE) {
                        Long.MAX_VALUE
                    } else {
                        (availRewrite - totalImagesBytes).coerceAtLeast(0L)
                    }
                    val (newBytes, newSha) = BackupJsonStreamWriter.rewriteImageRefsStreaming(
                        sourceFile = activeJsonFile,
                        targetFile = rewrittenTempFile,
                        maxJsonBytes = maxJsonBytes,
                        availableDiskBytes = diskAllowanceForRewrite,
                        imageRefMapper = { rawUri ->
                            val normalized = ProductImageStorage.normalizeToCanonicalRef(rawUri)
                            if (normalized == null) "" else refToCanonicalEntryPath[normalized] ?: ""
                        }
                    )
                    val oldFile = activeJsonFile
                    activeJsonFile = rewrittenTempFile
                    activeJsonSize = newBytes
                    activeJsonSha256 = newSha
                    ProductImageStorage.unregisterActiveBackupTempFile(oldFile)
                    runCatching { oldFile.delete() }
                } catch (e: Exception) {
                    ProductImageStorage.unregisterActiveBackupTempFile(rewrittenTempFile)
                    runCatching { rewrittenTempFile.delete() }
                    throw e
                }
                rewriteJsonMs = (System.nanoTime() - tRewriteStart) / 1_000_000L
            }

            val manifestImages = uniqueImagesBySha.values.map { it.second }
            val manifest = BackupManifest(
                format = FORMAT_IDENTIFIER,
                formatVersion = CURRENT_FORMAT_VERSION,
                backupJsonVersion = snapshot.writeResult.version,
                createdAtShamsi = snapshot.writeResult.createdAtShamsi,
                timestamp = snapshot.writeResult.timestamp,
                backupJsonSize = activeJsonSize,
                backupJsonSha256 = activeJsonSha256,
                images = manifestImages,
                missingImagesCount = missingLocalCount,
                missingImages = missingRefs.toList()
            )
            val manifestJsonBytes = serializeManifest(manifest).toByteArray(StandardCharsets.UTF_8)

            // بررسی پیشگیرانه و متقارن سقف‌های بازیابی تا بکاپ ساخته‌شده هرگز در زمان Restore رد نشود
            if (activeJsonSize > maxJsonBytes) {
                throw IllegalStateException(
                    "حجم فایل داده‌های مالی (backup.json) از سقف مجاز بازیابی (${formatBytesPersian(maxJsonBytes)}) بیشتر است."
                )
            }
            if (manifestJsonBytes.size.toLong() > MAX_MANIFEST_ENTRY_BYTES) {
                throw IllegalStateException(
                    "حجم فایل manifest.json از سقف مجاز بازیابی (${formatBytesPersian(MAX_MANIFEST_ENTRY_BYTES)}) بیشتر است."
                )
            }
            val totalUncompressedBackupBytes =
                activeJsonSize + manifestJsonBytes.size.toLong() + totalImagesBytes
            if (totalUncompressedBackupBytes > MAX_TOTAL_EXTRACTED_BYTES) {
                throw IllegalStateException(
                    "حجم کل داده‌ها و تصاویر پشتیبان (${formatBytesPersian(totalUncompressedBackupBytes)}) از سقف مجاز بازیابی (${formatBytesPersian(MAX_TOTAL_EXTRACTED_BYTES)}) بیشتر است."
                )
            }

            val requiredBytesForZip = totalImagesBytes + activeJsonSize + STORAGE_SAFETY_MARGIN_BYTES
            val availableForZip = getAvailableStorageBytes(workDir)
            if (availableForZip != Long.MAX_VALUE && availableForZip < requiredBytesForZip) {
                throw IllegalStateException(
                    "فضای ذخیره‌سازی دستگاه برای تهیه فایل پشتیبان کافی نیست. فضای مورد نیاز حدود ${formatBytesPersian(requiredBytesForZip)} و فضای آزاد ${formatBytesPersian(availableForZip)} است."
                )
            }

            onImageStageMetrics?.invoke(
                validateImagesNs / 1_000_000L,
                crcShaImagesNs / 1_000_000L,
                uniqueImagesBySha.size,
                rewriteJsonMs
            )

            return PreparedExportBundle(
                tempBackupJsonFile = activeJsonFile,
                manifest = manifest,
                manifestJsonBytes = manifestJsonBytes,
                uniqueImagesBySha = uniqueImagesBySha,
                missingLocalCount = missingLocalCount,
                totalImagesBytes = totalImagesBytes
            )
        } catch (e: CancellationException) {
            ProductImageStorage.unregisterActiveBackupTempFile(activeJsonFile)
            runCatching { activeJsonFile.delete() }
            runCatching { snapshot.cleanupTempFile() }
            throw e
        } catch (e: Exception) {
            ProductImageStorage.unregisterActiveBackupTempFile(activeJsonFile)
            runCatching { activeJsonFile.delete() }
            runCatching { snapshot.cleanupTempFile() }
            throw e
        }
    }

    /**
     * مسیر ترکیبی Export جریانی برای تماس‌گیرنده‌های غیر ViewModel (مانند متد مستقیم ZipBackupManager.exportZipBackupToFile).
     */
    internal suspend fun prepareStreamingExportBundle(
        context: Context,
        source: BackupJsonStreamWriter.StreamingBackupSource,
        referencedRefs: Set<String>,
        workDir: File,
        allowIncompleteBackup: Boolean,
        onProgress: (BackupProgress) -> Unit
    ): PreparedExportBundle {
        val snapshot = writeJsonSnapshotPhase(
            source = source,
            workDir = workDir,
            onProgress = onProgress
        )
        return finalizeExportBundleWithImagesPhase(
            context = context,
            snapshot = snapshot,
            referencedRefs = referencedRefs,
            workDir = workDir,
            allowIncompleteBackup = allowIncompleteBackup,
            onProgress = onProgress
        )
    }

    /**
     * فاز دوم Export جریانی (قابل اجرا خارج از قفل دیتابیس):
     * بسته‌بندی جریانی `manifest.json` + فایل موقت `backup.json` + تصاویر یکتا در فایل ZIP نهایی با جابه‌جایی اتمی.
     */
    internal suspend fun packagePreparedBundleToZip(
        bundle: PreparedExportBundle,
        finalFile: File,
        onProgress: (BackupProgress) -> Unit,
        onZipPackageMetrics: ((zipPackageMs: Long) -> Unit)? = null
    ): ExportResult {
        val backupDir = finalFile.parentFile ?: throw IllegalStateException("مسیر پوشه فایل پشتیبان نامعتبر است.")
        if (!backupDir.exists()) backupDir.mkdirs()
        val tempZipFile = File(backupDir, "${finalFile.name}.${System.nanoTime()}.tmp")
        ProductImageStorage.registerActiveBackupTempFile(tempZipFile)
        val tZipStartNs = System.nanoTime()

        try {
            currentCoroutineContext().ensureActive()
            onProgress(BackupProgress("در حال بسته‌بندی جریانی فایل پشتیبان ZIP...", 50, 0, bundle.uniqueImagesBySha.size))
            val streamBuf = ByteArray(STREAM_BUFFER_SIZE)

            FileOutputStream(tempZipFile).use { rawFos ->
                BufferedOutputStream(rawFos, STREAM_BUFFER_SIZE * 2).use { bos ->
                    ZipOutputStream(bos).use { zos ->
                        // ۱. manifest.json (DEFLATED)
                        currentCoroutineContext().ensureActive()
                        val manifestEntry = ZipEntry(ENTRY_MANIFEST_JSON).apply {
                            method = ZipEntry.DEFLATED
                        }
                        zos.putNextEntry(manifestEntry)
                        zos.write(bundle.manifestJsonBytes)
                        zos.closeEntry()

                        // ۲. backup.json (DEFLATED — جریان مستقیم از فایل موقت دیسک بدون ByteArray در RAM)
                        currentCoroutineContext().ensureActive()
                        val backupEntry = ZipEntry(ENTRY_BACKUP_JSON).apply {
                            method = ZipEntry.DEFLATED
                        }
                        zos.putNextEntry(backupEntry)
                        var copiedJsonBytes = 0L
                        var chunkCounter = 0
                        FileInputStream(bundle.tempBackupJsonFile).use { fis ->
                            BufferedInputStream(fis, STREAM_BUFFER_SIZE * 2).use { bis ->
                                while (true) {
                                    if (chunkCounter++ % 16 == 0) {
                                        currentCoroutineContext().ensureActive()
                                    }
                                    val n = bis.read(streamBuf)
                                    if (n <= 0) break
                                    zos.write(streamBuf, 0, n)
                                    copiedJsonBytes += n
                                }
                            }
                        }
                        if (copiedJsonBytes != bundle.manifest.backupJsonSize) {
                            throw IllegalStateException("اندازه فایل موقت backup.json حین فشرده‌سازی تغییر کرد.")
                        }
                        zos.closeEntry()

                        // ۳. product_images/img_<sha256>.webp (STORED با CRC32 و اندازه دقیق)
                        val totalUnique = bundle.uniqueImagesBySha.size
                        var writtenImages = 0
                        for ((_, pair) in bundle.uniqueImagesBySha) {
                            currentCoroutineContext().ensureActive()
                            val (sourceFile, imgMeta) = pair
                            if (!sourceFile.exists() || !sourceFile.isFile) {
                                throw IllegalStateException("فایل تصویر ${imgMeta.fileName} در میانه پشتیبان‌گیری در دسترس نیست.")
                            }
                            val imgEntry = ZipEntry(imgMeta.path).apply {
                                method = ZipEntry.STORED
                                size = imgMeta.size
                                compressedSize = imgMeta.size
                                crc = imgMeta.crc32
                            }
                            zos.putNextEntry(imgEntry)
                            var actualCopied = 0L
                            var imgChunkCounter = 0
                            FileInputStream(sourceFile).use { fis ->
                                while (true) {
                                    if (imgChunkCounter++ % 16 == 0) {
                                        currentCoroutineContext().ensureActive()
                                    }
                                    val n = fis.read(streamBuf)
                                    if (n <= 0) break
                                    zos.write(streamBuf, 0, n)
                                    actualCopied += n
                                }
                            }
                            if (actualCopied != imgMeta.size) {
                                throw IllegalStateException("اندازه فایل تصویر ${imgMeta.fileName} حین تهیه پشتیبان تغییر کرد.")
                            }
                            zos.closeEntry()
                            writtenImages++
                            if (totalUnique > 0 && (writtenImages % 20 == 0 || writtenImages == totalUnique)) {
                                val pct = 55 + (writtenImages * 40 / totalUnique)
                                onProgress(
                                    BackupProgress(
                                        "ذخیره تصاویر در فایل پشتیبان ($writtenImages از $totalUnique)...",
                                        pct,
                                        writtenImages,
                                        totalUnique
                                    )
                                )
                            }
                        }
                        zos.finish()
                        bos.flush()
                        runCatching { rawFos.fd.sync() }
                    }
                }
            }

            currentCoroutineContext().ensureActive()
            ProductImageStorage.atomicMoveToDestination(
                tempFile = tempZipFile,
                destFile = finalFile,
                expectedSha256 = null,
                preserveExistingIfValid = false
            )

            val zipPackageMs = (System.nanoTime() - tZipStartNs) / 1_000_000L
            onZipPackageMetrics?.invoke(zipPackageMs)
            onProgress(BackupProgress("فایل پشتیبان جامع آماده شد.", 100, bundle.uniqueImagesBySha.size, bundle.uniqueImagesBySha.size))
            return ExportResult(
                zipFile = finalFile,
                manifest = bundle.manifest,
                missingLocalImagesCount = bundle.missingLocalCount,
                totalZipBytes = finalFile.length()
            )
        } catch (e: CancellationException) {
            runCatching { tempZipFile.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { tempZipFile.delete() }
            throw e
        } finally {
            ProductImageStorage.unregisterActiveBackupTempFile(tempZipFile)
            bundle.cleanupTempFile()
        }
    }

    /**
     * ساخت فایل پشتیبان جامع ZIP به‌صورت کاملاً Streaming از روی لیست‌های Snapshot.
     * - تصاویر مشترک یا هم‌محتوا (حتی با نام‌های قدیمی متفاوت) بر اساس SHA-256 فقط یک‌بار ذخیره می‌شوند.
     * - تصاویر بندانگشتی (Thumbnail) در بکاپ ذخیره نمی‌شوند.
     * - JSON به‌صورت جریانی (`JsonWriter` -> فایل موقت -> `ZipOutputStream` DEFLATED) بدون String/ByteArray/DOM در RAM نوشته می‌شود.
     */
    suspend fun exportZipBackupToFile(
        context: Context,
        customers: List<CustomerEntity>,
        invoices: List<SalesInvoiceEntity>,
        inventory: List<GoldItemEntity>,
        customerCredits: List<CustomerCreditEntity> = emptyList(),
        meltBatches: List<MeltBatchEntity> = emptyList(),
        cheques: List<ChequeEntity> = emptyList(),
        priceAlerts: List<PriceAlertEntity> = emptyList(),
        storeSettings: DataBackupManager.StoreBackupSettings? = null,
        outputFile: File? = null,
        alreadyPinnedOperationId: String? = null,
        allowIncompleteBackup: Boolean = false,
        onProgress: (BackupProgress) -> Unit = {},
        inventoryPartEvents: List<InventoryPartEventEntity> = emptyList()
    ): ExportResult = withContext(Dispatchers.IO) {
        val opId = alreadyPinnedOperationId ?: "zip_export_${UUID.randomUUID()}"
        val referencedRefs = ProductImageStorage.collectAllReferencedImageRefs(inventory, invoices, customerCredits)
        if (alreadyPinnedOperationId == null) {
            ProductImageStorage.pinImagesForBackup(opId, referencedRefs)
        }
        val finalFile = resolveDefaultBackupFile(context, outputFile)
        val workDir = finalFile.parentFile ?: File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
        val source = BackupJsonStreamWriter.ListBackupSource(
            customers = customers,
            invoices = invoices,
            inventory = inventory,
            customerCredits = customerCredits,
            meltBatches = meltBatches,
            cheques = cheques,
            priceAlerts = priceAlerts,
            storeSettings = storeSettings,
            inventoryPartEvents = inventoryPartEvents
        )
        try {
            val bundle = prepareStreamingExportBundle(
                context = context,
                source = source,
                referencedRefs = referencedRefs,
                workDir = workDir,
                allowIncompleteBackup = allowIncompleteBackup,
                onProgress = onProgress
            )
            packagePreparedBundleToZip(
                bundle = bundle,
                finalFile = finalFile,
                onProgress = onProgress
            )
        } finally {
            if (alreadyPinnedOperationId == null) {
                ProductImageStorage.unpinImagesForBackup(opId)
            }
        }
    }

    /**
     * کپی جریانی فایل ZIP ساخته‌شده به آدرس SAF انتخابی کاربر (با پشتیبانی لغو و درصد پیشرفت)
     */
    suspend fun streamFileToUri(
        context: Context,
        sourceFile: File,
        destUri: Uri,
        onProgress: (BackupProgress) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val total = sourceFile.length().coerceAtLeast(1L)
        val buf = ByteArray(STREAM_BUFFER_SIZE * 2)
        var copied = 0L
        try {
            val os = context.contentResolver.openOutputStream(destUri) ?: return@withContext false
            os.use { rawOut ->
                BufferedOutputStream(rawOut, STREAM_BUFFER_SIZE * 2).use { out ->
                    FileInputStream(sourceFile).use { fis ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = fis.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            copied += n
                            val pct = ((copied * 100L) / total).toInt().coerceIn(0, 100)
                            onProgress(BackupProgress("در حال ذخیره فایل پشتیبان در حافظه...", pct))
                        }
                        out.flush()
                    }
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "streamFileToUri failed: ${e::class.java.simpleName}")
            false
        }
    }

    /**
     * اشتراک‌گذاری محلی فایل پشتیبان ZIP از طریق FileProvider و منوی اشتراک اندروید
     */
    fun shareZipBackupFile(context: Context, zipFile: File) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                zipFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "فایل پشتیبان جامع سامانه زرنگر (ZIP)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "فایل پشتیبان یکپارچه سامانه زرنگر شامل اطلاعات مالی، انبار، مشتریان، چک‌ها، ذوب و تصاویر اصلی کالاها."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "ارسال و اشتراک‌گذاری فایل پشتیبان جامع")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "خطا در اشتراک‌گذاری: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * بررسی و اعتبارسنجی فایل انتخابی کاربر از SAF (تشخیص خودکار ZIP یا JSON قدیمی)
     */
    suspend fun inspectBackupUri(
        context: Context,
        uri: Uri,
        onProgress: (BackupProgress) -> Unit = {}
    ): Result<InspectedBackup> = withContext(Dispatchers.IO) {
        val stagingRoot = ProductImageStorage.getStagingRootDir(context)
        val tempInput = File(stagingRoot, "incoming_${UUID.randomUUID()}.tmp")
        try {
            currentCoroutineContext().ensureActive()
            onProgress(BackupProgress("در حال خواندن فایل پشتیبان...", 5))

            val availableBeforeCopy = getAvailableStorageBytes(stagingRoot)
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalArgumentException("امکان باز کردن فایل انتخابی وجود ندارد."))

            var copiedBytes = 0L
            inputStream.use { raw ->
                FileOutputStream(tempInput).use { fos ->
                    val buf = ByteArray(STREAM_BUFFER_SIZE * 2)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = raw.read(buf)
                        if (n <= 0) break
                        copiedBytes += n
                        if (copiedBytes > MAX_TOTAL_EXTRACTED_BYTES) {
                            throw IllegalArgumentException("حجم فایل پشتیبان از سقف مجاز بیشتر است.")
                        }
                        if (availableBeforeCopy != Long.MAX_VALUE && copiedBytes > availableBeforeCopy - STORAGE_SAFETY_MARGIN_BYTES) {
                            throw IllegalStateException("فضای ذخیره‌سازی دستگاه برای بررسی و بازیابی فایل پشتیبان کافی نیست.")
                        }
                        fos.write(buf, 0, n)
                    }
                    fos.flush()
                }
            }

            inspectBackupFile(context, tempInput, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempInput.delete() }
        }
    }

    /**
     * بررسی، استخراج در پوشه موقت Staging و اعتبارسنجی کامل فایل پشتیبان (ZIP یا JSON قدیمی) به‌صورت کاملاً جریانی.
     * - فایل `backup.json` بدون بارگذاری در RAM مستقیم روی دیسک staging استخراج شده و با `JsonReader` اعتبارسنجی می‌شود.
     * - در صورت هرگونه خطا، خرابی، کمبود فضا یا لغو، پوشه Staging پاک می‌شود و هیچ تغییری در داده‌های زنده ایجاد نمی‌شود.
     */
    suspend fun inspectBackupFile(
        context: Context,
        sourceFile: File,
        onProgress: (BackupProgress) -> Unit = {}
    ): Result<InspectedBackup> = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("فایل پشتیبان خالی یا ناموجود است."))
        }

        val isZip = isZipMagicHeader(sourceFile)
        if (!isZip) {
            return@withContext inspectLegacyJsonFile(context, sourceFile, onProgress)
        }

        val stagingRoot = ProductImageStorage.getStagingRootDir(context)
        val stagingDir = File(stagingRoot, "restore_${UUID.randomUUID()}")
        try {
            currentCoroutineContext().ensureActive()
            val available = getAvailableStorageBytes(stagingRoot)
            val estimatedNeeded = sourceFile.length() + STORAGE_SAFETY_MARGIN_BYTES
            if (available != Long.MAX_VALUE && available < estimatedNeeded) {
                throw IllegalStateException(
                    "فضای ذخیره‌سازی دستگاه برای استخراج و بازیابی بکاپ کافی نیست. فضای آزاد: ${formatBytesPersian(available)}"
                )
            }
            val maxAllowedExtractByDisk = if (available == Long.MAX_VALUE) {
                Long.MAX_VALUE
            } else {
                (available - STORAGE_SAFETY_MARGIN_BYTES).coerceAtLeast(0L)
            }

            ProductImageStorage.registerActiveStagingDir(stagingDir)
            if (!stagingDir.mkdirs()) {
                ProductImageStorage.unregisterActiveStagingDir(stagingDir)
                throw IllegalStateException("امکان ایجاد پوشه موقت برای اعتبارسنجی پشتیبان وجود ندارد.")
            }

            onProgress(BackupProgress("استخراج جریانی و بررسی امنیتی ساختار ZIP...", 15))

            val maxJsonBytes = effectiveMaxJsonEntryBytes()
            val maxTotalRecords = effectiveMaxTotalRecords()
            val extractedImagesByPath = LinkedHashMap<String, Triple<File, Long, String>>() // path -> (file, size, sha256)
            var manifestBytes: ByteArray? = null
            var stagedBackupJsonFile: File? = null
            var backupJsonSize = -1L
            var backupJsonSha256: String? = null
            var entryCount = 0
            var totalExtractedBytes = 0L

            ZipInputStream(BufferedInputStream(FileInputStream(sourceFile), STREAM_BUFFER_SIZE * 2)).use { zis ->
                val seenEntries = HashSet<String>()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ZIP_ENTRIES) {
                        throw SecurityException("تعداد فایل‌های داخل آرشیو ZIP از سقف مجاز فراتر رفته است.")
                    }

                    val rawName = entry.name ?: throw SecurityException("نام فایل داخل ZIP نامعتبر است.")
                    validateZipEntryPathSecurity(rawName)

                    if (entry.isDirectory) {
                        if (rawName != ENTRY_IMAGES_DIR) {
                            throw SecurityException("پوشه غیرمجاز در فایل پشتیبان یافت شد: $rawName")
                        }
                        zis.closeEntry()
                        continue
                    }

                    if (!seenEntries.add(rawName)) {
                        throw SecurityException("فایل تکراری در آرشیو ZIP یافت شد: $rawName")
                    }

                    when {
                        rawName == ENTRY_MANIFEST_JSON -> {
                            val bytes = readEntryBoundedBytes(zis, MAX_MANIFEST_ENTRY_BYTES, ENTRY_MANIFEST_JSON)
                            totalExtractedBytes += bytes.size
                            checkTotalExtractedLimit(totalExtractedBytes, maxAllowedExtractByDisk)
                            manifestBytes = bytes
                        }

                        rawName == ENTRY_BACKUP_JSON -> {
                            val outJsonFile = File(stagingDir, ENTRY_BACKUP_JSON)
                            if (!ProductImageStorage.isFileStrictlyInsideDir(stagingDir, outJsonFile)) {
                                throw SecurityException("مسیر فایل backup.json نامعتبر است.")
                            }
                            val remainingDiskAllowance = if (maxAllowedExtractByDisk == Long.MAX_VALUE) {
                                Long.MAX_VALUE
                            } else {
                                (maxAllowedExtractByDisk - totalExtractedBytes).coerceAtLeast(0L)
                            }
                            val (jsonSize, jsonSha) = streamEntryToFileBounded(
                                zis = zis,
                                outFile = outJsonFile,
                                maxBytes = maxJsonBytes,
                                maxDiskBytes = remainingDiskAllowance,
                                entryLabel = ENTRY_BACKUP_JSON
                            )
                            totalExtractedBytes += jsonSize
                            checkTotalExtractedLimit(totalExtractedBytes, maxAllowedExtractByDisk)
                            stagedBackupJsonFile = outJsonFile
                            backupJsonSize = jsonSize
                            backupJsonSha256 = jsonSha
                        }

                        rawName.startsWith(ENTRY_IMAGES_DIR) -> {
                            val fileName = rawName.removePrefix(ENTRY_IMAGES_DIR)
                            if (!ProductImageStorage.isSafeFileName(fileName)) {
                                throw SecurityException("نام فایل تصویر غیرمجاز در آرشیو ZIP: $rawName")
                            }
                            if (fileName.contains("_thumb.")) {
                                throw SecurityException("فایل بندانگشتی غیرمجاز داخل آرشیو پشتیبان یافت شد: $rawName")
                            }
                            val targetDir = File(stagingDir, ProductImageStorage.IMAGES_DIR_NAME).apply { if (!exists()) mkdirs() }
                            val outFile = File(targetDir, fileName)
                            if (!ProductImageStorage.isFileStrictlyInsideDir(stagingDir, outFile) ||
                                !ProductImageStorage.isFileStrictlyInsideDir(targetDir, outFile)
                            ) {
                                throw SecurityException("حمله پیمایش مسیر (Zip Slip) در فایل پشتیبان شناسایی و مسدود شد.")
                            }

                            val remainingDiskAllowance = if (maxAllowedExtractByDisk == Long.MAX_VALUE) {
                                Long.MAX_VALUE
                            } else {
                                (maxAllowedExtractByDisk - totalExtractedBytes).coerceAtLeast(0L)
                            }
                            val (imgSize, imgSha) = streamEntryToFileBounded(
                                zis = zis,
                                outFile = outFile,
                                maxBytes = MAX_SINGLE_IMAGE_BYTES,
                                maxDiskBytes = remainingDiskAllowance,
                                entryLabel = rawName
                            )
                            totalExtractedBytes += imgSize
                            checkTotalExtractedLimit(totalExtractedBytes, maxAllowedExtractByDisk)
                            extractedImagesByPath[rawName] = Triple(outFile, imgSize, imgSha)

                            if (entryCount % 25 == 0) {
                                val pct = (15 + (entryCount * 35 / maxOf(entryCount + 10, 50))).coerceAtMost(55)
                                onProgress(BackupProgress("استخراج و بررسی تصاویر ($entryCount)...", pct, entryCount, 0))
                            }
                        }

                        else -> {
                            throw SecurityException("فایل غیرمجاز در آرشیو پشتیبان وجود دارد: $rawName")
                        }
                    }
                    zis.closeEntry()
                }
            }

            currentCoroutineContext().ensureActive()
            onProgress(BackupProgress("اعتبارسنجی Manifest و هش SHA-256...", 60))

            val rawManifestBytes = manifestBytes
                ?: throw IllegalArgumentException("فایل manifest.json در آرشیو پشتیبان وجود ندارد.")
            val jsonFileOnDisk = stagedBackupJsonFile
                ?: throw IllegalArgumentException("فایل backup.json در آرشیو پشتیبان وجود ندارد.")

            val manifest = parseAndValidateManifest(String(rawManifestBytes, StandardCharsets.UTF_8))

            // بررسی اندازه و SHA-256 فایل backup.json
            if (backupJsonSize != manifest.backupJsonSize) {
                throw IllegalArgumentException("اندازه فایل backup.json با مقدار ثبت‌شده در manifest.json مطابقت ندارد.")
            }
            if (!backupJsonSha256.equals(manifest.backupJsonSha256, ignoreCase = true)) {
                throw IllegalArgumentException("کد صحت (SHA-256) فایل backup.json نامعتبر است؛ فایل پشتیبان دستکاری یا خراب شده است.")
            }

            // بررسی و اعتبارسنجی کاملاً جریانی تمام رکوردهای مالی، اقساط، اعتبارات، چک‌ها، روابط ارجاعی و مسیرهای تصویر
            onProgress(BackupProgress("اعتبارسنجی جریانی اطلاعات مالی، اقساط و چک‌ها...", 68))
            val summary = BackupJsonStreamReader.inspectAndValidateFile(
                jsonFile = jsonFileOnDisk,
                strictReferentialIntegrity = true,
                validateImageRefsSafe = true,
                maxTotalRecords = maxTotalRecords,
                onProgress = { validated ->
                    if (validated % 2000 == 0) {
                        onProgress(BackupProgress("اعتبارسنجی رکوردهای مالی ($validated)...", 75, validated, 0))
                    }
                }
            )

            // بررسی تطابق کامل بین manifest.images و فایل‌های استخراج‌شده در staging
            onProgress(BackupProgress("کنترل صحت تک‌تک تصاویر استخراج‌شده...", 85))
            val stagedImageMap = LinkedHashMap<String, File>()
            val manifestPaths = HashSet<String>()

            for ((idx, imgMeta) in manifest.images.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (!manifestPaths.add(imgMeta.path)) {
                    throw IllegalArgumentException("مسیر تصویر تکراری در manifest.json یافت شد: ${imgMeta.path}")
                }
                val extracted = extractedImagesByPath[imgMeta.path]
                    ?: throw IllegalArgumentException("تصویر «${imgMeta.fileName}» در manifest ثبت شده اما در فایل ZIP وجود ندارد.")
                val (stagedFile, actualSize, actualSha) = extracted
                if (actualSize != imgMeta.size) {
                    throw IllegalArgumentException("اندازه تصویر «${imgMeta.fileName}» با manifest همخوانی ندارد.")
                }
                if (!actualSha.equals(imgMeta.sha256, ignoreCase = true)) {
                    throw IllegalArgumentException("کد صحت (SHA-256) تصویر «${imgMeta.fileName}» نامعتبر است؛ تصویر خراب یا دستکاری شده است.")
                }
                val imgValidation = ProductImageStorage.validateImageFile(stagedFile)
                if (!imgValidation.isValid) {
                    throw IllegalArgumentException(
                        "فایل تصویر «${imgMeta.fileName}» خراب یا نامعتبر است: ${imgValidation.reason ?: "ساختار تصویر قابل خواندن نیست."}"
                    )
                }
                stagedImageMap[imgMeta.path] = stagedFile
                if (manifest.images.isNotEmpty() && (idx % 25 == 0 || idx == manifest.images.lastIndex)) {
                    val pct = 85 + ((idx + 1) * 12 / manifest.images.size)
                    onProgress(BackupProgress("اعتبارسنجی تصاویر (${idx + 1}/${manifest.images.size})...", pct, idx + 1, manifest.images.size))
                }
            }

            // هیچ فایل تصویر اضافه‌ای خارج از manifest مجاز نیست
            val unmanifested = extractedImagesByPath.keys - manifestPaths
            if (unmanifested.isNotEmpty()) {
                throw SecurityException("تصاویر ثبت‌نشده در manifest در فایل پشتیبان یافت شد: ${unmanifested.first()}")
            }

            // تمام تصاویر ارجاع‌شده در انبار، فاکتورها، مرجوعی‌ها و اعتبارات باید داخل بکاپ موجود باشند
            for (reqRef in summary.referencedImageRefs) {
                if (!stagedImageMap.containsKey(reqRef)) {
                    throw IllegalArgumentException("تصویر مورد نیاز «$reqRef» که به یکی از کالاها یا اسناد متصل است، در فایل پشتیبان یافت نشد.")
                }
            }

            onProgress(BackupProgress("فایل پشتیبان ZIP کاملاً معتبر است.", 100, stagedImageMap.size, stagedImageMap.size))
            Result.success(
                InspectedBackup.ZipBackup(
                    summary = summary,
                    manifest = manifest,
                    stagingDir = stagingDir,
                    stagedImageFilesByPath = stagedImageMap,
                    archiveSizeBytes = sourceFile.length(),
                    stagedBackupJsonFile = jsonFileOnDisk
                )
            )
        } catch (e: CancellationException) {
            ProductImageStorage.unregisterActiveStagingDir(stagingDir)
            runCatching { stagingDir.deleteRecursively() }
            throw e
        } catch (e: Exception) {
            ProductImageStorage.unregisterActiveStagingDir(stagingDir)
            runCatching { stagingDir.deleteRecursively() }
            Result.failure(e)
        }
    }

    private suspend fun inspectLegacyJsonFile(
        context: Context,
        sourceFile: File,
        onProgress: (BackupProgress) -> Unit
    ): Result<InspectedBackup> {
        val stagingRoot = ProductImageStorage.getStagingRootDir(context)
        val stagingDir = File(stagingRoot, "restore_legacy_${UUID.randomUUID()}")
        return try {
            currentCoroutineContext().ensureActive()
            val maxJsonBytes = effectiveMaxJsonEntryBytes()
            if (sourceFile.length() > maxJsonBytes) {
                return Result.failure(
                    IllegalArgumentException("حجم فایل JSON (${formatBytesPersian(sourceFile.length())}) از حد مجاز (${formatBytesPersian(maxJsonBytes)}) بیشتر است.")
                )
            }
            val available = getAvailableStorageBytes(stagingRoot)
            if (available != Long.MAX_VALUE && available < sourceFile.length() + STORAGE_SAFETY_MARGIN_BYTES) {
                return Result.failure(
                    IllegalStateException("فضای ذخیره‌سازی دستگاه برای بررسی فایل پشتیبان JSON کافی نیست.")
                )
            }

            ProductImageStorage.registerActiveStagingDir(stagingDir)
            if (!stagingDir.mkdirs()) {
                ProductImageStorage.unregisterActiveStagingDir(stagingDir)
                throw IllegalStateException("امکان ایجاد پوشه موقت برای بررسی فایل پشتیبان JSON وجود ندارد.")
            }

            val stagedJsonFile = File(stagingDir, ENTRY_BACKUP_JSON)
            onProgress(BackupProgress("آماده‌سازی جریانی فایل پشتیبان JSON قدیمی...", 20))
            val buf = ByteArray(STREAM_BUFFER_SIZE)
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            var chunkCounter = 0
            FileInputStream(sourceFile).use { fis ->
                FileOutputStream(stagedJsonFile).use { fos ->
                    while (true) {
                        if (chunkCounter++ % 16 == 0) {
                            currentCoroutineContext().ensureActive()
                        }
                        val n = fis.read(buf)
                        if (n <= 0) break
                        copied += n
                        if (copied > maxJsonBytes) {
                            throw SecurityException("حجم فایل JSON از سقف مجاز فراتر رفته است.")
                        }
                        digest.update(buf, 0, n)
                        fos.write(buf, 0, n)
                    }
                    fos.flush()
                }
            }
            val legacyJsonSha256 = digest.digest().joinToString("") { "%02x".format(it) }

            onProgress(BackupProgress("اعتبارسنجی جریانی فایل پشتیبان JSON قدیمی...", 55))
            val summary = BackupJsonStreamReader.inspectAndValidateFile(
                jsonFile = stagedJsonFile,
                strictReferentialIntegrity = true,
                validateImageRefsSafe = false,
                maxTotalRecords = effectiveMaxTotalRecords()
            )

            var missingLocal = 0
            for (ref in summary.referencedImageRefs) {
                if (ProductImageStorage.resolveOriginalFile(context, ref) == null) {
                    missingLocal++
                }
            }

            onProgress(BackupProgress("فایل پشتیبان JSON قدیمی معتبر است.", 100))
            Result.success(
                InspectedBackup.LegacyJsonBackup(
                    summary = summary,
                    referencedImagesCount = summary.referencedImageRefs.size,
                    missingLocalImagesCount = missingLocal,
                    archiveSizeBytes = sourceFile.length(),
                    stagingDir = stagingDir,
                    stagedBackupJsonFile = stagedJsonFile,
                    backupJsonSize = copied,
                    backupJsonSha256 = legacyJsonSha256
                )
            )
        } catch (e: CancellationException) {
            ProductImageStorage.unregisterActiveStagingDir(stagingDir)
            runCatching { stagingDir.deleteRecursively() }
            throw e
        } catch (e: Exception) {
            ProductImageStorage.unregisterActiveStagingDir(stagingDir)
            runCatching { stagingDir.deleteRecursively() }
            Result.failure(e)
        }
    }

    private fun isZipMagicHeader(file: File): Boolean {
        val header = ByteArray(4)
        val read = try {
            FileInputStream(file).use { it.read(header) }
        } catch (_: Exception) {
            0
        }
        return read >= 4 &&
            header[0] == 0x50.toByte() && // 'P'
            header[1] == 0x4B.toByte() && // 'K'
            (header[2] == 0x03.toByte() || header[2] == 0x05.toByte() || header[2] == 0x07.toByte()) &&
            (header[3] == 0x04.toByte() || header[3] == 0x06.toByte() || header[3] == 0x08.toByte())
    }

    private fun validateZipEntryPathSecurity(rawName: String) {
        if (rawName.isBlank()) throw SecurityException("مسیر خالی در فایل ZIP مجاز نیست.")
        if (rawName.contains('\u0000') || rawName.contains('\\') || rawName.startsWith("/")) {
            throw SecurityException("مسیر غیرمجاز در فایل ZIP شناسایی شد: $rawName")
        }
        val segments = rawName.split('/')
        if (segments.any { it == ".." || it == "." }) {
            throw SecurityException("حمله پیمایش مسیر (Zip Slip) در فایل ZIP مسدود شد: $rawName")
        }
        if (rawName.startsWith(ENTRY_IMAGES_DIR)) {
            val rest = rawName.removePrefix(ENTRY_IMAGES_DIR)
            if (rest.contains('/')) {
                throw SecurityException("زیرپوشه غیرمجاز داخل پوشه تصاویر ZIP: $rawName")
            }
        } else if (rawName != ENTRY_BACKUP_JSON && rawName != ENTRY_MANIFEST_JSON) {
            throw SecurityException("فایل غیرمجاز داخل آرشیو ZIP: $rawName")
        }
    }

    private fun checkTotalExtractedLimit(totalBytes: Long, maxAllowedByDisk: Long) {
        if (totalBytes > MAX_TOTAL_EXTRACTED_BYTES) {
            throw SecurityException("حجم کل داده‌های استخراج‌شده از سقف مجاز فراتر رفت (احتمال Zip Bomb).")
        }
        if (maxAllowedByDisk != Long.MAX_VALUE && totalBytes > maxAllowedByDisk) {
            throw IllegalStateException("فضای ذخیره‌سازی دستگاه حین استخراج فایل پشتیبان پر شد.")
        }
    }

    private suspend fun readEntryBoundedBytes(zis: InputStream, maxBytes: Long, label: String): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(STREAM_BUFFER_SIZE)
        var total = 0L
        var chunkCounter = 0
        while (true) {
            if (chunkCounter++ % 16 == 0) {
                currentCoroutineContext().ensureActive()
            }
            val n = zis.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) {
                throw SecurityException("حجم فایل $label از حد مجاز فراتر رفته است.")
            }
            baos.write(buf, 0, n)
        }
        return baos.toByteArray()
    }

    private suspend fun streamEntryToFileBounded(
        zis: InputStream,
        outFile: File,
        maxBytes: Long,
        maxDiskBytes: Long,
        entryLabel: String
    ): Pair<Long, String> {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(STREAM_BUFFER_SIZE)
        var total = 0L
        var chunkCounter = 0
        FileOutputStream(outFile).use { fos ->
            BufferedOutputStream(fos, STREAM_BUFFER_SIZE).use { bos ->
                while (true) {
                    if (chunkCounter++ % 16 == 0) {
                        currentCoroutineContext().ensureActive()
                    }
                    val n = zis.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) {
                        throw SecurityException("حجم فایل $entryLabel از سقف مجاز بیشتر است.")
                    }
                    if (maxDiskBytes != Long.MAX_VALUE && total > maxDiskBytes) {
                        throw IllegalStateException("فضای ذخیره‌سازی دستگاه حین استخراج $entryLabel کافی نیست.")
                    }
                    bos.write(buf, 0, n)
                    md.update(buf, 0, n)
                }
                bos.flush()
            }
        }
        val shaHex = md.digest().joinToString("") { "%02x".format(it) }
        return Pair(total, shaHex)
    }

    private fun serializeManifest(manifest: BackupManifest): String {
        val root = JSONObject()
        root.put("format", manifest.format)
        root.put("formatVersion", manifest.formatVersion)
        root.put("backupJsonVersion", manifest.backupJsonVersion)
        root.put("createdAtShamsi", manifest.createdAtShamsi)
        root.put("timestamp", manifest.timestamp)
        root.put(
            "backupJson",
            JSONObject().apply {
                put("path", ENTRY_BACKUP_JSON)
                put("size", manifest.backupJsonSize)
                put("sha256", manifest.backupJsonSha256)
            }
        )
        root.put("imagesCount", manifest.images.size)
        root.put("totalImagesBytes", manifest.images.sumOf { it.size })
        if (manifest.missingImagesCount > 0 || manifest.missingImages.isNotEmpty()) {
            root.put("missingImagesCount", manifest.missingImagesCount)
            val missingArr = JSONArray()
            manifest.missingImages.forEach { missingArr.put(it) }
            root.put("missingImages", missingArr)
        }
        val arr = JSONArray()
        for (img in manifest.images) {
            arr.put(
                JSONObject().apply {
                    put("path", img.path)
                    put("fileName", img.fileName)
                    put("size", img.size)
                    put("crc32", img.crc32)
                    put("sha256", img.sha256)
                }
            )
        }
        root.put("images", arr)
        return root.toString()
    }

    private fun parseAndValidateManifest(rawJson: String): BackupManifest {
        val obj = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            throw IllegalArgumentException("ساختار فایل manifest.json خراب است.", e)
        }

        val format = obj.optString("format", "")
        if (format != FORMAT_IDENTIFIER) {
            throw IllegalArgumentException("شناسه فرمت فایل پشتیبان ZIP معتبر نیست.")
        }
        val formatVersion = obj.optInt("formatVersion", 0)
        if (formatVersion <= 0 || formatVersion > MAX_SUPPORTED_FORMAT_VERSION) {
            throw IllegalArgumentException("نسخه فرمت بکاپ ZIP ($formatVersion) توسط این نسخه برنامه پشتیبانی نمی‌شود.")
        }
        val backupJsonVersion = obj.optInt("backupJsonVersion", 0)
        val createdAtShamsi = obj.optString("createdAtShamsi", "")
        val timestamp = obj.optLong("timestamp", 0L)

        val backupJsonObj = obj.optJSONObject("backupJson")
            ?: throw IllegalArgumentException("مشخصات backup.json در manifest.json یافت نشد.")
        val backupJsonPath = backupJsonObj.optString("path", "")
        val backupJsonSize = backupJsonObj.optLong("size", -1L)
        val backupJsonSha256 = backupJsonObj.optString("sha256", "").trim().lowercase()
        if (backupJsonPath != ENTRY_BACKUP_JSON || backupJsonSize <= 0L || backupJsonSha256.length != 64) {
            throw IllegalArgumentException("مشخصات صحت‌سنجی backup.json در manifest نامعتبر است.")
        }

        val imagesArr = obj.optJSONArray("images")
            ?: throw IllegalArgumentException("فهرست تصاویر در manifest.json نامعتبر است.")
        val images = ArrayList<ManifestImageEntry>(imagesArr.length())
        for (i in 0 until imagesArr.length()) {
            val imgObj = imagesArr.optJSONObject(i)
                ?: throw IllegalArgumentException("ردیف تصویر شماره ${i + 1} در manifest.json نامعتبر است.")
            val path = imgObj.optString("path", "").trim()
            val fileName = imgObj.optString("fileName", "").trim()
            val size = imgObj.optLong("size", -1L)
            val crc32 = imgObj.optLong("crc32", -1L)
            val sha256 = imgObj.optString("sha256", "").trim().lowercase()

            if (!path.startsWith(ENTRY_IMAGES_DIR) ||
                path != "$ENTRY_IMAGES_DIR$fileName" ||
                !ProductImageStorage.isSafeFileName(fileName)
            ) {
                throw SecurityException("مسیر تصویر نامعتبر در manifest.json: $path")
            }
            if (size <= 0L || size > MAX_SINGLE_IMAGE_BYTES || sha256.length != 64) {
                throw IllegalArgumentException("مشخصات اندازه یا هش تصویر «$fileName» در manifest نامعتبر است.")
            }
            images.add(
                ManifestImageEntry(
                    path = path,
                    fileName = fileName,
                    size = size,
                    crc32 = crc32,
                    sha256 = sha256
                )
            )
        }

        val declaredCount = obj.optInt("imagesCount", images.size)
        if (declaredCount != images.size) {
            throw IllegalArgumentException("تعداد تصاویر اعلام‌شده در manifest ($declaredCount) با فهرست تصاویر (${images.size}) همخوانی ندارد.")
        }

        val missingCount = obj.optInt("missingImagesCount", 0).coerceAtLeast(0)
        val missingList = buildList {
            val missingArr = obj.optJSONArray("missingImages")
            if (missingArr != null) {
                for (i in 0 until missingArr.length()) {
                    val v = missingArr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }

        val effectiveMissingCount = maxOf(missingCount, missingList.size)

        return BackupManifest(
            format = format,
            formatVersion = formatVersion,
            backupJsonVersion = backupJsonVersion,
            createdAtShamsi = createdAtShamsi,
            timestamp = timestamp,
            backupJsonSize = backupJsonSize,
            backupJsonSha256 = backupJsonSha256,
            images = images,
            missingImagesCount = effectiveMissingCount,
            missingImages = missingList
        )
    }
}
