package com.pinlist.app

import android.app.Application
import com.pinlist.app.cloud.CloudSyncManager
import com.pinlist.app.data.PinListDatabase
import com.pinlist.app.data.PinListPreferences
import com.pinlist.app.data.TaskRepository
import com.pinlist.app.update.AppUpdater

class PinListApp : Application() {
    val repository: TaskRepository by lazy {
        val db = PinListDatabase.getInstance(this)
        val prefs = PinListPreferences(this)
        TaskRepository(db.taskDao(), prefs)
    }

    val syncManager: CloudSyncManager by lazy {
        CloudSyncManager(this, repository)
    }

    val appUpdater: AppUpdater by lazy {
        AppUpdater(this)
    }
}
