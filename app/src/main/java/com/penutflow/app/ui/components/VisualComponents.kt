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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.penutflow.app.ui.theme.PenutColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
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

private data class MinimalWaveSpec(
    val color: Color,
    val freq: Float,
    val speed: Float,
    val ampWeight: Float,
    val boost: Float,
    val phaseOffset: Float,
    val strokeDp: Float,
    val baseAlpha: Float,
    val ampAlphaBoost: Float,
    val useLowBand: Boolean
)

private val MinimalWaves = listOf(
    MinimalWaveSpec(Color(0xFF8A8A98), 1.65f, -1.15f, 0.72f, 0.80f, 2.15f, 1.2f, 0.24f, 0.26f, true),
    MinimalWaveSpec(Color(0xFFF4F4F6), 2.10f, 1.48f, 0.90f, 0.92f, 0.75f, 1.4f, 0.38f, 0.36f, false),
    MinimalWaveSpec(Color(0xFFD4A373), 1.45f, 1.05f, 1.00f, 0.96f, 0.00f, 1.8f, 0.66f, 0.34f, false)
)

/**
 * Minimal matte obsidian voice orb inspired by Magic UI's Border Beam and hairline Ripple.
 * Matches OverlayPillView's restrained warm-sand & ivory palette with zero gloss.
 */
@Composable
fun SiriWaveOrb(
    amplitude: Float,
    isListening: Boolean,
    isBusy: Boolean,
    isError: Boolean,
    hasModel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var timeSec by remember { mutableFloatStateOf(0f) }
    var wavePhase by remember { mutableFloatStateOf(0f) }
    var envMain by remember { mutableFloatStateOf(0f) }
    var envLow by remember { mutableFloatStateOf(0f) }

    val currentAmp by rememberUpdatedState(amplitude)
    val currentListening by rememberUpdatedState(isListening)

    LaunchedEffect(Unit) {
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 0.016f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNs = ns
                timeSec += dt
                val listening = currentListening
                val ampTarget = if (listening) currentAmp.coerceIn(0f, 1f) else 0f
                envMain += (ampTarget - envMain) * (1f - exp(-(if (ampTarget > envMain) 24f else 7.5f) * dt))
                envLow += (ampTarget - envLow) * (1f - exp(-(if (ampTarget > envLow) 11f else 4.5f) * dt))
                wavePhase += dt * (if (listening) 2.6f + envMain * 3.4f else 1.1f)
            }
        }
    }

    val samples = 38
    val sampleX = remember { FloatArray(samples + 1) }
    val sampleY = remember { FloatArray(samples + 1) }
    val paths = remember { List(MinimalWaves.size) { Path() } }

    val orbScale = 1f + (if (isListening) 0.03f + envLow * 0.05f else 0f)
    val borderColor = when {
        isError -> PenutColors.Danger
        else -> Color(0xFF2E2E36)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(214.dp)
    ) {
        // Magic UI hairline Ripple rings + rotating dual Border Beam
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rBase = 62.dp.toPx() * orbScale

            if (isListening) {
                for (i in 0..1) {
                    val t = (timeSec * 0.52f + i * 0.5f) % 1f
                    val r = rBase + t * (36.dp.toPx() + 12.dp.toPx() * envLow)
                    val a = (1f - t) * (0.24f + 0.24f * envMain)
                    drawCircle(
                        color = PenutColors.Accent.copy(alpha = a),
                        radius = r,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            } else {
                drawCircle(
                    color = PenutColors.Hairline.copy(alpha = 0.38f),
                    radius = 62.dp.toPx() + 24.dp.toPx(),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = PenutColors.Hairline.copy(alpha = 0.62f),
                    radius = 62.dp.toPx() + 11.dp.toPx(),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            if (hasModel && !isError) {
                val spinDeg = (timeSec * (if (isBusy) 220f else if (isListening) 105f + envMain * 75f else 48f)) % 360f
                val beamAlpha = if (isListening) 0.85f + 0.15f * envMain else if (isBusy) 0.85f else 0.40f
                rotate(spinDeg) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.74f to Color.Transparent,
                            0.90f to PenutColors.Accent.copy(alpha = beamAlpha * 0.85f),
                            0.98f to Color(0xFFFAF6F0).copy(alpha = beamAlpha),
                            1.00f to Color.Transparent
                        ),
                        radius = rBase,
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                if (isListening) {
                    rotate((spinDeg + 180f) % 360f) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                0.00f to Color.Transparent,
                                0.82f to Color.Transparent,
                                0.96f to PenutColors.InkPrimary.copy(alpha = 0.55f + 0.25f * envMain),
                                1.00f to Color.Transparent
                            ),
                            radius = rBase,
                            style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }

        // Matte obsidian circle (zero gloss)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(124.dp)
                .scale(orbScale)
                .clip(CircleShape)
                .background(PenutColors.Surface)
                .border(1.dp, borderColor, CircleShape)
                .clickable(onClick = onClick)
        ) {
            when {
                isBusy -> {
                    Canvas(modifier = Modifier.size(34.dp)) {
                        val r = 13.dp.toPx()
                        drawCircle(
                            color = Color.White.copy(alpha = 0.16f),
                            radius = r,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        rotate((timeSec * 285f) % 360f) {
                            drawArc(
                                color = PenutColors.Accent,
                                startAngle = 0f,
                                sweepAngle = 110f,
                                useCenter = false,
                                topLeft = Offset(center.x - r, center.y - r),
                                size = Size(r * 2f, r * 2f),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                isListening -> {
                    Canvas(modifier = Modifier.size(width = 86.dp, height = 48.dp)) {
                        val w = size.width
                        val cy = size.height / 2f
                        val maxHalfAmp = size.height * 0.44f
                        val breath = 0.5f + 0.5f * sin(timeSec * 2.4f)
                        val quietFloor = 0.14f + 0.05f * breath

                        MinimalWaves.forEachIndexed { k, spec ->
                            val band = if (spec.useLowBand) envLow else envMain
                            val energy = (quietFloor + band * spec.boost).coerceIn(0.08f, 1.0f)
                            val ampPx = maxHalfAmp * spec.ampWeight * energy
                            val pA = wavePhase * spec.speed + spec.phaseOffset
                            val pB = -wavePhase * (spec.speed * 0.65f) + spec.phaseOffset * 1.4f

                            for (i in 0..samples) {
                                val u = i.toFloat() / samples
                                val s = sin(u * PI).toFloat()
                                val env = s * s * (0.35f + 0.65f * s)
                                val theta = u * (2f * PI.toFloat())
                                sampleX[i] = u * w
                                sampleY[i] = cy + env * ampPx * (
                                    0.72f * sin(theta * spec.freq + pA) +
                                        0.28f * sin(theta * (spec.freq * 1.85f) + pB)
                                    )
                            }

                            val path = paths[k].apply { reset() }
                            path.moveTo(sampleX[0], sampleY[0])
                            for (i in 1 until samples) {
                                val mx = (sampleX[i] + sampleX[i + 1]) * 0.5f
                                val my = (sampleY[i] + sampleY[i + 1]) * 0.5f
                                path.quadraticTo(sampleX[i], sampleY[i], mx, my)
                            }
                            path.lineTo(sampleX[samples], sampleY[samples])

                            val alpha = (spec.baseAlpha + band * spec.ampAlphaBoost).coerceIn(0f, 1f)
                            drawPath(
                                path = path,
                                color = spec.color.copy(alpha = alpha),
                                style = Stroke(
                                    width = spec.strokeDp.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }

                else -> {
                    val breathe = 0.5f + 0.5f * sin(timeSec * 2.0f)
                    Canvas(modifier = Modifier.size(width = 40.dp, height = 38.dp)) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val barW = 4.2.dp.toPx()
                        val gap = 10.dp.toPx()
                        val cr = CornerRadius(barW / 2f, barW / 2f)
                        val sideH = (13f + 2.5f * breathe).dp.toPx()
                        val midH = (25f + 4f * breathe).dp.toPx()
                        val sideColor = if (hasModel) PenutColors.InkPrimary else PenutColors.InkTertiary
                        val midColor = if (hasModel) PenutColors.Accent else PenutColors.InkSecondary
                        drawRoundRect(sideColor, Offset(cx - gap - barW / 2f, cy - sideH / 2f), Size(barW, sideH), cr)
                        drawRoundRect(midColor, Offset(cx - barW / 2f, cy - midH / 2f), Size(barW, midH), cr)
                        drawRoundRect(sideColor, Offset(cx + gap - barW / 2f, cy - sideH / 2f), Size(barW, sideH), cr)
                    }
                }
            }
        }
    }
}
