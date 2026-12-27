package com.pinlist.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pinlist.app.ui.MainViewModel
import com.pinlist.app.ui.PinListScreen
import com.pinlist.app.ui.theme.PinListTheme
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingAuthIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current
            val coroutineScope = rememberCoroutineScope()
            var requestedNotifOnce by rememberSaveable { mutableStateOf(false) }
            var pendingInstallApk by remember { mutableStateOf<File?>(null) }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { _ ->
                viewModel.refreshSystemStatusAndSync()
            }

            val installPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult(),
            ) { _ ->
                val apkFile = pendingInstallApk
                if (apkFile != null && packageManager.canRequestPackageInstalls()) {
                    pendingInstallApk = null
                    startActivity(viewModel.buildInstallIntent(apkFile))
                }
            }

            fun installOrRequestPermission(apkFile: File) {
                if (packageManager.canRequestPackageInstalls()) {
                    startActivity(viewModel.buildInstallIntent(apkFile))
                } else {
                    pendingInstallApk = apkFile
                    val intent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName"),
                    )
                    installPermLauncher.launch(intent)
                }
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !uiState.systemStatus.hasNotificationPermission &&
                    !requestedNotifOnce
                ) {
                    requestedNotifOnce = true
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.refreshSystemStatusAndSync()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            PinListTheme {
                PinListScreen(
                    uiState = uiState,
                    onAddTask = viewModel::addTask,
                    onToggleTask = viewModel::toggleTask,
                    onEditTask = viewModel::updateTaskTitle,
                    onMoveTaskUp = viewModel::moveTaskUp,
                    onMoveTaskDown = viewModel::moveTaskDown,
                    onReorderTasks = viewModel::reorderActiveTasks,
                    onDeleteTask = viewModel::deleteTask,
                    onSaveNote = viewModel::saveNote,
                    onToggleNotePinned = viewModel::toggleNotePinned,
                    onSetNoteGroup = viewModel::setNoteGroup,
                    onRenameNoteGroup = viewModel::renameNoteGroup,
                    onClearNoteGroup = viewModel::clearNoteGroup,
                    onMoveNoteUp = viewModel::moveNoteUp,
                    onMoveNoteDown = viewModel::moveNoteDown,
                    onMoveNoteToTop = viewModel::moveNoteToTop,
                    onMoveNoteToBottom = viewModel::moveNoteToBottom,
                    onReorderNotes = viewModel::reorderNotes,
                    onDeleteNote = viewModel::deleteNote,
                    onStartVoiceRecording = viewModel::startVoiceRecording,
                    onStopVoiceRecording = viewModel::stopVoiceRecording,
                    onCancelVoiceRecording = viewModel::cancelVoiceRecording,
                    onTogglePlayVoiceClip = viewModel::togglePlayVoiceClip,
                    onDeleteVoiceClips = viewModel::deleteVoiceClips,
                    onTogglePinning = viewModel::setPinningEnabled,
                    onSignInWithGitHub = {
                        coroutineScope.launch {
                            val authUri = viewModel.createGitHubSignInUri()
                            launchAuthBrowser(authUri)
                        }
                    },
                    onSignOut = viewModel::signOut,
                    onSyncNow = viewModel::syncNow,
                    onCheckForUpdates = viewModel::checkForUpdates,
                    onDownloadUpdate = { info ->
                        viewModel.downloadUpdate(info) { apkFile ->
                            installOrRequestPermission(apkFile)
                        }
                    },
                    onInstallUpdate = ::installOrRequestPermission,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
                                this,
                                Manifest.permission.POST_NOTIFICATIONS,
                            )
                            if (!requestedNotifOnce || shouldShowRationale) {
                                requestedNotifOnce = true
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openNotificationSettings()
                            }
                        }
                    },
                    onRequestBatteryUnrestricted = ::requestBatteryOptimizationExemption,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAuthIntent(intent)
    }

    private fun handleIncomingAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "pinlist" && data.host == "auth-callback") {
            viewModel.handleAuthCallback(data)
        }
    }

    private fun launchAuthBrowser(authUri: Uri) {
        try {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(this, authUri)
        } catch (_: Exception) {
            startActivity(Intent(Intent.ACTION_VIEW, authUri))
        }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        startActivity(intent)
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryOptimizationExemption() {
        val directIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName"),
        )
        try {
            startActivity(directIntent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}
