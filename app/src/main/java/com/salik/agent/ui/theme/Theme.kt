package com.salik.agent.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.AppPalette
import com.salik.agent.data.model.ThemeMode
import com.salik.agent.ui.components.RobotState
import com.salik.agent.ui.components.SalikMoodColor
import com.salik.agent.ui.components.SalikMoodController
import com.salik.agent.ui.components.resolveMoodPalette

private val SalikDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkGlassBorder,
    outlineVariant = DarkGlassBorder.copy(alpha = 0.6f),
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

private val SalikLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightGlassBorder,
    outlineVariant = LightGlassBorder.copy(alpha = 0.7f),
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

@Immutable
data class GlassTokens(
    val cardFill: Color,
    val cardBorder: Color,
    val glowTop: Color,
    val glowBottom: Color,
    val warningText: Color,
    val warningContainer: Color,
    val ctaFill: Color,
    val ctaContent: Color,
    val userBubbleFill: Color,
    val userBubbleText: Color,
    val isDark: Boolean
)

val LocalGlassTokens = staticCompositionLocalOf {
    GlassTokens(
        cardFill = LightGlassCard.copy(alpha = 0.94f),
        cardBorder = LightGlassBorder,
        glowTop = AuroraGlowSky,
        glowBottom = AuroraGlowMint,
        warningText = LightWarning,
        warningContainer = LightWarningContainer,
        ctaFill = AuroraJetBlack,
        ctaContent = Color.White,
        userBubbleFill = AuroraUserBubble,
        userBubbleText = Color(0xFF1E293B),
        isDark = false
    )
}

/**
 * Globally synced robot mood state (drives top-bar mini logo, chat avatars, and hero state).
 */
val LocalSalikMoodState = staticCompositionLocalOf { RobotState.IDLE }

/**
 * Globally synced animated mood accent colors (smoothly animated via tween(450)).
 */
val LocalSalikMoodColor = staticCompositionLocalOf {
    SalikMoodColor(
        rimStart = AuroraLavender,
        rimEnd = AuroraRingCyan,
        accent = AuroraLavender,
        glow = AuroraRingCyan
    )
}

private val SalikShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SalikTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    themePalette: AppPalette = AppPalette.AURORA,
    dynamicColor: Boolean = false,
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic && isDark -> dynamicDarkColorScheme(context)
        useDynamic && !isDark -> dynamicLightColorScheme(context)
        isDark -> when (themePalette) {
            AppPalette.AURORA -> SalikDarkColorScheme
            AppPalette.CALM_TEAL -> SalikDarkColorScheme.copy(
                primary = TealDarkPrimary,
                onPrimary = TealDarkOnPrimary,
                primaryContainer = TealDarkPrimaryContainer,
                onPrimaryContainer = TealDarkOnPrimaryContainer,
                secondary = TealDarkSecondary,
                secondaryContainer = TealDarkSecondaryContainer,
                onSecondaryContainer = TealDarkOnSecondaryContainer
            )
            AppPalette.MIDNIGHT_INDIGO -> SalikDarkColorScheme.copy(
                primary = IndigoDarkPrimary,
                onPrimary = IndigoDarkOnPrimary,
                primaryContainer = IndigoDarkPrimaryContainer,
                onPrimaryContainer = IndigoDarkOnPrimaryContainer,
                secondary = IndigoDarkSecondary,
                secondaryContainer = IndigoDarkSecondaryContainer,
                onSecondaryContainer = IndigoDarkOnSecondaryContainer
            )
            AppPalette.SUNSET_AMBER -> SalikDarkColorScheme.copy(
                primary = AmberDarkPrimary,
                onPrimary = AmberDarkOnPrimary,
                primaryContainer = AmberDarkPrimaryContainer,
                onPrimaryContainer = AmberDarkOnPrimaryContainer,
                secondary = AmberDarkSecondary,
                secondaryContainer = AmberDarkSecondaryContainer,
                onSecondaryContainer = AmberDarkOnSecondaryContainer
            )
        }
        else -> when (themePalette) {
            AppPalette.AURORA -> SalikLightColorScheme
            AppPalette.CALM_TEAL -> SalikLightColorScheme.copy(
                primary = TealLightPrimary,
                primaryContainer = TealLightPrimaryContainer,
                onPrimaryContainer = TealLightOnPrimaryContainer,
                secondary = TealLightSecondary,
                secondaryContainer = TealLightSecondaryContainer,
                onSecondaryContainer = TealLightOnSecondaryContainer
            )
            AppPalette.MIDNIGHT_INDIGO -> SalikLightColorScheme.copy(
                primary = IndigoLightPrimary,
                primaryContainer = IndigoLightPrimaryContainer,
                onPrimaryContainer = IndigoLightOnPrimaryContainer,
                secondary = IndigoLightSecondary,
                secondaryContainer = IndigoLightSecondaryContainer,
                onSecondaryContainer = IndigoLightOnSecondaryContainer
            )
            AppPalette.SUNSET_AMBER -> SalikLightColorScheme.copy(
                primary = AmberLightPrimary,
                primaryContainer = AmberLightPrimaryContainer,
                onPrimaryContainer = AmberLightOnPrimaryContainer,
                secondary = AmberLightSecondary,
                secondaryContainer = AmberLightSecondaryContainer,
                onSecondaryContainer = AmberLightOnSecondaryContainer
            )
        }
    }

    // Reactive global mood color synchronization (Theme + Live Robot Mood)
    val activeMoodState by SalikMoodController.state.collectAsState()
    val rawMoodPalette = resolveMoodPalette(
        state = activeMoodState,
        defaultPrimary = colorScheme.primary,
        defaultSecondary = if (useDynamic || themePalette != AppPalette.AURORA) colorScheme.secondary else AuroraRingCyan
    )
    val animRimStart by animateColorAsState(rawMoodPalette.rimStart, tween(450), label = "global_rim_start")
    val animRimEnd by animateColorAsState(rawMoodPalette.rimEnd, tween(450), label = "global_rim_end")
    val animAccent by animateColorAsState(rawMoodPalette.accent, tween(450), label = "global_accent")
    val animGlow by animateColorAsState(rawMoodPalette.glow, tween(450), label = "global_glow")
    val syncedMoodColor = SalikMoodColor(
        rimStart = animRimStart,
        rimEnd = animRimEnd,
        accent = animAccent,
        glow = animGlow,
        eyeTint = rawMoodPalette.eyeTint,
        visorHalo = animRimStart
    )

    val glassTokens = if (isDark) {
        val (pGlowTop, pGlowBottom, pBubble) = when (themePalette) {
            AppPalette.AURORA -> Triple(DarkGlowTop, DarkGlowBottom, Color(0xFF312A5E))
            AppPalette.CALM_TEAL -> Triple(TealDarkGlowTop, TealDarkGlowBottom, TealDarkUserBubble)
            AppPalette.MIDNIGHT_INDIGO -> Triple(IndigoDarkGlowTop, IndigoDarkGlowBottom, IndigoDarkUserBubble)
            AppPalette.SUNSET_AMBER -> Triple(AmberDarkGlowTop, AmberDarkGlowBottom, AmberDarkUserBubble)
        }
        GlassTokens(
            cardFill = if (useDynamic) colorScheme.surfaceVariant.copy(alpha = 0.78f) else DarkGlassCard.copy(alpha = 0.92f),
            cardBorder = if (useDynamic) colorScheme.outline.copy(alpha = 0.4f) else DarkGlassBorder.copy(alpha = 0.65f),
            glowTop = if (useDynamic) colorScheme.primaryContainer.copy(alpha = 0.35f) else pGlowTop,
            glowBottom = if (useDynamic) colorScheme.secondaryContainer.copy(alpha = 0.30f) else pGlowBottom,
            warningText = DarkWarning,
            warningContainer = DarkWarningContainer,
            ctaFill = Color(0xFFF8FAFC),
            ctaContent = Color(0xFF0F172A),
            userBubbleFill = if (useDynamic) colorScheme.primaryContainer else pBubble,
            userBubbleText = Color(0xFFF1F5F9),
            isDark = true
        )
    } else {
        val (pGlowTop, pGlowBottom, pBubble) = when (themePalette) {
            AppPalette.AURORA -> Triple(AuroraGlowSky, AuroraGlowMint, AuroraUserBubble)
            AppPalette.CALM_TEAL -> Triple(TealLightGlowTop, TealLightGlowBottom, TealLightUserBubble)
            AppPalette.MIDNIGHT_INDIGO -> Triple(IndigoLightGlowTop, IndigoLightGlowBottom, IndigoLightUserBubble)
            AppPalette.SUNSET_AMBER -> Triple(AmberLightGlowTop, AmberLightGlowBottom, AmberLightUserBubble)
        }
        GlassTokens(
            cardFill = if (useDynamic) colorScheme.surface.copy(alpha = 0.93f) else LightGlassCard.copy(alpha = 0.94f),
            cardBorder = if (useDynamic) colorScheme.outline.copy(alpha = 0.25f) else LightGlassBorder.copy(alpha = 0.65f),
            glowTop = if (useDynamic) colorScheme.primaryContainer.copy(alpha = 0.50f) else pGlowTop,
            glowBottom = if (useDynamic) colorScheme.secondaryContainer.copy(alpha = 0.45f) else pGlowBottom,
            warningText = LightWarning,
            warningContainer = LightWarningContainer,
            ctaFill = AuroraJetBlack,
            ctaContent = Color.White,
            userBubbleFill = if (useDynamic) colorScheme.primaryContainer else pBubble,
            userBubbleText = Color(0xFF1E293B),
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalGlassTokens provides glassTokens,
        LocalSalikMoodState provides activeMoodState,
        LocalSalikMoodColor provides syncedMoodColor,
        LocalLayoutDirection provides layoutDirection
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = salikTypography(language),
            shapes = SalikShapes,
            content = content
        )
    }
}
