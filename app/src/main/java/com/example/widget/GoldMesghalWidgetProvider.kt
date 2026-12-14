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

class GoldMesghalWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_GOLD_SMALL"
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
                val componentName = ComponentName(context, GoldMesghalWidgetProvider::class.java)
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
            val views = RemoteViews(context.packageName, R.layout.widget_gold_small)
            val flagImmutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            val refreshIntent = Intent(context, GoldMesghalWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
                data = android.net.Uri.parse("widget://gold/refresh/$appWidgetId/${System.currentTimeMillis()}")
                setPackage(context.packageName)
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra("com.example.widget.EXTRA_WIDGET_ID", appWidgetId)
            }
            val refreshPendingIntent = PendingIntent.getBroadcast(
                context,
                400000 + appWidgetId,
                refreshIntent,
                flagImmutable
            )
            // Tapping on cards or widget root triggers refresh
            views.setOnClickPendingIntent(R.id.widget_root, refreshPendingIntent)
            views.setOnClickPendingIntent(R.id.cell_gold18, refreshPendingIntent)
            views.setOnClickPendingIntent(R.id.cell_mesghal, refreshPendingIntent)

            val latestTimeMs = listOfNotNull(
                cachedMap["gold18"]?.lastUpdatedTimestamp,
                cachedMap["mesghal"]?.lastUpdatedTimestamp
            ).maxOrNull()

            val formattedTime = if (latestTimeMs != null && latestTimeMs > 0L) {
                PersianFormatters.toPersianDigits(
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(latestTimeMs))
                )
            } else {
                "--:--"
            }

            if (isRefreshing) {
                views.setTextViewText(R.id.tv_status_gold18, "بروزرسانی...")
                views.setTextColor(R.id.tv_status_gold18, Color.parseColor("#38BDF8"))
                views.setTextViewText(R.id.tv_status_mesghal, "بروزرسانی...")
                views.setTextColor(R.id.tv_status_mesghal, Color.parseColor("#38BDF8"))
            } else {
                views.setTextViewText(R.id.tv_status_gold18, formattedTime)
                views.setTextColor(R.id.tv_status_gold18, Color.parseColor("#94A3B8"))
                views.setTextViewText(R.id.tv_status_mesghal, formattedTime)
                views.setTextColor(R.id.tv_status_mesghal, Color.parseColor("#94A3B8"))
            }

            bindItemData(
                views = views,
                cached = cachedMap["gold18"],
                defaultTitle = "طلای ۱۸ عیار",
                defaultPrice = 23100000.0,
                defaultUnit = "تومان",
                titleViewId = R.id.tv_title_gold18,
                priceViewId = R.id.tv_price_gold18,
                unitViewId = R.id.tv_unit_gold18,
                changeViewId = R.id.tv_change_gold18
            )

            bindItemData(
                views = views,
                cached = cachedMap["mesghal"],
                defaultTitle = "مثقال طلا",
                defaultPrice = 100050000.0,
                defaultUnit = "تومان",
                titleViewId = R.id.tv_title_mesghal,
                priceViewId = R.id.tv_price_mesghal,
                unitViewId = R.id.tv_unit_mesghal,
                changeViewId = R.id.tv_change_mesghal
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
        val componentName = ComponentName(context, GoldMesghalWidgetProvider::class.java)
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
                    WidgetDataSyncHelper.acquireWakeLock(context, "GoldMesghalRefresh", 10_000L)
                } else null

                WidgetDataSyncHelper.launchBackground {
                    try {
                        val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launchBackground

                        val synced = if (isOnline) {
                            WidgetDataSyncHelper.syncSymbolsFromNetwork(
                                context,
                                listOf(
                                    Triple("gold18", "طلای ۱۸ عیار", "تومان"),
                                    Triple("mesghal", "مثقال طلا", "تومان")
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
                            DollarWidgetProvider.renderAllWidgetsDirect(context, lastCachedPrices)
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
