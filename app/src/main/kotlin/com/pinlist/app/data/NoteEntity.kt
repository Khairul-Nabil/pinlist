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
    val done: Boolean = false,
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
                SpecialNoteRow(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    left = obj.optString("left", ""),
                    right = obj.optString("right", ""),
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
                    put("done", row.done)
                },
            )
        }
        return arr.toString()
    }
}
