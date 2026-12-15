package com.mikedev.bridgebt.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.mikedev.bridgebt.AppSettings

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val s = LocalSettings.current

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionTitle("Appearance")

        Text("Theme color", style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ThemeOptions.forEachIndexed { i, (name, color) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { s.themeColor = i },
                ) {
                    val selected = s.themeColor == i
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                BorderStroke(
                                    if (selected) 3.dp else 1.dp,
                                    if (selected) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.outline
                                ),
                                CircleShape,
                            )
                    )
                    Text(name, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Text("Dark mode", style = MaterialTheme.typography.labelLarge)
        ChipRow(listOf("System", "Light", "Dark"), s.darkMode) { s.darkMode = it }

        Text("Style", style = MaterialTheme.typography.labelLarge)
        ChipRow(listOf("Solid", "Outline"), if (s.outlineStyle) 1 else 0) { s.outlineStyle = it == 1 }

        SwitchRow("Full screen", "Hide the status and navigation bars (swipe from the edge to show them)", s.fullScreen) {
            s.fullScreen = it
        }
        SwitchRow("Touch vibrations", "Vibrate briefly on key and button presses", s.haptics) { s.haptics = it }

        HorizontalDivider()
        SectionTitle("Keyboard")
        SwitchRow("Show keyboard on start", "Open with the phone keyboard ready to type", s.showKeyboardOnStart) {
            s.showKeyboardOnStart = it
        }

        HorizontalDivider()
        SectionTitle("Mouse")
        Text("Mouse buttons", style = MaterialTheme.typography.labelLarge)
        ChipRow(listOf("Hidden", "Above touchpad", "Below touchpad"), s.mouseButtons) { s.mouseButtons = it }

        SliderRow("Pointer speed", s.pointerSpeed, 0.5f..4f) { s.pointerSpeed = it }
        SliderRow("Scroll speed", s.scrollSpeed, 0.3f..3f) { s.scrollSpeed = it }
        SwitchRow("Invert scroll direction", null, s.invertScroll) { s.invertScroll = it }
        SwitchRow("Scroll bar", "Show a scroll strip next to the touchpad", s.scrollBar) { s.scrollBar = it }
        SwitchRow("Touch pad mouse clicks", "Tap = left click, two-finger tap = right click", s.tapClicks) {
            s.tapClicks = it
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            FilterChip(selected = selected == i, onClick = { onSelect(i) }, label = { Text(label) })
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
