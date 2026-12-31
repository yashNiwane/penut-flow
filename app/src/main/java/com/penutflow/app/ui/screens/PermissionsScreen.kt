package com.penutflow.app.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.penutflow.app.ui.components.PenutWaveMark
import com.penutflow.app.ui.theme.PenutColors
import com.penutflow.app.util.PermissionStatus

@Composable
fun PermissionsScreen(
    status: PermissionStatus,
    onRequestMic: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestBackground: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onContinue: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PenutColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(36.dp))

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(320)) + scaleIn(spring(dampingRatio = 0.7f), initialScale = 0.85f)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(PenutColors.Surface)
                    .border(1.dp, PenutColors.Hairline, RoundedCornerShape(20.dp))
            ) {
                PenutWaveMark(size = 36.dp)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(text = "Penut Flow", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "On-device voice overlay",
            style = MaterialTheme.typography.bodySmall,
            color = PenutColors.InkSecondary
        )

        Spacer(modifier = Modifier.height(28.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StaggerRow(visible, 0) {
                PermissionRowCard(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone",
                    subtitle = "Record voice input",
                    granted = status.microphone,
                    onClick = onRequestMic
                )
            }
            StaggerRow(visible, 1) {
                PermissionRowCard(
                    icon = Icons.Rounded.Layers,
                    title = "Overlay",
                    subtitle = "Float over other apps",
                    granted = status.overlay,
                    onClick = onRequestOverlay
                )
            }
            StaggerRow(visible, 2) {
                PermissionRowCard(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "Background",
                    subtitle = "Stay active without pause",
                    granted = status.background,
                    onClick = onRequestBackground
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                StaggerRow(visible, 3) {
                    PermissionRowCard(
                        icon = Icons.Rounded.NotificationsNone,
                        title = "Notifications",
                        subtitle = "Quick overlay control",
                        granted = status.notifications,
                        onClick = onRequestNotifications
                    )
                }
            }
            StaggerRow(visible, 4) {
                PermissionRowCard(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = "Auto-insert",
                    subtitle = "Keyboard detection & live typing",
                    granted = status.accessibility,
                    onClick = onRequestAccessibility
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val ctaColor by animateColorAsState(
            targetValue = if (status.coreGranted) PenutColors.Accent else PenutColors.SurfaceElevated,
            animationSpec = tween(250),
            label = "ctaBg"
        )
        val ctaInk by animateColorAsState(
            targetValue = if (status.coreGranted) PenutColors.OnAccent else PenutColors.InkPrimary,
            animationSpec = tween(250),
            label = "ctaInk"
        )
        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ctaColor,
                contentColor = ctaInk
            )
        ) {
            Text(
                text = if (status.coreGranted) "Continue" else "Continue anyway",
                style = MaterialTheme.typography.titleMedium,
                color = ctaInk
            )
        }

        if (!status.coreGranted) {
            TextButton(onClick = onContinue) {
                Text(
                    text = "Set up later",
                    style = MaterialTheme.typography.labelMedium,
                    color = PenutColors.InkTertiary
                )
            }
        } else {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StaggerRow(visible: Boolean, index: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260, delayMillis = 55 * index)) +
            slideInVertically(tween(300, delayMillis = 55 * index)) { it / 3 }
    ) {
        content()
    }
}

@Composable
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val border by animateColorAsState(
        targetValue = if (granted) PenutColors.AccentBorder else PenutColors.Hairline,
        animationSpec = tween(220),
        label = "permBorder"
    )
    val iconBg by animateColorAsState(
        targetValue = if (granted) PenutColors.AccentMuted else PenutColors.SurfaceElevated,
        animationSpec = tween(220),
        label = "permBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (granted) PenutColors.Accent else PenutColors.InkPrimary,
        animationSpec = tween(220),
        label = "permTint"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PenutColors.Surface)
            .border(1.dp, border, RoundedCornerShape(16.dp))
            .clickable(enabled = !granted, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconBg)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.size(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        }

        AnimatedContent(
            targetState = granted,
            transitionSpec = {
                (fadeIn(tween(200)) + scaleIn(spring(dampingRatio = Spring.StiffnessLow), initialScale = 0.6f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.7f))
            },
            label = "permBadge"
        ) { isGranted ->
            if (isGranted) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(PenutColors.AccentMuted)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Granted",
                        tint = PenutColors.Accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(PenutColors.SurfaceElevated)
                        .border(1.dp, PenutColors.Hairline, RoundedCornerShape(9.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Allow",
                        style = MaterialTheme.typography.labelMedium,
                        color = PenutColors.InkPrimary
                    )
                }
            }
        }
    }
}
