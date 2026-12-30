package com.posesense.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.posesense.app.model.PoseTemplate

@Composable
fun PoseSilhouetteOverlay(
    template: PoseTemplate?,
    alignmentScore: Float?,
    opacity: Float,
    mirrored: Boolean,
    modifier: Modifier = Modifier
) {
    if (template == null) return
    val path = remember(template.id) { PathParser().parsePathString(template.svgPathData).toPath() }
    val color = when {
        alignmentScore == null || alignmentScore < 0.60f -> Color.White.copy(alpha = opacity)
        alignmentScore <= 0.82f -> Color(0xFFFFC107).copy(alpha = (opacity + 0.18f).coerceAtMost(1f))
        else -> Color(0xFF00E676).copy(alpha = (opacity + 0.25f).coerceAtMost(1f))
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val boxH = (size.height * 0.56f).coerceAtMost(size.width * 1.2f)
        val boxW = boxH * 0.62f
        val left = (size.width - boxW) / 2f
        val top = (size.height - boxH) * 0.42f
        val unitScale = (boxW / 100f).coerceAtMost(boxH / 100f)
        withTransform({
            translate(left + boxW / 2f, top)
            if (mirrored) scale(-1f, 1f, Offset.Zero)
            scale(unitScale, unitScale, Offset.Zero)
        }) {
            drawPath(path = path, color = color)
            drawPath(path = path, color = color.copy(alpha = 0.95f), style = Stroke(width = 1.2f))
        }
    }
}

@Composable
fun PoseThumbnail(pathData: String, color: Color, modifier: Modifier = Modifier) {
    val path: Path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier = modifier) {
        val s = size.width / 100f
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawPath(path, color = color)
        }
    }
}
