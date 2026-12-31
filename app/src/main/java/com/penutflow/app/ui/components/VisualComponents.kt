package com.penutflow.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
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
        val count = 7
        val barW = 3.8.dp.toPx()
        val gap = 7.2.dp.toPx()
        val totalW = count * barW + (count - 1) * gap
        val startX = (size.width - totalW) / 2f
        val cy = size.height / 2f
        val radius = CornerRadius(barW / 2f, barW / 2f)

        for (i in 0 until count) {
            val offsetIdx = i - 3
            val weight = when (abs(offsetIdx)) {
                0 -> 1f
                1 -> 0.84f
                2 -> 0.62f
                else -> 0.40f
            }
            val barH = if (active) {
                val idleWave = 0.28f + 0.62f * abs(sin(phase * 4.8f + offsetIdx * 0.75f))
                (size.height * 0.14f) + (size.height * 0.82f * weight * maxOf(0.16f, amplitude * 1.05f + 0.20f * idleWave))
            } else {
                val breathe = 0.5f + 0.5f * sin(phase + offsetIdx * 0.7f)
                size.height * (0.20f + 0.28f * weight + 0.06f * breathe)
            }.coerceAtMost(size.height)

            val barColor = when {
                active && abs(offsetIdx) <= 1 -> color
                active -> PenutColors.InkPrimary.copy(alpha = 0.85f)
                offsetIdx == 0 -> color
                else -> PenutColors.InkPrimary
            }

            drawRoundRect(
                color = barColor,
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
    val bg by animateColorAsState(if (highlighted) PenutColors.AccentMuted else PenutColors.SurfaceElevated, tween(200), label = "badgeBg")
    val border by animateColorAsState(if (highlighted) PenutColors.AccentBorder else PenutColors.Hairline, tween(200), label = "badgeBorder")
    val fg by animateColorAsState(if (highlighted) PenutColors.Accent else PenutColors.InkPrimary, tween(200), label = "badgeFg")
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
            val bg by animateColorAsState(if (selected) PenutColors.SurfaceElevated else Color.Transparent, tween(180), label = "segBg")
            val fg by animateColorAsState(if (selected) PenutColors.InkPrimary else PenutColors.InkSecondary, tween(180), label = "segFg")
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(bg)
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
                    color = fg
                )
            }
        }
    }
}
