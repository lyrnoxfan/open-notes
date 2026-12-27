package com.example.privatenotes.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import com.example.privatenotes.ui.theme.LocalAttentionColor

/** A bound notebook, with a folded ribbon marking the current page. Decorative only. */
@Composable
internal fun NotebookMark(modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.onPrimary
    val ribbon = LocalAttentionColor.current
    Canvas(modifier) {
        scale(size.minDimension / 40f, pivot = Offset.Zero) {
            drawRoundRect(ink, Offset(3f, 2f), Size(33f, 36f), CornerRadius(6f))
            drawRoundRect(paper, Offset(6f, 29f), Size(28f, 6f), CornerRadius(3f))
            drawLine(paper.copy(alpha = 0.45f), Offset(10f, 3f), Offset(10f, 28f), 1f)
            drawLine(paper, Offset(16f, 12f), Offset(29f, 12f), 2f, StrokeCap.Round)
            drawLine(paper, Offset(16f, 18f), Offset(24f, 18f), 2f, StrokeCap.Round)
            drawPath(Path().apply {
                moveTo(22f, 31f)
                lineTo(29f, 31f)
                lineTo(29f, 40f)
                lineTo(25.5f, 37f)
                lineTo(22f, 40f)
                close()
            }, ribbon)
        }
    }
}
