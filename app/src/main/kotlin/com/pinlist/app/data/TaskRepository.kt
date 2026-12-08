package com.pinlist.app.data

import kotlinx.coroutines.flow.Flow

data class ShadeSnapshot(
    val activeTasks: List<TaskEntity>,
    val activeCount: Int,
    val completedCount: Int,
)

class TaskRepository(
    private val taskDao: TaskDao,
    private val preferences: PinListPreferences,
) {
    val allTasksFlow: Flow<List<TaskEntity>> = taskDao.observeAllTasks()
    val isPinningEnabledFlow: Flow<Boolean> = preferences.isPinningEnabledFlow
    val authSessionFlow: Flow<AuthSession?> = preferences.authSessionFlow

    suspend fun seedInitialTasksIfNeeded() {
        if (preferences.isSeeded()) return
        val existing = taskDao.getActiveCount() + taskDao.getCompletedCount()
        if (existing == 0) {
            val samples = listOf(
                "Tap checkbox in shade to complete",
                "Use Quick Add in notification shade",
                "Disable battery optimization for persistence",
            )
            val now = System.currentTimeMillis()
            samples.forEachIndexed { index, title ->
                taskDao.insert(
                    TaskEntity(
                        title = title,
                        isCompleted = false,
                        sortOrder = index,
                        createdAt = now,
                        updatedAt = now,
                        pendingSync = true,
                    ),
                )
            }
        }
        preferences.markSeeded()
    }

    suspend fun addTask(rawTitle: String): Long? {
        val title = rawTitle.trim()
        if (title.isEmpty()) return null
        val nextOrder = taskDao.getMaxSortOrder() + 1
        val now = System.currentTimeMillis()
        return taskDao.insert(
            TaskEntity(
                title = title,
                isCompleted = false,
                sortOrder = nextOrder,
                createdAt = now,
                updatedAt = now,
                pendingSync = true,
            ),
        )
    }

    suspend fun toggleTask(taskId: Long) {
        taskDao.toggleCompleted(taskId)
    }

    suspend fun updateTaskTitle(taskId: Long, rawTitle: String): Boolean {
        val title = rawTitle.trim()
        if (title.isEmpty()) return false
        taskDao.updateTitle(taskId, title)
        return true
    }

    suspend fun moveTaskUp(taskId: Long): Boolean = taskDao.moveActiveTask(taskId, -1)

    suspend fun moveTaskDown(taskId: Long): Boolean = taskDao.moveActiveTask(taskId, +1)

    suspend fun reorderActiveTasks(orderedIds: List<Long>) = taskDao.reorderActiveTasks(orderedIds)

    suspend fun deleteTask(taskId: Long) {
        taskDao.markDeleted(taskId)
    }

    suspend fun clearCompleted() {
        taskDao.markCompletedDeleted()
    }

    suspend fun getShadeSnapshot(limit: Int = 5): ShadeSnapshot {
        val activeTasks = taskDao.getActiveTasksForShade(limit)
        val activeCount = taskDao.getActiveCount()
        val completedCount = taskDao.getCompletedCount()
        return ShadeSnapshot(
            activeTasks = activeTasks,
            activeCount = activeCount,
            completedCount = completedCount,
        )
    }

    suspend fun getPendingSyncTasks(): List<TaskEntity> = taskDao.getPendingSyncTasks()

    suspend fun markTasksSyncedIfUnchanged(items: List<Pair<Long, Long>>) {
        items.forEach { (id, updatedAt) -> taskDao.markSyncedIfUnchanged(id, updatedAt) }
    }

    suspend fun hardDeleteSyncedTombstonesIfUnchanged(items: List<Pair<Long, Long>>) {
        items.forEach { (id, updatedAt) -> taskDao.hardDeleteIfUnchanged(id, updatedAt) }
    }

    suspend fun reconcileFromCloud(cloudTasks: List<TaskEntity>): Boolean {
        return taskDao.reconcileFromCloud(cloudTasks)
    }

    suspend fun isPinningEnabled(): Boolean = preferences.isPinningEnabled()

    suspend fun setPinningEnabled(enabled: Boolean) {
        preferences.setPinningEnabled(enabled)
    }

    suspend fun getAuthSession(): AuthSession? = preferences.getAuthSession()

    suspend fun saveAuthSession(session: AuthSession) = preferences.saveAuthSession(session)

    suspend fun clearAuthSession() = preferences.clearAuthSession()

    suspend fun savePkceVerifier(verifier: String) = preferences.savePkceVerifier(verifier)

    suspend fun consumePkceVerifier(): String? = preferences.consumePkceVerifier()
}
