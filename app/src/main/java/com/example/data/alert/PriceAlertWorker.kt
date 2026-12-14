package com.example.data.alert

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

/**
 * کارگر پس‌زمینه WorkManager جهت بررسی دوره‌ای قیمت‌ها و ارسال اعلان
 * حتی در شرایطی که برنامه به صورت کامل بسته شده یا گوشی در حالت صرفه‌جویی انرژی باشد.
 */
class PriceAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME_PERIODIC = "price_alert_periodic_work"
        const val WORK_NAME_ONE_TIME = "price_alert_one_time_work"
        const val MAX_RETRY_ATTEMPTS = 3
        private const val TAG = "PriceAlertWorker"
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "Starting background price alert verification via WorkManager...")
        if (isStopped) return Result.success()
        return try {
            PriceAlertManager.checkAlertsInternal(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "WorkManager price alert check encountered an issue: ${e::class.java.simpleName}")
            if (runAttemptCount >= MAX_RETRY_ATTEMPTS) Result.failure() else Result.retry()
        }
    }
}
