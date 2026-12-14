package com.example.data.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.widget.WidgetDataSyncHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeoutOrNull

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED || intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Log.d("BootReceiver", "Boot completed or package replaced, re-scheduling active alerts and widgets...")
            val appContext = context.applicationContext
            val pendingResult = goAsync()

            WidgetDataSyncHelper.launchBackground {
                try {
                    NewsAlertManager.schedulePeriodicCheck(appContext)
                    val hasActiveWidgets = WidgetDataSyncHelper.hasAnyActiveWidgets(appContext)
                    if (hasActiveWidgets) {
                        WidgetDataSyncHelper.schedulePeriodicSync(appContext)
                    } else {
                        WidgetDataSyncHelper.cancelAllSync(appContext)
                    }

                    withTimeoutOrNull(9_000L) {
                        val priceAlertsJob = async {
                            val hasActiveAlerts = PriceAlertManager.syncScheduleWithDatabaseSuspend(
                                context = appContext,
                                triggerImmediateCheckIfActive = false
                            )
                            if (hasActiveAlerts) {
                                PriceAlertManager.triggerImmediateCheck(appContext)
                            }
                        }
                        val chequeJob = async {
                            ChequeReminderManager.rescheduleAllChequeAlarmsSuspend(appContext)
                        }
                        val invoiceJob = async {
                            InvoiceReminderNotificationHelper.rescheduleAllDueAlarmsSuspend(appContext)
                        }
                        val widgetJob = async {
                            if (hasActiveWidgets) {
                                WidgetDataSyncHelper.renderAllWidgetsDirect(appContext)
                            }
                        }
                        awaitAll(priceAlertsJob, chequeJob, invoiceJob, widgetJob)
                    }
                } catch (e: Exception) {
                    Log.e("BootReceiver", "Error rescheduling alarms on boot: ${e.message}", e)
                } finally {
                    pendingResult?.finish()
                }
            }
        }
    }
}
