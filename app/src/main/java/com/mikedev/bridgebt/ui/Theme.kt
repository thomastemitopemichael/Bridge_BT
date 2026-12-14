package com.mikedev.bridgebt.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * ALL look-and-feel knobs live in this file so the app can be restyled in one place.
 * (Colors, corner radii, key sizes.) Screens read from MaterialTheme + [BridgeStyle].
 */
object BridgeStyle {
    /** Set false to use the custom palette below instead of the wallpaper (Material You) colors. */
    const val USE_DYNAMIC_COLOR = true

    // Custom palette (used when USE_DYNAMIC_COLOR = false, or on Android < 12)
    val LightScheme = lightColorScheme()
    val DarkScheme = darkColorScheme()

    // Keyboard
    val KeyRadius: Dp = 8.dp
    val KeyGap: Dp = 3.dp
    val KeyHeight: Dp = 44.dp          // max height; keys shrink to fit short (landscape) screens
    val KeyLabelSp = 15
    val KeyboardPadding: Dp = 4.dp

    // Per-key-type colors are resolved from the scheme in KeyColors.kt-style helper below.
    @Composable fun keyColor(kind: KeyKind, pressed: Boolean, active: Boolean): Color {
        val c = MaterialTheme.colorScheme
        return when {
            active -> c.primary
            pressed -> c.primaryContainer
            kind == KeyKind.CHAR -> c.surfaceVariant
            kind == KeyKind.ACTION -> c.secondaryContainer
            else -> c.surfaceContainerHigh // modifiers / function / nav
        }
    }

    @Composable fun keyContentColor(kind: KeyKind, active: Boolean): Color {
        val c = MaterialTheme.colorScheme
        return when {
            active -> c.onPrimary
            kind == KeyKind.ACTION -> c.onSecondaryContainer
            else -> c.onSurface
        }
    }
}

@Composable
fun BridgeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        BridgeStyle.USE_DYNAMIC_COLOR && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> BridgeStyle.DarkScheme
        else -> BridgeStyle.LightScheme
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
