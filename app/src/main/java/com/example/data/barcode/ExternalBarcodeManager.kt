package com.example.data.barcode

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import com.example.data.preferences.ExternalBarcodePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * زمان‌بند تک‌شات موقت فقط برای Timeout یک اسکن در حال دریافت.
 * در حالت بیکار هیچ Timer یا Runnable فعالی وجود ندارد.
 */
interface ScanTimeoutScheduler {
    fun schedule(delayMs: Long, action: () -> Unit)
    fun cancel()
}

class MainHandlerScanTimeoutScheduler(
    private val handler: Handler = Handler(Looper.getMainLooper())
) : ScanTimeoutScheduler {
    private var pendingRunnable: Runnable? = null

    override fun schedule(delayMs: Long, action: () -> Unit) {
        cancel()
        val runnable = Runnable {
            pendingRunnable = null
            action()
        }
        pendingRunnable = runnable
        handler.postDelayed(runnable, delayMs)
    }

    override fun cancel() {
        pendingRunnable?.let { handler.removeCallbacks(it) }
        pendingRunnable = null
    }
}

/**
 * شمارنده‌های سبک و غیرتهاجمی برای تست و بنچمارک (بدون هیچ تخصیص اضافی در حالت عادی).
 */
data class ExternalBarcodeMetricsSnapshot(
    val keyEventsProcessed: Long,
    val totalKeyEventNanos: Long,
    val scansAccepted: Long,
    val scansRejected: Long,
    val hardwareDuplicatesBlocked: Long,
    val contextLeaksPrevented: Long
)

/**
 * ماژول مستقل، رویدادمحور و سبک برای دریافت و اعتبارسنجی ورودی بارکدخوان خارجی HID Keyboard.
 *
 * اصول کلیدی:
 * - بدون Polling، بدون Timer دائمی، بدون Foreground Service، بدون Accessibility Service و بدون ربودن Focus.
 * - تشخیص قطعی اسکن با Prefix اختصاصی (مانند F9) + Suffix مشخص (مانند Enter) + بررسی دستگاه ورودی و زمان دریافت.
 * - هرگز صرفاً به سرعت تایپ اعتماد نمی‌کند و ورودی صفحه‌کلید عادی (از جمله Enter و Backspace) را لمس نمی‌کند.
 * - در صورت تغییر Context یا ورود به بخش حساس در میانه اسکن، باقیمانده همان فریم پیشونددار را با ایمنی می‌بلعد تا به فیلد دیگری نشت نکند.
 */
class ExternalBarcodeManager(
    private val appContext: Context,
    private val elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val timeoutScheduler: ScanTimeoutScheduler = MainHandlerScanTimeoutScheduler(),
    private val deviceInfoResolver: (KeyEvent) -> ExternalScanDeviceInfo? = ::resolveInputDeviceInfo,
    private val onStateChanged: () -> Unit = {},
    private val onValidScan: (ExternalBarcodeScanEvent) -> Unit = {}
) : ExternalBarcodeInputSource {

    override val protocolName: String = "Android HID Keyboard"

    private enum class CaptureState {
        IDLE,
        CAPTURING,
        SUPPRESSING_TAIL
    }

    private val _uiStatus = MutableStateFlow(
        ExternalBarcodeUiStatus(
            config = ExternalBarcodePreferences.loadConfig(appContext),
            isTestListening = false,
            lastTestResult = null
        )
    )
    val uiStatus: StateFlow<ExternalBarcodeUiStatus> = _uiStatus.asStateFlow()

    @Volatile
    private var routingContext: ExternalBarcodeRoutingContext = ExternalBarcodeRoutingContext()

    @Volatile
    private var isActivityForeground: Boolean = false

    @Volatile
    private var isTestListeningActive: Boolean = false

    @Volatile
    private var isInputListenerRegistered: Boolean = false

    private var captureState: CaptureState = CaptureState.IDLE
    private val buffer = StringBuilder(MAX_BARCODE_LENGTH + 2)
    private var captureStartElapsedMs: Long = 0L
    private var lastKeyElapsedMs: Long = 0L
    private var captureDeviceId: Int = KeyCharacterMap.VIRTUAL_KEYBOARD
    private var captureDeviceInfo: ExternalScanDeviceInfo? = null
    private var captureTargetDestination: ExternalScanDestination = ExternalScanDestination.NONE
    private var lastConsumedSuffixKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN
    private var lastConsumedSuffixDeviceId: Int = KeyCharacterMap.VIRTUAL_KEYBOARD
    private var lastConsumedSuffixElapsedMs: Long = 0L
    private var lastConsumedPrefixKeyCode: Int = KeyEvent.KEYCODE_UNKNOWN
    private var lastConsumedPrefixDeviceId: Int = KeyCharacterMap.VIRTUAL_KEYBOARD
    private var lastConsumedPrefixElapsedMs: Long = 0L

    // گارد تکمیلی پس از Timeout برای دستگاه مالک فریم ناقص (HID-02):
    // - صرفاً محدود به همان دستگاه مالک اسکن ناقص است و هرگز کیبورد عادی یا سایر دستگاه‌ها را قفل نمی‌کند.
    // - با دریافت Suffix، شروع Prefix جدید، قطع فیزیکی دستگاه، حذف ثبت دستگاه یا release پاک می‌شود.
    private var tailExpectedSuffix: ExternalBarcodeSuffix? = null
    private var postTimeoutTailDeviceId: Int = KeyCharacterMap.VIRTUAL_KEYBOARD
    private var postTimeoutTailDeviceInfo: ExternalScanDeviceInfo? = null
    private var postTimeoutTailSuffix: ExternalBarcodeSuffix? = null
    private var postTimeoutTailExpiresAtMs: Long = 0L

    // بافر صرفاً تشخیصی در حالت تست تنظیمات برای راهنمایی کاربر هنگامی که Prefix تنظیم نشده است
    private val testUnprefixedBuffer = StringBuilder(MAX_BARCODE_LENGTH + 2)
    private var testUnprefixedLastKeyMs: Long = 0L
    private var testUnprefixedDeviceInfo: ExternalScanDeviceInfo? = null

    // جلوگیری از پردازش تکراری یک رویداد سخت‌افزاری (بدون حذف اسکن عمدی مجدد پس از ۱۸۰ms)
    private var lastAcceptedBarcode: String? = null
    private var lastAcceptedDestination: ExternalScanDestination? = null
    private var lastAcceptedElapsedMs: Long = 0L
    private val scanSequenceCounter = AtomicLong(0L)

    // شمارنده‌های سبک بنچمارک و تست
    private val keyEventsProcessedCounter = AtomicLong(0L)
    private val totalKeyEventNanosCounter = AtomicLong(0L)
    private val scansAcceptedCounter = AtomicLong(0L)
    private val scansRejectedCounter = AtomicLong(0L)
    private val hardwareDuplicatesBlockedCounter = AtomicLong(0L)
    private val contextLeaksPreventedCounter = AtomicLong(0L)

    private var activeScanCallback: (ExternalBarcodeScanEvent) -> Unit = onValidScan

    private val inputDeviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = Unit
        override fun onInputDeviceChanged(deviceId: Int) = Unit
        override fun onInputDeviceRemoved(deviceId: Int) {
            onDeviceDisconnected(deviceId)
        }
    }

    fun setOnValidScanListener(listener: (ExternalBarcodeScanEvent) -> Unit) {
        activeScanCallback = listener
    }

    fun getCurrentConfig(): ExternalBarcodeConfig = _uiStatus.value.config

    fun getCurrentRoutingContext(): ExternalBarcodeRoutingContext = routingContext

    fun isBufferEmpty(): Boolean = buffer.isEmpty() && captureState == CaptureState.IDLE

    fun isSuppressingTail(): Boolean = captureState == CaptureState.SUPPRESSING_TAIL

    fun hasPostTimeoutTailGuard(): Boolean = postTimeoutTailDeviceId != KeyCharacterMap.VIRTUAL_KEYBOARD

    fun isForegroundActive(): Boolean = isActivityForeground

    fun isInputDeviceListenerActive(): Boolean = isInputListenerRegistered

    fun getMetricsSnapshot(): ExternalBarcodeMetricsSnapshot = ExternalBarcodeMetricsSnapshot(
        keyEventsProcessed = keyEventsProcessedCounter.get(),
        totalKeyEventNanos = totalKeyEventNanosCounter.get(),
        scansAccepted = scansAcceptedCounter.get(),
        scansRejected = scansRejectedCounter.get(),
        hardwareDuplicatesBlocked = hardwareDuplicatesBlockedCounter.get(),
        contextLeaksPrevented = contextLeaksPreventedCounter.get()
    )

    fun resetMetrics() {
        keyEventsProcessedCounter.set(0L)
        totalKeyEventNanosCounter.set(0L)
        scansAcceptedCounter.set(0L)
        scansRejectedCounter.set(0L)
        hardwareDuplicatesBlockedCounter.set(0L)
        contextLeaksPreventedCounter.set(0L)
    }

    override fun start() {
        isActivityForeground = true
        syncInputDeviceListenerRegistration()
        onStateChanged()
    }

    fun onActivityResumed() {
        isActivityForeground = true
        syncInputDeviceListenerRegistration()
        onStateChanged()
    }

    override fun stop() {
        isActivityForeground = false
        interruptActiveCapturePreserveTail(
            reason = ExternalScanFailureReason.CONTEXT_CHANGED,
            reportToTestUi = false
        )
        unregisterInputDeviceListener()
        onStateChanged()
    }

    fun onActivityPaused() {
        isActivityForeground = false
        interruptActiveCapturePreserveTail(
            reason = ExternalScanFailureReason.CONTEXT_CHANGED,
            reportToTestUi = false
        )
        unregisterInputDeviceListener()
        onStateChanged()
    }

    fun release() {
        isTestListeningActive = false
        _uiStatus.update { it.copy(isTestListening = false) }
        isActivityForeground = false
        clearBuffer(ExternalScanFailureReason.CONTEXT_CHANGED, reportToTestUi = false)
        clearPostTimeoutTailGuard()
        unregisterInputDeviceListener()
        onStateChanged()
    }

    fun setEnabled(enabled: Boolean) {
        val updated = _uiStatus.value.config.copy(enabled = enabled)
        persistAndPublishConfig(updated)
        if (!enabled) {
            interruptActiveCapturePreserveTail(
                reason = ExternalScanFailureReason.CONTEXT_CHANGED,
                reportToTestUi = false
            )
        }
        syncInputDeviceListenerRegistration()
    }

    fun setPrefix(prefix: ExternalBarcodePrefix) {
        val current = _uiStatus.value.config
        if (current.prefix == prefix) return
        // تغییر پیشوند نیازمند تأیید مجدد در بخش تست است
        val updated = current.copy(prefix = prefix, isVerified = false)
        persistAndPublishConfig(updated)
        interruptActiveCapturePreserveTail(
            reason = ExternalScanFailureReason.CONTEXT_CHANGED,
            reportToTestUi = false
        )
    }

    fun setSuffix(suffix: ExternalBarcodeSuffix) {
        val current = _uiStatus.value.config
        if (current.suffix == suffix) return
        val previousSuffix = current.suffix
        // تغییر پسوند نیازمند تأیید مجدد در بخش تست است
        val updated = current.copy(suffix = suffix, isVerified = false)
        persistAndPublishConfig(updated)
        interruptActiveCapturePreserveTail(
            reason = ExternalScanFailureReason.CONTEXT_CHANGED,
            previousSuffix = previousSuffix,
            reportToTestUi = false
        )
    }

    fun setRequireRegisteredDevice(required: Boolean) {
        val current = _uiStatus.value.config
        val updated = current.copy(
            requireRegisteredDevice = required && current.hasRegisteredDevice
        )
        persistAndPublishConfig(updated)
    }

    fun clearRegisteredDevice() {
        val updated = _uiStatus.value.config.copy(
            registeredDeviceDescriptor = null,
            registeredDeviceName = null,
            registeredVendorId = 0,
            registeredProductId = 0,
            requireRegisteredDevice = false,
            isVerified = false
        )
        clearPostTimeoutTailGuard()
        persistAndPublishConfig(updated)
        _uiStatus.update { it.copy(lastTestResult = null) }
    }

    fun reloadConfigFromPreferences() {
        val loaded = ExternalBarcodePreferences.loadConfig(appContext)
        _uiStatus.update { it.copy(config = loaded) }
        syncInputDeviceListenerRegistration()
    }

    fun setTestListening(active: Boolean) {
        isTestListeningActive = active
        testUnprefixedBuffer.setLength(0)
        testUnprefixedDeviceInfo = null
        if (!active && (captureTargetDestination == ExternalScanDestination.SETTINGS_TEST || captureState == CaptureState.SUPPRESSING_TAIL)) {
            interruptActiveCapturePreserveTail(
                reason = ExternalScanFailureReason.CONTEXT_CHANGED,
                reportToTestUi = false
            )
        }
        _uiStatus.update {
            it.copy(
                isTestListening = active,
                lastTestResult = if (active) it.lastTestResult else it.lastTestResult
            )
        }
        syncInputDeviceListenerRegistration()
        onStateChanged()
    }

    fun clearLastTestResult() {
        _uiStatus.update { it.copy(lastTestResult = null) }
    }

    /**
     * به‌روزرسانی مقصد و وضعیت فعلی برنامه.
     * اگر اسکن پیشوندداری در حال دریافت باشد و Context تغییر کند یا حساس شود،
     * بافر بلافاصله پاک شده و باقیمانده همان فریم تا Suffix/Timeout بلعیده می‌شود تا به فیلد جدید نشت نکند.
     */
    fun updateRoutingContext(newContext: ExternalBarcodeRoutingContext) {
        val previous = routingContext
        routingContext = newContext
        if (captureState == CaptureState.CAPTURING &&
            (previous.destination != newContext.destination ||
                newContext.blockReason != ExternalBarcodeBlockReason.ALLOWED)
        ) {
            interruptActiveCapturePreserveTail(
                reason = ExternalScanFailureReason.CONTEXT_CHANGED,
                reportToTestUi = false
            )
        }
    }

    /**
     * شبیه‌سازی یا دریافت قطع اتصال فیزیکی دستگاه ورودی در میانه اسکن.
     */
    fun onDeviceDisconnected(deviceId: Int) {
        if (captureState != CaptureState.IDLE && (captureDeviceId == deviceId || deviceId < 0)) {
            val wasTest = captureTargetDestination == ExternalScanDestination.SETTINGS_TEST
            clearBuffer(ExternalScanFailureReason.DEVICE_DISCONNECTED, reportToTestUi = wasTest)
        }
        if (postTimeoutTailDeviceId != KeyCharacterMap.VIRTUAL_KEYBOARD &&
            (postTimeoutTailDeviceId == deviceId || deviceId < 0)
        ) {
            clearPostTimeoutTailGuard()
        }
    }

    fun clearBuffer(
        reason: ExternalScanFailureReason? = null,
        reportToTestUi: Boolean = false
    ) {
        val hadPending = captureState != CaptureState.IDLE || buffer.isNotEmpty()
        val pendingContent = buffer.toString()
        val devInfo = captureDeviceInfo
        timeoutScheduler.cancel()
        buffer.setLength(0)
        captureState = CaptureState.IDLE
        captureStartElapsedMs = 0L
        lastKeyElapsedMs = 0L
        captureDeviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
        captureDeviceInfo = null
        captureTargetDestination = ExternalScanDestination.NONE
        tailExpectedSuffix = null
        testUnprefixedBuffer.setLength(0)
        testUnprefixedDeviceInfo = null
        if (hadPending && reason != null) {
            scansRejectedCounter.incrementAndGet()
            if (reportToTestUi) {
                publishTestFailure(
                    barcode = pendingContent,
                    prefixValid = true,
                    suffixValid = false,
                    deviceInfo = devInfo,
                    reason = reason
                )
            }
        }
    }

    /**
     * نقطه ورود واحد رویدادهای صفحه‌کلید سخت‌افزاری (از MainActivity.dispatchKeyEvent و Windowهای مجاز).
     * @return true فقط هنگامی که رویداد بخشی از یک فریم پیشونددار بارکدخوان بوده و نباید به فیلدهای متنی ارسال شود.
     */
    fun onKeyEvent(event: KeyEvent): Boolean {
        val startNanos = System.nanoTime()
        try {
            return processKeyEventInternal(event)
        } finally {
            keyEventsProcessedCounter.incrementAndGet()
            totalKeyEventNanosCounter.addAndGet(System.nanoTime() - startNanos)
        }
    }

    private fun isActiveCaptureDevice(event: KeyEvent): Boolean {
        return captureState != CaptureState.IDLE && event.deviceId == captureDeviceId
    }

    private fun isRegisteredHardwareDevice(
        config: ExternalBarcodeConfig,
        deviceInfo: ExternalScanDeviceInfo?
    ): Boolean {
        return config.hasRegisteredDevice && matchesRegisteredDevice(config, deviceInfo)
    }

    private fun canAcceptNewPrefixedScan(
        config: ExternalBarcodeConfig,
        currentRouting: ExternalBarcodeRoutingContext,
        testActive: Boolean
    ): Boolean {
        if (testActive) return true
        return isActivityForeground &&
            config.isArmed &&
            currentRouting.destination != ExternalScanDestination.NONE &&
            currentRouting.blockReason == ExternalBarcodeBlockReason.ALLOWED
    }

    private fun matchesAnyTailSuffix(config: ExternalBarcodeConfig, keyCode: Int): Boolean {
        return config.suffix.matches(keyCode) ||
            (tailExpectedSuffix?.matches(keyCode) == true) ||
            (postTimeoutTailSuffix?.matches(keyCode) == true)
    }

    private fun clearPostTimeoutTailGuard() {
        postTimeoutTailDeviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
        postTimeoutTailDeviceInfo = null
        postTimeoutTailSuffix = null
        postTimeoutTailExpiresAtMs = 0L
    }

    private fun armPostTimeoutTailGuard(
        deviceId: Int,
        deviceInfo: ExternalScanDeviceInfo?,
        suffix: ExternalBarcodeSuffix,
        now: Long
    ) {
        if (deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD || deviceInfo?.isVirtual == true) return
        val config = _uiStatus.value.config
        postTimeoutTailDeviceId = deviceId
        postTimeoutTailDeviceInfo = deviceInfo
        postTimeoutTailSuffix = suffix
        // دستگاه بارکدخوان ثبت‌شده هرگز برای تایپ دستی استفاده نمی‌شود، بنابراین تا رسیدن Suffix، Prefix جدید
        // یا قطع اتصال محافظت می‌شود؛ اما دستگاه ثبت‌نشده دارای سقف زمانی کران‌دار است تا هرگز قفل دائمی نشود.
        postTimeoutTailExpiresAtMs = if (isRegisteredHardwareDevice(config, deviceInfo)) {
            Long.MAX_VALUE
        } else {
            now + TOTAL_SCAN_TIMEOUT_MS
        }
    }

    private fun matchesPostTimeoutTailGuard(
        event: KeyEvent,
        config: ExternalBarcodeConfig,
        now: Long
    ): Boolean {
        if (postTimeoutTailDeviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
        if (postTimeoutTailExpiresAtMs != Long.MAX_VALUE && now > postTimeoutTailExpiresAtMs) {
            clearPostTimeoutTailGuard()
            return false
        }
        if (event.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
        if (event.deviceId == postTimeoutTailDeviceId) return true
        if (isRegisteredHardwareDevice(config, postTimeoutTailDeviceInfo)) {
            val devInfo = deviceInfoResolver(event)
            if (matchesRegisteredDevice(config, devInfo)) return true
        }
        return false
    }

    private fun interruptActiveCapturePreserveTail(
        reason: ExternalScanFailureReason,
        previousSuffix: ExternalBarcodeSuffix = _uiStatus.value.config.suffix,
        reportToTestUi: Boolean = false
    ) {
        if (captureState == CaptureState.CAPTURING) {
            if (captureDeviceId != KeyCharacterMap.VIRTUAL_KEYBOARD) {
                transitionToSuppressingTail(
                    deviceId = captureDeviceId,
                    deviceInfo = captureDeviceInfo,
                    now = elapsedRealtimeProvider(),
                    reason = reason,
                    reportToTestUi = reportToTestUi,
                    countContextLeak = true,
                    expectedSuffix = previousSuffix,
                    armPostTimeoutGuard = !reportToTestUi
                )
            } else {
                clearBuffer(reason, reportToTestUi = reportToTestUi)
            }
        } else if (captureState == CaptureState.SUPPRESSING_TAIL) {
            // حفظ محافظت فریم ناقص در گذارهای متوالی (مثل ON_PAUSE -> ON_STOP یا تغییر تنظیمات)
            if (tailExpectedSuffix == null) {
                tailExpectedSuffix = previousSuffix
            }
        } else {
            testUnprefixedBuffer.setLength(0)
            testUnprefixedDeviceInfo = null
            testUnprefixedLastKeyMs = 0L
        }
    }

    private fun expireActiveCaptureOnTimeout(wasTest: Boolean) {
        val timedOutState = captureState
        val timedOutDeviceId = captureDeviceId
        val timedOutDeviceInfo = captureDeviceInfo
        val suffixForTail = tailExpectedSuffix ?: _uiStatus.value.config.suffix
        val reason = if (timedOutState == CaptureState.CAPTURING) {
            ExternalScanFailureReason.TIMEOUT
        } else {
            null
        }
        clearBuffer(reason = reason, reportToTestUi = wasTest)
        if (!wasTest && timedOutDeviceId != KeyCharacterMap.VIRTUAL_KEYBOARD && timedOutDeviceInfo?.isVirtual != true) {
            val config = _uiStatus.value.config
            if (timedOutState == CaptureState.CAPTURING || isRegisteredHardwareDevice(config, timedOutDeviceInfo)) {
                armPostTimeoutTailGuard(
                    deviceId = timedOutDeviceId,
                    deviceInfo = timedOutDeviceInfo,
                    suffix = suffixForTail,
                    now = elapsedRealtimeProvider()
                )
            }
        }
    }

    private fun transitionToSuppressingTail(
        deviceId: Int,
        deviceInfo: ExternalScanDeviceInfo?,
        now: Long,
        reason: ExternalScanFailureReason?,
        reportToTestUi: Boolean,
        partialContent: String = buffer.toString(),
        countContextLeak: Boolean = false,
        expectedSuffix: ExternalBarcodeSuffix = tailExpectedSuffix ?: _uiStatus.value.config.suffix,
        armPostTimeoutGuard: Boolean = !reportToTestUi
    ) {
        timeoutScheduler.cancel()
        buffer.setLength(0)
        captureState = CaptureState.SUPPRESSING_TAIL
        if (captureStartElapsedMs == 0L) {
            captureStartElapsedMs = now
        }
        lastKeyElapsedMs = now
        captureDeviceId = deviceId
        captureDeviceInfo = deviceInfo
        captureTargetDestination = ExternalScanDestination.NONE
        tailExpectedSuffix = expectedSuffix
        if (armPostTimeoutGuard) {
            armPostTimeoutTailGuard(
                deviceId = deviceId,
                deviceInfo = deviceInfo,
                suffix = expectedSuffix,
                now = now
            )
        }
        if (countContextLeak) {
            contextLeaksPreventedCounter.incrementAndGet()
        }
        if (reason != null) {
            scansRejectedCounter.incrementAndGet()
            if (reportToTestUi) {
                publishTestFailure(
                    barcode = partialContent,
                    prefixValid = true,
                    suffixValid = false,
                    deviceInfo = deviceInfo,
                    reason = reason
                )
            }
        }
        scheduleCaptureTimeout(INTER_KEY_TIMEOUT_MS)
    }

    private fun processKeyEventInternal(event: KeyEvent): Boolean {
        val config = _uiStatus.value.config
        val testActive = isTestListeningActive
        val keyCode = event.keyCode
        val action = event.action
        val now = elapsedRealtimeProvider()
        val currentRouting = routingContext

        // ۱. سیاست قطعی صفحه حساس (ورود PIN/رمز/قفل/بکاپ):
        //    - هر رویداد از دستگاه بارکدخوان ثبت‌شده (حتی بدون Prefix و حتی اگر قابلیت مستقیم خاموش باشد)
        //      مهار می‌شود تا بارکدخوان HID به فیلد رمز نشت نکند.
        //    - کلیدهای صفحه‌کلید عادی (ثبت‌نشده یا مجازی) بدون کوچک‌ترین مداخله عبور می‌کنند.
        if (currentRouting.isSensitiveContext && !testActive) {
            if (config.hasRegisteredDevice) {
                val devInfo = deviceInfoResolver(event)
                if (matchesRegisteredDevice(config, devInfo)) {
                    if (captureState == CaptureState.SUPPRESSING_TAIL &&
                        event.deviceId == captureDeviceId &&
                        action == KeyEvent.ACTION_DOWN &&
                        matchesAnyTailSuffix(config, keyCode)
                    ) {
                        lastConsumedSuffixKeyCode = keyCode
                        lastConsumedSuffixDeviceId = event.deviceId
                        lastConsumedSuffixElapsedMs = now
                        timeoutScheduler.cancel()
                        buffer.setLength(0)
                        captureState = CaptureState.IDLE
                        captureDeviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
                        captureDeviceInfo = null
                        captureStartElapsedMs = 0L
                        lastKeyElapsedMs = 0L
                        tailExpectedSuffix = null
                        clearPostTimeoutTailGuard()
                    } else if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        contextLeaksPreventedCounter.incrementAndGet()
                    }
                    return true
                }
            }
        }

        // ۱-ب. جذب امن ACTION_UP مربوط به Prefix یا Suffix قبلاً مصرف‌شده، پیش از مسیر سریع خاموشی/گذار،
        //      تا در گذارهای ON_PAUSE/ON_STOP/setEnabled(false)/تغییر تنظیمات هرگز به UI نشت نکند (HID-01 & HID-02).
        if (action == KeyEvent.ACTION_UP) {
            if (keyCode == lastConsumedSuffixKeyCode &&
                event.deviceId == lastConsumedSuffixDeviceId &&
                (now - lastConsumedSuffixElapsedMs) <= KEY_UP_ABSORB_WINDOW_MS
            ) {
                lastConsumedSuffixKeyCode = KeyEvent.KEYCODE_UNKNOWN
                lastConsumedSuffixDeviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
                return true
            }
            if (keyCode == lastConsumedPrefixKeyCode &&
                event.deviceId == lastConsumedPrefixDeviceId &&
                (now - lastConsumedPrefixElapsedMs) <= KEY_UP_ABSORB_WINDOW_MS
            ) {
                lastConsumedPrefixKeyCode = KeyEvent.KEYCODE_UNKNOWN
                lastConsumedPrefixDeviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
                return true
            }
        }

        // ۲. مسیر سریع O(1): اگر قابلیت خاموش است، تست باز نیست، صفحه حساس نیست، فریمی باز نیست و گارد Timeout فعال نیست
        if (!config.enabled &&
            !testActive &&
            !currentRouting.isSensitiveContext &&
            captureState == CaptureState.IDLE &&
            !hasPostTimeoutTailGuard()
        ) {
            return false
        }
        if (!config.enabled &&
            !testActive &&
            currentRouting.isSensitiveContext &&
            captureState == CaptureState.IDLE &&
            !hasPostTimeoutTailGuard() &&
            keyCode != config.prefix.keyCode
        ) {
            return false
        }

        // ۳. کلیدهای سیستمی/ناوبری همیشه به سیستم تحویل داده می‌شوند.
        //    اگر Back/Escape در میانه فریم سخت‌افزاری فشرده شود، بافر پاک شده و باقیمانده همان فریم
        //    در SUPPRESSING_TAIL مهار می‌شود تا به صفحه قبلی نشت نکند.
        if (isSystemPassThroughKey(keyCode)) {
            if (captureState == CaptureState.CAPTURING &&
                (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE)
            ) {
                interruptActiveCapturePreserveTail(
                    reason = ExternalScanFailureReason.CONTEXT_CHANGED,
                    reportToTestUi = false
                )
            }
            return false
        }

        // ۳-ب. ایزوله‌سازی کامل دستگاه‌ها (HID-01) و بررسی Timeout پیش از مصرف هرگونه KeyUp/Repeat/Multiple/Modifier:
        if (captureState != CaptureState.IDLE) {
            val sameDevice = isActiveCaptureDevice(event)
            val interGap = if (lastKeyElapsedMs > 0L) now - lastKeyElapsedMs else 0L
            val totalElapsed = if (captureStartElapsedMs > 0L) now - captureStartElapsedMs else 0L

            if (!sameDevice) {
                // اگر فریم دستگاه اول قبلاً منقضی شده بود، منقضی شود اما گارد پس از Timeout برای دستگاه اول حفظ شود؛
                // در هر صورت کلید دستگاه دوم هرگز مصرف نمی‌شود و فریم دستگاه اول را بازنویسی نمی‌کند.
                if (lastKeyElapsedMs > 0L && (interGap > INTER_KEY_TIMEOUT_MS || totalElapsed > TOTAL_SCAN_TIMEOUT_MS)) {
                    val wasTest = captureTargetDestination == ExternalScanDestination.SETTINGS_TEST
                    expireActiveCaptureOnTimeout(wasTest = wasTest)
                } else {
                    return false
                }
            } else if (lastKeyElapsedMs > 0L) {
                val wasTest = captureTargetDestination == ExternalScanDestination.SETTINGS_TEST
                val canStartNew = canAcceptNewPrefixedScan(config, currentRouting, testActive)
                if (totalElapsed > TOTAL_SCAN_TIMEOUT_MS) {
                    // HID-02: انقضای سقف کل اسکن در میانه ارسال همان دستگاه
                    if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && keyCode == config.prefix.keyCode && canStartNew) {
                        clearBuffer(
                            reason = if (captureState == CaptureState.CAPTURING) ExternalScanFailureReason.TIMEOUT else null,
                            reportToTestUi = wasTest
                        )
                        clearPostTimeoutTailGuard()
                    } else if (action == KeyEvent.ACTION_DOWN && matchesAnyTailSuffix(config, keyCode)) {
                        lastConsumedSuffixKeyCode = keyCode
                        lastConsumedSuffixDeviceId = event.deviceId
                        lastConsumedSuffixElapsedMs = now
                        clearBuffer(
                            reason = if (captureState == CaptureState.CAPTURING) ExternalScanFailureReason.TIMEOUT else null,
                            reportToTestUi = wasTest
                        )
                        clearPostTimeoutTailGuard()
                        return true
                    } else {
                        if (captureState == CaptureState.CAPTURING) {
                            transitionToSuppressingTail(
                                deviceId = captureDeviceId,
                                deviceInfo = captureDeviceInfo,
                                now = now,
                                reason = ExternalScanFailureReason.TIMEOUT,
                                reportToTestUi = wasTest,
                                countContextLeak = !wasTest,
                                armPostTimeoutGuard = !wasTest
                            )
                        } else {
                            lastKeyElapsedMs = now
                            scheduleCaptureTimeout(INTER_KEY_TIMEOUT_MS)
                        }
                        return true
                    }
                } else if (interGap > INTER_KEY_TIMEOUT_MS) {
                    // HID-02: تشخیص Timeout بین کلیدها (حتی اگر Callback زمان‌بندی‌شده هنوز اجرا نشده باشد)
                    if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && keyCode == config.prefix.keyCode && canStartNew) {
                        // فریم قبلی منقضی شده و اسکن معتبر جدیدی با Prefix آغاز شده است -> خروج تمیز و شروع فریم جدید
                        clearBuffer(
                            reason = if (captureState == CaptureState.CAPTURING) ExternalScanFailureReason.TIMEOUT else null,
                            reportToTestUi = wasTest
                        )
                        clearPostTimeoutTailGuard()
                    } else if (action == KeyEvent.ACTION_DOWN && matchesAnyTailSuffix(config, keyCode)) {
                        // Suffix دیررس فریم منقضی‌شده -> جذب و بازیابی ایمن به IDLE
                        lastConsumedSuffixKeyCode = keyCode
                        lastConsumedSuffixDeviceId = event.deviceId
                        lastConsumedSuffixElapsedMs = now
                        if (!wasTest) {
                            contextLeaksPreventedCounter.incrementAndGet()
                        }
                        clearBuffer(
                            reason = if (captureState == CaptureState.CAPTURING) ExternalScanFailureReason.TIMEOUT else null,
                            reportToTestUi = wasTest
                        )
                        clearPostTimeoutTailGuard()
                        return true
                    } else {
                        // کاراکتر/رویداد باقی‌مانده همان فریم منقضی‌شده -> ورود به SUPPRESSING_TAIL بدون نشت به TextField
                        if (captureState == CaptureState.CAPTURING) {
                            transitionToSuppressingTail(
                                deviceId = captureDeviceId,
                                deviceInfo = captureDeviceInfo,
                                now = now,
                                reason = ExternalScanFailureReason.TIMEOUT,
                                reportToTestUi = wasTest,
                                countContextLeak = !wasTest,
                                armPostTimeoutGuard = !wasTest
                            )
                        } else {
                            lastKeyElapsedMs = now
                            if (!wasTest && action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                                contextLeaksPreventedCounter.incrementAndGet()
                            }
                            scheduleCaptureTimeout(INTER_KEY_TIMEOUT_MS)
                        }
                        return true
                    }
                }
            }
        }

        // ۳-ج. گارد پس از Timeout (فقط در حالت IDLE، فقط برای دستگاه مالک فریم ناقص، خارج از حالت تست و دوربین):
        //      اگر پس از Timeout در CAPTURING یا SUPPRESSING_TAIL ادامه دیررس همان اسکن برسد، مهار می‌شود؛
        //      اما Suffix آن را خاتمه می‌دهد و Prefix جدید (در صورت مجاز بودن مقصد) بلافاصله اسکن معتبر بعدی را آغاز می‌کند.
        if (captureState == CaptureState.IDLE &&
            !testActive &&
            currentRouting.blockReason != ExternalBarcodeBlockReason.CAMERA_SCANNER_OPEN &&
            matchesPostTimeoutTailGuard(event, config, now)
        ) {
            val canStartNew = canAcceptNewPrefixedScan(config, currentRouting, testActive)
            if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && keyCode == config.prefix.keyCode && canStartNew) {
                // اسکن معتبر جدید با Prefix -> پاک‌سازی گارد و ورود مستقیم به مرحله ۸
                clearPostTimeoutTailGuard()
            } else if (action == KeyEvent.ACTION_DOWN && matchesAnyTailSuffix(config, keyCode)) {
                lastConsumedSuffixKeyCode = keyCode
                lastConsumedSuffixDeviceId = event.deviceId
                lastConsumedSuffixElapsedMs = now
                contextLeaksPreventedCounter.incrementAndGet()
                clearPostTimeoutTailGuard()
                return true
            } else if (action == KeyEvent.ACTION_UP) {
                return true
            } else {
                val guardDevInfo = postTimeoutTailDeviceInfo ?: deviceInfoResolver(event)
                val guardSuffix = postTimeoutTailSuffix ?: config.suffix
                if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && keyCode == config.prefix.keyCode) {
                    lastConsumedPrefixKeyCode = keyCode
                    lastConsumedPrefixDeviceId = event.deviceId
                    lastConsumedPrefixElapsedMs = now
                }
                transitionToSuppressingTail(
                    deviceId = event.deviceId,
                    deviceInfo = guardDevInfo,
                    now = now,
                    reason = null,
                    reportToTestUi = false,
                    partialContent = "",
                    countContextLeak = true,
                    expectedSuffix = guardSuffix,
                    armPostTimeoutGuard = true
                )
                return true
            }
        }

        // ۴. مصرف امن ACTION_UP فقط برای همان deviceId فعال (HID-01)
        if (action == KeyEvent.ACTION_UP) {
            return isActiveCaptureDevice(event)
        }

        // ۵. KeyRepeat (repeatCount > 0): فقط برای همان دستگاه فعال در حال اسکن مصرف می‌شود (HID-01)
        if (action == KeyEvent.ACTION_DOWN && event.repeatCount > 0) {
            return isActiveCaptureDevice(event)
        }

        // ۶. ACTION_MULTIPLE: فقط برای همان دستگاه فعال در میانه فریم پردازش/مصرف می‌شود (HID-01)
        if (action == KeyEvent.ACTION_MULTIPLE) {
            if (!isActiveCaptureDevice(event)) {
                return false
            }
            if (captureState == CaptureState.SUPPRESSING_TAIL) {
                lastKeyElapsedMs = now
                scheduleCaptureTimeout(INTER_KEY_TIMEOUT_MS)
                return true
            }
            if (captureState == CaptureState.CAPTURING) {
                @Suppress("DEPRECATION")
                val chars = event.characters
                if (!chars.isNullOrEmpty()) {
                    for (ch in chars) {
                        if (!appendCapturedChar(ch, now)) {
                            return true
                        }
                    }
                }
                return true
            }
            return false
        }

        if (action != KeyEvent.ACTION_DOWN) {
            return isActiveCaptureDevice(event)
        }

        // ۷. حالت مهار باقیمانده اسکن (فقط برای همان captureDeviceId)
        if (captureState == CaptureState.SUPPRESSING_TAIL) {
            if (!isActiveCaptureDevice(event)) {
                return false
            }
            val canStartNew = canAcceptNewPrefixedScan(config, currentRouting, testActive)
            // دریافت Prefix جدید در حین SUPPRESSING_TAIL (هنگامی که اسکن مجاز است): خروج تمیز تا اسکن معتبر جدید گیر نکند
            if (keyCode == config.prefix.keyCode && event.repeatCount == 0 && canStartNew) {
                clearBuffer(reason = null, reportToTestUi = false)
                clearPostTimeoutTailGuard()
            } else {
                if (keyCode == config.prefix.keyCode && event.repeatCount == 0) {
                    lastConsumedPrefixKeyCode = keyCode
                    lastConsumedPrefixDeviceId = event.deviceId
                    lastConsumedPrefixElapsedMs = now
                }
                lastKeyElapsedMs = now
                if (matchesAnyTailSuffix(config, keyCode)) {
                    lastConsumedSuffixKeyCode = keyCode
                    lastConsumedSuffixDeviceId = event.deviceId
                    lastConsumedSuffixElapsedMs = now
                    clearBuffer(reason = null, reportToTestUi = false)
                    clearPostTimeoutTailGuard()
                    return true
                }
                scheduleCaptureTimeout(INTER_KEY_TIMEOUT_MS)
                return true
            }
        }

        // ۸. تشخیص شروع اسکن معتبر با کلید Prefix پیکربندی‌شده
        if (keyCode == config.prefix.keyCode) {
            // اگر فریم دیگری از دستگاه اول در حال دریافت است، هرگز آن را بازنویسی نکن
            if (captureState != CaptureState.IDLE && !isActiveCaptureDevice(event)) {
                return false
            }
            val deviceInfo = deviceInfoResolver(event)

            // در مسیر عملیاتی (خارج از محیط تست)، رویداد Virtual Keyboard هرگز نباید فریم اسکنر را آغاز کند
            if (!testActive && (event.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD || deviceInfo?.isVirtual == true)) {
                return false
            }

            lastConsumedPrefixKeyCode = keyCode
            lastConsumedPrefixDeviceId = event.deviceId
            lastConsumedPrefixElapsedMs = now

            // اگر تست تنظیمات فعال است، فریم فقط برای آزمایش و بدون هیچ عملیات مالی دریافت می‌شود
            if (testActive) {
                startCaptureSession(
                    destination = ExternalScanDestination.SETTINGS_TEST,
                    deviceId = event.deviceId,
                    deviceInfo = deviceInfo,
                    now = now
                )
                return true
            }

            // اگر صفحه حساس است (PIN / قفل / احراز هویت / بکاپ / ...) یا مقصد مجاز نیست:
            val canProcessDirect = isActivityForeground &&
                config.isArmed &&
                currentRouting.destination != ExternalScanDestination.NONE &&
                currentRouting.blockReason == ExternalBarcodeBlockReason.ALLOWED

            if (!canProcessDirect) {
                if (currentRouting.isSensitiveContext || config.isArmed) {
                    transitionToSuppressingTail(
                        deviceId = event.deviceId,
                        deviceInfo = deviceInfo,
                        now = now,
                        reason = ExternalScanFailureReason.CONTEXT_CHANGED,
                        reportToTestUi = false,
                        partialContent = "",
                        countContextLeak = true
                    )
                    return true
                }
                return false
            }

            // بررسی دستگاه ثبت‌شده (در صورت فعال بودن قفل دستگاه ثبت‌شده)
            if (config.requireRegisteredDevice && config.hasRegisteredDevice && !matchesRegisteredDevice(config, deviceInfo)) {
                transitionToSuppressingTail(
                    deviceId = event.deviceId,
                    deviceInfo = deviceInfo,
                    now = now,
                    reason = ExternalScanFailureReason.UNREGISTERED_DEVICE,
                    reportToTestUi = false,
                    partialContent = "",
                    countContextLeak = true
                )
                return true
            }

            startCaptureSession(
                destination = currentRouting.destination,
                deviceId = event.deviceId,
                deviceInfo = deviceInfo,
                now = now
            )
            return true
        }

        // ۹. اگر در حال دریافت فریم پس از Prefix هستیم (تا اینجا isActiveCaptureDevice(event) قطعی است):
        if (captureState == CaptureState.CAPTURING) {
            if (!isActiveCaptureDevice(event)) {
                return false
            }

            // کلیدهای Modifier مانند Shift/CapsLock در میانه اسکن صرفاً برای همان دستگاه مصرف می‌شوند
            if (KeyEvent.isModifierKey(keyCode)) {
                lastKeyElapsedMs = now
                scheduleCaptureTimeout(INTER_KEY_TIMEOUT_MS)
                return true
            }

            // پایان اسکن با Suffix معتبر
            if (config.suffix.matches(keyCode)) {
                lastConsumedSuffixKeyCode = keyCode
                lastConsumedSuffixDeviceId = event.deviceId
                lastConsumedSuffixElapsedMs = now
                completeCaptureSession(now)
                return true
            }

            // استخراج کاراکتر واقعی با حفظ حروف بزرگ/کوچک، صفرهای ابتدایی و علائم معتبر
            val ch = extractPrintableAsciiChar(event)
            if (ch == null) {
                val wasTest = captureTargetDestination == ExternalScanDestination.SETTINGS_TEST
                transitionToSuppressingTail(
                    deviceId = captureDeviceId,
                    deviceInfo = captureDeviceInfo,
                    now = now,
                    reason = ExternalScanFailureReason.INVALID_CHARACTERS,
                    reportToTestUi = wasTest,
                    partialContent = buffer.toString(),
                    countContextLeak = !wasTest
                )
                return true
            }

            appendCapturedChar(ch, now)
            return true
        }

        // ۱۰. حالت IDLE: اگر فقط در محیط تست تنظیمات هستیم، ورودی بدون Prefix را صرفاً برای راهنمایی کاربر رصد کن
        // بدون اینکه هیچ کلیدی از صفحه‌کلید عادی بلعیده شود!
        if (testActive) {
            observeUnprefixedTestInput(event, config, now)
        }

        // سیاست صریح برای حالت IDLE در صفحات غیرحساس:
        // هیچ کلید بدون Prefix (حتی از کیبورد عادی یا ورودی دستی در مودال اسکن) مصرف نمی‌شود.
        return false
    }

    private fun startCaptureSession(
        destination: ExternalScanDestination,
        deviceId: Int,
        deviceInfo: ExternalScanDeviceInfo?,
        now: Long
    ) {
        timeoutScheduler.cancel()
        buffer.setLength(0)
        testUnprefixedBuffer.setLength(0)
        captureState = CaptureState.CAPTURING
        captureStartElapsedMs = now
        lastKeyElapsedMs = now
        captureDeviceId = deviceId
        captureDeviceInfo = deviceInfo
        captureTargetDestination = destination
        scheduleCaptureTimeout(INTER_KEY_TIMEOUT_MS)
    }

    private fun appendCapturedChar(ch: Char, now: Long): Boolean {
        if (!isValidBarcodeCharacter(ch)) {
            val wasTest = captureTargetDestination == ExternalScanDestination.SETTINGS_TEST
            // HID-02: به جای بازگشت به IDLE و نشت ادامه بارکد به فیلد مالی، وارد SUPPRESSING_TAIL می‌شویم
            transitionToSuppressingTail(
                deviceId = captureDeviceId,
                deviceInfo = captureDeviceInfo,
                now = now,
                reason = ExternalScanFailureReason.INVALID_CHARACTERS,
                reportToTestUi = wasTest,
                partialContent = buffer.toString(),
                countContextLeak = !wasTest
            )
            return false
        }
        if (buffer.length >= MAX_BARCODE_LENGTH) {
            val wasTest = captureTargetDestination == ExternalScanDestination.SETTINGS_TEST
            transitionToSuppressingTail(
                deviceId = captureDeviceId,
                deviceInfo = captureDeviceInfo,
                now = now,
                reason = ExternalScanFailureReason.TOO_LONG,
                reportToTestUi = wasTest,
                partialContent = buffer.toString(),
                countContextLeak = !wasTest
            )
            return false
        }
        buffer.append(ch)
        lastKeyElapsedMs = now
        scheduleCaptureTimeout(INTER_KEY_TIMEOUT_MS)
        return true
    }

    private fun completeCaptureSession(now: Long) {
        val raw = buffer.toString().trim()
        val destination = captureTargetDestination
        val devInfo = captureDeviceInfo

        timeoutScheduler.cancel()
        buffer.setLength(0)
        captureState = CaptureState.IDLE
        captureStartElapsedMs = 0L
        lastKeyElapsedMs = 0L
        captureDeviceId = KeyCharacterMap.VIRTUAL_KEYBOARD
        captureDeviceInfo = null
        captureTargetDestination = ExternalScanDestination.NONE
        tailExpectedSuffix = null
        clearPostTimeoutTailGuard()

        // اعتبارسنجی طول (حفظ کامل صفرهای ابتدایی و حروف/علائم)
        if (raw.length < MIN_BARCODE_LENGTH) {
            scansRejectedCounter.incrementAndGet()
            if (destination == ExternalScanDestination.SETTINGS_TEST) {
                publishTestFailure(
                    barcode = raw,
                    prefixValid = true,
                    suffixValid = true,
                    deviceInfo = devInfo,
                    reason = ExternalScanFailureReason.TOO_SHORT
                )
            }
            return
        }
        if (raw.length > MAX_BARCODE_LENGTH) {
            scansRejectedCounter.incrementAndGet()
            if (destination == ExternalScanDestination.SETTINGS_TEST) {
                publishTestFailure(
                    barcode = raw,
                    prefixValid = true,
                    suffixValid = true,
                    deviceInfo = devInfo,
                    reason = ExternalScanFailureReason.TOO_LONG
                )
            }
            return
        }

        // محیط آزمایشی تنظیمات: تفکیک آزمون ساختار Prefix/Suffix از ثبت معتبر دستگاه سخت‌افزاری (HID-05)
        if (destination == ExternalScanDestination.SETTINGS_TEST) {
            val currentConfig = _uiStatus.value.config
            val hasValidHardwareIdentity = devInfo != null &&
                !devInfo.isVirtual &&
                (!devInfo.descriptor.isNullOrBlank() ||
                    (devInfo.vendorId > 0 && devInfo.productId > 0 && !devInfo.name.isNullOrBlank()))

            if (!hasValidHardwareIdentity) {
                scansRejectedCounter.incrementAndGet()
                publishTestFailure(
                    barcode = raw,
                    prefixValid = true,
                    suffixValid = true,
                    deviceInfo = devInfo,
                    reason = ExternalScanFailureReason.VIRTUAL_OR_UNKNOWN_DEVICE
                )
                return
            }

            val isIdentityChanged = currentConfig.hasRegisteredDevice &&
                !matchesRegisteredDevice(currentConfig, devInfo)

            val updatedConfig = currentConfig.copy(
                isVerified = true,
                registeredDeviceDescriptor = devInfo?.descriptor?.takeIf { it.isNotBlank() },
                registeredDeviceName = devInfo?.name?.takeIf { it.isNotBlank() },
                registeredVendorId = devInfo?.vendorId ?: 0,
                registeredProductId = devInfo?.productId ?: 0,
                requireRegisteredDevice = true
            )
            persistAndPublishConfig(updatedConfig)
            scansAcceptedCounter.incrementAndGet()
            val deviceLabel = devInfo?.name?.takeIf { it.isNotBlank() } ?: "دستگاه HID شناسایی‌شده"
            val guidance = if (isIdentityChanged) {
                "هویت دستگاه ورودی تغییر کرده بود؛ بارکدخوان جدید ($deviceLabel) با پیشوند ${updatedConfig.prefix.shortLabel} و پسوند ${updatedConfig.suffix.shortLabel} مجدداً تأیید و ثبت شد و قفل دستگاه ثبت‌شده فعال است."
            } else {
                "دریافت مستقیم با پیشوند ${updatedConfig.prefix.shortLabel} و پسوند ${updatedConfig.suffix.shortLabel} روی دستگاه $deviceLabel تأیید و ثبت شد. قفل دستگاه ثبت‌شده به‌صورت پیش‌فرض فعال است."
            }
            _uiStatus.update {
                it.copy(
                    lastTestResult = ExternalScanTestResult(
                        barcode = raw,
                        success = true,
                        prefixValid = true,
                        suffixValid = true,
                        isHardwareDeviceRegistered = true,
                        deviceName = deviceLabel,
                        deviceDescriptor = devInfo?.descriptor,
                        vendorId = devInfo?.vendorId ?: 0,
                        productId = devInfo?.productId ?: 0,
                        failureReason = null,
                        guidanceMessage = guidance
                    )
                )
            }
            return
        }

        // بررسی نهایی سازگاری Context در لحظه تحویل
        val currentRouting = routingContext
        if (!isActivityForeground ||
            !_uiStatus.value.config.isArmed ||
            currentRouting.destination != destination ||
            currentRouting.blockReason != ExternalBarcodeBlockReason.ALLOWED
        ) {
            scansRejectedCounter.incrementAndGet()
            contextLeaksPreventedCounter.incrementAndGet()
            return
        }

        // جلوگیری از دریافت تکراری یک رویداد سخت‌افزاری (کمتر از ۱۸۰ms)
        // اما اسکن عمدی مجدد همان بارکد پس از ۱۸۰ms آزاد و مجاز است
        if (lastAcceptedBarcode == raw &&
            lastAcceptedDestination == destination &&
            (now - lastAcceptedElapsedMs) < DUPLICATE_HARDWARE_DEBOUNCE_MS
        ) {
            hardwareDuplicatesBlockedCounter.incrementAndGet()
            return
        }

        lastAcceptedBarcode = raw
        lastAcceptedDestination = destination
        lastAcceptedElapsedMs = now
        scansAcceptedCounter.incrementAndGet()

        val seq = scanSequenceCounter.incrementAndGet()
        activeScanCallback(
            ExternalBarcodeScanEvent(
                barcode = raw,
                destination = destination,
                deviceName = devInfo?.name,
                receivedAtElapsedMs = now,
                sequenceId = seq
            )
        )
    }

    private fun observeUnprefixedTestInput(
        event: KeyEvent,
        config: ExternalBarcodeConfig,
        now: Long
    ) {
        val keyCode = event.keyCode
        if (KeyEvent.isModifierKey(keyCode)) return

        if (testUnprefixedLastKeyMs > 0L && (now - testUnprefixedLastKeyMs) > INTER_KEY_TIMEOUT_MS) {
            testUnprefixedBuffer.setLength(0)
            testUnprefixedDeviceInfo = null
        }

        if (config.suffix.matches(keyCode)) {
            val captured = testUnprefixedBuffer.toString().trim()
            val dev = testUnprefixedDeviceInfo ?: deviceInfoResolver(event)
            testUnprefixedBuffer.setLength(0)
            testUnprefixedDeviceInfo = null
            testUnprefixedLastKeyMs = 0L
            if (captured.length >= MIN_BARCODE_LENGTH) {
                scansRejectedCounter.incrementAndGet()
                publishTestFailure(
                    barcode = captured,
                    prefixValid = false,
                    suffixValid = true,
                    deviceInfo = dev,
                    reason = ExternalScanFailureReason.MISSING_PREFIX
                )
            }
            return
        }

        val ch = extractPrintableAsciiChar(event)
        if (ch != null && isValidBarcodeCharacter(ch) && testUnprefixedBuffer.length < MAX_BARCODE_LENGTH) {
            if (testUnprefixedBuffer.isEmpty()) {
                testUnprefixedDeviceInfo = deviceInfoResolver(event)
            }
            testUnprefixedBuffer.append(ch)
            testUnprefixedLastKeyMs = now
        } else {
            testUnprefixedBuffer.setLength(0)
            testUnprefixedDeviceInfo = null
            testUnprefixedLastKeyMs = 0L
        }
    }

    private fun publishTestFailure(
        barcode: String,
        prefixValid: Boolean,
        suffixValid: Boolean,
        deviceInfo: ExternalScanDeviceInfo?,
        reason: ExternalScanFailureReason
    ) {
        val config = _uiStatus.value.config
        val guidance = when (reason) {
            ExternalScanFailureReason.MISSING_PREFIX ->
                "بارکد بدون پیشوند ${config.prefix.shortLabel} دریافت شد. لطفاً در دفترچه رسمی بارکدخوان خود، پیشوند ${config.prefix.shortLabel} را فعال کنید تا اسکن از تایپ عادی تفکیک شود."
            ExternalScanFailureReason.MISSING_SUFFIX,
            ExternalScanFailureReason.TIMEOUT ->
                "پایان بارکد با پسوند ${config.suffix.shortLabel} دریافت نشد یا انتقال نیمه‌کاره ماند. لطفاً پسوند ${config.suffix.shortLabel} را در تنظیمات بارکدخوان فعال نمایید."
            ExternalScanFailureReason.TOO_SHORT ->
                "طول بارکد دریافتی بسیار کوتاه است (حداقل ۲ کاراکتر معتبر)."
            ExternalScanFailureReason.TOO_LONG ->
                "طول ورودی از سقف مجاز ($MAX_BARCODE_LENGTH کاراکتر) بیشتر شد و برای ایمنی متوقف گردید."
            ExternalScanFailureReason.INVALID_CHARACTERS ->
                "کاراکتر نامعتبر در ورودی بارکد مشاهده شد. لطفاً زبان خروجی بارکدخوان را روی English (US) قرار دهید."
            ExternalScanFailureReason.UNREGISTERED_DEVICE ->
                "ورودی از دستگاهی غیر از بارکدخوان ثبت‌شده ارسال شد."
            ExternalScanFailureReason.VIRTUAL_OR_UNKNOWN_DEVICE ->
                "ساختار پیشوند (${config.prefix.shortLabel}) و پسوند (${config.suffix.shortLabel}) معتبر بود، اما دستگاه سخت‌افزاری خارجی معتبری شناسایی نشد (ورودی مجازی یا فاقد شناسه InputDevice). برای ثبت و مسلح کردن اسکن مستقیم، اسکن را با بارکدخوان فیزیکی انجام دهید."
            ExternalScanFailureReason.DEVICE_DISCONNECTED ->
                "اتصال بارکدخوان در میانه اسکن قطع شد. لطفاً اتصال بلوتوث/USB را بررسی کنید."
            ExternalScanFailureReason.CONTEXT_CHANGED,
            ExternalScanFailureReason.DUPLICATE_HARDWARE_BURST ->
                "اسکن لغو شد؛ لطفاً مجدداً بارکد را اسکن کنید."
        }
        _uiStatus.update {
            it.copy(
                lastTestResult = ExternalScanTestResult(
                    barcode = barcode,
                    success = false,
                    prefixValid = prefixValid,
                    suffixValid = suffixValid,
                    isHardwareDeviceRegistered = false,
                    deviceName = deviceInfo?.name,
                    deviceDescriptor = deviceInfo?.descriptor,
                    vendorId = deviceInfo?.vendorId ?: 0,
                    productId = deviceInfo?.productId ?: 0,
                    failureReason = reason,
                    guidanceMessage = guidance
                )
            )
        }
    }

    private fun scheduleCaptureTimeout(delayMs: Long) {
        timeoutScheduler.schedule(delayMs) {
            if (captureState != CaptureState.IDLE) {
                val wasTest = captureTargetDestination == ExternalScanDestination.SETTINGS_TEST
                expireActiveCaptureOnTimeout(wasTest = wasTest)
            }
        }
    }

    private fun persistAndPublishConfig(config: ExternalBarcodeConfig) {
        ExternalBarcodePreferences.saveConfig(appContext, config)
        _uiStatus.update { it.copy(config = config) }
        onStateChanged()
    }

    private fun syncInputDeviceListenerRegistration() {
        val shouldListen = isActivityForeground && (_uiStatus.value.config.enabled || isTestListeningActive)
        if (shouldListen && !isInputListenerRegistered) {
            try {
                val im = appContext.getSystemService(Context.INPUT_SERVICE) as? InputManager
                im?.registerInputDeviceListener(inputDeviceListener, Handler(Looper.getMainLooper()))
                isInputListenerRegistered = im != null
            } catch (_: Exception) {
                isInputListenerRegistered = false
            }
        } else if (!shouldListen && isInputListenerRegistered) {
            unregisterInputDeviceListener()
        }
    }

    private fun unregisterInputDeviceListener() {
        if (!isInputListenerRegistered) return
        try {
            val im = appContext.getSystemService(Context.INPUT_SERVICE) as? InputManager
            im?.unregisterInputDeviceListener(inputDeviceListener)
        } catch (_: Exception) {
            // Safe ignore on teardown
        } finally {
            isInputListenerRegistered = false
        }
    }

    companion object {
        const val MIN_BARCODE_LENGTH = 2
        const val MAX_BARCODE_LENGTH = 64
        const val INTER_KEY_TIMEOUT_MS = 450L
        const val TOTAL_SCAN_TIMEOUT_MS = 2500L
        const val DUPLICATE_HARDWARE_DEBOUNCE_MS = 180L
        private const val KEY_UP_ABSORB_WINDOW_MS = 350L

        /**
         * تطبیق سخت‌گیرانه دستگاه ورودی با دستگاه ثبت‌شده (HID-05):
         * - اگر Descriptor ثبت شده باشد، فقط تطابق دقیق Descriptor پذیرفته می‌شود و VID/PID هرگز جایگزین آن نمی‌گردد.
         * - تطابق VID+PID+Name فقط به‌عنوان راهکار پشتیبان زمانی استفاده می‌شود که سیستم اندروید Descriptor ارائه نداده باشد.
         * - HID دارای احراز هویت رمزنگاری‌شده سخت‌افزاری نیست و این تطبیق صرفاً بر پایه InputDevice اندروید است.
         */
        fun matchesRegisteredDevice(
            config: ExternalBarcodeConfig,
            device: ExternalScanDeviceInfo?
        ): Boolean {
            if (!config.hasRegisteredDevice) return true
            if (device == null || device.isVirtual) return false
            if (!config.registeredDeviceDescriptor.isNullOrBlank()) {
                return !device.descriptor.isNullOrBlank() &&
                    config.registeredDeviceDescriptor == device.descriptor
            }
            if (config.registeredVendorId > 0 && config.registeredProductId > 0 &&
                device.descriptor.isNullOrBlank() &&
                device.vendorId == config.registeredVendorId &&
                device.productId == config.registeredProductId &&
                (config.registeredDeviceName.isNullOrBlank() || device.name == config.registeredDeviceName)
            ) {
                return true
            }
            return false
        }

        /**
         * بررسی معتبر بودن کاراکتر بارکد (حروف، اعداد، علائم رایج Code128/QR و حفظ صفرهای ابتدایی).
         */
        fun isValidBarcodeCharacter(ch: Char): Boolean {
            return ch in ' '..'~' && !ch.isISOControl()
        }

        private fun isSystemPassThroughKey(keyCode: Int): Boolean = when (keyCode) {
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_ESCAPE -> true
            else -> false
        }

        fun resolveInputDeviceInfo(event: KeyEvent): ExternalScanDeviceInfo? {
            val device: InputDevice? = try {
                event.device ?: if (event.deviceId >= 0) InputDevice.getDevice(event.deviceId) else null
            } catch (_: Exception) {
                null
            }
            if (device == null) {
                return if (event.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) {
                    ExternalScanDeviceInfo(
                        deviceId = event.deviceId,
                        name = "Virtual Keyboard",
                        isVirtual = true,
                        isExternal = false
                    )
                } else {
                    null
                }
            }
            val isExternalFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                device.isExternal
            } else {
                !device.isVirtual
            }
            return ExternalScanDeviceInfo(
                deviceId = device.id,
                name = device.name,
                descriptor = device.descriptor,
                vendorId = device.vendorId,
                productId = device.productId,
                isVirtual = device.isVirtual,
                isExternal = isExternalFlag
            )
        }

        /**
         * استخراج کاراکتر ASCII چاپ‌شدنی از KeyEvent با پشتیبانی کامل از Shift و Numpad.
         */
        fun extractPrintableAsciiChar(event: KeyEvent): Char? {
            val unicode = try {
                event.getUnicodeChar(event.metaState)
            } catch (_: Exception) {
                0
            }
            if (unicode in 0x20..0x7E) {
                return unicode.toChar()
            }
            val shifted = event.isShiftPressed
            return when (event.keyCode) {
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                    val digit = event.keyCode - KeyEvent.KEYCODE_0
                    if (!shifted) ('0'.code + digit).toChar() else shiftedDigitSymbol(digit)
                }
                in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 ->
                    ('0'.code + (event.keyCode - KeyEvent.KEYCODE_NUMPAD_0)).toChar()
                in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> {
                    val base = if (shifted || event.isCapsLockOn) 'A' else 'a'
                    (base.code + (event.keyCode - KeyEvent.KEYCODE_A)).toChar()
                }
                KeyEvent.KEYCODE_MINUS -> if (shifted) '_' else '-'
                KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> '-'
                KeyEvent.KEYCODE_EQUALS -> if (shifted) '+' else '='
                KeyEvent.KEYCODE_NUMPAD_ADD -> '+'
                KeyEvent.KEYCODE_PERIOD, KeyEvent.KEYCODE_NUMPAD_DOT -> '.'
                KeyEvent.KEYCODE_SLASH, KeyEvent.KEYCODE_NUMPAD_DIVIDE -> '/'
                KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> '*'
                KeyEvent.KEYCODE_POUND -> '#'
                KeyEvent.KEYCODE_PLUS -> '+'
                KeyEvent.KEYCODE_SEMICOLON -> if (shifted) ':' else ';'
                KeyEvent.KEYCODE_COMMA -> ','
                KeyEvent.KEYCODE_SPACE -> ' '
                else -> null
            }
        }

        private fun shiftedDigitSymbol(digit: Int): Char = when (digit) {
            1 -> '!'
            2 -> '@'
            3 -> '#'
            4 -> '$'
            5 -> '%'
            6 -> '^'
            7 -> '&'
            8 -> '*'
            9 -> '('
            else -> ')'
        }

        /**
         * تابع خالص و کاملاً قابل‌تست برای تعیین مقصد مجاز اسکن مستقیم در هر لحظه.
         */
        fun resolveRoutingContext(
            config: ExternalBarcodeConfig,
            isStartupReady: Boolean,
            isForeground: Boolean,
            isTestListening: Boolean,
            isSensitiveContext: Boolean,
            isCameraScannerOpen: Boolean,
            isFinancialOperationInFlight: Boolean,
            isBackupOrRestoreActive: Boolean,
            isHomeVisibleWithoutSheets: Boolean,
            isSellerMode: Boolean,
            isSellInvoiceMode: Boolean,
            isInventoryLookupReady: Boolean,
            isStocktakingReady: Boolean
        ): ExternalBarcodeRoutingContext {
            if (isSensitiveContext) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.SENSITIVE_CONTEXT,
                    isSensitiveContext = true
                )
            }
            if (isTestListening && isForeground) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.SETTINGS_TEST,
                    blockReason = ExternalBarcodeBlockReason.ALLOWED,
                    isSensitiveContext = false
                )
            }
            if (!isForeground) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.NOT_FOREGROUND,
                    isSensitiveContext = false
                )
            }
            if (!isStartupReady) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.STARTUP_NOT_READY,
                    isSensitiveContext = false
                )
            }
            if (!config.enabled) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.DISABLED,
                    isSensitiveContext = false
                )
            }
            if (!config.isVerified) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.NOT_VERIFIED,
                    isSensitiveContext = false
                )
            }
            if (isCameraScannerOpen) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.CAMERA_SCANNER_OPEN,
                    isSensitiveContext = false
                )
            }
            if (isBackupOrRestoreActive) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.BACKUP_OR_RESTORE_ACTIVE,
                    isSensitiveContext = true
                )
            }
            if (isFinancialOperationInFlight) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.NONE,
                    blockReason = ExternalBarcodeBlockReason.FINANCIAL_OPERATION_IN_FLIGHT,
                    isSensitiveContext = false
                )
            }
            if (isStocktakingReady) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.INVENTORY_STOCKTAKING,
                    blockReason = ExternalBarcodeBlockReason.ALLOWED,
                    isSensitiveContext = false
                )
            }
            if (isInventoryLookupReady) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.INVENTORY_LOOKUP,
                    blockReason = ExternalBarcodeBlockReason.ALLOWED,
                    isSensitiveContext = false
                )
            }
            if (isHomeVisibleWithoutSheets && isSellerMode && isSellInvoiceMode) {
                return ExternalBarcodeRoutingContext(
                    destination = ExternalScanDestination.HOME_SELL_CALCULATOR,
                    blockReason = ExternalBarcodeBlockReason.ALLOWED,
                    isSensitiveContext = false
                )
            }
            return ExternalBarcodeRoutingContext(
                destination = ExternalScanDestination.NONE,
                blockReason = ExternalBarcodeBlockReason.UNSUPPORTED_SCREEN,
                isSensitiveContext = false
            )
        }
    }
}
