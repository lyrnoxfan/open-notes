package com.example.privatenotes.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.privatenotes.ui.theme.LocalAttentionColor

/** A shared empty state. Leave room for the action when the keyboard is open. */
@Composable
internal fun EmptyPage(
    badge: ImageVector,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier.widthIn(max = 408.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        val compact = maxHeight < 300.dp * LocalDensity.current.fontScale
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!compact) {
                PaperIllustration(badge)
                Spacer(Modifier.height(16.dp))
            }
            Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground)
            Text(detail, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            if (action != null) {
                Spacer(Modifier.height(20.dp))
                action()
            }
        }
    }
}

@Composable
private fun PaperIllustration(badge: ImageVector) {
    val colors = MaterialTheme.colorScheme
    val accent = LocalAttentionColor.current
    Box(Modifier.size(168.dp, 120.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            scale(size.width / 168f, pivot = Offset.Zero) {
                drawCircle(colors.primaryContainer, 57f, Offset(83f, 60f))
                // Paper stack, margin and three lines of ink.
                rotate(-12f, Offset(80f, 60f)) {
                    drawRoundRect(colors.primary, Offset(45f, 23f), Size(64f, 80f), CornerRadius(8f))
                }
                rotate(7f, Offset(86f, 60f)) {
                    drawRoundRect(colors.surface, Offset(53f, 16f), Size(66f, 84f), CornerRadius(8f))
                    drawRoundRect(colors.primary, Offset(53f, 16f), Size(66f, 84f), CornerRadius(8f), style = Stroke(1.6f))
                    drawLine(accent, Offset(66f, 34f), Offset(84f, 34f), 4f, StrokeCap.Round)
                    listOf(105f, 101f, 89f).forEachIndexed { i, end ->
                        val y = 49f + i * 10f
                        drawLine(colors.outline, Offset(66f, y), Offset(end, y), 2.4f, StrokeCap.Round)
                    }
                }
                val star = Path().apply {
                    moveTo(0f, -9f)
                    quadraticTo(1f, -1f, 8f, 0f)
                    quadraticTo(1f, 1f, 0f, 9f)
                    quadraticTo(-1f, 1f, -8f, 0f)
                    quadraticTo(-1f, -1f, 0f, -9f)
                    close()
                    translate(Offset(27f, 41f))
                }
                drawPath(star, accent)
                drawCircle(accent, 3f, Offset(143f, 42f))
                drawCircle(colors.primary, 2f, Offset(134f, 29f))
                drawCircle(colors.primary, 2f, Offset(28f, 85f))
            }
        }
        Icon(badge, null, tint = colors.onPrimary, modifier = Modifier.align(Alignment.BottomEnd)
            .padding(end = 25.dp, bottom = 4.dp).background(colors.background, CircleShape).padding(3.dp)
            .background(colors.primary, CircleShape).padding(10.dp).size(25.dp))
    }
}
