package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * وضعیت شروع‌شدگی Lifecycle را برای توقف خودکار انیمیشن‌های پیوسته و Ticker در پس‌زمینه (ON_STOP)
 * فراهم می‌کند تا بدون تغییر ظاهر یا سرعت انیمیشن در پیش‌زمینه، مصرف CPU/GPU و باتری در پس‌زمینه صفر شود (PERF-17).
 */
@Composable
fun rememberIsLifecycleStarted(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isStarted = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> isStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return isStarted
}
