package com.example.data.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ChequeDueAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CHEQUE_DUE_REMINDER = "com.example.ACTION_CHEQUE_DUE_REMINDER"
        const val EXTRA_CHEQUE_ID = "extra_cheque_id"
        const val EXTRA_DAYS_REMAINING = "extra_days_remaining"
        private const val TAG = "ChequeDueAlarmRcvr"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CHEQUE_DUE_REMINDER) {
            val chequeId = intent.getLongExtra(EXTRA_CHEQUE_ID, -1L)

            if (chequeId > 0) {
                val appContext = context.applicationContext
                val pendingResult = goAsync()
                com.example.widget.WidgetDataSyncHelper.launchBackground {
                    try {
                        val db = AppDatabase.getInstanceIfCompatible(appContext) ?: return@launchBackground
                        val cheque = db.chequeDao().getChequeById(chequeId)
                        if (cheque != null && cheque.status == ChequeEntity.STATUS_IN_PROGRESS && cheque.hasAlarm) {
                            val actualDays = PersianFormatters.calculateDaysRemainingToShamsiDate(cheque.dueDateShamsi)
                            ChequeReminderManager.showDueReminderNotification(
                                context = appContext,
                                cheque = cheque,
                                daysRemaining = actualDays
                            )
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error handling cheque due alarm: ${e.message}", e)
                    } finally {
                        pendingResult?.finish()
                    }
                }
            }
        }
    }
}
