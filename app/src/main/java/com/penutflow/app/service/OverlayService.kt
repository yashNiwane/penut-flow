package com.penutflow.app.service

import android.animation.ValueAnimator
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
    private var snapAnimator: ValueAnimator? = null

    private var isDragging = false
    private var isOverlayShown = false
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

        // Combine dictation state, installed language state, overlay mode, and keyboard visibility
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
                    liveText = dictState.liveText,
                    amplitude = dictState.amplitude,
                    isLiveTyping = dictState.isLiveTyping
                )
            }

            combine(
                baseFlow,
                app.prefs.overlayMode,
                PenutAccessibilityService.serviceRunning,
                PenutAccessibilityService.imeState
            ) { packet, mode, a11yRunning, ime ->
                val shouldShow = when {
                    packet.phase != DictationPhase.IDLE -> true
                    mode == OverlayMode.ALWAYS -> true
                    // Keyboard-only mode requires Accessibility IME tracking; fallback to visible if off
                    !a11yRunning -> true
                    else -> ime.visible
                }
                DisplayState(packet, shouldShow, ime.visible && a11yRunning, ime.keyboardTopPx, mode)
            }.collect { ds ->
                val v = pillView ?: return@collect
                v.updateState(
                    ds.packet.visual,
                    ds.packet.status,
                    ds.packet.liveText,
                    ds.packet.amplitude,
                    ds.packet.isLiveTyping
                )
                updateVisibility(ds.shouldShow)
                positionForState(ds.keyboardDocked, ds.keyboardTopPx, app)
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
        snapAnimator?.cancel()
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
        val margin = (10f * dm.density).toInt()
        val defaultY = (dm.heightPixels * 0.45f).toInt()
        val savedY = app.prefs.getOverlayY(defaultY).coerceIn(margin * 3, dm.heightPixels - margin * 8)
        val onRight = app.prefs.getOverlayOnRight()
        val estWidth = (68f * dm.density).toInt()

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (onRight) dm.widthPixels - estWidth - margin else margin
            y = savedY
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
                snapAnimator?.cancel()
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
                val viewW = pillView?.width ?: estWidth
                val viewH = pillView?.height ?: estWidth
                layoutParams.x = (dragStartX + (rawX - dragOriginRawX).toInt())
                    .coerceIn(0, (dm.widthPixels - viewW).coerceAtLeast(0))
                layoutParams.y = (dragStartY + (rawY - dragOriginRawY).toInt())
                    .coerceIn(margin * 2, (dm.heightPixels - viewH - margin * 2).coerceAtLeast(margin * 2))
                safeUpdateLayout()
            },
            onDragEnd = { _, _ ->
                isDragging = false
                snapToEdge(app)
            }
        )

        // Start hidden when keyboard-only mode + accessibility are active so it animates in on keyboard open
        val startHidden = app.prefs.overlayMode.value == OverlayMode.KEYBOARD &&
            PenutAccessibilityService.isRunning &&
            !PenutAccessibilityService.imeState.value.visible

        if (startHidden) {
            view.visibility = View.GONE
            view.alpha = 0f
            view.scaleX = 0.65f
            view.scaleY = 0.65f
            view.translationY = 18f * dm.density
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
        val risePx = 18f * resources.displayMetrics.density

        if (shouldShow) {
            v.visibility = View.VISIBLE
            v.alpha = 0f
            v.scaleX = 0.68f
            v.scaleY = 0.68f
            v.translationY = risePx
            v.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(260L)
                .setInterpolator(OvershootInterpolator(1.25f))
                .start()
        } else {
            v.animate()
                .alpha(0f)
                .scaleX(0.68f)
                .scaleY(0.68f)
                .translationY(risePx * 0.7f)
                .setDuration(180L)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    if (!isOverlayShown) {
                        v.visibility = View.GONE
                    }
                }
                .start()
        }
    }

    private fun snapToEdge(app: PenutFlowApp) {
        val v = pillView ?: return
        val dm = resources.displayMetrics
        val margin = (8f * dm.density).toInt()
        val viewW = if (v.width > 0) v.width else v.expectedWidthPx()
        val centerX = layoutParams.x + viewW / 2
        val onRight = centerX >= dm.widthPixels / 2
        val targetX = if (onRight) (dm.widthPixels - viewW - margin).coerceAtLeast(margin) else margin
        val startX = layoutParams.x

        app.prefs.saveOverlayPosition(targetX, layoutParams.y, onRight)

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 220L
            interpolator = OvershootInterpolator(0.9f)
            addUpdateListener { anim ->
                layoutParams.x = anim.animatedValue as Int
                safeUpdateLayout()
            }
            start()
        }
    }

    private fun positionForState(
        keyboardDocked: Boolean,
        keyboardTopPx: Int,
        app: PenutFlowApp
    ) {
        if (isDragging || snapAnimator?.isRunning == true) return
        val v = pillView ?: return
        val dm = resources.displayMetrics
        val margin = (8f * dm.density).toInt()
        val targetW = v.expectedWidthPx()
        val targetH = v.expectedHeightPx()
        val onRight = app.prefs.getOverlayOnRight()

        val nextX = if (onRight) {
            (dm.widthPixels - targetW - margin).coerceAtLeast(margin)
        } else {
            margin
        }

        // Dock cleanly right above the keyboard top edge when IME is open
        val nextY = if (keyboardDocked && keyboardTopPx > targetH + margin * 2) {
            (keyboardTopPx - targetH - (4f * dm.density).toInt())
                .coerceIn(margin * 3, (dm.heightPixels - targetH - margin * 2).coerceAtLeast(margin * 3))
        } else {
            app.prefs.getOverlayY((dm.heightPixels * 0.45f).toInt())
                .coerceIn(margin * 3, (dm.heightPixels - targetH - margin * 2).coerceAtLeast(margin * 3))
        }

        if (layoutParams.x != nextX || layoutParams.y != nextY) {
            layoutParams.x = nextX
            layoutParams.y = nextY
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
        val liveText: String,
        val amplitude: Float,
        val isLiveTyping: Boolean
    )

    private data class DisplayState(
        val packet: RenderPacket,
        val shouldShow: Boolean,
        val keyboardDocked: Boolean,
        val keyboardTopPx: Int,
        val mode: OverlayMode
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
