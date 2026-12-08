package com.pinlist.app.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.pinlist.app.PinListApp
import com.pinlist.app.data.ShadeSnapshot
import com.pinlist.app.service.PinListForegroundService

object NotificationHelper {

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    suspend fun buildCurrentNotification(context: Context): Notification {
        val app = context.applicationContext as PinListApp
        val snapshot = app.repository.getShadeSnapshot(NotificationConstants.MAX_SHADE_TASKS)
        return PinNotificationBuilder.build(context, snapshot)
    }

    fun buildPlaceholderNotification(context: Context): Notification {
        return PinNotificationBuilder.build(
            context,
            ShadeSnapshot(activeTasks = emptyList(), activeCount = 0, completedCount = 0),
        )
    }

    suspend fun postOrUpdateNotification(context: Context) {
        if (!hasNotificationPermission(context)) return
        val app = context.applicationContext as PinListApp
        if (!app.repository.isPinningEnabled()) return

        val notification = buildCurrentNotification(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NotificationConstants.NOTIFICATION_ID, notification)
    }

    suspend fun syncServiceState(context: Context) {
        val app = context.applicationContext as PinListApp
        val enabled = app.repository.isPinningEnabled()
        val hasPerm = hasNotificationPermission(context)

        if (enabled && hasPerm) {
            startOrRefreshService(context)
        } else {
            stopServiceAndClear(context)
        }
    }

    suspend fun startOrRefreshService(context: Context) {
        if (!hasNotificationPermission(context)) return
        PinNotificationBuilder.ensureChannel(context)
        val serviceIntent = Intent(context, PinListForegroundService::class.java).apply {
            action = NotificationConstants.ACTION_REFRESH_NOTIFICATION
        }
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Exception) {
            // Fallback on Android 12+ if background FGS start is restricted; still posts notification.
            postOrUpdateNotification(context)
        }
    }

    fun stopServiceAndClear(context: Context) {
        context.stopService(Intent(context, PinListForegroundService::class.java))
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.cancel(NotificationConstants.NOTIFICATION_ID)
    }
}
