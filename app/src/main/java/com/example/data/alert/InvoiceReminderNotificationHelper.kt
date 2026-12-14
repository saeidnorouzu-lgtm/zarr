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
import com.example.data.db.SalesInvoiceEntity
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object InvoiceReminderNotificationHelper {

    private const val TAG = "InvoiceReminderNotif"
    const val CHANNEL_ID = "gold_invoice_due_channel_v1"
    private const val CHANNEL_NAME = "یادآور سررسید فاکتور و اقساط طلا"
    private const val CHANNEL_DESC = "اعلان و هشدار سررسید تسویه فاکتورهای اقساطی طلا در ۱ روز قبل و در روز موعد"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500)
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
                    Log.w(TAG, "Could not set custom sound on invoice due channel: ${e.message}")
                }
            }
            try {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.createNotificationChannel(channel)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create invoice notification channel: ${e.message}", e)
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
        invoice: SalesInvoiceEntity,
        daysRemaining: Int
    ): Boolean {
        createNotificationChannel(context)

        if (!hasNotificationPermission(context)) {
            Log.w(TAG, "Notification permission not granted for invoice due reminder")
            return false
        }

        val instList = com.example.data.model.InvoiceInstallment.listFromJson(invoice.installmentsJson)
        val nextUnpaid = instList.firstOrNull { !it.isPaid }

        val title = when {
            nextUnpaid != null && daysRemaining == 1 -> "🔔 سررسید قسط ${PersianFormatters.toPersianDigits(nextUnpaid.installmentNumber.toString())} از ${PersianFormatters.toPersianDigits(instList.size.toString())} فاکتور طلا (فردا)"
            nextUnpaid != null && daysRemaining == 0 -> "⚠️ موعد سررسید قسط ${PersianFormatters.toPersianDigits(nextUnpaid.installmentNumber.toString())} از ${PersianFormatters.toPersianDigits(instList.size.toString())} (امروز)"
            nextUnpaid != null && daysRemaining < 0 -> "🚨 قسط معوقه ${PersianFormatters.toPersianDigits(nextUnpaid.installmentNumber.toString())} فاکتور طلا (${PersianFormatters.toPersianDigits(kotlin.math.abs(daysRemaining).toString())} روز گذشته)"
            nextUnpaid != null -> "📅 سررسید قسط ${PersianFormatters.toPersianDigits(nextUnpaid.installmentNumber.toString())} از ${PersianFormatters.toPersianDigits(instList.size.toString())} (${PersianFormatters.toPersianDigits(daysRemaining.toString())} روز مانده)"
            daysRemaining == 1 -> "🔔 یادآور سررسید اقساط طلا (فردا)"
            daysRemaining == 0 -> "⚠️ موعد سررسید تسویه فاکتور طلا (امروز)"
            daysRemaining < 0 -> "🚨 فاکتور معوقه طلا (${PersianFormatters.toPersianDigits(kotlin.math.abs(daysRemaining).toString())} روز گذشته)"
            else -> "📅 یادآور تسویه فاکتور طلا (${PersianFormatters.toPersianDigits(daysRemaining.toString())} روز مانده)"
        }

        val remainingFormatted = "${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(if (nextUnpaid != null) nextUnpaid.amount else invoice.remainingAmount))} تومان"
        val shamsiDue = PersianFormatters.toPersianDigits(if (nextUnpaid != null && nextUnpaid.dueDateShamsi.isNotBlank()) nextUnpaid.dueDateShamsi else invoice.dueDateShamsi)

        val body = when {
            nextUnpaid != null -> "قسط شماره ${PersianFormatters.toPersianDigits(nextUnpaid.installmentNumber.toString())} به مبلغ $remainingFormatted فاکتور شماره ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)} مشتری «${invoice.customerName}» (سررسید: $shamsiDue)"
            daysRemaining == 1 -> "سررسید فاکتور شماره ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)} مشتری «${invoice.customerName}» فردا ($shamsiDue) است. مانده بدهی: $remainingFormatted"
            daysRemaining == 0 -> "امروز موعد تسویه فاکتور ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)} خریدار «${invoice.customerName}» فرا رسید. مبلغ مانده: $remainingFormatted"
            daysRemaining < 0 -> "موعد تسویه فاکتور ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)} خریدار «${invoice.customerName}» سپری شده است. مانده تسویه: $remainingFormatted"
            else -> "فاکتور ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)} مشتری «${invoice.customerName}» در تاریخ $shamsiDue سررسید دارد. مانده بدهی: $remainingFormatted"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("OPEN_TAB", "INVOICES")
            putExtra("INVOICE_ID", invoice.id)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            (invoice.id.toInt() * 10) + (if (daysRemaining == 1) 1 else 2),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            val notificationManager = NotificationManagerCompat.from(context)
            val notifId = (invoice.id.toInt() * 100) + (if (daysRemaining == 1) 1 else 0)
            notificationManager.notify(notifId, notification)
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error posting invoice due notification: ${e.message}", e)
            return false
        }
    }

    /**
     * زمان‌بندی آلارم‌های ۱ روز قبل و روز سررسید با AlarmManager
     */
    fun scheduleDueAlarms(context: Context, invoice: SalesInvoiceEntity) {
        cancelDueAlarms(context, invoice.id)
        if (invoice.isVoided || invoice.isSettled || invoice.dueDateShamsi.isBlank() || !invoice.hasDueReminder) {
            return
        }

        val daysRemaining = PersianFormatters.calculateDaysRemainingToShamsiDate(invoice.dueDateShamsi)
        if (daysRemaining < 0) {
            // Already overdue, don't schedule future alarms
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // 1. Alarm 1 Day Before Due Date (at 10:00 AM)
        if (daysRemaining >= 1) {
            val oneDayBeforeIntent = Intent(context, InvoiceDueAlarmReceiver::class.java).apply {
                action = InvoiceDueAlarmReceiver.ACTION_INVOICE_DUE_REMINDER
                putExtra(InvoiceDueAlarmReceiver.EXTRA_INVOICE_ID, invoice.id)
                putExtra(InvoiceDueAlarmReceiver.EXTRA_DAYS_REMAINING, 1)
            }
            val oneDayPending = PendingIntent.getBroadcast(
                context,
                (invoice.id.toInt() * 100) + 1,
                oneDayBeforeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val triggerTime1DayBefore = if (daysRemaining == 1) {
                System.currentTimeMillis() + 10_000L // Trigger shortly if due tomorrow
            } else {
                PersianFormatters.getTimestampDaysFromNow(daysRemaining - 1)
            }

            scheduleAlarmSafely(alarmManager, triggerTime1DayBefore, oneDayPending, "1-day-before")
        }

        // 2. Alarm On Due Date (at 10:00 AM)
        val onDueDateIntent = Intent(context, InvoiceDueAlarmReceiver::class.java).apply {
            action = InvoiceDueAlarmReceiver.ACTION_INVOICE_DUE_REMINDER
            putExtra(InvoiceDueAlarmReceiver.EXTRA_INVOICE_ID, invoice.id)
            putExtra(InvoiceDueAlarmReceiver.EXTRA_DAYS_REMAINING, 0)
        }
        val onDuePending = PendingIntent.getBroadcast(
            context,
            (invoice.id.toInt() * 100) + 2,
            onDueDateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerTimeDueDay = if (daysRemaining == 0) {
            System.currentTimeMillis() + 10_000L // Trigger shortly if due today
        } else {
            PersianFormatters.getTimestampDaysFromNow(daysRemaining)
        }

        scheduleAlarmSafely(alarmManager, triggerTimeDueDay, onDuePending, "due-day")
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
                    Log.w(TAG, "Failed to schedule $label invoice alarm fallback: ${e3.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule $label invoice alarm: ${e.message}")
        }
    }

    /**
     * لغو آلارم‌های زمان‌بندی شده برای یک فاکتور
     */
    fun cancelDueAlarms(context: Context, invoiceId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val intent1 = Intent(context, InvoiceDueAlarmReceiver::class.java).apply {
            action = InvoiceDueAlarmReceiver.ACTION_INVOICE_DUE_REMINDER
        }
        val pending1 = PendingIntent.getBroadcast(
            context,
            (invoiceId.toInt() * 100) + 1,
            intent1,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        pending1?.let {
            alarmManager.cancel(it)
            it.cancel()
        }

        val intent2 = Intent(context, InvoiceDueAlarmReceiver::class.java).apply {
            action = InvoiceDueAlarmReceiver.ACTION_INVOICE_DUE_REMINDER
        }
        val pending2 = PendingIntent.getBroadcast(
            context,
            (invoiceId.toInt() * 100) + 2,
            intent2,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        pending2?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    suspend fun rescheduleAllDueAlarmsSuspend(context: Context) = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@withContext
            val unsettled = db.salesInvoiceDao().getAllUnsettledInvoicesSync()
            for (inv in unsettled) {
                if (!inv.isVoided && !inv.isSettled && inv.hasDueReminder && inv.dueDateShamsi.isNotBlank()) {
                    scheduleDueAlarms(appContext, inv)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error rescheduling due invoice alarms: ${e.message}", e)
        }
    }

    fun rescheduleAllDueAlarms(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            rescheduleAllDueAlarmsSuspend(context)
        }
    }

    /**
     * بررسی همه فاکتورهای تسویه نشده و ارسال اعلان برای مواردی که سررسید آنها فردا یا امروز است
     */
    fun checkAndNotifyDueInvoices(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstanceIfCompatible(context) ?: return@launch
                val unsettled = db.salesInvoiceDao().getAllUnsettledInvoicesSync()
                for (inv in unsettled) {
                    if (!inv.isVoided && !inv.isSettled && inv.hasDueReminder && inv.dueDateShamsi.isNotBlank()) {
                        val days = PersianFormatters.calculateDaysRemainingToShamsiDate(inv.dueDateShamsi)
                        if (days == 1 || days == 0 || days < 0) {
                            showDueReminderNotification(context, inv, days)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error checking due invoices: ${e.message}", e)
            }
        }
    }
}
