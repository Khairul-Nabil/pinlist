package com.pinlist.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.pinlist.app.R
import com.pinlist.app.audio.VoicePlaybackState
import com.pinlist.app.audio.VoiceRecordingState
import com.pinlist.app.data.ChecklistNoteItem
import com.pinlist.app.data.NoteEntity
import com.pinlist.app.data.NoteItemsCodec
import com.pinlist.app.data.NoteTypes
import com.pinlist.app.data.SpecialNoteRow
import com.pinlist.app.data.VoiceClipItem
import com.pinlist.app.ui.theme.BackgroundDark
import com.pinlist.app.ui.theme.BorderSubtle
import com.pinlist.app.ui.theme.EmeraldDone
import com.pinlist.app.ui.theme.ErrorCoral
import com.pinlist.app.ui.theme.PrimaryContainerDark
import com.pinlist.app.ui.theme.PrimarySky
import com.pinlist.app.ui.theme.SurfaceDark
import com.pinlist.app.ui.theme.SurfaceElevatedDark
import com.pinlist.app.ui.theme.TextMuted
import com.pinlist.app.ui.theme.TextPrimary
import com.pinlist.app.ui.theme.TextSecondary

private fun effectiveNoteBucket(note: NoteEntity): Pair<Boolean, String> =
    if (note.isPinned) true to "" else false to note.groupName.trim()

@Composable
fun NotesTabContent(
    notes: List<NoteEntity>,
    onSaveNote: (NoteEntity) -> Unit,
    onTogglePinned: (Long) -> Unit,
    onSetNoteGroup: (Long, String) -> Unit,
    onRenameNoteGroup: (String, String) -> Unit,
    onClearNoteGroup: (String) -> Unit,
    onMoveNoteUp: (Long) -> Unit,
    onMoveNoteDown: (Long) -> Unit,
    onMoveNoteToTop: (Long) -> Unit,
    onMoveNoteToBottom: (Long) -> Unit,
    onReorderNotes: (List<Long>) -> Unit,
    onDeleteNote: (Long, String) -> Unit,
    voiceRecordingState: VoiceRecordingState,
    voicePlaybackState: VoicePlaybackState,
    onStartVoiceRecording: (String) -> Boolean,
    onStopVoiceRecording: () -> VoiceClipItem?,
    onCancelVoiceRecording: () -> Unit,
    onTogglePlayVoiceClip: (VoiceClipItem) -> Unit,
    onDeleteVoiceClips: (List<VoiceClipItem>) -> Unit,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var showTypeChooser by remember { mutableStateOf(false) }
    var pendingGroupForNewNote by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var groupingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var renamingGroup by remember { mutableStateOf<String?>(null) }
    var collapsedGroups by rememberSaveable { mutableStateOf(emptyList<String>()) }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current

    var dragNotes by remember { mutableStateOf<List<NoteEntity>?>(null) }
    var pendingReorderIds by remember { mutableStateOf<List<Long>?>(null) }
    var pendingBucketKey by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var draggingNoteId by remember { mutableStateOf<Long?>(null) }
    var elevatedNoteId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(notes) {
        val pendingIds = pendingReorderIds
        val pendingKey = pendingBucketKey
        if (pendingIds != null && pendingKey != null) {
            val currentBucketIds = notes.filter { effectiveNoteBucket(it) == pendingKey }.map { it.id }
            if (currentBucketIds == pendingIds) {
                pendingReorderIds = null
                pendingBucketKey = null
                dragNotes = null
            }
        } else if (pendingIds == null && draggingNoteId == null) {
            dragNotes = null
        }
    }

    fun elevateBriefly(noteId: Long) {
        elevatedNoteId = noteId
        coroutineScope.launch {
            delay(320L)
            if (elevatedNoteId == noteId && draggingNoteId != noteId) {
                elevatedNoteId = null
            }
        }
    }

    val isSearching = searchQuery.isNotBlank()
    val baseNotes = if (!isSearching) (dragNotes ?: notes) else notes
    val latestNotes by rememberUpdatedState(notes)
    val latestOnReorderNotes by rememberUpdatedState(onReorderNotes)

    val existingGroups = remember(notes) {
        notes.map { it.groupName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val filteredNotes = remember(baseNotes, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            baseNotes
        } else {
            baseNotes.filter { note ->
                note.title.lowercase().contains(q) ||
                    note.body.lowercase().contains(q) ||
                    note.leftHeader.lowercase().contains(q) ||
                    note.rightHeader.lowercase().contains(q) ||
                    note.itemsJson.lowercase().contains(q) ||
                    note.groupName.lowercase().contains(q)
            }
        }
    }

    val pinnedNotes = remember(baseNotes) { baseNotes.filter { it.isPinned } }
    val unpinnedNotes = remember(baseNotes) { baseNotes.filter { !it.isPinned } }
    val unpinnedGroups = remember(unpinnedNotes) {
        unpinnedNotes.map { it.groupName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
    val ungroupedNotes = remember(unpinnedNotes) {
        unpinnedNotes.filter { it.groupName.trim().isEmpty() }
    }

    if (showTypeChooser) {
        NoteTypeChooserDialog(
            onDismiss = {
                showTypeChooser = false
                pendingGroupForNewNote = ""
            },
            onSelect = { noteType ->
                val targetGroup = pendingGroupForNewNote.trim()
                showTypeChooser = false
                pendingGroupForNewNote = ""
                if (targetGroup.isNotEmpty() && collapsedGroups.contains(targetGroup)) {
                    collapsedGroups = collapsedGroups - targetGroup
                }
                val minOrder = notes
                    .filter { !it.isPinned && it.groupName.trim() == targetGroup }
                    .minOfOrNull { it.sortOrder } ?: 0
                editingNote = createBlankNote(
                    noteType = noteType,
                    nextSortOrder = minOrder - 1,
                    groupName = targetGroup,
                )
            },
        )
    }

    groupingNote?.let { target ->
        NoteGroupPickerDialog(
            note = target,
            existingGroups = existingGroups,
            onDismiss = { groupingNote = null },
            onSelectGroup = { nextGroup ->
                val clean = nextGroup.trim()
                if (clean.isNotEmpty() && collapsedGroups.contains(clean)) {
                    collapsedGroups = collapsedGroups - clean
                }
                onSetNoteGroup(target.id, clean)
                groupingNote = null
            },
        )
    }

    renamingGroup?.let { oldName ->
        RenameNoteGroupDialog(
            currentName = oldName,
            onDismiss = { renamingGroup = null },
            onRename = { newName ->
                val clean = newName.trim()
                if (clean.isNotEmpty() && clean != oldName) {
                    if (collapsedGroups.contains(oldName)) {
                        collapsedGroups = (collapsedGroups - oldName) + clean
                    }
                    onRenameNoteGroup(oldName, clean)
                }
                renamingGroup = null
            },
        )
    }

    editingNote?.let { target ->
        NoteEditorDialog(
            initialNote = target,
            voiceRecordingState = voiceRecordingState,
            voicePlaybackState = voicePlaybackState,
            onStartVoiceRecording = onStartVoiceRecording,
            onStopVoiceRecording = onStopVoiceRecording,
            onCancelVoiceRecording = onCancelVoiceRecording,
            onTogglePlayVoiceClip = onTogglePlayVoiceClip,
            onDeleteVoiceClips = onDeleteVoiceClips,
            onAutoSave = { updated -> onSaveNote(updated) },
            onDismiss = { editingNote = null },
            onSave = { updated ->
                onSaveNote(updated)
                editingNote = null
            },
            onDelete = {
                onDeleteNote(target.id, target.remoteId)
                editingNote = null
            },
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "notes_toolbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (searchOpen || searchQuery.isNotEmpty()) {
                    val searchFocus = remember { FocusRequester() }
                    LaunchedEffect(searchOpen) {
                        if (searchOpen) {
                            searchFocus.requestFocus()
                        }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocus),
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "Search notes...",
                                color = TextMuted,
                                fontSize = 14.sp,
                            )
                        },
                        trailingIcon = {
                            Text(
                                text = "×",
                                color = TextSecondary,
                                fontSize = 18.sp,
                                modifier = Modifier
                                    .clickable {
                                        searchQuery = ""
                                        searchOpen = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimarySky,
                            unfocusedBorderColor = BorderSubtle,
                            focusedContainerColor = SurfaceDark,
                            unfocusedContainerColor = SurfaceDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = PrimarySky,
                        ),
                    )
                } else {
                    Surface(
                        onClick = { showTypeChooser = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = PrimaryContainerDark,
                        border = BorderStroke(1.dp, PrimarySky.copy(alpha = 0.55f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "+ New",
                                color = PrimarySky,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Surface(
                        onClick = { searchOpen = true },
                        modifier = Modifier.size(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceDark,
                        border = BorderStroke(1.dp, BorderSubtle),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.size(18.dp)) {
                                val r = size.minDimension * 0.34f
                                val center = Offset(size.width * 0.42f, size.height * 0.42f)
                                drawCircle(
                                    color = TextSecondary,
                                    radius = r,
                                    center = center,
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                                drawLine(
                                    color = TextSecondary,
                                    start = Offset(
                                        center.x + r * 0.72f,
                                        center.y + r * 0.72f,
                                    ),
                                    end = Offset(size.width * 0.92f, size.height * 0.92f),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filteredNotes.isEmpty()) {
            item(key = "notes_empty") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, BorderSubtle),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) "No notes yet" else "No matching notes",
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else {
            fun handleMove(noteId: Long, action: (Long) -> Unit) {
                dragNotes = null
                pendingReorderIds = null
                pendingBucketKey = null
                elevateBriefly(noteId)
                action(noteId)
            }

            fun emitBucket(bucketNotes: List<NoteEntity>, searchMode: Boolean) {
                noteBucketItems(
                    bucketNotes = bucketNotes,
                    isSearching = searchMode,
                    draggingNoteId = draggingNoteId,
                    elevatedNoteId = elevatedNoteId,
                    dragOffsetY = dragOffsetY,
                    listState = listState,
                    coroutineScope = coroutineScope,
                    haptics = haptics,
                    view = view,
                    voicePlaybackState = voicePlaybackState,
                    onTogglePlayVoiceClip = onTogglePlayVoiceClip,
                    getLatestNotes = { latestNotes },
                    getDragNotes = { dragNotes },
                    onSetDragNotes = { dragNotes = it },
                    onStartDrag = { note ->
                        dragNotes = dragNotes ?: latestNotes
                        pendingReorderIds = null
                        pendingBucketKey = null
                        draggingNoteId = note.id
                        elevatedNoteId = note.id
                        dragOffsetY = 0f
                    },
                    onAddDragOffset = { delta -> dragOffsetY += delta },
                    onSwapNotes = { updated, offsetAdjust ->
                        dragNotes = updated
                        dragOffsetY -= offsetAdjust
                    },
                    onEndDrag = { note ->
                        val bucket = effectiveNoteBucket(note)
                        val bucketIds = dragNotes?.filter { effectiveNoteBucket(it) == bucket }?.map { it.id }
                        val allIds = dragNotes?.map { it.id }
                        draggingNoteId = null
                        dragOffsetY = 0f
                        elevateBriefly(note.id)
                        if (bucketIds != null && allIds != null) {
                            pendingReorderIds = bucketIds
                            pendingBucketKey = bucket
                            latestOnReorderNotes(allIds)
                        } else {
                            dragNotes = null
                        }
                    },
                    onCancelDrag = {
                        draggingNoteId = null
                        dragOffsetY = 0f
                        dragNotes = null
                        pendingReorderIds = null
                        pendingBucketKey = null
                        elevatedNoteId = null
                    },
                    onEdit = { editingNote = it },
                    onTogglePinned = onTogglePinned,
                    onRequestGroup = { groupingNote = it },
                    onRemoveFromGroup = { noteId -> onSetNoteGroup(noteId, "") },
                    onMoveUp = { noteId -> handleMove(noteId, onMoveNoteUp) },
                    onMoveDown = { noteId -> handleMove(noteId, onMoveNoteDown) },
                    onMoveToTop = { noteId -> handleMove(noteId, onMoveNoteToTop) },
                    onMoveToBottom = { noteId -> handleMove(noteId, onMoveNoteToBottom) },
                    onDelete = { note -> onDeleteNote(note.id, note.remoteId) },
                    onQuickUpdate = onSaveNote,
                )
            }

            if (isSearching) {
                emitBucket(filteredNotes, searchMode = true)
            } else {
                if (pinnedNotes.isNotEmpty()) {
                    emitBucket(pinnedNotes, searchMode = false)
                }

                unpinnedGroups.forEach { groupName ->
                    val groupItems = unpinnedNotes.filter { it.groupName.trim() == groupName }
                    val isCollapsed = collapsedGroups.contains(groupName)

                    item(key = "group_hdr_$groupName") {
                        NoteGroupHeader(
                            groupName = groupName,
                            count = groupItems.size,
                            isCollapsed = isCollapsed,
                            onToggleCollapse = {
                                collapsedGroups = if (isCollapsed) {
                                    collapsedGroups - groupName
                                } else {
                                    collapsedGroups + groupName
                                }
                            },
                            onNewInGroup = {
                                pendingGroupForNewNote = groupName
                                showTypeChooser = true
                            },
                            onRenameGroup = { renamingGroup = groupName },
                            onClearGroup = {
                                collapsedGroups = collapsedGroups - groupName
                                onClearNoteGroup(groupName)
                            },
                        )
                    }

                    if (!isCollapsed && groupItems.isNotEmpty()) {
                        emitBucket(groupItems, searchMode = false)
                    }
                }

                if (ungroupedNotes.isNotEmpty()) {
                    emitBucket(ungroupedNotes, searchMode = false)
                }
            }
        }

        item(key = "notes_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun LazyListScope.noteBucketItems(
    bucketNotes: List<NoteEntity>,
    isSearching: Boolean,
    draggingNoteId: Long?,
    elevatedNoteId: Long?,
    dragOffsetY: Float,
    listState: LazyListState,
    coroutineScope: CoroutineScope,
    haptics: HapticFeedback,
    view: View,
    voicePlaybackState: VoicePlaybackState,
    onTogglePlayVoiceClip: (VoiceClipItem) -> Unit,
    getLatestNotes: () -> List<NoteEntity>,
    getDragNotes: () -> List<NoteEntity>?,
    onSetDragNotes: (List<NoteEntity>?) -> Unit,
    onStartDrag: (NoteEntity) -> Unit,
    onAddDragOffset: (Float) -> Unit,
    onSwapNotes: (List<NoteEntity>, Float) -> Unit,
    onEndDrag: (NoteEntity) -> Unit,
    onCancelDrag: () -> Unit,
    onEdit: (NoteEntity) -> Unit,
    onTogglePinned: (Long) -> Unit,
    onRequestGroup: (NoteEntity) -> Unit,
    onRemoveFromGroup: (Long) -> Unit,
    onMoveUp: (Long) -> Unit,
    onMoveDown: (Long) -> Unit,
    onMoveToTop: (Long) -> Unit,
    onMoveToBottom: (Long) -> Unit,
    onDelete: (NoteEntity) -> Unit,
    onQuickUpdate: (NoteEntity) -> Unit,
) {
    itemsIndexed(
        items = bucketNotes,
        key = { _, note -> "note_${note.id}" },
    ) { index, note ->
        val isDragging = !isSearching && draggingNoteId == note.id
        val isElevated = !isSearching && (isDragging || elevatedNoteId == note.id)
        val scale by animateFloatAsState(
            targetValue = when {
                isDragging -> 1.03f
                isElevated -> 1.015f
                else -> 1f
            },
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "note_drag_scale",
        )
        val elevation by animateDpAsState(
            targetValue = when {
                isDragging -> 12.dp
                isElevated -> 6.dp
                else -> 0.dp
            },
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "note_drag_elevation",
        )

        val dragModifier = Modifier
            .zIndex(if (isElevated) 10f else 0f)
            .graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                scaleX = scale
                scaleY = scale
            }
            .let { base ->
                if (isDragging) base
                else base.animateItem(
                    fadeOutSpec = null,
                    placementSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            .let { base ->
                if (isSearching) {
                    base
                } else {
                    base.pointerInput(note.id, note.isPinned, note.groupName) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                if (getDragNotes() == null) {
                                    onSetDragNotes(getLatestNotes())
                                }
                                onStartDrag(note)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onAddDragOffset(dragAmount.y)

                                val currentList = getDragNotes() ?: return@detectDragGesturesAfterLongPress
                                val visibleItems = listState.layoutInfo.visibleItemsInfo
                                val draggedItem = visibleItems.firstOrNull {
                                    it.key == "note_${note.id}"
                                } ?: return@detectDragGesturesAfterLongPress

                                val noteBucket = effectiveNoteBucket(note)
                                val draggedCenterY = draggedItem.offset + dragOffsetY + draggedItem.size / 2f
                                val targetItem = visibleItems.firstOrNull { item ->
                                    val keyStr = item.key as? String ?: return@firstOrNull false
                                    if (!keyStr.startsWith("note_") || keyStr == draggedItem.key) {
                                        return@firstOrNull false
                                    }
                                    val tid = keyStr.removePrefix("note_").toLongOrNull() ?: return@firstOrNull false
                                    val candidate = currentList.firstOrNull { it.id == tid } ?: return@firstOrNull false
                                    effectiveNoteBucket(candidate) == noteBucket &&
                                        draggedCenterY in item.offset.toFloat()..(item.offset + item.size).toFloat()
                                }

                                if (targetItem != null) {
                                    val targetId = (targetItem.key as String).removePrefix("note_").toLongOrNull()
                                    val fromIndex = currentList.indexOfFirst { it.id == note.id }
                                    val toIndex = if (targetId != null) {
                                        currentList.indexOfFirst { it.id == targetId }
                                    } else {
                                        -1
                                    }
                                    if (fromIndex != -1 && toIndex != -1 && fromIndex != toIndex) {
                                        val updated = currentList.toMutableList().apply {
                                            add(toIndex, removeAt(fromIndex))
                                        }
                                        onSwapNotes(updated, (targetItem.offset - draggedItem.offset).toFloat())
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                }

                                val viewportStart = listState.layoutInfo.viewportStartOffset
                                val viewportEnd = listState.layoutInfo.viewportEndOffset
                                val topEdge = draggedItem.offset + dragOffsetY
                                val bottomEdge = topEdge + draggedItem.size
                                if (topEdge < viewportStart + 110f) {
                                    coroutineScope.launch { listState.scrollBy(-14f) }
                                } else if (bottomEdge > viewportEnd - 110f) {
                                    coroutineScope.launch { listState.scrollBy(14f) }
                                }
                            },
                            onDragEnd = { onEndDrag(note) },
                            onDragCancel = onCancelDrag,
                        )
                    }
                }
            }

        val canMoveUp = !isSearching && index > 0
        val canMoveDown = !isSearching && index < bucketNotes.lastIndex

        NoteCard(
            modifier = dragModifier,
            note = note,
            shadowElevation = elevation,
            canMoveUp = canMoveUp,
            canMoveDown = canMoveDown,
            voicePlaybackState = voicePlaybackState,
            onTogglePlayVoiceClip = onTogglePlayVoiceClip,
            onClick = { onEdit(note) },
            onTogglePinned = { onTogglePinned(note.id) },
            onRequestGroup = { onRequestGroup(note) },
            onRemoveFromGroup = { onRemoveFromGroup(note.id) },
            onMoveUp = { onMoveUp(note.id) },
            onMoveDown = { onMoveDown(note.id) },
            onMoveToTop = { onMoveToTop(note.id) },
            onMoveToBottom = { onMoveToBottom(note.id) },
            onDelete = { onDelete(note) },
            onQuickUpdate = onQuickUpdate,
        )
    }
}

@Composable
private fun NoteGroupHeader(
    groupName: String,
    count: Int,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onNewInGroup: () -> Unit,
    onRenameGroup: () -> Unit,
    onClearGroup: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleCollapse)
                .padding(horizontal = 4.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(
                    id = if (isCollapsed) R.drawable.ic_arrow_down else R.drawable.ic_arrow_up,
                ),
                contentDescription = if (isCollapsed) "Expand group" else "Collapse group",
                tint = TextMuted,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$groupName ($count)",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box {
            Text(
                text = "⋮",
                color = TextMuted,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { menuExpanded = true }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = SurfaceElevatedDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.widthIn(min = 170.dp),
            ) {
                DropdownMenuItem(
                    text = { Text("+ New note", color = PrimarySky, fontSize = 14.sp) },
                    onClick = {
                        menuExpanded = false
                        onNewInGroup()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Rename group", color = TextPrimary, fontSize = 14.sp) },
                    onClick = {
                        menuExpanded = false
                        onRenameGroup()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Ungroup all", color = ErrorCoral, fontSize = 14.sp) },
                    onClick = {
                        menuExpanded = false
                        onClearGroup()
                    },
                )
            }
        }
    }
}

private fun createBlankNote(
    noteType: String,
    nextSortOrder: Int,
    groupName: String = "",
): NoteEntity {
    val initialItemsJson = when (noteType) {
        NoteTypes.CHECKLIST -> NoteItemsCodec.encodeChecklist(listOf(ChecklistNoteItem(text = "")))
        NoteTypes.SPECIAL -> NoteItemsCodec.encodeSpecialRows(listOf(SpecialNoteRow()))
        else -> "[]"
    }
    return NoteEntity(
        noteType = noteType,
        itemsJson = initialItemsJson,
        groupName = groupName,
        sortOrder = nextSortOrder,
    )
}

@Composable
private fun NoteTypeChooserDialog(
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevatedDark,
        titleContentColor = TextPrimary,
        title = {
            Text(
                text = "New Note",
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NoteTypeOptionCard(
                    title = "Checklist Note",
                    onClick = { onSelect(NoteTypes.CHECKLIST) },
                )
                NoteTypeOptionCard(
                    title = "Normal Note",
                    onClick = { onSelect(NoteTypes.NORMAL) },
                )
                NoteTypeOptionCard(
                    title = "Special Note (Column Style)",
                    onClick = { onSelect(NoteTypes.SPECIAL) },
                )
                NoteTypeOptionCard(
                    title = "Voice Note",
                    onClick = { onSelect(NoteTypes.VOICE) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun NoteTypeOptionCard(
    title: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun NoteGroupPickerDialog(
    note: NoteEntity,
    existingGroups: List<String>,
    onDismiss: () -> Unit,
    onSelectGroup: (String) -> Unit,
) {
    var draftGroup by remember(note.id) { mutableStateOf("") }
    val currentGroup = note.groupName.trim()
    val selectableExisting = remember(existingGroups, currentGroup) {
        existingGroups.filter { it != currentGroup }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevatedDark,
        titleContentColor = TextPrimary,
        title = {
            Text(
                text = if (currentGroup.isEmpty()) "Add to group" else "Move to group",
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = draftGroup,
                        onValueChange = { draftGroup = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("New group", color = TextMuted, fontSize = 14.sp) },
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimarySky,
                            unfocusedBorderColor = BorderSubtle,
                            focusedContainerColor = SurfaceDark,
                            unfocusedContainerColor = SurfaceDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = PrimarySky,
                        ),
                    )
                    TextButton(
                        enabled = draftGroup.trim().isNotEmpty(),
                        onClick = { onSelectGroup(draftGroup.trim()) },
                    ) {
                        Text("Add", color = if (draftGroup.trim().isNotEmpty()) PrimarySky else TextMuted)
                    }
                }

                if (selectableExisting.isNotEmpty()) {
                    Column(
                        modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        selectableExisting.forEach { group ->
                            Surface(
                                onClick = { onSelectGroup(group) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = SurfaceDark,
                                border = BorderStroke(1.dp, BorderSubtle),
                            ) {
                                Text(
                                    text = group,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                if (currentGroup.isNotEmpty()) {
                    Surface(
                        onClick = { onSelectGroup("") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = "Remove from $currentGroup",
                            color = ErrorCoral,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun RenameNoteGroupDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var draftName by remember(currentName) { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevatedDark,
        titleContentColor = TextPrimary,
        title = {
            Text(
                text = "Rename group",
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            )
        },
        text = {
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Group name", color = TextMuted, fontSize = 14.sp) },
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimarySky,
                    unfocusedBorderColor = BorderSubtle,
                    focusedContainerColor = SurfaceDark,
                    unfocusedContainerColor = SurfaceDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = PrimarySky,
                ),
            )
        },
        confirmButton = {
            TextButton(
                enabled = draftName.trim().isNotEmpty(),
                onClick = { onRename(draftName.trim()) },
            ) {
                Text("Save", color = if (draftName.trim().isNotEmpty()) PrimarySky else TextMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun NoteCard(
    modifier: Modifier = Modifier,
    note: NoteEntity,
    shadowElevation: Dp = 0.dp,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    voicePlaybackState: VoicePlaybackState = VoicePlaybackState(),
    onTogglePlayVoiceClip: (VoiceClipItem) -> Unit = {},
    onClick: () -> Unit,
    onTogglePinned: () -> Unit,
    onRequestGroup: () -> Unit,
    onRemoveFromGroup: () -> Unit,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onMoveToTop: () -> Unit = {},
    onMoveToBottom: () -> Unit = {},
    onDelete: () -> Unit,
    onQuickUpdate: (NoteEntity) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (note.isPinned || shadowElevation > 0.dp) SurfaceElevatedDark else SurfaceDark,
        shadowElevation = shadowElevation,
        border = BorderStroke(
            width = 1.dp,
            color = if (note.isPinned || shadowElevation > 0.dp) PrimarySky.copy(alpha = 0.5f) else BorderSubtle,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = note.title.ifBlank { "Untitled" },
                    color = if (note.title.isBlank()) TextMuted else TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "↑",
                    color = if (canMoveUp) TextSecondary else TextMuted.copy(alpha = 0.35f),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = canMoveUp, onClick = onMoveUp)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Text(
                    text = "↓",
                    color = if (canMoveDown) TextSecondary else TextMuted.copy(alpha = 0.35f),
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = canMoveDown, onClick = onMoveDown)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Box {
                    Text(
                        text = "⋮",
                        color = TextSecondary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { menuExpanded = true }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = SurfaceElevatedDark,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.widthIn(min = 175.dp),
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (note.isPinned) "Unpin" else "Pin",
                                    color = if (note.isPinned) PrimarySky else TextPrimary,
                                    fontSize = 14.sp,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onTogglePinned()
                            },
                        )
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Move to top",
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onMoveToTop()
                                },
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Move to bottom",
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onMoveToBottom()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (note.groupName.isBlank()) "Add to group" else "Move to group",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRequestGroup()
                            },
                        )
                        if (note.groupName.isNotBlank()) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Remove from group",
                                        color = TextSecondary,
                                        fontSize = 14.sp,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onRemoveFromGroup()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete", color = ErrorCoral, fontSize = 14.sp) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            when (note.noteType) {
                NoteTypes.CHECKLIST -> {
                    val items = remember(note.itemsJson) { NoteItemsCodec.parseChecklist(note.itemsJson) }
                    val visible = items.take(4)
                    if (visible.isEmpty()) {
                        Text("Empty checklist", color = TextMuted, fontSize = 13.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            visible.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val updatedItems = items.map {
                                                if (it.id == item.id) it.copy(done = !it.done) else it
                                            }
                                            onQuickUpdate(
                                                note.copy(itemsJson = NoteItemsCodec.encodeChecklist(updatedItems)),
                                            )
                                        }
                                        .padding(vertical = 2.dp),
                                ) {
                                    Box(modifier = Modifier.padding(top = 2.dp)) {
                                        NoteMiniCheckbox(checked = item.done)
                                    }
                                    Text(
                                        text = item.text.ifBlank { "Empty item" },
                                        color = if (item.done) TextMuted else TextSecondary,
                                        textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                    )
                                }
                            }
                            if (items.size > 4) {
                                Text(
                                    text = "+${items.size - 4} more",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }

                NoteTypes.SPECIAL -> {
                    val rows = remember(note.itemsJson) { NoteItemsCodec.parseSpecialRows(note.itemsJson) }
                    val extraHeaders = remember(note.body) { NoteItemsCodec.parseExtraHeaders(note.body) }
                    val allHeaders = remember(note.leftHeader, note.rightHeader, extraHeaders) {
                        listOf(note.leftHeader, note.rightHeader) + extraHeaders
                    }
                    val isMultiCol = allHeaders.size > 2
                    val scrollModifier = if (isMultiCol) {
                        Modifier.horizontalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = BackgroundDark,
                        border = BorderStroke(1.dp, BorderSubtle),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = scrollModifier) {
                                Row(
                                    modifier = Modifier
                                        .let { if (isMultiCol) it else it.fillMaxWidth() }
                                        .height(IntrinsicSize.Min)
                                        .background(SurfaceElevatedDark.copy(alpha = 0.65f)),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    allHeaders.forEachIndexed { colIdx, hdr ->
                                        if (colIdx > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .fillMaxHeight()
                                                    .background(BorderSubtle),
                                            )
                                        }
                                        Text(
                                            text = hdr.ifBlank { "Column ${colIdx + 1}" },
                                            color = TextMuted,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .let { if (isMultiCol) it.width(135.dp) else it.weight(1f) }
                                                .padding(horizontal = 9.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                                val visibleRows = rows.take(4)
                                visibleRows.forEach { row ->
                                    HorizontalDivider(color = BorderSubtle.copy(alpha = 0.7f), thickness = 1.dp)
                                    Row(
                                        modifier = Modifier
                                            .let { if (isMultiCol) it else it.fillMaxWidth() }
                                            .height(IntrinsicSize.Min)
                                            .clickable {
                                                val updatedRows = rows.map {
                                                    if (it.id == row.id) it.copy(done = !it.done) else it
                                                }
                                                onQuickUpdate(
                                                    note.copy(itemsJson = NoteItemsCodec.encodeSpecialRows(updatedRows)),
                                                )
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        allHeaders.forEachIndexed { colIdx, _ ->
                                            if (colIdx > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(1.dp)
                                                        .fillMaxHeight()
                                                        .background(BorderSubtle),
                                                )
                                            }
                                            val cellVal = when (colIdx) {
                                                0 -> row.left
                                                1 -> row.right
                                                else -> row.extras.getOrElse(colIdx - 2) { "" }
                                            }
                                            val isLast = colIdx == allHeaders.lastIndex
                                            val cellMod = if (isMultiCol) Modifier.width(135.dp) else Modifier.weight(1f)
                                            if (isLast) {
                                                Row(
                                                    modifier = cellMod.padding(horizontal = 9.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = cellVal.ifBlank { "—" },
                                                        color = if (row.done) TextMuted else TextSecondary,
                                                        textDecoration = if (row.done) TextDecoration.LineThrough else TextDecoration.None,
                                                        fontSize = 12.sp,
                                                        lineHeight = 16.sp,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    if (row.done) {
                                                        Text(
                                                            text = "✓",
                                                            color = EmeraldDone,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                }
                                            } else {
                                                Text(
                                                    text = cellVal.ifBlank { "—" },
                                                    color = when {
                                                        row.done -> TextMuted
                                                        colIdx == 0 -> TextPrimary
                                                        else -> TextSecondary
                                                    },
                                                    textDecoration = if (row.done) TextDecoration.LineThrough else TextDecoration.None,
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp,
                                                    modifier = cellMod.padding(horizontal = 9.dp, vertical = 7.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (rows.size > 4) {
                                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.7f), thickness = 1.dp)
                                Text(
                                    text = "+${rows.size - 4} more rows",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                NoteTypes.VOICE -> {
                    val clips = remember(note.itemsJson) { NoteItemsCodec.parseVoiceClips(note.itemsJson) }
                    val visible = clips.take(4)
                    if (visible.isEmpty()) {
                        Text("No recordings yet", color = TextMuted, fontSize = 13.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            visible.forEach { clip ->
                                val isCurrent = voicePlaybackState.playingClipId == clip.id
                                val isPlaying = isCurrent && voicePlaybackState.isPlaying
                                val isLoading = voicePlaybackState.loadingClipId == clip.id
                                val totalMs = if (isCurrent && voicePlaybackState.durationMs > 0L) {
                                    voicePlaybackState.durationMs
                                } else {
                                    clip.durationMs
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SurfaceElevatedDark.copy(alpha = 0.55f))
                                        .clickable { onTogglePlayVoiceClip(clip) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                ) {
                                    VoicePlayPauseBadge(
                                        isPlaying = isPlaying,
                                        isLoading = isLoading,
                                        isActive = isCurrent,
                                    )
                                    Text(
                                        text = clip.label.ifBlank { "Voice clip" },
                                        color = if (clip.label.isBlank()) TextSecondary else TextPrimary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (isCurrent) {
                                            "${formatVoiceDuration(voicePlaybackState.positionMs)} / ${formatVoiceDuration(totalMs)}"
                                        } else {
                                            formatVoiceDuration(totalMs)
                                        },
                                        color = if (isCurrent) PrimarySky else TextMuted,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            if (clips.size > 4) {
                                Text(
                                    text = "+${clips.size - 4} more",
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }

                else -> {
                    Text(
                        text = note.body.ifBlank { "Empty note" },
                        color = if (note.body.isBlank()) TextMuted else TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteMiniCheckbox(checked: Boolean, onClick: (() -> Unit)? = null) {
    val boxModifier = Modifier
        .size(18.dp)
        .clip(RoundedCornerShape(5.dp))
        .background(if (checked) EmeraldDone.copy(alpha = 0.2f) else Color.Transparent)
        .border(
            width = 1.5.dp,
            color = if (checked) EmeraldDone else TextMuted,
            shape = RoundedCornerShape(5.dp),
        )
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Box(
        modifier = boxModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Text(
                text = "✓",
                color = EmeraldDone,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun VoicePlayPauseBadge(
    isPlaying: Boolean,
    isLoading: Boolean,
    isActive: Boolean,
    size: Dp = 26.dp,
    onClick: (() -> Unit)? = null,
) {
    val modifier = Modifier
        .size(size)
        .clip(RoundedCornerShape(8.dp))
        .background(if (isActive || isPlaying) PrimaryContainerDark else SurfaceDark)
        .border(
            width = 1.dp,
            color = if (isActive || isPlaying) PrimarySky.copy(alpha = 0.65f) else BorderSubtle,
            shape = RoundedCornerShape(8.dp),
        )
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (isLoading) {
            Text(
                text = "…",
                color = PrimarySky,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        } else {
            val iconColor = if (isActive || isPlaying) PrimarySky else TextPrimary
            Canvas(modifier = Modifier.size(11.dp)) {
                if (isPlaying) {
                    val barW = size.toPx() * 0f + this.size.width * 0.28f
                    val barH = this.size.height * 0.78f
                    val topY = (this.size.height - barH) / 2f
                    drawRoundRect(
                        color = iconColor,
                        topLeft = Offset(this.size.width * 0.14f, topY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(1.5.dp.toPx()),
                    )
                    drawRoundRect(
                        color = iconColor,
                        topLeft = Offset(this.size.width * 0.58f, topY),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(1.5.dp.toPx()),
                    )
                } else {
                    val path = Path().apply {
                        moveTo(this@Canvas.size.width * 0.2f, this@Canvas.size.height * 0.1f)
                        lineTo(this@Canvas.size.width * 0.9f, this@Canvas.size.height * 0.5f)
                        lineTo(this@Canvas.size.width * 0.2f, this@Canvas.size.height * 0.9f)
                        close()
                    }
                    drawPath(path = path, color = iconColor)
                }
            }
        }
    }
}

private fun formatVoiceDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}

@Composable
private fun NoteEditorDialog(
    initialNote: NoteEntity,
    voiceRecordingState: VoiceRecordingState,
    voicePlaybackState: VoicePlaybackState,
    onStartVoiceRecording: (String) -> Boolean,
    onStopVoiceRecording: () -> VoiceClipItem?,
    onCancelVoiceRecording: () -> Unit,
    onTogglePlayVoiceClip: (VoiceClipItem) -> Unit,
    onDeleteVoiceClips: (List<VoiceClipItem>) -> Unit,
    onAutoSave: (NoteEntity) -> Unit,
    onDismiss: () -> Unit,
    onSave: (NoteEntity) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(initialNote.title) }
    var body by remember { mutableStateOf(initialNote.body) }
    var isPinned by remember { mutableStateOf(initialNote.isPinned) }
    var leftHeader by remember { mutableStateOf(initialNote.leftHeader) }
    var rightHeader by remember { mutableStateOf(initialNote.rightHeader) }
    var extraHeaders by remember {
        mutableStateOf(
            if (initialNote.noteType == NoteTypes.SPECIAL) {
                NoteItemsCodec.parseExtraHeaders(initialNote.body)
            } else {
                emptyList()
            },
        )
    }
    var checklistItems by remember {
        mutableStateOf(
            NoteItemsCodec.parseChecklist(initialNote.itemsJson)
                .ifEmpty { listOf(ChecklistNoteItem()) },
        )
    }
    var specialRows by remember {
        mutableStateOf(
            NoteItemsCodec.parseSpecialRows(initialNote.itemsJson)
                .ifEmpty { listOf(SpecialNoteRow()) },
        )
    }
    var voiceClips by remember {
        mutableStateOf(
            if (initialNote.noteType == NoteTypes.VOICE) {
                NoteItemsCodec.parseVoiceClips(initialNote.itemsJson)
            } else {
                emptyList()
            },
        )
    }
    var voicePermissionDenied by remember { mutableStateOf(false) }

    var focusRowId by remember { mutableStateOf<String?>(null) }
    var focusChecklistId by remember { mutableStateOf<String?>(null) }
    var hasPersistedOnce by remember { mutableStateOf(initialNote.id > 0L) }
    var deletedOrExplicitlySaved by remember { mutableStateOf(false) }

    val isRecordingThisNote = voiceRecordingState.isRecording &&
        voiceRecordingState.targetNoteRemoteId == initialNote.remoteId

    val recordPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            voicePermissionDenied = false
            onStartVoiceRecording(initialNote.remoteId)
        } else {
            voicePermissionDenied = true
        }
    }

    fun stopActiveRecordingIntoList() {
        if (voiceRecordingState.isRecording &&
            voiceRecordingState.targetNoteRemoteId == initialNote.remoteId
        ) {
            val captured = onStopVoiceRecording()
            if (captured != null) {
                voiceClips = voiceClips + captured
            }
        }
    }

    fun buildUpdatedNote(): NoteEntity {
        val cleanedExtraHeaders = if (initialNote.noteType == NoteTypes.SPECIAL) {
            extraHeaders.mapIndexed { idx, h ->
                cleanOnSave(h, singleLine = true).ifBlank { "Column ${idx + 3}" }
            }
        } else {
            emptyList()
        }
        val itemsJson = when (initialNote.noteType) {
            NoteTypes.CHECKLIST -> {
                val cleanedChecklist = checklistItems
                    .map { it.copy(text = cleanOnSave(it.text, singleLine = true)) }
                    .filter { it.text.isNotBlank() || checklistItems.size == 1 }
                NoteItemsCodec.encodeChecklist(cleanedChecklist)
            }
            NoteTypes.SPECIAL -> {
                val cleanedSpecial = specialRows
                    .map { row ->
                        val extras = List(cleanedExtraHeaders.size) { idx ->
                            cleanOnSave(row.extras.getOrElse(idx) { "" })
                        }
                        row.copy(
                            left = cleanOnSave(row.left),
                            right = cleanOnSave(row.right),
                            extras = extras,
                        )
                    }
                    .filter {
                        it.left.isNotBlank() ||
                            it.right.isNotBlank() ||
                            it.extras.any { c -> c.isNotBlank() } ||
                            specialRows.size == 1
                    }
                NoteItemsCodec.encodeSpecialRows(cleanedSpecial)
            }
            NoteTypes.VOICE -> {
                val cleanedClips = voiceClips.map { clip ->
                    clip.copy(label = cleanOnSave(clip.label, singleLine = true))
                }
                NoteItemsCodec.encodeVoiceClips(cleanedClips)
            }
            else -> "[]"
        }
        return initialNote.copy(
            title = cleanOnSave(title, singleLine = true),
            body = if (initialNote.noteType == NoteTypes.SPECIAL) {
                NoteItemsCodec.encodeExtraHeaders(cleanedExtraHeaders)
            } else {
                cleanOnSave(body)
            },
            itemsJson = itemsJson,
            leftHeader = cleanOnSave(leftHeader, singleLine = true).ifBlank { "Topic / Item / Offer" },
            rightHeader = cleanOnSave(rightHeader, singleLine = true).ifBlank { "Action / Time / Deadline" },
            isPinned = isPinned,
        )
    }

    fun hasMeaningfulContent(note: NoteEntity): Boolean {
        if (note.title.isNotBlank() || note.body.isNotBlank() || note.isPinned) return true
        return when (note.noteType) {
            NoteTypes.CHECKLIST -> NoteItemsCodec.parseChecklist(note.itemsJson)
                .any { it.text.isNotBlank() || it.done }
            NoteTypes.SPECIAL -> NoteItemsCodec.parseSpecialRows(note.itemsJson)
                .any { it.left.isNotBlank() || it.right.isNotBlank() || it.extras.any { c -> c.isNotBlank() } || it.done }
            NoteTypes.VOICE -> NoteItemsCodec.parseVoiceClips(note.itemsJson).isNotEmpty()
            else -> false
        }
    }

    fun flushIfNeeded() {
        if (deletedOrExplicitlySaved) return
        val updated = buildUpdatedNote()
        if (hasPersistedOnce || hasMeaningfulContent(updated)) {
            hasPersistedOnce = true
            onAutoSave(updated)
        }
    }

    val latestFlush by rememberUpdatedState(::flushIfNeeded)
    val lifecycleOwner = LocalLifecycleOwner.current

    // Auto-save smoothly while editing without needing the Save button.
    LaunchedEffect(
        title,
        body,
        isPinned,
        leftHeader,
        rightHeader,
        extraHeaders,
        checklistItems,
        specialRows,
        voiceClips,
    ) {
        delay(400L)
        latestFlush()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                latestFlush()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (voiceRecordingState.isRecording &&
                voiceRecordingState.targetNoteRemoteId == initialNote.remoteId
            ) {
                onCancelVoiceRecording()
            }
            latestFlush()
        }
    }

    Dialog(
        onDismissRequest = {
            stopActiveRecordingIntoList()
            flushIfNeeded()
            deletedOrExplicitlySaved = true
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            color = BackgroundDark,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Editor Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceDark)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = {
                            stopActiveRecordingIntoList()
                            flushIfNeeded()
                            deletedOrExplicitlySaved = true
                            onDismiss()
                        },
                    ) {
                        Text("Close", color = TextSecondary, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = if (isPinned) "Pinned" else "Pin",
                        color = if (isPinned) PrimarySky else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isPinned) PrimaryContainerDark else SurfaceElevatedDark)
                            .clickable { isPinned = !isPinned }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    if (onDelete != null && hasPersistedOnce) {
                        TextButton(
                            onClick = {
                                if (isRecordingThisNote) onCancelVoiceRecording()
                                deletedOrExplicitlySaved = true
                                onDelete()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = ErrorCoral),
                        ) {
                            Text("Delete", fontSize = 13.sp)
                        }
                    }
                    Surface(
                        onClick = {
                            stopActiveRecordingIntoList()
                            deletedOrExplicitlySaved = true
                            onSave(buildUpdatedNote())
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = PrimaryContainerDark,
                        border = BorderStroke(1.dp, PrimarySky.copy(alpha = 0.6f)),
                    ) {
                        Text(
                            text = "Save",
                            color = PrimarySky,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
                HorizontalDivider(color = BorderSubtle, thickness = 1.dp)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Title / Label input
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (title.isEmpty()) {
                            Text(
                                text = if (initialNote.noteType == NoteTypes.VOICE) "Label" else "Title",
                                color = TextMuted,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        BasicTextField(
                            value = title,
                            onValueChange = { title = sanitizeNoteInput(title, it, allowNewlines = false) },
                            textStyle = TextStyle(
                                color = TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            cursorBrush = SolidColor(PrimarySky),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    when (initialNote.noteType) {
                        NoteTypes.NORMAL -> {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceDark,
                                border = BorderStroke(1.dp, BorderSubtle),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                ) {
                                    if (body.isEmpty()) {
                                        Text(
                                            text = "Write your note...",
                                            color = TextMuted,
                                            fontSize = 15.sp,
                                        )
                                    }
                                    BasicTextField(
                                        value = body,
                                        onValueChange = { body = sanitizeNoteInput(body, it) },
                                        textStyle = TextStyle(
                                            color = TextPrimary,
                                            fontSize = 15.sp,
                                            lineHeight = 22.sp,
                                        ),
                                        cursorBrush = SolidColor(PrimarySky),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 280.dp),
                                    )
                                }
                            }
                        }

                        NoteTypes.CHECKLIST -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                checklistItems.forEachIndexed { index, item ->
                                    val requester = remember(item.id) { FocusRequester() }
                                    LaunchedEffect(focusChecklistId) {
                                        if (focusChecklistId == item.id) {
                                            requester.requestFocus()
                                            focusChecklistId = null
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = SurfaceDark,
                                        border = BorderStroke(1.dp, BorderSubtle),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(modifier = Modifier.padding(top = 2.dp)) {
                                                NoteMiniCheckbox(
                                                    checked = item.done,
                                                    onClick = {
                                                        checklistItems = checklistItems.map {
                                                            if (it.id == item.id) it.copy(done = !it.done) else it
                                                        }
                                                    },
                                                )
                                            }
                                            Box(modifier = Modifier.weight(1f)) {
                                                if (item.text.isEmpty()) {
                                                    Text("List item...", color = TextMuted, fontSize = 14.sp)
                                                }
                                                BasicTextField(
                                                    value = item.text,
                                                    onValueChange = { newText ->
                                                        val clean = sanitizeNoteInput(item.text, newText, allowNewlines = false)
                                                        checklistItems = checklistItems.map {
                                                            if (it.id == item.id) it.copy(text = clean) else it
                                                        }
                                                    },
                                                    textStyle = TextStyle(
                                                        color = if (item.done) TextMuted else TextPrimary,
                                                        fontSize = 14.sp,
                                                        lineHeight = 20.sp,
                                                        textDecoration = if (item.done) {
                                                            TextDecoration.LineThrough
                                                        } else {
                                                            TextDecoration.None
                                                        },
                                                    ),
                                                    cursorBrush = SolidColor(PrimarySky),
                                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                                    keyboardActions = KeyboardActions(
                                                        onNext = {
                                                            val added = ChecklistNoteItem()
                                                            val next = checklistItems.toMutableList()
                                                            next.add(index + 1, added)
                                                            checklistItems = next
                                                            focusChecklistId = added.id
                                                        },
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .focusRequester(requester),
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            val copyItem = ChecklistNoteItem(
                                                                text = item.text,
                                                                done = false,
                                                            )
                                                            val next = checklistItems.toMutableList()
                                                            next.add(index + 1, copyItem)
                                                            checklistItems = next
                                                            focusChecklistId = copyItem.id
                                                        }
                                                        .padding(6.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Canvas(modifier = Modifier.size(13.dp)) {
                                                        val s = Stroke(width = 1.4.dp.toPx())
                                                        drawRoundRect(
                                                            color = TextMuted,
                                                            topLeft = Offset(size.width * 0.34f, size.height * 0.34f),
                                                            size = androidx.compose.ui.geometry.Size(
                                                                size.width * 0.56f,
                                                                size.height * 0.56f,
                                                            ),
                                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                                                            style = s,
                                                        )
                                                        drawLine(
                                                            color = TextMuted,
                                                            start = Offset(size.width * 0.1f, size.height * 0.66f),
                                                            end = Offset(size.width * 0.1f, size.height * 0.1f),
                                                            strokeWidth = s.width,
                                                            cap = StrokeCap.Round,
                                                        )
                                                        drawLine(
                                                            color = TextMuted,
                                                            start = Offset(size.width * 0.1f, size.height * 0.1f),
                                                            end = Offset(size.width * 0.66f, size.height * 0.1f),
                                                            strokeWidth = s.width,
                                                            cap = StrokeCap.Round,
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "×",
                                                    color = TextMuted,
                                                    fontSize = 18.sp,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            val filtered = checklistItems.filterNot { it.id == item.id }
                                                            checklistItems = filtered.ifEmpty { listOf(ChecklistNoteItem()) }
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    onClick = {
                                        val added = ChecklistNoteItem()
                                        checklistItems = checklistItems + added
                                        focusChecklistId = added.id
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = SurfaceElevatedDark,
                                    border = BorderStroke(1.dp, BorderSubtle),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 11.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "+ Add",
                                            color = PrimarySky,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }

                        NoteTypes.SPECIAL -> {
                            SpecialNoteLedgerEditor(
                                leftHeader = leftHeader,
                                rightHeader = rightHeader,
                                extraHeaders = extraHeaders,
                                rows = specialRows,
                                focusRowId = focusRowId,
                                onClearFocusRequest = { focusRowId = null },
                                onLeftHeaderChange = { leftHeader = it },
                                onRightHeaderChange = { rightHeader = it },
                                onExtraHeadersChange = { extraHeaders = it },
                                onRowsChange = { specialRows = it },
                                onAddColumn = {
                                    val colNum = extraHeaders.size + 3
                                    extraHeaders = extraHeaders + "Column $colNum"
                                    specialRows = specialRows.map { r ->
                                        r.copy(extras = r.extras + "")
                                    }
                                },
                                onRemoveExtraColumn = { extraIdx ->
                                    extraHeaders = extraHeaders.filterIndexed { i, _ -> i != extraIdx }
                                    specialRows = specialRows.map { r ->
                                        r.copy(extras = r.extras.filterIndexed { i, _ -> i != extraIdx })
                                    }
                                },
                                onAddRowAndFocus = {
                                    val newRow = SpecialNoteRow(
                                        extras = List(extraHeaders.size) { "" },
                                    )
                                    specialRows = specialRows + newRow
                                    focusRowId = newRow.id
                                },
                                onDuplicateRow = { index ->
                                    val src = specialRows.getOrNull(index) ?: return@SpecialNoteLedgerEditor
                                    val copyRow = src.copy(
                                        id = java.util.UUID.randomUUID().toString(),
                                        done = false,
                                    )
                                    val next = specialRows.toMutableList()
                                    next.add(index + 1, copyRow)
                                    specialRows = next
                                    focusRowId = copyRow.id
                                },
                            )
                        }

                        NoteTypes.VOICE -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                voiceClips.forEach { clip ->
                                    val isCurrent = voicePlaybackState.playingClipId == clip.id
                                    val isPlaying = isCurrent && voicePlaybackState.isPlaying
                                    val isLoading = voicePlaybackState.loadingClipId == clip.id
                                    val totalMs = if (isCurrent && voicePlaybackState.durationMs > 0L) {
                                        voicePlaybackState.durationMs
                                    } else {
                                        clip.durationMs
                                    }
                                    val progressFraction = if (isCurrent && totalMs > 0L) {
                                        (voicePlaybackState.positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = SurfaceDark,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (isCurrent) PrimarySky.copy(alpha = 0.55f) else BorderSubtle,
                                        ),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                VoicePlayPauseBadge(
                                                    isPlaying = isPlaying,
                                                    isLoading = isLoading,
                                                    isActive = isCurrent,
                                                    size = 32.dp,
                                                    onClick = { onTogglePlayVoiceClip(clip) },
                                                )
                                                Box(modifier = Modifier.weight(1f)) {
                                                    if (clip.label.isEmpty()) {
                                                        Text("Clip label...", color = TextMuted, fontSize = 14.sp)
                                                    }
                                                    BasicTextField(
                                                        value = clip.label,
                                                        onValueChange = { updated ->
                                                            val clean = sanitizeNoteInput(
                                                                clip.label,
                                                                updated,
                                                                allowNewlines = false,
                                                            )
                                                            voiceClips = voiceClips.map {
                                                                if (it.id == clip.id) it.copy(label = clean) else it
                                                            }
                                                        },
                                                        singleLine = true,
                                                        textStyle = TextStyle(
                                                            color = TextPrimary,
                                                            fontSize = 14.sp,
                                                        ),
                                                        cursorBrush = SolidColor(PrimarySky),
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
                                                }
                                                Text(
                                                    text = if (isCurrent) {
                                                        "${formatVoiceDuration(voicePlaybackState.positionMs)} / ${formatVoiceDuration(totalMs)}"
                                                    } else {
                                                        formatVoiceDuration(totalMs)
                                                    },
                                                    color = if (isCurrent) PrimarySky else TextMuted,
                                                    fontSize = 12.sp,
                                                )
                                                Text(
                                                    text = "×",
                                                    color = TextMuted,
                                                    fontSize = 18.sp,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            onDeleteVoiceClips(listOf(clip))
                                                            voiceClips = voiceClips.filterNot { it.id == clip.id }
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                            if (isCurrent) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(3.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(SurfaceElevatedDark),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(progressFraction)
                                                            .fillMaxHeight()
                                                            .background(PrimarySky),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    onClick = {
                                        if (isRecordingThisNote) {
                                            stopActiveRecordingIntoList()
                                        } else {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO,
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                voicePermissionDenied = false
                                                onStartVoiceRecording(initialNote.remoteId)
                                            } else {
                                                recordPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isRecordingThisNote) ErrorCoral.copy(alpha = 0.14f) else SurfaceElevatedDark,
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isRecordingThisNote) ErrorCoral.copy(alpha = 0.65f) else BorderSubtle,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Canvas(modifier = Modifier.size(10.dp)) {
                                            if (isRecordingThisNote) {
                                                drawRoundRect(
                                                    color = ErrorCoral,
                                                    cornerRadius = CornerRadius(2.dp.toPx()),
                                                )
                                            } else {
                                                drawCircle(color = ErrorCoral)
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isRecordingThisNote) {
                                                "Stop (${formatVoiceDuration(voiceRecordingState.elapsedMs)})"
                                            } else {
                                                "Record"
                                            },
                                            color = if (isRecordingThisNote) ErrorCoral else PrimarySky,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }

                                if (voicePermissionDenied) {
                                    Text(
                                        text = "Microphone permission required to record",
                                        color = ErrorCoral,
                                        fontSize = 12.sp,
                                    )
                                }
                                voicePlaybackState.errorMessage?.let { err ->
                                    Text(
                                        text = err,
                                        color = ErrorCoral,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecialNoteLedgerEditor(
    leftHeader: String,
    rightHeader: String,
    extraHeaders: List<String>,
    rows: List<SpecialNoteRow>,
    focusRowId: String?,
    onClearFocusRequest: () -> Unit,
    onLeftHeaderChange: (String) -> Unit,
    onRightHeaderChange: (String) -> Unit,
    onExtraHeadersChange: (List<String>) -> Unit,
    onRowsChange: (List<SpecialNoteRow>) -> Unit,
    onAddColumn: () -> Unit,
    onRemoveExtraColumn: (Int) -> Unit,
    onAddRowAndFocus: () -> Unit,
    onDuplicateRow: (Int) -> Unit,
) {
    val totalCols = 2 + extraHeaders.size
    val isMultiCol = extraHeaders.isNotEmpty()
    val tableModifier = if (isMultiCol) {
        Modifier.horizontalScroll(rememberScrollState())
    } else {
        Modifier.fillMaxWidth()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = SurfaceDark,
            border = BorderStroke(1.dp, BorderSubtle),
        ) {
            Column(modifier = tableModifier) {
                // Editable Column Headers with crisp vertical dividers
                Row(
                    modifier = Modifier
                        .let { if (isMultiCol) it else it.fillMaxWidth() }
                        .height(IntrinsicSize.Min)
                        .background(SurfaceElevatedDark),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(modifier = Modifier.width(28.dp))
                    BasicTextField(
                        value = leftHeader,
                        onValueChange = onLeftHeaderChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = PrimarySky,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        cursorBrush = SolidColor(PrimarySky),
                        modifier = Modifier
                            .let { if (isMultiCol) it.width(150.dp) else it.weight(1f) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(PrimarySky.copy(alpha = 0.45f)),
                    )
                    BasicTextField(
                        value = rightHeader,
                        onValueChange = onRightHeaderChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = PrimarySky,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        cursorBrush = SolidColor(PrimarySky),
                        modifier = Modifier
                            .let { if (isMultiCol) it.width(150.dp) else it.weight(1f) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                    extraHeaders.forEachIndexed { extraIdx, hdr ->
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(PrimarySky.copy(alpha = 0.45f)),
                        )
                        Row(
                            modifier = Modifier
                                .width(150.dp)
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BasicTextField(
                                value = hdr,
                                onValueChange = { updated ->
                                    onExtraHeadersChange(
                                        extraHeaders.mapIndexed { i, h -> if (i == extraIdx) updated else h },
                                    )
                                },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = PrimarySky,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                cursorBrush = SolidColor(PrimarySky),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "×",
                                color = TextMuted,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .clickable { onRemoveExtraColumn(extraIdx) }
                                    .padding(horizontal = 2.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(26.dp))
                }

                // Paired Rows
                rows.forEachIndexed { index, row ->
                    val cellRequesters = remember(row.id, totalCols) {
                        List(totalCols) { FocusRequester() }
                    }
                    var rowMenuOpen by remember(row.id) { mutableStateOf(false) }

                    LaunchedEffect(focusRowId) {
                        if (focusRowId == row.id) {
                            cellRequesters.firstOrNull()?.requestFocus()
                            onClearFocusRequest()
                        }
                    }

                    HorizontalDivider(color = BorderSubtle, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .let { if (isMultiCol) it else it.fillMaxWidth() }
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .fillMaxHeight()
                                .clickable {
                                    onRowsChange(
                                        rows.map { if (it.id == row.id) it.copy(done = !it.done) else it },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            NoteMiniCheckbox(checked = row.done)
                        }

                        for (colIdx in 0 until totalCols) {
                            if (colIdx > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(BorderSubtle),
                                )
                            }
                            val cellVal = when (colIdx) {
                                0 -> row.left
                                1 -> row.right
                                else -> row.extras.getOrElse(colIdx - 2) { "" }
                            }
                            val cellWidthMod = if (isMultiCol) Modifier.width(150.dp) else Modifier.weight(1f)
                            Box(
                                modifier = cellWidthMod.padding(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                if (cellVal.isEmpty()) {
                                    val hint = when (colIdx) {
                                        0 -> "Item / Offer..."
                                        1 -> "Action / Time..."
                                        else -> "${extraHeaders.getOrElse(colIdx - 2) { "Column ${colIdx + 1}" }}..."
                                    }
                                    Text(hint, color = TextMuted, fontSize = 13.sp)
                                }
                                BasicTextField(
                                    value = cellVal,
                                    onValueChange = { updated ->
                                        val clean = sanitizeNoteInput(cellVal, updated)
                                        onRowsChange(
                                            rows.map { r ->
                                                if (r.id != row.id) {
                                                    r
                                                } else when (colIdx) {
                                                    0 -> r.copy(left = clean)
                                                    1 -> r.copy(right = clean)
                                                    else -> {
                                                        val nextExtras = List(extraHeaders.size) { i ->
                                                            if (i == colIdx - 2) clean else r.extras.getOrElse(i) { "" }
                                                        }
                                                        r.copy(extras = nextExtras)
                                                    }
                                                }
                                            },
                                        )
                                    },
                                    textStyle = TextStyle(
                                        color = when {
                                            row.done -> TextMuted
                                            colIdx == 0 -> TextPrimary
                                            else -> TextSecondary
                                        },
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        textDecoration = if (row.done) {
                                            TextDecoration.LineThrough
                                        } else {
                                            TextDecoration.None
                                        },
                                    ),
                                    cursorBrush = SolidColor(PrimarySky),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(
                                        onNext = {
                                            if (colIdx < totalCols - 1) {
                                                cellRequesters[colIdx + 1].requestFocus()
                                            } else if (index == rows.lastIndex) {
                                                onAddRowAndFocus()
                                            }
                                        },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(cellRequesters[colIdx]),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .fillMaxHeight()
                                .clickable { rowMenuOpen = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "⋮",
                                color = TextMuted,
                                fontSize = 15.sp,
                            )
                            DropdownMenu(
                                expanded = rowMenuOpen,
                                onDismissRequest = { rowMenuOpen = false },
                                containerColor = SurfaceElevatedDark,
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Copy row below", color = PrimarySky, fontSize = 13.sp) },
                                    onClick = {
                                        rowMenuOpen = false
                                        onDuplicateRow(index)
                                    },
                                )
                                if (index > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Move up", color = TextPrimary, fontSize = 13.sp) },
                                        onClick = {
                                            rowMenuOpen = false
                                            val copy = rows.toMutableList()
                                            val moved = copy.removeAt(index)
                                            copy.add(index - 1, moved)
                                            onRowsChange(copy)
                                        },
                                    )
                                }
                                if (index < rows.lastIndex) {
                                    DropdownMenuItem(
                                        text = { Text("Move down", color = TextPrimary, fontSize = 13.sp) },
                                        onClick = {
                                            rowMenuOpen = false
                                            val copy = rows.toMutableList()
                                            val moved = copy.removeAt(index)
                                            copy.add(index + 1, moved)
                                            onRowsChange(copy)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete row", color = ErrorCoral, fontSize = 13.sp) },
                                    onClick = {
                                        rowMenuOpen = false
                                        val remaining = rows.filterNot { it.id == row.id }
                                        onRowsChange(
                                            remaining.ifEmpty {
                                                listOf(SpecialNoteRow(extras = List(extraHeaders.size) { "" }))
                                            },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                onClick = onAddRowAndFocus,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                color = SurfaceElevatedDark,
                border = BorderStroke(1.dp, BorderSubtle),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "+ Add Row",
                        color = PrimarySky,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Surface(
                onClick = onAddColumn,
                shape = RoundedCornerShape(10.dp),
                color = SurfaceElevatedDark,
                border = BorderStroke(1.dp, BorderSubtle),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "+ Add Column",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private val invisibleCharsRegex = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060\\uFEFF]")
private val nonBreakingSpaceRegex = Regex("[\\u00A0\\u2007\\u202F]")

private fun cleanOnSave(value: String, singleLine: Boolean = false): String {
    val cleaned = value
        .replace(invisibleCharsRegex, "")
        .replace(nonBreakingSpaceRegex, " ")
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .trim()
    return if (singleLine) cleaned.replace(Regex("\\s*\\n+\\s*"), " ") else cleaned
}

private fun sanitizeNoteInput(
    previous: String,
    updated: String,
    allowNewlines: Boolean = true,
): String {
    var cleaned = updated
        .replace(invisibleCharsRegex, "")
        .replace(nonBreakingSpaceRegex, " ")
        .replace("\r\n", "\n")
        .replace('\r', '\n')
    if (cleaned.length - previous.length > 1) {
        cleaned = cleaned.trim()
    }
    if (!allowNewlines) {
        cleaned = cleaned.replace(Regex("\\s*\\n+\\s*"), " ")
    }
    return cleaned
}
