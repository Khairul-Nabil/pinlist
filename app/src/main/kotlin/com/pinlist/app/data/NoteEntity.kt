package com.pinlist.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object NoteTypes {
    const val CHECKLIST = "checklist"
    const val NORMAL = "normal"
    const val SPECIAL = "special"
    const val VOICE = "voice"
}

data class ChecklistNoteItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val done: Boolean = false,
)

data class SpecialNoteRow(
    val id: String = UUID.randomUUID().toString(),
    val left: String = "",
    val right: String = "",
    val extras: List<String> = emptyList(),
    val done: Boolean = false,
)

data class VoiceClipItem(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "",
    val storagePath: String = "",
    val mimeType: String = "audio/mp4",
    val durationMs: Long = 0L,
)

@Entity(
    tableName = "notes",
    indices = [Index(value = ["remoteId"], unique = true)],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val remoteId: String = UUID.randomUUID().toString(),
    val noteType: String = NoteTypes.NORMAL,
    val title: String = "",
    val body: String = "",
    val itemsJson: String = "[]",
    val leftHeader: String = DEFAULT_LEFT_HEADER,
    val rightHeader: String = DEFAULT_RIGHT_HEADER,
    val groupName: String = "",
    val isPinned: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = true,
    val isDeleted: Boolean = false,
) {
    companion object {
        const val DEFAULT_LEFT_HEADER = "Topic / Item / Offer"
        const val DEFAULT_RIGHT_HEADER = "Action / Time / Deadline"
    }
}

object NoteItemsCodec {
    fun parseChecklist(json: String): List<ChecklistNoteItem> {
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                ChecklistNoteItem(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    text = obj.optString("text", ""),
                    done = obj.optBoolean("done", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeChecklist(items: List<ChecklistNoteItem>): String {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("done", item.done)
                },
            )
        }
        return arr.toString()
    }

    fun parseSpecialRows(json: String): List<SpecialNoteRow> {
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                val extrasArr = obj.optJSONArray("extras")
                val extras = if (extrasArr != null) {
                    List(extrasArr.length()) { j -> extrasArr.optString(j, "") }
                } else {
                    emptyList()
                }
                SpecialNoteRow(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    left = obj.optString("left", ""),
                    right = obj.optString("right", ""),
                    extras = extras,
                    done = obj.optBoolean("done", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeSpecialRows(rows: List<SpecialNoteRow>): String {
        val arr = JSONArray()
        for (row in rows) {
            arr.put(
                JSONObject().apply {
                    put("id", row.id)
                    put("left", row.left)
                    put("right", row.right)
                    if (row.extras.isNotEmpty()) {
                        put("extras", JSONArray(row.extras))
                    }
                    put("done", row.done)
                },
            )
        }
        return arr.toString()
    }

    fun parseExtraHeaders(body: String): List<String> {
        val trimmed = body.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        return runCatching {
            val arr = JSONArray(trimmed)
            List(arr.length()) { idx -> arr.optString(idx, "") }
        }.getOrDefault(emptyList())
    }

    fun encodeExtraHeaders(headers: List<String>): String {
        if (headers.isEmpty()) return ""
        return JSONArray(headers).toString()
    }

    fun parseVoiceClips(json: String): List<VoiceClipItem> {
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                VoiceClipItem(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    label = obj.optString("label", ""),
                    storagePath = obj.optString("storage_path", ""),
                    mimeType = obj.optString("mime_type", "audio/mp4").ifBlank { "audio/mp4" },
                    durationMs = obj.optLong("duration_ms", 0L).coerceAtLeast(0L),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeVoiceClips(clips: List<VoiceClipItem>): String {
        val arr = JSONArray()
        for (clip in clips) {
            arr.put(
                JSONObject().apply {
                    put("id", clip.id)
                    put("label", clip.label)
                    put("storage_path", clip.storagePath)
                    put("mime_type", clip.mimeType)
                    put("duration_ms", clip.durationMs)
                },
            )
        }
        return arr.toString()
    }
}
