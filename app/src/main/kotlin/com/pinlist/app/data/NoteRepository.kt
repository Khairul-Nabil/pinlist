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
            val topOrder = noteDao.getMinSortOrderForPinned(note.isPinned) - 1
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

    suspend fun moveNoteUp(noteId: Long): Boolean = noteDao.moveNote(noteId, -1)

    suspend fun moveNoteDown(noteId: Long): Boolean = noteDao.moveNote(noteId, +1)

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
