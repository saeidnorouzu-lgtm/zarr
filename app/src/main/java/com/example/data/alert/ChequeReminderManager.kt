package com.example.data.alert

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object ChequeReminderManager {

    private const val TAG = "ChequeReminderMgr"
    const val CHANNEL_ID = "gold_cheque_due_channel_v1"
    private const val CHANNEL_NAME = "یادآور سررسید چک‌های طلا"
    private const val CHANNEL_DESC = "اعلان و هشدار اختصاصی سررسید چک‌های دریافتی و پرداختی طلافروشی"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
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
                    Log.w(TAG, "Could not set custom sound: ${e.message}")
                }
            }
            try {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.createNotificationChannel(channel)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create cheque notification channel: ${e.message}", e)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionStatus = ActivityCompat.checkSelfPermission(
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

    @SuppressLint("MissingPermission")
    fun showDueReminderNotification(
        context: Context,
        cheque: ChequeEntity,
        daysRemaining: Int
    ): Boolean {
        createNotificationChannel(context)

        if (!hasNotificationPermission(context)) {
            Log.w(TAG, "Notification permission not granted for cheque due reminder")
            return false
        }

        val typeText = if (cheque.type == ChequeEntity.TYPE_PAYABLE) "پرداختی به بنکدار" else "دریافتی از مشتری"
        val title = when {
            daysRemaining == 1 -> "🔔 سررسید چک $typeText (فردا)"
            daysRemaining == 0 -> "⚠️ موعد سررسید چک $typeText (امروز)"
            daysRemaining < 0 -> "🚨 چک معوقه $typeText (${PersianFormatters.toPersianDigits(kotlin.math.abs(daysRemaining).toString())} روز گذشته)"
            else -> "⏰ یادآور سررسید چک $typeText ($daysRemaining روز مانده)"
        }

        val amountStr = PersianFormatters.formatCurrency(cheque.amount)
        val content = buildString {
            append("چک شماره: ${cheque.chequeNumber}")
            if (cheque.bankName.isNotBlank()) append(" | بانک ${cheque.bankName}")
            append("\nطرف حساب: ${cheque.accountHolder}")
            append(" | مبلغ: $amountStr تومان")
            append("\nتاریخ سررسید: ${PersianFormatters.toPersianDigits(cheque.dueDateShamsi)}")
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("OPEN_CHEQUE_MANAGEMENT", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            50000 + cheque.id.toInt(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("چک ${cheque.bankName} به مبلغ $amountStr تومان")
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            val notificationManager = NotificationManagerCompat.from(context)
            val notifId = 50000 + (cheque.id.toInt() * 10) + (if (daysRemaining <= 0) 0 else 1)
            notificationManager.notify(notifId, notification)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error posting cheque due notification: ${e.message}", e)
            return false
        }
    }

    fun scheduleChequeAlarms(context: Context, cheque: ChequeEntity) {
        cancelChequeAlarms(context, cheque.id)
        if (cheque.status != ChequeEntity.STATUS_IN_PROGRESS || !cheque.hasAlarm || cheque.dueDateShamsi.isBlank()) {
            return
        }

        val daysRemaining = PersianFormatters.calculateDaysRemainingToShamsiDate(cheque.dueDateShamsi)
        if (daysRemaining < 0) {
            // Already overdue
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // 1. Alarm on daysBefore (if configured > 0)
        val daysBefore = cheque.alarmDaysBefore
        if (daysBefore > 0 && daysRemaining >= daysBefore) {
            val daysBeforeIntent = Intent(context, ChequeDueAlarmReceiver::class.java).apply {
                action = ChequeDueAlarmReceiver.ACTION_CHEQUE_DUE_REMINDER
                putExtra(ChequeDueAlarmReceiver.EXTRA_CHEQUE_ID, cheque.id)
                putExtra(ChequeDueAlarmReceiver.EXTRA_DAYS_REMAINING, daysBefore)
            }
            val daysBeforePending = PendingIntent.getBroadcast(
                context,
                50000 + (cheque.id.toInt() * 10) + 1,
                daysBeforeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val triggerTimeDaysBefore = if (daysRemaining == daysBefore) {
                System.currentTimeMillis() + 15_000L
            } else {
                PersianFormatters.getTimestampDaysFromNow(daysRemaining - daysBefore)
            }

            scheduleAlarmSafely(alarmManager, triggerTimeDaysBefore, daysBeforePending, "daysBefore")
        }

        // 2. Alarm on Due Date
        val onDueDateIntent = Intent(context, ChequeDueAlarmReceiver::class.java).apply {
            action = ChequeDueAlarmReceiver.ACTION_CHEQUE_DUE_REMINDER
            putExtra(ChequeDueAlarmReceiver.EXTRA_CHEQUE_ID, cheque.id)
            putExtra(ChequeDueAlarmReceiver.EXTRA_DAYS_REMAINING, 0)
        }
        val onDuePending = PendingIntent.getBroadcast(
            context,
            50000 + (cheque.id.toInt() * 10) + 2,
            onDueDateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerTimeDueDay = if (daysRemaining == 0) {
            System.currentTimeMillis() + 15_000L
        } else {
            PersianFormatters.getTimestampDaysFromNow(daysRemaining)
        }

        scheduleAlarmSafely(alarmManager, triggerTimeDueDay, onDuePending, "onDueDate")
    }

    private fun scheduleAlarmSafely(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        label: String
    ) {
        try {
            val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }

            if (canScheduleExact) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            }
        } catch (e: SecurityException) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            } catch (ex: Exception) {
                try {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                } catch (e3: Exception) {
                    Log.w(TAG, "Failed to schedule $label cheque alarm fallback: ${e3.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule $label cheque alarm: ${e.message}")
        }
    }

    fun cancelChequeAlarms(context: Context, chequeId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val intent1 = Intent(context, ChequeDueAlarmReceiver::class.java).apply {
            action = ChequeDueAlarmReceiver.ACTION_CHEQUE_DUE_REMINDER
        }
        val p1 = PendingIntent.getBroadcast(
            context,
            50000 + (chequeId.toInt() * 10) + 1,
            intent1,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        p1?.let {
            alarmManager.cancel(it)
            it.cancel()
        }

        val intent2 = Intent(context, ChequeDueAlarmReceiver::class.java).apply {
            action = ChequeDueAlarmReceiver.ACTION_CHEQUE_DUE_REMINDER
        }
        val p2 = PendingIntent.getBroadcast(
            context,
            50000 + (chequeId.toInt() * 10) + 2,
            intent2,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        p2?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    suspend fun rescheduleAllChequeAlarmsSuspend(context: Context) = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withContext
            val activeCheques = db.chequeDao().getActiveAlarmsCheques()
            for (cheque in activeCheques) {
                scheduleChequeAlarms(appContext, cheque)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error rescheduling cheque alarms: ${e.message}", e)
        }
    }

    fun rescheduleAllChequeAlarms(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            rescheduleAllChequeAlarmsSuspend(context)
        }
    }
}
