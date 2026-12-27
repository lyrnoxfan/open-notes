package com.example.privatenotes.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

internal data class TagColors(val surface: Color, val ink: Color)

// Names also exist before the first save, when a new tag has no database ID yet.
internal val lightTags = listOf(
    TagColors(Color(0xFFE1EDE3), Color(0xFF315A42)),
    TagColors(Color(0xFFE1ECF6), Color(0xFF345573)),
    TagColors(Color(0xFFF6E9D2), Color(0xFF77501E)),
    TagColors(Color(0xFFECE6F5), Color(0xFF614880)),
    TagColors(Color(0xFFF6E3DF), Color(0xFF873F38)),
    TagColors(Color(0xFFD8EEED), Color(0xFF215E5D)),
)

internal val darkTags = listOf(
    TagColors(Color(0xFF304840), Color(0xFFC1E6CB)),
    TagColors(Color(0xFF2B4053), Color(0xFFC0DDF6)),
    TagColors(Color(0xFF50402B), Color(0xFFF3D9AD)),
    TagColors(Color(0xFF433752), Color(0xFFE3CFFB)),
    TagColors(Color(0xFF553632), Color(0xFFFACEC6)),
    TagColors(Color(0xFF254545), Color(0xFFAEE6E2)),
)

@Composable
internal fun tagColors(name: String): TagColors {
    val palette = if (MaterialTheme.colorScheme.surface.luminance() < .5f) darkTags else lightTags
    val hash = name.lowercase().hashCode()
    return palette[Math.floorMod(hash xor (hash ushr 8), palette.size)]
}
