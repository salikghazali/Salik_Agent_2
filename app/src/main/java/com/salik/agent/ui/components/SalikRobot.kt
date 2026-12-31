package com.salik.agent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * All 11 live operational & interactive states for the original Salik Pod mascot.
 */
enum class RobotState(val label: String) {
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
    PETTED_HAPPY("Petted")
}

/**
 * Reactive global mood color palette synced across the hero Salik Pod visor rim,
 * top-bar/chat mini avatars, highlighted hero accent text, and live equalizer bars.
 */
data class SalikMoodColor(
    val rimStart: Color,
    val rimEnd: Color,
    val accent: Color,
    val glow: Color,
    val eyeTint: Color = Color.White,
    val visorHalo: Color = rimStart
)

/**
 * App-wide reactive mood state holder so poking/petting/triggering the hero robot
 * instantly synchronizes the mini top-bar avatar, chat avatars, accent text, and waveform bars.
 */
object SalikMoodController {
    private val cooldownScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default
    )
    private var cooldownJob: kotlinx.coroutines.Job? = null

    private val _state = MutableStateFlow(RobotState.IDLE)
    val state: StateFlow<RobotState> = _state.asStateFlow()

    private val _lookTarget = MutableStateFlow(Offset.Zero)
    val lookTarget: StateFlow<Offset> = _lookTarget.asStateFlow()

    private val _hasExternalLook = MutableStateFlow(false)
    val hasExternalLook: StateFlow<Boolean> = _hasExternalLook.asStateFlow()

    fun setState(newState: RobotState) {
        cooldownJob?.cancel()
        cooldownJob = null
        _state.value = newState
    }

    /**
     * Shows a temporary mood state (e.g. ANGRY_POKE, PETTED_HAPPY, SUCCESS, ERROR)
     * and reliably reverts to [fallback] even if the user navigates to another screen!
     */
    fun setTemporaryState(
        tempState: RobotState,
        fallback: RobotState = RobotState.IDLE,
        durationMs: Long = 3_000L
    ) {
        cooldownJob?.cancel()
        _state.value = tempState
        cooldownJob = cooldownScope.launch {
            delay(durationMs)
            if (_state.value == tempState) {
                _state.value = fallback
            }
        }
    }

    fun updateLookTarget(normalizedX: Float, normalizedY: Float) {
        _lookTarget.value = Offset(normalizedX.coerceIn(-1f, 1f), normalizedY.coerceIn(-1f, 1f))
        _hasExternalLook.value = true
    }

    fun clearLookTarget() {
        _lookTarget.value = Offset.Zero
        _hasExternalLook.value = false
    }
}

/**
 * Resolves the target [SalikMoodColor] palette for any [RobotState] and theme primary accent.
 */
fun resolveMoodPalette(
    state: RobotState,
    defaultPrimary: Color,
    defaultSecondary: Color
): SalikMoodColor = when (state) {
    RobotState.ANGRY_POKE -> SalikMoodColor(
        rimStart = Color(0xFFF97316),
        rimEnd = Color(0xFFEF4444),
        accent = Color(0xFFEA580C),
        glow = Color(0xFFF97316),
        eyeTint = Color.White
    )
    RobotState.SUCCESS -> SalikMoodColor(
        rimStart = Color(0xFF22C55E),
        rimEnd = Color(0xFF15803D),
        accent = Color(0xFF16A34A),
        glow = Color(0xFF22C55E),
        eyeTint = Color.White
    )
    RobotState.PETTED_HAPPY -> SalikMoodColor(
        rimStart = Color(0xFFF472B6),
        rimEnd = Color(0xFF34D399),
        accent = Color(0xFFEC4899),
        glow = Color(0xFFF472B6),
        eyeTint = Color.White
    )
    RobotState.WAITING_APPROVAL -> SalikMoodColor(
        rimStart = Color(0xFFF59E0B),
        rimEnd = Color(0xFFFBBF24),
        accent = Color(0xFFD97706),
        glow = Color(0xFFF59E0B),
        eyeTint = Color(0xFFFFFBEB)
    )
    RobotState.ERROR -> SalikMoodColor(
        rimStart = Color(0xFFEF4444),
        rimEnd = Color(0xFFB91C1C),
        accent = Color(0xFFDC2626),
        glow = Color(0xFFEF4444),
        eyeTint = Color(0xFFFEE2E2)
    )
    RobotState.EXECUTING -> SalikMoodColor(
        rimStart = Color(0xFF06B6D4),
        rimEnd = Color(0xFF3B82F6),
        accent = Color(0xFF0284C7),
        glow = Color(0xFF38BDF8),
        eyeTint = Color(0xFFE0F2FE)
    )
    RobotState.LISTENING, RobotState.SPEAKING -> SalikMoodColor(
        rimStart = Color(0xFF38BDF8),
        rimEnd = defaultPrimary,
        accent = defaultPrimary,
        glow = Color(0xFF38BDF8),
        eyeTint = Color.White
    )
    else -> SalikMoodColor(
        rimStart = defaultPrimary,
        rimEnd = defaultSecondary,
        accent = defaultPrimary,
        glow = defaultSecondary,
        eyeTint = Color.White
    )
}

/**
 * Lightweight screen-level touch tracker that makes the Salik Pod turn its 3D head
 * and eyes smoothly toward the user's finger anywhere across the screen.
 */
@Stable
class SalikPointerTracker {
    var targetX by mutableFloatStateOf(0f)
        private set
    var targetY by mutableFloatStateOf(0f)
        private set
    var isTracking by mutableStateOf(false)
        private set

    fun update(normX: Float, normY: Float) {
        targetX = normX.coerceIn(-1f, 1f)
        targetY = normY.coerceIn(-1f, 1f)
        isTracking = true
        SalikMoodController.updateLookTarget(targetX, targetY)
    }

    fun release() {
        targetX = 0f
        targetY = 0f
        isTracking = false
        SalikMoodController.clearLookTarget()
    }
}

fun Modifier.salikLookAtSurface(tracker: SalikPointerTracker): Modifier = this.pointerInput(tracker) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val pointer = event.changes.firstOrNull()
            if (pointer != null && pointer.pressed && size.width > 0 && size.height > 0) {
                val nx = ((pointer.position.x / size.width.toFloat()) - 0.5f) * 2f
                val ny = ((pointer.position.y / size.height.toFloat()) - 0.5f) * 2f
                tracker.update(nx, ny)
            } else if (tracker.isTracking) {
                tracker.release()
            }
        }
    }
}

/**
 * Original copyright-safe 3D Interactive "Salik Pod" mascot in pure 60fps Jetpack Compose.
 * Features:
 * - Rounded pearl-white squircle-pod silhouette with realistic 3D radial shading
 * - Floating pill side ear-nubs with subtle spring lag
 * - Glowing top halo-crest bar synced to the active visor rim color
 * - Thick luminous gradient visor rim (`5.dp–7.dp` at hero sizes)
 * - Soft blurred ground shadow shrinking on levitation and widening on drop
 * - 3D head-turn look-at tracking, parallax visor & eyes, random natural blinking
 * - Double/triple poke -> fiery orange-red angry `\ /` glare + shake + haptic + 3s cooldown
 * - Gentle rub/stroke -> blush pink-mint smiling `^ ^` + blush dots + sparkles + giggle
 * - CTA / SUCCESS -> emerald green eager lean-forward (`scale = 1.07f`) + `+18%` tall eyes
 * - Playful drop-down & bouncy spring pop-up entrance
 * - Auto-simplified lightweight mode for `<= 44.dp` avatars (smooth 60fps list scrolling)
 */
@Composable
fun SalikRobot(
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    state: RobotState = RobotState.IDLE,
    audioLevel: Float = 0f,
    targetX: Float = 0f,
    targetY: Float = 0f,
    interactive: Boolean = size > 44.dp,
    showShadow: Boolean = size > 44.dp,
    entranceKey: Any? = null,
    themePrimary: Color = Color(0xFF8474F6),
    themeSecondary: Color = Color(0xFF38BDF8),
    syncGlobalMood: Boolean = interactive,
    onSingleTap: (() -> Unit)? = null,
    onMoodChanged: ((RobotState) -> Unit)? = null
) {
    val isMini = size <= 44.dp
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // Local temporary override states for poke (ANGRY_POKE) and gentle rub (PETTED_HAPPY)
    var tempOverride by remember { mutableStateOf<RobotState?>(null) }
    var overrideToken by remember { mutableIntStateOf(0) }
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    var localLookX by remember { mutableFloatStateOf(0f) }
    var localLookY by remember { mutableFloatStateOf(0f) }
    var isDraggingLocal by remember { mutableStateOf(false) }
    var strokeAccum by remember { mutableFloatStateOf(0f) }
    var strokeSign by remember { mutableIntStateOf(0) }
    var strokeReversals by remember { mutableIntStateOf(0) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var containerOrigin by remember { mutableStateOf(Offset.Zero) }

    val effectiveState = tempOverride ?: state

    LaunchedEffect(overrideToken) {
        if (tempOverride != null) {
            delay(3_000L)
            tempOverride = null
            if (syncGlobalMood) SalikMoodController.setState(state)
            onMoodChanged?.invoke(state)
        }
    }

    LaunchedEffect(state) {
        if (syncGlobalMood && tempOverride == null) {
            SalikMoodController.setState(state)
        }
    }

    var previousFeedbackState by remember { mutableStateOf(effectiveState) }
    LaunchedEffect(effectiveState) {
        if (!isMini && interactive && effectiveState != previousFeedbackState) {
            previousFeedbackState = effectiveState
            SalikFeedback.triggerForState(context, effectiveState)
        } else {
            previousFeedbackState = effectiveState
        }
    }

    // Playful drop-down & bouncy pop-up entrance animation (00:27–00:28)
    val entranceOffsetY = remember { Animatable(if (isMini) 0f else 88f) }
    val entranceScale = remember { Animatable(if (isMini) 1f else 0.72f) }
    LaunchedEffect(entranceKey, isMini) {
        if (!isMini) {
            entranceOffsetY.snapTo(88f)
            entranceScale.snapTo(0.72f)
            launch {
                entranceOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
            launch {
                entranceScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }
    }

    // Damped horizontal shake for ANGRY_POKE
    val shakeX = remember { Animatable(0f) }
    LaunchedEffect(effectiveState, overrideToken) {
        if (effectiveState == RobotState.ANGRY_POKE && !isMini) {
            val swing = with(density) { 9.dp.toPx() }
            listOf(swing, -swing, swing * 0.7f, -swing * 0.65f, swing * 0.3f, -swing * 0.2f, 0f).forEach { target ->
                shakeX.animateTo(target, tween(durationMillis = 52, easing = FastOutSlowInEasing))
            }
        } else if (shakeX.value != 0f) {
            shakeX.snapTo(0f)
        }
    }

    // Global mood color transition (smooth 450ms)
    val targetPalette = resolveMoodPalette(effectiveState, themePrimary, themeSecondary)
    val rimStart by animateColorAsState(targetPalette.rimStart, tween(450), label = "rim_start")
    val rimEnd by animateColorAsState(targetPalette.rimEnd, tween(450), label = "rim_end")
    val glowColor by animateColorAsState(targetPalette.glow, tween(450), label = "glow_color")
    val eyeTint by animateColorAsState(targetPalette.eyeTint, tween(350), label = "eye_tint")

    // Smooth 3D Look-At spring
    val rawLookX = if (isDraggingLocal) localLookX else targetX
    val rawLookY = if (isDraggingLocal) localLookY else targetY
    val lookX by animateFloatAsState(
        targetValue = rawLookX.coerceIn(-1f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 220f),
        label = "look_x"
    )
    val lookY by animateFloatAsState(
        targetValue = rawLookY.coerceIn(-1f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 220f),
        label = "look_y"
    )
    // Ear nubs follow with subtle spring lag
    val earLagX by animateFloatAsState(
        targetValue = lookX,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 110f),
        label = "ear_lag_x"
    )
    val earLagY by animateFloatAsState(
        targetValue = lookY,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 110f),
        label = "ear_lag_y"
    )

    // Eager lean-forward scale for SUCCESS / CTA press (00:07–00:08, 00:21–00:26)
    val stateScale by animateFloatAsState(
        targetValue = when (effectiveState) {
            RobotState.SUCCESS -> 1.07f
            RobotState.LISTENING, RobotState.SPEAKING -> 1.03f + audioLevel.coerceIn(0f, 1f) * 0.05f
            RobotState.ANGRY_POKE -> 1.04f
            RobotState.PETTED_HAPPY -> 1.035f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 240f),
        label = "state_scale"
    )

    // Continuous levitation, breathing, rim sweep & micro-expressions
    val infinite = rememberInfiniteTransition(label = "salik_pod_loop")
    val floatPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (effectiveState == RobotState.PETTED_HAPPY) 900 else 3200, easing = LinearEasing)
        ),
        label = "float_phase"
    )
    val sweepAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (effectiveState) {
                    RobotState.EXECUTING -> 1200
                    RobotState.THINKING -> 2200
                    RobotState.LISTENING, RobotState.SPEAKING -> 2600
                    else -> 5800
                },
                easing = LinearEasing
            )
        ),
        label = "sweep_angle"
    )
    val breatheScale by infinite.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.018f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (effectiveState == RobotState.SPEAKING) 520 else 2200,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe_scale"
    )

    // Natural random blinking every 2.8–5.5 seconds (disabled for mini list avatars to keep them ultra cheap)
    var blinkClose by remember { mutableFloatStateOf(0f) }
    val animatedBlink by animateFloatAsState(
        targetValue = blinkClose,
        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
        label = "blink_amount"
    )
    LaunchedEffect(isMini, effectiveState) {
        if (isMini || effectiveState == RobotState.PETTED_HAPPY || effectiveState == RobotState.ANGRY_POKE) {
            blinkClose = 0f
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(2800L, 5500L))
            blinkClose = 1f
            delay(110L)
            blinkClose = 0f
        }
    }

    val levitateDp = if (isMini) 0f else when (effectiveState) {
        RobotState.PETTED_HAPPY -> sin(floatPhase * 2f) * 5.5f - 2f
        RobotState.SUCCESS -> sin(floatPhase * 1.6f) * 4.5f - 3f
        RobotState.ERROR -> sin(floatPhase * 0.6f) * 2.5f + 2f
        else -> sin(floatPhase) * 6f
    }

    val tiltZ = if (isMini) 0f else when (effectiveState) {
        RobotState.WAITING_APPROVAL -> 6.5f + sin(floatPhase) * 1.5f
        RobotState.PETTED_HAPPY -> sin(floatPhase * 1.5f) * 5.5f
        RobotState.THINKING -> -4.5f
        RobotState.ERROR -> -5f
        else -> lookX * 3.2f
    }

    val combinedScale = if (isMini) stateScale else entranceScale.value * stateScale * breatheScale
    val levitatePx = with(density) { levitateDp.dp.toPx() }
    val entranceYPx = with(density) { entranceOffsetY.value.dp.toPx() }

    val gestureModifier = if (interactive) {
        Modifier
            .onGloballyPositioned { coords ->
                containerSize = coords.size
                containerOrigin = coords.positionInWindow()
            }
            .pointerInput(state) {
                detectTapGestures(
                    onTap = {
                        val now = System.currentTimeMillis()
                        if (now - lastTapMs <= 1500L) {
                            tapCount++
                        } else {
                            tapCount = 1
                        }
                        lastTapMs = now

                        if (tapCount >= 2) {
                            tapCount = 0
                            tempOverride = RobotState.ANGRY_POKE
                            overrideToken++
                            if (syncGlobalMood) {
                                SalikMoodController.setTemporaryState(
                                    tempState = RobotState.ANGRY_POKE,
                                    fallback = state,
                                    durationMs = 3_000L
                                )
                            }
                            onMoodChanged?.invoke(RobotState.ANGRY_POKE)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else {
                            SalikFeedback.triggerTap(context)
                            onSingleTap?.invoke()
                        }
                    }
                )
            }
            .pointerInput(state) {
                detectDragGestures(
                    onDragStart = { offset ->
                        isDraggingLocal = true
                        strokeAccum = 0f
                        strokeSign = 0
                        strokeReversals = 0
                        if (containerSize.width > 0 && containerSize.height > 0) {
                            localLookX = ((offset.x / containerSize.width) - 0.5f) * 2f
                            localLookY = ((offset.y / containerSize.height) - 0.5f) * 2f
                        }
                    },
                    onDragEnd = {
                        isDraggingLocal = false
                        localLookX = 0f
                        localLookY = 0f
                        strokeReversals = 0
                    },
                    onDragCancel = {
                        isDraggingLocal = false
                        localLookX = 0f
                        localLookY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (containerSize.width > 0 && containerSize.height > 0) {
                            localLookX = ((change.position.x / containerSize.width) - 0.5f) * 2f
                            localLookY = ((change.position.y / containerSize.height) - 0.5f) * 2f
                        }
                        // Detect gentle back-and-forth rub/stroke to trigger PETTED_HAPPY
                        val dx = dragAmount.x
                        if (abs(dx) > 1.8f) {
                            val sign = if (dx > 0f) 1 else -1
                            strokeAccum += abs(dx)
                            if (strokeSign != 0 && sign != strokeSign) {
                                strokeReversals++
                            }
                            strokeSign = sign
                            if ((strokeReversals >= 2 || strokeAccum > 180f) && tempOverride != RobotState.PETTED_HAPPY) {
                                tempOverride = RobotState.PETTED_HAPPY
                                overrideToken++
                                strokeReversals = 0
                                strokeAccum = 0f
                                if (syncGlobalMood) {
                                    SalikMoodController.setTemporaryState(
                                        tempState = RobotState.PETTED_HAPPY,
                                        fallback = state,
                                        durationMs = 3_000L
                                    )
                                }
                                onMoodChanged?.invoke(RobotState.PETTED_HAPPY)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }
                )
            }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Salik Agent mascot, ${effectiveState.label}" }
            .testTag(if (isMini) "salik_robot_mini" else "salik_robot_hero")
            .then(gestureModifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!isMini) {
                        translationY = levitatePx + entranceYPx
                        translationX = shakeX.value
                        rotationY = lookX * 22f
                        rotationX = -lookY * 16f
                        rotationZ = tiltZ
                        cameraDistance = 14f * density.density
                    }
                    scaleX = combinedScale
                    scaleY = combinedScale
                }
        ) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = if (showShadow && !isMini) h * 0.46f else h * 0.5f

            // 1. Soft Blurred Ground Shadow (shrinks as robot floats up, widens as it drops)
            if (showShadow && !isMini) {
                val liftFactor = (1f - (levitateDp / 18f)).coerceIn(0.68f, 1.18f)
                val shadowW = w * 0.46f * liftFactor
                val shadowH = h * 0.085f * liftFactor
                val shadowY = h * 0.87f
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0F172A).copy(alpha = 0.16f * liftFactor.coerceAtMost(1.05f)),
                            glowColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(cx, shadowY),
                        radius = shadowW * 0.65f
                    ),
                    topLeft = Offset(cx - shadowW / 2f, shadowY - shadowH / 2f),
                    size = Size(shadowW, shadowH)
                )
            }

            // Original Silhouette Dimensions: Rounded Squircle-Pod (copyright-safe)
            val bodyW = w * (if (isMini) 0.84f else 0.72f)
            val bodyH = h * (if (isMini) 0.74f else 0.63f)
            val bodyLeft = cx - bodyW / 2f
            val bodyTop = cy - bodyH / 2f
            val podCorner = bodyH * 0.43f

            // 2. Original Floating Pill-Shaped Side Ear-Nubs (follow with spring lag)
            val earW = bodyW * 0.085f
            val earH = bodyH * 0.30f
            val earLagOffsetX = earLagX * bodyW * 0.028f
            val earLagOffsetY = earLagY * bodyH * 0.028f
            val earY = cy - earH / 2f + earLagOffsetY
            val leftEarX = bodyLeft - earW * 0.62f - earLagOffsetX * 0.5f
            val rightEarX = bodyLeft + bodyW - earW * 0.38f + earLagOffsetX * 0.5f

            listOf(leftEarX, rightEarX).forEachIndexed { idx, ex ->
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            if (idx == 0) rimStart else rimEnd,
                            Color(0xFFE2E8F0)
                        ),
                        startY = earY,
                        endY = earY + earH
                    ),
                    topLeft = Offset(ex, earY),
                    size = Size(earW, earH),
                    cornerRadius = CornerRadius(earW / 2f, earW / 2f)
                )
                // Glossy inner dot on ear nub
                if (!isMini) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.75f),
                        radius = earW * 0.22f,
                        center = Offset(ex + earW * 0.5f, earY + earH * 0.28f)
                    )
                }
            }

            // 3. Top Glowing Halo-Crest Bar synced to active visor rim color
            val crestW = bodyW * 0.24f
            val crestH = bodyH * (if (isMini) 0.075f else 0.055f)
            val crestLeft = cx - crestW / 2f + earLagOffsetX * 0.7f
            val crestTop = bodyTop - crestH * 1.45f + earLagOffsetY * 0.6f
            if (!isMini) {
                drawRoundRect(
                    color = glowColor.copy(alpha = 0.34f),
                    topLeft = Offset(crestLeft - crestH, crestTop - crestH * 0.7f),
                    size = Size(crestW + crestH * 2f, crestH * 2.4f),
                    cornerRadius = CornerRadius(crestH * 1.2f, crestH * 1.2f)
                )
            }
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(rimStart, rimEnd)),
                topLeft = Offset(crestLeft, crestTop),
                size = Size(crestW, crestH),
                cornerRadius = CornerRadius(crestH / 2f, crestH / 2f)
            )

            // 4. Glossy Pearl-White Rounded Squircle-Pod Body with 3D Radial Lighting
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFF6F9FE),
                        Color(0xFFE7EEF8),
                        Color(0xFFCFD9EA)
                    ),
                    center = Offset(bodyLeft + bodyW * 0.30f, bodyTop + bodyH * 0.22f),
                    radius = bodyW * 0.92f
                ),
                topLeft = Offset(bodyLeft, bodyTop),
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(podCorner, podCorner)
            )

            // Soft crisp rim border on pearl body
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(bodyLeft + 1f, bodyTop + 1f),
                size = Size(bodyW - 2f, bodyH - 2f),
                cornerRadius = CornerRadius(podCorner, podCorner),
                style = Stroke(width = if (isMini) 1.dp.toPx() else 1.5.dp.toPx())
            )

            // Subtle ambient rim glow behind visor on hero sizes
            val visorParallaxX = lookX * bodyW * (if (isMini) 0.03f else 0.075f)
            val visorParallaxY = lookY * bodyH * (if (isMini) 0.02f else 0.06f)

            val rimThickness = if (isMini) (bodyW * 0.085f).coerceAtLeast(2.dp.toPx()) else (w * 0.044f).coerceIn(5.dp.toPx(), 8.dp.toPx())
            val visorOuterW = bodyW * 0.78f
            val visorOuterH = bodyH * 0.64f
            val visorOuterLeft = cx - visorOuterW / 2f + visorParallaxX
            val visorOuterTop = cy - visorOuterH / 2f + visorParallaxY
            val visorCorner = visorOuterH * 0.39f

            // Soft colored aura behind thick luminous visor rim
            if (!isMini) {
                drawRoundRect(
                    color = glowColor.copy(alpha = 0.28f),
                    topLeft = Offset(visorOuterLeft - rimThickness * 0.55f, visorOuterTop - rimThickness * 0.55f),
                    size = Size(visorOuterW + rimThickness * 1.1f, visorOuterH + rimThickness * 1.1f),
                    cornerRadius = CornerRadius(visorCorner + rimThickness * 0.5f, visorCorner + rimThickness * 0.5f)
                )
            }

            // 5. Thick Luminous Gradient Visor Rim (rotates dynamically for THINKING / EXECUTING)
            val visorOuterPath = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = visorOuterLeft,
                        top = visorOuterTop,
                        right = visorOuterLeft + visorOuterW,
                        bottom = visorOuterTop + visorOuterH,
                        cornerRadius = CornerRadius(visorCorner, visorCorner)
                    )
                )
            }
            clipPath(visorOuterPath) {
                rotate(
                    degrees = if (effectiveState == RobotState.THINKING || effectiveState == RobotState.EXECUTING) sweepAngle else (sweepAngle * 0.25f),
                    pivot = Offset(visorOuterLeft + visorOuterW / 2f, visorOuterTop + visorOuterH / 2f)
                ) {
                    drawRect(
                        brush = Brush.sweepGradient(
                            colors = listOf(rimStart, rimEnd, rimStart.copy(alpha = 0.92f), rimEnd, rimStart),
                            center = Offset(visorOuterLeft + visorOuterW / 2f, visorOuterTop + visorOuterH / 2f)
                        ),
                        topLeft = Offset(visorOuterLeft - visorOuterW * 0.5f, visorOuterTop - visorOuterH * 0.5f),
                        size = Size(visorOuterW * 2f, visorOuterH * 2f)
                    )
                }
            }

            // 6. Curved Obsidian Visor Face (#0D111A)
            val innerLeft = visorOuterLeft + rimThickness
            val innerTop = visorOuterTop + rimThickness
            val innerW = (visorOuterW - rimThickness * 2f).coerceAtLeast(4f)
            val innerH = (visorOuterH - rimThickness * 2f).coerceAtLeast(4f)
            val innerCorner = (visorCorner - rimThickness * 0.65f).coerceAtLeast(2f)

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0F1A),
                        Color(0xFF0D111A),
                        Color(0xFF141B29)
                    ),
                    startY = innerTop,
                    endY = innerTop + innerH
                ),
                topLeft = Offset(innerLeft, innerTop),
                size = Size(innerW, innerH),
                cornerRadius = CornerRadius(innerCorner, innerCorner)
            )

            // Glossy glass sheen highlight on upper visor curve
            if (!isMini) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                        startY = innerTop + innerH * 0.04f,
                        endY = innerTop + innerH * 0.36f
                    ),
                    topLeft = Offset(innerLeft + innerW * 0.12f, innerTop + innerH * 0.05f),
                    size = Size(innerW * 0.76f, innerH * 0.28f),
                    cornerRadius = CornerRadius(innerCorner * 0.8f, innerCorner * 0.8f)
                )
            }

            // 7. Extra Parallax Expressive Eyes Inside Visor
            val eyeShiftX = lookX * innerW * 0.065f + when (effectiveState) {
                RobotState.WRITING -> sin(floatPhase * 2.6f) * innerW * 0.12f
                RobotState.THINKING -> sin(floatPhase * 1.4f) * innerW * 0.055f
                else -> 0f
            }
            val eyeShiftY = lookY * innerH * 0.075f + when (effectiveState) {
                RobotState.THINKING -> -innerH * 0.07f
                RobotState.WRITING -> innerH * 0.04f
                RobotState.SPEAKING -> sin(floatPhase * 4f) * innerH * 0.035f
                else -> 0f
            }

            drawSalikEyes(
                state = effectiveState,
                innerLeft = innerLeft,
                innerTop = innerTop,
                innerW = innerW,
                innerH = innerH,
                eyeShiftX = eyeShiftX,
                eyeShiftY = eyeShiftY,
                eyeColor = eyeTint,
                glowColor = glowColor,
                blinkAmount = animatedBlink,
                audioLevel = audioLevel,
                isMini = isMini
            )

            // 8. Soft Floating Sparkle Particles for PETTED_HAPPY mode
            if (effectiveState == RobotState.PETTED_HAPPY && !isMini) {
                val sparklePositions = listOf(
                    Offset(bodyLeft - w * 0.04f, bodyTop + bodyH * 0.18f),
                    Offset(bodyLeft + bodyW + w * 0.05f, bodyTop + bodyH * 0.12f),
                    Offset(cx + bodyW * 0.34f, bodyTop - h * 0.03f),
                    Offset(cx - bodyW * 0.36f, bodyTop + bodyH * 0.02f)
                )
                sparklePositions.forEachIndexed { i, base ->
                    val drift = sin(floatPhase * 2.2f + i * 1.6f) * (h * 0.035f)
                    val twinkle = (0.45f + 0.55f * (sin(floatPhase * 3f + i * 2.1f) * 0.5f + 0.5f))
                    val spColor = if (i % 2 == 0) Color(0xFFF472B6) else Color(0xFF34D399)
                    drawSparkleStar(
                        center = Offset(base.x, base.y + drift),
                        radius = w * (0.026f + 0.012f * twinkle),
                        color = spColor.copy(alpha = twinkle)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawSalikEyes(
    state: RobotState,
    innerLeft: Float,
    innerTop: Float,
    innerW: Float,
    innerH: Float,
    eyeShiftX: Float,
    eyeShiftY: Float,
    eyeColor: Color,
    glowColor: Color,
    blinkAmount: Float,
    audioLevel: Float,
    isMini: Boolean
) {
    val eyeSpacing = innerW * 0.21f
    val vCenterX = innerLeft + innerW / 2f + eyeShiftX
    val vCenterY = innerTop + innerH * 0.50f + eyeShiftY
    val baseEyeW = innerW * 0.175f
    val baseEyeH = innerH * 0.44f

    when (state) {
        RobotState.PETTED_HAPPY -> {
            // Soft pink blush dots inside visor corners
            drawCircle(
                color = Color(0xFFF472B6).copy(alpha = 0.46f),
                radius = innerW * 0.075f,
                center = Offset(vCenterX - eyeSpacing * 1.38f, vCenterY + baseEyeH * 0.34f)
            )
            drawCircle(
                color = Color(0xFFF472B6).copy(alpha = 0.46f),
                radius = innerW * 0.075f,
                center = Offset(vCenterX + eyeSpacing * 1.38f, vCenterY + baseEyeH * 0.34f)
            )
            // Happy smiling crescent arcs (^ ^)
            val strokeW = (innerW * 0.055f).coerceAtLeast(2.dp.toPx())
            listOf(-eyeSpacing, eyeSpacing).forEach { dx ->
                val ex = vCenterX + dx
                val arcW = baseEyeW * 1.18f
                val arcH = baseEyeH * 0.52f
                val path = Path().apply {
                    moveTo(ex - arcW / 2f, vCenterY + arcH * 0.25f)
                    quadraticTo(ex, vCenterY - arcH * 0.85f, ex + arcW / 2f, vCenterY + arcH * 0.25f)
                }
                drawPath(
                    path = path,
                    color = eyeColor,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        RobotState.ANGRY_POKE -> {
            // Sharp diagonal inward-slanted eyebrows (\ /) over rounded lower eyes (exact 00:16–00:17)
            val eyeW = baseEyeW * 1.06f
            val eyeH = baseEyeH * 0.96f
            listOf(-1, 1).forEach { side ->
                val ex = vCenterX + side * eyeSpacing
                val left = ex - eyeW / 2f
                val top = vCenterY - eyeH / 2f
                val angryPath = Path().apply {
                    if (side < 0) {
                        // Left eye: top slanted downward toward center (\)
                        moveTo(left, top + eyeH * 0.04f)
                        lineTo(left + eyeW, top + eyeH * 0.40f)
                        lineTo(left + eyeW, top + eyeH * 0.68f)
                        cubicTo(
                            left + eyeW, top + eyeH * 1.04f,
                            left, top + eyeH * 1.04f,
                            left, top + eyeH * 0.68f
                        )
                        close()
                    } else {
                        // Right eye: top slanted downward toward center (/)
                        moveTo(left, top + eyeH * 0.40f)
                        lineTo(left + eyeW, top + eyeH * 0.04f)
                        lineTo(left + eyeW, top + eyeH * 0.68f)
                        cubicTo(
                            left + eyeW, top + eyeH * 1.04f,
                            left, top + eyeH * 1.04f,
                            left, top + eyeH * 0.68f
                        )
                        close()
                    }
                }
                if (!isMini) {
                    drawPath(
                        path = angryPath,
                        color = glowColor.copy(alpha = 0.35f),
                        style = Stroke(width = eyeW * 0.28f, join = StrokeJoin.Round)
                    )
                }
                drawPath(path = angryPath, color = eyeColor)
            }
        }

        RobotState.ERROR -> {
            // Droopy sad slanted pill eyes
            val eyeW = baseEyeW * 0.96f
            val eyeH = baseEyeH * 0.62f
            listOf(-1, 1).forEach { side ->
                val ex = vCenterX + side * eyeSpacing
                rotate(degrees = side * -16f, pivot = Offset(ex, vCenterY)) {
                    drawRoundRect(
                        color = eyeColor,
                        topLeft = Offset(ex - eyeW / 2f, vCenterY - eyeH / 2f),
                        size = Size(eyeW, eyeH),
                        cornerRadius = CornerRadius(eyeW / 2f, eyeW / 2f)
                    )
                }
            }
        }

        else -> {
            val heightMult = when (state) {
                RobotState.SUCCESS -> 1.18f // +18% taller eager attentive eyes (00:07–00:08, 00:21–00:26)
                RobotState.LISTENING -> 1.10f + audioLevel.coerceIn(0f, 1f) * 0.16f
                RobotState.SPEAKING -> 1.05f + audioLevel.coerceIn(0f, 1f) * 0.22f
                RobotState.THINKING -> 0.88f
                else -> 1f
            } * (1f - blinkAmount * 0.88f)

            val eyeW = if (state == RobotState.LISTENING) baseEyeW * 1.06f else baseEyeW
            val eyeH = (baseEyeH * heightMult).coerceAtLeast(innerH * 0.06f)

            listOf(-eyeSpacing, eyeSpacing).forEach { dx ->
                val left = vCenterX + dx - eyeW / 2f
                val top = vCenterY - eyeH / 2f
                if (!isMini) {
                    drawRoundRect(
                        color = glowColor.copy(alpha = 0.22f),
                        topLeft = Offset(left - eyeW * 0.18f, top - eyeH * 0.10f),
                        size = Size(eyeW * 1.36f, eyeH * 1.20f),
                        cornerRadius = CornerRadius(eyeW, eyeW)
                    )
                }
                drawRoundRect(
                    color = eyeColor,
                    topLeft = Offset(left, top),
                    size = Size(eyeW, eyeH),
                    cornerRadius = CornerRadius(eyeW / 2f, eyeW / 2f)
                )
            }
        }
    }
}

private fun DrawScope.drawSparkleStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.32f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path = path, color = color)
}
