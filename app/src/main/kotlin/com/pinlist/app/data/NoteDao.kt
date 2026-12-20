package com.pinlist.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE isDeleted = 0 ORDER BY isPinned DESC, updatedAt DESC, createdAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :noteId LIMIT 1")
    suspend fun findById(noteId: Long): NoteEntity?

    @Query("SELECT * FROM notes WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity)

    @Query("UPDATE notes SET isPinned = NOT isPinned, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :noteId")
    suspend fun togglePinned(noteId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isDeleted = 1, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :noteId")
    suspend fun markDeleted(noteId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM notes WHERE pendingSync = 1")
    suspend fun getPendingSyncNotes(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE pendingSync = 0 AND isDeleted = 0")
    suspend fun getAllSyncedNonPending(): List<NoteEntity>

    @Query("UPDATE notes SET pendingSync = 0 WHERE id = :id AND updatedAt = :expectedUpdatedAt")
    suspend fun markSyncedIfUnchanged(id: Long, expectedUpdatedAt: Long)

    @Query("DELETE FROM notes WHERE id = :id AND updatedAt = :expectedUpdatedAt")
    suspend fun hardDeleteIfUnchanged(id: Long, expectedUpdatedAt: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun hardDeleteById(id: Long)

    @Transaction
    suspend fun reconcileFromCloud(cloudNotes: List<NoteEntity>): Boolean {
        var changed = false
        val cloudIds = cloudNotes.mapTo(HashSet(cloudNotes.size)) { it.remoteId }

        for (cloud in cloudNotes) {
            val local = findByRemoteId(cloud.remoteId)
            if (local == null) {
                insert(cloud.copy(id = 0L, pendingSync = false, isDeleted = false))
                changed = true
            } else if (!local.pendingSync) {
                if (local.isDeleted ||
                    local.noteType != cloud.noteType ||
                    local.title != cloud.title ||
                    local.body != cloud.body ||
                    local.itemsJson != cloud.itemsJson ||
                    local.leftHeader != cloud.leftHeader ||
                    local.rightHeader != cloud.rightHeader ||
                    local.isPinned != cloud.isPinned ||
                    local.sortOrder != cloud.sortOrder
                ) {
                    update(
                        local.copy(
                            noteType = cloud.noteType,
                            title = cloud.title,
                            body = cloud.body,
                            itemsJson = cloud.itemsJson,
                            leftHeader = cloud.leftHeader,
                            rightHeader = cloud.rightHeader,
                            isPinned = cloud.isPinned,
                            sortOrder = cloud.sortOrder,
                            createdAt = cloud.createdAt,
                            updatedAt = cloud.updatedAt,
                            pendingSync = false,
                            isDeleted = false,
                        ),
                    )
                    changed = true
                }
            }
        }

        val localSynced = getAllSyncedNonPending()
        for (local in localSynced) {
            if (local.remoteId !in cloudIds) {
                hardDeleteById(local.id)
                changed = true
            }
        }
        return changed
    }
}
