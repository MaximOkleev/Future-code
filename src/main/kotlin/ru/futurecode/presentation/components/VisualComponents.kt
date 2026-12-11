package ru.futurecode.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal enum class FutureGlyph { TARGET, ACTIVE, SUCCESS, ALERT, GOAL, CALENDAR }

@Composable
@Suppress("FunctionName")
internal fun FutureGlyphTile(glyph: FutureGlyph, accent: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(34.dp).background(accent.copy(alpha = 0.13f), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(21.dp)) {
            val u = minOf(size.width, size.height) / 24f
            val origin = Offset((size.width - 24f * u) / 2f, (size.height - 24f * u) / 2f)
            val stroke = 1.8f * u
            fun p(x: Float, y: Float) = origin + Offset(x * u, y * u)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                drawLine(accent, p(x1, y1), p(x2, y2), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            fun circle(x: Float, y: Float, r: Float) {
                drawCircle(accent, r * u, p(x, y), style = Stroke(stroke))
            }
            fun rect(x: Float, y: Float, w: Float, h: Float) {
                drawRoundRect(accent, p(x, y), Size(w * u, h * u), CornerRadius(2f * u), style = Stroke(stroke))
            }
            when (glyph) {
                FutureGlyph.TARGET -> { circle(12f,12f,9f); circle(12f,12f,5f); circle(12f,12f,1f) }
                FutureGlyph.ACTIVE -> { line(8f,4f,19f,12f); line(19f,12f,8f,20f); line(8f,20f,8f,4f) }
                FutureGlyph.SUCCESS -> { circle(12f,12f,9f); line(7.5f,12f,10.5f,15f); line(10.5f,15f,16.5f,8.5f) }
                FutureGlyph.ALERT -> { line(12f,3f,22f,20f); line(22f,20f,2f,20f); line(2f,20f,12f,3f); line(12f,9f,12f,13.5f); drawCircle(accent, 1f*u,p(12f,17f)) }
                FutureGlyph.GOAL -> { rect(3f,6f,18f,15f); line(3f,10f,21f,10f); line(7f,6f,7f,3f); line(7f,3f,13f,3f); line(13f,3f,16f,6f) }
                FutureGlyph.CALENDAR -> { rect(3f,5f,18f,16f); line(3f,10f,21f,10f); line(7f,3f,7f,7f); line(17f,3f,17f,7f) }
            }
        }
    }
}

@Composable
@Suppress("FunctionName")
internal fun FutureProgressTrack(percentage: Int, accent: Color, modifier: Modifier = Modifier) {
    val fraction = percentage.coerceIn(0, 100) / 100f
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(track)
        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) }) {
        if (fraction > 0f) {
            Box(Modifier.fillMaxWidth(fraction).height(7.dp).clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.78f), accent))))
        }
    }
}
