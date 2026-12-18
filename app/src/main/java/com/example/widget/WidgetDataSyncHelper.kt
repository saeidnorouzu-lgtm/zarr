package com.example.widget

import android.content.Context
import android.os.PowerManager
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import com.example.data.api.GoldChartApiClient
import com.example.data.db.AppDatabase
import com.example.data.db.MarketPriceEntity
import com.example.data.model.MarketSymbols
import com.example.data.util.NetworkUtils
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * مدیریت هماهنگ‌سازی، فراخوانی موازی قیمت‌ها از سرور، زمان‌بندی WorkManager و بیدارباش مطمئن
 * کاملاً مستقل از باز بودن برنامه و سازگار با سیستم انجماد پردازش در اندروید 14، 15 و 16
 */
object WidgetDataSyncHelper {

    private const val TAG = "WidgetDataSyncHelper"
    private const val MAX_CONCURRENT_SYMBOL_FETCHES = 4

    /**
     * اسکوپ پس‌زمینه متمرکز و تحت مالکیت برای عملیات BroadcastReceiver و ویجت‌ها
     * (جلوگیری از ساخت CoroutineScopeهای بدون مالک و پراکنده در هر رویداد)
     */
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val wakeLockAcquireCount = AtomicInteger(0)
    private val wakeLockReleaseCount = AtomicInteger(0)
    private val wakeLockHeldDurationMs = AtomicLong(0L)
    private val wakeLockAcquiredAtMap = java.util.Collections.synchronizedMap(
        java.util.IdentityHashMap<PowerManager.WakeLock, Long>()
    )

    internal fun getWakeLockAcquireCount(): Int = wakeLockAcquireCount.get()
    internal fun getWakeLockReleaseCount(): Int = wakeLockReleaseCount.get()
    internal fun getWakeLockHeldDurationMs(): Long = wakeLockHeldDurationMs.get()

    internal fun resetTelemetryForTest() {
        wakeLockAcquireCount.set(0)
        wakeLockReleaseCount.set(0)
        wakeLockHeldDurationMs.set(0L)
        wakeLockAcquiredAtMap.clear()
    }

    fun launchBackground(block: suspend CoroutineScope.() -> Unit): Job {
        return backgroundScope.launch(block = block)
    }

    val ALL_MARKET_SYMBOLS = listOf(
        // طلا و سکه
        Triple("gold18", "طلای ۱۸ عیار", "تومان"),
        Triple("coin", "سکه امامی", "تومان"),
        Triple("mesghal", "مثقال طلا", "تومان"),
        Triple("rob", "ربع سکه", "تومان"),
        // ارزها
        Triple("dollar", "دلار آزاد", "تومان"),
        Triple("eur", "یورو آزاد", "تومان"),
        Triple("aed", "درهم امارات", "تومان"),
        Triple("try", "لیر ترکیه", "تومان"),
        // رمزارزها
        Triple("bitcoin", "بیت‌کوین (BTC)", "دلار"),
        Triple("tether", "تتر (USDT)", "تومان"),
        Triple("ethereum", "اتریوم (ETH)", "دلار"),
        Triple("xaut", "تتر گلد (XAUT)", "تتر"),
        // کالاها
        Triple("ons", "انس جهانی طلا", "دلار"),
        Triple("silver_ons", "انس نقره", "دلار"),
        Triple("silver999", "نقره ۹۹۹", "تومان"),
        Triple("oil", "نفت جهانی", "دلار")
    )

    /**
     * دریافت قفل بیدارباش موقت تا در صورت خاموش/روشن شدن صفحه پردازش متوقف نشود
     */
    fun acquireWakeLock(context: Context, tag: String, timeoutMs: Long = 15000L): PowerManager.WakeLock? {
        return try {
            val powerManager = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Zarafzar:Widget:$tag")
            wakeLock?.setReferenceCounted(false)
            wakeLock?.acquire(timeoutMs)
            if (wakeLock != null) {
                wakeLockAcquireCount.incrementAndGet()
                wakeLockAcquiredAtMap[wakeLock] = System.currentTimeMillis()
            }
            wakeLock
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock acquire failed: ${e.message}")
            null
        }
    }

    fun releaseWakeLock(wakeLock: PowerManager.WakeLock?) {
        if (wakeLock == null) return
        try {
            val acquiredAt = wakeLockAcquiredAtMap.remove(wakeLock)
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
            if (acquiredAt != null) {
                wakeLockReleaseCount.incrementAndGet()
                val elapsed = (System.currentTimeMillis() - acquiredAt).coerceAtLeast(0L)
                wakeLockHeldDurationMs.addAndGet(elapsed)
            }
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock release failed: ${e.message}")
        }
    }

    /**
     * لغو کامل زمان‌بندی ویجت‌ها در نبود هیچ ویجت فعال
     */
    fun cancelAllSync(context: Context) {
        try {
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(WidgetSyncWorker.WORK_NAME_PERIODIC)
            wm.cancelUniqueWork(WidgetSyncWorker.WORK_NAME_ONE_TIME)
            Log.d(TAG, "Cancelled widget sync workers (no active widgets).")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to cancel widget sync: ${e.message}")
        }
    }

    /**
     * بررسی و لغو خودکار زمان‌بندی در صورتی که آخرین ویجت حذف شده باشد
     */
    fun cancelSyncIfNoActiveWidgets(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) {
            cancelAllSync(appContext)
        }
    }

    /**
     * برنامه‌ریزی استعلام دوره‌ای قیمت‌ها در پس‌زمینه با استفاده از WorkManager رسمی گوگل
     * تنها در صورتی که حداقل یک ویجت پین‌شده فعال وجود داشته باشد.
     */
    fun schedulePeriodicSync(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) {
            cancelAllSync(appContext)
            return
        }
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val periodicWork = PeriodicWorkRequestBuilder<WidgetSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                WidgetSyncWorker.WORK_NAME_PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicWork
            )
            Log.d(TAG, "Periodic WorkManager widget sync enqueued successfully")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule periodic widget sync: ${e.message}")
        }
    }

    /**
     * اجرای فوری همگام‌سازی شبکه با سهمیه اجرای سریع (Expedited Work)
     * با سیاست KEEP برای جلوگیری از لغو و تکرار مداوم درخواست‌های هم‌زمان
     */
    fun enqueueImmediateSync(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) {
            cancelAllSync(appContext)
            return
        }
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val oneTimeWorkBuilder = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )

            try {
                oneTimeWorkBuilder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            } catch (e: Exception) {
                Log.w(TAG, "Expedited work unavailable, falling back to regular work: ${e::class.java.simpleName}")
            }

            val oneTimeWork = oneTimeWorkBuilder.build()

            WorkManager.getInstance(appContext).enqueueUniqueWork(
                WidgetSyncWorker.WORK_NAME_ONE_TIME,
                ExistingWorkPolicy.KEEP,
                oneTimeWork
            )
            Log.d(TAG, "Enqueued immediate expedited widget sync task")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enqueue immediate widget sync: ${e.message}")
        }
    }

    /**
     * نمادهای متناظر هر تب را جهت استعلام سریع با اولویت بالا برمی‌گرداند
     */
    fun getSymbolsForCategory(category: String): List<Triple<String, String, String>> {
        return when (category) {
            GoldMarketWidgetProvider.CAT_CURRENCY -> listOf(
                Triple("dollar", "دلار آزاد", "تومان"),
                Triple("eur", "یورو آزاد", "تومان"),
                Triple("aed", "درهم امارات", "تومان"),
                Triple("try", "لیر ترکیه", "تومان")
            )
            GoldMarketWidgetProvider.CAT_CRYPTO -> listOf(
                Triple("bitcoin", "بیت‌کوین (BTC)", "دلار"),
                Triple("tether", "تتر (USDT)", "تومان"),
                Triple("ethereum", "اتریوم (ETH)", "دلار"),
                Triple("xaut", "تتر گلد (XAUT)", "تتر")
            )
            GoldMarketWidgetProvider.CAT_COMMODITY -> listOf(
                Triple("ons", "انس جهانی طلا", "دلار"),
                Triple("silver_ons", "انس نقره", "دلار"),
                Triple("silver999", "نقره ۹۹۹", "تومان"),
                Triple("oil", "نفت جهانی", "دلار")
            )
            else -> listOf(
                Triple("gold18", "طلای ۱۸ عیار", "تومان"),
                Triple("coin", "سکه امامی", "تومان"),
                Triple("mesghal", "مثقال طلا", "تومان"),
                Triple("rob", "ربع سکه", "تومان")
            )
        }
    }

    /**
     * دریافت همزمان و کنترل‌شده قیمت‌ها از سرور با سقف هم‌زمانی (Semaphore) و ذخیره در دیتابیس لوکال
     * کاملاً مستقل از حافظه اکتیویتی (استفاده مستقیم از ApplicationContext)
     */
    suspend fun syncSymbolsFromNetwork(
        context: Context,
        symbols: List<Triple<String, String, String>> = ALL_MARKET_SYMBOLS,
        timeoutMs: Long = 10000L
    ): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (!NetworkUtils.isNetworkAvailable(appContext)) {
            Log.d(TAG, "Network unavailable; skipping widget syncSymbolsFromNetwork.")
            return@withContext false
        }
        val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withContext false
        val nowMs = System.currentTimeMillis()
        val updatedCount = AtomicInteger(0)
        val concurrencyLimiter = Semaphore(MAX_CONCURRENT_SYMBOL_FETCHES)

        try {
            withTimeoutOrNull(timeoutMs) {
                symbols.distinctBy { it.first }.map { (symKey, fallbackTitle, unit) ->
                    async(Dispatchers.IO) {
                        concurrencyLimiter.withPermit {
                            try {
                                val cached = db.marketPriceDao().getPriceBySymbol(symKey)
                                val fallbackBase = cached?.price ?: MarketSymbols.getSymbolInfo(symKey).defaultPrice

                                val resp = GoldChartApiClient.fetchChartData(
                                    symbol = symKey,
                                    period = "24h",
                                    fallbackBasePrice = fallbackBase,
                                    fast = true
                                )

                                val decision = com.example.data.util.InventoryValuationUtil.validateIncomingMarketQuote(
                                    expectedSymbolKey = symKey,
                                    responseSymbol = resp.symbol,
                                    isSuccess = resp.isSuccess,
                                    incomingPrice = resp.latestPrice,
                                    incomingChangePercent = resp.changePercent,
                                    incomingPoints = resp.points,
                                    incomingSourceTimestamp = resp.latestQuoteTimestamp,
                                    existingPrice = cached?.price,
                                    existingSourceTimestamp = cached?.sourceTimestamp,
                                    existingFetchTimestamp = cached?.fetchTimestamp,
                                    nowMs = nowMs
                                )

                                if (decision.accepted) {
                                    val formattedPrice = PersianFormatters.formatCurrency(decision.sanitizedPrice)
                                    val srcTs = decision.normalizedSourceTimestamp
                                    val entity = MarketPriceEntity(
                                        symbolKey = symKey,
                                        title = fallbackTitle,
                                        price = decision.sanitizedPrice,
                                        priceFormatted = formattedPrice,
                                        changePercent = decision.sanitizedChangePercent,
                                        sparklinePoints = if (decision.sanitizedPoints.isNotEmpty()) {
                                            decision.sanitizedPoints.joinToString(",")
                                        } else {
                                            cached?.sparklinePoints ?: ""
                                        },
                                        currency = unit,
                                        lastUpdatedTimestamp = srcTs,
                                        sourceTimestamp = srcTs,
                                        fetchTimestamp = nowMs
                                    )
                                    db.marketPriceDao().insertOrUpdatePrice(entity)
                                    updatedCount.incrementAndGet()
                                } else {
                                    Log.d(TAG, "Skipped writing widget quote for $symKey (${decision.reason})")
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed to fetch symbol $symKey: ${e::class.java.simpleName}")
                            }
                        }
                    }
                }.awaitAll()
            }
            updatedCount.get() > 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in syncSymbolsFromNetwork: ${e::class.java.simpleName}")
            updatedCount.get() > 0
        }
    }

    /**
     * رندر و ارسال مستقیم RemoteViews به تمام ویجت‌ها با خواندن قیمت‌ها از دیتابیس
     */
    suspend fun renderAllWidgetsDirect(
        context: Context,
        cachedPrices: Map<String, MarketPriceEntity>? = null
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) return@withContext
        val prices = cachedPrices ?: try {
            val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withContext
            db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load cached prices for widgets: ${e::class.java.simpleName}")
            emptyMap()
        }

        withContext(Dispatchers.Main) {
            try {
                GoldMarketWidgetProvider.renderAllWidgetsDirect(appContext, prices)
                GoldMesghalWidgetProvider.renderAllWidgetsDirect(appContext, prices)
                DollarWidgetProvider.renderAllWidgetsDirect(appContext, prices)
                EuroWidgetProvider.renderAllWidgetsDirect(appContext, prices)
            } catch (e: Exception) {
                Log.e(TAG, "Error rendering all widgets directly: ${e.message}")
            }
        }
    }

    /**
     * بررسی وجود حداقل یک ویجت فعالِ پین‌شده در صفحه اصلی
     */
    fun hasAnyActiveWidgets(context: Context): Boolean {
        return try {
            val appContext = context.applicationContext
            val manager = android.appwidget.AppWidgetManager.getInstance(appContext) ?: return false
            val providers = arrayOf(
                GoldMarketWidgetProvider::class.java,
                GoldMesghalWidgetProvider::class.java,
                DollarWidgetProvider::class.java,
                EuroWidgetProvider::class.java
            )
            providers.any { cls ->
                val ids = manager.getAppWidgetIds(android.content.ComponentName(appContext, cls))
                ids != null && ids.isNotEmpty()
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * به‌روزرسانی سریع رابط گرافیکی تمام ویجت‌ها در صفحه اصلی با اسکوپ متمرکز
     * (در نبود ویجت فعال، هیچ کوئری دیتابیس و رندر RemoteViews اجرا نمی‌شود)
     */
    fun refreshAllWidgetProviders(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) return
        backgroundScope.launch {
            renderAllWidgetsDirect(appContext)
        }
    }
}
