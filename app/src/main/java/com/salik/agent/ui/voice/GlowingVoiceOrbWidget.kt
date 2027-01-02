package com.salik.agent.ui.voice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive Compose glowing voice orb + dynamic reactive waveform visualizer.
 * Responds in real time to microphone amplitude (`0f..1f`) during speech recognition,
 * using Material 3 theme colors and accessible `>= 48.dp` tap targets.
 */
@Composable
fun GlowingVoiceOrbWidget(
    audioLevel: Float,
    isListening: Boolean,
    onToggleMic: () -> Unit,
    modifier: Modifier = Modifier,
    isProcessing: Boolean = false,
    statusLabel: String? = null,
    orbSize: Dp = 152.dp,
    waveformHeight: Dp = 44.dp,
    showWaveformBars: Boolean = true,
    contentDescriptionText: String = "Toggle microphone listening",
    testTagPrefix: String = "glowing_voice_orb"
) {
    val clampedTarget = if (isListening) audioLevel.coerceIn(0f, 1f) else 0f
    val smoothedLevel by animateFloatAsState(
        targetValue = clampedTarget,
        animationSpec = if (clampedTarget > 0.25f) {
            spring(dampingRatio = 0.62f, stiffness = 420f)
        } else {
            tween(durationMillis = 260, easing = FastOutSlowInEasing)
        },
        label = "orb_audio_level"
    )

    val transition = rememberInfiniteTransition(label = "glowing_voice_orb_loop")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_wave_phase"
    )
    val rippleProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_ripple"
    )
    val breath by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breath"
    )

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    val coreColor by animateColorAsState(
        targetValue = when {
            isListening -> primary
            isProcessing -> tertiary
            else -> surfaceVariant
        },
        animationSpec = tween(240),
        label = "orb_core_color"
    )
    val accentColor by animateColorAsState(
        targetValue = when {
            isListening -> secondary
            isProcessing -> primary
            else -> onSurfaceVariant.copy(alpha = 0.35f)
        },
        animationSpec = tween(240),
        label = "orb_accent_color"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTagPrefix),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(orbSize)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = false, radius = orbSize / 2f),
                    role = Role.Button,
                    onClick = onToggleMic
                )
                .semantics { contentDescription = contentDescriptionText }
                .testTag("${testTagPrefix}_toggle"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = (minOf(size.width, size.height) * 0.25f) *
                    (if (isListening) breath + smoothedLevel * 0.22f else 1f)
                val maxRadius = minOf(size.width, size.height) * 0.48f

                // 1. Multi-stop radial ambient glow reacting to microphone energy
                val auraAlpha = if (isListening) {
                    (0.24f + smoothedLevel * 0.42f).coerceIn(0.2f, 0.68f)
                } else if (isProcessing) {
                    0.26f
                } else {
                    0.12f
                }
                val auraRadius = (baseRadius * (1.85f + smoothedLevel * 0.65f)).coerceAtMost(maxRadius)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreColor.copy(alpha = auraAlpha),
                            accentColor.copy(alpha = auraAlpha * 0.55f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = auraRadius
                    ),
                    radius = auraRadius,
                    center = center
                )

                // 2. Dual concentric expanding pulse ripples during listening
                if (isListening || isProcessing) {
                    for (ringIndex in 0..1) {
                        val p = (rippleProgress + ringIndex * 0.5f) % 1f
                        val r = baseRadius + (maxRadius - baseRadius) * p * (0.72f + smoothedLevel * 0.28f)
                        val alpha = (1f - p) * (0.28f + smoothedLevel * 0.32f)
                        drawCircle(
                            color = (if (ringIndex == 0) coreColor else accentColor).copy(alpha = alpha),
                            radius = r,
                            center = center,
                            style = Stroke(width = (2.2f + smoothedLevel * 2f).dp.toPx())
                        )
                    }
                }

                // 3. Morphing harmonic ribbon ring reacting to live voice input
                val ribbonPath = Path()
                val segments = 64
                val ribbonBase = baseRadius * (1.16f + smoothedLevel * 0.14f)
                val wobbleAmp = if (isListening) {
                    baseRadius * (0.045f + smoothedLevel * 0.24f)
                } else if (isProcessing) {
                    baseRadius * 0.06f
                } else {
                    baseRadius * 0.015f
                }
                for (i in 0..segments) {
                    val theta = (i.toFloat() / segments) * (2.0 * PI).toFloat()
                    val h1 = sin(theta * 3f + phase)
                    val h2 = cos(theta * 5f - phase * 1.6f) * 0.55f
                    val r = ribbonBase + wobbleAmp * (h1 + h2) * 0.65f
                    val x = center.x + cos(theta) * r
                    val y = center.y + sin(theta) * r
                    if (i == 0) ribbonPath.moveTo(x, y) else ribbonPath.lineTo(x, y)
                }
                ribbonPath.close()
                drawPath(
                    path = ribbonPath,
                    brush = Brush.sweepGradient(
                        colors = listOf(coreColor, accentColor, tertiary, coreColor),
                        center = center
                    ),
                    alpha = if (isListening) 0.9f else if (isProcessing) 0.72f else 0.36f,
                    style = Stroke(
                        width = (if (isListening) 3.dp else 1.8.dp).toPx(),
                        cap = StrokeCap.Round
                    )
                )

                // 4. Glowing central orb sphere with specular highlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            if (isListening) accentColor.copy(alpha = 0.95f) else coreColor.copy(alpha = 0.85f),
                            coreColor,
                            if (isListening) errorColor.copy(alpha = 0.28f * smoothedLevel) else coreColor.copy(alpha = 0.9f)
                        ),
                        center = Offset(center.x - baseRadius * 0.28f, center.y - baseRadius * 0.28f),
                        radius = baseRadius * 1.35f
                    ),
                    radius = baseRadius,
                    center = center
                )

                // Specular highlight dot
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isListening) 0.52f else 0.25f),
                            Color.Transparent
                        ),
                        center = Offset(center.x - baseRadius * 0.32f, center.y - baseRadius * 0.32f),
                        radius = baseRadius * 0.45f
                    ),
                    radius = baseRadius * 0.45f,
                    center = Offset(center.x - baseRadius * 0.32f, center.y - baseRadius * 0.32f)
                )
            }

            Icon(
                imageVector = when {
                    isListening -> Icons.Outlined.GraphicEq
                    isProcessing -> Icons.Outlined.Mic
                    else -> Icons.Outlined.MicOff
                },
                contentDescription = null,
                tint = if (isListening || isProcessing) onPrimary else onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
        }

        if (showWaveformBars) {
            ReactiveWaveformBarStrip(
                audioLevel = smoothedLevel,
                phase = phase,
                isActive = isListening || isProcessing,
                primaryColor = coreColor,
                secondaryColor = accentColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(waveformHeight)
                    .padding(horizontal = 8.dp)
                    .testTag("${testTagPrefix}_waveform")
            )
        }

        if (!statusLabel.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = if (isListening) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                }
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isListening) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ReactiveWaveformBarStrip(
    audioLevel: Float,
    phase: Float,
    isActive: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 19
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val slot = w / barCount.toFloat()
        val barWidth = (slot * 0.5f).coerceIn(3f, 10f)
        val centerIdx = (barCount - 1) / 2f

        for (i in 0 until barCount) {
            val distFromCenter = abs(i - centerIdx) / centerIdx.coerceAtLeast(1f)
            val envelope = (1f - distFromCenter * 0.72f).coerceIn(0.2f, 1f)
            val wave = (sin(phase * 1.8f + i * 0.62f) * 0.5f + 0.5f)
            val heightFraction = if (isActive) {
                val live = (0.18f + audioLevel * 0.78f * (0.45f + wave * 0.55f)) * envelope
                live.coerceIn(0.14f, 0.96f)
            } else {
                (0.12f + wave * 0.08f) * envelope
            }
            val barHeight = (h * heightFraction).coerceAtLeast(4f)
            val x = i * slot + (slot - barWidth) / 2f
            val y = (h - barHeight) / 2f
            val t = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val color = lerpColor(primaryColor, secondaryColor, t)
                .copy(alpha = if (isActive) (0.55f + heightFraction * 0.45f) else 0.35f)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

private fun lerpColor(start: Color, stop: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (stop.red - start.red) * f,
        green = start.green + (stop.green - start.green) * f,
        blue = start.blue + (stop.blue - start.blue) * f,
        alpha = start.alpha + (stop.alpha - start.alpha) * f
    )
}
