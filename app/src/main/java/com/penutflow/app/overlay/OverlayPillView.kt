package com.penutflow.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

enum class PillVisualState {
    IDLE,
    IDLE_NO_MODEL,
    LOADING,
    LISTENING,
    PROCESSING,
    DONE,
    ERROR
}

/**
 * Animated floating dictation pill & rising live speech layer.
 * Uses exponential spring interpolation for capsule morphing, 7-bar reactive
 * equalizer physics, sweep shimmer ring, and PathMeasure checkmark draw-in.
 */
class OverlayPillView(
    context: Context,
    private val onMicTap: () -> Unit,
    private val onCancelTap: () -> Unit,
    private val onStopTap: () -> Unit,
    private val onDragStart: () -> Unit,
    private val onDragMove: (rawX: Float, rawY: Float) -> Unit,
    private val onDragEnd: (rawX: Float, rawY: Float) -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var downLocalX = 0f
    private var dragging = false

    private var state: PillVisualState = PillVisualState.IDLE
    private var statusText: String = ""
    private var liveText: String = ""
    private var isLiveTyping: Boolean = false
    private var amplitude: Float = 0f

    // Continuous animated parameters
    private var smoothAmp = 0f
    private val barHeights = FloatArray(7) { 0.2f }
    private var currentPillW = dp(48f)
    private var captionAlpha = 0f
    private var doneProgress = 0f
    private var rippleProgress = 0f
    private var pressScale = 1f
    private var phaseTime = 0f
    private var lastFrameMs = 0L

    private val glowMargin = dp(10f)
    private val pillHeight = dp(46f)
    private val captionGap = dp(8f)
    private val captionHeight = dp(36f)

    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.25f)
    }
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokeIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.9f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F4F4F6")
        textSize = dp(12.5f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    private val captionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F0F0F4")
        textSize = dp(12.5f)
    }
    private val liveBadgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D4A373")
        textSize = dp(10f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val shimmerMatrix = Matrix()
    private val shimmerShader = SweepGradient(
        0f, 0f,
        intArrayOf(
            Color.parseColor("#00D4A373"),
            Color.parseColor("#DDD4A373"),
            Color.parseColor("#55F4F4F6"),
            Color.parseColor("#00D4A373")
        ),
        floatArrayOf(0f, 0.25f, 0.45f, 1f)
    )

    private val rect = RectF()
    private val clipPath = Path()
    private val checkFullPath = Path()
    private val checkDrawPath = Path()
    private val pathMeasure = PathMeasure()
    private var fadeShader: LinearGradient? = null

    fun updateState(
        newState: PillVisualState,
        newStatus: String,
        newLiveText: String,
        newAmplitude: Float,
        liveTypingActive: Boolean
    ) {
        val stateChanged = newState != state
        val captionVisibilityChanged =
            (newLiveText.isNotBlank() && newState == PillVisualState.LISTENING) !=
                (liveText.isNotBlank() && state == PillVisualState.LISTENING)

        if (stateChanged && newState == PillVisualState.DONE) {
            doneProgress = 0f
            rippleProgress = 0f
        }

        state = newState
        statusText = newStatus
        liveText = newLiveText
        isLiveTyping = liveTypingActive
        amplitude = newAmplitude.coerceIn(0f, 1f)

        if (stateChanged || captionVisibilityChanged) {
            requestLayout()
        }
        postInvalidateOnAnimation()
    }

    fun wantsCaption(): Boolean = state == PillVisualState.LISTENING && liveText.isNotBlank()

    fun targetPillWidthPx(): Float {
        return when (state) {
            PillVisualState.IDLE, PillVisualState.IDLE_NO_MODEL -> dp(48f)
            PillVisualState.LISTENING -> dp(186f)
            PillVisualState.LOADING, PillVisualState.PROCESSING -> dp(124f)
            PillVisualState.DONE, PillVisualState.ERROR -> dp(126f)
        }
    }

    fun expectedWidthPx(): Int {
        val contentW = if (wantsCaption()) {
            max(targetPillWidthPx(), dp(232f))
        } else {
            targetPillWidthPx()
        }
        return (contentW + glowMargin * 2f).toInt()
    }

    fun expectedHeightPx(): Int {
        val contentH = if (wantsCaption()) {
            pillHeight + captionGap + captionHeight
        } else {
            pillHeight
        }
        return (contentH + glowMargin * 2f).toInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(expectedWidthPx(), expectedHeightPx())
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.currentTimeMillis()
        if (lastFrameMs == 0L) lastFrameMs = now
        val dt = ((now - lastFrameMs).coerceIn(1L, 50L)) / 1000f
        lastFrameMs = now
        phaseTime += dt

        // Smooth exponential physics for frame-rate independent feel
        val ampLerp = if (amplitude > smoothAmp) 1f - exp(-18f * dt) else 1f - exp(-8f * dt)
        smoothAmp += (amplitude - smoothAmp) * ampLerp

        val targetW = targetPillWidthPx()
        val widthLerp = 1f - exp(-14f * dt)
        currentPillW += (targetW - currentPillW) * widthLerp

        val targetCapAlpha = if (wantsCaption()) 1f else 0f
        captionAlpha += (targetCapAlpha - captionAlpha) * (1f - exp(-12f * dt))

        if (state == PillVisualState.DONE) {
            doneProgress = (doneProgress + dt * 3.8f).coerceAtMost(1f)
            rippleProgress = (rippleProgress + dt * 2.1f).coerceAtMost(1f)
        }

        val scaleLerp = 1f - exp(-18f * dt)
        val targetScale = if (dragging) 1.07f else 1f
        pressScale += (targetScale - pressScale) * scaleLerp

        // Update 7 equalizer bar springs
        for (i in barHeights.indices) {
            val idx = i - 3
            val envelope = when (abs(idx)) {
                0 -> 1.0f
                1 -> 0.85f
                2 -> 0.65f
                else -> 0.42f
            }
            val wave = (0.28f + 0.72f * abs(sin(phaseTime * 5.8f + idx * 0.78f))).toFloat()
            val targetBar = if (state == PillVisualState.LISTENING) {
                (0.16f + envelope * max(0.14f * wave, smoothAmp * (0.72f + 0.42f * wave))).coerceIn(0.15f, 1f)
            } else {
                0.2f
            }
            val barLerp = if (targetBar > barHeights[i]) 1f - exp(-22f * dt) else 1f - exp(-10f * dt)
            barHeights[i] += (targetBar - barHeights[i]) * barLerp
        }

        val cx = width / 2f
        val pillBottom = height - glowMargin
        val pillTop = pillBottom - pillHeight
        val pillCy = (pillTop + pillBottom) / 2f

        // Animated floating speech layer rising above the pill as the user speaks
        if (captionAlpha > 0.02f && liveText.isNotBlank()) {
            drawSpeechLayer(canvas, pillTop - captionGap)
        }

        canvas.save()
        canvas.scale(pressScale, pressScale, cx, pillCy)

        val left = cx - currentPillW / 2f
        rect.set(left, pillTop, left + currentPillW, pillBottom)
        val radius = pillHeight / 2f

        // Ambient breathing speaking aura behind pill
        if (state == PillVisualState.LISTENING) {
            val pulse = 0.5f + 0.5f * sin(phaseTime * 3.8f).toFloat()
            val spread = dp(3f) + dp(6.5f) * (smoothAmp * 0.75f + 0.25f * pulse)
            auraPaint.color = Color.argb((26 + (54 * smoothAmp)).toInt().coerceIn(0, 90), 212, 163, 115)
            canvas.drawRoundRect(
                rect.left - spread,
                rect.top - spread,
                rect.right + spread,
                rect.bottom + spread,
                radius + spread,
                radius + spread,
                auraPaint
            )
        } else if (state == PillVisualState.DONE && rippleProgress < 1f) {
            val ease = 1f - (1f - rippleProgress) * (1f - rippleProgress)
            val spread = dp(10f) * ease
            auraPaint.color = Color.argb(((1f - ease) * 95).toInt(), 212, 163, 115)
            canvas.drawRoundRect(
                rect.left - spread,
                rect.top - spread,
                rect.right + spread,
                rect.bottom + spread,
                radius + spread,
                radius + spread,
                auraPaint
            )
        }

        // Main capsule surface
        bgPaint.color = Color.parseColor("#F2121216")
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        // Base hairline border + animated warm-sand sweep shimmer when listening/processing
        borderPaint.color = when (state) {
            PillVisualState.LISTENING -> Color.parseColor("#55D4A373")
            PillVisualState.ERROR -> Color.parseColor("#99E07A5F")
            PillVisualState.DONE -> Color.parseColor("#99D4A373")
            else -> Color.parseColor("#383842")
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        if (state == PillVisualState.LISTENING ||
            state == PillVisualState.LOADING ||
            state == PillVisualState.PROCESSING
        ) {
            shimmerMatrix.setRotate((phaseTime * 110f) % 360f, 0f, 0f)
            shimmerMatrix.postTranslate(cx, pillCy)
            shimmerShader.setLocalMatrix(shimmerMatrix)
            shimmerPaint.shader = shimmerShader
            shimmerPaint.alpha = if (state == PillVisualState.LISTENING) {
                (145 + 110 * smoothAmp).toInt().coerceIn(0, 255)
            } else {
                170
            }
            canvas.drawRoundRect(rect, radius, radius, shimmerPaint)
        }

        // Clip interior during smooth width morph so icons never bleed outside capsule
        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        when (state) {
            PillVisualState.IDLE, PillVisualState.IDLE_NO_MODEL -> drawIdle(canvas, rect)
            PillVisualState.LISTENING -> drawListening(canvas, rect)
            PillVisualState.LOADING, PillVisualState.PROCESSING -> drawProcessing(canvas, rect)
            PillVisualState.DONE -> drawDone(canvas, rect)
            PillVisualState.ERROR -> drawError(canvas, rect)
        }

        canvas.restore()
        canvas.restore()

        val needsNextFrame = state == PillVisualState.LISTENING ||
            state == PillVisualState.LOADING ||
            state == PillVisualState.PROCESSING ||
            state == PillVisualState.IDLE ||
            (state == PillVisualState.DONE && rippleProgress < 1f) ||
            abs(currentPillW - targetW) > 0.6f ||
            abs(captionAlpha - targetCapAlpha) > 0.02f ||
            abs(pressScale - targetScale) > 0.005f

        if (needsNextFrame) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawSpeechLayer(canvas: Canvas, bottomEdge: Float) {
        val rise = (1f - captionAlpha) * dp(10f)
        val top = bottomEdge - captionHeight + rise
        val bot = bottomEdge + rise
        val left = glowMargin
        val right = width - glowMargin
        val cardRect = RectF(left, top, right, bot)
        val r = dp(13f)

        bgPaint.color = Color.argb((236 * captionAlpha).toInt(), 18, 18, 22)
        borderPaint.color = Color.argb((120 * captionAlpha).toInt(), 212, 163, 115)
        canvas.drawRoundRect(cardRect, r, r, bgPaint)
        canvas.drawRoundRect(cardRect, r, r, borderPaint)

        // Pulsing live dot on left
        val dotPulse = (0.55f + 0.45f * sin(phaseTime * 6.5f)).toFloat()
        dotPaint.color = Color.argb((captionAlpha * (140 + 115 * dotPulse)).toInt(), 212, 163, 115)
        val dotX = left + dp(12f)
        val dotY = cardRect.centerY()
        canvas.drawCircle(dotX, dotY, dp(3f) + dp(1.2f) * smoothAmp, dotPaint)

        val textLeft = if (isLiveTyping) {
            liveBadgePaint.alpha = (captionAlpha * 235).toInt()
            val by = cardRect.centerY() - (liveBadgePaint.descent() + liveBadgePaint.ascent()) / 2f
            canvas.drawText("LIVE", left + dp(20f), by, liveBadgePaint)
            left + dp(48f)
        } else {
            left + dp(21f)
        }

        val avail = (right - dp(12f) - textLeft).coerceAtLeast(16f)
        val cleaned = liveText.replace('\n', ' ')
        val ellipsized = TextUtils.ellipsize(
            cleaned,
            captionPaint,
            avail,
            TextUtils.TruncateAt.START
        ).toString()

        // Smooth left-edge alpha fade mask when text fills the card
        val textW = captionPaint.measureText(cleaned)
        if (textW > avail) {
            fadeShader = LinearGradient(
                textLeft, 0f, textLeft + dp(24f), 0f,
                Color.argb(0, 240, 240, 244),
                Color.argb((captionAlpha * 245).toInt(), 240, 240, 244),
                Shader.TileMode.CLAMP
            )
            captionPaint.shader = fadeShader
        } else {
            captionPaint.shader = null
            captionPaint.alpha = (captionAlpha * 245).toInt()
        }

        val textY = cardRect.centerY() - (captionPaint.descent() + captionPaint.ascent()) / 2f
        canvas.drawText(ellipsized, textLeft, textY, captionPaint)
        captionPaint.shader = null
    }

    private fun drawIdle(canvas: Canvas, r: RectF) {
        val cx = r.centerX()
        val cy = r.centerY()
        val breathe = (0.5f + 0.5f * sin(phaseTime * 2.2f)).toFloat()

        // Minimal 3-bar audio mark with gentle breathing center bar
        val barW = dp(3f)
        val gap = dp(6.5f)
        barPaint.color = Color.parseColor("#F4F4F6")
        drawRoundedBar(canvas, cx - gap, cy, barW, dp(9.5f) + dp(1.5f) * breathe)
        barPaint.color = if (state == PillVisualState.IDLE) {
            Color.parseColor("#D4A373")
        } else {
            Color.parseColor("#6B6B76")
        }
        drawRoundedBar(canvas, cx, cy, barW, dp(17f) + dp(2.5f) * breathe)
        barPaint.color = Color.parseColor("#F4F4F6")
        drawRoundedBar(canvas, cx + gap, cy, barW, dp(9.5f) + dp(1.5f) * breathe)

        // Subtle readiness dot
        dotPaint.color = if (state == PillVisualState.IDLE) {
            Color.argb((180 + 75 * breathe).toInt(), 212, 163, 115)
        } else {
            Color.parseColor("#73737E")
        }
        canvas.drawCircle(r.right - dp(9.5f), r.top + dp(9.5f), dp(2.3f), dotPaint)
    }

    private fun drawListening(canvas: Canvas, r: RectF) {
        val cy = r.centerY()
        // Cancel button (left)
        val cancelCx = r.left + dp(24f)
        strokeIconPaint.color = Color.parseColor("#A0A0AC")
        val xSize = dp(4.8f)
        canvas.drawLine(cancelCx - xSize, cy - xSize, cancelCx + xSize, cy + xSize, strokeIconPaint)
        canvas.drawLine(cancelCx - xSize, cy + xSize, cancelCx + xSize, cy - xSize, strokeIconPaint)

        // 7-bar reactive equalizer with warm-sand glow
        val waveCx = r.centerX()
        val spacing = dp(8.2f)
        val barW = dp(3.1f)
        for (i in barHeights.indices) {
            val offset = i - 3
            val h = dp(5f) + dp(22f) * barHeights[i]
            val bx = waveCx + offset * spacing
            // Subtle halo behind taller active bars
            if (barHeights[i] > 0.4f) {
                barPaint.color = Color.argb((45 * barHeights[i]).toInt(), 212, 163, 115)
                drawRoundedBar(canvas, bx, cy, barW + dp(3.5f), h + dp(3f))
            }
            barPaint.color = if (abs(offset) <= 1) {
                Color.parseColor("#D4A373")
            } else {
                Color.argb((170 + 85 * barHeights[i]).toInt().coerceIn(0, 255), 244, 244, 246)
            }
            drawRoundedBar(canvas, bx, cy, barW, h)
        }

        // Done / stop button (right)
        val stopCx = r.right - dp(24f)
        dotPaint.color = Color.parseColor("#D4A373")
        canvas.drawCircle(stopCx, cy, dp(13.5f), dotPaint)
        val sq = dp(4.4f)
        barPaint.color = Color.parseColor("#111114")
        canvas.drawRoundRect(stopCx - sq, cy - sq, stopCx + sq, cy + sq, dp(1.4f), dp(1.4f), barPaint)
    }

    private fun drawProcessing(canvas: Canvas, r: RectF) {
        val cy = r.centerY()
        val spinCx = r.left + dp(24f)
        val srOuter = dp(8f)
        val srInner = dp(4.5f)
        strokeIconPaint.color = Color.parseColor("#D4A373")
        val sweepA = (phaseTime * 300f) % 360f
        canvas.drawArc(spinCx - srOuter, cy - srOuter, spinCx + srOuter, cy + srOuter, sweepA, 200f, false, strokeIconPaint)
        strokeIconPaint.color = Color.parseColor("#88F4F4F6")
        val sweepB = (-phaseTime * 220f) % 360f
        canvas.drawArc(spinCx - srInner, cy - srInner, spinCx + srInner, cy + srInner, sweepB, 140f, false, strokeIconPaint)

        val text = statusText.ifEmpty { "Working" }
        val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(text, spinCx + dp(16f), textY, labelPaint)
    }

    private fun drawDone(canvas: Canvas, r: RectF) {
        val cy = r.centerY()
        val iconCx = r.left + dp(24f)
        checkFullPath.reset()
        checkFullPath.moveTo(iconCx - dp(5.5f), cy + dp(0.5f))
        checkFullPath.lineTo(iconCx - dp(1.5f), cy + dp(4.5f))
        checkFullPath.lineTo(iconCx + dp(6.2f), cy - dp(4.2f))

        pathMeasure.setPath(checkFullPath, false)
        checkDrawPath.reset()
        pathMeasure.getSegment(0f, pathMeasure.length * doneProgress, checkDrawPath, true)

        strokeIconPaint.color = Color.parseColor("#D4A373")
        canvas.drawPath(checkDrawPath, strokeIconPaint)

        val text = statusText.ifEmpty { "Done" }
        labelPaint.alpha = (doneProgress * 255).toInt().coerceIn(80, 255)
        val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(text, iconCx + dp(16f), textY, labelPaint)
        labelPaint.alpha = 255
    }

    private fun drawError(canvas: Canvas, r: RectF) {
        val cy = r.centerY()
        val iconCx = r.left + dp(23f)
        dotPaint.color = Color.parseColor("#E07A5F")
        canvas.drawCircle(iconCx, cy, dp(3.8f), dotPaint)

        val text = statusText.ifEmpty { "Error" }
        val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(text, iconCx + dp(13f), textY, labelPaint)
    }

    private fun drawRoundedBar(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float) {
        val hw = w / 2f
        val hh = h / 2f
        canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh, hw, hw, barPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downLocalX = event.x
                dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    dragging = true
                    onDragStart()
                    postInvalidateOnAnimation()
                }
                if (dragging) {
                    onDragMove(event.rawX, event.rawY)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    onDragEnd(event.rawX, event.rawY)
                } else {
                    handleTap(downLocalX)
                }
                dragging = false
                performClick()
                postInvalidateOnAnimation()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    onDragEnd(event.rawX, event.rawY)
                    dragging = false
                    postInvalidateOnAnimation()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun handleTap(localX: Float) {
        if (state == PillVisualState.LISTENING) {
            val pillLeft = (width - currentPillW) / 2f
            val relX = localX - pillLeft
            when {
                relX < dp(48f) -> onCancelTap()
                else -> onStopTap()
            }
        } else {
            onMicTap()
        }
    }
}
