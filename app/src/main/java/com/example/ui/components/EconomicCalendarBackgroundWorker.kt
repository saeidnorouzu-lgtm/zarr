package com.example.ui.components

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.api.EconomicCalendarApiClient
import com.example.data.util.EconomicCalendarPreloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val TAG = "CalendarBgWorker"

/**
 * کامپوننت ۱۰۰٪ نیتیو و بدون وابستگی به وب‌ویو برای همگام‌سازی تقویم اقتصادی
 * کاملاً ایمن در برابر خطاهای رندر گرافیکی MESA، کرش‌های کرومیوم و با کمترین مصرف باتری و رم.
 */
@Composable
fun EconomicCalendarBackgroundWorker(
    modifier: Modifier = Modifier
) {
    val reloadTrigger by EconomicCalendarPreloader.reloadTrigger.collectAsStateWithLifecycle()

    LaunchedEffect(reloadTrigger) {
        if (reloadTrigger > 0L) {
            launch(Dispatchers.IO) {
                try {
                    Log.d(TAG, "Executing native economic calendar sync in background...")
                    EconomicCalendarApiClient.preloadEconomicCalendarInBackground()
                } catch (t: Throwable) {
                    Log.w(TAG, "Native economic calendar sync notice: ${t.message}")
                }
            }
        }
    }
}
