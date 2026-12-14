package com.example.widget

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

/**
 * کارگر پس‌زمینه WorkManager برای همگام‌سازی مطمئن قیمت‌های ویجت در اندروید 14، 15 و 16
 * این پردازش حتی در صورت خاموش بودن صفحه، ورود دستگاه به Doze Mode و بسته بودن کامل برنامه
 * در پس‌زمینه با دسترسی مجاز شبکه اجرا شده و ویجت‌های صفحه اصلی را به‌روزرسانی می‌کند.
 */
class WidgetSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME_PERIODIC = "widget_sync_periodic_work"
        const val WORK_NAME_ONE_TIME = "widget_sync_one_time_work"
        const val MAX_RETRY_ATTEMPTS = 3
        private const val TAG = "WidgetSyncWorker"
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "Starting background widget price sync via WorkManager...")
        if (isStopped) return Result.success()
        if (!WidgetDataSyncHelper.hasAnyActiveWidgets(applicationContext)) {
            WidgetDataSyncHelper.cancelAllSync(applicationContext)
            return Result.success()
        }
        if (!com.example.data.util.NetworkUtils.isNetworkAvailable(applicationContext)) {
            Log.d(TAG, "Network unavailable; skipping WidgetSyncWorker without acquiring WakeLock.")
            return if (runAttemptCount >= MAX_RETRY_ATTEMPTS) Result.failure() else Result.retry()
        }
        val wakeLock = WidgetDataSyncHelper.acquireWakeLock(applicationContext, "WidgetSyncWorker", 20000L)
        return try {
            val isSuccess = WidgetDataSyncHelper.syncSymbolsFromNetwork(applicationContext, timeoutMs = 15000L)
            Log.d(TAG, "Widget background sync completed (success=$isSuccess)")
            if (isStopped) return Result.success()
            // به‌روزرسانی بدون وقفه تمام ویجت‌ها با قیمت‌های پایگاه داده
            WidgetDataSyncHelper.renderAllWidgetsDirect(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            Log.d(TAG, "WidgetSyncWorker cancelled cleanly")
            throw e
        } catch (e: Exception) {
            if (isStopped) {
                Result.success()
            } else {
                Log.e(TAG, "WidgetSyncWorker encountered an issue: ${e::class.java.simpleName}", e)
                if (runAttemptCount >= MAX_RETRY_ATTEMPTS) Result.failure() else Result.retry()
            }
        } finally {
            WidgetDataSyncHelper.releaseWakeLock(wakeLock)
        }
    }
}
