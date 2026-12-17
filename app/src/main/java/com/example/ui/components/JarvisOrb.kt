package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.AiProcessingState
import com.example.ui.theme.LocalJarvisColors
import com.example.voice.VoiceStatus
import kotlin.math.sin

@Composable
fun JarvisOrb(
    assistantName: String,
    voiceStatus: VoiceStatus,
    aiState: AiProcessingState,
    rmsLevel: Float,
    latestReply: String,
    detectedFeeling: String,
    isBackgroundRunning: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalJarvisColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val roseColor = extraColors.lotus
    val verifiedColor = extraColors.verified

    val isSpeaking = voiceStatus == VoiceStatus.SPEAKING
    val isListening = voiceStatus == VoiceStatus.LISTENING
    val isThinking = aiState is AiProcessingState.Thinking

    val activeColor = when {
        isSpeaking -> roseColor
        isListening -> primaryColor
        isThinking -> extraColors.gold
        voiceStatus == VoiceStatus.WAKE_STANDBY -> verifiedColor
        else -> primaryColor
    }

    val infiniteTransition = rememberInfiniteTransition(label = "talking_character_stage")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val talkSway by infiniteTransition.animateFloat(
        initialValue = -1.1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "talk_sway"
    )
    val idleBreath by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.018f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_breath"
    )

    val voiceScale by animateFloatAsState(
        targetValue = when {
            isSpeaking -> 1.015f + (rmsLevel * 0.045f)
            isListening -> 1.012f + (rmsLevel * 0.03f)
            else -> idleBreath
        },
        animationSpec = tween(durationMillis = 95),
        label = "voice_scale"
    )
    val voiceBounceY by animateFloatAsState(
        targetValue = if (isSpeaking) -(rmsLevel * 8f) else 0f,
        animationSpec = tween(durationMillis = 95),
        label = "voice_bounce_y"
    )

    val statusText = when {
        isThinking -> "${assistantName.uppercase()} IS THINKING..."
        isListening -> "LISTENING TO YOU..."
        isSpeaking -> "${assistantName.uppercase()} IS TALKING TO YOU"
        voiceStatus == VoiceStatus.WAKE_STANDBY -> "READY • SAY \"HEY ${assistantName.uppercase()}\""
        else -> "TAP TO TALK WITH ${assistantName.uppercase()}"
    }

    val statusIcon = when {
        isThinking -> Icons.Filled.Psychology
        isSpeaking -> Icons.Filled.VolumeUp
        isListening -> Icons.Filled.GraphicEq
        else -> Icons.Filled.Mic
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Large unobstructed character portrait card
        Surface(
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(
                width = if (isSpeaking || isListening) 2.5.dp else 1.2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        activeColor.copy(alpha = if (isSpeaking || isListening) 0.98f else 0.55f),
                        roseColor.copy(alpha = 0.72f),
                        primaryColor.copy(alpha = 0.55f)
                    )
                )
            ),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = if (isSpeaking || isListening) 12.dp else 5.dp,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isExpanded) Modifier.weight(1f) else Modifier.height(290.dp))
                .clip(RoundedCornerShape(26.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = activeColor),
                    onClickLabel = stringResource(R.string.mic_listen_cd),
                    onClick = onClick
                )
                .testTag("jarvis_voice_orb")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = R.drawable.jarvis_character_main),
                    contentDescription = "$assistantName character portrait",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = voiceScale
                            scaleY = voiceScale
                            translationY = voiceBounceY
                            rotationZ = if (isSpeaking) talkSway * (0.4f + rmsLevel * 0.6f) else 0f
                        }
                )

                // Warm luminous glow along the bottom edge only so her face & outfit remain crystal clear
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(86.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                )
                            )
                        )
                )

                // Top-left live talking/listening + feeling & background pills
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, activeColor.copy(alpha = 0.65f)),
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = activeColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = activeColor
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val feelingLabel = when (detectedFeeling.lowercase()) {
                            "sad", "lonely" -> "CARING • HERE FOR YOU"
                            "stressed", "tired", "frustrated" -> "SUPPORTIVE • TAKE IT EASY"
                            "happy", "excited", "grateful" -> "CHEERING WITH YOU"
                            else -> ""
                        }
                        if (feelingLabel.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, roseColor.copy(alpha = 0.6f)),
                                shape = CircleShape
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Favorite,
                                        contentDescription = null,
                                        tint = roseColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = feelingLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = roseColor
                                    )
                                }
                            }
                        }

                        if (isBackgroundRunning) {
                            Surface(
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, verifiedColor.copy(alpha = 0.6f)),
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "BG ACTIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = verifiedColor,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Top-right full-portrait focus mode toggle
                Surface(
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.testTag("toggle_portrait_expand_button")
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = if (isExpanded) "Show chat history" else "Focus full portrait",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Bottom live talking waveform equalizer
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AnimatedVisibility(visible = isSpeaking || isListening || isThinking) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                        ) {
                            val barCount = 30
                            val spacing = size.width / barCount
                            val barWidth = (spacing * 0.48f).coerceAtLeast(3.dp.toPx())
                            for (i in 0 until barCount) {
                                val centerWeight = 1f - kotlin.math.abs((i - barCount / 2f) / (barCount / 2f)) * 0.6f
                                val wave = (sin(wavePhase + i * 0.55f) * 0.5f + 0.5f)
                                val energy = if (isThinking) 0.4f else (0.28f + rmsLevel * 0.95f)
                                val h = (4.dp.toPx() + wave * energy * size.height * centerWeight)
                                    .coerceAtMost(size.height)
                                val x = i * spacing + (spacing - barWidth) / 2f
                                val y = (size.height - h) / 2f
                                drawRoundRect(
                                    color = if (i % 2 == 0) activeColor else roseColor,
                                    topLeft = Offset(x, y),
                                    size = Size(barWidth, h),
                                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Character's Live Spoken Dialogue Bubble right beneath her portrait
        if (latestReply.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.94f),
                border = BorderStroke(
                    1.dp,
                    if (isSpeaking) roseColor.copy(alpha = 0.8f) else MaterialTheme.colorScheme.outline
                ),
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.VolumeUp,
                        contentDescription = null,
                        tint = if (isSpeaking) roseColor else primaryColor,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = latestReply,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (isExpanded) 5 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
