package com.pinlist.app.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pinlist.app.BuildConfig
import com.pinlist.app.R
import com.pinlist.app.audio.VoicePlaybackState
import com.pinlist.app.audio.VoiceRecordingState
import com.pinlist.app.cloud.SyncState
import com.pinlist.app.data.AuthSession
import com.pinlist.app.data.NoteEntity
import com.pinlist.app.data.TaskEntity
import com.pinlist.app.data.VoiceClipItem
import com.pinlist.app.ui.theme.AmberContainer
import com.pinlist.app.ui.theme.AmberWarning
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
import com.pinlist.app.update.UpdateInfo
import com.pinlist.app.update.UpdateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PinListScreen(
    uiState: PinListUiState,
    onAddTask: (String) -> Unit,
    onToggleTask: (Long) -> Unit,
    onEditTask: (Long, String) -> Unit,
    onMoveTaskUp: (Long) -> Unit,
    onMoveTaskDown: (Long) -> Unit,
    onReorderTasks: (List<Long>) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onSaveNote: (NoteEntity) -> Unit,
    onToggleNotePinned: (Long) -> Unit,
    onSetNoteGroup: (Long, String) -> Unit,
    onRenameNoteGroup: (String, String) -> Unit,
    onClearNoteGroup: (String) -> Unit,
    onMoveNoteUp: (Long) -> Unit,
    onMoveNoteDown: (Long) -> Unit,
    onMoveNoteToTop: (Long) -> Unit,
    onMoveNoteToBottom: (Long) -> Unit,
    onReorderNotes: (List<Long>) -> Unit,
    onDeleteNote: (Long, String) -> Unit,
    onStartVoiceRecording: (String) -> Boolean,
    onStopVoiceRecording: () -> VoiceClipItem?,
    onCancelVoiceRecording: () -> Unit,
    onTogglePlayVoiceClip: (VoiceClipItem) -> Unit,
    onDeleteVoiceClips: (List<VoiceClipItem>) -> Unit,
    onTogglePinning: (Boolean) -> Unit,
    onSignInWithGitHub: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (UpdateInfo) -> Unit,
    onInstallUpdate: (File) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
) {
    var draftTitle by rememberSaveable { mutableStateOf("") }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var isCompletedExpanded by rememberSaveable { mutableStateOf(false) }
    var activeTab by rememberSaveable { mutableStateOf("todo") }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current

    var dragActiveTasks by remember { mutableStateOf<List<TaskEntity>?>(null) }
    var pendingReorderIds by remember { mutableStateOf<List<Long>?>(null) }
    var draggingTaskId by remember { mutableStateOf<Long?>(null) }
    var elevatedTaskId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var completingIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val latestActiveTasks by rememberUpdatedState(uiState.activeTasks)
    val latestOnReorderTasks by rememberUpdatedState(onReorderTasks)
    val displayedActiveTasks = dragActiveTasks ?: uiState.activeTasks

    LaunchedEffect(uiState.activeTasks, draggingTaskId, pendingReorderIds) {
        if (draggingTaskId == null && dragActiveTasks != null) {
            val expected = pendingReorderIds
            if (expected == null || uiState.activeTasks.map { it.id } == expected) {
                dragActiveTasks = null
                pendingReorderIds = null
            } else {
                delay(500L)
                dragActiveTasks = null
                pendingReorderIds = null
            }
        }
    }

    fun elevateBriefly(taskId: Long) {
        elevatedTaskId = taskId
        coroutineScope.launch {
            delay(380L)
            if (elevatedTaskId == taskId) {
                elevatedTaskId = null
            }
        }
    }

    LaunchedEffect(uiState.activeTasks) {
        if (completingIds.isNotEmpty()) {
            val activeIdSet = uiState.activeTasks.mapTo(HashSet()) { it.id }
            completingIds = completingIds.filterTo(HashSet()) { it in activeIdSet }
        }
    }

    fun submitDraft() {
        val trimmed = draftTitle.trim()
        if (trimmed.isNotEmpty()) {
            onAddTask(trimmed)
            draftTitle = ""
        }
    }

    fun triggerFluidToggle(task: TaskEntity) {
        if (task.isCompleted) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onToggleTask(task.id)
            return
        }
        if (task.id in completingIds) return

        val confirmConstant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(confirmConstant)
        completingIds = completingIds + task.id

        coroutineScope.launch {
            delay(280L)
            onToggleTask(task.id)
        }
    }

    editingTask?.let { taskToEdit ->
        EditTaskDialog(
            task = taskToEdit,
            onDismiss = { editingTask = null },
            onSave = { updatedTitle ->
                onEditTask(taskToEdit.id, updatedTitle)
                editingTask = null
            },
            onDelete = {
                onDeleteTask(taskToEdit.id)
                editingTask = null
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .systemBarsPadding()
            .imePadding(),
    ) {
        HeaderBar(
            isPinningEnabled = uiState.isPinningEnabled,
            authSession = uiState.authSession,
            syncState = uiState.syncState,
            updateState = uiState.updateState,
            onTogglePinning = onTogglePinning,
            onSignInWithGitHub = onSignInWithGitHub,
            onSignOut = onSignOut,
            onSyncNow = onSyncNow,
            onCheckForUpdates = onCheckForUpdates,
        )

        MainTabBar(
            activeTab = activeTab,
            todoCount = uiState.activeTasks.size,
            notesCount = uiState.notes.size,
            onSelectTab = { activeTab = it },
        )

        if (activeTab == "notes") {
            NotesTabContent(
                notes = uiState.notes,
                onSaveNote = onSaveNote,
                onTogglePinned = onToggleNotePinned,
                onSetNoteGroup = onSetNoteGroup,
                onRenameNoteGroup = onRenameNoteGroup,
                onClearNoteGroup = onClearNoteGroup,
                onMoveNoteUp = onMoveNoteUp,
                onMoveNoteDown = onMoveNoteDown,
                onMoveNoteToTop = onMoveNoteToTop,
                onMoveNoteToBottom = onMoveNoteToBottom,
                onReorderNotes = onReorderNotes,
                onDeleteNote = onDeleteNote,
                voiceRecordingState = uiState.voiceRecordingState,
                voicePlaybackState = uiState.voicePlaybackState,
                onStartVoiceRecording = onStartVoiceRecording,
                onStopVoiceRecording = onStopVoiceRecording,
                onCancelVoiceRecording = onCancelVoiceRecording,
                onTogglePlayVoiceClip = onTogglePlayVoiceClip,
                onDeleteVoiceClips = onDeleteVoiceClips,
            )
        } else {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!uiState.systemStatus.hasNotificationPermission) {
                item(key = "perm_banner") {
                    ActionBanner(
                        title = "Notification permission required",
                        description = "Allow PinList to post your persistent checklist in the notification shade.",
                        actionLabel = "Grant",
                        onActionClick = onRequestNotificationPermission,
                    )
                }
            }

            if (!uiState.systemStatus.isIgnoringBatteryOptimizations) {
                item(key = "battery_banner") {
                    ActionBanner(
                        title = "Disable battery optimization",
                        description = "Prevent Android / One UI from pausing the pinned notification service in the background.",
                        actionLabel = "Unrestrict",
                        onActionClick = onRequestBatteryUnrestricted,
                    )
                }
            }

            if (uiState.updateState !is UpdateState.Idle && uiState.updateState !is UpdateState.UpToDate) {
                item(key = "update_banner") {
                    UpdateCard(
                        updateState = uiState.updateState,
                        onDownload = onDownloadUpdate,
                        onInstall = onInstallUpdate,
                        onRetryCheck = onCheckForUpdates,
                    )
                }
            }

            item(key = "composer") {
                TaskComposerCard(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    onSubmit = ::submitDraft,
                )
            }

            if (displayedActiveTasks.isEmpty() && uiState.completedTasks.isEmpty()) {
                item(key = "empty_state") {
                    EmptyChecklistCard()
                }
            }

            if (displayedActiveTasks.isNotEmpty()) {
                item(key = "active_header") {
                    SectionHeader(title = "ACTIVE (${displayedActiveTasks.size})")
                }

                itemsIndexed(
                    items = displayedActiveTasks,
                    key = { _, task -> "task_${task.id}" },
                ) { index, task ->
                    val isDragging = draggingTaskId == task.id
                    val isElevated = isDragging || elevatedTaskId == task.id
                    val scale by animateFloatAsState(
                        targetValue = when {
                            isDragging -> 1.03f
                            isElevated -> 1.015f
                            else -> 1f
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "drag_scale",
                    )
                    val elevation by animateDpAsState(
                        targetValue = when {
                            isDragging -> 12.dp
                            isElevated -> 6.dp
                            else -> 0.dp
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "drag_elevation",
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
                        .pointerInput(task.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragActiveTasks = dragActiveTasks ?: latestActiveTasks
                                    pendingReorderIds = null
                                    draggingTaskId = task.id
                                    elevatedTaskId = task.id
                                    dragOffsetY = 0f
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y

                                    val currentList = dragActiveTasks ?: return@detectDragGesturesAfterLongPress
                                    val visibleItems = listState.layoutInfo.visibleItemsInfo
                                    val draggedItem = visibleItems.firstOrNull {
                                        it.key == "task_${task.id}"
                                    } ?: return@detectDragGesturesAfterLongPress

                                    val draggedCenterY = draggedItem.offset + dragOffsetY + draggedItem.size / 2f
                                    val targetItem = visibleItems.firstOrNull { item ->
                                        val keyStr = item.key as? String ?: return@firstOrNull false
                                        keyStr.startsWith("task_") &&
                                            keyStr != draggedItem.key &&
                                            draggedCenterY in item.offset.toFloat()..(item.offset + item.size).toFloat()
                                    }

                                    if (targetItem != null) {
                                        val targetId = (targetItem.key as String)
                                            .removePrefix("task_")
                                            .toLongOrNull()
                                        val fromIndex = currentList.indexOfFirst { it.id == task.id }
                                        val toIndex = if (targetId != null) {
                                            currentList.indexOfFirst { it.id == targetId }
                                        } else {
                                            -1
                                        }
                                        if (fromIndex != -1 && toIndex != -1 && fromIndex != toIndex) {
                                            dragActiveTasks = currentList.toMutableList().apply {
                                                add(toIndex, removeAt(fromIndex))
                                            }
                                            dragOffsetY -= (targetItem.offset - draggedItem.offset).toFloat()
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
                                onDragEnd = {
                                    val finalIds = dragActiveTasks?.map { it.id }
                                    draggingTaskId = null
                                    dragOffsetY = 0f
                                    elevateBriefly(task.id)
                                    if (finalIds != null) {
                                        pendingReorderIds = finalIds
                                        latestOnReorderTasks(finalIds)
                                    } else {
                                        dragActiveTasks = null
                                    }
                                },
                                onDragCancel = {
                                    draggingTaskId = null
                                    dragOffsetY = 0f
                                    dragActiveTasks = null
                                    pendingReorderIds = null
                                    elevatedTaskId = null
                                },
                            )
                        }

                    TaskRowCard(
                        modifier = dragModifier,
                        task = task,
                        visuallyChecked = task.isCompleted || task.id in completingIds,
                        isDragging = isElevated,
                        shadowElevation = elevation,
                        canMoveUp = index > 0,
                        canMoveDown = index < displayedActiveTasks.lastIndex,
                        onToggle = { triggerFluidToggle(task) },
                        onEdit = { editingTask = task },
                        onMoveUp = {
                            dragActiveTasks = null
                            pendingReorderIds = null
                            elevateBriefly(task.id)
                            onMoveTaskUp(task.id)
                        },
                        onMoveDown = {
                            dragActiveTasks = null
                            pendingReorderIds = null
                            elevateBriefly(task.id)
                            onMoveTaskDown(task.id)
                        },
                        onDelete = { onDeleteTask(task.id) },
                    )
                }
            }

            if (uiState.completedTasks.isNotEmpty()) {
                item(key = "completed_header") {
                    Row(
                        modifier = Modifier
                            .animateItem(
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { isCompletedExpanded = !isCompletedExpanded }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "COMPLETED (${uiState.completedTasks.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                painter = painterResource(
                                    id = if (isCompletedExpanded) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down,
                                ),
                                contentDescription = if (isCompletedExpanded) "Collapse completed" else "Expand completed",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                if (isCompletedExpanded) {
                    itemsIndexed(
                        items = uiState.completedTasks,
                        key = { _, task -> "done_${task.id}" },
                    ) { _, task ->
                        TaskRowCard(
                            modifier = Modifier.animateItem(),
                            task = task,
                            visuallyChecked = task.isCompleted,
                            isDragging = false,
                            shadowElevation = 0.dp,
                            canMoveUp = false,
                            canMoveDown = false,
                            onToggle = { triggerFluidToggle(task) },
                            onEdit = { editingTask = task },
                            onMoveUp = {},
                            onMoveDown = {},
                            onDelete = { onDeleteTask(task.id) },
                        )
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
        }
    }
}

@Composable
private fun MainTabBar(
    activeTab: String,
    todoCount: Int,
    notesCount: Int,
    onSelectTab: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                Triple("todo", "To-Do", todoCount),
                Triple("notes", "Notes", notesCount),
            ).forEach { (key, label, count) ->
                val selected = activeTab == key
                Surface(
                    onClick = { onSelectTab(key) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) PrimaryContainerDark else Color.Transparent,
                    border = if (selected) {
                        BorderStroke(1.dp, PrimarySky.copy(alpha = 0.45f))
                    } else {
                        null
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (count > 0) "$label ($count)" else label,
                            color = if (selected) PrimarySky else TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderBar(
    isPinningEnabled: Boolean,
    authSession: AuthSession?,
    syncState: SyncState,
    updateState: UpdateState,
    onTogglePinning: (Boolean) -> Unit,
    onSignInWithGitHub: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onCheckForUpdates: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val isSyncing = syncState == SyncState.Syncing
    val syncTint = when {
        authSession == null -> TextMuted
        syncState == SyncState.Live -> EmeraldDone
        isSyncing -> PrimarySky
        syncState is SyncState.Error -> AmberWarning
        else -> TextSecondary
    }

    val spinTransition = rememberInfiniteTransition(label = "sync_spin")
    val rotation by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sync_angle",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrimaryContainerDark)
                    .border(1.dp, PrimarySky.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_pin_notification),
                    contentDescription = null,
                    tint = PrimarySky,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "PinList",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = {
                    if (authSession != null) onSyncNow() else onSignInWithGitHub()
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_sync),
                    contentDescription = if (authSession != null) "Sync now" else "Sign in to sync",
                    tint = syncTint,
                    modifier = Modifier
                        .size(21.dp)
                        .rotate(if (isSyncing) rotation else 0f),
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_more_vert),
                        contentDescription = "Settings menu",
                        tint = TextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = SurfaceElevatedDark,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.widthIn(min = 240.dp),
                ) {
                    if (authSession != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_github),
                                contentDescription = "GitHub account",
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "@${authSession.githubUsername}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    menuExpanded = false
                                    onSignOut()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    text = "Sign out",
                                    color = ErrorCoral,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    } else {
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = "Sign in with GitHub",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val sub = when (syncState) {
                                        SyncState.Syncing -> "Signing in…"
                                        is SyncState.Error -> syncState.message
                                        else -> "Sync tasks across phone & PC"
                                    }
                                    Text(
                                        text = sub,
                                        color = if (syncState is SyncState.Error) AmberWarning else TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_github),
                                    contentDescription = null,
                                    tint = TextPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onSignInWithGitHub()
                            },
                        )
                    }

                    HorizontalDivider(color = BorderSubtle)

                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Pinned to shade",
                                color = TextPrimary,
                            )
                        },
                        trailingIcon = {
                            Switch(
                                checked = isPinningEnabled,
                                onCheckedChange = { onTogglePinning(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = BackgroundDark,
                                    checkedTrackColor = PrimarySky,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = SurfaceDark,
                                    uncheckedBorderColor = BorderSubtle,
                                ),
                            )
                        },
                        onClick = { onTogglePinning(!isPinningEnabled) },
                    )

                    HorizontalDivider(color = BorderSubtle)

                    DropdownMenuItem(
                        text = {
                            val sub = when (updateState) {
                                UpdateState.UpToDate -> "Up to date (v${BuildConfig.VERSION_NAME})"
                                UpdateState.Checking -> "Checking…"
                                else -> "Current: v${BuildConfig.VERSION_NAME}"
                            }
                            Column {
                                Text(
                                    text = "Check for updates",
                                    color = TextPrimary,
                                )
                                Text(
                                    text = sub,
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                        },
                        onClick = {
                            menuExpanded = false
                            onCheckForUpdates()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EditTaskDialog(
    task: TaskEntity,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var fieldValue by remember(task.id) {
        mutableStateOf(
            TextFieldValue(
                text = task.title,
                selection = TextRange(task.title.length),
            ),
        )
    }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(task.id) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevatedDark,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = "Edit task",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
        },
        text = {
            OutlinedTextField(
                value = fieldValue,
                onValueChange = { fieldValue = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                singleLine = false,
                maxLines = 4,
                placeholder = { Text("Task title", color = TextMuted) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val trimmed = fieldValue.text.trim()
                        if (trimmed.isNotEmpty()) onSave(trimmed)
                    },
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimarySky,
                    unfocusedBorderColor = BorderSubtle,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = PrimarySky,
                ),
            )
        },
        confirmButton = {
            val canSave = fieldValue.text.isNotBlank()
            TextButton(
                enabled = canSave,
                onClick = { onSave(fieldValue.text.trim()) },
            ) {
                Text(
                    text = "Save",
                    color = if (canSave) PrimarySky else TextMuted,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDelete) {
                    Text(
                        text = "Delete",
                        color = ErrorCoral,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Cancel",
                        color = TextSecondary,
                    )
                }
            }
        },
    )
}

@Composable
private fun ActionBanner(
    title: String,
    description: String,
    actionLabel: String,
    onActionClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AmberContainer,
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberWarning,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary.copy(alpha = 0.85f),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            TextButton(
                onClick = onActionClick,
                colors = ButtonDefaults.textButtonColors(
                    containerColor = AmberWarning.copy(alpha = 0.16f),
                    contentColor = AmberWarning,
                ),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = actionLabel,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun TaskComposerCard(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceElevatedDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = "Add new To-Do",
                        color = TextMuted,
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = PrimarySky,
                ),
            )
            val canSubmit = value.isNotBlank()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (canSubmit) PrimarySky else SurfaceDark,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = canSubmit, onClick = onSubmit),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_add_task),
                        contentDescription = "Pin task",
                        tint = if (canSubmit) BackgroundDark else TextMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
    }
}

@Composable
private fun AnimatedTaskCheckbox(
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val boxColor by animateColorAsState(
        targetValue = if (checked) EmeraldDone else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "checkbox_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) EmeraldDone else TextSecondary,
        animationSpec = tween(durationMillis = 180),
        label = "checkbox_border",
    )

    val scale = remember { Animatable(1f) }
    val checkProgress = remember { Animatable(if (checked) 1f else 0f) }
    val pulseRadius = remember { Animatable(1f) }
    val pulseAlpha = remember { Animatable(0f) }

    LaunchedEffect(checked) {
        if (checked) {
            launch {
                scale.snapTo(0.88f)
                scale.animateTo(
                    targetValue = 1.22f,
                    animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
                )
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            launch {
                checkProgress.snapTo(0f)
                checkProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                )
            }
            launch {
                pulseRadius.snapTo(0.95f)
                pulseAlpha.snapTo(0.45f)
                launch {
                    pulseRadius.animateTo(1.7f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
                }
                pulseAlpha.animateTo(0f, tween(durationMillis = 280))
            }
        } else {
            launch { checkProgress.animateTo(0f, tween(durationMillis = 120)) }
            launch { scale.animateTo(1f, spring(stiffness = Spring.StiffnessMedium)) }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (pulseAlpha.value > 0.01f) {
            Canvas(modifier = Modifier.size(22.dp)) {
                drawCircle(
                    color = EmeraldDone.copy(alpha = pulseAlpha.value),
                    radius = (size.minDimension / 2f) * pulseRadius.value,
                )
            }
        }

        Box(
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .clip(RoundedCornerShape(6.dp))
                .background(boxColor)
                .border(1.8.dp, borderColor, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checkProgress.value > 0.01f) {
                Canvas(modifier = Modifier.size(14.dp)) {
                    val w = size.width
                    val h = size.height
                    val fullPath = Path().apply {
                        moveTo(w * 0.16f, h * 0.52f)
                        lineTo(w * 0.42f, h * 0.78f)
                        lineTo(w * 0.86f, h * 0.24f)
                    }
                    val trimmedPath = Path()
                    val measure = PathMeasure().apply { setPath(fullPath, false) }
                    measure.getSegment(0f, measure.length * checkProgress.value, trimmedPath, true)
                    drawPath(
                        path = trimmedPath,
                        color = BackgroundDark,
                        style = Stroke(
                            width = 2.3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskRowCard(
    modifier: Modifier = Modifier,
    task: TaskEntity,
    visuallyChecked: Boolean,
    isDragging: Boolean,
    shadowElevation: androidx.compose.ui.unit.Dp,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val cardColor by animateColorAsState(
        targetValue = if (isDragging) SurfaceElevatedDark else SurfaceDark,
        animationSpec = tween(durationMillis = 150),
        label = "card_bg",
    )
    val cardBorder by animateColorAsState(
        targetValue = if (isDragging) PrimarySky.copy(alpha = 0.65f) else BorderSubtle,
        animationSpec = tween(durationMillis = 150),
        label = "card_border",
    )
    val textColor by animateColorAsState(
        targetValue = if (visuallyChecked) TextMuted else TextPrimary,
        animationSpec = tween(durationMillis = 180),
        label = "title_color",
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardColor,
        shadowElevation = shadowElevation,
        border = BorderStroke(1.dp, cardBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedTaskCheckbox(
                checked = visuallyChecked,
                onToggle = onToggle,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onEdit)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = textColor,
                    textDecoration = if (visuallyChecked) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!task.isCompleted) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_arrow_up),
                        contentDescription = "Move up",
                        tint = if (canMoveUp) TextSecondary else TextMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_arrow_down),
                        contentDescription = "Move down",
                        tint = if (canMoveDown) TextSecondary else TextMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_edit),
                    contentDescription = "Edit task",
                    tint = TextSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_close),
                    contentDescription = "Delete task",
                    tint = TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun UpdateCard(
    updateState: UpdateState,
    onDownload: (UpdateInfo) -> Unit,
    onInstall: (File) -> Unit,
    onRetryCheck: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PrimaryContainerDark,
        border = BorderStroke(1.dp, PrimarySky.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        when (updateState) {
            is UpdateState.Available -> {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update available (v${updateState.info.versionName})",
                            style = MaterialTheme.typography.titleMedium,
                            color = PrimarySky,
                            fontSize = 14.sp,
                        )
                        if (updateState.info.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = updateState.info.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = { onDownload(updateState.info) },
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = PrimarySky,
                            contentColor = BackgroundDark,
                        ),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(text = "Download", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            is UpdateState.Downloading -> {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Downloading v${updateState.info.versionName}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${updateState.progressPercent}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PrimarySky,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { updateState.progressPercent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = PrimarySky,
                        trackColor = SurfaceDark,
                    )
                }
            }

            is UpdateState.ReadyToInstall -> {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "v${updateState.info.versionName} ready to install",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onInstall(updateState.apkFile) },
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = EmeraldDone,
                            contentColor = BackgroundDark,
                        ),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(text = "Install", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            is UpdateState.Error -> {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = updateState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AmberWarning,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            val info = updateState.info
                            if (info != null) onDownload(info) else onRetryCheck()
                        },
                    ) {
                        Text(text = "Retry", color = PrimarySky, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            UpdateState.Checking -> {
                Text(
                    text = "Checking for updates…",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }

            UpdateState.Idle, UpdateState.UpToDate -> Unit
        }
    }
}

@Composable
private fun EmptyChecklistCard() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_pin_notification),
                contentDescription = null,
                tint = PrimarySky.copy(alpha = 0.7f),
                modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "No pinned tasks yet",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Add a task above or use Quick Add straight from your notification shade.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
    }
}
