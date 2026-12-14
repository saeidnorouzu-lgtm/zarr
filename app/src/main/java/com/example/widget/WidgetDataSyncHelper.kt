package com.example.widget

import android.content.Context
import android.os.PowerManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * مدیریت هماهنگ‌سازی، فراخوانی موازی قیمت‌ها از سرور، زمان‌بندی WorkManager و بیدارباش مطمئن
 * کاملاً مستقل از باز بودن برنامه و سازگار با سیستم انجماد پردازش در اندروید 14، 15 و 16
 */
object WidgetDataSyncHelper {

    private const val TAG = "WidgetDataSyncHelper"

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
            wakeLock
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock acquire failed: ${e.message}")
            null
        }
    }

    fun releaseWakeLock(wakeLock: PowerManager.WakeLock?) {
        try {
            if (wakeLock != null && wakeLock.isHeld) {
                wakeLock.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock release failed: ${e.message}")
        }
    }

    /**
     * برنامه‌ریزی استعلام دوره‌ای قیمت‌ها در پس‌زمینه با استفاده از WorkManager رسمی گوگل
     * حتی اگر صفحه گوشی ساعت‌ها خاموش باشد یا برنامه بسته باشد
     */
    fun schedulePeriodicSync(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val periodicWork = PeriodicWorkRequestBuilder<WidgetSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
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
     * این تسک به طور مستقل از اکتیویتی حتی زمانی که برنامه بسته است اینترنت را فعال کرده و داده‌ها را ثبت می‌کند.
     */
    fun enqueueImmediateSync(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val oneTimeWorkBuilder = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
                .setConstraints(constraints)

            try {
                oneTimeWorkBuilder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            } catch (e: Exception) {
                Log.w(TAG, "Expedited work unavailable, falling back to regular work: ${e::class.java.simpleName}")
            }

            val oneTimeWork = oneTimeWorkBuilder.build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                WidgetSyncWorker.WORK_NAME_ONE_TIME,
                ExistingWorkPolicy.REPLACE,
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
     * دریافت همزمان و موازی قیمت‌ها از سرور و ذخیره در دیتابیس لوکال
     * کاملاً مستقل از حافظه اکتیویتی (استفاده مستقیم از ApplicationContext)
     */
    suspend fun syncSymbolsFromNetwork(
        context: Context,
        symbols: List<Triple<String, String, String>> = ALL_MARKET_SYMBOLS,
        timeoutMs: Long = 10000L
    ): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withContext false
        val nowMs = System.currentTimeMillis()
        var updatedCount = 0

        try {
            withTimeoutOrNull(timeoutMs) {
                symbols.map { (symKey, fallbackTitle, unit) ->
                    async(Dispatchers.IO) {
                        try {
                            val cached = db.marketPriceDao().getPriceBySymbol(symKey)
                            val fallbackBase = cached?.price ?: MarketSymbols.getSymbolInfo(symKey).defaultPrice

                            val resp = GoldChartApiClient.fetchChartData(
                                symbol = symKey,
                                period = "24h",
                                fallbackBasePrice = fallbackBase,
                                fast = true
                            )

                            if (resp.isSuccess && resp.latestPrice > 0) {
                                val formattedPrice = PersianFormatters.formatCurrency(resp.latestPrice)
                                val entity = MarketPriceEntity(
                                    symbolKey = symKey,
                                    title = fallbackTitle,
                                    price = resp.latestPrice,
                                    priceFormatted = formattedPrice,
                                    changePercent = resp.changePercent,
                                    sparklinePoints = if (resp.points.isNotEmpty()) resp.points.joinToString(",") else (cached?.sparklinePoints ?: ""),
                                    currency = unit,
                                    lastUpdatedTimestamp = resp.latestQuoteTimestamp ?: nowMs,
                                    sourceTimestamp = resp.latestQuoteTimestamp ?: nowMs,
                                    fetchTimestamp = nowMs
                                )
                                db.marketPriceDao().insertOrUpdatePrice(entity)
                                synchronized(this@WidgetDataSyncHelper) {
                                    updatedCount++
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to fetch symbol $symKey: ${e::class.java.simpleName}")
                        }
                    }
                }.awaitAll()
            }
            updatedCount > 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in syncSymbolsFromNetwork: ${e::class.java.simpleName}")
            updatedCount > 0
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
     * به‌روزرسانی سریع رابط گرافیکی تمام ویجت‌ها در صفحه اصلی با اسکوپ محلی تازه
     * (در نبود ویجت فعال، هیچ کوئری دیتابیس و رندر RemoteViews اجرا نمی‌شود)
     */
    fun refreshAllWidgetProviders(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) return
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            renderAllWidgetsDirect(appContext)
        }
    }
}
