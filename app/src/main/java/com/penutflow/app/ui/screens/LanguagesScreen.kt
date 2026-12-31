package com.penutflow.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.penutflow.app.data.DownloadState
import com.penutflow.app.data.LanguageCatalog
import com.penutflow.app.data.ModelPack
import com.penutflow.app.ui.components.CodeBadge
import com.penutflow.app.ui.theme.PenutColors
import java.util.Locale

@Composable
fun LanguagesScreen(
    installedIds: Set<String>,
    downloads: Map<String, DownloadState>,
    errors: Map<String, String>,
    activePackId: String?,
    activeLangCode: String?,
    onDownload: (ModelPack) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    onSelectLanguage: (packId: String, langCode: String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ModelPack?>(null) }

    val filtered = remember(query) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            LanguageCatalog.packs
        } else {
            LanguageCatalog.packs.filter { pack ->
                pack.title.lowercase(Locale.ROOT).contains(q) ||
                    pack.languages.any {
                        it.name.lowercase(Locale.ROOT).contains(q) ||
                            it.nativeName.lowercase(Locale.ROOT).contains(q) ||
                            it.code.lowercase(Locale.ROOT).contains(q)
                    }
            }
        }
    }

    val installedPacks = remember(filtered, installedIds) {
        filtered.filter { installedIds.contains(it.id) }
    }
    val availablePacks = remember(filtered, installedIds) {
        filtered.filterNot { installedIds.contains(it.id) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "Languages", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "${installedIds.size} installed",
                style = MaterialTheme.typography.labelMedium,
                color = if (installedIds.isNotEmpty()) PenutColors.Accent else PenutColors.InkSecondary
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Minimal search bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PenutColors.Surface)
                .border(1.dp, PenutColors.Hairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = PenutColors.InkSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.size(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PenutColors.InkTertiary
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = PenutColors.InkPrimary),
                    cursorBrush = SolidColor(PenutColors.Accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = PenutColors.InkSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { query = "" }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            if (installedPacks.isNotEmpty()) {
                item(key = "hdr_installed") {
                    Text(
                        text = "Installed",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                    )
                }
                items(installedPacks, key = { "inst_${it.id}" }) { pack ->
                    Box(modifier = Modifier.animateItem()) {
                        InstalledPackCard(
                            pack = pack,
                            activeLangCode = if (activePackId == pack.id) activeLangCode else null,
                            onSelectLanguage = { code -> onSelectLanguage(pack.id, code) },
                            onDeleteClick = { pendingDelete = pack }
                        )
                    }
                }
            }

            if (availablePacks.isNotEmpty()) {
                item(key = "hdr_available") {
                    Text(
                        text = "Available",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = if (installedPacks.isNotEmpty()) 10.dp else 2.dp, bottom = 2.dp)
                    )
                }
                items(availablePacks, key = { "avail_${it.id}" }) { pack ->
                    Box(modifier = Modifier.animateItem()) {
                        AvailablePackCard(
                            pack = pack,
                            downloadState = downloads[pack.id],
                            error = errors[pack.id],
                            onDownload = { onDownload(pack) },
                            onCancel = { onCancel(pack.id) }
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { pack ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = PenutColors.SurfaceElevated,
            titleContentColor = PenutColors.InkPrimary,
            textContentColor = PenutColors.InkSecondary,
            title = { Text("Remove pack") },
            text = { Text(pack.title) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(pack.id)
                    pendingDelete = null
                }) {
                    Text("Remove", color = PenutColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = PenutColors.InkSecondary)
                }
            }
        )
    }
}

@Composable
private fun InstalledPackCard(
    pack: ModelPack,
    activeLangCode: String?,
    onSelectLanguage: (String) -> Unit,
    onDeleteClick: () -> Unit
) {
    val isActivePack = activeLangCode != null
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PenutColors.Surface)
            .border(
                1.dp,
                if (isActivePack) PenutColors.AccentBorder else PenutColors.Hairline,
                RoundedCornerShape(16.dp)
            )
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CodeBadge(
                code = pack.languages.first().badge,
                highlighted = isActivePack
            )
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pack.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = String.format(Locale.US, "%.1f MB", pack.sizeMb),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove",
                    tint = PenutColors.InkSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            pack.languages.forEach { lang ->
                val selected = activeLangCode?.equals(lang.code, ignoreCase = true) == true
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) PenutColors.AccentMuted else PenutColors.SurfaceElevated)
                        .border(
                            1.dp,
                            if (selected) PenutColors.Accent else PenutColors.Hairline,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { onSelectLanguage(lang.code) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = PenutColors.Accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                    }
                    Text(
                        text = lang.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) PenutColors.Accent else PenutColors.InkPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun AvailablePackCard(
    pack: ModelPack,
    downloadState: DownloadState?,
    error: String?,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    val isDownloading = downloadState != null
    val hasError = error != null && !isDownloading

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PenutColors.Surface)
            .border(
                1.dp,
                if (hasError) PenutColors.Danger.copy(alpha = 0.5f) else PenutColors.Hairline,
                RoundedCornerShape(16.dp)
            )
            .clickable(enabled = !isDownloading, onClick = onDownload)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        CodeBadge(code = pack.languages.first().badge)
        Spacer(modifier = Modifier.size(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pack.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = when {
                isDownloading -> {
                    val pct = (downloadState!!.progress * 100).toInt()
                    if (downloadState.progress > 0f) "$pct%" else downloadState.phase
                }
                hasError -> "Retry download"
                else -> String.format(Locale.US, "%.1f MB", pack.sizeMb)
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    hasError -> PenutColors.Danger
                    isDownloading -> PenutColors.Accent
                    else -> PenutColors.InkSecondary
                }
            )
        }

        Spacer(modifier = Modifier.size(8.dp))

        if (isDownloading) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel)
            ) {
                if (downloadState!!.progress > 0.01f) {
                    CircularProgressIndicator(
                        progress = { downloadState.progress },
                        color = PenutColors.Accent,
                        trackColor = PenutColors.SurfaceElevated,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(34.dp)
                    )
                } else {
                    CircularProgressIndicator(
                        color = PenutColors.Accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel",
                    tint = PenutColors.InkPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (hasError) PenutColors.DangerMuted else PenutColors.SurfaceElevated)
                    .border(
                        1.dp,
                        if (hasError) PenutColors.Danger.copy(alpha = 0.5f) else PenutColors.Hairline,
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = if (hasError) Icons.Rounded.Refresh else Icons.Rounded.Download,
                    contentDescription = if (hasError) "Retry" else "Download",
                    tint = if (hasError) PenutColors.Danger else PenutColors.InkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
