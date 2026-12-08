package com.pinlist.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pinlist.app.PinListApp
import com.pinlist.app.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repository = (appContext as PinListApp).repository

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (repository.isPinningEnabled() && NotificationHelper.hasNotificationPermission(appContext)) {
                    NotificationHelper.startOrRefreshService(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
