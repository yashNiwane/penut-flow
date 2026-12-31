package com.penutflow.app.ui.screens

import android.os.Build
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
            PermissionRowCard(
                icon = Icons.Rounded.Mic,
                title = "Microphone",
                subtitle = "Record voice input",
                granted = status.microphone,
                onClick = onRequestMic
            )
            PermissionRowCard(
                icon = Icons.Rounded.Layers,
                title = "Overlay",
                subtitle = "Float over other apps",
                granted = status.overlay,
                onClick = onRequestOverlay
            )
            PermissionRowCard(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Background",
                subtitle = "Stay active without pause",
                granted = status.background,
                onClick = onRequestBackground
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionRowCard(
                    icon = Icons.Rounded.NotificationsNone,
                    title = "Notifications",
                    subtitle = "Quick overlay control",
                    granted = status.notifications,
                    onClick = onRequestNotifications
                )
            }
            PermissionRowCard(
                icon = Icons.Rounded.AccessibilityNew,
                title = "Auto-insert",
                subtitle = "Optional direct typing",
                granted = status.accessibility,
                onClick = onRequestAccessibility
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (status.coreGranted) PenutColors.Accent else PenutColors.SurfaceElevated,
                contentColor = if (status.coreGranted) PenutColors.OnAccent else PenutColors.InkPrimary
            )
        ) {
            Text(
                text = if (status.coreGranted) "Continue" else "Continue anyway",
                style = MaterialTheme.typography.titleMedium,
                color = if (status.coreGranted) PenutColors.OnAccent else PenutColors.InkPrimary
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
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PenutColors.Surface)
            .border(
                width = 1.dp,
                color = if (granted) PenutColors.AccentBorder else PenutColors.Hairline,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(enabled = !granted, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (granted) PenutColors.AccentMuted else PenutColors.SurfaceElevated)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (granted) PenutColors.Accent else PenutColors.InkPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.size(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        }

        if (granted) {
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
