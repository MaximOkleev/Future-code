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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
            with(GlyphGeometry(this, accent)) {
                when (glyph) {
                    FutureGlyph.TARGET -> { circle(12f,12f,9f); circle(12f,12f,5f); circle(12f,12f,1f) }
                    FutureGlyph.ACTIVE -> { line(8f,4f,19f,12f); line(19f,12f,8f,20f); line(8f,20f,8f,4f) }
                    FutureGlyph.SUCCESS -> { circle(12f,12f,9f); line(7.5f,12f,10.5f,15f); line(10.5f,15f,16.5f,8.5f) }
                    FutureGlyph.ALERT -> { line(12f,3f,22f,20f); line(22f,20f,2f,20f); line(2f,20f,12f,3f); line(12f,9f,12f,13.5f); drawCircle(accent, 1f*u,p(12f,17f)) }
                    FutureGlyph.GOAL -> { rect(3f,6f,18f,15f); line(3f,10f,21f,10f); line(7f,6f,7f,3f); line(7f,3f,13f,3f); line(13f,3f,16f,6f) }
                    FutureGlyph.CALENDAR -> calendar()
                }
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
