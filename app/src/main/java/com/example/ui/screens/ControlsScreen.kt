package com.example.ui.screens

import android.Manifest
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsAccessibility
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.automation.DeviceController
import com.example.automation.DeviceTelemetry
import com.example.ui.theme.LocalJarvisColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlsScreen(
    telemetry: DeviceTelemetry?,
    deviceController: DeviceController,
    onRunCommand: (String) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalJarvisColors.current
    var volumeSlider by remember(telemetry?.mediaVolumePercent) {
        mutableFloatStateOf((telemetry?.mediaVolumePercent ?: 50).toFloat())
    }
    var brightnessSlider by remember(telemetry?.brightnessPercent) {
        mutableFloatStateOf((telemetry?.brightnessPercent ?: 50).toFloat())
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
                    text = "Device & App Controls",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Authorized Android integrations, quick hardware controls & social media automation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Permissions & Accessibility Health Deck
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Authorization & System Health",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    PermissionRow(
                        title = "Accessibility Screen Control",
                        subtitle = "Scroll Reels, tap buttons, navigate Back/Home & assist CapCut",
                        granted = telemetry?.accessibilityConnected == true,
                        actionLabel = "Open Settings",
                        icon = Icons.Filled.SettingsAccessibility,
                        onAction = onOpenAccessibilitySettings
                    )

                    PermissionRow(
                        title = "Voice Microphone",
                        subtitle = "Push-to-talk and visible 'Hey Jarvis' wake standby",
                        granted = telemetry?.hasMicPermission == true,
                        actionLabel = "Grant",
                        icon = Icons.Filled.Mic,
                        onAction = { onRequestPermission(Manifest.permission.RECORD_AUDIO) }
                    )

                    PermissionRow(
                        title = "Contacts & Calling",
                        subtitle = "Resolve Rahul / Papa / Mummy and place confirmed calls",
                        granted = telemetry?.hasContactsPermission == true && telemetry.hasCallPermission,
                        actionLabel = if (telemetry?.hasContactsPermission != true) "Grant Contacts" else "Grant Call",
                        icon = Icons.Filled.Contacts,
                        onAction = {
                            if (telemetry?.hasContactsPermission != true) {
                                onRequestPermission(Manifest.permission.READ_CONTACTS)
                            } else {
                                onRequestPermission(Manifest.permission.CALL_PHONE)
                            }
                        }
                    )

                    PermissionRow(
                        title = "System Brightness Control",
                        subtitle = "Modify screen brightness directly via voice",
                        granted = telemetry?.canWriteSettings == true,
                        actionLabel = "Allow",
                        icon = Icons.Filled.BrightnessHigh,
                        onAction = onOpenWriteSettings
                    )
                }
            }
        }

        // Hardware Sliders & System Actions
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Hardware & System Controls",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.BrightnessHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Brightness: ${brightnessSlider.toInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Slider(
                        value = brightnessSlider,
                        onValueChange = { brightnessSlider = it },
                        onValueChangeFinished = {
                            val res = deviceController.setBrightnessPercent(brightnessSlider.toInt())
                            if (res.needsWriteSettings) onOpenWriteSettings()
                            onRefreshTelemetry()
                        },
                        valueRange = 5f..100f,
                        modifier = Modifier.testTag("brightness_slider")
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Media Volume: ${volumeSlider.toInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Slider(
                        value = volumeSlider,
                        onValueChange = { volumeSlider = it },
                        onValueChangeFinished = {
                            deviceController.setMediaVolumePercent(volumeSlider.toInt())
                            onRefreshTelemetry()
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier.testTag("volume_slider")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(onClick = {
                            deviceController.toggleFlashlight()
                            onRefreshTelemetry()
                        }) {
                            Icon(
                                if (telemetry?.torchOn == true) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (telemetry?.torchOn == true) "Torch On" else "Torch Off")
                        }
                        FilledTonalButton(onClick = { onRunCommand("Home screen par jao") }) {
                            Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Home")
                        }
                        FilledTonalButton(onClick = { onRunCommand("Navigate back") }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Back")
                        }
                        FilledTonalButton(onClick = { onRunCommand("Lock the screen") }) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lock")
                        }
                        OutlinedButton(onClick = { deviceController.openSystemSettings("wifi") }) {
                            Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Wi-Fi")
                        }
                        OutlinedButton(onClick = { deviceController.openSystemSettings("bluetooth") }) {
                            Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Bluetooth")
                        }
                        OutlinedButton(onClick = { deviceController.openCallHistory() }) {
                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call Log")
                        }
                    }

                    // Media playback controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { deviceController.controlMediaPlayback("previous") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous track")
                        }
                        Button(
                            onClick = { deviceController.controlMediaPlayback("toggle") },
                            modifier = Modifier.weight(1.4f)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play / Pause")
                        }
                        OutlinedButton(
                            onClick = { deviceController.controlMediaPlayback("next") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Next track")
                        }
                    }
                }
            }
        }

        // Social & Reels Quick Automation
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Instagram & YouTube Quick Actions",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "JARVIS never likes, comments, or follows automatically without your explicit instruction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(onClick = { onRunCommand("Instagram open karo") }, label = { Text("Open Instagram") })
                        AssistChip(onClick = { onRunCommand("Next Instagram Reel") }, label = { Text("Next Reel") })
                        AssistChip(onClick = { onRunCommand("Previous Instagram Reel") }, label = { Text("Prev Reel") })
                        AssistChip(onClick = { onRunCommand("Pause the Reel") }, label = { Text("Pause/Play Reel") })
                        AssistChip(onClick = { onRunCommand("Open comments on Instagram") }, label = { Text("Open Comments") })
                        AssistChip(onClick = { onRunCommand("YouTube open karo") }, label = { Text("Open YouTube") })
                    }
                }
            }
        }

        // Installed App Launcher Matrix
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Application Manager",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    val apps = telemetry?.installedApps.orEmpty()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        apps.forEach { app ->
                            Surface(
                                onClick = { onRunCommand("${app.displayName} open karo") },
                                color = if (app.isInstalled) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (app.isInstalled) extraColors.verified.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.outline
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = app.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (app.isInstalled) "READY" else "N/A",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (app.isInstalled) extraColors.verified else MaterialTheme.colorScheme.onSurfaceVariant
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
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onAction: () -> Unit
) {
    val extraColors = LocalJarvisColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) extraColors.verified else MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.labelLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Active",
                    tint = extraColors.verified,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "ACTIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = extraColors.verified
                )
            }
        } else {
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
