package com.pocketbrowser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PlanetLight = Color(0xFFB79CFF)
private val PlanetDark = Color(0xFF6D3FF0)

/** The app's mark: a planet with a tilted ring. */
@Composable
fun PlanetLogo(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Canvas(modifier.size(size)) {
        val c = center
        val r = this.size.minDimension * 0.27f
        val ringW = this.size.minDimension * 0.92f
        val ringH = this.size.minDimension * 0.36f
        val stroke = this.size.minDimension * 0.075f
        val ringTopLeft = Offset(c.x - ringW / 2, c.y - ringH / 2)
        val ringSize = Size(ringW, ringH)
        val ring = Brush.linearGradient(listOf(PlanetLight, PlanetDark), Offset.Zero, Offset(this.size.width, this.size.height))
        rotate(-28f, c) {
            // Back half of the ring, behind the planet.
            drawArc(ring, 180f, 180f, false, ringTopLeft, ringSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        drawCircle(
            Brush.linearGradient(listOf(PlanetLight, PlanetDark), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)),
            r, c,
        )
        rotate(-28f, c) {
            // Front half of the ring, over the planet.
            drawArc(ring, 0f, 180f, false, ringTopLeft, ringSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

/** "Pocket Browser" with "Browser" in the accent colour. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, logoSize: Dp = 40.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        PlanetLogo(size = logoSize)
        Spacer(Modifier.width(12.dp))
        Text(
            buildAnnotatedString {
                append("Pocket ")
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) { append("Browser") }
            },
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
