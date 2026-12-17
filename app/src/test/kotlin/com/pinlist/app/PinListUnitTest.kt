package com.pinlist.app

import com.pinlist.app.data.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinListUnitTest {

    @Test
    fun newTasksGenerateDistinctRemoteUuidsAndPendingSync() {
        val t1 = TaskEntity(title = "Task one")
        val t2 = TaskEntity(title = "Task two")

        assertNotEquals(t1.remoteId, t2.remoteId)
        assertTrue(t1.pendingSync)
        assertFalse(t1.isCompleted)
        assertFalse(t1.isDeleted)
    }

    @Test
    fun versionConfigMatchesReleaseTarget() {
        assertEquals(11, BuildConfig.VERSION_CODE)
        assertEquals("1.4.6", BuildConfig.VERSION_NAME)
    }
}
