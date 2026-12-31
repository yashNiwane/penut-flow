package com.penutflow.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.app.NotificationCompat
import com.penutflow.app.MainActivity
import com.penutflow.app.PenutFlowApp
import com.penutflow.app.R
import com.penutflow.app.data.OverlayMode
import com.penutflow.app.engine.DictationPhase
import com.penutflow.app.overlay.OverlayPillView
import com.penutflow.app.overlay.PillAnchorMode
import com.penutflow.app.overlay.PillVisualState
import com.penutflow.app.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class OverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var pillView: OverlayPillView? = null

    private var isDragging = false
    private var isOverlayShown = false
    private var lastHasCustomPos = false
    private var lastKeyboardDocked = false
    private var lastKeyboardTopPx = 0
    private var dragStartX = 0
    private var dragStartY = 0
    private var dragOriginRawX = 0f
    private var dragOriginRawY = 0f

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForegroundCompat()

        if (!PermissionHelper.hasOverlay(this)) {
            stopSelf()
            return
        }

        val app = application as PenutFlowApp
        attachOverlayView(app)
        app.dictation.preloadActiveModel()
        _isRunning.value = true

        scope.launch {
            val baseFlow = combine(
                app.dictation.state,
                app.prefs.activePackId,
                app.modelManager.installedPackIds
            ) { dictState, activePack, installed ->
                val hasModel = activePack != null && installed.contains(activePack)
                val visual = when (dictState.phase) {
                    DictationPhase.IDLE -> if (hasModel) PillVisualState.IDLE else PillVisualState.IDLE_NO_MODEL
                    DictationPhase.LOADING -> PillVisualState.LOADING
                    DictationPhase.LISTENING -> PillVisualState.LISTENING
                    DictationPhase.PROCESSING -> PillVisualState.PROCESSING
                    DictationPhase.DONE -> PillVisualState.DONE
                    DictationPhase.ERROR -> PillVisualState.ERROR
                }
                RenderPacket(
                    visual = visual,
                    phase = dictState.phase,
                    status = dictState.statusLabel,
                    amplitude = dictState.amplitude
                )
            }

            val configFlow = combine(
                app.prefs.overlayMode,
                app.prefs.hasCustomOverlayPos
            ) { mode, hasCustom ->
                mode to hasCustom
            }

            combine(
                baseFlow,
                configFlow,
                PenutAccessibilityService.serviceRunning,
                PenutAccessibilityService.imeState
            ) { packet, (mode, hasCustomPos), a11yRunning, ime ->
                val shouldShow = when {
                    packet.phase != DictationPhase.IDLE -> true
                    mode == OverlayMode.ALWAYS -> true
                    !a11yRunning -> true
                    else -> ime.visible
                }
                DisplayState(
                    packet = packet,
                    shouldShow = shouldShow,
                    keyboardDocked = ime.visible && a11yRunning,
                    keyboardTopPx = ime.keyboardTopPx,
                    hasCustomPos = hasCustomPos
                )
            }.collect { ds ->
                val v = pillView ?: return@collect
                lastHasCustomPos = ds.hasCustomPos
                lastKeyboardDocked = ds.keyboardDocked
                lastKeyboardTopPx = ds.keyboardTopPx
                v.updateState(
                    ds.packet.visual,
                    ds.packet.status,
                    ds.packet.amplitude
                )
                positionForState(ds.hasCustomPos, ds.keyboardDocked, ds.keyboardTopPx, app)
                updateVisibility(ds.shouldShow)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            (application as PenutFlowApp).prefs.setOverlayDesired(false)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        scope.cancel()
        pillView?.let { v ->
            try {
                windowManager.removeView(v)
            } catch (_: Throwable) {
            }
        }
        pillView = null
        (application as PenutFlowApp).dictation.unloadModel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun attachOverlayView(app: PenutFlowApp) {
        val dm = resources.displayMetrics
        val margin = (8f * dm.density).toInt()
        val estWidth = (62f * dm.density).toInt()
        val estHeight = (54f * dm.density).toInt()

        val initialX = if (app.prefs.hasCustomOverlayPosition()) {
            (app.prefs.getOverlayCenterX(dm.widthPixels - estWidth / 2 - margin) - estWidth / 2)
                .coerceIn(0, (dm.widthPixels - estWidth).coerceAtLeast(0))
        } else {
            (dm.widthPixels - estWidth - margin).coerceAtLeast(margin)
        }
        val initialY = if (app.prefs.hasCustomOverlayPosition()) {
            (app.prefs.getOverlayBottomY((dm.heightPixels * 0.5f).toInt()) - estHeight)
                .coerceIn(margin * 2, (dm.heightPixels - estHeight - margin * 2).coerceAtLeast(margin * 2))
        } else {
            (dm.heightPixels * 0.45f).toInt()
        }

        layoutParams = WindowManager.LayoutParams(
            estWidth,
            estHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        val view = OverlayPillView(
            context = this,
            onMicTap = {
                if (!app.dictation.hasActiveModel()) {
                    openMainApp(OPEN_LANGUAGES)
                } else if (!PermissionHelper.hasMicrophone(this)) {
                    openMainApp(OPEN_FLOW)
                } else {
                    app.dictation.toggleDictation(fromOverlay = true)
                }
            },
            onCancelTap = { app.dictation.cancelDictation() },
            onStopTap = { app.dictation.stopDictation(insertIntoTarget = true) },
            onDragStart = {
                isDragging = true
                dragStartX = layoutParams.x
                dragStartY = layoutParams.y
                dragOriginRawX = Float.NaN
                dragOriginRawY = Float.NaN
            },
            onDragMove = { rawX, rawY ->
                if (dragOriginRawX.isNaN()) {
                    dragOriginRawX = rawX
                    dragOriginRawY = rawY
                }
                val viewW = layoutParams.width.takeIf { it > 0 } ?: pillView?.width?.takeIf { it > 0 } ?: estWidth
                val viewH = layoutParams.height.takeIf { it > 0 } ?: pillView?.height?.takeIf { it > 0 } ?: estHeight
                layoutParams.x = (dragStartX + (rawX - dragOriginRawX).toInt())
                    .coerceIn(0, (dm.widthPixels - viewW).coerceAtLeast(0))
                layoutParams.y = (dragStartY + (rawY - dragOriginRawY).toInt())
                    .coerceIn(margin * 2, (dm.heightPixels - viewH - margin * 2).coerceAtLeast(margin * 2))
                safeUpdateLayout()
            },
            onDragEnd = { _, _ ->
                isDragging = false
                // Persist the visual center X and constant bottom Y anchor of the pill
                val v = pillView ?: return@OverlayPillView
                val viewW = v.expectedWidthPx()
                val viewH = v.expectedHeightPx()
                val clampedX = layoutParams.x.coerceIn(0, (dm.widthPixels - viewW).coerceAtLeast(0))
                val clampedY = layoutParams.y.coerceIn(margin * 2, (dm.heightPixels - viewH - margin * 2).coerceAtLeast(margin * 2))
                layoutParams.x = clampedX
                layoutParams.y = clampedY
                layoutParams.width = viewW
                layoutParams.height = viewH
                safeUpdateLayout()
                app.prefs.saveCustomOverlayAnchor(
                    centerX = clampedX + v.pillCenterLocalX().toInt(),
                    bottomY = clampedY + viewH
                )
            },
            onPreferredSizeChanged = {
                positionForState(lastHasCustomPos, lastKeyboardDocked, lastKeyboardTopPx, app)
            }
        )

        if (app.prefs.hasCustomOverlayPosition()) {
            val anchorCx = app.prefs.getOverlayCenterX(dm.widthPixels - estWidth / 2 - margin)
            view.setAnchorMode(PillAnchorMode.CENTER, (anchorCx - initialX).toFloat())
        } else {
            view.setAnchorMode(PillAnchorMode.RIGHT)
        }

        val startHidden = app.prefs.overlayMode.value == OverlayMode.KEYBOARD &&
            PenutAccessibilityService.isRunning &&
            !PenutAccessibilityService.imeState.value.visible

        if (startHidden) {
            view.visibility = View.GONE
            view.alpha = 0f
            view.scaleX = 0.64f
            view.scaleY = 0.64f
            view.translationY = 14f * dm.density
            isOverlayShown = false
        } else {
            isOverlayShown = true
        }

        pillView = view
        windowManager.addView(view, layoutParams)
    }

    private fun updateVisibility(shouldShow: Boolean) {
        val v = pillView ?: return
        if (shouldShow == isOverlayShown) return
        isOverlayShown = shouldShow
        v.animate().cancel()
        val risePx = 14f * resources.displayMetrics.density

        if (shouldShow) {
            v.visibility = View.VISIBLE
            v.alpha = 0f
            v.scaleX = 0.64f
            v.scaleY = 0.64f
            v.translationY = risePx
            v.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(210L)
                .setInterpolator(OvershootInterpolator(1.05f))
                .start()
        } else {
            v.animate()
                .alpha(0f)
                .scaleX(0.68f)
                .scaleY(0.68f)
                .translationY(risePx * 0.55f)
                .setDuration(150L)
                .setInterpolator(DecelerateInterpolator(1.4f))
                .withEndAction {
                    if (!isOverlayShown) {
                        v.visibility = View.GONE
                    }
                }
                .start()
        }
    }

    private fun positionForState(
        hasCustomPos: Boolean,
        keyboardDocked: Boolean,
        keyboardTopPx: Int,
        app: PenutFlowApp
    ) {
        if (isDragging) return
        val v = pillView ?: return
        val dm = resources.displayMetrics
        val margin = (8f * dm.density).toInt()
        val targetW = v.expectedWidthPx()
        val targetH = v.expectedHeightPx()

        val nextX: Int
        val nextY: Int
        if (hasCustomPos) {
            // Stay locked to the user's chosen anchor; capsule unfurls symmetrically around it
            val anchorCx = app.prefs.getOverlayCenterX(dm.widthPixels - targetW / 2 - margin)
            val anchorBottom = app.prefs.getOverlayBottomY((dm.heightPixels * 0.5f).toInt())
            nextX = (anchorCx - targetW / 2).coerceIn(0, (dm.widthPixels - targetW).coerceAtLeast(0))
            nextY = (anchorBottom - targetH).coerceIn(margin * 2, (dm.heightPixels - targetH - margin * 2).coerceAtLeast(margin * 2))
            v.setAnchorMode(PillAnchorMode.CENTER, (anchorCx - nextX).toFloat())
        } else {
            // Default position: right side above keyboard; capsule unfurls smoothly leftward
            nextX = (dm.widthPixels - targetW - margin).coerceIn(0, (dm.widthPixels - targetW).coerceAtLeast(0))
            nextY = if (keyboardDocked && keyboardTopPx > targetH + margin * 2) {
                (keyboardTopPx - targetH + (4f * dm.density).toInt())
                    .coerceIn(margin * 2, (dm.heightPixels - targetH - margin * 2).coerceAtLeast(margin * 2))
            } else {
                (dm.heightPixels * 0.45f).toInt()
                    .coerceIn(margin * 2, (dm.heightPixels - targetH - margin * 2).coerceAtLeast(margin * 2))
            }
            v.setAnchorMode(PillAnchorMode.RIGHT)
        }

        if (layoutParams.x != nextX || layoutParams.y != nextY ||
            layoutParams.width != targetW || layoutParams.height != targetH
        ) {
            layoutParams.x = nextX
            layoutParams.y = nextY
            layoutParams.width = targetW
            layoutParams.height = targetH
            safeUpdateLayout()
        }
    }

    private fun safeUpdateLayout() {
        val v = pillView ?: return
        try {
            if (v.isAttachedToWindow) {
                windowManager.updateViewLayout(v, layoutParams)
            }
        } catch (_: Throwable) {
        }
    }

    private fun openMainApp(tab: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, tab)
        }
        startActivity(intent)
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: SecurityException) {
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wave_notif)
            .setContentTitle("Penut Flow")
            .setContentText("Overlay ready")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Hide", stopIntent)
            .build()
    }

    private data class RenderPacket(
        val visual: PillVisualState,
        val phase: DictationPhase,
        val status: String,
        val amplitude: Float
    )

    private data class DisplayState(
        val packet: RenderPacket,
        val shouldShow: Boolean,
        val keyboardDocked: Boolean,
        val keyboardTopPx: Int,
        val hasCustomPos: Boolean
    )

    companion object {
        const val ACTION_STOP = "com.penutflow.app.action.STOP_OVERLAY"
        const val EXTRA_OPEN_TAB = "open_tab"
        const val OPEN_FLOW = "flow"
        const val OPEN_LANGUAGES = "languages"

        private const val CHANNEL_ID = "penut_overlay"
        private const val NOTIFICATION_ID = 1001

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
