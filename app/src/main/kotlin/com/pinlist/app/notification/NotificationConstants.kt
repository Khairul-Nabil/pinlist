package com.pinlist.app.notification

object NotificationConstants {
    const val CHANNEL_ID = "pinlist_persistent_channel_v2"
    const val LEGACY_CHANNEL_ID = "pinlist_persistent_channel"
    const val NOTIFICATION_ID = 1001
    const val UPDATE_CHANNEL_ID = "pinlist_updates_channel"
    const val UPDATE_NOTIFICATION_ID = 1002
    const val MAX_REMOTE_VIEWS_TASKS = 25

    const val ACTION_TOGGLE_TASK = "com.pinlist.app.ACTION_TOGGLE_TASK"
    const val ACTION_QUICK_ADD = "com.pinlist.app.ACTION_QUICK_ADD"
    const val ACTION_NOTIFICATION_DISMISSED = "com.pinlist.app.ACTION_NOTIFICATION_DISMISSED"
    const val ACTION_REFRESH_NOTIFICATION = "com.pinlist.app.ACTION_REFRESH_NOTIFICATION"

    const val EXTRA_TASK_ID = "extra_task_id"
    const val KEY_QUICK_ADD_TEXT = "key_quick_add_text"

    const val REQUEST_CODE_CONTENT = 100
    const val REQUEST_CODE_DISMISS = 101
    const val REQUEST_CODE_QUICK_ADD = 102
    const val REQUEST_CODE_TASK_BASE = 200
}
