package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.example.R
import com.example.ui.AiProcessingState
import com.example.ui.theme.LocalJarvisColors
import com.example.voice.VoiceStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisOrb(
    assistantName: String,
    voiceStatus: VoiceStatus,
    aiState: AiProcessingState,
    rmsLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extraColors = LocalJarvisColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val lotusColor = extraColors.lotus
    val goldColor = extraColors.gold

    val gifImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }

    val activeColor = when {
        aiState is AiProcessingState.Thinking -> goldColor
        voiceStatus == VoiceStatus.LISTENING -> primaryColor
        voiceStatus == VoiceStatus.SPEAKING -> lotusColor
        voiceStatus == VoiceStatus.WAKE_STANDBY -> goldColor
        else -> primaryColor
    }

    val infiniteTransition = rememberInfiniteTransition(label = "talking_jarvis_aura")
    val outerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (aiState is AiProcessingState.Thinking || voiceStatus == VoiceStatus.SPEAKING || voiceStatus == VoiceStatus.LISTENING) 4200 else 11000,
                easing = LinearEasing
            )
        ),
        label = "outer_rotation"
    )
    val innerAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing)
        ),
        label = "inner_rotation"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val statusText = when {
        aiState is AiProcessingState.Thinking -> "THINKING..."
        voiceStatus == VoiceStatus.LISTENING -> "LISTENING"
        voiceStatus == VoiceStatus.SPEAKING -> "SPEAKING"
        voiceStatus == VoiceStatus.WAKE_STANDBY -> "WAKE: \"HEY ${assistantName.uppercase()}\""
        else -> "TAP PORTRAIT TO TALK"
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
                .size(164.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = activeColor),
                    onClickLabel = stringResource(R.string.mic_listen_cd),
                    onClick = onClick
                )
                .testTag("jarvis_voice_orb")
        ) {
            // Animated Emerald, Lotus Pink & Gold voice-reactive aura
            Canvas(modifier = Modifier.fillMaxSize()) {
                val minDim = size.minDimension
                val center = Offset(size.width / 2f, size.height / 2f)
                val reactiveScale = if (voiceStatus == VoiceStatus.LISTENING || voiceStatus == VoiceStatus.SPEAKING) {
                    1f + (rmsLevel * 0.14f)
                } else {
                    pulse
                }

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.34f),
                            lotusColor.copy(alpha = 0.14f),
                            activeColor.copy(alpha = 0f)
                        ),
                        center = center,
                        radius = (minDim / 2f) * reactiveScale
                    ),
                    radius = (minDim / 2f) * reactiveScale,
                    center = center
                )

                rotate(outerAngle, pivot = center) {
                    val rOuter = minDim * 0.45f
                    val arcSize = Size(rOuter * 2, rOuter * 2)
                    val topLeft = Offset(center.x - rOuter, center.y - rOuter)
                    for (i in 0 until 4) {
                        drawArc(
                            color = if (i % 2 == 0) activeColor.copy(alpha = 0.85f) else goldColor.copy(alpha = 0.78f),
                            startAngle = i * 90f + 12f,
                            sweepAngle = 62f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                rotate(innerAngle, pivot = center) {
                    val rInner = minDim * 0.405f
                    val arcSize = Size(rInner * 2, rInner * 2)
                    val topLeft = Offset(center.x - rInner, center.y - rInner)
                    for (i in 0 until 3) {
                        drawArc(
                            color = lotusColor.copy(alpha = 0.65f),
                            startAngle = i * 120f + 18f,
                            sweepAngle = 72f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Live voice waveform bars around the portrait when speaking or listening
                if (voiceStatus == VoiceStatus.LISTENING || voiceStatus == VoiceStatus.SPEAKING) {
                    val ticks = 28
                    val baseR = minDim * 0.415f
                    for (i in 0 until ticks) {
                        val theta = (i.toFloat() / ticks) * (2f * PI.toFloat())
                        val wave = sin((outerAngle * 0.1f) + i * 0.9f)
                        val amp = (0.3f + rmsLevel * 0.95f) * (wave * 0.5f + 0.5f)
                        val len = 3.dp.toPx() + amp * 9.dp.toPx()
                        val start = Offset(
                            center.x + cos(theta) * baseR,
                            center.y + sin(theta) * baseR
                        )
                        val end = Offset(
                            center.x + cos(theta) * (baseR + len),
                            center.y + sin(theta) * (baseR + len)
                        )
                        drawLine(
                            color = if (i % 2 == 0) activeColor else goldColor,
                            start = start,
                            end = end,
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Reference Indian Girl Animated GIF Portrait
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(2.dp, activeColor.copy(alpha = 0.85f), CircleShape)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data("file:///android_asset/jarvis_character.gif")
                        .build(),
                    imageLoader = gifImageLoader,
                    contentDescription = "$assistantName animated portrait",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = activeColor,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = activeColor
                )
            }
        }
    }
}
