package com.pinlist.app

import android.app.Application
import com.pinlist.app.audio.VoiceAudioManager
import com.pinlist.app.cloud.CloudSyncManager
import com.pinlist.app.data.NoteRepository
import com.pinlist.app.data.PinListDatabase
import com.pinlist.app.data.PinListPreferences
import com.pinlist.app.data.TaskRepository
import com.pinlist.app.update.AppUpdater

class PinListApp : Application() {
    private val database: PinListDatabase by lazy {
        PinListDatabase.getInstance(this)
    }

    val repository: TaskRepository by lazy {
        val prefs = PinListPreferences(this)
        TaskRepository(database.taskDao(), prefs)
    }

    val noteRepository: NoteRepository by lazy {
        NoteRepository(database.noteDao())
    }

    val voiceAudioManager: VoiceAudioManager by lazy {
        VoiceAudioManager(this)
    }

    val syncManager: CloudSyncManager by lazy {
        CloudSyncManager(this, repository, noteRepository, voiceAudioManager = voiceAudioManager)
    }

    val appUpdater: AppUpdater by lazy {
        AppUpdater(this)
    }
}
