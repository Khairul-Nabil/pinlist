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
    @Query("SELECT * FROM notes WHERE isDeleted = 0 ORDER BY isPinned DESC, sortOrder ASC, updatedAt DESC, createdAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isPinned = :isPinned AND groupName = :groupName ORDER BY sortOrder ASC, updatedAt DESC, createdAt DESC")
    suspend fun getNotesByBucketOrdered(isPinned: Boolean, groupName: String): List<NoteEntity>

    @Query("SELECT COALESCE(MIN(sortOrder), 0) FROM notes WHERE isDeleted = 0 AND isPinned = :isPinned AND groupName = :groupName")
    suspend fun getMinSortOrderForBucket(isPinned: Boolean, groupName: String): Int

    @Query("UPDATE notes SET groupName = :groupName, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :noteId")
    suspend fun updateGroupName(noteId: Long, groupName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET groupName = :newName, updatedAt = :updatedAt, pendingSync = 1 WHERE groupName = :oldName AND isDeleted = 0")
    suspend fun renameGroup(oldName: String, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET groupName = '', updatedAt = :updatedAt, pendingSync = 1 WHERE groupName = :groupName AND isDeleted = 0")
    suspend fun clearGroup(groupName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET sortOrder = :sortOrder, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :noteId")
    suspend fun updateSortOrder(noteId: Long, sortOrder: Int, updatedAt: Long = System.currentTimeMillis())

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

    @Query("UPDATE notes SET itemsJson = :itemsJson WHERE id = :id AND updatedAt = :expectedUpdatedAt")
    suspend fun updateItemsJsonIfUnchanged(id: Long, itemsJson: String, expectedUpdatedAt: Long)

    @Query("UPDATE notes SET pendingSync = 0 WHERE id = :id AND updatedAt = :expectedUpdatedAt")
    suspend fun markSyncedIfUnchanged(id: Long, expectedUpdatedAt: Long)

    @Query("DELETE FROM notes WHERE id = :id AND updatedAt = :expectedUpdatedAt")
    suspend fun hardDeleteIfUnchanged(id: Long, expectedUpdatedAt: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun hardDeleteById(id: Long)

    @Transaction
    suspend fun moveNote(noteId: Long, delta: Int): Boolean =
        moveNoteInBucket(noteId) { currentIndex, _ -> currentIndex + delta }

    @Transaction
    suspend fun moveNoteToEdge(noteId: Long, toTop: Boolean): Boolean =
        moveNoteInBucket(noteId) { _, lastIndex -> if (toTop) 0 else lastIndex }

    private suspend fun moveNoteInBucket(
        noteId: Long,
        computeTargetIndex: (currentIndex: Int, lastIndex: Int) -> Int,
    ): Boolean {
        val target = findById(noteId) ?: return false
        val bucketKeyGroup = if (target.isPinned) "" else target.groupName
        val group = if (target.isPinned) {
            getNotesByPinnedUnfiltered(true)
        } else {
            getNotesByBucketOrdered(false, bucketKeyGroup)
        }.toMutableList()
        val currentIndex = group.indexOfFirst { it.id == noteId }
        if (currentIndex == -1) return false
        val targetIndex = computeTargetIndex(currentIndex, group.lastIndex)
        if (targetIndex !in group.indices || targetIndex == currentIndex) return false

        val moved = group.removeAt(currentIndex)
        group.add(targetIndex, moved)
        val now = System.currentTimeMillis()
        group.forEachIndexed { index, note ->
            if (note.sortOrder != index) {
                updateSortOrder(note.id, index, now)
            }
        }
        return true
    }

    @Query("SELECT * FROM notes WHERE isDeleted = 0 AND isPinned = :isPinned ORDER BY sortOrder ASC, updatedAt DESC, createdAt DESC")
    suspend fun getNotesByPinnedUnfiltered(isPinned: Boolean): List<NoteEntity>

    @Transaction
    suspend fun reorderNotes(orderedIds: List<Long>) {
        val allNotes = getNotesByPinnedUnfiltered(true) + getNotesByPinnedUnfiltered(false)
        val byId = allNotes.associateBy { it.id }
        val now = System.currentTimeMillis()

        val counters = HashMap<Pair<Boolean, String>, Int>()
        orderedIds.forEach { id ->
            val note = byId[id] ?: return@forEach
            val key = if (note.isPinned) true to "" else false to note.groupName
            val nextOrder = counters[key] ?: 0
            counters[key] = nextOrder + 1
            if (note.sortOrder != nextOrder) {
                updateSortOrder(note.id, nextOrder, now)
            }
        }
    }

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
                    local.groupName != cloud.groupName ||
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
                            groupName = cloud.groupName,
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
