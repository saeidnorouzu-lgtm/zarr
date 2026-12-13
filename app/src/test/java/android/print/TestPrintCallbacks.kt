package android.print

import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class RecordingLayoutResultCallback : PrintDocumentAdapter.LayoutResultCallback() {
    val latch = CountDownLatch(1)
    val finishedCount = AtomicInteger(0)
    val cancelledCount = AtomicInteger(0)
    val failedCount = AtomicInteger(0)
    val callbackOnMainThread = CopyOnWriteArrayList<Boolean>()
    @Volatile var lastInfo: PrintDocumentInfo? = null
    @Volatile var lastChanged: Boolean? = null
    @Volatile var lastError: CharSequence? = null

    val totalCallbacks: Int
        get() = finishedCount.get() + cancelledCount.get() + failedCount.get()

    override fun onLayoutFinished(info: PrintDocumentInfo?, changed: Boolean) {
        callbackOnMainThread.add(Looper.getMainLooper().isCurrentThread)
        lastInfo = info
        lastChanged = changed
        finishedCount.incrementAndGet()
        latch.countDown()
    }

    override fun onLayoutCancelled() {
        callbackOnMainThread.add(Looper.getMainLooper().isCurrentThread)
        cancelledCount.incrementAndGet()
        latch.countDown()
    }

    override fun onLayoutFailed(error: CharSequence?) {
        callbackOnMainThread.add(Looper.getMainLooper().isCurrentThread)
        lastError = error
        failedCount.incrementAndGet()
        latch.countDown()
    }

    fun await(timeoutMs: Long = 5_000L): Boolean = latch.await(timeoutMs, TimeUnit.MILLISECONDS)
}

class RecordingWriteResultCallback : PrintDocumentAdapter.WriteResultCallback() {
    val latch = CountDownLatch(1)
    val finishedCount = AtomicInteger(0)
    val cancelledCount = AtomicInteger(0)
    val failedCount = AtomicInteger(0)
    val callbackOnMainThread = CopyOnWriteArrayList<Boolean>()
    @Volatile var lastPages: Array<PageRange>? = null
    @Volatile var lastError: CharSequence? = null

    val totalCallbacks: Int
        get() = finishedCount.get() + cancelledCount.get() + failedCount.get()

    override fun onWriteFinished(pages: Array<PageRange>?) {
        callbackOnMainThread.add(Looper.getMainLooper().isCurrentThread)
        lastPages = pages
        finishedCount.incrementAndGet()
        latch.countDown()
    }

    override fun onWriteCancelled() {
        callbackOnMainThread.add(Looper.getMainLooper().isCurrentThread)
        cancelledCount.incrementAndGet()
        latch.countDown()
    }

    override fun onWriteFailed(error: CharSequence?) {
        callbackOnMainThread.add(Looper.getMainLooper().isCurrentThread)
        lastError = error
        failedCount.incrementAndGet()
        latch.countDown()
    }
}
