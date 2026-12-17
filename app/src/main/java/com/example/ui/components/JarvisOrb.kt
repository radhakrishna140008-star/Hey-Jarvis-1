package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.AiProcessingState
import com.example.ui.theme.LocalJarvisColors
import com.example.voice.VoiceStatus
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun JarvisOrb(
    voiceStatus: VoiceStatus,
    aiState: AiProcessingState,
    rmsLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalJarvisColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = extraColors.verified
    val warningColor = extraColors.warning

    val activeColor = when {
        aiState is AiProcessingState.Thinking -> secondaryColor
        voiceStatus == VoiceStatus.LISTENING -> primaryColor
        voiceStatus == VoiceStatus.SPEAKING -> tertiaryColor
        voiceStatus == VoiceStatus.WAKE_STANDBY -> warningColor
        else -> primaryColor
    }

    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_orb")
    val outerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (aiState is AiProcessingState.Thinking || voiceStatus == VoiceStatus.LISTENING) 3400 else 9000,
                easing = LinearEasing
            )
        ),
        label = "outer_rotation"
    )
    val innerAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing)
        ),
        label = "inner_rotation"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val statusText = when {
        aiState is AiProcessingState.Thinking -> "THINKING"
        voiceStatus == VoiceStatus.LISTENING -> "LISTENING"
        voiceStatus == VoiceStatus.SPEAKING -> "SPEAKING"
        voiceStatus == VoiceStatus.WAKE_STANDBY -> "WAKE: JARVIS"
        else -> "TAP TO SPEAK"
    }

    val icon = when {
        aiState is AiProcessingState.Thinking -> Icons.Filled.Psychology
        voiceStatus == VoiceStatus.SPEAKING -> Icons.Filled.VolumeUp
        voiceStatus == VoiceStatus.LISTENING -> Icons.Filled.GraphicEq
        else -> Icons.Filled.Mic
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(128.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = activeColor),
                    onClickLabel = stringResource(R.string.mic_listen_cd),
                    onClick = onClick
                )
                .testTag("jarvis_voice_orb")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val minDim = size.minDimension
                val center = Offset(size.width / 2f, size.height / 2f)
                val reactiveScale = if (voiceStatus == VoiceStatus.LISTENING) {
                    1f + (rmsLevel * 0.14f)
                } else {
                    pulse
                }

                // Ambient glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.30f),
                            activeColor.copy(alpha = 0.08f),
                            activeColor.copy(alpha = 0f)
                        ),
                        center = center,
                        radius = (minDim / 2f) * reactiveScale
                    ),
                    radius = (minDim / 2f) * reactiveScale,
                    center = center
                )

                // Outer segmented HUD ring
                rotate(outerAngle, pivot = center) {
                    val rOuter = minDim * 0.43f
                    val arcSize = Size(rOuter * 2, rOuter * 2)
                    val topLeft = Offset(center.x - rOuter, center.y - rOuter)
                    for (i in 0 until 4) {
                        drawArc(
                            color = activeColor.copy(alpha = 0.72f),
                            startAngle = i * 90f + 12f,
                            sweepAngle = 62f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Counter-rotating inner ring
                rotate(innerAngle, pivot = center) {
                    val rInner = minDim * 0.34f
                    val arcSize = Size(rInner * 2, rInner * 2)
                    val topLeft = Offset(center.x - rInner, center.y - rInner)
                    for (i in 0 until 3) {
                        drawArc(
                            color = secondaryColor.copy(alpha = 0.65f),
                            startAngle = i * 120f + 18f,
                            sweepAngle = 78f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Audio-reactive perimeter ticks when listening or speaking
                if (voiceStatus == VoiceStatus.LISTENING || voiceStatus == VoiceStatus.SPEAKING) {
                    val ticks = 24
                    val baseR = minDim * 0.38f
                    for (i in 0 until ticks) {
                        val theta = (i.toFloat() / ticks) * (2f * PI.toFloat())
                        val wave = sin((outerAngle * 0.08f) + i * 0.8f)
                        val amp = (0.35f + rmsLevel * 0.9f) * (wave * 0.5f + 0.5f)
                        val len = 4.dp.toPx() + amp * 8.dp.toPx()
                        val start = Offset(
                            center.x + kotlin.math.cos(theta) * baseR,
                            center.y + kotlin.math.sin(theta) * baseR
                        )
                        val end = Offset(
                            center.x + kotlin.math.cos(theta) * (baseR + len),
                            center.y + kotlin.math.sin(theta) * (baseR + len)
                        )
                        drawLine(
                            color = activeColor.copy(alpha = 0.85f),
                            start = start,
                            end = end,
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Inner glowing core pill
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                activeColor.copy(alpha = 0.34f),
                                MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
                    )
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(R.string.mic_listen_cd),
                    tint = activeColor,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            color = activeColor
        )
    }
}
