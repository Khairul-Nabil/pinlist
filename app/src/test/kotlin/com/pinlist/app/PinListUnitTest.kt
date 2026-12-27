package com.pinlist.app

import com.pinlist.app.data.ChecklistNoteItem
import com.pinlist.app.data.NoteEntity
import com.pinlist.app.data.NoteItemsCodec
import com.pinlist.app.data.NoteTypes
import com.pinlist.app.data.SpecialNoteRow
import com.pinlist.app.data.TaskEntity
import com.pinlist.app.data.VoiceClipItem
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
        assertEquals(27, BuildConfig.VERSION_CODE)
        assertEquals("1.6.5", BuildConfig.VERSION_NAME)
    }

    @Test
    fun voiceClipCodecRoundTripsLabelAndMetadata() {
        val clips = listOf(
            VoiceClipItem(
                id = "v1",
                label = "Ad hook idea",
                storagePath = "uid/note/v1.m4a",
                mimeType = "audio/mp4",
                durationMs = 14_500L,
            ),
        )
        val encoded = NoteItemsCodec.encodeVoiceClips(clips)
        val decoded = NoteItemsCodec.parseVoiceClips(encoded)
        assertEquals(clips, decoded)
    }

    @Test
    fun notesDefaultToUngroupedAndAcceptGroupName() {
        val ungrouped = NoteEntity(noteType = NoteTypes.NORMAL, title = "Loose")
        val grouped = NoteEntity(noteType = NoteTypes.NORMAL, title = "Grouped", groupName = "Ads")
        assertEquals("", ungrouped.groupName)
        assertEquals("Ads", grouped.groupName)
    }

    @Test
    fun specialNoteSupportsMultiColumnExtrasAndHeaders() {
        val extraHeaders = listOf("Budget", "Status")
        val encodedHeaders = NoteItemsCodec.encodeExtraHeaders(extraHeaders)
        assertEquals(extraHeaders, NoteItemsCodec.parseExtraHeaders(encodedHeaders))

        val rows = listOf(
            SpecialNoteRow(
                id = "r1",
                left = "Campaign A",
                right = "Ad Set 1",
                extras = listOf("$20/day", "Active"),
                done = false,
            ),
        )
        val encodedRows = NoteItemsCodec.encodeSpecialRows(rows)
        assertEquals(rows, NoteItemsCodec.parseSpecialRows(encodedRows))
    }

    @Test
    fun completedTasksSortMostRecentlyCompletedFirst() {
        val olderDone = TaskEntity(title = "Zebra", isCompleted = true, sortOrder = 0, updatedAt = 1_000L)
        val newerDone = TaskEntity(title = "Alpha", isCompleted = true, sortOrder = 5, updatedAt = 3_000L)
        val middleDone = TaskEntity(title = "Beta", isCompleted = true, sortOrder = 2, updatedAt = 2_000L)

        val sorted = listOf(olderDone, middleDone, newerDone)
            .sortedWith(compareByDescending<TaskEntity> { it.updatedAt }.thenByDescending { it.createdAt })

        assertEquals(listOf("Alpha", "Beta", "Zebra"), sorted.map { it.title })
    }

    @Test
    fun noteItemsCodecRoundTripsChecklistAndSpecialRows() {
        val checklist = listOf(
            ChecklistNoteItem(id = "c1", text = "Buy dates", done = false),
            ChecklistNoteItem(id = "c2", text = "Check ad", done = true),
        )
        val encodedChecklist = NoteItemsCodec.encodeChecklist(checklist)
        val decodedChecklist = NoteItemsCodec.parseChecklist(encodedChecklist)
        assertEquals(checklist, decodedChecklist)

        val special = listOf(
            SpecialNoteRow(
                id = "s1",
                left = "খেজুর কম্বো সেল অফার অ্যাড",
                right = "অফ করবো রাত ১২টায় / ২৫ তারিখ",
                done = false,
            ),
        )
        val encodedSpecial = NoteItemsCodec.encodeSpecialRows(special)
        val decodedSpecial = NoteItemsCodec.parseSpecialRows(encodedSpecial)
        assertEquals(special, decodedSpecial)

        val note = NoteEntity(noteType = NoteTypes.SPECIAL, title = "Campaign")
        assertTrue(note.pendingSync)
        assertFalse(note.isDeleted)
    }
}
