package com.pinlist.app.cloud

import android.content.Context
import android.net.Uri
import com.pinlist.app.audio.VoiceAudioManager
import com.pinlist.app.data.AuthSession
import com.pinlist.app.data.NoteItemsCodec
import com.pinlist.app.data.NoteRepository
import com.pinlist.app.data.NoteTypes
import com.pinlist.app.data.TaskRepository
import com.pinlist.app.data.VoiceClipItem
import com.pinlist.app.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

sealed interface SyncState {
    data object SignedOut : SyncState
    data object Syncing : SyncState
    data object Live : SyncState
    data class Error(val message: String) : SyncState
}

class CloudSyncManager(
    private val appContext: Context,
    private val repository: TaskRepository,
    private val noteRepository: NoteRepository,
    private val client: SupabaseClient = SupabaseClient(),
    private val voiceAudioManager: VoiceAudioManager = VoiceAudioManager(appContext),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.SignedOut)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private var realtimeJob: Job? = null
    private var activeSocket: WebSocket? = null
    private var currentRealtimeUserId: String? = null
    @Volatile
    private var lastHandledAuthUri: String? = null
    @Volatile
    private var syncPendingReschedule: Boolean = false
    private var activeSyncJob: Job? = null

    init {
        scope.launch {
            repository.authSessionFlow
                .distinctUntilChangedBy { it?.userId }
                .collect { session ->
                    if (session == null) {
                        stopRealtimeInternal()
                        if (_syncState.value !is SyncState.Error && _syncState.value != SyncState.Syncing) {
                            _syncState.value = SyncState.SignedOut
                        }
                    } else {
                        syncNow()
                        ensureRealtimeRunning()
                    }
                }
        }
    }

    suspend fun createGitHubSignInUri(): Uri = withContext(Dispatchers.IO) {
        val verifier = client.generatePkceVerifier()
        repository.savePkceVerifier(verifier)
        client.buildGitHubAuthUri(verifier)
    }

    suspend fun handleAuthCallbackUri(uri: Uri): Result<AuthSession> = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        if (uriString == lastHandledAuthUri) {
            val existing = repository.getAuthSession()
            if (existing != null) return@withContext Result.success(existing)
        }
        lastHandledAuthUri = uriString
        _syncState.value = SyncState.Syncing

        runCatching {
            val fragmentParams = parseFragment(uri.fragment)
            val errorDesc = uri.getQueryParameter("error_description")
                ?: uri.getQueryParameter("error")
                ?: fragmentParams["error_description"]
                ?: fragmentParams["error"]
            if (!errorDesc.isNullOrBlank()) {
                throw IllegalStateException(errorDesc)
            }

            val code = uri.getQueryParameter("code")
            val session = if (!code.isNullOrBlank()) {
                val verifier = repository.consumePkceVerifier()
                    ?: throw IllegalStateException("Missing PKCE verifier; please retry sign-in.")
                client.exchangePkceCode(code, verifier)
            } else {
                val accessToken = fragmentParams["access_token"]
                val refreshToken = fragmentParams["refresh_token"]
                val expiresIn = fragmentParams["expires_in"]?.toLongOrNull() ?: 3600L
                if (accessToken.isNullOrBlank() || refreshToken.isNullOrBlank()) {
                    throw IllegalStateException("Auth callback missing code or token.")
                }
                client.fetchUserFromAccessToken(accessToken, refreshToken, expiresIn)
            }

            repository.saveAuthSession(session)
            syncNow()
            ensureRealtimeRunning()
            session
        }.onFailure { err ->
            val msg = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
            _syncState.value = SyncState.Error(msg)
        }
    }

    suspend fun signOut() {
        stopRealtimeInternal()
        repository.clearAuthSession()
        _syncState.value = SyncState.SignedOut
    }

    fun requestSyncAsync() {
        syncPendingReschedule = true
        if (activeSyncJob?.isActive == true) return
        activeSyncJob = scope.launch {
            while (syncPendingReschedule) {
                syncPendingReschedule = false
                syncNow()
            }
        }
    }

    fun ensureRealtimeRunning() {
        scope.launch {
            val session = repository.getAuthSession() ?: return@launch
            if (realtimeJob?.isActive == true && currentRealtimeUserId == session.userId) {
                return@launch
            }
            startRealtimeInternal(session.userId)
        }
    }

    suspend fun syncNow(): Boolean = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val session = ensureValidSession() ?: return@withLock false
            _syncState.value = SyncState.Syncing

            return@withLock try {
                // 1. Push pending local creates, edits, toggles, reorders, and deletes first.
                val pending = repository.getPendingSyncTasks()
                val toDelete = pending.filter { it.isDeleted }
                val toUpsert = pending.filter { !it.isDeleted }

                if (toDelete.isNotEmpty()) {
                    val deleteVersions = toDelete.map { it.id to it.updatedAt }
                    client.deleteTasks(session.accessToken, toDelete.map { it.remoteId })
                    repository.hardDeleteSyncedTombstonesIfUnchanged(deleteVersions)
                }
                if (toUpsert.isNotEmpty()) {
                    val upsertVersions = toUpsert.map { it.id to it.updatedAt }
                    client.upsertTasks(session.accessToken, session.userId, toUpsert)
                    repository.markTasksSyncedIfUnchanged(upsertVersions)
                }

                // 2. Pull cloud state and reconcile into Room only if no new local edits happened mid-flight.
                if (repository.getPendingSyncTasks().isEmpty()) {
                    val cloudTasks = client.fetchAllTasks(session.accessToken)
                    if (repository.getPendingSyncTasks().isEmpty()) {
                        val changed = repository.reconcileFromCloud(cloudTasks)
                        if (changed) {
                            NotificationHelper.postOrUpdateNotification(appContext)
                        }
                    }
                } else {
                    syncPendingReschedule = true
                }

                // 3. Push pending local notes.
                val pendingNotes = noteRepository.getPendingSyncNotes()
                val notesToDelete = pendingNotes.filter { it.isDeleted }
                val notesToUpsert = pendingNotes.filter { !it.isDeleted }

                if (notesToDelete.isNotEmpty()) {
                    val deleteVersions = notesToDelete.map { it.id to it.updatedAt }
                    val voiceStorageToDelete = notesToDelete
                        .filter { it.noteType == NoteTypes.VOICE }
                        .flatMap { NoteItemsCodec.parseVoiceClips(it.itemsJson) }
                    if (voiceStorageToDelete.isNotEmpty()) {
                        runCatching {
                            client.deleteVoiceObjects(
                                session.accessToken,
                                voiceStorageToDelete.map { it.storagePath },
                            )
                        }
                        voiceStorageToDelete.forEach { voiceAudioManager.deleteLocalClipFile(it) }
                    }
                    client.deleteNotes(session.accessToken, notesToDelete.map { it.remoteId })
                    noteRepository.hardDeleteSyncedTombstonesIfUnchanged(deleteVersions)
                }
                if (notesToUpsert.isNotEmpty()) {
                    val upsertVersions = notesToUpsert.map { it.id to it.updatedAt }
                    val preparedNotes = notesToUpsert.map { note ->
                        if (note.noteType != NoteTypes.VOICE) {
                            note
                        } else {
                            val clips = NoteItemsCodec.parseVoiceClips(note.itemsJson)
                            var anyUploaded = false
                            val updatedClips = clips.map { clip ->
                                if (clip.storagePath.isNotBlank()) {
                                    clip
                                } else {
                                    val localFile = voiceAudioManager.localFileForClip(clip)
                                    if (localFile.exists() && localFile.length() > 0L) {
                                        val ext = VoiceAudioManager.extensionForClip(clip)
                                        val storagePath = "${session.userId}/${note.remoteId}/${clip.id}.$ext"
                                        client.uploadVoiceAudio(
                                            accessToken = session.accessToken,
                                            storagePath = storagePath,
                                            file = localFile,
                                            mimeType = clip.mimeType,
                                        )
                                        anyUploaded = true
                                        clip.copy(storagePath = storagePath)
                                    } else {
                                        clip
                                    }
                                }
                            }
                            if (anyUploaded) {
                                val newItemsJson = NoteItemsCodec.encodeVoiceClips(updatedClips)
                                noteRepository.updateVoiceClipPathsIfUnchanged(
                                    id = note.id,
                                    itemsJson = newItemsJson,
                                    expectedUpdatedAt = note.updatedAt,
                                )
                                note.copy(itemsJson = newItemsJson)
                            } else {
                                note
                            }
                        }
                    }
                    client.upsertNotes(session.accessToken, session.userId, preparedNotes)
                    noteRepository.markNotesSyncedIfUnchanged(upsertVersions)
                }

                // 4. Pull cloud notes and reconcile into Room.
                if (noteRepository.getPendingSyncNotes().isEmpty()) {
                    val cloudNotes = client.fetchAllNotes(session.accessToken)
                    if (noteRepository.getPendingSyncNotes().isEmpty()) {
                        noteRepository.reconcileFromCloud(cloudNotes)
                    }
                } else {
                    syncPendingReschedule = true
                }

                _syncState.value = SyncState.Live
                true
            } catch (authEx: SupabaseAuthException) {
                if (authEx.statusCode == 401 || authEx.statusCode == 403) {
                    _syncState.value = SyncState.Error("Auth denied (${authEx.statusCode})")
                } else {
                    _syncState.value = SyncState.Error(authEx.message ?: "Sync failed")
                }
                false
            } catch (ex: Exception) {
                _syncState.value = SyncState.Error(ex.message ?: "Offline")
                false
            }
        }
    }

    suspend fun downloadVoiceClip(clip: VoiceClipItem, destFile: File): Boolean =
        withContext(Dispatchers.IO) {
            if (clip.storagePath.isBlank()) return@withContext false
            val session = ensureValidSession() ?: return@withContext false
            runCatching {
                client.downloadVoiceAudio(session.accessToken, clip.storagePath, destFile)
            }.getOrDefault(false)
        }

    fun deleteVoiceStorageObjectsAsync(storagePaths: List<String>) {
        val paths = storagePaths.filter { it.isNotBlank() }
        if (paths.isEmpty()) return
        scope.launch {
            val session = ensureValidSession() ?: return@launch
            runCatching {
                client.deleteVoiceObjects(session.accessToken, paths)
            }
        }
    }

    private suspend fun ensureValidSession(): AuthSession? {
        val session = repository.getAuthSession() ?: return null
        val now = System.currentTimeMillis()
        if (session.expiresAtMs - now > 60_000L) {
            return session
        }
        return try {
            val refreshed = client.refreshSession(session.refreshToken)
            repository.saveAuthSession(refreshed)
            sendAccessTokenToActiveSocket(refreshed.accessToken)
            refreshed
        } catch (authEx: SupabaseAuthException) {
            if (authEx.statusCode == 400 || authEx.statusCode == 401) {
                repository.clearAuthSession()
                _syncState.value = SyncState.SignedOut
            }
            null
        } catch (_: Exception) {
            session
        }
    }

    private fun startRealtimeInternal(userId: String) {
        realtimeJob?.cancel()
        activeSocket?.close(1000, "Restart")
        currentRealtimeUserId = userId

        realtimeJob = scope.launch {
            var backoffMs = 2_000L
            while (isActive) {
                val session = ensureValidSession()
                if (session == null) {
                    delay(5_000L)
                    continue
                }

                val disconnectedSignal = kotlinx.coroutines.CompletableDeferred<Unit>()
                var heartbeatJob: Job? = null

                val socket = client.openRealtimeSocket(
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            backoffMs = 2_000L
                            webSocket.send(buildJoinMessage("realtime:public:tasks", "tasks", session.accessToken, "1"))
                            webSocket.send(buildJoinMessage("realtime:public:notes", "notes", session.accessToken, "2"))

                            heartbeatJob = scope.launch {
                                while (isActive) {
                                    delay(25_000L)
                                    // Keep the Realtime channel JWT fresh across multi-hour sessions.
                                    ensureValidSession()
                                    val hb = JSONObject().apply {
                                        put("topic", "phoenix")
                                        put("event", "heartbeat")
                                        put("payload", JSONObject())
                                        put("ref", "hb")
                                    }
                                    webSocket.send(hb.toString())
                                }
                            }
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                            val event = msg.optString("event")
                            if (event == "postgres_changes") {
                                requestSyncAsync()
                            } else if (event == "phx_reply") {
                                val status = msg.optJSONObject("payload")?.optString("status")
                                if (status == "ok" && msg.optString("topic") == "realtime:public:tasks") {
                                    _syncState.value = SyncState.Live
                                }
                            }
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            heartbeatJob?.cancel()
                            if (!disconnectedSignal.isCompleted) {
                                disconnectedSignal.complete(Unit)
                            }
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            heartbeatJob?.cancel()
                            if (!disconnectedSignal.isCompleted) {
                                disconnectedSignal.complete(Unit)
                            }
                        }
                    },
                )
                activeSocket = socket

                disconnectedSignal.await()
                heartbeatJob?.cancel()
                if (!isActive) break
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
            }
        }
    }

    private fun stopRealtimeInternal() {
        realtimeJob?.cancel()
        realtimeJob = null
        currentRealtimeUserId = null
        activeSocket?.close(1000, "Signed out")
        activeSocket = null
    }

    private fun buildJoinMessage(topic: String, table: String, accessToken: String, ref: String): String {
        return JSONObject().apply {
            put("topic", topic)
            put("event", "phx_join")
            put(
                "payload",
                JSONObject().apply {
                    put(
                        "config",
                        JSONObject().apply {
                            put("broadcast", JSONObject().put("self", false))
                            put("presence", JSONObject().put("key", ""))
                            put(
                                "postgres_changes",
                                JSONArray().put(
                                    JSONObject().apply {
                                        put("event", "*")
                                        put("schema", "public")
                                        put("table", table)
                                    },
                                ),
                            )
                        },
                    )
                    put("access_token", accessToken)
                },
            )
            put("ref", ref)
        }.toString()
    }

    private fun sendAccessTokenToActiveSocket(accessToken: String) {
        listOf("realtime:public:tasks", "realtime:public:notes").forEach { topic ->
            val msg = JSONObject().apply {
                put("topic", topic)
                put("event", "access_token")
                put("payload", JSONObject().put("access_token", accessToken))
                put("ref", "token_refresh")
            }
            activeSocket?.send(msg.toString())
        }
    }

    private fun parseFragment(fragment: String?): Map<String, String> {
        if (fragment.isNullOrBlank()) return emptyMap()
        return fragment.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null
            else Uri.decode(part.substring(0, idx)) to Uri.decode(part.substring(idx + 1))
        }.toMap()
    }
}
