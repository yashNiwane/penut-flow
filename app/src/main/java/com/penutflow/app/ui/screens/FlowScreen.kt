package com.penutflow.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.penutflow.app.data.LanguageInfo
import com.penutflow.app.engine.DictationPhase
import com.penutflow.app.engine.DictationUiState
import com.penutflow.app.ui.components.PenutWaveMark
import com.penutflow.app.ui.components.ReactiveWaveBars
import com.penutflow.app.ui.theme.PenutColors
import kotlinx.coroutines.delay

@Composable
fun FlowScreen(
    activeLanguage: LanguageInfo?,
    overlayRunning: Boolean,
    dictation: DictationUiState,
    onToggleDictation: () -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onOpenLanguages: () -> Unit,
    onCopyText: (String) -> Unit
) {
    val isListening = dictation.phase == DictationPhase.LISTENING
    val isBusy = dictation.phase == DictationPhase.LOADING || dictation.phase == DictationPhase.PROCESSING
    val hasModel = activeLanguage != null

    val infinite = rememberInfiniteTransition(label = "orb_anim")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    val spinDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "spin"
    )
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "ripple"
    )

    val smoothAmp by animateFloatAsState(
        targetValue = if (isListening) dictation.amplitude else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "amp"
    )

    val orbScale by animateFloatAsState(
        targetValue = if (isListening) 1.06f + smoothAmp * 0.08f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "orbScale"
    )

    val orbBg by animateColorAsState(
        targetValue = if (isListening) PenutColors.AccentMuted else PenutColors.Surface,
        animationSpec = tween(260),
        label = "orbBg"
    )

    val overlayBorder by animateColorAsState(
        targetValue = if (overlayRunning) PenutColors.AccentBorder else PenutColors.Hairline,
        animationSpec = tween(240),
        label = "overlayBorder"
    )

    var copiedFlash by remember { mutableStateOf(false) }
    LaunchedEffect(copiedFlash) {
        if (copiedFlash) {
            delay(1400)
            copiedFlash = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Minimal header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PenutWaveMark(size = 24.dp)
                Spacer(modifier = Modifier.size(10.dp))
                Text(text = "Penut Flow", style = MaterialTheme.typography.titleMedium)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(PenutColors.Surface)
                    .border(
                        1.dp,
                        if (hasModel) PenutColors.Hairline else PenutColors.AccentBorder,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable(onClick = onOpenLanguages)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = activeLanguage?.badge ?: "ADD",
                    style = MaterialTheme.typography.labelSmall,
                    color = PenutColors.Accent
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = activeLanguage?.name?.substringBefore(" (") ?: "Language",
                    style = MaterialTheme.typography.labelMedium,
                    color = PenutColors.InkPrimary
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Central animated voice orb with concentric breathing ripples + sweep ring
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(236.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rBase = 68.dp.toPx()

                if (isListening) {
                    // Two staggered expanding sound ripples
                    for (offset in listOf(0f, 0.5f)) {
                        val t = (ripple + offset) % 1f
                        val r = rBase + t * (48.dp.toPx() + 18.dp.toPx() * smoothAmp)
                        val alpha = (1f - t) * (0.28f + 0.35f * smoothAmp)
                        drawCircle(
                            color = PenutColors.Accent.copy(alpha = alpha),
                            radius = r,
                            style = Stroke(width = (1.5f - t * 0.7f).dp.toPx())
                        )
                    }
                    // Soft radial voice glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                PenutColors.Accent.copy(alpha = 0.16f + 0.2f * smoothAmp),
                                Color.Transparent
                            ),
                            radius = rBase + 34.dp.toPx()
                        ),
                        radius = rBase + 34.dp.toPx()
                    )
                } else {
                    drawCircle(
                        color = PenutColors.Hairline.copy(alpha = 0.42f),
                        radius = rBase + 22.dp.toPx(),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(
                        color = PenutColors.Hairline.copy(alpha = 0.65f),
                        radius = rBase + 10.dp.toPx(),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                // Rotating gradient shimmer ring around the orb when listening or processing
                if (isListening || isBusy) {
                    rotate(spinDeg) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color.Transparent,
                                    PenutColors.Accent.copy(alpha = 0.85f),
                                    PenutColors.InkPrimary.copy(alpha = 0.35f),
                                    Color.Transparent
                                )
                            ),
                            radius = rBase * orbScale + 3.dp.toPx(),
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(134.dp)
                    .scale(orbScale)
                    .clip(CircleShape)
                    .background(orbBg)
                    .border(
                        width = if (isListening) 1.5.dp else 1.dp,
                        color = when {
                            isListening -> PenutColors.Accent.copy(alpha = 0.75f)
                            dictation.phase == DictationPhase.ERROR -> PenutColors.Danger
                            else -> PenutColors.Hairline
                        },
                        shape = CircleShape
                    )
                    .clickable {
                        if (hasModel) onToggleDictation() else onOpenLanguages()
                    }
            ) {
                AnimatedContent(
                    targetState = isBusy,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "orbContent"
                ) { busy ->
                    if (busy) {
                        CircularProgressIndicator(
                            color = PenutColors.Accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(34.dp)
                        )
                    } else {
                        ReactiveWaveBars(
                            amplitude = smoothAmp,
                            phase = phase,
                            active = isListening,
                            modifier = Modifier.size(width = 76.dp, height = 46.dp),
                            color = PenutColors.Accent
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val statusChip = when {
            !hasModel -> "No language installed"
            dictation.statusLabel.isNotBlank() -> dictation.statusLabel
            else -> "Tap to test"
        }
        AnimatedContent(
            targetState = statusChip,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically { it / 2 }) togetherWith
                    (fadeOut(tween(140)) + slideOutVertically { -it / 2 })
            },
            label = "statusLabel"
        ) { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    dictation.phase == DictationPhase.ERROR -> PenutColors.Danger
                    isListening || dictation.phase == DictationPhase.DONE -> PenutColors.Accent
                    else -> PenutColors.InkSecondary
                }
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // Overlay service toggle row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(PenutColors.Surface)
                .border(1.dp, overlayBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (overlayRunning) PenutColors.AccentMuted else PenutColors.SurfaceElevated)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = "Overlay",
                    tint = if (overlayRunning) PenutColors.Accent else PenutColors.InkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Floating overlay", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (overlayRunning) "Active on keyboard" else "Paused",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(
                checked = overlayRunning,
                onCheckedChange = onToggleOverlay,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PenutColors.OnAccent,
                    checkedTrackColor = PenutColors.Accent,
                    uncheckedThumbColor = PenutColors.InkSecondary,
                    uncheckedTrackColor = PenutColors.SurfaceElevated,
                    uncheckedBorderColor = PenutColors.Hairline
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.fillMaxWidth().animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))) {
            if (!hasModel) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PenutColors.Surface)
                        .border(1.dp, PenutColors.Hairline, RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenLanguages)
                        .padding(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(PenutColors.AccentMuted)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download",
                            tint = PenutColors.Accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.size(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Download a language", style = MaterialTheme.typography.titleMedium)
                        Text(text = "30 to 38 MB offline packs", style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = PenutColors.InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                val shownText = if (isListening && dictation.liveText.isNotBlank()) {
                    dictation.liveText
                } else {
                    dictation.finalText
                }
                if (shownText.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(PenutColors.Surface)
                            .border(
                                1.dp,
                                if (isListening) PenutColors.AccentBorder else PenutColors.Hairline,
                                RoundedCornerShape(16.dp)
                            )
                            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
                    ) {
                        Text(
                            text = shownText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isListening) PenutColors.InkSecondary else PenutColors.InkPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isListening) {
                            IconButton(onClick = {
                                onCopyText(shownText)
                                copiedFlash = true
                            }) {
                                AnimatedContent(
                                    targetState = copiedFlash,
                                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(120)) },
                                    label = "copyIcon"
                                ) { copied ->
                                    Icon(
                                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = if (copied) PenutColors.Accent else PenutColors.InkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(62.dp))
                }
            }
        }
    }
}

