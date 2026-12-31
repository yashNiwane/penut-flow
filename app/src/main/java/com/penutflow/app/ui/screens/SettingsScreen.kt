package com.penutflow.app.ui.screens

import android.os.Build
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Segment
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.penutflow.app.BuildConfig
import com.penutflow.app.data.HistoryItem
import com.penutflow.app.data.InsertMode
import com.penutflow.app.data.OverlayMode
import com.penutflow.app.ui.components.SegmentedChoiceRow
import com.penutflow.app.ui.theme.PenutColors
import com.penutflow.app.util.PermissionStatus

@Composable
fun SettingsScreen(
    permissions: PermissionStatus,
    beamWidth: Int,
    useParagraphs: Boolean,
    hapticsEnabled: Boolean,
    insertMode: InsertMode,
    overlayMode: OverlayMode,
    hasCustomOverlayPos: Boolean,
    history: List<HistoryItem>,
    onRequestMic: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestBackground: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onSetBeamWidth: (Int) -> Unit,
    onSetUseParagraphs: (Boolean) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetInsertMode: (InsertMode) -> Unit,
    onSetOverlayMode: (OverlayMode) -> Unit,
    onResetOverlayPosition: () -> Unit,
    onCopyHistory: (String) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .animateContentSize()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "Settings", style = MaterialTheme.typography.headlineSmall)

        SectionGroup(title = "Permissions") {
            PermSettingRow(Icons.Rounded.Mic, "Microphone", permissions.microphone, onRequestMic)
            RowDivider()
            PermSettingRow(Icons.Rounded.Layers, "Overlay", permissions.overlay, onRequestOverlay)
            RowDivider()
            PermSettingRow(Icons.Rounded.BatteryChargingFull, "Background", permissions.background, onRequestBackground)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                RowDivider()
                PermSettingRow(Icons.Rounded.NotificationsNone, "Notifications", permissions.notifications, onRequestNotifications)
            }
            RowDivider()
            PermSettingRow(Icons.Rounded.AccessibilityNew, "Auto-insert", permissions.accessibility, onRequestAccessibility)
        }

        SectionGroup(title = "Overlay") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Keyboard,
                    contentDescription = null,
                    tint = PenutColors.InkSecondary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.size(12.dp))
                Text(
                    text = "Show",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                SegmentedChoiceRow(
                    options = listOf("Keyboard", "Always"),
                    selectedIndex = if (overlayMode == OverlayMode.KEYBOARD) 0 else 1,
                    onSelect = { idx -> onSetOverlayMode(if (idx == 0) OverlayMode.KEYBOARD else OverlayMode.ALWAYS) }
                )
            }
            if (overlayMode == OverlayMode.KEYBOARD && !permissions.accessibility) {
                RowDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRequestAccessibility)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Enable Auto-insert for keyboard detection",
                        style = MaterialTheme.typography.bodySmall,
                        color = PenutColors.Accent,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = PenutColors.Accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            RowDivider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = PenutColors.InkSecondary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.size(12.dp))
                Text(
                    text = "Output",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                SegmentedChoiceRow(
                    options = listOf("Auto", "Copy"),
                    selectedIndex = if (insertMode == InsertMode.AUTO) 0 else 1,
                    onSelect = { idx -> onSetInsertMode(if (idx == 0) InsertMode.AUTO else InsertMode.COPY) }
                )
            }
            if (hasCustomOverlayPos) {
                RowDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onResetOverlayPosition)
                        .padding(horizontal = 14.dp, vertical = 13.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = PenutColors.InkSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    Text(
                        text = "Reset pill position",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = PenutColors.InkTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            RowDivider()
            ToggleSettingRow(
                icon = Icons.Rounded.Vibration,
                title = "Haptics",
                checked = hapticsEnabled,
                onCheckedChange = onSetHaptics
            )
        }

        SectionGroup(title = "Recognition") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = PenutColors.InkSecondary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.size(12.dp))
                Text(
                    text = "Accuracy",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                SegmentedChoiceRow(
                    options = listOf("Fast", "Best"),
                    selectedIndex = if (beamWidth <= 1) 0 else 1,
                    onSelect = { idx -> onSetBeamWidth(if (idx == 0) 1 else 4) }
                )
            }
            RowDivider()
            ToggleSettingRow(
                icon = Icons.AutoMirrored.Rounded.Segment,
                title = "Paragraphs",
                checked = useParagraphs,
                onCheckedChange = onSetUseParagraphs
            )
        }

        if (history.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Recent", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelMedium,
                        color = PenutColors.Danger,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onClearHistory)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PenutColors.Surface)
                        .border(1.dp, PenutColors.Hairline, RoundedCornerShape(16.dp))
                ) {
                    history.take(8).forEachIndexed { idx, item ->
                        if (idx > 0) RowDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.langBadge.isNotBlank()) {
                                    Text(
                                        text = item.langBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PenutColors.InkTertiary
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onCopyHistory(item.text) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = PenutColors.InkSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteHistory(item.id) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete",
                                    tint = PenutColors.InkTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = "Penut Flow ${BuildConfig.VERSION_NAME}  ·  TinyASR Apache-2.0",
            style = MaterialTheme.typography.labelSmall,
            color = PenutColors.InkTertiary,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 6.dp)
        )
    }
}

@Composable
private fun SectionGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.labelMedium)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(PenutColors.Surface)
                .border(1.dp, PenutColors.Hairline, RoundedCornerShape(16.dp))
        ) {
            content()
        }
    }
}

@Composable
private fun PermSettingRow(
    icon: ImageVector,
    title: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (granted) PenutColors.Accent else PenutColors.InkSecondary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.size(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        if (granted) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(PenutColors.AccentMuted)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Granted",
                    tint = PenutColors.Accent,
                    modifier = Modifier.size(13.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open",
                tint = PenutColors.InkSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun ToggleSettingRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = PenutColors.InkSecondary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.size(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PenutColors.OnAccent,
                checkedTrackColor = PenutColors.Accent,
                uncheckedThumbColor = PenutColors.InkSecondary,
                uncheckedTrackColor = PenutColors.SurfaceElevated,
                uncheckedBorderColor = PenutColors.Hairline
            )
        )
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = PenutColors.Hairline,
        modifier = Modifier.padding(horizontal = 14.dp)
    )
}
