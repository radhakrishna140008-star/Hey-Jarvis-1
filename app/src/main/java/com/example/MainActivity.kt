package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.local.AssistantLanguage
import com.example.ui.JarvisViewModel
import com.example.ui.screens.CapCutStudioScreen
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.CoreScreen
import com.example.ui.screens.MemoryPrivacyScreen
import com.example.ui.theme.JarvisTheme
import com.example.voice.VoiceStatus

enum class JarvisTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CORE("core", R.string.nav_core, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    CONTROLS("controls", R.string.nav_controls, Icons.Filled.Tune, Icons.Outlined.Tune),
    CAPCUT("capcut", R.string.nav_capcut, Icons.Filled.MovieCreation, Icons.Outlined.MovieCreation),
    MEMORY("memory", R.string.nav_memory, Icons.Filled.Memory, Icons.Outlined.Memory)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            JarvisTheme {
                JarvisAppRoot()
            }
        }
    }
}

@Composable
fun JarvisAppRoot(
    viewModel: JarvisViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val commandLogs by viewModel.commandLogs.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(JarvisTab.CORE) }
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh permissions & Accessibility status whenever returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshTelemetry()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pendingVoiceAfterPermission by remember { mutableStateOf(false) }
    var pendingWakeAfterPermission by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshTelemetry()
        if (granted) {
            if (pendingVoiceAfterPermission) {
                pendingVoiceAfterPermission = false
                viewModel.voiceController.startSingleShotListening()
            }
            if (pendingWakeAfterPermission) {
                pendingWakeAfterPermission = false
                viewModel.setWakeWordEnabled(true)
            }
        } else {
            pendingVoiceAfterPermission = false
            pendingWakeAfterPermission = false
        }
    }

    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshTelemetry()
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            viewModel.deviceController.hasPermission(Manifest.permission.RECORD_AUDIO)
        if (micGranted) {
            viewModel.setBackgroundModeEnabled(true)
        }
    }

    LaunchedEffect(uiState.statusToast) {
        val msg = uiState.statusToast
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusToast()
        }
    }

    if (currentTab != JarvisTab.CORE) {
        BackHandler { currentTab = JarvisTab.CORE }
    }

    val activateMic: () -> Unit = {
        if (viewModel.deviceController.hasPermission(Manifest.permission.RECORD_AUDIO)) {
            if (uiState.voiceStatus == VoiceStatus.LISTENING) {
                viewModel.voiceController.stopListening()
            } else {
                viewModel.voiceController.startSingleShotListening()
            }
        } else {
            pendingVoiceAfterPermission = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val toggleWakeWord: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setWakeWordEnabled(false)
        } else if (viewModel.deviceController.hasPermission(Manifest.permission.RECORD_AUDIO)) {
            viewModel.setWakeWordEnabled(true)
        } else {
            pendingWakeAfterPermission = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val toggleBackgroundMode: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setBackgroundModeEnabled(false)
        } else {
            val missing = buildList {
                if (!viewModel.deviceController.hasPermission(Manifest.permission.RECORD_AUDIO)) {
                    add(Manifest.permission.RECORD_AUDIO)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !viewModel.deviceController.hasPermission(Manifest.permission.POST_NOTIFICATIONS)
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (missing.isEmpty()) {
                viewModel.setBackgroundModeEnabled(true)
            } else {
                backgroundPermissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        JarvisTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        JarvisTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                when (currentTab) {
                    JarvisTab.CORE -> CoreScreen(
                        uiState = uiState,
                        preferences = preferences,
                        onVoiceOrbTap = activateMic,
                        onToggleWakeWord = toggleWakeWord,
                        onToggleBackgroundMode = toggleBackgroundMode,
                        onToggleVoiceFeedback = viewModel::setVoiceFeedbackEnabled,
                        onCycleLanguage = {
                            val entries = AssistantLanguage.entries
                            val next = entries[(entries.indexOf(preferences.language) + 1) % entries.size]
                            viewModel.setLanguage(next)
                        },
                        onSendCommand = viewModel::handleCommand,
                        onConfirmAction = viewModel::confirmPendingAction,
                        onCancelAction = viewModel::cancelPendingAction,
                        onSelectPendingContact = viewModel::selectPendingContact,
                        onUpdateDraftMessage = viewModel::updatePendingDraftMessage,
                        onOpenAccessibilitySettings = viewModel.deviceController::openAccessibilitySettings,
                        onOpenWriteSettings = viewModel.deviceController::openWriteSettingsScreen,
                        onRequestPermission = { perm -> permissionLauncher.launch(perm) }
                    )

                    JarvisTab.CONTROLS -> ControlsScreen(
                        telemetry = uiState.telemetry,
                        deviceController = viewModel.deviceController,
                        onRunCommand = { cmd ->
                            currentTab = JarvisTab.CORE
                            viewModel.handleCommand(cmd)
                        },
                        onRefreshTelemetry = viewModel::refreshTelemetry,
                        onRequestPermission = { perm -> permissionLauncher.launch(perm) },
                        onOpenAccessibilitySettings = viewModel.deviceController::openAccessibilitySettings,
                        onOpenWriteSettings = viewModel.deviceController::openWriteSettingsScreen
                    )

                    JarvisTab.CAPCUT -> CapCutStudioScreen(
                        telemetry = uiState.telemetry,
                        deviceController = viewModel.deviceController,
                        onRunVoiceEditCommand = { cmd ->
                            currentTab = JarvisTab.CORE
                            viewModel.handleCommand(cmd)
                        },
                        onOpenAccessibilitySettings = viewModel.deviceController::openAccessibilitySettings
                    )

                    JarvisTab.MEMORY -> MemoryPrivacyScreen(
                        preferences = preferences,
                        memories = memories,
                        commandLogs = commandLogs,
                        onLanguageChange = viewModel::setLanguage,
                        onAssistantNameChange = viewModel::setAssistantName,
                        onUserAddressNameChange = viewModel::setUserAddressName,
                        onVoicePersonaChange = viewModel::setVoicePersona,
                        onHdHumanVoiceChange = viewModel::setHdHumanVoiceEnabled,
                        onPreviewVoice = viewModel::previewVoiceSample,
                        onVoiceFeedbackChange = viewModel::setVoiceFeedbackEnabled,
                        onWakeWordChange = toggleWakeWord,
                        onBackgroundModeChange = toggleBackgroundMode,
                        onFriendlyCompanionChange = viewModel::setFriendlyCompanionMode,
                        onConfirmCallsChange = viewModel::setConfirmBeforeCalls,
                        onConciseRepliesChange = viewModel::setConciseReplies,
                        onSaveMemory = viewModel::saveManualMemory,
                        onDeleteMemory = viewModel::deleteMemory,
                        onClearAllMemories = viewModel::clearAllMemories
                    )
                }
            }
        }
    }
}
