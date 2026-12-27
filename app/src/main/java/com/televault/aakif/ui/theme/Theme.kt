package com.televault.aakif.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import com.televault.aakif.data.local.AppSettings
import com.televault.aakif.data.model.ThemeAccentPreset
import com.televault.aakif.data.model.ThemeMode

@Immutable
data class AppDesignTokens(
    val cardCorner: Dp = 20.dp,
    val smallCorner: Dp = 12.dp,
    val horizontalPadding: Dp = 16.dp,
    val sectionSpacing: Dp = 14.dp,
    val animationsEnabled: Boolean = true,
    val isAmoled: Boolean = false,
    val isDark: Boolean = false,
    val accentStart: Color = BrandBlue,
    val accentEnd: Color = BrandIndigo,
    val iconBoxBg: Color = LightSurfaceAlt
)

val LocalAppDesignTokens = staticCompositionLocalOf { AppDesignTokens() }

@Composable
fun TeleVaultTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val isAmoled = settings.themeMode == ThemeMode.AMOLED

    val accentColor = remember(settings.accentPreset, settings.customAccentArgb, useDark) {
        when {
            settings.accentPreset == ThemeAccentPreset.CUSTOM -> {
                val base = Color(settings.customAccentArgb)
                if (useDark) lerp(base, Color.White, 0.28f) else base
            }
            settings.accentPreset == ThemeAccentPreset.AZURE -> {
                if (useDark) BrandBlueDark else BrandBlue
            }
            else -> {
                val base = Color(settings.accentPreset.colorArgb)
                if (useDark) lerp(base, Color.White, 0.34f) else base
            }
        }
    }

    val colorScheme: ColorScheme = remember(
        useDark,
        isAmoled,
        settings.dynamicColorEnabled,
        settings.accentPreset,
        accentColor
    ) {
        if (settings.dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dynamic = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (isAmoled) {
                dynamic.copy(
                    background = Color.Black,
                    surface = Color(0xFF0A0D14),
                    surfaceContainer = Color(0xFF0F131E),
                    surfaceContainerLow = Color(0xFF0A0D14),
                    surfaceContainerHigh = Color(0xFF151B2B),
                    surfaceContainerHighest = Color(0xFF1C2336),
                    surfaceVariant = Color(0xFF182034),
                    outline = Color(0xFF232C44),
                    outlineVariant = Color(0xFF1A2236)
                )
            } else {
                dynamic
            }
        } else if (useDark) {
            val primaryTone = accentColor
            val onPrimaryTone = if (primaryTone.luminance() > 0.35f) DarkOnAccent else Color.White
            val iconBoxTone = if (isAmoled) Color(0xFF1A2136) else DarkSurfaceAlt
            val containerTone = lerp(primaryTone, DarkSurface, 0.72f)
            val onContainerTone = lerp(primaryTone, Color.White, 0.76f)
            val bg = if (isAmoled) Color.Black else DarkBg
            val surface = if (isAmoled) Color(0xFF0D111C) else DarkSurface
            val hairline = if (isAmoled) Color(0xFF20283E) else DarkHairline
            darkColorScheme(
                primary = primaryTone,
                onPrimary = onPrimaryTone,
                primaryContainer = containerTone,
                onPrimaryContainer = onContainerTone,
                secondary = primaryTone,
                onSecondary = onPrimaryTone,
                secondaryContainer = iconBoxTone,
                onSecondaryContainer = primaryTone,
                tertiary = VioletAccent,
                onTertiary = Color.White,
                background = bg,
                onBackground = DarkInk,
                surface = surface,
                onSurface = DarkInk,
                surfaceVariant = iconBoxTone,
                onSurfaceVariant = DarkInkMuted,
                surfaceContainerLowest = bg,
                surfaceContainerLow = surface,
                surfaceContainer = surface,
                surfaceContainerHigh = iconBoxTone,
                surfaceContainerHighest = Color(0xFF2C3656),
                outline = hairline,
                outlineVariant = hairline,
                error = CrimsonError,
                errorContainer = Color(0xFF451A1A),
                onErrorContainer = Color(0xFFFCA5A5)
            )
        } else {
            val iconBoxTone = LightSurfaceAlt
            val containerTone = if (settings.accentPreset == ThemeAccentPreset.AZURE) {
                LightSurfaceAlt
            } else {
                lerp(accentColor, Color.White, 0.86f)
            }
            val onContainerTone = lerp(accentColor, LightInk, 0.55f)
            lightColorScheme(
                primary = accentColor,
                onPrimary = Color.White,
                primaryContainer = containerTone,
                onPrimaryContainer = onContainerTone,
                secondary = accentColor,
                onSecondary = Color.White,
                secondaryContainer = iconBoxTone,
                onSecondaryContainer = accentColor,
                tertiary = VioletAccent,
                onTertiary = Color.White,
                background = LightBg,
                onBackground = LightInk,
                surface = LightSurface,
                onSurface = LightInk,
                surfaceVariant = iconBoxTone,
                onSurfaceVariant = LightInkMuted,
                surfaceContainerLowest = LightSurface,
                surfaceContainerLow = LightSurface,
                surfaceContainer = LightSurface,
                surfaceContainerHigh = Color(0xFFF5F7FC),
                surfaceContainerHighest = iconBoxTone,
                outline = LightHairline,
                outlineVariant = LightHairline,
                error = CrimsonError,
                errorContainer = Color(0xFFFEE2E2),
                onErrorContainer = Color(0xFF7F1D1D)
            )
        }
    }

    val shapes = remember(settings.compactUi) {
        if (settings.compactUi) {
            Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(14.dp),
                large = RoundedCornerShape(18.dp),
                extraLarge = RoundedCornerShape(22.dp)
            )
        } else {
            Shapes(
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(18.dp),
                large = RoundedCornerShape(22.dp),
                extraLarge = RoundedCornerShape(26.dp)
            )
        }
    }

    val designTokens = remember(settings.compactUi, settings.animationsEnabled, isAmoled, useDark, accentColor, colorScheme) {
        val endAccent = lerp(accentColor, BrandIndigo, 0.45f)
        AppDesignTokens(
            cardCorner = if (settings.compactUi) 16.dp else 22.dp,
            smallCorner = if (settings.compactUi) 10.dp else 12.dp,
            horizontalPadding = if (settings.compactUi) 12.dp else 16.dp,
            sectionSpacing = if (settings.compactUi) 10.dp else 14.dp,
            animationsEnabled = settings.animationsEnabled,
            isAmoled = isAmoled,
            isDark = useDark,
            accentStart = accentColor,
            accentEnd = endAccent,
            iconBoxBg = colorScheme.secondaryContainer
        )
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, settings.fontScale) {
        Density(
            density = baseDensity.density,
            fontScale = (baseDensity.fontScale * settings.fontScale).coerceIn(0.8f, 1.5f)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        val bgArgb = colorScheme.background.toArgb()
        SideEffect {
            val activity = view.context as? Activity
            if (activity != null) {
                activity.window.setBackgroundDrawable(ColorDrawable(bgArgb))
                val controller = WindowInsetsControllerCompat(activity.window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(
        LocalAppDesignTokens provides designTokens,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TeleVaultTypography,
            shapes = shapes,
            content = content
        )
    }
}
