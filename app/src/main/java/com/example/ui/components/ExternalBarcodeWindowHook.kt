package com.example.ui.components

import android.view.ActionMode
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.SearchEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.example.data.barcode.ExternalBarcodeManager

/**
 * در اختیار گذاشتن سبک نمونه ExternalBarcodeManager به پنجره‌های Dialog و BottomSheet
 * بدون ایجاد هیچ TextField مخفی یا ربودن Focus.
 */
val LocalExternalBarcodeManager = compositionLocalOf<ExternalBarcodeManager?> { null }

/**
 * اتصال سبک و ایمن به Window.Callback یک Dialog / ModalBottomSheet در Compose
 * تا رویدادهای صفحه‌کلید سخت‌افزاری (بارکدخوان HID) حتی بدون Focus روی هیچ TextField
 * دریافت یا در صفحات حساس مهار شوند و هنگام خروج، Callback اصلی عیناً بازیابی گردد.
 */
@Composable
fun ExternalBarcodeDialogWindowHook(
    enabled: Boolean = true
) {
    val manager = LocalExternalBarcodeManager.current ?: return
    val view = LocalView.current
    DisposableEffect(view, manager, enabled) {
        if (!enabled) {
            return@DisposableEffect onDispose {}
        }
        val window = (view.parent as? DialogWindowProvider)?.window
            ?: return@DisposableEffect onDispose {}
        val originalCallback = window.callback
            ?: return@DisposableEffect onDispose {}
        if (originalCallback is ExternalBarcodeWindowCallbackWrapper && originalCallback.manager === manager) {
            return@DisposableEffect onDispose {}
        }
        val wrapped = ExternalBarcodeWindowCallbackWrapper(
            delegate = originalCallback,
            manager = manager
        )
        window.callback = wrapped
        onDispose {
            if (window.callback === wrapped) {
                window.callback = originalCallback
            }
        }
    }
}

internal fun isExternalBarcodeWindowHookInstalled(window: Window?): Boolean {
    return window?.callback is ExternalBarcodeWindowCallbackWrapper
}

internal fun countExternalBarcodeWindowHookDepth(window: Window?): Int {
    var depth = 0
    var current: Window.Callback? = window?.callback
    while (current is ExternalBarcodeWindowCallbackWrapper) {
        depth++
        current = current.delegate
    }
    return depth
}

internal class ExternalBarcodeWindowCallbackWrapper(
    internal val delegate: Window.Callback,
    internal val manager: ExternalBarcodeManager
) : Window.Callback {

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (manager.onKeyEvent(event)) {
            return true
        }
        return delegate.dispatchKeyEvent(event)
    }

    override fun dispatchKeyShortcutEvent(event: KeyEvent): Boolean = delegate.dispatchKeyShortcutEvent(event)
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = delegate.dispatchTouchEvent(event)
    override fun dispatchTrackballEvent(event: MotionEvent): Boolean = delegate.dispatchTrackballEvent(event)
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean = delegate.dispatchGenericMotionEvent(event)
    override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent): Boolean = delegate.dispatchPopulateAccessibilityEvent(event)
    override fun onCreatePanelView(featureId: Int): View? = delegate.onCreatePanelView(featureId)
    override fun onCreatePanelMenu(featureId: Int, menu: Menu): Boolean = delegate.onCreatePanelMenu(featureId, menu)
    override fun onPreparePanel(featureId: Int, view: View?, menu: Menu): Boolean = delegate.onPreparePanel(featureId, view, menu)
    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean = delegate.onMenuOpened(featureId, menu)
    override fun onMenuItemSelected(featureId: Int, item: MenuItem): Boolean = delegate.onMenuItemSelected(featureId, item)
    override fun onWindowAttributesChanged(attrs: WindowManager.LayoutParams?) = delegate.onWindowAttributesChanged(attrs)
    override fun onContentChanged() = delegate.onContentChanged()
    override fun onWindowFocusChanged(hasFocus: Boolean) = delegate.onWindowFocusChanged(hasFocus)
    override fun onAttachedToWindow() = delegate.onAttachedToWindow()
    override fun onDetachedFromWindow() = delegate.onDetachedFromWindow()
    override fun onPanelClosed(featureId: Int, menu: Menu) = delegate.onPanelClosed(featureId, menu)
    override fun onSearchRequested(): Boolean = delegate.onSearchRequested()
    override fun onSearchRequested(searchEvent: SearchEvent?): Boolean = delegate.onSearchRequested(searchEvent)
    override fun onWindowStartingActionMode(callback: ActionMode.Callback?): ActionMode? = delegate.onWindowStartingActionMode(callback)
    override fun onWindowStartingActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? = delegate.onWindowStartingActionMode(callback, type)
    override fun onActionModeStarted(mode: ActionMode?) = delegate.onActionModeStarted(mode)
    override fun onActionModeFinished(mode: ActionMode?) = delegate.onActionModeFinished(mode)
}
