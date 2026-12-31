package com.salik.agent.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.salik.agent.ui.theme.AuroraRingCyan
import com.salik.agent.ui.theme.LocalSalikMoodColor
import com.salik.agent.ui.theme.LocalSalikMoodState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Backward-compatible mood enum mirroring all 11 [RobotState] entries.
 */
enum class RobotMood(val label: String) {
    IDLE("Idle"),
    THINKING("Thinking"),
    WRITING("Writing"),
    LISTENING("Listening"),
    SPEAKING("Speaking"),
    WAITING_APPROVAL("Approval"),
    EXECUTING("Executing"),
    SUCCESS("Success"),
    ERROR("Error"),
    ANGRY_POKE("Angry"),
    PETTED_HAPPY("Petted");

    fun toRobotState(): RobotState = when (this) {
        IDLE -> RobotState.IDLE
        THINKING -> RobotState.THINKING
        WRITING -> RobotState.WRITING
        LISTENING -> RobotState.LISTENING
        SPEAKING -> RobotState.SPEAKING
        WAITING_APPROVAL -> RobotState.WAITING_APPROVAL
        EXECUTING -> RobotState.EXECUTING
        SUCCESS -> RobotState.SUCCESS
        ERROR -> RobotState.ERROR
        ANGRY_POKE -> RobotState.ANGRY_POKE
        PETTED_HAPPY -> RobotState.PETTED_HAPPY
    }
}

/**
 * Backward-compatible wrapper delegating to the interactive 60fps 3D [SalikRobot] ("Salik Pod").
 */
@Composable
fun AnimatedSalikBotIcon(
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    mood: RobotMood = RobotMood.IDLE,
    audioLevel: Float = 0f,
    showHalo: Boolean = true,
    interactive: Boolean = size > 44.dp
) {
    val lookTarget by SalikMoodController.lookTarget.collectAsState()
    val scheme = MaterialTheme.colorScheme
    SalikRobot(
        modifier = modifier,
        size = size,
        state = mood.toRobotState(),
        audioLevel = audioLevel,
        targetX = lookTarget.x,
        targetY = lookTarget.y,
        interactive = interactive,
        showShadow = showHalo && size > 44.dp,
        themePrimary = scheme.primary,
        themeSecondary = AuroraRingCyan,
        syncGlobalMood = interactive
    )
}

/**
 * Aurora Hero Orb powered by the interactive 3D [SalikRobot] with an optional floating
 * corner status/action badge synced to [LocalSalikMoodColor].
 */
@Composable
fun AuroraRobotOrb(
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    mood: RobotMood = RobotMood.IDLE,
    audioLevel: Float = 0f,
    badgeIcon: ImageVector? = null,
    badgeTint: Color? = null,
    onBadgeClick: (() -> Unit)? = null,
    onOrbClick: (() -> Unit)? = null,
    onMoodChanged: ((RobotState) -> Unit)? = null
) {
    val syncedState = LocalSalikMoodState.current
    val syncedColors = LocalSalikMoodColor.current
    val lookTarget by SalikMoodController.lookTarget.collectAsState()
    val scheme = MaterialTheme.colorScheme

    val displayState = if (syncedState == RobotState.ANGRY_POKE || syncedState == RobotState.PETTED_HAPPY) {
        syncedState
    } else {
        mood.toRobotState()
    }

    val effectiveBadgeIcon = badgeIcon ?: when (displayState) {
        RobotState.LISTENING, RobotState.SPEAKING -> Icons.Outlined.GraphicEq
        RobotState.WAITING_APPROVAL -> Icons.Outlined.Shield
        RobotState.SUCCESS -> Icons.Outlined.CheckCircle
        RobotState.ERROR -> Icons.Outlined.ErrorOutline
        RobotState.THINKING, RobotState.EXECUTING -> Icons.Outlined.HourglassTop
        RobotState.WRITING -> Icons.Outlined.AutoAwesome
        RobotState.ANGRY_POKE -> Icons.Outlined.Whatshot
        RobotState.PETTED_HAPPY -> Icons.Outlined.Favorite
        else -> Icons.Outlined.Mic
    }
    val effectiveBadgeTint = badgeTint ?: syncedColors.accent

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        SalikRobot(
            size = size,
            state = mood.toRobotState(),
            audioLevel = audioLevel,
            targetX = lookTarget.x,
            targetY = lookTarget.y,
            interactive = true,
            showShadow = true,
            themePrimary = scheme.primary,
            themeSecondary = AuroraRingCyan,
            syncGlobalMood = true,
            onSingleTap = onOrbClick,
            onMoodChanged = onMoodChanged
        )

        if (onBadgeClick != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = 0.dp)
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBadgeClick)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = effectiveBadgeIcon,
                            contentDescription = displayState.label,
                            tint = effectiveBadgeTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        } else {
            Surface(
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 5.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-6).dp, y = 6.dp)
                    .size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = effectiveBadgeIcon,
                        contentDescription = displayState.label,
                        tint = effectiveBadgeTint,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

/**
 * Animated multi-bar Aurora voice/status waveform equalizer synced live to [LocalSalikMoodColor].
 */
@Composable
fun AuroraVoiceWaveform(
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    audioLevel: Float = 0.2f,
    barCount: Int = 11,
    maxBarHeight: Dp = 38.dp,
    barWidth: Dp = 4.dp
) {
    val moodColor = LocalSalikMoodColor.current
    val transition = rememberInfiniteTransition(label = "voice_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 950 else 2400, easing = LinearEasing)
        ),
        label = "wave_phase"
    )
    val palette = listOf(moodColor.rimStart, moodColor.accent, moodColor.rimEnd, moodColor.glow)

    Row(
        modifier = modifier.height(maxBarHeight),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val mid = (barCount - 1) / 2f
        for (i in 0 until barCount) {
            val centerBias = 1f - (abs(i - mid) / (mid + 0.5f))
            val wave = (sin(phase + i * 0.72f) * 0.5f + 0.5f)
            val amp = if (isActive) {
                (0.22f + centerBias * (0.35f + audioLevel.coerceIn(0f, 1f) * 0.45f) * wave).coerceIn(0.18f, 1f)
            } else {
                (0.16f + centerBias * 0.14f * wave).coerceIn(0.14f, 0.36f)
            }
            val color = palette[i % palette.size]
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxBarHeight * amp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(color, color.copy(alpha = 0.65f))
                        )
                    )
            )
        }
    }
}

/**
 * Compact lightweight Salik Pod avatar (`<= 44.dp`) that automatically syncs its
 * rim color and eye expression with the global [SalikMoodController] state — exact
 * top-bar/chat mirror behavior from the reference video.
 */
@Composable
fun SalikMiniAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    stateOverride: RobotState? = null
) {
    val syncedState = stateOverride ?: LocalSalikMoodState.current
    val lookTarget by SalikMoodController.lookTarget.collectAsState()
    val scheme = MaterialTheme.colorScheme
    SalikRobot(
        modifier = modifier,
        size = size,
        state = syncedState,
        targetX = lookTarget.x * 0.65f,
        targetY = lookTarget.y * 0.65f,
        interactive = false,
        showShadow = false,
        themePrimary = scheme.primary,
        themeSecondary = AuroraRingCyan,
        syncGlobalMood = false
    )
}
