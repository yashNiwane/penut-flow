package com.penutflow.app

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.penutflow.app.data.LanguageCatalog
import com.penutflow.app.service.OverlayService
import com.penutflow.app.ui.screens.FlowScreen
import com.penutflow.app.ui.screens.LanguagesScreen
import com.penutflow.app.ui.screens.PermissionsScreen
import com.penutflow.app.ui.screens.SettingsScreen
import com.penutflow.app.ui.theme.PenutColors
import com.penutflow.app.ui.theme.PenutFlowTheme
import com.penutflow.app.util.PermissionHelper

private enum class AppTab(val label: String, val icon: ImageVector) {
    FLOW("Flow", Icons.Rounded.GraphicEq),
    LANGUAGES("Languages", Icons.Rounded.Translate),
    SETTINGS("Settings", Icons.Rounded.Tune)
}

class MainActivity : ComponentActivity() {
    private var requestedTab: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        requestedTab = intent?.getStringExtra(OverlayService.EXTRA_OPEN_TAB)

        val app = application as PenutFlowApp
        setContent {
            PenutFlowTheme {
                PenutFlowRoot(
                    app = app,
                    initialTabExtra = requestedTab,
                    onConsumeTabExtra = { requestedTab = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTab = intent.getStringExtra(OverlayService.EXTRA_OPEN_TAB)
    }
}

@Composable
private fun PenutFlowRoot(
    app: PenutFlowApp,
    initialTabExtra: String?,
    onConsumeTabExtra: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val onboardingDone by app.prefs.onboardingDone.collectAsState()
    val activePackId by app.prefs.activePackId.collectAsState()
    val activeLangCode by app.prefs.activeLangCode.collectAsState()
    val beamWidth by app.prefs.beamWidth.collectAsState()
    val useParagraphs by app.prefs.useParagraphs.collectAsState()
    val haptics by app.prefs.hapticsEnabled.collectAsState()
    val insertMode by app.prefs.insertMode.collectAsState()
    val overlayMode by app.prefs.overlayMode.collectAsState()
    val hasCustomOverlayPos by app.prefs.hasCustomOverlayPos.collectAsState()
    val history by app.prefs.history.collectAsState()

    val installedIds by app.modelManager.installedPackIds.collectAsState()
    val downloads by app.modelManager.downloads.collectAsState()
    val errors by app.modelManager.errors.collectAsState()
    val dictationState by app.dictation.state.collectAsState()
    val overlayRunning by OverlayService.isRunning.collectAsState()

    var permissions by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    var currentTab by remember { mutableStateOf(AppTab.FLOW) }

    LaunchedEffect(initialTabExtra) {
        when (initialTabExtra) {
            OverlayService.OPEN_LANGUAGES -> {
                currentTab = AppTab.LANGUAGES
                onConsumeTabExtra()
            }
            OverlayService.OPEN_FLOW -> {
                currentTab = AppTab.FLOW
                onConsumeTabExtra()
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = PermissionHelper.checkAll(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissions = PermissionHelper.checkAll(context)
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissions = PermissionHelper.checkAll(context)
    }

    val openOverlaySettings = {
        runCatching { context.startActivity(PermissionHelper.overlayIntent(context)) }
    }
    val openBatterySettings = {
        runCatching { context.startActivity(PermissionHelper.batteryIntent(context)) }
    }
    val openAccessibilitySettings = {
        runCatching { context.startActivity(PermissionHelper.accessibilityIntent()) }
    }
    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val activeLanguage = remember(activePackId, activeLangCode, installedIds) {
        if (activePackId != null && activeLangCode != null && installedIds.contains(activePackId)) {
            LanguageCatalog.findLanguage(activePackId!!, activeLangCode!!)
        } else {
            null
        }
    }

    AnimatedContent(
        targetState = onboardingDone,
        transitionSpec = { fadeIn(tween(280)) togetherWith fadeOut(tween(180)) },
        label = "rootSwitch"
    ) { done ->
        if (!done) {
            PermissionsScreen(
                status = permissions,
                onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                onRequestOverlay = { openOverlaySettings() },
                onRequestBackground = { openBatterySettings() },
                onRequestNotifications = requestNotifications,
                onRequestAccessibility = { openAccessibilitySettings() },
                onContinue = {
                    app.prefs.setOnboardingDone(true)
                    if (installedIds.isEmpty()) {
                        currentTab = AppTab.LANGUAGES
                    }
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PenutColors.Background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 28 }) togetherWith
                                fadeOut(tween(150))
                        },
                        label = "tabSwitch"
                    ) { tab ->
                        when (tab) {
                            AppTab.FLOW -> FlowScreen(
                                activeLanguage = activeLanguage,
                                overlayRunning = overlayRunning,
                                dictation = dictationState,
                                onToggleDictation = {
                                    if (!permissions.microphone) {
                                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        app.dictation.toggleDictation(fromOverlay = false)
                                    }
                                },
                                onToggleOverlay = { enable ->
                                    if (enable) {
                                        val latest = PermissionHelper.checkAll(context)
                                        permissions = latest
                                        when {
                                            !latest.microphone -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            !latest.overlay -> openOverlaySettings()
                                            else -> {
                                                app.prefs.setOverlayDesired(true)
                                                OverlayService.start(context)
                                            }
                                        }
                                    } else {
                                        app.prefs.setOverlayDesired(false)
                                        OverlayService.stop(context)
                                    }
                                },
                                onOpenLanguages = { currentTab = AppTab.LANGUAGES },
                                onCopyText = { app.dictation.copyToClipboard(it) }
                            )

                            AppTab.LANGUAGES -> LanguagesScreen(
                                installedIds = installedIds,
                                downloads = downloads,
                                errors = errors,
                                activePackId = activePackId,
                                activeLangCode = activeLangCode,
                                onDownload = { app.modelManager.downloadPack(it) },
                                onCancel = { app.modelManager.cancelDownload(it) },
                                onDelete = { packId ->
                                    if (activePackId == packId) {
                                        app.dictation.unloadModel()
                                    }
                                    app.modelManager.deletePack(packId)
                                },
                                onSelectLanguage = { packId, langCode ->
                                    app.prefs.setActiveLanguage(packId, langCode)
                                    if (overlayRunning) {
                                        app.dictation.preloadActiveModel()
                                    }
                                }
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                permissions = permissions,
                                beamWidth = beamWidth,
                                useParagraphs = useParagraphs,
                                hapticsEnabled = haptics,
                                insertMode = insertMode,
                                overlayMode = overlayMode,
                                hasCustomOverlayPos = hasCustomOverlayPos,
                                history = history,
                                onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onRequestOverlay = { openOverlaySettings() },
                                onRequestBackground = { openBatterySettings() },
                                onRequestNotifications = requestNotifications,
                                onRequestAccessibility = { openAccessibilitySettings() },
                                onSetBeamWidth = { app.prefs.setBeamWidth(it) },
                                onSetUseParagraphs = { app.prefs.setUseParagraphs(it) },
                                onSetHaptics = { app.prefs.setHapticsEnabled(it) },
                                onSetInsertMode = { app.prefs.setInsertMode(it) },
                                onSetOverlayMode = { app.prefs.setOverlayMode(it) },
                                onResetOverlayPosition = { app.prefs.resetOverlayPosition() },
                                onCopyHistory = { app.dictation.copyToClipboard(it) },
                                onDeleteHistory = { app.prefs.deleteHistoryItem(it) },
                                onClearHistory = { app.prefs.clearHistory() }
                            )
                        }
                    }
                }

                // Minimal animated bottom navigation dock
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(PenutColors.Surface)
                        .border(1.dp, PenutColors.Hairline, RoundedCornerShape(18.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = tab == currentTab
                        val bg by animateColorAsState(
                            targetValue = if (selected) PenutColors.AccentMuted else PenutColors.Surface,
                            animationSpec = tween(200),
                            label = "navBg"
                        )
                        val tint by animateColorAsState(
                            targetValue = if (selected) PenutColors.Accent else PenutColors.InkSecondary,
                            animationSpec = tween(200),
                            label = "navTint"
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .animateContentSize(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium))
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .clickable { currentTab = tab }
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier.size(19.dp)
                            )
                            AnimatedVisibility(visible = selected) {
                                Row {
                                    Spacer(modifier = Modifier.size(7.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PenutColors.Accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
