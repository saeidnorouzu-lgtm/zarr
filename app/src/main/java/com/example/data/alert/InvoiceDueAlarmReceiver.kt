package com.example.data.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.db.AppDatabase
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class InvoiceDueAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_INVOICE_DUE_REMINDER = "com.example.ACTION_INVOICE_DUE_REMINDER"
        const val EXTRA_INVOICE_ID = "extra_invoice_id"
        const val EXTRA_DAYS_REMAINING = "extra_days_remaining"
        private const val TAG = "InvoiceDueAlarmRcvr"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_INVOICE_DUE_REMINDER) {
            val invoiceId = intent.getLongExtra(EXTRA_INVOICE_ID, -1L)

            if (invoiceId > 0) {
                val appContext = context.applicationContext
                val pendingResult = goAsync()
                com.example.widget.WidgetDataSyncHelper.launchBackground {
                    try {
                        val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@launchBackground
                        val invoice = db.salesInvoiceDao().getInvoiceById(invoiceId)
                        if (invoice != null && !invoice.isVoided && !invoice.isSettled && invoice.hasDueReminder) {
                            val actualDays = PersianFormatters.calculateDaysRemainingToShamsiDate(invoice.dueDateShamsi)
                            InvoiceReminderNotificationHelper.showDueReminderNotification(
                                context = appContext,
                                invoice = invoice,
                                daysRemaining = actualDays
                            )
                        } else if (invoice != null && (invoice.isVoided || invoice.isSettled || !invoice.hasDueReminder)) {
                            InvoiceReminderNotificationHelper.cancelDueAlarms(appContext, invoice.id)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error handling invoice due alarm: ${e.message}", e)
                    } finally {
                        pendingResult?.finish()
                    }
                }
            }
        }
    }
}
