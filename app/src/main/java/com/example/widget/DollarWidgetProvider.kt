package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.example.R
import com.example.data.db.AppDatabase
import com.example.data.db.MarketPriceEntity
import com.example.ui.components.HapticFeedbackHelper
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DollarWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_DOLLAR_SMALL"
        const val ACTION_NOOP = "com.example.widget.ACTION_NOOP"

        @Volatile
        private var lastCachedPrices: Map<String, MarketPriceEntity> = emptyMap()

        fun renderAllWidgetsDirect(
            context: Context,
            cachedPrices: Map<String, MarketPriceEntity>
        ) {
            try {
                lastCachedPrices = cachedPrices
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val componentName = ComponentName(context, DollarWidgetProvider::class.java)
                val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
                for (id in appWidgetIds) {
                    val views = buildRemoteViews(context, id, cachedPrices, isRefreshing = false)
                    appWidgetManager.updateAppWidget(id, views)
                }
            } catch (_: Exception) {}
        }

        fun buildRemoteViews(
            context: Context,
            appWidgetId: Int,
            cachedMap: Map<String, MarketPriceEntity>,
            isRefreshing: Boolean
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_dollar_small)
            val flagImmutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val refreshIntent = Intent(context, DollarWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
                data = android.net.Uri.parse("widget://dollar/refresh/$appWidgetId/${System.currentTimeMillis()}")
                setPackage(context.packageName)
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra("com.example.widget.EXTRA_WIDGET_ID", appWidgetId)
            }
            val refreshPendingIntent = PendingIntent.getBroadcast(
                context,
                200000 + appWidgetId,
                refreshIntent,
                flagImmutable
            )
            // Tapping on cards or widget root triggers refresh
            views.setOnClickPendingIntent(R.id.widget_root, refreshPendingIntent)
            views.setOnClickPendingIntent(R.id.cell_dollar, refreshPendingIntent)
            views.setOnClickPendingIntent(R.id.cell_tether, refreshPendingIntent)

            val latestTimeMs = listOfNotNull(
                cachedMap["dollar"]?.lastUpdatedTimestamp ?: cachedMap["usd"]?.lastUpdatedTimestamp,
                cachedMap["tether"]?.lastUpdatedTimestamp ?: cachedMap["usdt"]?.lastUpdatedTimestamp
            ).maxOrNull()

            val formattedTime = if (latestTimeMs != null && latestTimeMs > 0L) {
                PersianFormatters.toPersianDigits(
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(latestTimeMs))
                )
            } else {
                "--:--"
            }

            if (isRefreshing) {
                views.setTextViewText(R.id.tv_status_dollar, "بروزرسانی...")
                views.setTextColor(R.id.tv_status_dollar, Color.parseColor("#38BDF8"))
                views.setTextViewText(R.id.tv_status_tether, "بروزرسانی...")
                views.setTextColor(R.id.tv_status_tether, Color.parseColor("#38BDF8"))
            } else {
                views.setTextViewText(R.id.tv_status_dollar, formattedTime)
                views.setTextColor(R.id.tv_status_dollar, Color.parseColor("#94A3B8"))
                views.setTextViewText(R.id.tv_status_tether, formattedTime)
                views.setTextColor(R.id.tv_status_tether, Color.parseColor("#94A3B8"))
            }

            bindItemData(
                views = views,
                cached = cachedMap["dollar"] ?: cachedMap["usd"],
                defaultTitle = "دلار آزاد",
                defaultPrice = 89500.0,
                defaultUnit = "تومان",
                titleViewId = R.id.tv_title_dollar,
                priceViewId = R.id.tv_price_dollar,
                unitViewId = R.id.tv_unit_dollar,
                changeViewId = R.id.tv_change_dollar
            )

            bindItemData(
                views = views,
                cached = cachedMap["tether"] ?: cachedMap["usdt"],
                defaultTitle = "تتر (USDT)",
                defaultPrice = 89800.0,
                defaultUnit = "تومان",
                titleViewId = R.id.tv_title_tether,
                priceViewId = R.id.tv_price_tether,
                unitViewId = R.id.tv_unit_tether,
                changeViewId = R.id.tv_change_tether
            )

            return views
        }

        private fun bindItemData(
            views: RemoteViews,
            cached: MarketPriceEntity?,
            defaultTitle: String,
            defaultPrice: Double,
            defaultUnit: String = "تومان",
            titleViewId: Int,
            priceViewId: Int,
            unitViewId: Int? = null,
            changeViewId: Int
        ) {
            val title = cached?.title ?: defaultTitle
            val price = cached?.price ?: defaultPrice
            val unit = cached?.currency ?: defaultUnit
            val changePct = cached?.changePercent ?: 0.0

            val formattedPrice = PersianFormatters.toPersianDigits(
                PersianFormatters.formatCurrency(price)
            )
            views.setTextViewText(titleViewId, title)
            views.setTextViewText(priceViewId, formattedPrice)
            if (unitViewId != null) {
                views.setTextViewText(unitViewId, unit)
            }

            val isPositive = changePct > 0.001
            val isNegative = changePct < -0.001
            val sign = when {
                isPositive -> "+"
                isNegative -> "-"
                else -> ""
            }
            val absPct = String.format(Locale.US, "%.1f", kotlin.math.abs(changePct))
            val changeText = "$sign${PersianFormatters.toPersianDigits(absPct)}٪"

            views.setTextViewText(changeViewId, changeText)

            when {
                isPositive -> {
                    views.setInt(changeViewId, "setBackgroundResource", R.drawable.widget_badge_up)
                    views.setTextColor(changeViewId, Color.parseColor("#10B981"))
                }
                isNegative -> {
                    views.setInt(changeViewId, "setBackgroundResource", R.drawable.widget_badge_down)
                    views.setTextColor(changeViewId, Color.parseColor("#F43F5E"))
                }
                else -> {
                    views.setInt(changeViewId, "setBackgroundResource", R.drawable.widget_badge_neutral)
                    views.setTextColor(changeViewId, Color.parseColor("#94A3B8"))
                }
            }
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetDataSyncHelper.schedulePeriodicSync(context)
        WidgetDataSyncHelper.refreshAllWidgetProviders(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetDataSyncHelper.cancelSyncIfNoActiveWidgets(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()

        WidgetDataSyncHelper.launchBackground {
            try {
                val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launchBackground
                val prices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
                withContext(Dispatchers.Main) {
                    for (appWidgetId in appWidgetIds) {
                        val views = buildRemoteViews(context, appWidgetId, prices, isRefreshing = false)
                        appWidgetManager.updateAppWidget(appWidgetId, views)
                    }
                }
                WidgetDataSyncHelper.enqueueImmediateSync(context)
            } catch (_: Exception) {
            } finally {
                pendingResult?.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        val appWidgetManager = AppWidgetManager.getInstance(context)
        val componentName = ComponentName(context, DollarWidgetProvider::class.java)
        val providerWidgetIds = try {
            appWidgetManager.getAppWidgetIds(componentName) ?: intArrayOf()
        } catch (_: Exception) {
            intArrayOf()
        }

        val intentWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
            ?: intent.data?.pathSegments?.getOrNull(2)?.toIntOrNull()

        val appWidgetIds = if (providerWidgetIds.isNotEmpty()) {
            providerWidgetIds
        } else if (intentWidgetId != null && intentWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            intArrayOf(intentWidgetId)
        } else {
            intArrayOf()
        }

        when (intent.action) {
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_SCREEN_ON,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (providerWidgetIds.isEmpty()) return
                val pendingResult = goAsync()
                WidgetDataSyncHelper.launchBackground {
                    try {
                        val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launchBackground
                        val prices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
                        if (prices.isNotEmpty()) {
                            lastCachedPrices = prices
                            withContext(Dispatchers.Main) {
                                renderAllWidgetsDirect(context, prices)
                            }
                        } else {
                            WidgetDataSyncHelper.enqueueImmediateSync(context)
                        }
                    } catch (_: Exception) {
                    } finally {
                        pendingResult?.finish()
                    }
                }
            }

            ACTION_REFRESH_WIDGET -> {
                val widgetId = intent.getIntExtra("com.example.widget.EXTRA_WIDGET_ID", AppWidgetManager.INVALID_APPWIDGET_ID)
                    .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
                    ?: intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                    .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
                    ?: intent.data?.pathSegments?.getOrNull(2)?.toIntOrNull()
                    ?: AppWidgetManager.INVALID_APPWIDGET_ID

                try {
                    HapticFeedbackHelper.triggerClickHaptic(context)
                } catch (_: Exception) {}

                val targetIds = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    intArrayOf(widgetId)
                } else if (appWidgetIds.isNotEmpty()) {
                    appWidgetIds
                } else {
                    providerWidgetIds
                }

                for (id in targetIds) {
                    try {
                        val views = buildRemoteViews(context, id, lastCachedPrices, isRefreshing = true)
                        appWidgetManager.updateAppWidget(id, views)
                    } catch (_: Exception) {}
                }

                val pendingResult = goAsync()
                val isOnline = com.example.data.util.NetworkUtils.isNetworkAvailable(context)
                val wakeLock = if (isOnline) {
                    WidgetDataSyncHelper.acquireWakeLock(context, "DollarRefresh", 10_000L)
                } else null

                WidgetDataSyncHelper.launchBackground {
                    try {
                        val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launchBackground

                        val synced = if (isOnline) {
                            WidgetDataSyncHelper.syncSymbolsFromNetwork(
                                context,
                                listOf(
                                    Triple("dollar", "دلار آزاد", "تومان"),
                                    Triple("tether", "تتر (USDT)", "تومان")
                                ),
                                timeoutMs = 8000L
                            )
                        } else {
                            false
                        }
                        if (!synced && isOnline) {
                            WidgetDataSyncHelper.enqueueImmediateSync(context)
                        }

                        val updatedPrices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
                        if (updatedPrices.isNotEmpty()) {
                            lastCachedPrices = updatedPrices
                        }

                        withContext(Dispatchers.Main) {
                            for (id in targetIds) {
                                val views = buildRemoteViews(context, id, lastCachedPrices, isRefreshing = false)
                                appWidgetManager.updateAppWidget(id, views)
                            }
                            GoldMarketWidgetProvider.renderAllWidgetsDirect(context, lastCachedPrices)
                            GoldMesghalWidgetProvider.renderAllWidgetsDirect(context, lastCachedPrices)
                            EuroWidgetProvider.renderAllWidgetsDirect(context, lastCachedPrices)
                        }
                    } catch (_: Exception) {
                    } finally {
                        WidgetDataSyncHelper.releaseWakeLock(wakeLock)
                        pendingResult?.finish()
                    }
                }
            }

            ACTION_NOOP -> {
                // No-operation: Absorb tap events on widget background/cards to prevent Android launcher from opening the app
            }
        }
    }
}
