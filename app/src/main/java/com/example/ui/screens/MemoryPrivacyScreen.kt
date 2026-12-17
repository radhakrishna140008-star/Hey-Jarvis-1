package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AssistantLanguage
import com.example.data.local.CommandLogEntity
import com.example.data.local.IndianGirlVoicePersona
import com.example.data.local.JarvisUserPreferences
import com.example.data.local.MemoryCategory
import com.example.data.local.MemoryEntity
import com.example.ui.theme.LocalJarvisColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryPrivacyScreen(
    preferences: JarvisUserPreferences,
    memories: List<MemoryEntity>,
    commandLogs: List<CommandLogEntity>,
    onLanguageChange: (AssistantLanguage) -> Unit,
    onAssistantNameChange: (String) -> Unit,
    onUserAddressNameChange: (String) -> Unit,
    onVoicePersonaChange: (IndianGirlVoicePersona) -> Unit,
    onHdHumanVoiceChange: (Boolean) -> Unit,
    onPreviewVoice: () -> Unit,
    onVoiceFeedbackChange: (Boolean) -> Unit,
    onWakeWordChange: (Boolean) -> Unit,
    onBackgroundModeChange: (Boolean) -> Unit,
    onFriendlyCompanionChange: (Boolean) -> Unit,
    onConfirmCallsChange: (Boolean) -> Unit,
    onConciseRepliesChange: (Boolean) -> Unit,
    onSaveMemory: (MemoryCategory, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearAllMemories: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalJarvisColors.current
    var selectedFilter by remember { mutableStateOf<MemoryCategory?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    var assistantNameInput by remember(preferences.assistantName) {
        mutableStateOf(preferences.assistantName)
    }
    var callingNameInput by remember(preferences.userAddressName) {
        mutableStateOf(preferences.userAddressName)
    }

    val filteredMemories = remember(memories, selectedFilter) {
        if (selectedFilter == null) memories
        else memories.filter { it.category == selectedFilter?.name }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                Text(
                    text = "Identity, Voice & Memory",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Customize her name, what she calls you, her Indian girl voice, and saved preferences.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Assistant Name & Calling Me Name Settings
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, extraColors.gold.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Face, contentDescription = null, tint = extraColors.gold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Assistant & Calling Name",
                            style = MaterialTheme.typography.titleMedium,
                            color = extraColors.gold
                        )
                    }

                    // 1. Assistant Name
                    Text(
                        text = "Assistant Name (Wake & Display)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = assistantNameInput,
                            onValueChange = { assistantNameInput = it },
                            placeholder = { Text("JARVIS / Aanya / Meera") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assistant_name_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onAssistantNameChange(assistantNameInput) },
                            modifier = Modifier.testTag("save_assistant_name_button")
                        ) {
                            Text("Set")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("JARVIS", "Aanya", "Tara", "Meera", "Diya").forEach { preset ->
                            FilterChip(
                                selected = preferences.assistantName.equals(preset, ignoreCase = true),
                                onClick = {
                                    assistantNameInput = preset
                                    onAssistantNameChange(preset)
                                },
                                label = { Text(preset) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // 2. What she calls you
                    Text(
                        text = "What Should She Call You?",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = callingNameInput,
                            onValueChange = { callingNameInput = it },
                            placeholder = { Text("Sir / Boss / Your Name") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("calling_name_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onUserAddressNameChange(callingNameInput) },
                            modifier = Modifier.testTag("save_calling_name_button")
                        ) {
                            Text("Set")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Sir", "Boss", "Bhai", "Dost", "Ji", "Krishna").forEach { preset ->
                            FilterChip(
                                selected = preferences.userAddressName.equals(preset, ignoreCase = true),
                                onClick = {
                                    callingNameInput = preset
                                    onUserAddressNameChange(preset)
                                },
                                label = { Text(preset) }
                            )
                        }
                    }
                }
            }
        }

        // Pure Human Indian Girl Voice Selection
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, extraColors.lotus.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = extraColors.lotus)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Indian Girl Human Voice",
                                style = MaterialTheme.typography.titleMedium,
                                color = extraColors.lotus
                            )
                        }
                        FilledTonalButton(
                            onClick = onPreviewVoice,
                            modifier = Modifier.testTag("preview_voice_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Hear Voice")
                        }
                    }

                    PreferenceSwitchRow(
                        title = "Pure Human HD Voice",
                        subtitle = "Natural expressive Indian girl voice powered by Gemini Speech (falls back to device voice offline)",
                        checked = preferences.hdHumanVoiceEnabled,
                        onCheckedChange = onHdHumanVoiceChange
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IndianGirlVoicePersona.entries.forEach { persona ->
                            FilterChip(
                                selected = preferences.voicePersona == persona,
                                onClick = { onVoicePersonaChange(persona) },
                                label = { Text("${persona.displayName} • ${persona.subtitle.substringBefore(" Indian")}") }
                            )
                        }
                    }
                }
            }
        }

        // Language & Assistant Behavior
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Language & Wake Controls",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistantLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = preferences.language == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.displayName) }
                            )
                        }
                    }

                    PreferenceSwitchRow(
                        title = "Friendly & Emotional Companion",
                        subtitle = "Understand your feelings and chat warmly like a supportive friend",
                        checked = preferences.friendlyCompanionMode,
                        onCheckedChange = onFriendlyCompanionChange
                    )

                    PreferenceSwitchRow(
                        title = "Run in Background (Always-Ready)",
                        subtitle = "Keep a silent notification so she hears 'Hey ${preferences.assistantName}' and helps even when using other apps",
                        checked = preferences.backgroundModeEnabled,
                        onCheckedChange = onBackgroundModeChange
                    )

                    PreferenceSwitchRow(
                        title = "Wake-Word Standby ('Hey ${preferences.assistantName}')",
                        subtitle = "Visible hands-free listening for '${preferences.assistantName}' or 'Jarvis'",
                        checked = preferences.wakeWordEnabled,
                        onCheckedChange = onWakeWordChange
                    )

                    PreferenceSwitchRow(
                        title = "Spoken Voice Replies",
                        subtitle = "Speak confirmations and results aloud",
                        checked = preferences.voiceFeedbackEnabled,
                        onCheckedChange = onVoiceFeedbackChange
                    )

                    PreferenceSwitchRow(
                        title = "Confirm Outgoing Calls",
                        subtitle = "Always verify recipient before placing a phone call",
                        checked = preferences.confirmBeforeOutgoingCalls,
                        onCheckedChange = onConfirmCallsChange
                    )

                    PreferenceSwitchRow(
                        title = "Concise Warm Replies",
                        subtitle = "Keep responses crisp and natural while executing tasks",
                        checked = preferences.conciseReplies,
                        onCheckedChange = onConciseRepliesChange
                    )
                }
            }
        }

        // Privacy Charter
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = extraColors.verifiedContainer.copy(alpha = 0.35f)),
                border = BorderStroke(1.dp, extraColors.verified.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = extraColors.verified)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Zero-Trust Privacy Guardrails",
                            style = MaterialTheme.typography.titleMedium,
                            color = extraColors.verified
                        )
                    }
                    Text(
                        text = "• Passwords, OTPs, PINs, CVVs & banking details are blocked from Memory.\n• Messages, payments, deletions & CapCut exports always require explicit approval.\n• Microphone is only active during visible Push-to-Talk or Wake Standby.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Approved Personal Memory Vault Header + Filter
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Approved Memories (${memories.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row {
                            if (memories.isNotEmpty()) {
                                TextButton(onClick = onClearAllMemories) {
                                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                                }
                            }
                            Button(
                                onClick = { showAddDialog = true },
                                modifier = Modifier.testTag("add_memory_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFilter == null,
                            onClick = { selectedFilter = null },
                            label = { Text("All") }
                        )
                        MemoryCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedFilter == cat,
                                onClick = { selectedFilter = cat },
                                label = { Text(cat.label) }
                            )
                        }
                    }

                    if (filteredMemories.isEmpty()) {
                        Text(
                            text = "No saved memories here yet. Say \"${preferences.assistantName}, remember my CapCut preference is 1080p 60fps\" or tap Add above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            filteredMemories.forEach { memory ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = memory.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = memory.title,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                            Text(
                                                text = memory.content,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onDeleteMemory(memory.id) }) {
                                            Icon(
                                                imageVector = Icons.Filled.Delete,
                                                contentDescription = "Delete memory ${memory.title}",
                                                tint = MaterialTheme.colorScheme.error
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

        // Audit Log Header
        if (commandLogs.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Execution Audit Trail",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            items(commandLogs.take(12), key = { it.id }) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = log.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = log.stepsSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(text = "You: ${log.userUtterance}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "${preferences.assistantName}: ${log.jarvisReply}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMemoryDialog(
            onDismiss = { showAddDialog = false },
            onSave = { cat, title, content ->
                onSaveMemory(cat, title, content)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AddMemoryDialog(
    onDismiss: () -> Unit,
    onSave: (MemoryCategory, String, String) -> Unit
) {
    var category by remember { mutableStateOf(MemoryCategory.EDITING) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Approved Preference") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("e.g. CapCut Export Settings") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Preference / Routine Details") },
                    placeholder = { Text("Never enter passwords, OTPs, or PINs") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(category, title, content) },
                enabled = content.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
