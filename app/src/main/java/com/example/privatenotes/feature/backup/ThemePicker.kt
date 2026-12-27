package com.example.privatenotes.feature.backup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.privatenotes.R
import com.example.privatenotes.data.ThemeMode
import com.example.privatenotes.ui.theme.DesignTokens

@Composable
internal fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    BoxWithConstraints {
        val stacked = maxWidth < 256.dp * LocalDensity.current.fontScale
        if (stacked) {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                            .selectable(mode == selected, role = Role.RadioButton, onClick = { onSelect(mode) }),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PaletteSample(mode, mode == selected, Modifier.size(78.dp, 56.dp))
                        ThemeLabel(mode)
                    }
                }
            }
        } else {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemeMode.entries.forEach { mode ->
                    Column(
                        Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                            .selectable(mode == selected, role = Role.RadioButton, onClick = { onSelect(mode) }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PaletteSample(mode, mode == selected, Modifier.fillMaxWidth().height(76.dp))
                        ThemeLabel(mode)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeLabel(mode: ThemeMode) {
    val label = when (mode) {
        ThemeMode.SYSTEM -> R.string.appearance_system
        ThemeMode.LIGHT -> R.string.appearance_light
        ThemeMode.DARK -> R.string.appearance_dark
    }
    Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
}

/** Miniatures use only theme tokens. No note content is rendered in a sample. */
@Composable
private fun PaletteSample(mode: ThemeMode, selected: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    Box(
        modifier.clip(shape).border(
            if (selected) 2.dp else 1.dp,
            if (selected) colors.primary else colors.outlineVariant,
            shape,
        ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val split = when (mode) {
                ThemeMode.SYSTEM -> w / 2
                ThemeMode.LIGHT -> w
                ThemeMode.DARK -> 0f
            }
            for (dark in listOf(false, true)) {
                val palette = if (dark) DesignTokens.Dark else DesignTokens.Light
                clipRect(left = if (dark) split else 0f, right = if (dark) w else split) {
                    drawRect(palette.background)
                    drawRoundRect(palette.accent, Offset(w * .12f, h * .14f), Size(w * .36f, h * .07f), CornerRadius(4.dp.toPx()))
                    for (top in listOf(.3f, .61f)) {
                        drawRoundRect(palette.surface, Offset(w * .1f, h * top), Size(w * .8f, h * .25f), CornerRadius(4.dp.toPx()))
                        drawRoundRect(palette.textPrimary, Offset(w * .18f, h * (top + .06f)), Size(w * .33f, h * .045f), CornerRadius(2.dp.toPx()))
                        drawRoundRect(palette.divider, Offset(w * .18f, h * (top + .15f)), Size(w * .58f, h * .04f), CornerRadius(2.dp.toPx()))
                    }
                }
            }
        }
        if (selected) {
            Icon(Icons.Outlined.Check, null, tint = colors.onPrimary,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    .background(colors.primary, CircleShape).padding(3.dp).size(15.dp))
        }
    }
}
