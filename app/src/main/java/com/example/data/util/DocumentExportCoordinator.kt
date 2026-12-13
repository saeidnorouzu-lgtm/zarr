package com.example.data.util

import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GoldPrimary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

/**
 * هماهنگ‌کننده ایمن تولید و تحویل اسناد (PDF / Excel / CSV / چاپ / لیبل) خارج از Main Thread (PERF-04 / PERF-18):
 * - حفظ مالکیت انحصاری Single-Flight (`activeJob`) تا پایان کامل عملیات پس‌زمینه و پاک‌سازی I/O روی `Dispatchers.IO`.
 * - تفکیک کامل تولید، بررسی وجود/اندازه و حذف فایل (روی `computeDispatcher`/`ioDispatcher`) از تحویل نهایی (`Main`).
 * - پشتیبانی از لغو در هر مرحله (پیش از شروع بدنه Coroutine، حین رسم، حین نوشتن و پس از تولید فایل).
 * - بررسی اعتبار Snapshot پیش از شروع و پیش از ارائه نتیجه (جلوگیری از خروجی با داده قدیمی پس از تغییر فیلتر/قیمت).
 */
@Stable
class DocumentExportController(
    private val scope: CoroutineScope,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) {
    var isExporting by mutableStateOf(false)
        private set

    var isCancelling by mutableStateOf(false)
        private set

    var activeLabel by mutableStateOf<String?>(null)
        private set

    var activeKey by mutableStateOf<String?>(null)
        private set

    private val lock = Any()
    private var activeJob: Job? = null
    private var activeCancelFlag: AtomicBoolean? = null
    private var activeCancelCallback: (() -> Unit)? = null

    /**
     * آیا یک عملیات با کلید مشخص یا به‌طور کلی (از جمله در مرحله لغو و پاک‌سازی I/O) فعال است؟
     */
    fun isRunning(key: String? = null): Boolean = synchronized(lock) {
        val job = activeJob ?: return false
        if (!job.isActive && !isCancelling) return false
        key == null || activeKey == key
    }

    /**
     * لغو ایمن عملیات در حال اجرا بدون رهاسازی زودهنگام مالکیت Single-Flight:
     * وضعیت [isExporting] و مالکیت صف تا پایان کامل پاک‌سازی I/O و اتمام [activeJob] حفظ می‌شوند
     * و [isCancelling] تا اتمام لغو برابر `true` می‌ماند.
     */
    fun cancelActive(notifyCancel: Boolean = true) {
        val jobToCancel: Job?
        synchronized(lock) {
            jobToCancel = activeJob
            if (jobToCancel == null) {
                isExporting = false
                isCancelling = false
                activeKey = null
                activeLabel = null
                activeCancelFlag = null
                activeCancelCallback = null
                return
            }
            activeCancelFlag?.set(true)
            if (!notifyCancel) {
                activeCancelCallback = null
            }
            isCancelling = true
        }
        jobToCancel?.cancel()
    }

    private suspend fun safeDeleteUndeliveredOnIo(file: File?) {
        if (file == null) return
        withContext(NonCancellable + ioDispatcher) {
            runCatching {
                if (file.exists()) {
                    file.delete()
                }
            }
        }
    }

    /**
     * اجرای یک عملیات تولید فایل خارج از Main Thread و تحویل نتیجه روی Main Thread.
     */
    fun launchFileExport(
        key: String,
        label: String = "در حال آماده‌سازی سند...",
        snapshotValidator: (() -> Boolean)? = null,
        useIoDispatcher: Boolean = false,
        producer: suspend (isCancelled: () -> Boolean) -> File?,
        onReady: (File) -> Unit,
        onError: ((Throwable?) -> Unit)? = null,
        onStaleSnapshot: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null
    ): Boolean {
        if (snapshotValidator != null && !snapshotValidator()) {
            onStaleSnapshot?.invoke()
            return false
        }

        val cancelFlag = AtomicBoolean(false)
        val cleanupDone = AtomicBoolean(false)
        val cancelNotified = AtomicBoolean(false)

        lateinit var job: Job
        val targetDispatcher = if (useIoDispatcher) ioDispatcher else computeDispatcher
        synchronized(lock) {
            if (activeJob != null) {
                return false
            }
            activeCancelFlag = cancelFlag
            activeCancelCallback = onCancel
            activeKey = key
            activeLabel = label
            isCancelling = false
            isExporting = true
            job = scope.launch(mainDispatcher, start = CoroutineStart.LAZY) {
                var producedFile: File? = null
                var deliveredToCaller = false
                var cancelledExecution = false
                try {
                    if (cancelFlag.get() || !coroutineContext.isActive) {
                        cancelledExecution = true
                        return@launch
                    }

                    val pair = withContext(targetDispatcher) {
                        coroutineContext.ensureActive()
                        val generated = producer { cancelFlag.get() || !coroutineContext.isActive }
                        producedFile = generated
                        if (cancelFlag.get() || !coroutineContext.isActive) {
                            generated to false
                        } else {
                            val validFile = withContext(ioDispatcher) {
                                generated != null && generated.exists() && generated.isFile && generated.length() > 0L
                            }
                            generated to validFile
                        }
                    }

                    val file = pair.first
                    val isValidFile = pair.second
                    producedFile = file

                    if (cancelFlag.get() || !coroutineContext.isActive) {
                        cancelledExecution = true
                        return@launch
                    }

                    if (snapshotValidator != null && !snapshotValidator()) {
                        safeDeleteUndeliveredOnIo(file)
                        producedFile = null
                        onStaleSnapshot?.invoke()
                        return@launch
                    }

                    if (file != null && isValidFile) {
                        deliveredToCaller = true
                        onReady(file)
                    } else {
                        safeDeleteUndeliveredOnIo(file)
                        producedFile = null
                        onError?.invoke(null)
                    }
                } catch (_: CancellationException) {
                    cancelledExecution = true
                } catch (t: Throwable) {
                    safeDeleteUndeliveredOnIo(producedFile)
                    producedFile = null
                    if (cancelFlag.get()) {
                        cancelledExecution = true
                    } else {
                        onError?.invoke(t)
                    }
                } finally {
                    withContext(NonCancellable) {
                        if (!deliveredToCaller) {
                            safeDeleteUndeliveredOnIo(producedFile)
                        }
                        val cancelCb: (() -> Unit)? = synchronized(lock) {
                            val shouldNotify = (cancelledExecution || cancelFlag.get()) && cancelNotified.compareAndSet(false, true)
                            val cb = if (shouldNotify) activeCancelCallback else null
                            if (activeCancelFlag === cancelFlag) {
                                activeJob = null
                                activeCancelFlag = null
                                activeCancelCallback = null
                                activeKey = null
                                activeLabel = null
                                isCancelling = false
                                isExporting = false
                            }
                            cleanupDone.set(true)
                            cb
                        }
                        if (cancelCb != null) {
                            withContext(mainDispatcher) {
                                cancelCb.invoke()
                            }
                        }
                    }
                }
            }
            activeJob = job
        }

        // تضمین آزادسازی مالکیت و تحویل onCancel حتی اگر Job پیش از ورود به بدنه Coroutine لغو شود
        job.invokeOnCompletion { _ ->
            if (!cleanupDone.get()) {
                val preStartCb: (() -> Unit)? = synchronized(lock) {
                    val cb = if (cancelFlag.get() && cancelNotified.compareAndSet(false, true)) {
                        activeCancelCallback
                    } else null
                    if (activeCancelFlag === cancelFlag) {
                        activeJob = null
                        activeCancelFlag = null
                        activeCancelCallback = null
                        activeKey = null
                        activeLabel = null
                        isCancelling = false
                        isExporting = false
                    }
                    cleanupDone.set(true)
                    cb
                }
                if (preStartCb != null) {
                    scope.launch(NonCancellable + mainDispatcher) {
                        preStartCb.invoke()
                    }
                }
            }
        }

        job.start()
        return true
    }

    /**
     * اجرای یک عملیات عمومی تولید/آماده‌سازی سند خارج از Main Thread (مثلاً تولید تصویر ۴×۶ و ذخیره Uri).
     */
    fun <T> launchExportTask(
        key: String,
        label: String = "در حال آماده‌سازی خروجی...",
        snapshotValidator: (() -> Boolean)? = null,
        useIoDispatcher: Boolean = false,
        producer: suspend (isCancelled: () -> Boolean) -> T?,
        onReady: (T) -> Unit,
        onError: ((Throwable?) -> Unit)? = null,
        onStaleSnapshot: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null
    ): Boolean {
        if (snapshotValidator != null && !snapshotValidator()) {
            onStaleSnapshot?.invoke()
            return false
        }

        val cancelFlag = AtomicBoolean(false)
        val cleanupDone = AtomicBoolean(false)
        val cancelNotified = AtomicBoolean(false)

        lateinit var job: Job
        val targetDispatcher = if (useIoDispatcher) ioDispatcher else computeDispatcher
        synchronized(lock) {
            if (activeJob != null) {
                return false
            }
            activeCancelFlag = cancelFlag
            activeCancelCallback = onCancel
            activeKey = key
            activeLabel = label
            isCancelling = false
            isExporting = true
            job = scope.launch(mainDispatcher, start = CoroutineStart.LAZY) {
                var cancelledExecution = false
                try {
                    if (cancelFlag.get() || !coroutineContext.isActive) {
                        cancelledExecution = true
                        return@launch
                    }
                    val result = withContext(targetDispatcher) {
                        coroutineContext.ensureActive()
                        producer { cancelFlag.get() || !coroutineContext.isActive }
                    }
                    if (cancelFlag.get() || !coroutineContext.isActive) {
                        cancelledExecution = true
                        return@launch
                    }
                    if (snapshotValidator != null && !snapshotValidator()) {
                        onStaleSnapshot?.invoke()
                        return@launch
                    }
                    if (result != null) {
                        onReady(result)
                    } else {
                        onError?.invoke(null)
                    }
                } catch (_: CancellationException) {
                    cancelledExecution = true
                } catch (t: Throwable) {
                    if (cancelFlag.get()) {
                        cancelledExecution = true
                    } else {
                        onError?.invoke(t)
                    }
                } finally {
                    withContext(NonCancellable) {
                        val cancelCb: (() -> Unit)? = synchronized(lock) {
                            val shouldNotify = (cancelledExecution || cancelFlag.get()) && cancelNotified.compareAndSet(false, true)
                            val cb = if (shouldNotify) activeCancelCallback else null
                            if (activeCancelFlag === cancelFlag) {
                                activeJob = null
                                activeCancelFlag = null
                                activeCancelCallback = null
                                activeKey = null
                                activeLabel = null
                                isCancelling = false
                                isExporting = false
                            }
                            cleanupDone.set(true)
                            cb
                        }
                        if (cancelCb != null) {
                            withContext(mainDispatcher) {
                                cancelCb.invoke()
                            }
                        }
                    }
                }
            }
            activeJob = job
        }

        job.invokeOnCompletion { _ ->
            if (!cleanupDone.get()) {
                val preStartCb: (() -> Unit)? = synchronized(lock) {
                    val cb = if (cancelFlag.get() && cancelNotified.compareAndSet(false, true)) {
                        activeCancelCallback
                    } else null
                    if (activeCancelFlag === cancelFlag) {
                        activeJob = null
                        activeCancelFlag = null
                        activeCancelCallback = null
                        activeKey = null
                        activeLabel = null
                        isCancelling = false
                        isExporting = false
                    }
                    cleanupDone.set(true)
                    cb
                }
                if (preStartCb != null) {
                    scope.launch(NonCancellable + mainDispatcher) {
                        preStartCb.invoke()
                    }
                }
            }
        }

        job.start()
        return true
    }
}

/**
 * ابزار سراسری نوشتن کاملاً اتمی فایل‌های خروجی (PDF / Excel / CSV / PNG):
 * - هرگز فایل مقصد قبلی را پیش از تکمیل و همگام‌سازی کامل فایل `.tmp` حذف نمی‌کند.
 * - هرگز از کپی مستقیم روی فایل مقصد (copy fallback) استفاده نمی‌کند.
 * - مسیرهای `.tmp` فعال را در [activeTempPaths] ثبت می‌کند تا پاک‌سازی فایل‌های یتیم به خروجی‌های هم‌زمان آسیب نزند.
 */
object AtomicExportFileWriter {

    private val activeGlobalKeys = ConcurrentHashMap.newKeySet<String>()
    private val activeTempPaths = ConcurrentHashMap.newKeySet<String>()
    private val exportFilenameSeq = AtomicLong(0L)
    private val tempFileSeq = AtomicLong(0L)

    @VisibleForTesting
    @Volatile
    internal var moveOverrideForTest: ((tempFile: File, finalFile: File) -> Boolean)? = null

    @VisibleForTesting
    @Volatile
    internal var syncOverrideForTest: ((tempFile: File) -> Unit)? = null

    fun uniqueExportToken(): String =
        "${System.currentTimeMillis()}_${exportFilenameSeq.incrementAndGet()}"

    fun tryAcquireGlobalKey(key: String): Boolean = activeGlobalKeys.add(key)

    fun releaseGlobalKey(key: String) {
        activeGlobalKeys.remove(key)
    }

    @PublishedApi
    internal fun registerActiveTempFile(tempFile: File): String {
        val canonical = runCatching { tempFile.canonicalPath }.getOrElse { tempFile.absolutePath }
        activeTempPaths.add(canonical)
        return canonical
    }

    @PublishedApi
    internal fun unregisterActiveTempFile(canonicalPath: String) {
        activeTempPaths.remove(canonicalPath)
    }

    @PublishedApi
    internal fun nextTempFile(parent: File, finalFileName: String): File =
        File(parent, "${finalFileName}.${System.nanoTime()}_${tempFileSeq.incrementAndGet()}.tmp")

    @PublishedApi
    internal fun syncAndAtomicMove(tempFile: File, finalFile: File): Boolean {
        val tempParent = runCatching { tempFile.parentFile?.canonicalFile }.getOrNull()
        val finalParent = runCatching { finalFile.parentFile?.canonicalFile }.getOrNull()
        if (tempParent == null || finalParent == null || tempParent != finalParent) {
            return false
        }
        // تضمین ثبت داده‌های tempFile روی دیسک پیش از انتقال اتمی؛ شکست sync باید انتقال را متوقف کند
        val syncOk = runCatching {
            val syncHook = syncOverrideForTest
            if (syncHook != null) {
                syncHook.invoke(tempFile)
            } else {
                FileOutputStream(tempFile, true).use { fos ->
                    fos.fd.sync()
                }
            }
        }.isSuccess
        if (!syncOk) {
            return false
        }
        val overrideHook = moveOverrideForTest
        if (overrideHook != null) {
            return runCatching { overrideHook.invoke(tempFile, finalFile) }.getOrDefault(false)
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                Files.move(
                    tempFile.toPath(),
                    finalFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
                true
            } catch (_: Exception) {
                false
            }
        } else {
            tempFile.renameTo(finalFile)
        }
    }

    /**
     * نوشتن فایل در یک مسیر موقت `.tmp` هم‌فایل‌سیستم و انتقال اتمی به [finalFile] فقط پس از تکمیل و Sync کامل.
     * در صورت لغو یا بروز هرگونه استثنا یا شکست انتقال اتمی، فقط فایل `.tmp` حذف می‌شود و هرگز به [finalFile] قبلی آسیب نمی‌رسد.
     */
    inline fun writeAtomically(
        finalFile: File,
        isCancelled: () -> Boolean = { false },
        writerBlock: (tempFile: File) -> Unit
    ): File? {
        val parent = finalFile.parentFile ?: throw IOException("مسیر پوشه خروجی معتبر نیست.")
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val tempFile = nextTempFile(parent, finalFile.name)
        val activeToken = registerActiveTempFile(tempFile)
        var succeeded = false
        try {
            if (isCancelled()) return null
            writerBlock(tempFile)
            if (isCancelled()) return null
            if (!tempFile.exists() || !tempFile.isFile || tempFile.length() <= 0L) {
                return null
            }
            if (isCancelled()) return null
            if (!syncAndAtomicMove(tempFile, finalFile)) {
                return null
            }
            succeeded = finalFile.exists() && finalFile.isFile && finalFile.length() > 0L
            return if (succeeded) finalFile else null
        } finally {
            unregisterActiveTempFile(activeToken)
            if (!succeeded) {
                runCatching { if (tempFile.exists()) tempFile.delete() }
            }
        }
    }

    /**
     * سربار کمکی با مسیر پوشه و نام فایل؛ اگر [writerBlock] مقدار false برگرداند، فایل موقت حذف و null بازگردانده می‌شود.
     */
    inline fun writeAtomically(
        targetDir: File,
        fileName: String,
        isCancelled: () -> Boolean = { false },
        writerBlock: (tempFile: File) -> Boolean
    ): File? {
        var blockOk = false
        val result = writeAtomically(
            finalFile = File(targetDir, fileName),
            isCancelled = { isCancelled() }
        ) { tempFile ->
            blockOk = writerBlock(tempFile)
            if (!blockOk && tempFile.exists()) {
                tempFile.delete()
            }
        }
        return if (blockOk) result else null
    }

    /**
     * پاک‌سازی ایمن فایل‌های `.tmp` یتیم در پوشه‌های خروجی (با حفظ کامل فایل‌های `.tmp` فعال در حال تولید و فایل‌های نهایی).
     */
    fun cleanupOrphanTempFiles(context: Context, maxAgeMs: Long = 60_000L): Int {
        val dirs = listOf(
            File(context.cacheDir, "pdf_reports"),
            File(context.cacheDir, "excel_reports"),
            File(context.cacheDir, "reports"),
            File(context.cacheDir, "pdf"),
            File(context.cacheDir, "images")
        )
        val now = System.currentTimeMillis()
        var deleted = 0
        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            dir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".tmp")) {
                    val canonical = runCatching { f.canonicalPath }.getOrElse { f.absolutePath }
                    if (canonical !in activeTempPaths && (now - f.lastModified() >= maxAgeMs)) {
                        if (runCatching { f.delete() }.getOrDefault(false)) {
                            deleted++
                        }
                    }
                }
            }
        }
        return deleted
    }
}

/**
 * ایجاد و مدیریت [DocumentExportController] متصل به چرخه حیات Composable؛
 * با بسته شدن دیالوگ یا صفحه، عملیات در حال تولید به‌طور خودکار و ایمن لغو می‌شود.
 */
@Composable
fun rememberDocumentExportController(): DocumentExportController {
    val scope = rememberCoroutineScope()
    val controller = remember(scope) { DocumentExportController(scope) }
    DisposableEffect(controller) {
        onDispose {
            controller.cancelActive(notifyCancel = false)
        }
    }
    return controller
}

/**
 * نوار وضعیت فشرده تولید سند همراه با دکمه لغو ایمن (بدون مسدود کردن رابط کاربری).
 */
@Composable
fun DocumentExportProgressBanner(
    controller: DocumentExportController,
    modifier: Modifier = Modifier
) {
    if (!controller.isExporting) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GoldPrimary.copy(alpha = 0.14f))
            .border(1.dp, GoldPrimary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("document_export_progress_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            CircularProgressIndicator(
                color = GoldPrimary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (controller.isCancelling) {
                    "در حال لغو عملیات..."
                } else {
                    controller.activeLabel ?: "در حال آماده‌سازی سند..."
                },
                color = GoldPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = { controller.cancelActive() },
            enabled = !controller.isCancelling,
            modifier = Modifier.testTag("document_export_cancel_button")
        ) {
            Text(
                text = "لغو",
                color = if (controller.isCancelling) Color(0xFF9CA3AF) else Color(0xFFEF4444),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * نمایش ایمن Toast خطا روی Main Thread.
 */
fun showExportToast(context: Context, message: String, longDuration: Boolean = false) {
    Toast.makeText(
        context,
        message,
        if (longDuration) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
    ).show()
}
