package com.example.data.alert

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

/**
 * کارگر پس‌زمینه WorkManager جهت دریافت و بررسی دوره‌ای اخبار و مواضع شخصیت‌های برجسته هر ۱۵ دقیقه
 * حتی زمانی که برنامه کاملاً بسته باشد.
 */
class NewsAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val WORK_NAME_PERIODIC = "news_personality_alert_periodic_work"
        const val MAX_RETRY_ATTEMPTS = 3
        private const val TAG = "NewsAlertWorker"
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "Starting periodic background personality news alert check via WorkManager...")
        if (isStopped) return Result.success()
        return try {
            when (NewsAlertManager.checkNewsInternal(applicationContext)) {
                NewsCheckResult.SUCCESS -> {
                    Log.d(TAG, "Periodic check completed successfully.")
                    Result.success()
                }
                NewsCheckResult.NO_SUBSCRIPTIONS -> {
                    Log.d(TAG, "No personality subscriptions active. Work complete.")
                    Result.success()
                }
                NewsCheckResult.RETRY -> {
                    Log.w(TAG, "Periodic check failed (network/server error). attempt=$runAttemptCount")
                    if (runAttemptCount >= MAX_RETRY_ATTEMPTS) Result.failure() else Result.retry()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "NewsAlertWorker encountered exception: ${e::class.java.simpleName}")
            if (runAttemptCount >= MAX_RETRY_ATTEMPTS) Result.failure() else Result.retry()
        }
    }
}
