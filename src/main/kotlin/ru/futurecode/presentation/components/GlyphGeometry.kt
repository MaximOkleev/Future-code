package ru.futurecode.presentation.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal class GlyphGeometry(private val scope: DrawScope, private val accent: Color) {
    val u = minOf(scope.size.width, scope.size.height) / 24f
    private val origin = Offset((scope.size.width - 24f * u) / 2f, (scope.size.height - 24f * u) / 2f)
    val stroke = 1.8f * u

    fun p(x: Float, y: Float) = origin + Offset(x * u, y * u)

    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        scope.drawLine(accent, p(x1, y1), p(x2, y2), strokeWidth = stroke, cap = StrokeCap.Round)
    }

    fun circle(x: Float, y: Float, r: Float) {
        scope.drawCircle(accent, r * u, p(x, y), style = Stroke(stroke))
    }

    fun rect(x: Float, y: Float, w: Float, h: Float) {
        scope.drawRoundRect(accent, p(x, y), Size(w * u, h * u), CornerRadius(2f * u), style = Stroke(stroke))
    }

    fun calendar() {
        rect(3f, 5f, 18f, 16f)
        line(3f, 10f, 21f, 10f)
        line(7f, 3f, 7f, 7f)
        line(17f, 3f, 17f, 7f)
    }
}
