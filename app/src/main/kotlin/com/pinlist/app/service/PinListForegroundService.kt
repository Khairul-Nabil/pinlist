package com.pinlist.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.pinlist.app.PinListApp
import com.pinlist.app.notification.NotificationConstants
import com.pinlist.app.notification.NotificationHelper
import com.pinlist.app.notification.PinNotificationBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PinListForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var observerJob: Job? = null
    private var updateCheckJob: Job? = null
    @Volatile
    private var cachedNotification: Notification? = null

    override fun onCreate() {
        super.onCreate()
        PinNotificationBuilder.ensureChannel(this)
        observeRepositoryChanges()
        (applicationContext as PinListApp).syncManager.ensureRealtimeRunning()
        startPeriodicUpdateChecks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val immediateNotification = cachedNotification ?: NotificationHelper.buildPlaceholderNotification(this)
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NotificationConstants.NOTIFICATION_ID,
            immediateNotification,
            fgType,
        )

        serviceScope.launch {
            refreshForegroundNotification()
        }
        (applicationContext as PinListApp).syncManager.ensureRealtimeRunning()

        return START_STICKY
    }

    private fun observeRepositoryChanges() {
        observerJob?.cancel()
        val repository = (applicationContext as PinListApp).repository
        observerJob = serviceScope.launch {
            combine(
                repository.allTasksFlow,
                repository.isPinningEnabledFlow,
            ) { _, enabled -> enabled }.collect { enabled ->
                if (!enabled) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    refreshForegroundNotification()
                }
            }
        }
    }

    private suspend fun refreshForegroundNotification() {
        val repository = (applicationContext as PinListApp).repository
        if (!repository.isPinningEnabled() || !NotificationHelper.hasNotificationPermission(this)) {
            return
        }
        val notification = NotificationHelper.buildCurrentNotification(this)
        cachedNotification = notification
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NotificationConstants.NOTIFICATION_ID, notification)
    }

    private fun startPeriodicUpdateChecks() {
        updateCheckJob?.cancel()
        val updater = (applicationContext as PinListApp).appUpdater
        updateCheckJob = serviceScope.launch {
            while (isActive) {
                updater.checkForUpdates(force = false)
                delay(6 * 60 * 60 * 1000L)
            }
        }
    }

    override fun onDestroy() {
        observerJob?.cancel()
        updateCheckJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
