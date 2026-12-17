package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.DatabaseDowngradeGuardScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.StartupState

class MainActivity : FragmentActivity() {
    private val viewModel: GoldCalculatorViewModel by viewModels()
    private var pendingNotificationIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        pendingNotificationIntent = intent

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

        val isSystemDark =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        setContent {
            val startupState by viewModel.startupState.collectAsStateWithLifecycle()
            val themeState by viewModel.themeUiState.collectAsStateWithLifecycle()

            when (val state = startupState) {
                StartupState.Initializing -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (isSystemDark) Color(0xFF0A0F14) else Color(0xFFFAF8F2))
                    )
                }

                is StartupState.DowngradeBlocked -> {
                    MyApplicationTheme(darkTheme = isSystemDark) {
                        DatabaseDowngradeGuardScreen(
                            onDiskVersion = state.onDiskVersion,
                            appVersion = state.appVersion,
                            onExitClick = { finishAffinity() }
                        )
                    }
                }

                is StartupState.Error -> {
                    MyApplicationTheme(darkTheme = isSystemDark) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center
                                )
                                Button(onClick = { finishAffinity() }) {
                                    Text("خروج")
                                }
                            }
                        }
                    }
                }

                StartupState.Ready -> {
                    LaunchedEffect(Unit) {
                        viewModel.initializePostStartupBackgroundServices()
                    }
                    val currentPendingIntent = pendingNotificationIntent
                    LaunchedEffect(currentPendingIntent) {
                        if (currentPendingIntent != null) {
                            handleNotificationIntent(currentPendingIntent)
                            pendingNotificationIntent = null
                        }
                    }

                    MyApplicationTheme(
                        darkTheme = themeState.isDarkTheme,
                        isGlass = themeState.isGlassCardsEnabled,
                        wallpaperPresetId = themeState.wallpaperPresetId
                    ) {
                        CompositionLocalProvider(
                            com.example.ui.components.LocalExternalBarcodeManager provides viewModel.externalBarcodeManager
                        ) {
                            HomeScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    // android.app.Activity.dispatchKeyEvent یک API کاملاً استاندارد و عمومی (API 1+) است؛
    // اخطار RestrictedApi صرفاً به دلیل ارث‌بری FragmentActivity از androidx.core.app.ComponentActivity
    // رخ می‌دهد و بنابراین Suppression به‌صورت محدود فقط روی همین متد اعمال شده است.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (viewModel.dispatchExternalHardwareKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegroundChanged(true)
        viewModel.onExternalBarcodeActivityStarted()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppForegroundChanged(true)
        viewModel.onExternalBarcodeActivityResumed()
    }

    override fun onPause() {
        viewModel.onExternalBarcodeActivityPaused()
        super.onPause()
    }

    override fun onStop() {
        viewModel.onExternalBarcodeActivityStopped()
        viewModel.onAppForegroundChanged(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (viewModel.startupState.value is StartupState.Ready) {
            handleNotificationIntent(intent)
        } else {
            pendingNotificationIntent = intent
        }
    }

    private fun handleNotificationIntent(intent: Intent?) {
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


