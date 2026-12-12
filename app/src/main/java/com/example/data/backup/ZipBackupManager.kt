package com.example.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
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
 * موتور پشتیبان‌گیری جامع ZIP (Streaming) و بازیابی Staging ایمن با بررسی کامل:
 * - backup.json (DEFLATED) + manifest.json (DEFLATED) + product_images/ (STORED با CRC32 و اندازه دقیق)
 * - کنترل صحت SHA-256 برای JSON و تمام تصاویر
 * - مقابله با Zip Slip، مسیرهای نامعتبر، فایل‌های غیرمجاز و Zip Bomb
 * - پشتیبانی کامل از بازیابی فایل‌های JSON قدیمی
 * - پردازش جریانی (Streaming) بدون بارگذاری هم‌زمان کل فایل‌ها در RAM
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
    const val MAX_JSON_ENTRY_BYTES = 64L * 1024L * 1024L
    const val MAX_SINGLE_IMAGE_BYTES = ProductImageStorage.MAX_SINGLE_IMAGE_BYTES
    const val MAX_TOTAL_EXTRACTED_BYTES = 2L * 1024L * 1024L * 1024L
    const val STORAGE_SAFETY_MARGIN_BYTES = 5L * 1024L * 1024L

    private const val STREAM_BUFFER_SIZE = 16 * 1024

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

    sealed class InspectedBackup {
        abstract val payload: DataBackupManager.BackupPayload
        abstract val archiveSizeBytes: Long

        data class ZipBackup(
            override val payload: DataBackupManager.BackupPayload,
            val manifest: BackupManifest,
            val stagingDir: File,
            val stagedImageFilesByPath: Map<String, File>,
            override val archiveSizeBytes: Long
        ) : InspectedBackup() {
            val missingImagesCount: Int
                get() = maxOf(manifest.missingImagesCount, manifest.missingImages.size)

            val missingImages: List<String>
                get() = manifest.missingImages

            fun hasIntactStaging(): Boolean {
                if (stagedImageFilesByPath.isEmpty()) return stagingDir.exists()
                return stagingDir.exists() && stagedImageFilesByPath.values.all { it.exists() && it.isFile }
            }

            fun cleanupStaging() {
                ProductImageStorage.unregisterActiveStagingDir(stagingDir)
                runCatching { stagingDir.deleteRecursively() }
            }
        }

        data class LegacyJsonBackup(
            override val payload: DataBackupManager.BackupPayload,
            val referencedImagesCount: Int,
            val missingLocalImagesCount: Int,
            override val archiveSizeBytes: Long
        ) : InspectedBackup()
    }

    /**
     * بررسی فضای آزاد دیسک در مسیر داده‌های برنامه
     */
    fun getAvailableStorageBytes(targetDir: File): Long {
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
        var uniqueCount = 0
        var missingCount = 0
        var totalImgBytes = 0L
        val seenCanonicalPaths = HashSet<String>()

        for (ref in refs) {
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

        val approxJsonBytes = (approxRecordsCount.toLong() * 750L + 16 * 1024L).coerceAtLeast(16 * 1024L)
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
     * ساخت فایل پشتیبان جامع ZIP به‌صورت Streaming از روی یک Snapshot سازگار.
     * - تصاویر مشترک یا هم‌محتوا (حتی با نام‌های قدیمی متفاوت) بر اساس SHA-256 فقط یک‌بار ذخیره می‌شوند.
     * - تصاویر بندانگشتی (Thumbnail) در بکاپ ذخیره نمی‌شوند.
     * - JSON با DEFLATED و تصاویر WebP با STORED (به همراه CRC32 و اندازه دقیق) نوشته می‌شوند.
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
        onProgress: (BackupProgress) -> Unit = {}
    ): ExportResult = withContext(Dispatchers.IO) {
        val opId = alreadyPinnedOperationId ?: "zip_export_${UUID.randomUUID()}"
        val referencedRefs = ProductImageStorage.collectAllReferencedImageRefs(inventory, invoices, customerCredits)
        if (alreadyPinnedOperationId == null) {
            ProductImageStorage.pinImagesForBackup(opId, referencedRefs)
        }

        val backupDir = outputFile?.parentFile ?: File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
        if (!backupDir.exists()) backupDir.mkdirs()

        val finalFile = outputFile ?: run {
            val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
            val compactDate = "${jalali.year}${jalali.month.toString().padStart(2, '0')}${jalali.day.toString().padStart(2, '0')}"
            File(backupDir, "پشتیبان_زرنگر_${compactDate}_${System.currentTimeMillis() % 100000}.zip")
        }
        val tempZipFile = File(backupDir, "${finalFile.name}.${System.nanoTime()}.tmp")

        try {
            currentCoroutineContext().ensureActive()
            onProgress(BackupProgress("بررسی فضای ذخیره‌سازی و تصاویر کالاها...", 5, 0, referencedRefs.size))

            // ۱. جمع‌آوری تصاویر یکتا با بررسی کامل سلامت فایل، سقف حجم و محاسبه Streaming CRC32/SHA-256
            val refToCanonicalEntryPath = HashMap<String, String>()
            val uniqueImagesBySha = LinkedHashMap<String, Pair<File, ManifestImageEntry>>()
            val missingRefs = ArrayList<String>()
            var totalImagesBytes = 0L

            val refList = referencedRefs.toList()
            for ((idx, ref) in refList.withIndex()) {
                currentCoroutineContext().ensureActive()
                val file = ProductImageStorage.resolveOriginalFile(context, ref)
                if (file == null || !file.exists() || !file.isFile || file.length() <= 0L) {
                    missingRefs.add(ref)
                    continue
                }
                if (file.length() > MAX_SINGLE_IMAGE_BYTES) {
                    throw IllegalStateException(
                        "حجم تصویر «${file.name}» (${formatBytesPersian(file.length())}) از سقف مجاز بازیابی (${formatBytesPersian(MAX_SINGLE_IMAGE_BYTES)}) بیشتر است."
                    )
                }
                val validation = ProductImageStorage.validateImageFile(file)
                if (!validation.isValid) {
                    missingRefs.add(ref)
                    continue
                }
                val (size, crc32, sha256) = ProductImageStorage.computeCrc32AndSha256(file)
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
                    val pct = 5 + ((idx + 1) * 30 / refList.size)
                    onProgress(BackupProgress("محاسبه صحت تصاویر (${idx + 1}/${refList.size})...", pct, idx + 1, refList.size))
                }
            }

            // جلوگیری از حذف خاموش ارجاع تصاویر گم‌شده بدون اطلاع و تأیید صریح کاربر
            if (missingRefs.isNotEmpty() && !allowIncompleteBackup) {
                throw MissingBackupImagesException(
                    missingCount = missingRefs.size,
                    missingRefs = missingRefs.toList()
                )
            }
            val missingLocalCount = missingRefs.size

            // ۲. بازنویسی تمام ارجاعات تصویر به مسیر نسبی پایدار (مستقل از دستگاه)
            val (rewrittenInventory, rewrittenInvoices, rewrittenCredits) =
                ProductImageStorage.rewriteAllEntityImageRefs(
                    inventory = inventory,
                    invoices = invoices,
                    customerCredits = customerCredits
                ) { rawUri ->
                    val normalized = ProductImageStorage.normalizeToCanonicalRef(rawUri)
                    if (normalized == null) {
                        ""
                    } else {
                        // اگر فایلش موجود بود به مسیر نسبی SHA-256 نگاشت شود؛ در غیر این صورت برای جلوگیری از ارجاع شکسته خالی شود
                        refToCanonicalEntryPath[normalized] ?: ""
                    }
                }

            currentCoroutineContext().ensureActive()
            onProgress(BackupProgress("تولید پرونده داده‌های مالی و انبار...", 40))

            // ۳. تولید backup.json و محاسبه SHA-256 آن
            val backupJsonString = DataBackupManager.createBackupJson(
                customers = customers,
                invoices = rewrittenInvoices,
                inventory = rewrittenInventory,
                customerCredits = rewrittenCredits,
                meltBatches = meltBatches,
                cheques = cheques,
                priceAlerts = priceAlerts,
                storeSettings = storeSettings
            )
            val backupJsonBytes = backupJsonString.toByteArray(StandardCharsets.UTF_8)
            val backupJsonSha256 = ProductImageStorage.computeSha256(backupJsonBytes)

            val requiredBytes = totalImagesBytes + backupJsonBytes.size.toLong() + STORAGE_SAFETY_MARGIN_BYTES
            val availableBytes = getAvailableStorageBytes(backupDir)
            if (availableBytes < requiredBytes) {
                throw IllegalStateException(
                    "فضای ذخیره‌سازی دستگاه برای تهیه فایل پشتیبان کافی نیست. فضای مورد نیاز حدود ${formatBytesPersian(requiredBytes)} و فضای آزاد ${formatBytesPersian(availableBytes)} است."
                )
            }

            val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
            val shamsiDateStr = PersianFormatters.formatShamsiDate(jalali, "/")
            val nowTs = System.currentTimeMillis()
            val manifestImages = uniqueImagesBySha.values.map { it.second }
            val manifest = BackupManifest(
                format = FORMAT_IDENTIFIER,
                formatVersion = CURRENT_FORMAT_VERSION,
                backupJsonVersion = 4,
                createdAtShamsi = shamsiDateStr,
                timestamp = nowTs,
                backupJsonSize = backupJsonBytes.size.toLong(),
                backupJsonSha256 = backupJsonSha256,
                images = manifestImages,
                missingImagesCount = missingLocalCount,
                missingImages = missingRefs.toList()
            )
            val manifestJsonBytes = serializeManifest(manifest).toByteArray(StandardCharsets.UTF_8)

            // بررسی پیشگیرانه سقف‌های بازیابی تا بکاپ ساخته‌شده هرگز در زمان Restore رد نشود
            val plannedZipEntries = 2 + uniqueImagesBySha.size
            if (plannedZipEntries > MAX_ZIP_ENTRIES) {
                throw IllegalStateException(
                    "تعداد فایل‌های پشتیبان (${PersianFormatters.toPersianDigits(plannedZipEntries.toString())}) از سقف مجاز بازیابی (${PersianFormatters.toPersianDigits(MAX_ZIP_ENTRIES.toString())}) فراتر رفته است."
                )
            }
            if (backupJsonBytes.size.toLong() > MAX_JSON_ENTRY_BYTES) {
                throw IllegalStateException(
                    "حجم فایل داده‌های مالی (backup.json) از سقف مجاز بازیابی (${formatBytesPersian(MAX_JSON_ENTRY_BYTES)}) بیشتر است."
                )
            }
            if (manifestJsonBytes.size.toLong() > MAX_JSON_ENTRY_BYTES) {
                throw IllegalStateException(
                    "حجم فایل manifest.json از سقف مجاز بازیابی (${formatBytesPersian(MAX_JSON_ENTRY_BYTES)}) بیشتر است."
                )
            }
            val totalUncompressedBackupBytes =
                backupJsonBytes.size.toLong() + manifestJsonBytes.size.toLong() + totalImagesBytes
            if (totalUncompressedBackupBytes > MAX_TOTAL_EXTRACTED_BYTES) {
                throw IllegalStateException(
                    "حجم کل داده‌ها و تصاویر پشتیبان (${formatBytesPersian(totalUncompressedBackupBytes)}) از سقف مجاز بازیابی (${formatBytesPersian(MAX_TOTAL_EXTRACTED_BYTES)}) بیشتر است."
                )
            }

            // ۴. نوشتن جریانی فایل ZIP (JSON با DEFLATED و تصاویر با STORED + CRC32 دقیق) با همگام‌سازی دیسک
            onProgress(BackupProgress("در حال بسته‌بندی فایل پشتیبان ZIP...", 45, 0, uniqueImagesBySha.size))
            val streamBuf = ByteArray(STREAM_BUFFER_SIZE)
            FileOutputStream(tempZipFile).use { rawFos ->
                BufferedOutputStream(rawFos, STREAM_BUFFER_SIZE * 2).use { bos ->
                    ZipOutputStream(bos).use { zos ->
                        // manifest.json (DEFLATED)
                        currentCoroutineContext().ensureActive()
                        val manifestEntry = ZipEntry(ENTRY_MANIFEST_JSON).apply {
                            method = ZipEntry.DEFLATED
                        }
                        zos.putNextEntry(manifestEntry)
                        zos.write(manifestJsonBytes)
                        zos.closeEntry()

                        // backup.json (DEFLATED)
                        currentCoroutineContext().ensureActive()
                        val backupEntry = ZipEntry(ENTRY_BACKUP_JSON).apply {
                            method = ZipEntry.DEFLATED
                        }
                        zos.putNextEntry(backupEntry)
                        zos.write(backupJsonBytes)
                        zos.closeEntry()

                        // product_images/img_<sha256>.webp (STORED با CRC32 و اندازه دقیق)
                        val totalUnique = uniqueImagesBySha.size
                        var writtenImages = 0
                        for ((_, pair) in uniqueImagesBySha) {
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
                            FileInputStream(sourceFile).use { fis ->
                                while (true) {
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
                                val pct = 45 + (writtenImages * 50 / totalUnique)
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
            // جابه‌جایی اتمی واقعی بدون حذف زودهنگام فایل مقصد قبلی و بدون copyTo(overwrite = true)
            ProductImageStorage.atomicMoveToDestination(
                tempFile = tempZipFile,
                destFile = finalFile,
                expectedSha256 = null,
                preserveExistingIfValid = false
            )

            onProgress(BackupProgress("فایل پشتیبان جامع آماده شد.", 100, uniqueImagesBySha.size, uniqueImagesBySha.size))
            ExportResult(
                zipFile = finalFile,
                manifest = manifest,
                missingLocalImagesCount = missingLocalCount,
                totalZipBytes = finalFile.length()
            )
        } catch (e: CancellationException) {
            tempZipFile.delete()
            throw e
        } catch (e: Exception) {
            tempZipFile.delete()
            throw e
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

            val result = inspectBackupFile(context, tempInput, onProgress)
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempInput.delete()
        }
    }

    /**
     * بررسی، استخراج در پوشه موقت Staging و اعتبارسنجی کامل فایل پشتیبان (ZIP یا JSON قدیمی).
     * در صورت هرگونه خطا یا خرابی، پوشه Staging پاک می‌شود و هیچ تغییری در داده‌های زنده ایجاد نمی‌شود.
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

        val stagingDir = File(ProductImageStorage.getStagingRootDir(context), "restore_${UUID.randomUUID()}")
        try {
            currentCoroutineContext().ensureActive()
            val available = getAvailableStorageBytes(ProductImageStorage.getStagingRootDir(context))
            val estimatedNeeded = sourceFile.length() + STORAGE_SAFETY_MARGIN_BYTES
            if (available < estimatedNeeded) {
                throw IllegalStateException(
                    "فضای ذخیره‌سازی دستگاه برای استخراج و بازیابی بکاپ کافی نیست. فضای آزاد: ${formatBytesPersian(available)}"
                )
            }

            ProductImageStorage.registerActiveStagingDir(stagingDir)
            if (!stagingDir.mkdirs()) {
                ProductImageStorage.unregisterActiveStagingDir(stagingDir)
                throw IllegalStateException("امکان ایجاد پوشه موقت برای اعتبارسنجی پشتیبان وجود ندارد.")
            }

            onProgress(BackupProgress("استخراج و بررسی امنیتی ساختار ZIP...", 15))

            val extractedImagesByPath = LinkedHashMap<String, Triple<File, Long, String>>() // path -> (file, size, sha256)
            var manifestBytes: ByteArray? = null
            var backupJsonBytes: ByteArray? = null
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
                            val bytes = readEntryBoundedBytes(zis, MAX_JSON_ENTRY_BYTES, "manifest.json")
                            totalExtractedBytes += bytes.size
                            checkTotalExtractedLimit(totalExtractedBytes)
                            manifestBytes = bytes
                        }

                        rawName == ENTRY_BACKUP_JSON -> {
                            val bytes = readEntryBoundedBytes(zis, MAX_JSON_ENTRY_BYTES, "backup.json")
                            totalExtractedBytes += bytes.size
                            checkTotalExtractedLimit(totalExtractedBytes)
                            backupJsonBytes = bytes
                            backupJsonSha256 = ProductImageStorage.computeSha256(bytes)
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

                            val (imgSize, imgSha) = streamEntryToFileBounded(
                                zis = zis,
                                outFile = outFile,
                                maxBytes = MAX_SINGLE_IMAGE_BYTES,
                                entryLabel = rawName
                            )
                            totalExtractedBytes += imgSize
                            checkTotalExtractedLimit(totalExtractedBytes)
                            extractedImagesByPath[rawName] = Triple(outFile, imgSize, imgSha)

                            if (entryCount % 25 == 0) {
                                val pct = (15 + (entryCount * 40 / maxOf(entryCount + 10, 50))).coerceAtMost(60)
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
            onProgress(BackupProgress("اعتبارسنجی Manifest و هش SHA-256...", 65))

            val rawManifestBytes = manifestBytes
                ?: throw IllegalArgumentException("فایل manifest.json در آرشیو پشتیبان وجود ندارد.")
            val rawBackupBytes = backupJsonBytes
                ?: throw IllegalArgumentException("فایل backup.json در آرشیو پشتیبان وجود ندارد.")

            val manifest = parseAndValidateManifest(String(rawManifestBytes, StandardCharsets.UTF_8))

            // بررسی اندازه و SHA-256 فایل backup.json
            if (rawBackupBytes.size.toLong() != manifest.backupJsonSize) {
                throw IllegalArgumentException("اندازه فایل backup.json با مقدار ثبت‌شده در manifest.json مطابقت ندارد.")
            }
            if (!backupJsonSha256.equals(manifest.backupJsonSha256, ignoreCase = true)) {
                throw IllegalArgumentException("کد صحت (SHA-256) فایل backup.json نامعتبر است؛ فایل پشتیبان دستکاری یا خراب شده است.")
            }

            // پارس و اعتبارسنجی کامل حسابداری/مالی backup.json
            onProgress(BackupProgress("اعتبارسنجی اطلاعات مالی، اقساط و چک‌ها...", 75))
            val payload = DataBackupManager.parseBackupJson(String(rawBackupBytes, StandardCharsets.UTF_8)).getOrThrow()
            DataBackupManager.validateBackupPayload(payload)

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
            val requiredImageRefs = ProductImageStorage.collectAllReferencedImageRefs(
                inventory = payload.inventory,
                invoices = payload.invoices,
                customerCredits = payload.customerCredits
            )
            for (reqRef in requiredImageRefs) {
                if (!stagedImageMap.containsKey(reqRef)) {
                    throw IllegalArgumentException("تصویر مورد نیاز «$reqRef» که به یکی از کالاها یا اسناد متصل است، در فایل پشتیبان یافت نشد.")
                }
            }

            // همچنین مطمئن شویم هیچ ارجاع غیرمجاز (خارج از product_images) در کالاها یا فاکتورها وجود ندارد
            validateAllPayloadImageRefsSafe(payload)

            onProgress(BackupProgress("فایل پشتیبان ZIP کاملاً معتبر است.", 100, stagedImageMap.size, stagedImageMap.size))
            Result.success(
                InspectedBackup.ZipBackup(
                    payload = payload,
                    manifest = manifest,
                    stagingDir = stagingDir,
                    stagedImageFilesByPath = stagedImageMap,
                    archiveSizeBytes = sourceFile.length()
                )
            )
        } catch (e: CancellationException) {
            ProductImageStorage.unregisterActiveStagingDir(stagingDir)
            stagingDir.deleteRecursively()
            throw e
        } catch (e: Exception) {
            ProductImageStorage.unregisterActiveStagingDir(stagingDir)
            stagingDir.deleteRecursively()
            Result.failure(e)
        }
    }

    private suspend fun inspectLegacyJsonFile(
        context: Context,
        sourceFile: File,
        onProgress: (BackupProgress) -> Unit
    ): Result<InspectedBackup> {
        return try {
            currentCoroutineContext().ensureActive()
            if (sourceFile.length() > MAX_JSON_ENTRY_BYTES) {
                return Result.failure(IllegalArgumentException("حجم فایل JSON از حد مجاز بیشتر است."))
            }
            onProgress(BackupProgress("خواندن و اعتبارسنجی فایل پشتیبان JSON قدیمی...", 40))
            val jsonText = sourceFile.readText(StandardCharsets.UTF_8)
            val payload = DataBackupManager.parseBackupJson(jsonText).getOrThrow()
            DataBackupManager.validateBackupPayload(payload)

            val refs = ProductImageStorage.collectAllReferencedImageRefs(
                inventory = payload.inventory,
                invoices = payload.invoices,
                customerCredits = payload.customerCredits
            )
            var missingLocal = 0
            for (ref in refs) {
                if (ProductImageStorage.resolveOriginalFile(context, ref) == null) {
                    missingLocal++
                }
            }

            onProgress(BackupProgress("فایل پشتیبان JSON قدیمی معتبر است.", 100))
            Result.success(
                InspectedBackup.LegacyJsonBackup(
                    payload = payload,
                    referencedImagesCount = refs.size,
                    missingLocalImagesCount = missingLocal,
                    archiveSizeBytes = sourceFile.length()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun validateAllPayloadImageRefsSafe(payload: DataBackupManager.BackupPayload) {
        for (item in payload.inventory) {
            if (item.imageUri.isNotBlank() && ProductImageStorage.normalizeToCanonicalRef(item.imageUri) == null) {
                throw SecurityException("مسیر تصویر نامعتبر در کالای «${item.title}» شناسایی شد.")
            }
        }
        fun checkGoldItemsJson(rawJson: String, ownerLabel: String) {
            if (rawJson.isBlank() || rawJson.trim() == "[]") return
            val arr = try {
                JSONArray(rawJson)
            } catch (_: Exception) {
                return
            }
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val uri = obj.optString("imageUri", "").trim()
                if (uri.isNotEmpty() && ProductImageStorage.normalizeToCanonicalRef(uri) == null) {
                    throw SecurityException("مسیر تصویر نامعتبر در اقلام $ownerLabel شناسایی شد.")
                }
            }
        }
        for (inv in payload.invoices) {
            checkGoldItemsJson(inv.itemsJson, "فاکتور ${inv.invoiceNumber}")
            checkGoldItemsJson(inv.returnedItemsJson, "مرجوعی فاکتور ${inv.invoiceNumber}")
        }
        for (cr in payload.customerCredits) {
            checkGoldItemsJson(cr.returnedItemsJson, "اعتبار مشتری ${cr.customerName}")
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
        // جلوگیری از زیرپوشه‌های عمیق غیرمجاز
        if (rawName.startsWith(ENTRY_IMAGES_DIR)) {
            val rest = rawName.removePrefix(ENTRY_IMAGES_DIR)
            if (rest.contains('/')) {
                throw SecurityException("زیرپوشه غیرمجاز داخل پوشه تصاویر ZIP: $rawName")
            }
        } else if (rawName != ENTRY_BACKUP_JSON && rawName != ENTRY_MANIFEST_JSON) {
            throw SecurityException("فایل غیرمجاز داخل آرشیو ZIP: $rawName")
        }
    }

    private fun checkTotalExtractedLimit(totalBytes: Long) {
        if (totalBytes > MAX_TOTAL_EXTRACTED_BYTES) {
            throw SecurityException("حجم کل داده‌های استخراج‌شده از سقف مجاز فراتر رفت (احتمال Zip Bomb).")
        }
    }

    private fun readEntryBoundedBytes(zis: InputStream, maxBytes: Long, label: String): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(STREAM_BUFFER_SIZE)
        var total = 0L
        while (true) {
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

    private fun streamEntryToFileBounded(
        zis: InputStream,
        outFile: File,
        maxBytes: Long,
        entryLabel: String
    ): Pair<Long, String> {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(STREAM_BUFFER_SIZE)
        var total = 0L
        FileOutputStream(outFile).use { fos ->
            while (true) {
                val n = zis.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    throw SecurityException("حجم فایل $entryLabel از سقف مجاز بیشتر است.")
                }
                fos.write(buf, 0, n)
                md.update(buf, 0, n)
            }
            fos.flush()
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
        return root.toString(2)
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
