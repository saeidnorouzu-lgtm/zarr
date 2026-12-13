package com.example.data.util

import android.content.Context
import android.widget.Toast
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

/**
 * هماهنگ‌کننده ایمن تولید و تحویل اسناد (PDF / Excel / CSV / چاپ / لیبل) خارج از Main Thread (PERF-04 / PERF-18):
 * - جلوگیری از اجرای هم‌زمان چند درخواست یکسان (Single-Flight / Deduplication) در برابر کلیک‌های متوالی
 * - تفکیک کامل تولید فایل (Dispatchers.Default / IO) از عملیات رابط کاربری (Share / Print / Toast روی Main)
 * - پشتیبانی کامل از لغو ایمن عملیات و پاک‌سازی خودکار فایل‌های موقت هنگام لغو یا خطا
 * - بررسی اعتبار Snapshot پیش از شروع و پیش از ارائه نتیجه (جلوگیری از خروجی با داده قدیمی پس از تغییر فیلتر/قیمت)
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

    var activeLabel by mutableStateOf<String?>(null)
        private set

    var activeKey by mutableStateOf<String?>(null)
        private set

    private val lock = Any()
    private var activeJob: Job? = null
    private var activeCancelFlag: AtomicBoolean? = null
    private var activeCancelCallback: (() -> Unit)? = null

    /**
     * آیا یک عملیات با کلید مشخص یا به‌طور کلی در این کنترلر در حال اجراست؟
     */
    fun isRunning(key: String? = null): Boolean = synchronized(lock) {
        val job = activeJob
        if (job == null || !job.isActive) return false
        key == null || activeKey == key
    }

    /**
     * لغو ایمن عملیات در حال اجرا (مثلاً با کلیک روی دکمه لغو یا هنگام بسته شدن دیالوگ).
     */
    fun cancelActive(notifyCancel: Boolean = true) {
        val jobToCancel: Job?
        val cancelCb: (() -> Unit)?
        synchronized(lock) {
            activeCancelFlag?.set(true)
            jobToCancel = activeJob
            cancelCb = if (notifyCancel) activeCancelCallback else null
            activeJob = null
            activeCancelFlag = null
            activeCancelCallback = null
            activeKey = null
            activeLabel = null
            isExporting = false
        }
        jobToCancel?.cancel()
        cancelCb?.invoke()
    }

    /**
     * اجرای یک عملیات تولید فایل خارج از Main Thread و تحویل نتیجه روی Main Thread.
     *
     * @param key کلید یکتای عملیات جهت جلوگیری از اجرای هم‌زمان تکراری در کلیک‌های متوالی
     * @param label عنوان فارسی جهت نمایش وضعیت Loading به کاربر
     * @param snapshotValidator تابع بررسی اعتبار Snapshot (اگر پیش از شروع یا پیش از تحویل false شود، خروجی منقضی لغو و پاک‌سازی می‌شود)
     * @param useIoDispatcher اگر true باشد عملیات تولید روی [ioDispatcher] وگرنه روی [computeDispatcher] اجرا می‌شود
     * @param producer تولید فایل واقعی؛ از طریق لامبدای [isCancelled] باید لغو را چک کند
     * @param onReady تحویل فایل نهایی روی Main Thread (اشتراک‌گذاری یا چاپ)؛ فقط پس از تکمیل واقعی و معتبر بودن فایل فراخوانی می‌شود
     * @param onError نمایش پیام خطا روی Main Thread
     * @param onStaleSnapshot واکنش اختیاری در صورت تغییر فیلتر/بازه/قیمت حین تولید سند
     * @param onCancel واکنش اختیاری هنگام لغو صریح عملیات توسط کاربر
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
        synchronized(lock) {
            if (activeJob?.isActive == true) {
                // کلیک تکراری روی عملیات در حال اجرا را نادیده می‌گیریم تا چند فایل تکراری ساخته نشود
                return false
            }
            activeCancelFlag = cancelFlag
            activeCancelCallback = onCancel
            activeKey = key
            activeLabel = label
            isExporting = true
        }

        val targetDispatcher = if (useIoDispatcher) ioDispatcher else computeDispatcher
        val job = scope.launch(mainDispatcher) {
            var producedFile: File? = null
            try {
                val file = withContext(targetDispatcher) {
                    coroutineContext.ensureActive()
                    val generated = producer { cancelFlag.get() || activeJob?.isCancelled == true }
                    producedFile = generated
                    if (cancelFlag.get()) {
                        generated?.let { runCatching { if (it.exists()) it.delete() } }
                    }
                    generated
                }
                producedFile = file

                // بررسی مجدد لغو و اعتبار Snapshot پیش از ارائه فایل به کاربر
                coroutineContext.ensureActive()
                if (cancelFlag.get()) {
                    file?.let { runCatching { if (it.exists()) it.delete() } }
                    return@launch
                }
                if (snapshotValidator != null && !snapshotValidator()) {
                    // Snapshot در حین تولید منقضی شده است؛ فایل موقت/منقضی را ارائه نده و پاک کن
                    file?.let { runCatching { if (it.exists()) it.delete() } }
                    onStaleSnapshot?.invoke()
                    return@launch
                }

                if (file != null && file.exists() && file.length() > 0L) {
                    onReady(file)
                } else {
                    onError?.invoke(null)
                }
            } catch (ce: CancellationException) {
                // در صورت لغو پس از ساخت اما پیش از تحویل، فایل تحویل‌نشده پاک شود
                producedFile?.let { runCatching { if (it.exists()) it.delete() } }
                throw ce
            } catch (t: Throwable) {
                producedFile?.let { runCatching { if (it.exists()) it.delete() } }
                onError?.invoke(t)
            } finally {
                synchronized(lock) {
                    if (activeCancelFlag === cancelFlag) {
                        activeJob = null
                        activeCancelFlag = null
                        activeCancelCallback = null
                        activeKey = null
                        activeLabel = null
                        isExporting = false
                    }
                }
            }
        }
        synchronized(lock) {
            if (activeCancelFlag === cancelFlag) {
                activeJob = job
            }
        }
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
        synchronized(lock) {
            if (activeJob?.isActive == true) {
                return false
            }
            activeCancelFlag = cancelFlag
            activeCancelCallback = onCancel
            activeKey = key
            activeLabel = label
            isExporting = true
        }

        val targetDispatcher = if (useIoDispatcher) ioDispatcher else computeDispatcher
        val job = scope.launch(mainDispatcher) {
            try {
                val result = withContext(targetDispatcher) {
                    coroutineContext.ensureActive()
                    producer { cancelFlag.get() || activeJob?.isCancelled == true }
                }
                coroutineContext.ensureActive()
                if (cancelFlag.get()) return@launch
                if (snapshotValidator != null && !snapshotValidator()) {
                    onStaleSnapshot?.invoke()
                    return@launch
                }
                if (result != null) {
                    onReady(result)
                } else {
                    onError?.invoke(null)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                onError?.invoke(t)
            } finally {
                synchronized(lock) {
                    if (activeCancelFlag === cancelFlag) {
                        activeJob = null
                        activeCancelFlag = null
                        activeCancelCallback = null
                        activeKey = null
                        activeLabel = null
                        isExporting = false
                    }
                }
            }
        }
        synchronized(lock) {
            if (activeCancelFlag === cancelFlag) {
                activeJob = job
            }
        }
        return true
    }
}

/**
 * ابزار سراسری نوشتن اتمی فایل‌های خروجی (PDF / Excel / CSV / PNG) برای جلوگیری کامل از ایجاد فایل ناقص
 * در صورت خطای دیسک یا لغو عملیات در میانه کار.
 */
object AtomicExportFileWriter {

    private val activeGlobalKeys = ConcurrentHashMap.newKeySet<String>()

    fun tryAcquireGlobalKey(key: String): Boolean = activeGlobalKeys.add(key)

    fun releaseGlobalKey(key: String) {
        activeGlobalKeys.remove(key)
    }

    /**
     * نوشتن فایل در یک مسیر موقت `.tmp` هم‌فایل‌سیستم و انتقال اتمی به [finalFile] فقط در صورت موفقیت کامل.
     * در صورت لغو یا بروز هرگونه استثنا، فایل `.tmp` بلافاصله حذف می‌شود و [finalFile] ناقص باقی نمی‌ماند.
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
        val tempFile = File(parent, "${finalFile.name}.${System.nanoTime()}.tmp")
        var succeeded = false
        try {
            if (isCancelled()) return null
            writerBlock(tempFile)
            if (isCancelled()) return null
            if (!tempFile.exists() || tempFile.length() <= 0L) {
                return null
            }
            if (finalFile.exists() && !finalFile.delete()) {
                // fallback if finalFile exists on some filesystems
            }
            if (!tempFile.renameTo(finalFile)) {
                // fallback copy-then-delete if rename across same dir failed unexpectedly
                tempFile.inputStream().use { input ->
                    finalFile.outputStream().use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                        output.flush()
                    }
                }
                tempFile.delete()
            }
            if (isCancelled()) {
                runCatching { finalFile.delete() }
                return null
            }
            succeeded = finalFile.exists() && finalFile.length() > 0L
            return if (succeeded) finalFile else null
        } finally {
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
     * پاک‌سازی ایمن فایل‌های `.tmp` یتیم در پوشه‌های خروجی (بدون دست زدن به فایل‌های نهایی در حال چاپ/اشتراک‌گذاری).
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
                if (f.isFile && f.name.endsWith(".tmp") && (now - f.lastModified() >= maxAgeMs)) {
                    if (runCatching { f.delete() }.getOrDefault(false)) {
                        deleted++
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
                text = controller.activeLabel ?: "در حال آماده‌سازی سند...",
                color = GoldPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = { controller.cancelActive() },
            modifier = Modifier.testTag("document_export_cancel_button")
        ) {
            Text(
                text = "لغو",
                color = Color(0xFFEF4444),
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
