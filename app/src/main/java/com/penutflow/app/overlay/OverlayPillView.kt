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
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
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

enum class PillAnchorMode {
    CENTER,
    RIGHT
}

/**
 * Minimal matte floating dictation pill inspired by Magic UI's Border Beam,
 * Animated Shiny Text, and hairline Ripple primitives.
 *
 * - Compact 38dp height (constant 54dp window height; no live caption box).
 * - True constant-velocity PathMeasure Border Beam gliding along the pill perimeter
 *   (no glossy top glare, no neon rainbow halo, zero GC allocations in onDraw).
 * - Delicate 3-strand monochrome + warm-sand silk voice wave when listening.
 * - Deferred WindowManager shrinking so closing animations never clip mid-spring.
 */
class OverlayPillView(
    context: Context,
    private val onMicTap: () -> Unit,
    private val onCancelTap: () -> Unit,
    private val onStopTap: () -> Unit,
    private val onDragStart: () -> Unit,
    private val onDragMove: (rawX: Float, rawY: Float) -> Unit,
    private val onDragEnd: (rawX: Float, rawY: Float) -> Unit,
    private val onPreferredSizeChanged: () -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var downLocalX = 0f
    private var dragging = false
    private var pressed = false
    private var pressedZone = TouchZone.NONE

    private var state: PillVisualState = PillVisualState.IDLE
    private var statusText: String = ""
    private var amplitude: Float = 0f

    private var anchorMode: PillAnchorMode = PillAnchorMode.RIGHT
    private var customAnchorLocalX: Float = Float.NaN

    // Compact spring-driven width (px) + deferred WindowManager shrink reservation
    private var currentPillW = dp(38f)
    private var pillWidthVel = 0f
    private var windowReservedPillW = dp(38f)
    private var shrinkPostQueued = false

    // Subtle tactile press/drag scale
    private var pressScale = 1f
    private var pressScaleVel = 0f

    // Smooth voice envelope followers
    private var envMain = 0f
    private var envLow = 0f
    private var wavePhase = 0f

    // State morph weights (0..1)
    private var idleMorph = 1f
    private var listenMorph = 0f
    private var busyMorph = 0f
    private var doneMorph = 0f
    private var errorMorph = 0f
    private var doneProgress = 0f
    private var rippleProgress = 1f
    private var errorShakeTime = 1f

    private var phaseTime = 0f
    private var lastFrameMs = 0L

    // Compact matte geometry (constant height across every state)
    private val pillHeight = dp(38f)
    private val glowMargin = dp(8f)
    private val overshootPad = dp(4f)

    // Pre-allocated Paints
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EFEFF3")
        textSize = dp(11.5f)
        letterSpacing = 0.01f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val shimmerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(11.5f)
        letterSpacing = 0.01f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val shimmerMatrix = Matrix()
    private val textShimmerShader = LinearGradient(
        -dp(22f), 0f, dp(22f), 0f,
        intArrayOf(
            Color.argb(0, 255, 255, 255),
            Color.argb(175, 255, 248, 238),
            Color.argb(0, 255, 255, 255)
        ),
        floatArrayOf(0f, 0.5f, 1f),
        Shader.TileMode.CLAMP
    )

    // Reusable paths & wave sample buffers
    private val pillRect = RectF()
    private val clipPath = Path()
    private val borderPath = Path()
    private val beamSegPath = Path()
    private val borderMeasure = PathMeasure()
    private val wavePaths = Array(WAVE_SPECS.size) { Path() }
    private val sampleX = FloatArray(WAVE_SAMPLES + 1)
    private val sampleY = FloatArray(WAVE_SAMPLES + 1)
    private val checkFullPath = Path()
    private val checkDrawPath = Path()
    private val checkMeasure = PathMeasure()

    fun setAnchorMode(mode: PillAnchorMode, anchorLocalX: Float = Float.NaN) {
        anchorMode = mode
        customAnchorLocalX = anchorLocalX
    }

    fun updateState(
        newState: PillVisualState,
        newStatus: String,
        newAmplitude: Float
    ) {
        val stateChanged = newState != state
        if (stateChanged) {
            when (newState) {
                PillVisualState.DONE -> {
                    doneProgress = 0f
                    rippleProgress = 0f
                }
                PillVisualState.ERROR -> {
                    errorShakeTime = 0f
                }
                else -> Unit
            }
        }

        state = newState
        statusText = newStatus
        amplitude = newAmplitude.coerceIn(0f, 1f)

        val targetPillW = targetPillWidthPx()
        if (targetPillW > windowReservedPillW + 0.5f) {
            windowReservedPillW = targetPillW
            shrinkPostQueued = false
            requestLayout()
            onPreferredSizeChanged()
        }
        postInvalidateOnAnimation()
    }

    /** Returns the drawn capsule's horizontal center in local view coordinates. */
    fun pillCenterLocalX(): Float {
        if (!pillRect.isEmpty) return pillRect.centerX()
        val padX = glowMargin + overshootPad
        return if (anchorMode == PillAnchorMode.RIGHT) {
            width - padX - currentPillW / 2f
        } else {
            width / 2f
        }
    }

    fun targetPillWidthPx(): Float {
        return when (state) {
            PillVisualState.IDLE, PillVisualState.IDLE_NO_MODEL -> dp(38f)
            PillVisualState.LISTENING -> dp(154f)
            PillVisualState.LOADING -> dp(104f)
            PillVisualState.PROCESSING -> dp(112f)
            PillVisualState.DONE -> dp(106f)
            PillVisualState.ERROR -> dp(114f)
        }
    }

    fun expectedWidthPx(): Int {
        val reserved = max(windowReservedPillW, targetPillWidthPx())
        return (reserved + (glowMargin + overshootPad) * 2f).toInt()
    }

    fun expectedHeightPx(): Int = (pillHeight + glowMargin * 2f).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(expectedWidthPx(), expectedHeightPx())
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) {
            lastFrameMs = 0L
        } else {
            lastFrameMs = SystemClock.uptimeMillis()
            postInvalidateOnAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        lastFrameMs = 0L
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (lastFrameMs == 0L) lastFrameMs = now
        val dt = ((now - lastFrameMs).coerceIn(1L, 50L)) / 1000f
        lastFrameMs = now
        phaseTime += dt

        stepPhysics(dt)

        val targetPillW = targetPillWidthPx()
        val rippleDone = state != PillVisualState.DONE || rippleProgress >= 1f
        if (windowReservedPillW > targetPillW + 0.5f &&
            abs(currentPillW - targetPillW) < 1f &&
            abs(pillWidthVel) < 12f &&
            rippleDone &&
            !shrinkPostQueued
        ) {
            shrinkPostQueued = true
            post {
                shrinkPostQueued = false
                val latestTarget = targetPillWidthPx()
                if (windowReservedPillW > latestTarget + 0.5f && abs(currentPillW - latestTarget) < 2f) {
                    windowReservedPillW = latestTarget
                    requestLayout()
                    onPreferredSizeChanged()
                }
            }
        }

        val padX = glowMargin + overshootPad
        val pillCy = height / 2f
        val pillTop = pillCy - pillHeight / 2f
        val pillBottom = pillCy + pillHeight / 2f
        val halfW = currentPillW / 2f

        val pillCx = when (anchorMode) {
            PillAnchorMode.RIGHT -> (width - padX) - halfW
            PillAnchorMode.CENTER -> {
                val rawCx = if (!customAnchorLocalX.isNaN()) customAnchorLocalX else width / 2f
                val minCx = min(glowMargin + halfW, width / 2f)
                val maxCx = max(width - glowMargin - halfW, width / 2f)
                rawCx.coerceIn(minCx, maxCx)
            }
        }

        val shakeOffset = if (errorShakeTime < 0.45f) {
            (sin(errorShakeTime * 44f) * exp(-8.5f * errorShakeTime) * dp(3.5f)).toFloat()
        } else {
            0f
        }

        val drawnCx = pillCx + shakeOffset
        pillRect.set(drawnCx - halfW, pillTop, drawnCx + halfW, pillBottom)
        val radius = pillHeight / 2f

        canvas.save()
        canvas.scale(pressScale, pressScale, drawnCx, pillCy)

        // Subtle grounding shadow (keeps matte pill legible on white & dark apps alike)
        shadowPaint.color = Color.argb(if (dragging) 76 else 52, 0, 0, 0)
        canvas.drawRoundRect(
            pillRect.left,
            pillRect.top + dp(1.8f),
            pillRect.right,
            pillRect.bottom + dp(2.2f),
            radius,
            radius,
            shadowPaint
        )

        // Magic UI hairline Ripple ring on DONE
        if (state == PillVisualState.DONE && rippleProgress < 1f) {
            val ease = 1f - (1f - rippleProgress) * (1f - rippleProgress) * (1f - rippleProgress)
            val spread = dp(6.5f) * ease
            ripplePaint.color = Color.argb(((1f - ease) * 145f).toInt(), 212, 163, 115)
            canvas.drawRoundRect(
                pillRect.left - spread,
                pillRect.top - spread,
                pillRect.right + spread,
                pillRect.bottom + spread,
                radius + spread,
                radius + spread,
                ripplePaint
            )
        }

        // Matte obsidian surface (zero glossy highlight)
        bgPaint.color = Color.argb(242, 17, 17, 20)
        canvas.drawRoundRect(pillRect, radius, radius, bgPaint)

        // Clipped interior visuals
        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(pillRect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        if (idleMorph > 0.01f) {
            drawIdleMark(canvas, pillRect, idleMorph)
        }
        if (listenMorph > 0.01f) {
            drawListeningMinimal(canvas, pillRect, listenMorph)
        }
        if (busyMorph > 0.01f) {
            drawBusyMinimal(canvas, pillRect, busyMorph)
        }
        if (doneMorph > 0.01f) {
            drawDoneMinimal(canvas, pillRect, doneMorph)
        }
        if (errorMorph > 0.01f) {
            drawErrorMinimal(canvas, pillRect, errorMorph)
        }

        canvas.restore()

        // Base crisp hairline border
        borderPaint.color = when {
            errorMorph > 0.4f -> Color.argb(145, 224, 122, 95)
            doneMorph > 0.4f -> Color.argb(110, 212, 163, 115)
            else -> Color.parseColor("#2E2E36")
        }
        canvas.drawRoundRect(pillRect, radius, radius, borderPaint)

        // Magic UI Border Beam traveling smoothly at constant velocity along the exact perimeter
        drawBorderBeams(canvas, pillRect, radius)

        canvas.restore()

        if (isShown && windowVisibility == VISIBLE) {
            postInvalidateOnAnimation()
        }
    }

    private fun stepPhysics(dt: Float) {
        var remaining = dt
        val maxStep = 0.008f
        val targetW = targetPillWidthPx()
        val targetScale = when {
            dragging -> 1.05f
            pressed -> 0.95f
            else -> 1f
        }

        while (remaining > 0f) {
            val h = min(remaining, maxStep)
            // Restrained architectural spring (crisp settle, ~2% subtle overshoot)
            val wForce = (targetW - currentPillW) * 340f - pillWidthVel * 29f
            pillWidthVel += wForce * h
            currentPillW += pillWidthVel * h

            val sForce = (targetScale - pressScale) * 480f - pressScaleVel * 30f
            pressScaleVel += sForce * h
            pressScale += pressScaleVel * h

            remaining -= h
        }
        currentPillW = currentPillW.coerceAtLeast(dp(34f))
        pressScale = pressScale.coerceIn(0.90f, 1.10f)

        val targetAmp = if (state == PillVisualState.LISTENING) amplitude else 0f
        envMain += (targetAmp - envMain) * (1f - exp(-(if (targetAmp > envMain) 24f else 7.5f) * dt))
        envLow += (targetAmp - envLow) * (1f - exp(-(if (targetAmp > envLow) 11f else 4.5f) * dt))
        wavePhase += dt * (if (state == PillVisualState.LISTENING) 2.6f + envMain * 3.4f else 1.1f)

        val mFast = 1f - exp(-18f * dt)
        val mSlow = 1f - exp(-12f * dt)
        idleMorph += ((if (state == PillVisualState.IDLE || state == PillVisualState.IDLE_NO_MODEL) 1f else 0f) - idleMorph) * mSlow
        listenMorph += ((if (state == PillVisualState.LISTENING) 1f else 0f) - listenMorph) * mFast
        busyMorph += ((if (state == PillVisualState.LOADING || state == PillVisualState.PROCESSING) 1f else 0f) - busyMorph) * mFast
        doneMorph += ((if (state == PillVisualState.DONE) 1f else 0f) - doneMorph) * mFast
        errorMorph += ((if (state == PillVisualState.ERROR) 1f else 0f) - errorMorph) * mFast

        if (state == PillVisualState.DONE) {
            doneProgress = (doneProgress + dt * 3.6f).coerceAtMost(1f)
            rippleProgress = (rippleProgress + dt * 2.1f).coerceAtMost(1f)
        } else {
            rippleProgress = (rippleProgress + dt * 2.8f).coerceAtMost(1f)
        }
        if (errorShakeTime < 0.45f) {
            errorShakeTime += dt
        }
    }

    /**
     * Native Magic UI BorderBeam: moves a tapered light segment along the rounded-rect
     * contour using PathMeasure so straight and curved edges travel at uniform speed.
     */
    private fun drawBorderBeams(canvas: Canvas, r: RectF, radius: Float) {
        val hasModel = state != PillVisualState.IDLE_NO_MODEL
        if (!hasModel || errorMorph > 0.6f) return

        val beamAlpha = when {
            listenMorph > 0.05f -> listenMorph * (0.72f + 0.28f * envMain)
            busyMorph > 0.05f -> busyMorph * 0.85f
            doneMorph > 0.05f -> doneMorph * (1f - rippleProgress * 0.45f) * 0.72f
            idleMorph > 0.05f -> idleMorph * 0.34f
            else -> 0f
        }
        if (beamAlpha < 0.02f) return

        borderPath.reset()
        borderPath.addRoundRect(r, radius, radius, Path.Direction.CW)
        borderMeasure.setPath(borderPath, false)
        val perim = borderMeasure.length
        if (perim <= 0f) return

        val speed = when {
            busyMorph > 0.2f -> 0.62f
            listenMorph > 0.2f -> 0.28f + envMain * 0.24f
            else -> 0.14f
        }
        val headFrac = (phaseTime * speed) % 1f
        val beamLenFrac = if (listenMorph > 0.2f || busyMorph > 0.2f) 0.20f else 0.24f

        // Primary warm-sand to ivory beam
        drawSingleBeam(
            canvas = canvas,
            perim = perim,
            headDist = headFrac * perim,
            beamLen = beamLenFrac * perim,
            baseR = 212, baseG = 163, baseB = 115,
            headR = 250, headG = 246, headB = 240,
            alphaScale = beamAlpha
        )

        // Subtle opposing cool-pearl beam when actively listening (Magic UI dual-beam pattern)
        if (listenMorph > 0.15f) {
            drawSingleBeam(
                canvas = canvas,
                perim = perim,
                headDist = ((headFrac + 0.5f) % 1f) * perim,
                beamLen = 0.16f * perim,
                baseR = 168, baseG = 168, baseB = 182,
                headR = 244, headG = 244, headB = 246,
                alphaScale = listenMorph * (0.42f + 0.28f * envMain)
            )
        }
    }

    private fun drawSingleBeam(
        canvas: Canvas,
        perim: Float,
        headDist: Float,
        beamLen: Float,
        baseR: Int,
        baseG: Int,
        baseB: Int,
        headR: Int,
        headG: Int,
        headB: Int,
        alphaScale: Float
    ) {
        val segLen = beamLen / BEAM_SEGMENTS
        for (i in 0 until BEAM_SEGMENTS) {
            val t = (i + 1).toFloat() / BEAM_SEGMENTS // 0 -> tail, 1 -> head
            var start = headDist - beamLen + i * segLen
            var end = start + segLen * 1.15f // slight overlap eliminates hairline seams

            // Wrap seamlessly around perimeter boundary
            while (start < 0f) {
                start += perim
                end += perim
            }
            start %= perim
            end %= perim

            val eased = t * t
            val rC = (baseR + (headR - baseR) * eased).toInt()
            val gC = (baseG + (headG - baseG) * eased).toInt()
            val bC = (baseB + (headB - baseB) * eased).toInt()
            beamPaint.color = Color.argb((eased * alphaScale * 245f).toInt().coerceIn(0, 255), rC, gC, bC)
            beamPaint.strokeWidth = dp(0.75f + 0.65f * t)

            beamSegPath.reset()
            if (end >= start) {
                borderMeasure.getSegment(start, end, beamSegPath, true)
            } else {
                borderMeasure.getSegment(start, perim, beamSegPath, true)
                borderMeasure.getSegment(0f, end, beamSegPath, true)
            }
            canvas.drawPath(beamSegPath, beamPaint)
        }
    }

    private fun drawIdleMark(canvas: Canvas, r: RectF, alpha: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val breathe = (0.5f + 0.5f * sin(phaseTime * 2.0f)).toFloat()

        val barW = dp(2.4f)
        val gap = dp(5.2f)
        val sideColor = if (state == PillVisualState.IDLE) Color.parseColor("#ECECF0") else Color.parseColor("#6E6E78")
        val midColor = if (state == PillVisualState.IDLE) Color.parseColor("#D4A373") else Color.parseColor("#5A5A64")

        iconFillPaint.color = sideColor
        iconFillPaint.alpha = (alpha * 235f).toInt()
        drawRoundedBar(canvas, cx - gap, cy, barW, dp(7.0f) + dp(1.4f) * breathe)
        drawRoundedBar(canvas, cx + gap, cy, barW, dp(7.0f) + dp(1.4f) * breathe)

        iconFillPaint.color = midColor
        iconFillPaint.alpha = (alpha * 255f).toInt()
        drawRoundedBar(canvas, cx, cy, barW, dp(13.5f) + dp(2.2f) * breathe)
    }

    private fun drawListeningMinimal(canvas: Canvas, r: RectF, alpha: Float) {
        val cy = r.centerY()

        // Left cancel glyph (bare crisp hairline ×, subtle press fill)
        val cancelCx = r.left + dp(19.5f)
        val cancelPressed = pressed && pressedZone == TouchZone.CANCEL && !dragging
        if (cancelPressed) {
            iconFillPaint.color = Color.argb((alpha * 38f).toInt(), 255, 255, 255)
            canvas.drawCircle(cancelCx, cy, dp(11f), iconFillPaint)
        }
        iconStrokePaint.color = Color.argb((alpha * if (cancelPressed) 245f else 175f).toInt(), 220, 220, 228)
        iconStrokePaint.strokeWidth = dp(1.55f)
        val xSize = dp(3.7f)
        canvas.drawLine(cancelCx - xSize, cy - xSize, cancelCx + xSize, cy + xSize, iconStrokePaint)
        canvas.drawLine(cancelCx - xSize, cy + xSize, cancelCx + xSize, cy - xSize, iconStrokePaint)

        // Center: minimal 3-strand matte silk Siri-inspired wave thread
        val waveLeft = r.left + dp(34f)
        val waveRight = r.right - dp(34f)
        if (waveRight - waveLeft > dp(16f)) {
            drawMinimalWaveThread(canvas, waveLeft, waveRight, cy, alpha)
        }

        // Right stop control: compact matte warm-sand circle with crisp square glyph
        val stopCx = r.right - dp(19.5f)
        val stopPressed = pressed && pressedZone == TouchZone.STOP && !dragging
        canvas.save()
        if (stopPressed) {
            canvas.scale(0.90f, 0.90f, stopCx, cy)
        }
        iconFillPaint.color = Color.argb((alpha * 255f).toInt(), 212, 163, 115)
        canvas.drawCircle(stopCx, cy, dp(10.8f), iconFillPaint)
        val sq = dp(3.4f)
        iconFillPaint.color = Color.argb((alpha * 255f).toInt(), 17, 17, 20)
        canvas.drawRoundRect(stopCx - sq, cy - sq, stopCx + sq, cy + sq, dp(1.1f), dp(1.1f), iconFillPaint)
        canvas.restore()
    }

    private fun drawMinimalWaveThread(
        canvas: Canvas,
        left: Float,
        right: Float,
        cy: Float,
        alpha: Float
    ) {
        val widthPx = right - left
        val maxHalfAmp = pillHeight * 0.31f
        val breath = (0.5f + 0.5f * sin(phaseTime * 2.4f)).toFloat()
        val quietFloor = 0.14f + 0.05f * breath

        for (k in WAVE_SPECS.indices) {
            val spec = WAVE_SPECS[k]
            val band = if (spec.useLowBand) envLow else envMain
            val energy = (quietFloor + band * spec.boost).coerceIn(0.08f, 1.0f)
            val ampPx = maxHalfAmp * spec.ampWeight * energy
            val pA = wavePhase * spec.speed + spec.phaseOffset
            val pB = -wavePhase * (spec.speed * 0.65f) + spec.phaseOffset * 1.4f

            for (i in 0..WAVE_SAMPLES) {
                val u = i.toFloat() / WAVE_SAMPLES
                val s = sin(u * PI).toFloat()
                val env = s * s * (0.35f + 0.65f * s)
                val theta = u * (2f * PI.toFloat())
                sampleX[i] = left + u * widthPx
                sampleY[i] = cy + env * ampPx * (
                    0.72f * sin(theta * spec.freq + pA) +
                        0.28f * sin(theta * (spec.freq * 1.85f) + pB)
                    )
            }

            val path = wavePaths[k]
            path.reset()
            path.moveTo(sampleX[0], sampleY[0])
            for (i in 1 until WAVE_SAMPLES) {
                val mx = (sampleX[i] + sampleX[i + 1]) * 0.5f
                val my = (sampleY[i] + sampleY[i + 1]) * 0.5f
                path.quadTo(sampleX[i], sampleY[i], mx, my)
            }
            path.lineTo(sampleX[WAVE_SAMPLES], sampleY[WAVE_SAMPLES])

            wavePaint.color = spec.color
            wavePaint.strokeWidth = dp(spec.strokeDp)
            wavePaint.alpha = (alpha * (spec.baseAlpha + band * spec.ampAlphaBoost) * 255f)
                .toInt()
                .coerceIn(0, 255)
            canvas.drawPath(path, wavePaint)
        }
    }

    private fun drawBusyMinimal(canvas: Canvas, r: RectF, alpha: Float) {
        val cy = r.centerY()
        val spinCx = r.left + dp(19f)
        val sr = dp(6.2f)

        // Subtle track + crisp single orbital arc
        iconStrokePaint.color = Color.argb((alpha * 48f).toInt(), 255, 255, 255)
        iconStrokePaint.strokeWidth = dp(1.5f)
        canvas.drawCircle(spinCx, cy, sr, iconStrokePaint)

        iconStrokePaint.color = Color.argb((alpha * 240f).toInt(), 212, 163, 115)
        val sweepStart = (phaseTime * 285f) % 360f
        canvas.drawArc(spinCx - sr, cy - sr, spinCx + sr, cy + sr, sweepStart, 110f, false, iconStrokePaint)

        val text = statusText.ifEmpty { if (state == PillVisualState.LOADING) "Loading" else "Finishing" }
        val textX = spinCx + dp(13.5f)
        val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f

        // Magic UI Animated Shiny Text sweep
        labelPaint.alpha = (alpha * 205f).toInt()
        canvas.drawText(text, textX, textY, labelPaint)

        val textW = labelPaint.measureText(text)
        val cycle = (phaseTime * 0.9f) % 1.45f
        val shimmerX = textX - dp(20f) + cycle * (textW + dp(40f))
        shimmerMatrix.setTranslate(shimmerX, 0f)
        textShimmerShader.setLocalMatrix(shimmerMatrix)
        shimmerTextPaint.shader = textShimmerShader
        shimmerTextPaint.alpha = (alpha * 230f).toInt()
        canvas.drawText(text, textX, textY, shimmerTextPaint)
        shimmerTextPaint.shader = null
        labelPaint.alpha = 255
    }

    private fun drawDoneMinimal(canvas: Canvas, r: RectF, alpha: Float) {
        val cy = r.centerY()
        val iconCx = r.left + dp(19f)
        val eased = 1f - (1f - doneProgress) * (1f - doneProgress) * (1f - doneProgress)

        checkFullPath.reset()
        checkFullPath.moveTo(iconCx - dp(4.5f), cy + dp(0.3f))
        checkFullPath.lineTo(iconCx - dp(1.2f), cy + dp(3.6f))
        checkFullPath.lineTo(iconCx + dp(4.8f), cy - dp(3.3f))

        checkMeasure.setPath(checkFullPath, false)
        checkDrawPath.reset()
        checkMeasure.getSegment(0f, checkMeasure.length * eased, checkDrawPath, true)

        iconStrokePaint.color = Color.argb((alpha * 255f).toInt(), 212, 163, 115)
        iconStrokePaint.strokeWidth = dp(1.85f)
        canvas.drawPath(checkDrawPath, iconStrokePaint)

        val text = statusText.ifEmpty { "Done" }
        val slideY = (1f - eased) * dp(3f)
        labelPaint.alpha = (alpha * (0.35f + 0.65f * eased) * 245f).toInt().coerceIn(0, 255)
        val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f + slideY
        canvas.drawText(text, iconCx + dp(13f), textY, labelPaint)
        labelPaint.alpha = 255
    }

    private fun drawErrorMinimal(canvas: Canvas, r: RectF, alpha: Float) {
        val cy = r.centerY()
        val iconCx = r.left + dp(19f)

        iconFillPaint.color = Color.argb((alpha * 255f).toInt(), 224, 122, 95)
        canvas.drawCircle(iconCx, cy, dp(3.2f), iconFillPaint)

        val text = statusText.ifEmpty { "Error" }
        labelPaint.alpha = (alpha * 245f).toInt()
        val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(text, iconCx + dp(11f), textY, labelPaint)
        labelPaint.alpha = 255
    }

    private fun drawRoundedBar(canvas: Canvas, cx: Float, cy: Float, w: Float, h: Float) {
        val hw = w / 2f
        val hh = h / 2f
        canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh, hw, hw, iconFillPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downLocalX = event.x
                dragging = false
                pressed = true
                pressedZone = resolveTouchZone(event.x)
                postInvalidateOnAnimation()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    dragging = true
                    pressed = false
                    pressedZone = TouchZone.NONE
                    onDragStart()
                    postInvalidateOnAnimation()
                }
                if (dragging) {
                    onDragMove(event.rawX, event.rawY)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                pressed = false
                pressedZone = TouchZone.NONE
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
                pressed = false
                pressedZone = TouchZone.NONE
                if (dragging) {
                    onDragEnd(event.rawX, event.rawY)
                    dragging = false
                }
                postInvalidateOnAnimation()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun resolveTouchZone(localX: Float): TouchZone {
        if (state != PillVisualState.LISTENING) return TouchZone.BODY
        val relX = localX - pillRect.left
        return if (relX < dp(38f)) TouchZone.CANCEL else TouchZone.STOP
    }

    private fun handleTap(localX: Float) {
        if (state == PillVisualState.LISTENING) {
            val relX = localX - pillRect.left
            if (relX < dp(38f)) onCancelTap() else onStopTap()
        } else {
            onMicTap()
        }
    }

    private enum class TouchZone {
        NONE, BODY, CANCEL, STOP
    }

    private data class WaveSpec(
        val color: Int,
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

    companion object {
        private const val WAVE_SAMPLES = 36
        private const val BEAM_SEGMENTS = 12

        // 3 minimal matte silk strands echoing Penut Flow's warm-sand & ivory palette
        private val WAVE_SPECS = arrayOf(
            WaveSpec(
                color = Color.parseColor("#8A8A98"),
                freq = 1.65f,
                speed = -1.15f,
                ampWeight = 0.72f,
                boost = 0.80f,
                phaseOffset = 2.15f,
                strokeDp = 1.0f,
                baseAlpha = 0.24f,
                ampAlphaBoost = 0.26f,
                useLowBand = true
            ),
            WaveSpec(
                color = Color.parseColor("#F4F4F6"),
                freq = 2.10f,
                speed = 1.48f,
                ampWeight = 0.90f,
                boost = 0.92f,
                phaseOffset = 0.75f,
                strokeDp = 1.15f,
                baseAlpha = 0.36f,
                ampAlphaBoost = 0.36f,
                useLowBand = false
            ),
            WaveSpec(
                color = Color.parseColor("#D4A373"),
                freq = 1.45f,
                speed = 1.05f,
                ampWeight = 1.00f,
                boost = 0.96f,
                phaseOffset = 0.00f,
                strokeDp = 1.45f,
                baseAlpha = 0.62f,
                ampAlphaBoost = 0.36f,
                useLowBand = false
            )
        )
    }
}
