package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.data.alert.NewsAlertManager
import com.example.data.alert.NewsNotificationHelper
import com.example.data.alert.PriceAlertManager
import com.example.data.alert.PriceAlertNotificationHelper
import com.example.data.db.AppDatabase
import com.example.ui.components.DatabaseDowngradeGuardScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel

class MainActivity : FragmentActivity() {
    private val viewModel: GoldCalculatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val dbCompatibility = AppDatabase.checkVersionCompatibility(this)
        if (dbCompatibility is AppDatabase.DatabaseCompatibility.DowngradeDetected) {
            val isSystemDark =
                (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            setContent {
                MyApplicationTheme(darkTheme = isSystemDark) {
                    DatabaseDowngradeGuardScreen(
                        onDiskVersion = dbCompatibility.onDiskVersion,
                        appVersion = dbCompatibility.appVersion,
                        onExitClick = { finishAffinity() }
                    )
                }
            }
            return
        }

        // Initialize Notification Channels
        NewsNotificationHelper.createNotificationChannel(this)
        PriceAlertNotificationHelper.createNotificationChannel(this)
        com.example.data.alert.InvoiceReminderNotificationHelper.createNotificationChannel(this)
        com.example.data.alert.InvoiceReminderNotificationHelper.checkAndNotifyDueInvoices(this)
        com.example.data.alert.ChequeReminderManager.createNotificationChannel(this)

        // Request POST_NOTIFICATIONS runtime permission on Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }

        // Schedule/prime background check only if active alerts exist
        PriceAlertManager.syncScheduleWithDatabase(this)
        NewsAlertManager.schedulePeriodicCheck(this)
        com.example.widget.WidgetDataSyncHelper.schedulePeriodicSync(this)
        com.example.widget.WidgetDataSyncHelper.refreshAllWidgetProviders(this)

        handleNotificationIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            MyApplicationTheme(
                darkTheme = uiState.isDarkTheme,
                isGlass = uiState.isGlassCardsEnabled,
                wallpaperPresetId = uiState.wallpaperPresetId
            ) {
                HomeScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (AppDatabase.checkVersionCompatibility(this) !is AppDatabase.DatabaseCompatibility.Compatible) {
            return
        }
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra("OPEN_CHEQUE_MANAGEMENT", false) == true) {
            viewModel.setChequeManagementSheetOpen(true)
        }
        val sheetToOpen = intent?.getStringExtra("OPEN_SHEET") ?: return
        when {
            sheetToOpen == "PRICE_ALERT" -> viewModel.setAlertsSheetOpen(true)
            sheetToOpen == "NEWS_PERSONALITY" || sheetToOpen == "NEWS" -> viewModel.setNewsSheetOpen(true)
            sheetToOpen == "CALCULATOR" -> {
                viewModel.onTabSelected(com.example.data.model.NavigationTab.HOME)
                viewModel.setMarketStatusSheetOpen(false)
                viewModel.setWalletSheetOpen(false)
            }
            sheetToOpen == "MARKET" -> viewModel.setMarketStatusSheetOpen(true)
            sheetToOpen == "WALLET" -> viewModel.requestProtectedWalletOpen()
            sheetToOpen == "CATEGORY_GOLD" -> {
                viewModel.onTabSelected(com.example.data.model.NavigationTab.HOME)
                viewModel.setMarketCategoryFilter("طلا و سکه")
                viewModel.setMarketStatusSheetOpen(true)
            }
            sheetToOpen == "CATEGORY_CURRENCY" -> {
                viewModel.onTabSelected(com.example.data.model.NavigationTab.HOME)
                viewModel.setMarketCategoryFilter("ارزها")
                viewModel.setMarketStatusSheetOpen(true)
            }
            sheetToOpen == "CATEGORY_CRYPTO" -> {
                viewModel.onTabSelected(com.example.data.model.NavigationTab.HOME)
                viewModel.setMarketCategoryFilter("کریپتو")
                viewModel.setMarketStatusSheetOpen(true)
            }
            sheetToOpen == "CATEGORY_COMMODITY" -> {
                viewModel.onTabSelected(com.example.data.model.NavigationTab.HOME)
                viewModel.setMarketCategoryFilter("کالاها")
                viewModel.setMarketStatusSheetOpen(true)
            }
            sheetToOpen.startsWith("CHART_") -> {
                val symbolKey = sheetToOpen.removePrefix("CHART_")
                viewModel.setChartSheetOpen(true, symbolKey)
            }
        }
    }
}


