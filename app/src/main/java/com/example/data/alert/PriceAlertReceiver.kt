package com.example.data.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class PriceAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Log.d("PriceAlertReceiver", "Received scheduled background price alert check alarm")
        val pendingResult = goAsync()
        PriceAlertManager.checkAlertsNow(
            context = context,
            timeoutMs = PriceAlertManager.receiverCheckTimeoutMs
        ) {
            pendingResult?.finish()
        }
    }
}
