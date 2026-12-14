package com.example.data.alert

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import com.example.data.api.GoldChartApiClient
import com.example.data.db.AppDatabase
import com.example.data.db.MarketPriceEntity
import com.example.data.util.NetworkUtils
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

object PriceAlertManager {

    private const val TAG = "PriceAlertManager"
    const val CHECK_INTERVAL_MS = 3 * 60 * 1000L // 3 minutes for AlarmManager when active
    private const val ALARM_REQUEST_CODE = 9988

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val checkMutex = Mutex()

    private val wakeLockAcquireCount = AtomicInteger(0)
    private val wakeLockReleaseCount = AtomicInteger(0)
    private val wakeLockHeldDurationMs = AtomicLong(0L)

    internal fun getWakeLockAcquireCount(): Int = wakeLockAcquireCount.get()
    internal fun getWakeLockReleaseCount(): Int = wakeLockReleaseCount.get()
    internal fun getWakeLockHeldDurationMs(): Long = wakeLockHeldDurationMs.get()

    internal fun resetTelemetryForTest() {
        wakeLockAcquireCount.set(0)
        wakeLockReleaseCount.set(0)
        wakeLockHeldDurationMs.set(0L)
    }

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
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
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
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                PriceAlertWorker.WORK_NAME_ONE_TIME,
                ExistingWorkPolicy.KEEP,
                oneTimeWork
            )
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
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager != null) {
                val intent = Intent(appContext, PriceAlertReceiver::class.java)
                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                pendingIntent?.let {
                    alarmManager.cancel(it)
                    it.cancel()
                }
            }

            val wm = WorkManager.getInstance(appContext)
            wm.cancelUniqueWork(PriceAlertWorker.WORK_NAME_PERIODIC)
            wm.cancelUniqueWork(PriceAlertWorker.WORK_NAME_ONE_TIME)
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
     * منطق اصلی بررسی قیمت‌ها در پس‌زمینه با:
     * - قفل هم‌زمانی (checkMutex) جهت جلوگیری از اجرای موازی AlarmManager و WorkManager و جلوگیری از اعلان تکراری
     * - دریافت شرطی WakeLock فقط زمانی که واقعاً نیاز به استعلام شبکه در حالت آنلاین وجود داشته باشد
     * - آزادسازی قطعی WakeLock در finally حتی در خطا و Cancellation
     */
    suspend fun checkAlertsInternal(context: Context, knownPrices: Map<String, Double>? = null): Int =
        withContext(Dispatchers.IO) {
            checkMutex.withLock {
                val appContext = context.applicationContext
                val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withLock 0
                val alertDao = db.priceAlertDao()
                val activeAlerts = alertDao.getActiveAlerts()

                if (activeAlerts.isEmpty()) {
                    cancelSchedule(appContext)
                    return@withLock 0
                }

                val distinctSymbols = activeAlerts.map { it.symbolKey }.distinct()
                val latestPrices = mutableMapOf<String, Double>()
                if (knownPrices != null) {
                    for ((sym, p) in knownPrices) {
                        if (p > 0.0) {
                            latestPrices[sym] = p
                        }
                    }
                }

                val symbolsNeedingNetwork = distinctSymbols.filter { sym ->
                    val existing = latestPrices[sym]
                    existing == null || existing <= 0.0
                }
                val isOnline = if (symbolsNeedingNetwork.isNotEmpty()) {
                    NetworkUtils.isNetworkAvailable(appContext)
                } else {
                    false
                }

                // تنها در صورت نیاز واقعی به استعلام شبکه و آنلاین بودن دستگاه، WakeLock گرفته می‌شود
                var wakeLock: PowerManager.WakeLock? = null
                var wakeLockAcquiredAt = 0L
                if (symbolsNeedingNetwork.isNotEmpty() && isOnline) {
                    try {
                        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                        wakeLock = powerManager?.newWakeLock(
                            PowerManager.PARTIAL_WAKE_LOCK,
                            "Zarafzar:PriceAlertCheckWakeLock"
                        )
                        wakeLock?.setReferenceCounted(false)
                        wakeLock?.acquire(45_000L)
                        if (wakeLock != null) {
                            wakeLockAcquiredAt = System.currentTimeMillis()
                            wakeLockAcquireCount.incrementAndGet()
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "WakeLock acquire skipped: ${e.message}")
                        wakeLock = null
                    }
                }

                var remainingActiveCount = 0
                try {
                    Log.d(TAG, "Checking ${activeAlerts.size} active alerts (symbolsNeedingNetwork=${symbolsNeedingNetwork.size}, online=$isOnline)...")
                    val now = System.currentTimeMillis()

                    val dbPrices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }

                    for (symbolKey in symbolsNeedingNetwork) {
                        val cachedDbEntity = dbPrices[symbolKey]
                        val cachedDbPrice = cachedDbEntity?.price?.takeIf { it > 0.0 }

                        if (!isOnline) {
                            if (cachedDbPrice != null && cachedDbPrice > 0.0) {
                                latestPrices[symbolKey] = cachedDbPrice
                            }
                            continue
                        }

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
                            latestPrices[symbolKey] = cachedDbPrice
                            Log.d(TAG, "Network unavailable for $symbolKey; using verified DB price: $cachedDbPrice")
                        } else {
                            Log.w(TAG, "No verified price available for $symbolKey; skipping alert to prevent false notification.")
                        }
                    }

                    for (alert in activeAlerts) {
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
                            PriceAlertNotificationHelper.showPriceTriggeredNotification(appContext, alert, currentPrice)
                            alertDao.markAlertTriggered(alert.id, now, currentPrice)
                        } else {
                            remainingActiveCount++
                        }
                    }

                    if (remainingActiveCount > 0) {
                        scheduleAlarmManager(appContext, CHECK_INTERVAL_MS)
                    } else {
                        cancelSchedule(appContext)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Notice checking price alerts: ${e::class.java.simpleName}")
                    val safeDb = AppDatabase.getInstanceIfCompatible(appContext)
                    val stillHasActive = try {
                        safeDb?.priceAlertDao()?.getActiveAlerts()?.isNotEmpty() == true
                    } catch (_: Exception) {
                        false
                    }
                    if (stillHasActive) {
                        scheduleAlarmManager(appContext, CHECK_INTERVAL_MS)
                    }
                } finally {
                    if (wakeLock != null) {
                        try {
                            if (wakeLock.isHeld) {
                                wakeLock.release()
                            }
                        } catch (_: Exception) {
                        }
                        if (wakeLockAcquiredAt > 0L) {
                            wakeLockReleaseCount.incrementAndGet()
                            wakeLockHeldDurationMs.addAndGet((System.currentTimeMillis() - wakeLockAcquiredAt).coerceAtLeast(0L))
                        }
                    }
                }
                remainingActiveCount
            }
        }
}

