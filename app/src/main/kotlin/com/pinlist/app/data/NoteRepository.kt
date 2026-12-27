package com.pinlist.app.data

import kotlinx.coroutines.flow.Flow

class NoteRepository(private val noteDao: NoteDao) {
    val allNotesFlow: Flow<List<NoteEntity>> = noteDao.observeAllNotes()

    suspend fun saveNote(note: NoteEntity): Long {
        val now = System.currentTimeMillis()
        val existingId = if (note.id != 0L) {
            note.id
        } else {
            noteDao.findByRemoteId(note.remoteId)?.id ?: 0L
        }
        return if (existingId == 0L) {
            val topOrder = noteDao.getMinSortOrderForBucket(
                isPinned = note.isPinned,
                groupName = if (note.isPinned) "" else note.groupName,
            ) - 1
            noteDao.insert(
                note.copy(
                    sortOrder = topOrder,
                    createdAt = now,
                    updatedAt = now,
                    pendingSync = true,
                    isDeleted = false,
                ),
            )
        } else {
            noteDao.update(
                note.copy(
                    id = existingId,
                    updatedAt = now,
                    pendingSync = true,
                    isDeleted = false,
                ),
            )
            existingId
        }
    }

    suspend fun togglePinned(noteId: Long) {
        noteDao.togglePinned(noteId)
    }

    suspend fun setNoteGroup(noteId: Long, rawGroupName: String) {
        noteDao.updateGroupName(noteId, rawGroupName.trim())
    }

    suspend fun renameGroup(oldName: String, rawNewName: String) {
        val newName = rawNewName.trim()
        if (newName.isNotEmpty() && newName != oldName) {
            noteDao.renameGroup(oldName, newName)
        }
    }

    suspend fun clearGroup(groupName: String) {
        noteDao.clearGroup(groupName)
    }

    suspend fun moveNoteUp(noteId: Long): Boolean = noteDao.moveNote(noteId, -1)

    suspend fun moveNoteDown(noteId: Long): Boolean = noteDao.moveNote(noteId, +1)

    suspend fun moveNoteToTop(noteId: Long): Boolean = noteDao.moveNoteToEdge(noteId, toTop = true)

    suspend fun moveNoteToBottom(noteId: Long): Boolean = noteDao.moveNoteToEdge(noteId, toTop = false)

    suspend fun reorderNotes(orderedIds: List<Long>) = noteDao.reorderNotes(orderedIds)

    suspend fun deleteNote(noteId: Long, remoteId: String = "") {
        val targetId = if (noteId > 0L) {
            noteId
        } else if (remoteId.isNotBlank()) {
            noteDao.findByRemoteId(remoteId)?.id ?: 0L
        } else {
            0L
        }
        if (targetId > 0L) {
            noteDao.markDeleted(targetId)
        }
    }

    suspend fun getPendingSyncNotes(): List<NoteEntity> = noteDao.getPendingSyncNotes()

    suspend fun updateVoiceClipPathsIfUnchanged(id: Long, itemsJson: String, expectedUpdatedAt: Long) {
        noteDao.updateItemsJsonIfUnchanged(id, itemsJson, expectedUpdatedAt)
    }

    suspend fun markNotesSyncedIfUnchanged(items: List<Pair<Long, Long>>) {
        items.forEach { (id, updatedAt) -> noteDao.markSyncedIfUnchanged(id, updatedAt) }
    }

    suspend fun hardDeleteSyncedTombstonesIfUnchanged(items: List<Pair<Long, Long>>) {
        items.forEach { (id, updatedAt) -> noteDao.hardDeleteIfUnchanged(id, updatedAt) }
    }

    suspend fun reconcileFromCloud(cloudNotes: List<NoteEntity>): Boolean {
        return noteDao.reconcileFromCloud(cloudNotes)
    }
}
