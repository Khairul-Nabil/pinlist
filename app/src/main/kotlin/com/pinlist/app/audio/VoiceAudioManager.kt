package com.pinlist.app.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.pinlist.app.data.VoiceClipItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val targetNoteRemoteId: String? = null,
    val clipId: String? = null,
    val elapsedMs: Long = 0L,
)

data class VoicePlaybackState(
    val playingClipId: String? = null,
    val loadingClipId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null,
)

class VoiceAudioManager(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val voiceDir: File by lazy {
        File(appContext.filesDir, "voice_notes").apply { mkdirs() }
    }

    private val _recordingState = MutableStateFlow(VoiceRecordingState())
    val recordingState: StateFlow<VoiceRecordingState> = _recordingState.asStateFlow()

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    private var mediaRecorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartedAtMs: Long = 0L
    private var recordingTickerJob: Job? = null

    private var mediaPlayer: MediaPlayer? = null
    private var playbackTickerJob: Job? = null
    private var loadJob: Job? = null

    fun localFileForClip(clip: VoiceClipItem): File {
        val ext = extensionForClip(clip)
        return File(voiceDir, "${clip.id}.$ext")
    }

    fun startRecording(noteRemoteId: String): Result<String> {
        stopPlayback()
        cleanupRecorder(deleteFile = true)

        val clipId = UUID.randomUUID().toString()
        val outFile = File(voiceDir, "$clipId.m4a")
        return runCatching {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44_100)
                setAudioEncodingBitRate(96_000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder
            recordingFile = outFile
            recordingStartedAtMs = SystemClock.elapsedRealtime()
            _recordingState.value = VoiceRecordingState(
                isRecording = true,
                targetNoteRemoteId = noteRemoteId,
                clipId = clipId,
                elapsedMs = 0L,
            )
            recordingTickerJob = scope.launch {
                while (isActive) {
                    delay(100L)
                    _recordingState.value = _recordingState.value.copy(
                        elapsedMs = (SystemClock.elapsedRealtime() - recordingStartedAtMs).coerceAtLeast(0L),
                    )
                }
            }
            clipId
        }.onFailure {
            cleanupRecorder(deleteFile = true)
            _recordingState.value = VoiceRecordingState()
        }
    }

    fun stopRecording(): VoiceClipItem? {
        val state = _recordingState.value
        val clipId = state.clipId
        val outFile = recordingFile
        val elapsed = (SystemClock.elapsedRealtime() - recordingStartedAtMs).coerceAtLeast(300L)

        recordingTickerJob?.cancel()
        recordingTickerJob = null

        val stoppedCleanly = runCatching {
            mediaRecorder?.stop()
            true
        }.getOrDefault(false)
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        recordingFile = null
        _recordingState.value = VoiceRecordingState()

        if (!stoppedCleanly || clipId == null || outFile == null || !outFile.exists() || outFile.length() == 0L) {
            runCatching { outFile?.delete() }
            return null
        }
        return VoiceClipItem(
            id = clipId,
            label = "",
            storagePath = "",
            mimeType = "audio/mp4",
            durationMs = elapsed,
        )
    }

    fun cancelRecording() {
        cleanupRecorder(deleteFile = true)
        _recordingState.value = VoiceRecordingState()
    }

    fun togglePlay(
        clip: VoiceClipItem,
        downloadToFile: suspend (VoiceClipItem, File) -> Boolean,
    ) {
        val current = _playbackState.value
        val activePlayer = mediaPlayer
        if (current.playingClipId == clip.id && activePlayer != null) {
            if (activePlayer.isPlaying) {
                runCatching { activePlayer.pause() }
                playbackTickerJob?.cancel()
                _playbackState.value = current.copy(
                    isPlaying = false,
                    positionMs = runCatching { activePlayer.currentPosition.toLong() }.getOrDefault(current.positionMs),
                )
            } else {
                runCatching { activePlayer.start() }
                _playbackState.value = current.copy(isPlaying = true, errorMessage = null)
                startPlaybackTicker(clip.id)
            }
            return
        }

        stopPlayback()
        _playbackState.value = VoicePlaybackState(loadingClipId = clip.id)

        loadJob = scope.launch {
            val localFile = localFileForClip(clip)
            val ready = withContext(Dispatchers.IO) {
                if (localFile.exists() && localFile.length() > 0L) {
                    true
                } else if (clip.storagePath.isBlank()) {
                    false
                } else {
                    val tmpFile = File(voiceDir, "${clip.id}.tmp")
                    val ok = downloadToFile(clip, tmpFile)
                    if (ok && tmpFile.exists() && tmpFile.length() > 0L) {
                        if (localFile.exists()) localFile.delete()
                        tmpFile.renameTo(localFile)
                    } else {
                        runCatching { tmpFile.delete() }
                        false
                    }
                }
            }

            if (!isActive) return@launch
            if (!ready || !localFile.exists()) {
                _playbackState.value = VoicePlaybackState(
                    errorMessage = if (clip.storagePath.isBlank()) "Audio file missing" else "Unable to load audio",
                )
                return@launch
            }

            val player = MediaPlayer()
            val prepared = runCatching {
                player.setDataSource(localFile.absolutePath)
                withContext(Dispatchers.IO) { player.prepare() }
                player.setOnCompletionListener {
                    playbackTickerJob?.cancel()
                    runCatching { player.release() }
                    if (mediaPlayer === player) {
                        mediaPlayer = null
                    }
                    _playbackState.value = VoicePlaybackState()
                }
                player.setOnErrorListener { mp, _, _ ->
                    playbackTickerJob?.cancel()
                    runCatching { mp.release() }
                    if (mediaPlayer === mp) {
                        mediaPlayer = null
                    }
                    _playbackState.value = VoicePlaybackState(errorMessage = "Playback error")
                    true
                }
                player.start()
            }

            if (prepared.isFailure || !isActive) {
                runCatching { player.release() }
                if (isActive) {
                    _playbackState.value = VoicePlaybackState(errorMessage = "Unable to play audio")
                }
                return@launch
            }

            mediaPlayer = player
            val resolvedDuration = runCatching { player.duration.toLong() }
                .getOrDefault(clip.durationMs)
                .coerceAtLeast(clip.durationMs)
            _playbackState.value = VoicePlaybackState(
                playingClipId = clip.id,
                loadingClipId = null,
                isPlaying = true,
                positionMs = 0L,
                durationMs = resolvedDuration,
            )
            startPlaybackTicker(clip.id)
        }
    }

    fun seekTo(clipId: String, positionMs: Long) {
        val player = mediaPlayer ?: return
        if (_playbackState.value.playingClipId != clipId) return
        val clamped = positionMs.coerceIn(0L, _playbackState.value.durationMs.coerceAtLeast(0L))
        runCatching { player.seekTo(clamped.toInt()) }
        _playbackState.value = _playbackState.value.copy(positionMs = clamped)
    }

    fun stopPlayback() {
        loadJob?.cancel()
        loadJob = null
        playbackTickerJob?.cancel()
        playbackTickerJob = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        _playbackState.value = VoicePlaybackState()
    }

    fun deleteLocalClipFile(clip: VoiceClipItem) {
        if (_playbackState.value.playingClipId == clip.id || _playbackState.value.loadingClipId == clip.id) {
            stopPlayback()
        }
        runCatching { localFileForClip(clip).delete() }
    }

    private fun startPlaybackTicker(clipId: String) {
        playbackTickerJob?.cancel()
        playbackTickerJob = scope.launch {
            while (isActive) {
                delay(120L)
                val player = mediaPlayer ?: break
                if (_playbackState.value.playingClipId != clipId) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                _playbackState.value = _playbackState.value.copy(positionMs = pos)
            }
        }
    }

    private fun cleanupRecorder(deleteFile: Boolean) {
        recordingTickerJob?.cancel()
        recordingTickerJob = null
        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        if (deleteFile) {
            runCatching { recordingFile?.delete() }
        }
        recordingFile = null
    }

    companion object {
        fun extensionForClip(clip: VoiceClipItem): String {
            val pathLower = clip.storagePath.lowercase()
            val mimeLower = clip.mimeType.lowercase()
            return when {
                pathLower.endsWith(".webm") || mimeLower.contains("webm") -> "webm"
                pathLower.endsWith(".ogg") || mimeLower.contains("ogg") -> "ogg"
                pathLower.endsWith(".mp3") || mimeLower.contains("mpeg") -> "mp3"
                pathLower.endsWith(".wav") || mimeLower.contains("wav") -> "wav"
                else -> "m4a"
            }
        }
    }
}
