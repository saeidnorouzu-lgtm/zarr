package com.example.data.alert

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import com.example.data.api.NewsApiClient
import com.example.data.model.NewsItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

enum class NewsCheckResult {
    SUCCESS,
    NO_SUBSCRIPTIONS,
    RETRY
}

object NewsAlertManager {

    private const val TAG = "NewsAlertManager"
    const val PREFS_SUBSCRIBED_PERSONALITIES = "gold_news_bookmarks_prefs"
    const val KEY_SUBSCRIBED_PERSONALITIES = "subscribed_personalities"

    private const val PREFS_NAME = "news_alert_prefs"
    private const val KEY_NOTIFIED_NEWS_IDS = "notified_news_ids"
    private const val KEY_SEEN_LEGACY_IDS = "seen_news_ids"
    private const val KEY_LAST_CHECK_TIMESTAMP = "last_news_check_timestamp"
    private const val KEY_PERSONALITY_ACTIVATION_PREFIX = "personality_activation_"
    const val KEY_CHECK_INTERVAL_MINUTES = "personality_news_check_interval_min"

    // بازه پیش‌فرض ۳۰ دقیقه، با امکان انتخاب ۶۰ دقیقه
    const val DEFAULT_CHECK_INTERVAL_MINUTES = 30L

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val checkMutex = Mutex()

    fun getSubscribedPersonalities(context: Context): Set<String> {
        val userPrefs = context.getSharedPreferences(PREFS_SUBSCRIBED_PERSONALITIES, Context.MODE_PRIVATE)
        return userPrefs.getStringSet(KEY_SUBSCRIBED_PERSONALITIES, emptySet()) ?: emptySet()
    }

    fun getCheckIntervalMinutes(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val interval = prefs.getLong(KEY_CHECK_INTERVAL_MINUTES, DEFAULT_CHECK_INTERVAL_MINUTES)
        return if (interval in listOf(30L, 60L)) interval else DEFAULT_CHECK_INTERVAL_MINUTES
    }

    fun setCheckIntervalMinutes(context: Context, minutes: Long) {
        val validMinutes = if (minutes == 60L) 60L else 30L
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_CHECK_INTERVAL_MINUTES, validMinutes).apply()
        Log.d(TAG, "Check interval set to $validMinutes minutes")

        // در صورت وجود اشتراک فعال، زمان‌بندی WorkManager بلافاصله به‌روزرسانی می‌شود
        if (getSubscribedPersonalities(context).isNotEmpty()) {
            schedulePeriodicCheck(context)
        }
    }

    fun recordPersonalityActivation(context: Context, username: String) {
        val cleanUser = username.removePrefix("@").removePrefix("x_").trim().lowercase()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = KEY_PERSONALITY_ACTIVATION_PREFIX + cleanUser
        if (!prefs.contains(key)) {
            prefs.edit().putLong(key, System.currentTimeMillis()).apply()
            Log.d(TAG, "Recorded activation time for $cleanUser: ${System.currentTimeMillis()}")
        }
    }

    fun removePersonalityActivation(context: Context, username: String) {
        val cleanUser = username.removePrefix("@").removePrefix("x_").trim().lowercase()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_PERSONALITY_ACTIVATION_PREFIX + cleanUser).apply()
        Log.d(TAG, "Removed activation time for $cleanUser")
    }

    /**
     * برنامه‌ریزی انحصاری با Unique WorkManager برای استعلام دوره‌ای اخبار شخصیت‌های فعال با شرط اتصال اینترنت
     */
    fun schedulePeriodicCheck(context: Context) {
        val subscribed = getSubscribedPersonalities(context)
        if (subscribed.isEmpty()) {
            Log.d(TAG, "No personalities subscribed. Cancelling periodic WorkManager check.")
            cancelPeriodicCheck(context)
            return
        }

        try {
            val intervalMinutes = getCheckIntervalMinutes(context)
            val flexMinutes = if (intervalMinutes >= 60L) 10L else 5L

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val periodicWork = PeriodicWorkRequestBuilder<NewsAlertWorker>(
                intervalMinutes, TimeUnit.MINUTES,
                flexMinutes, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                NewsAlertWorker.WORK_NAME_PERIODIC,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodicWork
            )
            Log.d(TAG, "Enqueued unique periodic WorkManager task (interval: $intervalMinutes min, flex: $flexMinutes min, network required)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule NewsAlertWorker: ${e.message}", e)
        }
    }

    fun cancelPeriodicCheck(context: Context) {
        cancelAllChecks(context)
    }

    fun cancelAllChecks(context: Context) {
        try {
            WorkManager.getInstance(context).cancelUniqueWork(NewsAlertWorker.WORK_NAME_PERIODIC)
            Log.d(TAG, "Cancelled personality news alert unique WorkManager task")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to cancel news alert WorkManager schedule: ${e.message}")
        }
    }

    fun checkNewsNow(context: Context, onComplete: (() -> Unit)? = null) {
        scope.launch {
            try {
                checkNewsInternal(context)
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun getLastSuccessfulCheck(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_LAST_CHECK_TIMESTAMP, 0L)
    }

    fun saveLastSuccessfulCheck(context: Context, timestamp: Long, notifiedIds: Set<String>? = null) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit().putLong(KEY_LAST_CHECK_TIMESTAMP, timestamp)
        if (notifiedIds != null) {
            val pruned = if (notifiedIds.size > 500) {
                notifiedIds.toList().takeLast(400).toSet()
            } else {
                notifiedIds
            }
            editor.putStringSet(KEY_NOTIFIED_NEWS_IDS, pruned)
        }
        editor.apply()
        Log.d(TAG, "Saved last successful check cursor timestamp: $timestamp")
    }

    /**
     * بررسی اخبار جدید شخصیت‌ها در پس‌زمینه با صفحه بندی و کنترل نقطه بازبینی پایدار (Stable Cursor)
     * در این روش، مقدار lastSuccessfulCheck فقط و فقط در صورت اتمام موفقیت‌آمیز تمام صفحات و عملیات به‌روز می‌شود.
     */
    suspend fun checkNewsInternal(context: Context): NewsCheckResult = withContext(Dispatchers.IO) {
        checkMutex.withLock {
            checkNewsInternalLocked(context)
        }
    }

    private suspend fun checkNewsInternalLocked(context: Context): NewsCheckResult {
        val subscribedPersonalities = getSubscribedPersonalities(context)
        if (subscribedPersonalities.isEmpty()) {
            Log.d(TAG, "No personalities subscribed for alerts. Skipping check.")
            cancelAllChecks(context)
            return NewsCheckResult.NO_SUBSCRIPTIONS
        }

        val alertPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // بازیابی شناسه‌های اعلان‌های موفق گذشته
        val notifiedIds = alertPrefs.getStringSet(KEY_NOTIFIED_NEWS_IDS, null)?.toMutableSet()
            ?: alertPrefs.getStringSet(KEY_SEEN_LEGACY_IDS, emptySet())?.toMutableSet()
            ?: mutableSetOf()

        // خواندن مکان‌نمای آخرین بررسی موفق - هیچ timestamp جدیدی در شروع ذخیره نمی‌شود
        val previousCheckTime = getLastSuccessfulCheck(context)

        // استخراج و تضمین زمان فعال‌سازی هر شخصیت
        val activationTimes = mutableMapOf<String, Long>()
        for (sub in subscribedPersonalities) {
            val clean = sub.removePrefix("@").removePrefix("x_").trim().lowercase()
            var act = alertPrefs.getLong(KEY_PERSONALITY_ACTIVATION_PREFIX + clean, 0L)
            if (act == 0L) {
                // اگر برای اولین بار است، زمان جاری به عنوان مبدا ثبت می‌شود تا خبرهای قبل از اشتراک اعلان نشوند
                act = System.currentTimeMillis()
                alertPrefs.edit().putLong(KEY_PERSONALITY_ACTIVATION_PREFIX + clean, act).apply()
            }
            activationTimes[clean] = act
        }

        val oldestActivation = activationTimes.values.minOrNull() ?: System.currentTimeMillis()
        val thresholdTime = if (previousCheckTime > 0L) previousCheckTime else oldestActivation

        // پیمایش صفحه‌ها برای جلوگیری از ازدست‌رفتن اخبار بین دو بررسی (مخصوصاً پس از قطعی اینترنت)
        val candidateItems = mutableListOf<NewsItem>()
        var page = 1
        val pageSize = 30
        val maxPages = 5 // حداکثر ۵ صفحه (۱۵۰ خبر) جهت پوشش قطعی‌های طولانی
        var hasMorePages = true

        while (hasMorePages && page <= maxPages) {
            val response = try {
                NewsApiClient.fetchNews(
                    category = null,
                    search = null,
                    sort = "newest",
                    page = page,
                    limit = pageSize
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Network exception fetching news page $page: ${e::class.java.simpleName}. previousCheckTime preserved.")
                return NewsCheckResult.RETRY
            }

            if (response.status != "success") {
                Log.w(TAG, "News API error on page $page: ${response.errorMessage}. previousCheckTime ($previousCheckTime) preserved.")
                return NewsCheckResult.RETRY
            }

            if (response.data.isEmpty()) {
                break
            }

            var pageHasItemsNewerThanThreshold = false

            for (item in response.data) {
                val itemTimeMs = getItemTimestampMs(item)
                if (itemTimeMs >= thresholdTime || itemTimeMs == 0L) {
                    pageHasItemsNewerThanThreshold = true
                }

                val matchedPersonality = matchItemToSubscribedPersonality(item, subscribedPersonalities)
                if (matchedPersonality != null) {
                    val cleanUser = matchedPersonality.username.removePrefix("@").removePrefix("x_").trim().lowercase()
                    val actTime = activationTimes[cleanUser] ?: System.currentTimeMillis()

                    val isAfterActivation = (itemTimeMs == 0L || itemTimeMs >= actTime)
                    val isAfterLastCheck = (previousCheckTime == 0L || itemTimeMs == 0L || itemTimeMs > previousCheckTime)

                    if (isAfterActivation && isAfterLastCheck && !notifiedIds.contains(item.id)) {
                        candidateItems.add(item)
                    }
                }
            }

            if (!pageHasItemsNewerThanThreshold || page >= response.totalPages) {
                hasMorePages = false
            } else {
                page++
            }
        }

        // مرتب‌سازی نامزدها به ترتیب زمان انتشار (قدیم به جدید برای ارسال به ترتیب وقوع)
        candidateItems.sortBy { getItemTimestampMs(it) }

        var dispatchedCount = 0

        for (item in candidateItems) {
            // بررسی مجدد فعال‌بودن اشتراک دقیقاً پیش از ارسال اعلان
            val freshSubs = getSubscribedPersonalities(context)
            if (freshSubs.isEmpty()) {
                Log.d(TAG, "All subscriptions toggled off during check. Aborting.")
                cancelPeriodicCheck(context)
                return NewsCheckResult.NO_SUBSCRIPTIONS
            }

            val matchedPersonality = matchItemToSubscribedPersonality(item, freshSubs)
            if (matchedPersonality == null) {
                Log.d(TAG, "User turned off bell for candidate item ${item.id}. Skipping notification.")
                continue
            }

            if (notifiedIds.contains(item.id)) {
                continue
            }

            val title = "موضع جدید: ${matchedPersonality.displayName}"
            val content = if (item.aiTranslation.isNotBlank()) {
                item.aiTranslation
            } else {
                item.title.ifBlank { item.content }
            }

            val dispatched = NewsNotificationHelper.showPersonalityNotification(
                context = context,
                personalityName = matchedPersonality.displayName,
                roleTitle = matchedPersonality.roleTitle,
                messageTitle = title,
                messageContent = content,
                newsId = item.id
            )

            if (dispatched) {
                notifiedIds.add(item.id)
                dispatchedCount++
                Log.d(TAG, "Notification successfully posted for ${matchedPersonality.username} (newsId=${item.id})")
            } else {
                Log.w(TAG, "Notification failed or permission denied for newsId=${item.id}. Not marked as notified.")
            }
        }

        // فقط و فقط در این نقطه (پایان موفقیت‌آمیز کل فرآیند و صفحات)، مکان‌نما و شناسه‌ها ذخیره می‌شوند
        saveLastSuccessfulCheck(
            context = context,
            timestamp = System.currentTimeMillis(),
            notifiedIds = notifiedIds
        )

        Log.d(TAG, "News check completed successfully. Dispatched: $dispatchedCount notifications. Cursor updated to now.")
        return NewsCheckResult.SUCCESS
    }

    /**
     * تشخیص موضع رسمی شخصیت صرفاً بر اساس شناسه حساب کاربری رسمی یا اطلاعات معتبر منبع و URL
     * تطبیق کلمات عمومی مانند «بایننس» به هیچ وجه انجام نمی‌شود.
     */
    fun matchItemToSubscribedPersonality(
        item: NewsItem,
        subscribedUsernames: Set<String>
    ): ProminentPersonality? {
        val cleanSource = item.source
            .removePrefix("tg_")
            .removePrefix("x_")
            .removePrefix("@")
            .trim()
            .lowercase()

        val urlLower = item.url.lowercase()

        for (username in subscribedUsernames) {
            val cleanSub = username
                .removePrefix("@")
                .removePrefix("x_")
                .trim()
                .lowercase()

            val personality = PersonalityCatalog.findByUsername(cleanSub) ?: continue

            // ۱. تطابق منبع رسمی با شناسه حساب کاربری (مانند x_elonmusk یا tg_drpezeshkian یا @cz_binance)
            if (cleanSource == cleanSub) {
                return personality
            }

            // ۲. تطابق URL با پروفایل یا پست اختصاصی فرد در توییتر / X
            if (urlLower.contains("x.com/$cleanSub/") ||
                urlLower.contains("x.com/$cleanSub?") ||
                urlLower.endsWith("x.com/$cleanSub") ||
                urlLower.contains("twitter.com/$cleanSub/") ||
                urlLower.contains("twitter.com/$cleanSub?") ||
                urlLower.endsWith("twitter.com/$cleanSub")
            ) {
                return personality
            }
        }

        return null
    }

    private fun getItemTimestampMs(item: NewsItem): Long {
        val ts = item.timestamp
        return when {
            ts > 1_000_000_000_000L -> ts
            ts > 1_000_000L -> ts * 1000L
            else -> 0L
        }
    }
}
