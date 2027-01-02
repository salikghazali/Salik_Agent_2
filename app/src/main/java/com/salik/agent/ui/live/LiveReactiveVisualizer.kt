package com.salik.agent.ui.live

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.service.live.LiveConnectionState
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.theme.AuroraRingCyan
import com.salik.agent.ui.theme.LocalSalikMoodColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class LiveVisualizerPhase {
    IDLE,
    CONNECTING,
    LISTENING,
    SPEAKING,
    MUTED,
    ERROR
}

/**
 * Smooth, audio-reactive visualizer for Gemini Live sessions.
 * Responds fluidly to both user microphone RMS (`micLevel`) and AI voice output RMS
 * (`outputLevel`) with expanding aura rings, a morphing orbital wave ribbon, and a
 * symmetric 21-bar frequency equalizer.
 */
@Composable
fun LiveReactiveVisualizer(
    connectionState: LiveConnectionState,
    muted: Boolean,
    micLevel: Float,
    outputLevel: Float,
    isAiSpeaking: Boolean,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val moodColor = LocalSalikMoodColor.current
    val scheme = MaterialTheme.colorScheme

    val isConnecting = connectionState == LiveConnectionState.CONNECTING ||
        connectionState == LiveConnectionState.SETUP_SENT ||
        connectionState == LiveConnectionState.RECONNECTING
    val isConnected = connectionState == LiveConnectionState.CONNECTED

    val phase = when {
        connectionState == LiveConnectionState.ERROR -> LiveVisualizerPhase.ERROR
        isConnecting -> LiveVisualizerPhase.CONNECTING
        !isConnected -> LiveVisualizerPhase.IDLE
        isAiSpeaking || outputLevel > 0.03f -> LiveVisualizerPhase.SPEAKING
        muted -> LiveVisualizerPhase.MUTED
        else -> LiveVisualizerPhase.LISTENING
    }

    val rawLevel = when (phase) {
        LiveVisualizerPhase.SPEAKING -> outputLevel.coerceIn(0f, 1f).coerceAtLeast(0.18f)
        LiveVisualizerPhase.LISTENING -> micLevel.coerceIn(0f, 1f)
        LiveVisualizerPhase.CONNECTING -> 0.22f
        else -> 0f
    }

    val smoothLevel by animateFloatAsState(
        targetValue = rawLevel,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "live_smooth_level"
    )

    val primaryAccent by animateColorAsState(
        targetValue = when (phase) {
            LiveVisualizerPhase.SPEAKING -> scheme.primary
            LiveVisualizerPhase.LISTENING -> AuroraRingCyan
            LiveVisualizerPhase.CONNECTING -> moodColor.rimStart
            LiveVisualizerPhase.ERROR -> scheme.error
            LiveVisualizerPhase.MUTED -> scheme.outline
            LiveVisualizerPhase.IDLE -> moodColor.accent
        },
        animationSpec = tween(420),
        label = "live_viz_primary"
    )

    val secondaryAccent by animateColorAsState(
        targetValue = when (phase) {
            LiveVisualizerPhase.SPEAKING -> moodColor.rimEnd
            LiveVisualizerPhase.LISTENING -> scheme.primary
            LiveVisualizerPhase.CONNECTING -> AuroraRingCyan
            LiveVisualizerPhase.ERROR -> scheme.error.copy(alpha = 0.65f)
            LiveVisualizerPhase.MUTED -> scheme.outlineVariant
            LiveVisualizerPhase.IDLE -> moodColor.glow
        },
        animationSpec = tween(420),
        label = "live_viz_secondary"
    )

    val infinite = rememberInfiniteTransition(label = "live_viz_motion")
    val waveAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (phase) {
                    LiveVisualizerPhase.SPEAKING -> 1400
                    LiveVisualizerPhase.LISTENING -> 2100
                    LiveVisualizerPhase.CONNECTING -> 1600
                    else -> 4200
                },
                easing = LinearEasing
            )
        ),
        label = "wave_angle"
    )
    val rippleProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple_progress"
    )
    val breathe by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )
    val spinDegrees by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing)
        ),
        label = "spin_degrees"
    )

    val statusText = when (phase) {
        LiveVisualizerPhase.SPEAKING -> when (language) {
            AppLanguage.URDU -> "سالک بول رہا ہے…"
            AppLanguage.HINDI -> "सालिक बोल रहा है…"
            AppLanguage.ENGLISH -> "Salik is speaking…"
        }
        LiveVisualizerPhase.LISTENING -> when (language) {
            AppLanguage.URDU -> "سن رہا ہے…"
            AppLanguage.HINDI -> "सुन रहा है…"
            AppLanguage.ENGLISH -> "Listening…"
        }
        LiveVisualizerPhase.CONNECTING -> when {
            connectionState == LiveConnectionState.RECONNECTING -> when (language) {
                AppLanguage.URDU -> "دوبارہ جڑ رہا ہے…"
                AppLanguage.HINDI -> "फिर से जुड़ रहा है…"
                AppLanguage.ENGLISH -> "Reconnecting…"
            }
            else -> when (language) {
                AppLanguage.URDU -> "کنیکٹ ہو رہا ہے…"
                AppLanguage.HINDI -> "कनेक्ट हो रहा है…"
                AppLanguage.ENGLISH -> "Connecting…"
            }
        }
        LiveVisualizerPhase.MUTED -> when (language) {
            AppLanguage.URDU -> "مائیک بند ہے"
            AppLanguage.HINDI -> "माइक म्यूट है"
            AppLanguage.ENGLISH -> "Microphone muted"
        }
        LiveVisualizerPhase.ERROR -> when (language) {
            AppLanguage.URDU -> "رابطے میں مسئلہ"
            AppLanguage.HINDI -> "कनेक्शन समस्या"
            AppLanguage.ENGLISH -> "Session paused"
        }
        LiveVisualizerPhase.IDLE -> when (language) {
            AppLanguage.URDU -> "لائیو آواز کے لیے تیار"
            AppLanguage.HINDI -> "लाइव वॉइस के लिए तैयार"
            AppLanguage.ENGLISH -> "Ready for Live Voice"
        }
    }

    val orbMood = when (phase) {
        LiveVisualizerPhase.SPEAKING -> RobotMood.SPEAKING
        LiveVisualizerPhase.LISTENING -> RobotMood.LISTENING
        LiveVisualizerPhase.CONNECTING -> RobotMood.THINKING
        LiveVisualizerPhase.ERROR -> RobotMood.ERROR
        LiveVisualizerPhase.MUTED, LiveVisualizerPhase.IDLE -> RobotMood.IDLE
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_reactive_visualizer")
            .semantics { contentDescription = statusText },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Multi-layered reactive aura + morphing orbital ribbon around AuroraRobotOrb
        Box(
            modifier = Modifier.size(196.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = size.minDimension * 0.285f
                val activeEnergy = when (phase) {
                    LiveVisualizerPhase.SPEAKING -> (0.35f + smoothLevel * 0.65f).coerceIn(0f, 1f)
                    LiveVisualizerPhase.LISTENING -> (0.14f + smoothLevel * 0.86f).coerceIn(0f, 1f)
                    LiveVisualizerPhase.CONNECTING -> 0.26f + breathe * 0.14f
                    LiveVisualizerPhase.IDLE -> 0.08f + breathe * 0.06f
                    LiveVisualizerPhase.MUTED, LiveVisualizerPhase.ERROR -> 0.05f
                }

                // 1. Soft breathing radial ambient aura
                val auraRadius = baseRadius * (1.58f + activeEnergy * 0.42f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryAccent.copy(alpha = (0.16f + activeEnergy * 0.22f).coerceIn(0.06f, 0.42f)),
                            secondaryAccent.copy(alpha = (0.09f + activeEnergy * 0.12f).coerceIn(0.02f, 0.22f)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = auraRadius
                    ),
                    radius = auraRadius,
                    center = center
                )

                // 2. Two phase-shifted expanding ripple rings during active voice flow
                if (phase == LiveVisualizerPhase.LISTENING || phase == LiveVisualizerPhase.SPEAKING) {
                    listOf(0f, 0.5f).forEach { offset ->
                        val p = (rippleProgress + offset) % 1f
                        val ringRadius = baseRadius * (1.06f + p * (0.52f + smoothLevel * 0.34f))
                        val alpha = (1f - p) * (0.18f + activeEnergy * 0.34f)
                        drawCircle(
                            color = if (offset == 0f) primaryAccent.copy(alpha = alpha) else secondaryAccent.copy(alpha = alpha * 0.85f),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(width = (1.5.dp.toPx() + (1f - p) * 2.dp.toPx()))
                        )
                    }
                }

                // 3. Rotating shimmer arc during connecting / handshaking
                if (phase == LiveVisualizerPhase.CONNECTING) {
                    val arcRadius = baseRadius * 1.24f
                    val arcRectSize = Size(arcRadius * 2f, arcRadius * 2f)
                    val topLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                primaryAccent.copy(alpha = 0f),
                                primaryAccent,
                                secondaryAccent,
                                secondaryAccent.copy(alpha = 0f)
                            ),
                            center = center
                        ),
                        startAngle = spinDegrees,
                        sweepAngle = 210f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcRectSize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // 4. Morphing organic harmonic wave ring around orb
                val segments = 72
                val ribbonPath = Path()
                val ringBase = baseRadius * (1.13f + activeEnergy * 0.08f)
                val waveAmp = when (phase) {
                    LiveVisualizerPhase.SPEAKING -> 4.dp.toPx() + smoothLevel * 12.dp.toPx()
                    LiveVisualizerPhase.LISTENING -> 2.dp.toPx() + smoothLevel * 11.dp.toPx()
                    LiveVisualizerPhase.CONNECTING -> 2.5.dp.toPx()
                    else -> 1.2.dp.toPx()
                }
                for (i in 0..segments) {
                    val theta = (i.toFloat() / segments) * (2f * PI.toFloat())
                    val harmonic1 = sin(theta * 3f + waveAngle) * 0.55f
                    val harmonic2 = cos(theta * 5f - waveAngle * 1.4f) * 0.30f
                    val harmonic3 = sin(theta * 8f + waveAngle * 2.1f) * 0.15f
                    val radius = ringBase + (harmonic1 + harmonic2 + harmonic3) * waveAmp
                    val x = center.x + cos(theta) * radius
                    val y = center.y + sin(theta) * radius
                    if (i == 0) ribbonPath.moveTo(x, y) else ribbonPath.lineTo(x, y)
                }
                ribbonPath.close()

                drawPath(
                    path = ribbonPath,
                    brush = Brush.linearGradient(
                        colors = listOf(primaryAccent.copy(alpha = 0.72f), secondaryAccent.copy(alpha = 0.72f)),
                        start = Offset(center.x - ringBase, center.y - ringBase),
                        end = Offset(center.x + ringBase, center.y + ringBase)
                    ),
                    style = Stroke(
                        width = (1.6.dp.toPx() + activeEnergy * 1.6.dp.toPx()),
                        cap = StrokeCap.Round
                    )
                )
            }

            AuroraRobotOrb(
                size = 104.dp,
                mood = orbMood,
                audioLevel = smoothLevel
            )
        }

        // Symmetric 21-bar equalizer driven by real audio RMS + harmonic flow
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .height(40.dp)
                .testTag("live_equalizer_bars")
        ) {
            val barCount = 21
            val mid = (barCount - 1) / 2f
            val totalSpacing = size.width * 0.42f
            val gap = totalSpacing / (barCount - 1)
            val barWidth = ((size.width - totalSpacing) / barCount).coerceAtLeast(3.dp.toPx())
            val maxHeight = size.height
            val minHeight = 4.dp.toPx()
            val centerY = size.height / 2f

            val isDriven = phase == LiveVisualizerPhase.LISTENING || phase == LiveVisualizerPhase.SPEAKING
            val levelBoost = when (phase) {
                LiveVisualizerPhase.SPEAKING -> 0.42f + smoothLevel * 0.58f
                LiveVisualizerPhase.LISTENING -> 0.24f + smoothLevel * 0.76f
                LiveVisualizerPhase.CONNECTING -> 0.26f
                else -> 0.10f
            }

            val barBrush = Brush.verticalGradient(
                colors = listOf(primaryAccent, secondaryAccent)
            )

            for (i in 0 until barCount) {
                val distFromCenter = abs(i - mid) / mid
                val envelope = (1f - distFromCenter * 0.68f).coerceIn(0.28f, 1f)
                val wave = sin(waveAngle * 1.8f + i * 0.58f) * 0.5f + 0.5f
                val secondaryWave = cos(waveAngle * 1.1f - i * 0.9f) * 0.5f + 0.5f
                val mod = (wave * 0.65f + secondaryWave * 0.35f)
                val heightFraction = when {
                    isDriven -> (0.18f + envelope * levelBoost * (0.38f + mod * 0.62f)).coerceIn(0.14f, 1f)
                    phase == LiveVisualizerPhase.CONNECTING -> (0.16f + envelope * 0.28f * mod).coerceIn(0.12f, 0.52f)
                    else -> (0.12f + envelope * 0.10f * breathe).coerceIn(0.10f, 0.28f)
                }
                val barHeight = (maxHeight * heightFraction).coerceAtLeast(minHeight)
                val left = i * (barWidth + gap)
                val top = centerY - barHeight / 2f
                drawRoundRect(
                    brush = barBrush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    alpha = when {
                        isDriven -> (0.65f + envelope * 0.35f).coerceIn(0.55f, 1f)
                        phase == LiveVisualizerPhase.MUTED -> 0.38f
                        else -> 0.55f
                    }
                )
            }
        }

        // Compact live state indicator pill
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = primaryAccent.copy(alpha = if (phase == LiveVisualizerPhase.IDLE) 0.12f else 0.18f),
            modifier = Modifier.testTag("live_visualizer_status_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            color = primaryAccent.copy(
                                alpha = if (phase == LiveVisualizerPhase.IDLE || phase == LiveVisualizerPhase.MUTED) {
                                    0.65f
                                } else {
                                    0.55f + breathe * 0.45f
                                }
                            ),
                            shape = CircleShape
                        )
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
