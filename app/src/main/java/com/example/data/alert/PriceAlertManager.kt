package com.example.data.alert

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.api.GoldChartApiClient
import com.example.data.db.AppDatabase
import com.example.data.db.MarketPriceEntity
import com.example.data.model.MarketSymbols
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object PriceAlertManager {

    private const val TAG = "PriceAlertManager"
    const val CHECK_INTERVAL_MS = 3 * 60 * 1000L // 3 minutes for AlarmManager when active
    private const val ALARM_REQUEST_CODE = 9988

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * برنامه‌ریزی بررسی دوره‌ای هم با AlarmManager و هم با WorkManager
     * تا حتی در شرایط بسته بودن کامل برنامه یا ریستارت شدن گوشی، هشدارها کار کنند.
     */
    fun scheduleNextCheck(context: Context, delayMs: Long = CHECK_INTERVAL_MS) {
        isScheduled.set(true)
        scheduleAlarmManager(context, delayMs)
        scheduleWorkManager(context)
    }

    private fun scheduleAlarmManager(context: Context, delayMs: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PriceAlertReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerAt = System.currentTimeMillis() + delayMs

        try {
            val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }

            if (canScheduleExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
            Log.d(TAG, "Scheduled next AlarmManager check in ${delayMs / 1000}s (exact=$canScheduleExact)")
        } catch (e: SecurityException) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } catch (ex: Exception) {
                try {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                } catch (e3: Exception) {
                    Log.e(TAG, "Failed to schedule AlarmManager: ${e3.message}")
                }
            }
        }
    }

    private fun scheduleWorkManager(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val periodicWork = PeriodicWorkRequestBuilder<PriceAlertWorker>(
                15, TimeUnit.MINUTES,
                5, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PriceAlertWorker.WORK_NAME_PERIODIC,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodicWork
            )
            Log.d(TAG, "Enqueued periodic WorkManager check for price alerts")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enqueue WorkManager: ${e.message}", e)
        }
    }

    fun triggerImmediateCheck(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val oneTimeWork = OneTimeWorkRequestBuilder<PriceAlertWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueue(oneTimeWork)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enqueue one-time work: ${e.message}")
        }
    }

    private val isScheduled = java.util.concurrent.atomic.AtomicBoolean(false)

    suspend fun syncScheduleWithDatabaseSuspend(
        context: Context,
        triggerImmediateCheckIfActive: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withContext false
            val activeAlerts = db.priceAlertDao().getActiveAlerts()
            if (activeAlerts.isEmpty()) {
                cancelSchedule(appContext)
                false
            } else {
                scheduleNextCheck(appContext, CHECK_INTERVAL_MS)
                if (triggerImmediateCheckIfActive) {
                    checkAlertsInternal(appContext)
                }
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing price alert schedule: ${e::class.java.simpleName}")
            false
        }
    }

    fun syncScheduleWithDatabase(context: Context, triggerImmediateCheckIfActive: Boolean = false) {
        scope.launch {
            syncScheduleWithDatabaseSuspend(context, triggerImmediateCheckIfActive)
        }
    }

    fun cancelSchedule(context: Context) {
        isScheduled.set(false)
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager != null) {
                val intent = Intent(context, PriceAlertReceiver::class.java)
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                pendingIntent?.let {
                    alarmManager.cancel(it)
                    it.cancel()
                }
            }

            WorkManager.getInstance(context).cancelUniqueWork(PriceAlertWorker.WORK_NAME_PERIODIC)
            Log.d(TAG, "Cancelled price alert schedulers (no active alerts).")
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling schedules: ${e.message}")
        }
    }

    fun checkAlertsNow(context: Context, knownPrices: Map<String, Double>? = null, onComplete: (() -> Unit)? = null) {
        scope.launch {
            try {
                checkAlertsInternal(context, knownPrices)
            } finally {
                onComplete?.invoke()
            }
        }
    }

    /**
     * منطق اصلی بررسی قیمت‌ها در پس‌زمینه همراه با نگه‌داشتن بیداری پردازنده (WakeLock)
     * تا قطعی سوکت و به خواب رفتن پردازنده در زمان بسته بودن برنامه مانع نشود.
     */
    suspend fun checkAlertsInternal(context: Context, knownPrices: Map<String, Double>? = null): Int = withContext(Dispatchers.IO) {
        val db = AppDatabase.getInstanceIfCompatible(context) ?: return@withContext 0
        val alertDao = db.priceAlertDao()
        val activeAlerts = alertDao.getActiveAlerts()

        if (activeAlerts.isEmpty()) {
            cancelSchedule(context)
            return@withContext 0
        }

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Zarafzar:PriceAlertCheckWakeLock"
        )
        wakeLock?.acquire(45_000L) // حداکثر ۴۵ ثانیه جهت جلوگیری از تخلیه باتری

        var remainingActiveCount = 0
        try {
            Log.d(TAG, "Checking ${activeAlerts.size} active alerts in background...")
            val now = System.currentTimeMillis()

            // واکشی آخرین قیمت‌های نمادهای دارای هشدار
            val distinctSymbols = activeAlerts.map { it.symbolKey }.distinct()
            val latestPrices = mutableMapOf<String, Double>()

            // ابتدا از قیمت‌های از قبل مشخص شده در صورت وجود و معتبر بودن استفاده شود
            if (knownPrices != null) {
                for ((sym, p) in knownPrices) {
                    if (p > 0.0) {
                        latestPrices[sym] = p
                    }
                }
            }

            // خواندن قیمت‌های معتبر و ذخیره‌شده در پایگاه‌داده دیسک
            val dbPrices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }

            for (symbolKey in distinctSymbols) {
                val existingPrice = latestPrices[symbolKey]
                if (existingPrice != null && existingPrice > 0.0) {
                    continue
                }

                val cachedDbEntity = dbPrices[symbolKey]
                val cachedDbPrice = cachedDbEntity?.price?.takeIf { it > 0.0 }

                // واکشی زنده از سرور. به عنوان پایه، از قیمت دیتابیس استفاده می‌کنیم نه عدد پیش‌فرض سخت‌افزاری
                val fallbackBase = cachedDbPrice ?: 0.0
                val chartData = try {
                    GoldChartApiClient.fetchChartData(
                        symbol = symbolKey,
                        period = "24h",
                        fallbackBasePrice = fallbackBase
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }

                // شرط بسیار حیاتی: فقط و فقط در صورتی قیمت آنلاین پذیرفته می‌شود که isSuccess == true باشد
                // تا در شرایط قطعی اینترنت، تایم‌اوت، یا برگشت دیتای فیک فال‌بک، قیمت غیرواقعی اعمال نگردد
                if (chartData != null && chartData.isSuccess && chartData.latestPrice > 0.0) {
                    latestPrices[symbolKey] = chartData.latestPrice
                    try {
                        val fetchTs = System.currentTimeMillis()
                        val srcTs = chartData.latestQuoteTimestamp ?: 0L
                        val sparkStr = if (chartData.points.isNotEmpty()) {
                            chartData.points.joinToString(",")
                        } else {
                            cachedDbEntity?.sparklinePoints.orEmpty()
                        }
                        db.marketPriceDao().insertOrUpdatePrice(
                            MarketPriceEntity(
                                symbolKey = symbolKey,
                                title = chartData.symbolTitle?.takeIf { it.isNotBlank() } ?: cachedDbEntity?.title ?: symbolKey,
                                price = chartData.latestPrice,
                                priceFormatted = PersianFormatters.formatCurrency(chartData.latestPrice),
                                changePercent = chartData.changePercent,
                                sparklinePoints = sparkStr,
                                currency = "تومان",
                                lastUpdatedTimestamp = if (srcTs > 0L) srcTs else fetchTs,
                                sourceTimestamp = srcTs,
                                fetchTimestamp = fetchTs
                            )
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed updating DB with fresh verified price: ${e.message}")
                    }
                } else if (cachedDbPrice != null && cachedDbPrice > 0.0) {
                    // در صورت خطای اتصال سرور، قیمت واقعی و معتبر ذخیره‌شده قبلی در دیتابیس جایگزین می‌شود
                    latestPrices[symbolKey] = cachedDbPrice
                    Log.d(TAG, "Network unavailable for $symbolKey; using verified DB price: $cachedDbPrice")
                } else {
                    // هیچ قیمت واقعی و تاییدشده‌ای در دست نیست؛ به هیچ وجه آلارم کاذب شلیک نمی‌شود
                    Log.w(TAG, "No verified price available for $symbolKey; skipping alert to prevent false notification.")
                }
            }

            for (alert in activeAlerts) {
                // بررسی انقضای زمانی هشدار
                if (alert.expiresAt > 0L && now > alert.expiresAt) {
                    alertDao.setAlertEnabled(alert.id, false)
                    Log.d(TAG, "Alert ${alert.id} for ${alert.symbolTitle} expired.")
                    continue
                }

                val currentPrice = latestPrices[alert.symbolKey]
                if (currentPrice == null || currentPrice <= 0) {
                    remainingActiveCount++
                    continue
                }

                val isConditionMet = when (alert.conditionType) {
                    "ABOVE" -> currentPrice > alert.targetPrice
                    "BELOW" -> currentPrice < alert.targetPrice
                    "EXACT" -> abs(currentPrice - alert.targetPrice) < 1.0
                    else -> currentPrice > alert.targetPrice
                }

                if (isConditionMet) {
                    Log.i(TAG, "TRIGGERING ALERT ${alert.id} for ${alert.symbolTitle}: current=$currentPrice, target=${alert.targetPrice}")
                    // نمایش اعلان در پنل اعلان‌های سیستم
                    PriceAlertNotificationHelper.showPriceTriggeredNotification(context, alert, currentPrice)
                    // ثبت در دیتابیس لوکال
                    alertDao.markAlertTriggered(alert.id, now, currentPrice)
                } else {
                    remainingActiveCount++
                }
            }

            // در صورتی که هشدارهای فعال دیگری باقی مانده باشد، نوبت بعدی را رزرو کن
            if (remainingActiveCount > 0) {
                scheduleAlarmManager(context, CHECK_INTERVAL_MS)
            } else {
                cancelSchedule(context)
            }

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Notice checking price alerts: ${e::class.java.simpleName}")
            scheduleAlarmManager(context, CHECK_INTERVAL_MS)
        } finally {
            try {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            } catch (ignored: Exception) {}
        }
        remainingActiveCount
    }
}

