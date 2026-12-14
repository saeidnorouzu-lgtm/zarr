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

class GoldMarketWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.widget.ACTION_REFRESH_WIDGET"
        const val ACTION_SELECT_CATEGORY = "com.example.widget.ACTION_SELECT_CATEGORY"
        const val ACTION_NOOP = "com.example.widget.ACTION_NOOP"
        const val EXTRA_CATEGORY = "extra_category"
        const val EXTRA_WIDGET_ID = "extra_widget_id"

        const val CAT_GOLD = "GOLD"
        const val CAT_CURRENCY = "CURRENCY"
        const val CAT_CRYPTO = "CRYPTO"
        const val CAT_COMMODITY = "COMMODITY"

        private const val PREFS_NAME = "widget_category_prefs"
        private const val KEY_PREFIX = "selected_cat_"

        @Volatile
        private var lastCachedPrices: Map<String, MarketPriceEntity> = emptyMap()
        @Volatile
        var isRefreshingInProgress: Boolean = false

        fun getSelectedCategory(context: Context, widgetId: Int): String {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getString(KEY_PREFIX + widgetId, CAT_GOLD) ?: CAT_GOLD
        }

        fun setSelectedCategory(context: Context, widgetId: Int, category: String) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_PREFIX + widgetId, category).apply()
        }

        /**
         * رندر و به‌روزرسانی مستقیم تمام ویجت‌های زرنگر روی صفحه نمایش
         */
        fun renderAllWidgetsDirect(
            context: Context,
            cachedPrices: Map<String, MarketPriceEntity>
        ) {
            try {
                lastCachedPrices = cachedPrices
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val componentName = ComponentName(context, GoldMarketWidgetProvider::class.java)
                val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
                for (id in appWidgetIds) {
                    val category = getSelectedCategory(context, id)
                    val views = buildRemoteViews(context, id, cachedPrices, category, isRefreshing = false)
                    appWidgetManager.updateAppWidget(id, views)
                }
            } catch (_: Exception) {}
        }

        fun updateAllWidgets(context: Context) {
            try {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val componentName = ComponentName(context, GoldMarketWidgetProvider::class.java)
                val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
                if (appWidgetIds.isNotEmpty()) {
                    val intent = Intent(context, GoldMarketWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        setPackage(context.packageName)
                        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, appWidgetIds)
                    }
                    context.sendBroadcast(intent)
                }
            } catch (_: Exception) {}
        }

        private data class WidgetSymbolConfig(
            val symbolKey: String,
            val defaultTitle: String,
            val defaultUnit: String,
            val defaultPrice: Double,
            val iconRes: Int,
            val priceColorHex: String
        )

        private data class CategoryItems(
            val headerTitle: String,
            val item1: WidgetSymbolConfig,
            val item2: WidgetSymbolConfig,
            val item3: WidgetSymbolConfig,
            val item4: WidgetSymbolConfig
        )

        fun buildRemoteViews(
            context: Context,
            appWidgetId: Int,
            cachedMap: Map<String, MarketPriceEntity>,
            selectedCategory: String,
            isRefreshing: Boolean
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_gold_market_medium)
            val flagImmutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            // Refresh button PendingIntent (Foreground priority & explicit package & widgetId extra)
            val refreshIntent = Intent(context, GoldMarketWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
                data = android.net.Uri.parse("widget://goldmarket/refresh/$appWidgetId/${System.currentTimeMillis()}")
                setPackage(context.packageName)
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_WIDGET_ID, appWidgetId)
            }
            val refreshPendingIntent = PendingIntent.getBroadcast(
                context,
                100000 + appWidgetId,
                refreshIntent,
                flagImmutable
            )

            views.setOnClickPendingIntent(R.id.btn_refresh, refreshPendingIntent)

            // Explicitly attach NO-OP PendingIntents to root layout, header, title, logo and card cells
            val noopIntent = Intent(context, GoldMarketWidgetProvider::class.java).apply {
                action = ACTION_NOOP
                data = android.net.Uri.parse("widget://goldmarket/noop/$appWidgetId")
                setPackage(context.packageName)
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            }
            val noopPendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId * 100 + 99,
                noopIntent,
                flagImmutable
            )
            views.setOnClickPendingIntent(R.id.widget_root, noopPendingIntent)
            views.setOnClickPendingIntent(R.id.header_branding, noopPendingIntent)
            views.setOnClickPendingIntent(R.id.tv_app_title, noopPendingIntent)
            views.setOnClickPendingIntent(R.id.tv_last_update, noopPendingIntent)
            views.setOnClickPendingIntent(R.id.iv_app_logo, noopPendingIntent)
            views.setOnClickPendingIntent(R.id.cell_gold18, noopPendingIntent)
            views.setOnClickPendingIntent(R.id.cell_coin, noopPendingIntent)
            views.setOnClickPendingIntent(R.id.cell_ons, noopPendingIntent)
            views.setOnClickPendingIntent(R.id.cell_tether, noopPendingIntent)

            // Category Switcher PendingIntents with unique Uri so system never drops or confuses extras
            fun createCategoryPendingIntent(category: String, requestCodeOffset: Int): PendingIntent {
                val catIntent = Intent(context, GoldMarketWidgetProvider::class.java).apply {
                    action = ACTION_SELECT_CATEGORY
                    data = android.net.Uri.parse("widget://goldmarket/category/$appWidgetId/$category")
                    setPackage(context.packageName)
                    addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    putExtra(EXTRA_CATEGORY, category)
                    putExtra(EXTRA_WIDGET_ID, appWidgetId)
                }
                return PendingIntent.getBroadcast(
                    context,
                    500000 + appWidgetId * 10 + requestCodeOffset,
                    catIntent,
                    flagImmutable
                )
            }

            val pGold = createCategoryPendingIntent(CAT_GOLD, 1)
            views.setOnClickPendingIntent(R.id.btn_cat_gold, pGold)
            views.setOnClickPendingIntent(R.id.tv_cat_gold, pGold)
            views.setOnClickPendingIntent(R.id.iv_cat_gold, pGold)

            val pCurr = createCategoryPendingIntent(CAT_CURRENCY, 2)
            views.setOnClickPendingIntent(R.id.btn_cat_currency, pCurr)
            views.setOnClickPendingIntent(R.id.tv_cat_currency, pCurr)
            views.setOnClickPendingIntent(R.id.iv_cat_currency, pCurr)

            val pCrypto = createCategoryPendingIntent(CAT_CRYPTO, 3)
            views.setOnClickPendingIntent(R.id.btn_cat_crypto, pCrypto)
            views.setOnClickPendingIntent(R.id.tv_cat_crypto, pCrypto)
            views.setOnClickPendingIntent(R.id.iv_cat_crypto, pCrypto)

            val pComm = createCategoryPendingIntent(CAT_COMMODITY, 4)
            views.setOnClickPendingIntent(R.id.btn_cat_commodity, pComm)
            views.setOnClickPendingIntent(R.id.tv_cat_commodity, pComm)
            views.setOnClickPendingIntent(R.id.iv_cat_commodity, pComm)

            // Highlight active tab style & unhighlight inactive tabs
            updateCategoryTabVisuals(views, selectedCategory)

            // Select symbols for the chosen category
            val (headerTitle, item1, item2, item3, item4) = when (selectedCategory) {
                CAT_CURRENCY -> {
                    CategoryItems(
                        headerTitle = "زرنگر • بازار ارزها",
                        item1 = WidgetSymbolConfig("dollar", "دلار آزاد", "تومان", 89500.0, R.drawable.ic_widget_dollar, "#10B981"),
                        item2 = WidgetSymbolConfig("eur", "یورو آزاد", "تومان", 96200.0, R.drawable.ic_widget_dollar, "#38BDF8"),
                        item3 = WidgetSymbolConfig("aed", "درهم امارات", "تومان", 24400.0, R.drawable.ic_widget_dollar, "#FCD34D"),
                        item4 = WidgetSymbolConfig("try", "لیر ترکیه", "تومان", 2480.0, R.drawable.ic_widget_dollar, "#F87171")
                    )
                }
                CAT_CRYPTO -> {
                    CategoryItems(
                        headerTitle = "زرنگر • بازار کریپتو",
                        item1 = WidgetSymbolConfig("bitcoin", "بیت‌کوین (BTC)", "دلار", 64229.25, R.drawable.ic_widget_chart, "#F59E0B"),
                        item2 = WidgetSymbolConfig("tether", "تتر (USDT)", "تومان", 89800.0, R.drawable.ic_widget_dollar, "#10B981"),
                        item3 = WidgetSymbolConfig("ethereum", "اتریوم (ETH)", "دلار", 3490.50, R.drawable.ic_widget_chart, "#60A5FA"),
                        item4 = WidgetSymbolConfig("xaut", "تتر گلد (XAUT)", "تتر", 2936.10, R.drawable.ic_widget_gold_ingot, "#FCD34D")
                    )
                }
                CAT_COMMODITY -> {
                    CategoryItems(
                        headerTitle = "زرنگر • کالاها",
                        item1 = WidgetSymbolConfig("ons", "انس جهانی طلا", "دلار", 2935.40, R.drawable.ic_widget_gold_ingot, "#FCD34D"),
                        item2 = WidgetSymbolConfig("silver_ons", "انس نقره", "دلار", 32.85, R.drawable.ic_widget_chart, "#E2E8F0"),
                        item3 = WidgetSymbolConfig("silver999", "نقره ۹۹۹", "تومان", 96500.0, R.drawable.ic_widget_chart, "#CBD5E1"),
                        item4 = WidgetSymbolConfig("oil", "نفت جهانی", "دلار", 74.20, R.drawable.ic_widget_chart, "#FB7185")
                    )
                }
                else -> { // CAT_GOLD
                    CategoryItems(
                        headerTitle = "زرنگر • طلا و سکه",
                        item1 = WidgetSymbolConfig("gold18", "طلای ۱۸ عیار", "تومان", 23100000.0, R.drawable.ic_widget_gold_ingot, "#FCD34D"),
                        item2 = WidgetSymbolConfig("coin", "سکه امامی", "تومان", 68500000.0, R.drawable.ic_widget_coin, "#FCD34D"),
                        item3 = WidgetSymbolConfig("mesghal", "مثقال طلا", "تومان", 85840000.0, R.drawable.ic_widget_gold_ingot, "#F59E0B"),
                        item4 = WidgetSymbolConfig("rob", "ربع سکه", "تومان", 24350000.0, R.drawable.ic_widget_coin, "#FCD34D")
                    )
                }
            }

            views.setTextViewText(R.id.tv_app_title, headerTitle)

            // Update timestamp / status
            if (isRefreshing) {
                views.setTextViewText(R.id.tv_last_update, "در حال بروزرسانی...")
            } else {
                val latestTimeMs = listOfNotNull(
                    cachedMap[item1.symbolKey]?.lastUpdatedTimestamp,
                    cachedMap[item2.symbolKey]?.lastUpdatedTimestamp,
                    cachedMap[item3.symbolKey]?.lastUpdatedTimestamp,
                    cachedMap[item4.symbolKey]?.lastUpdatedTimestamp
                ).maxOrNull()

                if (latestTimeMs != null && latestTimeMs > 0L) {
                    val formattedTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(latestTimeMs))
                    val persianTime = PersianFormatters.toPersianDigits(formattedTime)
                    views.setTextViewText(R.id.tv_last_update, "بروزرسانی: $persianTime")
                } else {
                    views.setTextViewText(R.id.tv_last_update, "بروزرسانی: --:--")
                }
            }

            fun getEffectiveEntity(key: String): MarketPriceEntity? {
                return cachedMap[key]
                    ?: when (key) {
                        "bitcoin" -> cachedMap["btc"]
                        "btc" -> cachedMap["bitcoin"]
                        "ethereum" -> cachedMap["eth"]
                        "eth" -> cachedMap["ethereum"]
                        "silver_ons" -> cachedMap["silver"] ?: cachedMap["silver_ons"]
                        "silver" -> cachedMap["silver_ons"] ?: cachedMap["silver"]
                        "oil" -> cachedMap["oil_brent"] ?: cachedMap["oil"]
                        "rob" -> cachedMap["quarter_coin"] ?: cachedMap["rob"]
                        "quarter_coin" -> cachedMap["rob"] ?: cachedMap["quarter_coin"]
                        else -> null
                    }
            }

            // Cell 1: Top Right (Item 1)
            bindGridItem(
                views = views,
                item = item1,
                cached = getEffectiveEntity(item1.symbolKey),
                titleViewId = R.id.tv_title_gold18,
                priceViewId = R.id.tv_price_gold18,
                unitViewId = R.id.tv_unit_gold18,
                changeViewId = R.id.tv_change_gold18,
                iconViewId = R.id.iv_icon_gold18
            )

            // Cell 2: Top Left (Item 2)
            bindGridItem(
                views = views,
                item = item2,
                cached = getEffectiveEntity(item2.symbolKey),
                titleViewId = R.id.tv_title_coin,
                priceViewId = R.id.tv_price_coin,
                unitViewId = R.id.tv_unit_coin,
                changeViewId = R.id.tv_change_coin,
                iconViewId = R.id.iv_icon_coin
            )

            // Cell 3: Bottom Right (Item 3)
            bindGridItem(
                views = views,
                item = item3,
                cached = getEffectiveEntity(item3.symbolKey),
                titleViewId = R.id.tv_title_tether,
                priceViewId = R.id.tv_price_tether,
                unitViewId = R.id.tv_unit_tether,
                changeViewId = R.id.tv_change_tether,
                iconViewId = R.id.iv_icon_tether
            )

            // Cell 4: Bottom Left (Item 4)
            bindGridItem(
                views = views,
                item = item4,
                cached = getEffectiveEntity(item4.symbolKey),
                titleViewId = R.id.tv_title_ons,
                priceViewId = R.id.tv_price_ons,
                unitViewId = R.id.tv_unit_ons,
                changeViewId = R.id.tv_change_ons,
                iconViewId = R.id.iv_icon_ons
            )

            return views
        }

        private fun updateCategoryTabVisuals(views: RemoteViews, selectedCat: String) {
            val darkActiveTextColor = Color.parseColor("#0F172A")
            val inactiveTextColor = Color.parseColor("#94A3B8")

            // Tab 1: Gold
            if (selectedCat == CAT_GOLD) {
                views.setInt(R.id.btn_cat_gold, "setBackgroundResource", R.drawable.widget_tab_active_gold)
                views.setTextColor(R.id.tv_cat_gold, darkActiveTextColor)
            } else {
                views.setInt(R.id.btn_cat_gold, "setBackgroundResource", R.drawable.widget_tab_inactive)
                views.setTextColor(R.id.tv_cat_gold, inactiveTextColor)
            }

            // Tab 2: Currency
            if (selectedCat == CAT_CURRENCY) {
                views.setInt(R.id.btn_cat_currency, "setBackgroundResource", R.drawable.widget_tab_active_gold)
                views.setTextColor(R.id.tv_cat_currency, darkActiveTextColor)
            } else {
                views.setInt(R.id.btn_cat_currency, "setBackgroundResource", R.drawable.widget_tab_inactive)
                views.setTextColor(R.id.tv_cat_currency, inactiveTextColor)
            }

            // Tab 3: Crypto
            if (selectedCat == CAT_CRYPTO) {
                views.setInt(R.id.btn_cat_crypto, "setBackgroundResource", R.drawable.widget_tab_active_gold)
                views.setTextColor(R.id.tv_cat_crypto, darkActiveTextColor)
            } else {
                views.setInt(R.id.btn_cat_crypto, "setBackgroundResource", R.drawable.widget_tab_inactive)
                views.setTextColor(R.id.tv_cat_crypto, inactiveTextColor)
            }

            // Tab 4: Commodity
            if (selectedCat == CAT_COMMODITY) {
                views.setInt(R.id.btn_cat_commodity, "setBackgroundResource", R.drawable.widget_tab_active_gold)
                views.setTextColor(R.id.tv_cat_commodity, darkActiveTextColor)
            } else {
                views.setInt(R.id.btn_cat_commodity, "setBackgroundResource", R.drawable.widget_tab_inactive)
                views.setTextColor(R.id.tv_cat_commodity, inactiveTextColor)
            }
        }

        private fun bindGridItem(
            views: RemoteViews,
            item: WidgetSymbolConfig,
            cached: MarketPriceEntity?,
            titleViewId: Int,
            priceViewId: Int,
            unitViewId: Int,
            changeViewId: Int,
            iconViewId: Int
        ) {
            val title = cached?.title ?: item.defaultTitle
            val price = cached?.price ?: item.defaultPrice
            val unit = cached?.currency ?: item.defaultUnit
            val changePct = cached?.changePercent ?: 0.0

            val formattedPrice = PersianFormatters.toPersianDigits(
                PersianFormatters.formatCurrency(price)
            )

            views.setTextViewText(titleViewId, title)
            views.setTextViewText(priceViewId, formattedPrice)
            views.setTextColor(priceViewId, Color.parseColor(item.priceColorHex))
            views.setTextViewText(unitViewId, unit)
            views.setImageViewResource(iconViewId, item.iconRes)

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

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val wakeLock = WidgetDataSyncHelper.acquireWakeLock(context, "GoldMarketOnUpdate")

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launch
                val prices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
                withContext(Dispatchers.Main) {
                    for (appWidgetId in appWidgetIds) {
                        val category = getSelectedCategory(context, appWidgetId)
                        val views = buildRemoteViews(context, appWidgetId, prices, category, isRefreshing = false)
                        appWidgetManager.updateAppWidget(appWidgetId, views)
                    }
                }
                WidgetDataSyncHelper.enqueueImmediateSync(context)
            } catch (_: Exception) {
            } finally {
                WidgetDataSyncHelper.releaseWakeLock(wakeLock)
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        val appWidgetManager = AppWidgetManager.getInstance(context)
        val componentName = ComponentName(context, GoldMarketWidgetProvider::class.java)
        val providerWidgetIds = try {
            appWidgetManager.getAppWidgetIds(componentName) ?: intArrayOf()
        } catch (_: Exception) {
            intArrayOf()
        }

        val intentWidgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
            ?: intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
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
                val pendingResult = goAsync()
                val wakeLock = WidgetDataSyncHelper.acquireWakeLock(context, "GoldMarketUserPresent")
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launch
                        val prices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
                        if (prices.isNotEmpty()) {
                            lastCachedPrices = prices
                            withContext(Dispatchers.Main) {
                                isRefreshingInProgress = false
                                renderAllWidgetsDirect(context, prices)
                            }
                        } else {
                            WidgetDataSyncHelper.enqueueImmediateSync(context)
                        }
                    } catch (_: Exception) {
                    } finally {
                        WidgetDataSyncHelper.releaseWakeLock(wakeLock)
                        pendingResult.finish()
                    }
                }
            }

            ACTION_SELECT_CATEGORY -> {
                val targetCategory = intent.getStringExtra(EXTRA_CATEGORY) ?: CAT_GOLD
                val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)

                try {
                    HapticFeedbackHelper.triggerClickHaptic(context)
                } catch (_: Exception) {}

                // Save selected category immediately and update UI with current cache
                if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    setSelectedCategory(context, widgetId, targetCategory)
                    if (lastCachedPrices.isNotEmpty()) {
                        try {
                            val views = buildRemoteViews(context, widgetId, lastCachedPrices, targetCategory, isRefreshing = false)
                            appWidgetManager.updateAppWidget(widgetId, views)
                        } catch (_: Exception) {}
                    }
                } else {
                    for (id in appWidgetIds) {
                        setSelectedCategory(context, id, targetCategory)
                        if (lastCachedPrices.isNotEmpty()) {
                            try {
                                val views = buildRemoteViews(context, id, lastCachedPrices, targetCategory, isRefreshing = false)
                                appWidgetManager.updateAppWidget(id, views)
                            } catch (_: Exception) {}
                        }
                    }
                }

                // Enqueue immediate WorkManager task to fetch fresh data for the newly selected category
                WidgetDataSyncHelper.enqueueImmediateSync(context)

                val pendingResult = goAsync()
                val wakeLock = WidgetDataSyncHelper.acquireWakeLock(context, "GoldMarketCategorySelect")
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launch
                        val prices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
                        lastCachedPrices = prices
                        withContext(Dispatchers.Main) {
                            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                                val cat = getSelectedCategory(context, widgetId)
                                val views = buildRemoteViews(context, widgetId, prices, cat, isRefreshing = false)
                                appWidgetManager.updateAppWidget(widgetId, views)
                            } else {
                                for (id in appWidgetIds) {
                                    val cat = getSelectedCategory(context, id)
                                    val views = buildRemoteViews(context, id, prices, cat, isRefreshing = false)
                                    appWidgetManager.updateAppWidget(id, views)
                                }
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        WidgetDataSyncHelper.releaseWakeLock(wakeLock)
                        pendingResult.finish()
                    }
                }
            }

            ACTION_REFRESH_WIDGET -> {
                val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                    .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
                    ?: intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                    .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
                    ?: intent.data?.pathSegments?.getOrNull(2)?.toIntOrNull()
                    ?: AppWidgetManager.INVALID_APPWIDGET_ID

                try {
                    HapticFeedbackHelper.triggerClickHaptic(context)
                } catch (_: Exception) {}

                // 1. بازخورد فوق‌العاده سریع و آنی روی ترد اصلی دقیقاً در لحظه لمس دکمه (نمایش در حال بروزرسانی...)
                val targetIds = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    intArrayOf(widgetId)
                } else if (appWidgetIds.isNotEmpty()) {
                    appWidgetIds
                } else {
                    providerWidgetIds
                }

                for (id in targetIds) {
                    try {
                        val cat = getSelectedCategory(context, id)
                        val views = buildRemoteViews(context, id, lastCachedPrices, cat, isRefreshing = true)
                        appWidgetManager.updateAppWidget(id, views)
                    } catch (_: Exception) {}
                }

                // 2. اجرای مطمئن WorkManager در پس‌زمینه (حتی در صورت بسته بودن اپلیکیشن یا خاموش شدن صفحه)
                WidgetDataSyncHelper.enqueueImmediateSync(context)

                // 3. همگام‌سازی فوری مستقیم با اسکوپ محلی تازه و مستقل
                val pendingResult = goAsync()
                val wakeLock = WidgetDataSyncHelper.acquireWakeLock(context, "GoldMarketRefresh")

                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launch
                        if (lastCachedPrices.isEmpty()) {
                            val initPrices = try {
                                db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
                            } catch (_: Exception) {
                                emptyMap()
                            }
                            if (initPrices.isNotEmpty()) {
                                lastCachedPrices = initPrices
                            }
                        }

                        // تب فعال را مشخص کن تا ابتدا نمادهای حیاتی همین تب فوراً استعلام شوند
                        val activeCategory = if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            getSelectedCategory(context, widgetId)
                        } else if (targetIds.isNotEmpty()) {
                            getSelectedCategory(context, targetIds[0])
                        } else {
                            CAT_GOLD
                        }

                        val prioritySymbols = WidgetDataSyncHelper.getSymbolsForCategory(activeCategory)

                        // استعلام سریع نمادهای تب فعال با اولویت بالا
                        WidgetDataSyncHelper.syncSymbolsFromNetwork(context, prioritySymbols, timeoutMs = 8000L)

                        // خواندن داده‌های به‌روز دیتابیس
                        val updatedPrices = db.marketPriceDao().getAllPrices().associateBy { it.symbolKey }
                        if (updatedPrices.isNotEmpty()) {
                            lastCachedPrices = updatedPrices
                        }

                        withContext(Dispatchers.Main) {
                            for (id in targetIds) {
                                val category = getSelectedCategory(context, id)
                                val views = buildRemoteViews(context, id, lastCachedPrices, category, isRefreshing = false)
                                appWidgetManager.updateAppWidget(id, views)
                            }
                            GoldMesghalWidgetProvider.renderAllWidgetsDirect(context, lastCachedPrices)
                            DollarWidgetProvider.renderAllWidgetsDirect(context, lastCachedPrices)
                            EuroWidgetProvider.renderAllWidgetsDirect(context, lastCachedPrices)
                        }
                    } catch (_: Exception) {
                    } finally {
                        WidgetDataSyncHelper.releaseWakeLock(wakeLock)
                        pendingResult.finish()
                    }
                }
            }

            ACTION_NOOP -> {
                // No-operation: Absorb tap events on widget background/cards to prevent Android launcher from opening the app
            }
        }
    }
}
