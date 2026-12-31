package com.penutflow.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.penutflow.app.ui.theme.PenutColors
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun PenutWaveMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    barColor: Color = PenutColors.InkPrimary,
    accentColor: Color = PenutColors.Accent
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.145f
        val radius = CornerRadius(barW / 2f, barW / 2f)
        val cx = w / 2f
        val gap = w * 0.255f

        val sideH = h * 0.40f
        val midH = h * 0.72f

        drawRoundRect(
            color = barColor,
            topLeft = Offset(cx - gap - barW / 2f, (h - sideH) / 2f),
            size = Size(barW, sideH),
            cornerRadius = radius
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(cx - barW / 2f, (h - midH) / 2f),
            size = Size(barW, midH),
            cornerRadius = radius
        )
        drawRoundRect(
            color = barColor,
            topLeft = Offset(cx + gap - barW / 2f, (h - sideH) / 2f),
            size = Size(barW, sideH),
            cornerRadius = radius
        )
    }
}

@Composable
fun ReactiveWaveBars(
    amplitude: Float,
    phase: Float,
    active: Boolean,
    modifier: Modifier = Modifier,
    color: Color = PenutColors.Accent
) {
    Canvas(modifier = modifier) {
        val count = 5
        val barW = 4.dp.toPx()
        val gap = 9.dp.toPx()
        val totalW = count * barW + (count - 1) * gap
        val startX = (size.width - totalW) / 2f
        val cy = size.height / 2f
        val radius = CornerRadius(barW / 2f, barW / 2f)

        for (i in 0 until count) {
            val offsetIdx = i - 2
            val weight = when (abs(offsetIdx)) {
                0 -> 1f
                1 -> 0.76f
                else -> 0.50f
            }
            val barH = if (active) {
                val idleWave = 0.25f + 0.55f * abs(sin(phase * 5.2f + offsetIdx * 0.85f))
                (size.height * 0.16f) + (size.height * 0.78f * weight * maxOf(0.16f, amplitude * 1.1f + 0.18f * idleWave))
            } else {
                size.height * (0.24f + 0.30f * weight)
            }.coerceAtMost(size.height)

            drawRoundRect(
                color = if (i == 2 || active) color else PenutColors.InkPrimary,
                topLeft = Offset(startX + i * (barW + gap), cy - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = radius
            )
        }
    }
}

@Composable
fun CodeBadge(
    code: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg = if (highlighted) PenutColors.AccentMuted else PenutColors.SurfaceElevated
    val border = if (highlighted) PenutColors.AccentBorder else PenutColors.Hairline
    val fg = if (highlighted) PenutColors.Accent else PenutColors.InkPrimary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 38.dp, height = 38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(11.dp))
    ) {
        Text(
            text = code.uppercase().take(3),
            style = MaterialTheme.typography.labelSmall,
            color = fg
        )
    }
}

@Composable
fun SegmentedChoiceRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PenutColors.Background)
            .border(1.dp, PenutColors.Hairline, RoundedCornerShape(10.dp))
            .padding(3.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (selected) PenutColors.SurfaceElevated else Color.Transparent)
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) PenutColors.Hairline else Color.Transparent,
                        shape = RoundedCornerShape(7.dp)
                    )
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) PenutColors.InkPrimary else PenutColors.InkSecondary
                )
            }
        }
    }
}
