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
    val cardCorner: Dp = 18.dp,
    val smallCorner: Dp = 12.dp,
    val horizontalPadding: Dp = 16.dp,
    val sectionSpacing: Dp = 12.dp,
    val animationsEnabled: Boolean = true,
    val isAmoled: Boolean = false,
    val accentStart: Color = BrandBlue,
    val accentEnd: Color = BrandIndigo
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

    val accentColor = remember(settings.accentPreset, settings.customAccentArgb) {
        if (settings.accentPreset == ThemeAccentPreset.CUSTOM) {
            Color(settings.customAccentArgb)
        } else {
            Color(settings.accentPreset.colorArgb)
        }
    }

    val colorScheme: ColorScheme = remember(
        useDark,
        isAmoled,
        settings.dynamicColorEnabled,
        accentColor
    ) {
        if (settings.dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dynamic = if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (isAmoled) {
                dynamic.copy(
                    background = Color.Black,
                    surface = Color(0xFF0A0D12),
                    surfaceVariant = Color(0xFF141922),
                    outline = Color(0xFF202836),
                    outlineVariant = Color(0xFF1A212C)
                )
            } else dynamic
        } else if (useDark) {
            val primaryTone = lerp(accentColor, Color.White, 0.22f)
            val containerTone = lerp(accentColor, Color.Black, 0.72f)
            val onContainerTone = lerp(accentColor, Color.White, 0.80f)
            val secondaryTone = lerp(accentColor, BrandSky, 0.45f)
            darkColorScheme(
                primary = primaryTone,
                onPrimary = Color.White,
                primaryContainer = containerTone,
                onPrimaryContainer = onContainerTone,
                secondary = secondaryTone,
                onSecondary = Color(0xFF04222B),
                secondaryContainer = if (isAmoled) Color(0xFF0E1D2B) else Color(0xFF163447),
                onSecondaryContainer = Color(0xFFCFF4FC),
                tertiary = VioletAccent,
                onTertiary = Color.White,
                background = if (isAmoled) Color.Black else DarkBg,
                onBackground = DarkInk,
                surface = if (isAmoled) Color(0xFF0B0E14) else DarkSurface,
                onSurface = DarkInk,
                surfaceVariant = if (isAmoled) Color(0xFF141923) else DarkSurfaceAlt,
                onSurfaceVariant = DarkInkMuted,
                outline = if (isAmoled) Color(0xFF222A38) else DarkHairline,
                outlineVariant = if (isAmoled) Color(0xFF1A202B) else DarkHairline,
                error = CrimsonError,
                errorContainer = Color(0xFF451A1A)
            )
        } else {
            val containerTone = lerp(accentColor, Color.White, 0.86f)
            val onContainerTone = lerp(accentColor, Color.Black, 0.65f)
            val secondaryTone = lerp(accentColor, BrandSky, 0.50f)
            lightColorScheme(
                primary = accentColor,
                onPrimary = Color.White,
                primaryContainer = containerTone,
                onPrimaryContainer = onContainerTone,
                secondary = secondaryTone,
                onSecondary = Color.White,
                secondaryContainer = lerp(secondaryTone, Color.White, 0.84f),
                onSecondaryContainer = lerp(secondaryTone, Color.Black, 0.68f),
                tertiary = VioletAccent,
                onTertiary = Color.White,
                background = LightBg,
                onBackground = LightInk,
                surface = LightSurface,
                onSurface = LightInk,
                surfaceVariant = LightSurfaceAlt,
                onSurfaceVariant = LightInkMuted,
                outline = LightHairline,
                outlineVariant = LightHairline,
                error = CrimsonError,
                errorContainer = Color(0xFFFEE2E2)
            )
        }
    }

    val shapes = remember(settings.compactUi) {
        if (settings.compactUi) {
            Shapes(
                small = RoundedCornerShape(8.dp),
                medium = RoundedCornerShape(12.dp),
                large = RoundedCornerShape(14.dp),
                extraLarge = RoundedCornerShape(18.dp)
            )
        } else {
            Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(22.dp),
                extraLarge = RoundedCornerShape(28.dp)
            )
        }
    }

    val designTokens = remember(settings.compactUi, settings.animationsEnabled, isAmoled, accentColor) {
        val endAccent = lerp(accentColor, BrandIndigo, 0.45f)
        AppDesignTokens(
            cardCorner = if (settings.compactUi) 12.dp else 18.dp,
            smallCorner = if (settings.compactUi) 8.dp else 12.dp,
            horizontalPadding = if (settings.compactUi) 12.dp else 16.dp,
            sectionSpacing = if (settings.compactUi) 8.dp else 12.dp,
            animationsEnabled = settings.animationsEnabled,
            isAmoled = isAmoled,
            accentStart = accentColor,
            accentEnd = endAccent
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
