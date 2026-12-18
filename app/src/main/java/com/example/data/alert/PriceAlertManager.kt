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

    private data class VerifiedQuote(
        val price: Double,
        val sourceTimestamp: Long
    )

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val checkMutex = Mutex()
    private val backgroundCheckSingleFlight = com.example.data.api.SingleFlightGroup<String, Int>()

    @Volatile
    internal var receiverCheckTimeoutMs: Long = 25_000L

    @Volatile
    internal var clockMsProvider: () -> Long = { System.currentTimeMillis() }

    private val wakeLockAcquireCount = AtomicInteger(0)
    private val wakeLockReleaseCount = AtomicInteger(0)
    private val wakeLockHeldDurationMs = AtomicLong(0L)
    private val triggeredNotificationsCount = AtomicInteger(0)

    internal fun getWakeLockAcquireCount(): Int = wakeLockAcquireCount.get()
    internal fun getWakeLockReleaseCount(): Int = wakeLockReleaseCount.get()
    internal fun getWakeLockHeldDurationMs(): Long = wakeLockHeldDurationMs.get()
    internal fun getTriggeredNotificationsCount(): Int = triggeredNotificationsCount.get()

    internal fun resetTelemetryForTest() {
        wakeLockAcquireCount.set(0)
        wakeLockReleaseCount.set(0)
        wakeLockHeldDurationMs.set(0L)
        triggeredNotificationsCount.set(0)
        receiverCheckTimeoutMs = 25_000L
        clockMsProvider = { System.currentTimeMillis() }
        backgroundCheckSingleFlight.resetMetrics()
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

    fun checkAlertsNow(
        context: Context,
        knownPrices: Map<String, Double>? = null,
        knownPriceTimestamps: Map<String, Long>? = null,
        allowNetworkFetchForMissingSymbols: Boolean = true,
        timeoutMs: Long = 0L,
        onComplete: (() -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        scope.launch {
            try {
                if (timeoutMs > 0L) {
                    val completed = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                        checkAlertsInternal(
                            context = appContext,
                            knownPrices = knownPrices,
                            knownPriceTimestamps = knownPriceTimestamps,
                            allowNetworkFetchForMissingSymbols = allowNetworkFetchForMissingSymbols
                        )
                    }
                    if (completed == null) {
                        Log.w(TAG, "Price alert check exceeded timeout (${timeoutMs}ms); keeping next alarm scheduled.")
                        rescheduleIfStillActive(appContext)
                    }
                } else {
                    checkAlertsInternal(
                        context = appContext,
                        knownPrices = knownPrices,
                        knownPriceTimestamps = knownPriceTimestamps,
                        allowNetworkFetchForMissingSymbols = allowNetworkFetchForMissingSymbols
                    )
                }
            } catch (e: CancellationException) {
                rescheduleIfStillActive(appContext)
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "checkAlertsNow failed: ${e::class.java.simpleName}")
                rescheduleIfStillActive(appContext)
            } finally {
                try {
                    onComplete?.invoke()
                } catch (_: Exception) {
                }
            }
        }
    }

    private suspend fun rescheduleIfStillActive(appContext: Context) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            try {
                val safeDb = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withContext
                val stillHasActive = safeDb.priceAlertDao().getActiveAlerts().isNotEmpty()
                if (stillHasActive) {
                    scheduleAlarmManager(appContext, CHECK_INTERVAL_MS)
                }
            } catch (_: Exception) {
            }
        }
    }

    /**
     * منطق اصلی بررسی قیمت‌ها در پس‌زمینه با:
     * - ادغام هم‌زمانی (Coalescing) برای فراخوانی‌های موازی AlarmManager و WorkManager حتی در صورت Trigger نشدن هشدارها
     * - بررسی سخت‌گیرانه تازگی نرخ منبع (GoldCalculatorViewModel.isPriceFresh): قیمت STALE، SAMPLE، کش آفلاین یا HTTP 200 بدون Timestamp معتبر هرگز باعث فعال شدن هشدار نمی‌شود
     * - دریافت شرطی WakeLock فقط زمانی که واقعاً نیاز به استعلام شبکه در حالت آنلاین وجود داشته باشد و آزادسازی قطعی در finally
     */
    suspend fun checkAlertsInternal(
        context: Context,
        knownPrices: Map<String, Double>? = null,
        knownPriceTimestamps: Map<String, Long>? = null,
        allowNetworkFetchForMissingSymbols: Boolean = true
    ): Int = withContext(Dispatchers.IO) {
        val isBackgroundNetworkCheck = knownPrices == null && allowNetworkFetchForMissingSymbols
        if (isBackgroundNetworkCheck) {
            backgroundCheckSingleFlight.execute("bg_price_alert_check") {
                checkAlertsInternalLocked(
                    context = context,
                    knownPrices = null,
                    knownPriceTimestamps = null,
                    allowNetworkFetchForMissingSymbols = true
                )
            }
        } else {
            checkAlertsInternalLocked(
                context = context,
                knownPrices = knownPrices,
                knownPriceTimestamps = knownPriceTimestamps,
                allowNetworkFetchForMissingSymbols = allowNetworkFetchForMissingSymbols
            )
        }
    }

    private suspend fun checkAlertsInternalLocked(
        context: Context,
        knownPrices: Map<String, Double>?,
        knownPriceTimestamps: Map<String, Long>?,
        allowNetworkFetchForMissingSymbols: Boolean
    ): Int = checkMutex.withLock {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withLock 0
        val alertDao = db.priceAlertDao()
        val activeAlerts = alertDao.getActiveAlerts()

        if (activeAlerts.isEmpty()) {
            cancelSchedule(appContext)
            return@withLock 0
        }

        val now = clockMsProvider()
        val distinctSymbols = activeAlerts.map { it.symbolKey }.distinct()
        val latestVerifiedFreshPrices = mutableMapOf<String, VerifiedQuote>()

        if (knownPrices != null && knownPriceTimestamps != null) {
            for ((sym, p) in knownPrices) {
                if (p > 0.0 && p.isFinite()) {
                    val ts = knownPriceTimestamps[sym] ?: 0L
                    if (com.example.ui.viewmodel.GoldCalculatorViewModel.isPriceFresh(ts, now)) {
                        latestVerifiedFreshPrices[sym] = VerifiedQuote(
                            price = p,
                            sourceTimestamp = ts
                        )
                    }
                }
            }
        }

        val symbolsNeedingNetwork = if (allowNetworkFetchForMissingSymbols) {
            distinctSymbols.filter { sym ->
                val existing = latestVerifiedFreshPrices[sym]
                existing == null || existing.price <= 0.0
            }
        } else {
            emptyList()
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

            val dbPrices = if (symbolsNeedingNetwork.isNotEmpty() && isOnline) {
                db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
            } else {
                emptyMap()
            }

            if (symbolsNeedingNetwork.isNotEmpty() && isOnline) {
                for (symbolKey in symbolsNeedingNetwork) {
                    val cachedDbEntity = dbPrices[symbolKey]
                    val chartData = try {
                        GoldChartApiClient.fetchChartData(
                            symbol = symbolKey,
                            period = "24h",
                            fallbackBasePrice = 0.0
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }

                    val fetchTs = clockMsProvider()
                    val decision = if (chartData != null) {
                        com.example.data.util.InventoryValuationUtil.validateIncomingMarketQuote(
                            expectedSymbolKey = symbolKey,
                            responseSymbol = chartData.symbol,
                            isSuccess = chartData.isSuccess,
                            incomingPrice = chartData.latestPrice,
                            incomingChangePercent = chartData.changePercent,
                            incomingPoints = chartData.points,
                            incomingSourceTimestamp = chartData.latestQuoteTimestamp,
                            existingPrice = cachedDbEntity?.price,
                            existingSourceTimestamp = cachedDbEntity?.sourceTimestamp,
                            existingFetchTimestamp = cachedDbEntity?.fetchTimestamp,
                            nowMs = fetchTs
                        )
                    } else {
                        null
                    }

                    if (chartData != null && decision != null && decision.accepted) {
                        val srcTs = decision.normalizedSourceTimestamp
                        val isFreshQuote = com.example.ui.viewmodel.GoldCalculatorViewModel.isPriceFresh(srcTs, fetchTs)

                        if (isFreshQuote) {
                            latestVerifiedFreshPrices[symbolKey] = VerifiedQuote(
                                price = decision.sanitizedPrice,
                                sourceTimestamp = srcTs
                            )
                        } else {
                            Log.w(
                                TAG,
                                "Ignoring non-fresh/unverified quote for $symbolKey (srcTs=$srcTs, now=$fetchTs) for alert triggering."
                            )
                        }

                        // ذخیره در دیتابیس با Timestamp صادقانه جهت نمایش آفلاین (بدون جعل تازگی و بدون بازنویسی قیمت جدیدتر)
                        try {
                            val sparkStr = if (decision.sanitizedPoints.isNotEmpty()) {
                                decision.sanitizedPoints.joinToString(",")
                            } else {
                                cachedDbEntity?.sparklinePoints.orEmpty()
                            }
                            db.marketPriceDao().insertOrUpdatePrice(
                                MarketPriceEntity(
                                    symbolKey = symbolKey,
                                    title = chartData.symbolTitle?.takeIf { it.isNotBlank() } ?: cachedDbEntity?.title ?: symbolKey,
                                    price = decision.sanitizedPrice,
                                    priceFormatted = PersianFormatters.formatCurrency(decision.sanitizedPrice),
                                    changePercent = decision.sanitizedChangePercent,
                                    sparklinePoints = sparkStr,
                                    currency = cachedDbEntity?.currency ?: "تومان",
                                    lastUpdatedTimestamp = srcTs,
                                    sourceTimestamp = srcTs,
                                    fetchTimestamp = fetchTs
                                )
                            )
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed updating DB with fetched price: ${e.message}")
                        }
                    } else {
                        // در صورت قطع شبکه، خطای API یا پاسخ قدیمی‌تر/نامعتبر، قیمت جدیدتر دیتابیس حفظ شده و هشدار فعال نمی‌شود
                        Log.d(TAG, "No valid newer live price for $symbolKey (reason=${decision?.reason}); preserving DB cache.")
                    }
                }
            }

            for (alert in activeAlerts) {
                val evalNow = clockMsProvider()
                if (alert.expiresAt > 0L && evalNow > alert.expiresAt) {
                    alertDao.setAlertEnabled(alert.id, false)
                    Log.d(TAG, "Alert ${alert.id} for ${alert.symbolTitle} expired.")
                    continue
                }

                val verifiedQuote = latestVerifiedFreshPrices[alert.symbolKey]
                val currentPrice = verifiedQuote?.price
                val isFreshAtEvalTime = verifiedQuote != null &&
                    currentPrice != null &&
                    currentPrice > 0.0 &&
                    currentPrice.isFinite() &&
                    com.example.ui.viewmodel.GoldCalculatorViewModel.isPriceFresh(verifiedQuote.sourceTimestamp, evalNow)

                if (!isFreshAtEvalTime || currentPrice == null) {
                    // قیمت زنده و تازه در زمان واقعی ارزیابی در دسترس نیست -> هشدار حذف/غیرفعال/Trigger نمی‌شود و برای بررسی بعدی فعال می‌ماند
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
                    alertDao.markAlertTriggered(alert.id, evalNow, currentPrice)
                    triggeredNotificationsCount.incrementAndGet()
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
            rescheduleIfStillActive(appContext)
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Notice checking price alerts: ${e::class.java.simpleName}")
            rescheduleIfStillActive(appContext)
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

