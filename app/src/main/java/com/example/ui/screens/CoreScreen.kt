package com.example.ui.screens

import android.Manifest
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsAccessibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.automation.ContactMatch
import com.example.data.local.AssistantLanguage
import com.example.data.local.JarvisUserPreferences
import com.example.ui.AiProcessingState
import com.example.ui.ConversationEntry
import com.example.ui.JarvisUiState
import com.example.ui.PendingConfirmation
import com.example.ui.components.JarvisOrb
import com.example.ui.theme.LocalJarvisColors
import com.example.voice.VoiceStatus

@Composable
fun CoreScreen(
    uiState: JarvisUiState,
    preferences: JarvisUserPreferences,
    onVoiceOrbTap: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleBackgroundMode: (Boolean) -> Unit,
    onToggleVoiceFeedback: (Boolean) -> Unit,
    onCycleLanguage: () -> Unit,
    onSendCommand: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onSelectPendingContact: (ContactMatch) -> Unit,
    onUpdateDraftMessage: (String) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onRequestPermission: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var isPortraitExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val extraColors = LocalJarvisColors.current

    LaunchedEffect(uiState.conversation.size) {
        if (uiState.conversation.isNotEmpty()) {
            listState.animateScrollToItem(uiState.conversation.lastIndex)
        }
    }

    val quickCommands = remember(preferences.assistantName) {
        listOf(
            "Aaj mood thoda off hai",
            "Kaise ho? Baat karein?",
            "Instagram kholo",
            "Brightness 50% karo",
            "CapCut mein editing karo",
            "YouTube par relaxing music chalao",
            "Rahul ko WhatsApp message bhejo",
            "${preferences.assistantName}, remember my CapCut preference 1080p 60fps"
        )
    }

    val latestAssistantReply = remember(uiState.conversation) {
        uiState.conversation.lastOrNull { !it.isUser }?.text.orEmpty()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Subtle full-bleed atmospheric portrait backdrop for cohesive main theme
        Image(
            painter = painterResource(id = R.drawable.jarvis_character_main),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            alpha = 0.14f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp)
        ) {
            // Top HUD bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = preferences.assistantName.uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "CALLING YOU: ${preferences.userAddressName.uppercase()} • ${preferences.voicePersona.displayName.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = extraColors.gold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = onCycleLanguage,
                        label = {
                            Text(
                                text = preferences.language.displayName,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("language_cycle_chip")
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = { onToggleBackgroundMode(!preferences.backgroundModeEnabled) },
                        modifier = Modifier.testTag("background_mode_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = "Toggle running ${preferences.assistantName} in background",
                            tint = if (preferences.backgroundModeEnabled || uiState.isBackgroundRunning) {
                                extraColors.verified
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    IconButton(
                        onClick = { onToggleWakeWord(!preferences.wakeWordEnabled) },
                        modifier = Modifier.testTag("wake_word_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Hearing,
                            contentDescription = "Toggle ${preferences.assistantName} wake-word standby",
                            tint = if (preferences.wakeWordEnabled) {
                                extraColors.warning
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    IconButton(
                        onClick = { onToggleVoiceFeedback(!preferences.voiceFeedbackEnabled) },
                        modifier = Modifier.testTag("voice_feedback_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (preferences.voiceFeedbackEnabled) {
                                Icons.Filled.VolumeUp
                            } else {
                                Icons.Filled.VolumeOff
                            },
                            contentDescription = "Toggle ${preferences.assistantName} voice replies",
                            tint = if (preferences.voiceFeedbackEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            // Animated Talking Character Centerpiece
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isPortraitExpanded) Modifier.weight(1f) else Modifier)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                JarvisOrb(
                    assistantName = preferences.assistantName,
                    voiceStatus = uiState.voiceStatus,
                    aiState = uiState.processingState,
                    rmsLevel = uiState.rmsLevel,
                    latestReply = latestAssistantReply,
                    detectedFeeling = uiState.detectedFeeling,
                    isBackgroundRunning = uiState.isBackgroundRunning || preferences.backgroundModeEnabled,
                    isExpanded = isPortraitExpanded,
                    onToggleExpand = { isPortraitExpanded = !isPortraitExpanded },
                    onClick = onVoiceOrbTap,
                    modifier = if (isPortraitExpanded) Modifier.weight(1f) else Modifier
                )
                if (uiState.partialTranscript.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "\"${uiState.partialTranscript}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = uiState.processingState is AiProcessingState.Thinking) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            // Pending Confirmation Gate Card
            uiState.pendingConfirmation?.let { pending ->
                PendingConfirmationCard(
                    pending = pending,
                    onSelectContact = onSelectPendingContact,
                    onUpdateDraftMessage = onUpdateDraftMessage,
                    onConfirm = onConfirmAction,
                    onCancel = onCancelAction
                )
            }

            // Conversation Log (hidden only when portrait focus mode is expanded)
            if (!isPortraitExpanded) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.conversation, key = { it.id }) { entry ->
                        ConversationBubble(
                            assistantName = preferences.assistantName,
                            entry = entry,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                            onOpenWriteSettings = onOpenWriteSettings,
                            onRequestPermission = onRequestPermission
                        )
                    }
                }
            }

            // Quick Hinglish / English command chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickCommands.forEach { cmd ->
                    AssistChip(
                        onClick = { onSendCommand(cmd) },
                        label = {
                            Text(
                                text = cmd,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                }
            }

            // Command Input Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = when (preferences.language) {
                                AssistantLanguage.HINDI -> "${preferences.assistantName} को कमांड दें..."
                                AssistantLanguage.ENGLISH -> "Command ${preferences.assistantName}..."
                                AssistantLanguage.HINGLISH -> "${preferences.assistantName} ko Hinglish ya English mein bolein..."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSendCommand(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input_field")
                )

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    color = if (uiState.voiceStatus == VoiceStatus.LISTENING) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = CircleShape
                ) {
                    IconButton(
                        onClick = onVoiceOrbTap,
                        modifier = Modifier.testTag("mic_dock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = stringResource(R.string.mic_listen_cd),
                            tint = if (uiState.voiceStatus == VoiceStatus.LISTENING) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape
                ) {
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSendCommand(inputText)
                                inputText = ""
                            }
                        },
                        modifier = Modifier.testTag("send_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.send_command_cd),
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingConfirmationCard(
    pending: PendingConfirmation,
    onSelectContact: (ContactMatch) -> Unit,
    onUpdateDraftMessage: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val extraColors = LocalJarvisColors.current
    Card(
        colors = CardDefaults.cardColors(
            containerColor = extraColors.warningContainer.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, extraColors.warning.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("pending_confirmation_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = "Confirmation required",
                    tint = extraColors.warning,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "APPROVAL REQUIRED",
                    style = MaterialTheme.typography.labelLarge,
                    color = extraColors.warning
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = pending.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (pending.matchedContacts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pending.matchedContacts.forEach { contact ->
                        FilterChip(
                            selected = pending.selectedContact?.phoneNumber == contact.phoneNumber,
                            onClick = { onSelectContact(contact) },
                            label = { Text("${contact.displayName} (${contact.phoneNumber})") }
                        )
                    }
                }
            }

            if (pending.steps.any { it.actionType == "SEND_WHATSAPP_MESSAGE" }) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = pending.draftMessage,
                    onValueChange = onUpdateDraftMessage,
                    label = { Text("Message Preview") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("cancel_action_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.cancel_action))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extraColors.verified,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    modifier = Modifier.testTag("confirm_action_button")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.approve_action))
                }
            }
        }
    }
}

@Composable
private fun ConversationBubble(
    assistantName: String,
    entry: ConversationEntry,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onRequestPermission: (String) -> Unit
) {
    val extraColors = LocalJarvisColors.current
    val alignment = if (entry.isUser) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            color = when {
                entry.isUser -> MaterialTheme.colorScheme.primaryContainer
                entry.isError -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (entry.isUser) 18.dp else 4.dp,
                bottomEnd = if (entry.isUser) 4.dp else 18.dp
            ),
            border = if (!entry.isUser) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
            } else null,
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (!entry.isUser && !entry.statusBadge.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${assistantName.uppercase()} • ${entry.statusBadge}",
                            style = MaterialTheme.typography.labelSmall,
                            color = when (entry.statusBadge) {
                                "DONE", "ACTIVE", "READY", "HAPPY" -> extraColors.verified
                                "CARING", "FRIENDLY" -> extraColors.lotus
                                "CONFIRM", "CLARIFY" -> extraColors.warning
                                "FAILED", "BLOCKED", "ERROR", "TIMEOUT" -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (entry.isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )

                if (entry.stepOutcomes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    entry.stepOutcomes.forEach { step ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (step.success) Icons.Filled.CheckCircle else Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = if (step.success) extraColors.verified else extraColors.warning,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = step.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            step.guidanceSteps.forEach { guide ->
                                Row(
                                    modifier = Modifier.padding(start = 22.dp, top = 2.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .padding(top = 2.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = guide,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            if (step.needsAccessibility) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(onClick = onOpenAccessibilitySettings) {
                                    Icon(Icons.Filled.SettingsAccessibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Enable Accessibility Control")
                                }
                            }
                            if (step.needsWriteSettings) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(onClick = onOpenWriteSettings) {
                                    Text("Grant Brightness Permission")
                                }
                            }
                            if (step.needsPermission == Manifest.permission.READ_CONTACTS) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(onClick = { onRequestPermission(Manifest.permission.READ_CONTACTS) }) {
                                    Text("Grant Contacts Permission")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
