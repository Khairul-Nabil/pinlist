package com.pinlist.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.pinlist.app.PinListApp
import com.pinlist.app.notification.NotificationConstants
import com.pinlist.app.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as PinListApp
        val repository = app.repository

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    NotificationConstants.ACTION_TOGGLE_TASK -> {
                        val taskId = intent.getLongExtra(NotificationConstants.EXTRA_TASK_ID, -1L)
                        if (taskId != -1L) {
                            repository.toggleTask(taskId)
                            NotificationHelper.postOrUpdateNotification(app)
                            app.syncManager.syncNow()
                        }
                    }

                    NotificationConstants.ACTION_QUICK_ADD -> {
                        val inputBundle = RemoteInput.getResultsFromIntent(intent)
                        val rawTitle = inputBundle
                            ?.getCharSequence(NotificationConstants.KEY_QUICK_ADD_TEXT)
                            ?.toString()
                        if (!rawTitle.isNullOrBlank()) {
                            repository.addTask(rawTitle)
                        }
                        // Always re-notify so the notification shade clears RemoteInput loading state.
                        NotificationHelper.postOrUpdateNotification(app)
                        if (!rawTitle.isNullOrBlank()) {
                            app.syncManager.syncNow()
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
