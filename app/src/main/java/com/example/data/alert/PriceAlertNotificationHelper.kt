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
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.PriceAlertEntity
import com.example.ui.components.PersianFormatters

object PriceAlertNotificationHelper {

    private const val TAG = "PriceAlertNotif"
    const val CHANNEL_ID = "gold_price_alerts_channel_v3"
    private const val LEGACY_CHANNEL_ID = "gold_price_alerts_channel_v2"
    private const val CHANNEL_NAME = "هشدارهای نوسان قیمت طلا، سکه و ارز"
    private const val CHANNEL_DESC = "اعلان رسیدن قیمت طلا، سکه، ارز و رمزارزها به هدف تعیین‌ شده شما"

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionStatus = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (permissionStatus != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (e: Exception) {
            true
        }
    }

    fun openNotificationSettings(context: Context) {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (ex: Exception) {
                Log.e(TAG, "Failed to launch app notification settings: ${ex.message}")
            }
        }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            // Clean up legacy channel if it exists
            try {
                notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            } catch (ignored: Exception) {}

            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                try {
                    val soundUri = Settings.System.DEFAULT_NOTIFICATION_URI
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build()
                    setSound(soundUri, audioAttributes)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not set custom sound on channel: ${e.message}")
                }
            }
            try {
                notificationManager.createNotificationChannel(channel)
            } catch (e: Exception) {
                Log.e(TAG, "Error creating notification channel: ${e.message}", e)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun showPriceTriggeredNotification(
        context: Context,
        alert: PriceAlertEntity,
        currentPrice: Double
    ): Boolean {
        createNotificationChannel(context)

        // Check notification permission
        if (!hasNotificationPermission(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS permission not granted. Skipping notification.")
            return false
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("OPEN_SHEET", "PRICE_ALERT")
            putExtra("ALERT_ID", alert.id)
        }
        val notifId = if (alert.id > 0) alert.id.toInt() else (System.currentTimeMillis() % 100000).toInt() + 1000
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formattedTarget = PersianFormatters.formatCurrency(alert.targetPrice)
        val formattedCurrent = PersianFormatters.formatCurrency(currentPrice)

        val conditionText = when (alert.conditionType) {
            "ABOVE" -> "افزایش به بالاتر از"
            "BELOW" -> "کاهش به کمتر از"
            else -> "رسیدن به"
        }

        val title = " هشدار قیمت: ${alert.symbolTitle}"
        val content = "قیمت ${alert.symbolTitle} با $conditionText $formattedTarget تومان، هم‌اکنون به $formattedCurrent تومان رسید!"

        val bigText = if (alert.note.isNotBlank()) {
            "$content\n\n📌 یادداشت شما: ${alert.note.trim()}"
        } else {
            content
        }

        val notificationBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)

        return try {
            val notificationManager = NotificationManagerCompat.from(context)
            notificationManager.notify(notifId, notificationBuilder.build())
            Log.d(TAG, "Successfully displayed price alert for ${alert.symbolTitle} (id=$notifId)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to display price alert notification: ${e.message}", e)
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun sendTestNotification(context: Context): Boolean {
        createNotificationChannel(context)
        if (!hasNotificationPermission(context)) {
            return false
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            8899,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle("🔔 تست اعلان هشدار قیمت زرافزار")
            .setContentText("سیستم اعلان‌ها فعال و متصل است! هنگام رسیدن قیمت‌ها به تارگت، باخبر خواهید شد.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("سیستم اعلان‌های زرافزار با موفقیت فعال و آماده است.\nهنگامی که قیمت طلا، سکه یا ارز به حد تعیین‌ شده شما برسد، اعلان دریافت خواهید کرد."))
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(8899, notif)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error sending test notification: ${e.message}", e)
            false
        }
    }
}


