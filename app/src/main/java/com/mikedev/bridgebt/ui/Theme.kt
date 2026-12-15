package com.mikedev.bridgebt.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mikedev.bridgebt.AppSettings

val LocalSettings = staticCompositionLocalOf<AppSettings> { error("AppSettings not provided") }

/** Theme color choices. Index 0 = wallpaper (Material You) colors; its swatch is only a preview. */
val ThemeOptions: List<Pair<String, Color>> = listOf(
    "Wallpaper" to Color(0xFF6750A4),
    "Blue" to Color(0xFF1E6FD9),
    "Cyan" to Color(0xFF00A5B8),
    "Grey" to Color(0xFF6B7280),
    "Lime" to Color(0xFF7FA100),
    "Pink" to Color(0xFFD81B7E),
    "Teal" to Color(0xFF00897B),
)

/**
 * Look-and-feel knobs (sizes). Colors come from the theme chosen in Settings.
 */
object BridgeStyle {
    val KeyRadius: Dp = 8.dp
    val KeyGap: Dp = 3.dp
    val KeyHeight: Dp = 44.dp          // max height; keys shrink to fit short (landscape) screens
    val KeyboardPadding: Dp = 4.dp

    @Composable
    fun keyColor(kind: KeyKind, pressed: Boolean, active: Boolean): Color {
        val c = MaterialTheme.colorScheme
        val outline = LocalSettings.current.outlineStyle
        return when {
            active -> c.primary
            pressed -> c.primaryContainer
            outline -> Color.Transparent
            kind == KeyKind.CHAR -> c.surfaceVariant
            kind == KeyKind.ACTION -> c.secondaryContainer
            else -> c.surfaceContainerHigh // modifiers / function / nav
        }
    }

    @Composable
    fun keyContentColor(kind: KeyKind, active: Boolean): Color {
        val c = MaterialTheme.colorScheme
        val outline = LocalSettings.current.outlineStyle
        return when {
            active -> c.onPrimary
            outline -> c.onSurface
            kind == KeyKind.ACTION -> c.onSecondaryContainer
            else -> c.onSurface
        }
    }

    /** Outline border used by every key-like surface when "Outline" style is on. */
    @Composable
    fun border(active: Boolean = false): BorderStroke? =
        if (LocalSettings.current.outlineStyle && !active) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        } else {
            null
        }

    /** Fill for large surfaces (touchpad, buttons). */
    @Composable
    fun surfaceFill(): Color =
        if (LocalSettings.current.outlineStyle) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant
}

object Haptics {
    /** Short vibration for key / button presses, when "Touch vibrations" is on. */
    fun tap(ctx: Context, enabled: Boolean, ms: Long = 12) {
        if (!enabled) return
        try {
            val v = ctx.getSystemService(Vibrator::class.java) ?: return
            if (!v.hasVibrator()) return
            v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) {
        }
    }
}

private fun paletteScheme(seed: Color, dark: Boolean): ColorScheme {
    val white = Color.White
    val black = Color.Black
    return if (dark) {
        val surface = lerp(Color(0xFF121212), seed, 0.05f)
        darkColorScheme(
            primary = lerp(seed, white, 0.35f),
            onPrimary = lerp(seed, black, 0.75f),
            primaryContainer = lerp(seed, black, 0.5f),
            onPrimaryContainer = lerp(seed, white, 0.85f),
            secondary = lerp(seed, white, 0.5f),
            secondaryContainer = lerp(seed, black, 0.6f),
            onSecondaryContainer = lerp(seed, white, 0.85f),
            tertiary = lerp(seed, white, 0.6f),
            background = surface,
            surface = surface,
            onBackground = Color(0xFFE6E1E5),
            onSurface = Color(0xFFE6E1E5),
            surfaceVariant = lerp(surface, seed, 0.16f),
            onSurfaceVariant = Color(0xFFCAC4D0),
            surfaceContainerHigh = lerp(surface, seed, 0.1f),
            outline = lerp(seed, white, 0.3f),
        )
    } else {
        val surface = lerp(white, seed, 0.03f)
        lightColorScheme(
            primary = lerp(seed, black, 0.15f),
            onPrimary = white,
            primaryContainer = lerp(seed, white, 0.75f),
            onPrimaryContainer = lerp(seed, black, 0.7f),
            secondary = lerp(seed, black, 0.3f),
            secondaryContainer = lerp(seed, white, 0.82f),
            onSecondaryContainer = lerp(seed, black, 0.65f),
            tertiary = lerp(seed, black, 0.4f),
            background = surface,
            surface = surface,
            onBackground = Color(0xFF1B1B1F),
            onSurface = Color(0xFF1B1B1F),
            surfaceVariant = lerp(surface, seed, 0.14f),
            onSurfaceVariant = Color(0xFF45464F),
            surfaceContainerHigh = lerp(surface, seed, 0.09f),
            outline = lerp(seed, black, 0.2f),
        )
    }
}

@Composable
fun BridgeTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    val dark = when (settings.darkMode) {
        1 -> false
        2 -> true
        else -> system
    }
    val ctx = LocalContext.current
    val idx = settings.themeColor.coerceIn(0, ThemeOptions.lastIndex)
    val scheme = when {
        idx == 0 && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        idx == 0 -> paletteScheme(ThemeOptions[1].second, dark)
        else -> paletteScheme(ThemeOptions[idx].second, dark)
    }
    CompositionLocalProvider(LocalSettings provides settings) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
