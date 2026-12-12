package com.pinlist.app.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.pinlist.app.MainActivity
import com.pinlist.app.R
import com.pinlist.app.data.ShadeSnapshot
import com.pinlist.app.data.TaskEntity
import com.pinlist.app.receiver.NotificationActionReceiver
import com.pinlist.app.receiver.NotificationDismissReceiver

object PinNotificationBuilder {

    private data class RowIds(
        val rowId: Int,
        val checkboxId: Int,
        val titleId: Int,
    )

    private val collapsedSingleRows = listOf(
        RowIds(R.id.collapsed_single_row_1, R.id.collapsed_single_cb_1, R.id.collapsed_single_title_1),
        RowIds(R.id.collapsed_single_row_2, R.id.collapsed_single_cb_2, R.id.collapsed_single_title_2),
    )

    private val collapsedGridRows = listOf(
        RowIds(R.id.collapsed_grid_item_1, R.id.collapsed_grid_cb_1, R.id.collapsed_grid_title_1),
        RowIds(R.id.collapsed_grid_item_2, R.id.collapsed_grid_cb_2, R.id.collapsed_grid_title_2),
        RowIds(R.id.collapsed_grid_item_3, R.id.collapsed_grid_cb_3, R.id.collapsed_grid_title_3),
        RowIds(R.id.collapsed_grid_item_4, R.id.collapsed_grid_cb_4, R.id.collapsed_grid_title_4),
    )

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(NotificationConstants.LEGACY_CHANNEL_ID) != null) {
            manager.deleteNotificationChannel(NotificationConstants.LEGACY_CHANNEL_ID)
        }
        if (manager.getNotificationChannel(NotificationConstants.CHANNEL_ID) != null) return

        // Use IMPORTANCE_DEFAULT with sound & vibration disabled so SystemUI keeps PinList
        // in the primary notification section instead of collapsing it into the Silent tray.
        val channel = NotificationChannel(
            NotificationConstants.CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_description)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun build(context: Context, snapshot: ShadeSnapshot): Notification {
        ensureChannel(context)

        val contentIntent = PendingIntent.getActivity(
            context,
            NotificationConstants.REQUEST_CODE_CONTENT,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val collapsedViews = buildCollapsedViews(context, snapshot, contentIntent)
        val expandedViews = buildExpandedViews(context, snapshot, contentIntent)
        val summaryTitle = buildSummaryTitle(context, snapshot)
        val summarySubtitle = buildSummarySubtitle(context, snapshot)

        val dismissIntent = PendingIntent.getBroadcast(
            context,
            NotificationConstants.REQUEST_CODE_DISMISS,
            Intent(context, NotificationDismissReceiver::class.java).apply {
                action = NotificationConstants.ACTION_NOTIFICATION_DISMISSED
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val quickAddRemoteInput = RemoteInput.Builder(NotificationConstants.KEY_QUICK_ADD_TEXT)
            .setLabel(context.getString(R.string.quick_add_hint))
            .build()

        val quickAddPendingIntent = PendingIntent.getBroadcast(
            context,
            NotificationConstants.REQUEST_CODE_QUICK_ADD,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationConstants.ACTION_QUICK_ADD
            },
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val quickAddAction = NotificationCompat.Action.Builder(
            R.drawable.ic_add_task,
            context.getString(R.string.quick_add_label),
            quickAddPendingIntent,
        )
            .addRemoteInput(quickAddRemoteInput)
            .setAllowGeneratedReplies(false)
            .build()

        return NotificationCompat.Builder(context, NotificationConstants.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pin_notification)
            .setContentTitle(summaryTitle)
            .setContentText(summarySubtitle)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .setContentIntent(contentIntent)
            .setDeleteIntent(dismissIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setSortKey("0000")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(quickAddAction)
            .build()
    }

    private fun buildCollapsedViews(
        context: Context,
        snapshot: ShadeSnapshot,
        contentIntent: PendingIntent,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_collapsed)
        val tasks = snapshot.activeTasks
        views.setOnClickPendingIntent(R.id.collapsed_empty, contentIntent)

        when {
            tasks.isEmpty() -> {
                views.setViewVisibility(R.id.collapsed_empty, View.VISIBLE)
                views.setViewVisibility(R.id.collapsed_single_container, View.GONE)
                views.setViewVisibility(R.id.collapsed_grid_container, View.GONE)
            }
            tasks.size <= 2 -> {
                views.setViewVisibility(R.id.collapsed_empty, View.GONE)
                views.setViewVisibility(R.id.collapsed_single_container, View.VISIBLE)
                views.setViewVisibility(R.id.collapsed_grid_container, View.GONE)
                bindTaskRows(context, views, collapsedSingleRows, tasks)
            }
            else -> {
                views.setViewVisibility(R.id.collapsed_empty, View.GONE)
                views.setViewVisibility(R.id.collapsed_single_container, View.GONE)
                views.setViewVisibility(R.id.collapsed_grid_container, View.VISIBLE)
                bindTaskRows(context, views, collapsedGridRows, tasks)
            }
        }
        return views
    }

    private fun buildExpandedViews(
        context: Context,
        snapshot: ShadeSnapshot,
        contentIntent: PendingIntent,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_expanded)
        views.setOnClickPendingIntent(R.id.tv_expanded_header, contentIntent)
        views.setOnClickPendingIntent(R.id.tv_expanded_empty, contentIntent)

        val headerText = when {
            snapshot.activeCount == 0 && snapshot.completedCount == 0 ->
                context.getString(R.string.app_name)
            snapshot.activeCount == 0 ->
                context.getString(R.string.notif_all_done_title)
            else -> {
                val noun = if (snapshot.activeCount == 1) "task" else "tasks"
                "${snapshot.activeCount} active $noun"
            }
        }
        views.setTextViewText(R.id.tv_expanded_header, headerText)

        val tasks = snapshot.activeTasks.take(NotificationConstants.MAX_REMOTE_VIEWS_TASKS)
        if (tasks.isEmpty()) {
            views.setViewVisibility(R.id.tv_expanded_empty, View.VISIBLE)
            return views
        }

        views.setViewVisibility(R.id.tv_expanded_empty, View.GONE)
        val primaryColor = ContextCompat.getColor(context, R.color.notif_text_primary)
        val completedColor = ContextCompat.getColor(context, R.color.notif_text_completed)

        tasks.forEachIndexed { index, task ->
            val rowViews = RemoteViews(context.packageName, R.layout.notification_task_row).apply {
                setImageViewResource(
                    R.id.task_checkbox,
                    if (task.isCompleted) R.drawable.ic_checkbox_checked else R.drawable.ic_checkbox_unchecked,
                )
                setTextViewText(R.id.task_title, formatTaskTitle(task))
                setTextColor(
                    R.id.task_title,
                    if (task.isCompleted) completedColor else primaryColor,
                )
                setOnClickPendingIntent(
                    R.id.task_row,
                    buildTogglePendingIntent(context, task.id, index),
                )
            }
            views.addView(R.id.expanded_tasks_container, rowViews)
        }

        return views
    }

    private fun bindTaskRows(
        context: Context,
        views: RemoteViews,
        rows: List<RowIds>,
        tasks: List<TaskEntity>,
    ) {
        val primaryColor = ContextCompat.getColor(context, R.color.notif_text_primary)
        val completedColor = ContextCompat.getColor(context, R.color.notif_text_completed)

        rows.forEachIndexed { index, rowIds ->
            val task = tasks.getOrNull(index)
            if (task == null) {
                views.setViewVisibility(rowIds.rowId, View.GONE)
            } else {
                views.setViewVisibility(rowIds.rowId, View.VISIBLE)
                views.setImageViewResource(
                    rowIds.checkboxId,
                    if (task.isCompleted) R.drawable.ic_checkbox_checked else R.drawable.ic_checkbox_unchecked,
                )
                views.setTextViewText(rowIds.titleId, formatTaskTitle(task))
                views.setTextColor(
                    rowIds.titleId,
                    if (task.isCompleted) completedColor else primaryColor,
                )
                views.setOnClickPendingIntent(
                    rowIds.rowId,
                    buildTogglePendingIntent(context, task.id, index),
                )
            }
        }
    }

    private fun buildTogglePendingIntent(
        context: Context,
        taskId: Long,
        slotIndex: Int,
    ): PendingIntent {
        return PendingIntent.getBroadcast(
            context,
            NotificationConstants.REQUEST_CODE_TASK_BASE + slotIndex,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationConstants.ACTION_TOGGLE_TASK
                putExtra(NotificationConstants.EXTRA_TASK_ID, taskId)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun buildSummaryTitle(context: Context, snapshot: ShadeSnapshot): String {
        return when {
            snapshot.activeCount == 0 && snapshot.completedCount == 0 ->
                "${context.getString(R.string.app_name)} • Ready"
            snapshot.activeCount == 0 ->
                "All tasks complete (${snapshot.completedCount} done)"
            snapshot.completedCount > 0 ->
                "${snapshot.activeCount} active • ${snapshot.completedCount} done"
            else -> {
                val noun = if (snapshot.activeCount == 1) "task" else "tasks"
                "${snapshot.activeCount} active $noun"
            }
        }
    }

    private fun buildSummarySubtitle(context: Context, snapshot: ShadeSnapshot): String {
        return if (snapshot.activeTasks.isNotEmpty()) {
            snapshot.activeTasks.take(3).joinToString(" · ") { it.title }
        } else {
            context.getString(R.string.notif_tap_to_expand)
        }
    }

    private fun formatTaskTitle(task: TaskEntity): CharSequence {
        if (!task.isCompleted) return task.title
        return SpannableString(task.title).apply {
            setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
