package com.pinlist.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pinlist.app.BuildConfig
import com.pinlist.app.R
import com.pinlist.app.cloud.SyncState
import com.pinlist.app.data.AuthSession
import com.pinlist.app.data.TaskEntity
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
import java.io.File

@Composable
fun PinListScreen(
    uiState: PinListUiState,
    onAddTask: (String) -> Unit,
    onToggleTask: (Long) -> Unit,
    onEditTask: (Long, String) -> Unit,
    onMoveTaskUp: (Long) -> Unit,
    onMoveTaskDown: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearCompleted: () -> Unit,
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

    fun submitDraft() {
        val trimmed = draftTitle.trim()
        if (trimmed.isNotEmpty()) {
            onAddTask(trimmed)
            draftTitle = ""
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
            activeCount = uiState.activeTasks.size,
            completedCount = uiState.completedTasks.size,
            isPinningEnabled = uiState.isPinningEnabled,
            onTogglePinning = onTogglePinning,
        )

        LazyColumn(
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

            if (uiState.systemStatus.hasNotificationPermission &&
                uiState.systemStatus.isIgnoringBatteryOptimizations
            ) {
                item(key = "ready_pill") {
                    ReadinessStatusPill(isPinningEnabled = uiState.isPinningEnabled)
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

            item(key = "cloud_sync_card") {
                CloudSyncCard(
                    authSession = uiState.authSession,
                    syncState = uiState.syncState,
                    onSignInWithGitHub = onSignInWithGitHub,
                    onSyncNow = onSyncNow,
                    onSignOut = onSignOut,
                )
            }

            item(key = "composer") {
                TaskComposerCard(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    onSubmit = ::submitDraft,
                )
            }

            if (uiState.activeTasks.isEmpty() && uiState.completedTasks.isEmpty()) {
                item(key = "empty_state") {
                    EmptyChecklistCard()
                }
            }

            if (uiState.activeTasks.isNotEmpty()) {
                item(key = "active_header") {
                    SectionHeader(
                        title = "ACTIVE (${uiState.activeTasks.size})",
                        trailing = "Tap text to edit",
                    )
                }

                itemsIndexed(
                    items = uiState.activeTasks,
                    key = { _, task -> "task_${task.id}" },
                ) { index, task ->
                    TaskRowCard(
                        modifier = Modifier.animateItem(),
                        task = task,
                        canMoveUp = index > 0,
                        canMoveDown = index < uiState.activeTasks.lastIndex,
                        onToggle = { onToggleTask(task.id) },
                        onEdit = { editingTask = task },
                        onMoveUp = { onMoveTaskUp(task.id) },
                        onMoveDown = { onMoveTaskDown(task.id) },
                        onDelete = { onDeleteTask(task.id) },
                    )
                }
            }

            if (uiState.completedTasks.isNotEmpty()) {
                item(key = "completed_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "COMPLETED (${uiState.completedTasks.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                        TextButton(
                            onClick = onClearCompleted,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(
                                text = "Clear done",
                                color = PrimarySky,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = uiState.completedTasks,
                    key = { _, task -> "done_${task.id}" },
                ) { _, task ->
                    TaskRowCard(
                        modifier = Modifier.animateItem(),
                        task = task,
                        canMoveUp = false,
                        canMoveDown = false,
                        onToggle = { onToggleTask(task.id) },
                        onEdit = { editingTask = task },
                        onMoveUp = {},
                        onMoveDown = {},
                        onDelete = { onDeleteTask(task.id) },
                    )
                }
            }

            item(key = "version_footer") {
                VersionFooter(
                    updateState = uiState.updateState,
                    onCheckForUpdates = onCheckForUpdates,
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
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
        focusRequester.requestFocus()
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
private fun HeaderBar(
    activeCount: Int,
    completedCount: Int,
    isPinningEnabled: Boolean,
    onTogglePinning: (Boolean) -> Unit,
) {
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
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrimaryContainerDark)
                    .border(1.dp, PrimarySky.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_pin_notification),
                    contentDescription = null,
                    tint = PrimarySky,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "PinList",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
                Text(
                    text = when {
                        activeCount == 0 && completedCount == 0 -> "Ready to pin tasks"
                        activeCount == 0 -> "All tasks completed"
                        else -> "$activeCount active · $completedCount done"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (isPinningEnabled) "Pinned" else "Paused",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isPinningEnabled) PrimarySky else TextMuted,
                fontWeight = FontWeight.Medium,
            )
            Switch(
                checked = isPinningEnabled,
                onCheckedChange = onTogglePinning,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BackgroundDark,
                    checkedTrackColor = PrimarySky,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = SurfaceElevatedDark,
                    uncheckedBorderColor = BorderSubtle,
                ),
            )
        }
    }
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
private fun CloudSyncCard(
    authSession: AuthSession?,
    syncState: SyncState,
    onSignInWithGitHub: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (authSession == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_github),
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Cloud Sync",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontSize = 14.sp,
                        )
                        val subtitle = when (syncState) {
                            SyncState.Syncing -> "Signing in with GitHub…"
                            is SyncState.Error -> syncState.message
                            else -> "Sync tasks live with PC web app"
                        }
                        val subtitleColor = when (syncState) {
                            SyncState.Syncing -> PrimarySky
                            is SyncState.Error -> AmberWarning
                            else -> TextSecondary
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = subtitleColor,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = onSignInWithGitHub,
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = PrimaryContainerDark,
                        contentColor = PrimarySky,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = "Sign in",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        } else {
            val statusColor = when (syncState) {
                SyncState.Live -> EmeraldDone
                SyncState.Syncing -> PrimarySky
                is SyncState.Error -> AmberWarning
                SyncState.SignedOut -> TextMuted
            }
            val statusText = when (syncState) {
                SyncState.Live -> "Live sync"
                SyncState.Syncing -> "Syncing…"
                is SyncState.Error -> syncState.message
                SyncState.SignedOut -> "Offline"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_github),
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "@${authSession.githubUsername}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = onSyncNow,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = "Sync",
                            color = PrimarySky,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    TextButton(
                        onClick = onSignOut,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = "Sign out",
                            color = TextMuted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessStatusPill(isPinningEnabled: Boolean) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isPinningEnabled) EmeraldDone else TextMuted),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (isPinningEnabled) {
                    "Shade checklist active · Notifications & battery unrestricted"
                } else {
                    "Pinning paused · Toggle Pinned above to show in shade"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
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
                        text = "Add a task to pin…",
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
private fun SectionHeader(
    title: String,
    trailing: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun TaskRowCard(
    modifier: Modifier = Modifier,
    task: TaskEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val boxColor by animateColorAsState(
        targetValue = if (task.isCompleted) EmeraldDone else Color.Transparent,
        label = "checkbox_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (task.isCompleted) EmeraldDone else TextSecondary,
        label = "checkbox_border",
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(boxColor)
                        .border(1.8.dp, borderColor, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (task.isCompleted) {
                        Text(
                            text = "✓",
                            color = BackgroundDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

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
                    color = if (task.isCompleted) TextMuted else TextPrimary,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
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
private fun VersionFooter(
    updateState: UpdateState,
    onCheckForUpdates: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val label = when (updateState) {
            UpdateState.UpToDate -> "PinList v${BuildConfig.VERSION_NAME} · Up to date"
            else -> "PinList v${BuildConfig.VERSION_NAME}"
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            fontSize = 12.sp,
        )
        TextButton(
            onClick = onCheckForUpdates,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text(
                text = "Check updates",
                color = PrimarySky,
                fontSize = 12.sp,
            )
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
