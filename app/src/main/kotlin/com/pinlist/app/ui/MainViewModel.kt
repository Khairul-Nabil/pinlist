package com.pinlist.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pinlist.app.PinListApp
import com.pinlist.app.audio.VoicePlaybackState
import com.pinlist.app.audio.VoiceRecordingState
import com.pinlist.app.cloud.SyncState
import com.pinlist.app.data.AuthSession
import com.pinlist.app.data.NoteEntity
import com.pinlist.app.data.TaskEntity
import com.pinlist.app.data.VoiceClipItem
import com.pinlist.app.notification.NotificationHelper
import com.pinlist.app.update.UpdateInfo
import com.pinlist.app.update.UpdateState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SystemStatus(
    val hasNotificationPermission: Boolean = true,
    val isIgnoringBatteryOptimizations: Boolean = true,
)

data class PinListUiState(
    val activeTasks: List<TaskEntity> = emptyList(),
    val completedTasks: List<TaskEntity> = emptyList(),
    val notes: List<NoteEntity> = emptyList(),
    val isPinningEnabled: Boolean = true,
    val systemStatus: SystemStatus = SystemStatus(),
    val authSession: AuthSession? = null,
    val syncState: SyncState = SyncState.SignedOut,
    val updateState: UpdateState = UpdateState.Idle,
    val voiceRecordingState: VoiceRecordingState = VoiceRecordingState(),
    val voicePlaybackState: VoicePlaybackState = VoicePlaybackState(),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PinListApp
    private val repository = app.repository
    private val noteRepository = app.noteRepository
    private val voiceAudioManager = app.voiceAudioManager
    private val syncManager = app.syncManager
    private val appUpdater = app.appUpdater
    private val systemStatusFlow = MutableStateFlow(readSystemStatus())

    private val localAndAuthFlow = combine(
        repository.allTasksFlow,
        repository.isPinningEnabledFlow,
        systemStatusFlow,
        repository.authSessionFlow,
        syncManager.syncState,
    ) { tasks, pinningEnabled, status, authSession, syncState ->
        PinListUiState(
            activeTasks = tasks.filter { !it.isCompleted },
            completedTasks = tasks.filter { it.isCompleted }
                .sortedWith(compareByDescending<TaskEntity> { it.updatedAt }.thenByDescending { it.createdAt }),
            isPinningEnabled = pinningEnabled,
            systemStatus = status,
            authSession = authSession,
            syncState = syncState,
        )
    }

    val uiState: StateFlow<PinListUiState> = combine(
        localAndAuthFlow,
        noteRepository.allNotesFlow,
        appUpdater.updateState,
        voiceAudioManager.recordingState,
        voiceAudioManager.playbackState,
    ) { baseState, notes, updateState, recordingState, playbackState ->
        baseState.copy(
            notes = notes,
            updateState = updateState,
            voiceRecordingState = recordingState,
            voicePlaybackState = playbackState,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PinListUiState(systemStatus = readSystemStatus()),
    )

    init {
        viewModelScope.launch {
            repository.seedInitialTasksIfNeeded()
            NotificationHelper.syncServiceState(app)
            syncManager.syncNow()
            syncManager.ensureRealtimeRunning()
            appUpdater.checkForUpdates(force = false)
        }
    }

    fun refreshSystemStatusAndSync() {
        systemStatusFlow.value = readSystemStatus()
        viewModelScope.launch {
            NotificationHelper.syncServiceState(app)
            syncManager.syncNow()
            appUpdater.checkForUpdates(force = false)
        }
    }

    fun checkForUpdates() {
        appUpdater.checkForUpdatesAsync(force = true)
    }

    fun downloadUpdate(info: UpdateInfo, onReadyToInstall: (File) -> Unit) {
        viewModelScope.launch {
            val file = appUpdater.downloadUpdate(info)
            if (file != null) {
                onReadyToInstall(file)
            }
        }
    }

    fun buildInstallIntent(apkFile: File): Intent = appUpdater.buildInstallIntent(apkFile)

    suspend fun createGitHubSignInUri(): Uri = syncManager.createGitHubSignInUri()

    fun handleAuthCallback(uri: Uri) {
        viewModelScope.launch {
            syncManager.handleAuthCallbackUri(uri)
            NotificationHelper.postOrUpdateNotification(app)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            syncManager.signOut()
        }
    }

    fun syncNow() {
        syncManager.requestSyncAsync()
    }

    fun addTask(title: String) {
        viewModelScope.launch {
            if (repository.addTask(title) != null) {
                NotificationHelper.syncServiceState(app)
                syncManager.requestSyncAsync()
            }
        }
    }

    fun toggleTask(taskId: Long) {
        viewModelScope.launch {
            repository.toggleTask(taskId)
            NotificationHelper.postOrUpdateNotification(app)
            syncManager.requestSyncAsync()
        }
    }

    fun updateTaskTitle(taskId: Long, newTitle: String) {
        viewModelScope.launch {
            if (repository.updateTaskTitle(taskId, newTitle)) {
                NotificationHelper.postOrUpdateNotification(app)
                syncManager.requestSyncAsync()
            }
        }
    }

    fun moveTaskUp(taskId: Long) {
        viewModelScope.launch {
            if (repository.moveTaskUp(taskId)) {
                NotificationHelper.postOrUpdateNotification(app)
                syncManager.requestSyncAsync()
            }
        }
    }

    fun moveTaskDown(taskId: Long) {
        viewModelScope.launch {
            if (repository.moveTaskDown(taskId)) {
                NotificationHelper.postOrUpdateNotification(app)
                syncManager.requestSyncAsync()
            }
        }
    }

    fun reorderActiveTasks(orderedIds: List<Long>) {
        viewModelScope.launch {
            repository.reorderActiveTasks(orderedIds)
            NotificationHelper.postOrUpdateNotification(app)
            syncManager.requestSyncAsync()
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            NotificationHelper.postOrUpdateNotification(app)
            syncManager.requestSyncAsync()
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            repository.clearCompleted()
            NotificationHelper.postOrUpdateNotification(app)
            syncManager.requestSyncAsync()
        }
    }

    fun setPinningEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPinningEnabled(enabled)
            NotificationHelper.syncServiceState(app)
        }
    }

    fun saveNote(note: NoteEntity) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                noteRepository.saveNote(note)
                syncManager.requestSyncAsync()
            }
        }
    }

    fun toggleNotePinned(noteId: Long) {
        viewModelScope.launch {
            noteRepository.togglePinned(noteId)
            syncManager.requestSyncAsync()
        }
    }

    fun setNoteGroup(noteId: Long, groupName: String) {
        viewModelScope.launch {
            noteRepository.setNoteGroup(noteId, groupName)
            syncManager.requestSyncAsync()
        }
    }

    fun renameNoteGroup(oldName: String, newName: String) {
        viewModelScope.launch {
            noteRepository.renameGroup(oldName, newName)
            syncManager.requestSyncAsync()
        }
    }

    fun clearNoteGroup(groupName: String) {
        viewModelScope.launch {
            noteRepository.clearGroup(groupName)
            syncManager.requestSyncAsync()
        }
    }

    fun moveNoteUp(noteId: Long) {
        viewModelScope.launch {
            if (noteRepository.moveNoteUp(noteId)) {
                syncManager.requestSyncAsync()
            }
        }
    }

    fun moveNoteDown(noteId: Long) {
        viewModelScope.launch {
            if (noteRepository.moveNoteDown(noteId)) {
                syncManager.requestSyncAsync()
            }
        }
    }

    fun moveNoteToTop(noteId: Long) {
        viewModelScope.launch {
            if (noteRepository.moveNoteToTop(noteId)) {
                syncManager.requestSyncAsync()
            }
        }
    }

    fun moveNoteToBottom(noteId: Long) {
        viewModelScope.launch {
            if (noteRepository.moveNoteToBottom(noteId)) {
                syncManager.requestSyncAsync()
            }
        }
    }

    fun reorderNotes(orderedIds: List<Long>) {
        viewModelScope.launch {
            noteRepository.reorderNotes(orderedIds)
            syncManager.requestSyncAsync()
        }
    }

    fun deleteNote(noteId: Long, remoteId: String = "") {
        viewModelScope.launch {
            withContext(NonCancellable) {
                noteRepository.deleteNote(noteId, remoteId)
                syncManager.requestSyncAsync()
            }
        }
    }

    fun startVoiceRecording(noteRemoteId: String): Boolean =
        voiceAudioManager.startRecording(noteRemoteId).isSuccess

    fun stopVoiceRecording(): VoiceClipItem? = voiceAudioManager.stopRecording()

    fun cancelVoiceRecording() {
        voiceAudioManager.cancelRecording()
    }

    fun togglePlayVoiceClip(clip: VoiceClipItem) {
        voiceAudioManager.togglePlay(clip, syncManager::downloadVoiceClip)
    }

    fun deleteVoiceClips(clips: List<VoiceClipItem>) {
        clips.forEach { voiceAudioManager.deleteLocalClipFile(it) }
        syncManager.deleteVoiceStorageObjectsAsync(clips.map { it.storagePath })
    }

    private fun readSystemStatus(): SystemStatus {
        val hasNotif = NotificationHelper.hasNotificationPermission(app)
        val powerManager = app.getSystemService(PowerManager::class.java)
        val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(app.packageName) ?: true
        return SystemStatus(
            hasNotificationPermission = hasNotif,
            isIgnoringBatteryOptimizations = ignoringBattery,
        )
    }
}
