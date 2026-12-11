package com.example.data.alert

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R

object NewsNotificationHelper {

    private const val TAG = "NewsNotificationHelper"
    const val CHANNEL_ID = "personality_news_channel_v2"
    private const val CHANNEL_NAME = "اعلان‌های مواضع شخصیت‌های برجسته"
    private const val CHANNEL_DESC = "اطلاع‌رسانی فوری توییت‌ها، بیانیه‌ها و مواضع چهره‌های تاثیرگذار بازار (ایلان ماسک، CZ، پزشکیان، جلیلی و...)"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableLights(true)
                enableVibration(true)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                try {
                    val soundUri = android.provider.Settings.System.DEFAULT_NOTIFICATION_URI
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                    setSound(soundUri, audioAttributes)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not set sound on news channel: ${e.message}")
                }
            }
            try {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.createNotificationChannel(channel)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create news notification channel: ${e.message}", e)
            }
        }
    }

    fun areNotificationsEnabled(context: Context): Boolean {
        val appEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!appEnabled) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return true
    }

    fun isChannelEnabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return true
            createNotificationChannel(context)
            val channel = notificationManager.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    fun openNotificationSettings(context: Context) {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            } else {
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open notification settings: ${e.message}")
        }
    }

    /**
     * ارسال اعلان موضع شخصیت با شناسه پایدار
     * @return true در صورتی که اعلان با موفقیت ثبت و نمایش داده شد؛ false در صورت خطای مجوز یا سیستم
     */
    @SuppressLint("MissingPermission")
    fun showPersonalityNotification(
        context: Context,
        personalityName: String,
        roleTitle: String,
        messageTitle: String,
        messageContent: String,
        newsId: String? = null
    ): Boolean {
        try {
            if (!areNotificationsEnabled(context)) {
                Log.w(TAG, "App notifications or POST_NOTIFICATIONS permission disabled. Cannot post notification.")
                return false
            }

            createNotificationChannel(context)

            if (!isChannelEnabled(context)) {
                Log.w(TAG, "Notification channel $CHANNEL_ID is blocked by user. Cannot post notification.")
                return false
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra("OPEN_SHEET", "NEWS_PERSONALITY")
            }
            val safeReqCode = kotlin.math.abs(personalityName.hashCode())
            val pendingIntent = PendingIntent.getActivity(
                context,
                safeReqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notificationBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle(" $messageTitle")
                .setContentText(messageContent)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$messageContent\n\n📌 منبع: مواضع رسمی $roleTitle"))
                .setAutoCancel(true)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setVibrate(longArrayOf(0, 350, 200, 350))
                .setLights(0xFFFFD700.toInt(), 800, 800)
                .setContentIntent(pendingIntent)

            val notificationManager = NotificationManagerCompat.from(context)
            // شناسه پایدار بر اساس آیدی خبر جهت جلوگیری از اعلان‌های دوگانه
            val notificationId = if (!newsId.isNullOrBlank()) {
                (kotlin.math.abs(newsId.hashCode()) % 100000) + 3000
            } else {
                (System.currentTimeMillis() % 100000).toInt() + 2000
            }

            notificationManager.notify(notificationId, notificationBuilder.build())
            Log.d(TAG, "Dispatched personality notification for $personalityName (id=$notificationId)")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error displaying personality notification: ${e.message}", e)
            return false
        }
    }
}

