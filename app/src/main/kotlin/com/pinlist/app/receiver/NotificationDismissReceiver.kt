package com.pinlist.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pinlist.app.PinListApp
import com.pinlist.app.notification.NotificationConstants
import com.pinlist.app.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationDismissReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationConstants.ACTION_NOTIFICATION_DISMISSED) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repository = (appContext as PinListApp).repository

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (repository.isPinningEnabled() && NotificationHelper.hasNotificationPermission(appContext)) {
                    NotificationHelper.postOrUpdateNotification(appContext)
                    NotificationHelper.startOrRefreshService(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
