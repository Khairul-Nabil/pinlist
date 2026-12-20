package com.pinlist.app.data

import kotlinx.coroutines.flow.Flow

class NoteRepository(private val noteDao: NoteDao) {
    val allNotesFlow: Flow<List<NoteEntity>> = noteDao.observeAllNotes()

    suspend fun saveNote(note: NoteEntity): Long {
        val now = System.currentTimeMillis()
        return if (note.id == 0L) {
            noteDao.insert(
                note.copy(
                    createdAt = now,
                    updatedAt = now,
                    pendingSync = true,
                    isDeleted = false,
                ),
            )
        } else {
            noteDao.update(
                note.copy(
                    updatedAt = now,
                    pendingSync = true,
                    isDeleted = false,
                ),
            )
            note.id
        }
    }

    suspend fun togglePinned(noteId: Long) {
        noteDao.togglePinned(noteId)
    }

    suspend fun deleteNote(noteId: Long) {
        noteDao.markDeleted(noteId)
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
