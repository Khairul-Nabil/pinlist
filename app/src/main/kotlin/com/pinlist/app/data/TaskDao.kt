package com.pinlist.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query(
        """
        SELECT * FROM tasks
        WHERE isDeleted = 0
        ORDER BY isCompleted ASC,
                 CASE WHEN isCompleted = 0 THEN sortOrder ELSE 0 END ASC,
                 CASE WHEN isCompleted = 1 THEN updatedAt ELSE 0 END DESC,
                 createdAt DESC
        """,
    )
    fun observeAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isDeleted = 0 AND isCompleted = 0 ORDER BY sortOrder ASC, createdAt DESC")
    suspend fun getActiveTasksOrdered(): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM tasks WHERE isDeleted = 0 AND isCompleted = 0")
    suspend fun getActiveCount(): Int

    @Query("SELECT COUNT(*) FROM tasks WHERE isDeleted = 0 AND isCompleted = 1")
    suspend fun getCompletedCount(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM tasks WHERE isDeleted = 0")
    suspend fun getMaxSortOrder(): Int

    @Query("SELECT COALESCE(MIN(sortOrder), 0) FROM tasks WHERE isDeleted = 0 AND isCompleted = 0")
    suspend fun getMinActiveSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Query("UPDATE tasks SET title = :title, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :taskId")
    suspend fun updateTitle(taskId: Long, title: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE tasks SET sortOrder = :sortOrder, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :taskId")
    suspend fun updateSortOrder(taskId: Long, sortOrder: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE tasks SET isCompleted = NOT isCompleted, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :taskId")
    suspend fun toggleCompleted(taskId: Long, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("UPDATE tasks SET isDeleted = 1, updatedAt = :updatedAt, pendingSync = 1 WHERE id = :taskId")
    suspend fun markDeleted(taskId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE tasks SET isDeleted = 1, updatedAt = :updatedAt, pendingSync = 1 WHERE isCompleted = 1 AND isDeleted = 0")
    suspend fun markCompletedDeleted(updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM tasks WHERE pendingSync = 1")
    suspend fun getPendingSyncTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE pendingSync = 0 AND isDeleted = 0")
    suspend fun getAllSyncedNonPending(): List<TaskEntity>

    @Query("UPDATE tasks SET pendingSync = 0 WHERE id = :id AND updatedAt = :expectedUpdatedAt")
    suspend fun markSyncedIfUnchanged(id: Long, expectedUpdatedAt: Long)

    @Query("DELETE FROM tasks WHERE id = :id AND updatedAt = :expectedUpdatedAt")
    suspend fun hardDeleteIfUnchanged(id: Long, expectedUpdatedAt: Long)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun hardDeleteById(id: Long)

    @Transaction
    suspend fun moveActiveTask(taskId: Long, delta: Int): Boolean {
        val active = getActiveTasksOrdered().toMutableList()
        val currentIndex = active.indexOfFirst { it.id == taskId }
        val targetIndex = currentIndex + delta
        if (currentIndex == -1 || targetIndex !in active.indices) return false

        val moved = active.removeAt(currentIndex)
        active.add(targetIndex, moved)
        val now = System.currentTimeMillis()
        active.forEachIndexed { index, task ->
            if (task.sortOrder != index) {
                updateSortOrder(task.id, index, now)
            }
        }
        return true
    }

    @Transaction
    suspend fun reorderActiveTasks(orderedIds: List<Long>) {
        val existingById = getActiveTasksOrdered().associateBy { it.id }
        val now = System.currentTimeMillis()
        orderedIds.forEachIndexed { index, taskId ->
            val current = existingById[taskId]
            if (current != null && current.sortOrder != index) {
                updateSortOrder(taskId, index, now)
            }
        }
    }

    @Transaction
    suspend fun reconcileFromCloud(cloudTasks: List<TaskEntity>): Boolean {
        var changed = false
        val cloudIds = cloudTasks.mapTo(HashSet(cloudTasks.size)) { it.remoteId }

        for (cloud in cloudTasks) {
            val local = findByRemoteId(cloud.remoteId)
            if (local == null) {
                insert(cloud.copy(id = 0L, pendingSync = false, isDeleted = false))
                changed = true
            } else if (!local.pendingSync) {
                if (local.isDeleted ||
                    local.title != cloud.title ||
                    local.isCompleted != cloud.isCompleted ||
                    local.sortOrder != cloud.sortOrder
                ) {
                    update(
                        local.copy(
                            title = cloud.title,
                            isCompleted = cloud.isCompleted,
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
