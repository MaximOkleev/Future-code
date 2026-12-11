package ru.futurecode.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

internal enum class UtilityGlyph { THEME, BELL, EXPORT, BACKUP, FOLDER, OPEN, CALENDAR, CHECK, CLOSE }

@Composable
@Suppress("FunctionName")
internal fun UtilityGlyphTile(glyph: UtilityGlyph, accent: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(38.dp).background(accent.copy(alpha = 0.13f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        UtilityGlyphIcon(glyph, accent, Modifier.size(22.dp))
    }
}

@Composable
@Suppress("FunctionName")
internal fun UtilityGlyphIcon(glyph: UtilityGlyph, accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(20.dp)) {
        with(GlyphGeometry(this, accent)) {
            when (glyph) {
                UtilityGlyph.THEME -> {
                    circle(12f, 12f, 4f)
                    line(12f, 2f, 12f, 5f); line(12f, 19f, 12f, 22f)
                    line(2f, 12f, 5f, 12f); line(19f, 12f, 22f, 12f)
                    line(5f, 5f, 7f, 7f); line(17f, 17f, 19f, 19f)
                    line(5f, 19f, 7f, 17f); line(17f, 7f, 19f, 5f)
                }
                UtilityGlyph.BELL -> {
                    drawArc(accent, 180f, 180f, false, p(6f, 3f), Size(12f * u, 12f * u), style = Stroke(stroke))
                    line(6f, 9f, 6f, 15f); line(18f, 9f, 18f, 15f)
                    line(6f, 15f, 3f, 18f); line(18f, 15f, 21f, 18f)
                    line(3f, 18f, 21f, 18f); line(10f, 21f, 14f, 21f)
                }
                UtilityGlyph.EXPORT -> {
                    rect(4f, 3f, 16f, 18f)
                    line(12f, 6f, 12f, 15f); line(8f, 11f, 12f, 15f); line(16f, 11f, 12f, 15f)
                    line(8f, 18f, 16f, 18f)
                }
                UtilityGlyph.BACKUP -> {
                    drawOval(accent, p(4f, 3f), Size(16f * u, 6f * u), style = Stroke(stroke))
                    line(4f, 6f, 4f, 18f); line(20f, 6f, 20f, 18f)
                    drawArc(accent, 0f, 180f, false, p(4f, 9f), Size(16f * u, 6f * u), style = Stroke(stroke))
                    drawArc(accent, 0f, 180f, false, p(4f, 15f), Size(16f * u, 6f * u), style = Stroke(stroke))
                }
                UtilityGlyph.FOLDER -> {
                    line(3f, 5f, 9f, 5f); line(9f, 5f, 12f, 8f); line(12f, 8f, 21f, 8f)
                    line(21f, 8f, 21f, 20f); line(21f, 20f, 3f, 20f); line(3f, 20f, 3f, 5f)
                }
                UtilityGlyph.OPEN -> {
                    line(13f, 3f, 21f, 3f); line(21f, 3f, 21f, 11f); line(21f, 3f, 11f, 13f)
                    line(10f, 5f, 4f, 5f); line(4f, 5f, 4f, 20f); line(4f, 20f, 19f, 20f); line(19f, 20f, 19f, 14f)
                }
                UtilityGlyph.CALENDAR -> calendar()
                UtilityGlyph.CHECK -> { circle(12f, 12f, 9f); line(7f, 12f, 10f, 15f); line(10f, 15f, 17f, 8f) }
                UtilityGlyph.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            }
        }
    }
}
