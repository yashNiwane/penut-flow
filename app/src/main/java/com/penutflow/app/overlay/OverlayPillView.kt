package com.penutflow.app.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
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
    private var amplitude: Float = 0f
    private var smoothAmp: Float = 0f
    private var phaseTime: Float = 0f
    private var lastFrameMs: Long = 0L

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
    }
    private val strokeIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.8f)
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
        color = Color.parseColor("#E4E4E8")
        textSize = dp(12f)
    }

    private val rect = RectF()
    private val checkPath = Path()

    private val pillHeight = dp(46f)
    private val captionGap = dp(8f)
    private val captionHeight = dp(32f)

    fun updateState(
        newState: PillVisualState,
        newStatus: String,
        newLiveText: String,
        newAmplitude: Float
    ) {
        val sizeChanged = (newState != state) ||
            (newLiveText.isNotEmpty() != liveText.isNotEmpty())
        state = newState
        statusText = newStatus
        liveText = newLiveText
        amplitude = newAmplitude.coerceIn(0f, 1f)
        if (sizeChanged) {
            requestLayout()
        }
        invalidate()
    }

    fun wantsCaption(): Boolean = state == PillVisualState.LISTENING && liveText.isNotBlank()

    fun pillWidthPx(): Int {
        return when (state) {
            PillVisualState.IDLE, PillVisualState.IDLE_NO_MODEL -> dp(46f).toInt()
            PillVisualState.LISTENING -> dp(164f).toInt()
            PillVisualState.LOADING, PillVisualState.PROCESSING -> dp(116f).toInt()
            PillVisualState.DONE, PillVisualState.ERROR -> dp(122f).toInt()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (wantsCaption()) {
            max(pillWidthPx(), dp(210f).toInt())
        } else {
            pillWidthPx()
        }
        val h = if (wantsCaption()) {
            (pillHeight + captionGap + captionHeight).toInt()
        } else {
            pillHeight.toInt()
        }
        setMeasuredDimension(w + dp(4f).toInt(), h + dp(4f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.currentTimeMillis()
        if (lastFrameMs == 0L) lastFrameMs = now
        val dt = ((now - lastFrameMs).coerceIn(1L, 60L)) / 1000f
        lastFrameMs = now
        phaseTime += dt
        smoothAmp += (amplitude - smoothAmp) * 0.28f

        val pad = dp(2f)
        var topOffset = pad

        if (wantsCaption()) {
            rect.set(pad, topOffset, width - pad, topOffset + captionHeight)
            bgPaint.color = Color.parseColor("#EB121215")
            borderPaint.color = Color.parseColor("#2B2B33")
            canvas.drawRoundRect(rect, dp(12f), dp(12f), bgPaint)
            canvas.drawRoundRect(rect, dp(12f), dp(12f), borderPaint)

            val avail = (rect.width() - dp(20f)).coerceAtLeast(10f)
            val ellipsized = TextUtils.ellipsize(
                liveText.replace('\n', ' '),
                captionPaint,
                avail,
                TextUtils.TruncateAt.START
            ).toString()
            val textY = rect.centerY() - (captionPaint.descent() + captionPaint.ascent()) / 2f
            canvas.drawText(ellipsized, rect.left + dp(10f), textY, captionPaint)
            topOffset += captionHeight + captionGap
        }

        val pw = pillWidthPx().toFloat()
        val left = (width - pw) / 2f
        rect.set(left, topOffset, left + pw, topOffset + pillHeight)

        // Elevated obsidian surface with subtle warm sand outline while listening
        bgPaint.color = Color.parseColor("#F0131316")
        borderPaint.color = when (state) {
            PillVisualState.LISTENING -> Color.parseColor("#8CD4A373")
            PillVisualState.ERROR -> Color.parseColor("#8CE07A5F")
            PillVisualState.DONE -> Color.parseColor("#66D4A373")
            else -> Color.parseColor("#34343C")
        }
        val radius = pillHeight / 2f
        canvas.drawRoundRect(rect, radius, radius, bgPaint)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        when (state) {
            PillVisualState.IDLE, PillVisualState.IDLE_NO_MODEL -> drawIdle(canvas, rect)
            PillVisualState.LISTENING -> drawListening(canvas, rect)
            PillVisualState.LOADING, PillVisualState.PROCESSING -> drawProcessing(canvas, rect)
            PillVisualState.DONE -> drawDone(canvas, rect)
            PillVisualState.ERROR -> drawError(canvas, rect)
        }

        if (state == PillVisualState.LISTENING ||
            state == PillVisualState.LOADING ||
            state == PillVisualState.PROCESSING
        ) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawIdle(canvas: Canvas, r: RectF) {
        val cx = r.centerX()
        val cy = r.centerY()
        // Minimal 3-bar audio mark matching app icon
        barPaint.color = Color.parseColor("#F4F4F6")
        val barW = dp(3f)
        val gap = dp(6.2f)
        drawRoundedBar(canvas, cx - gap, cy, barW, dp(10f))
        barPaint.color = if (state == PillVisualState.IDLE) {
            Color.parseColor("#D4A373")
        } else {
            Color.parseColor("#6B6B76")
        }
        drawRoundedBar(canvas, cx, cy, barW, dp(18f))
        barPaint.color = Color.parseColor("#F4F4F6")
        drawRoundedBar(canvas, cx + gap, cy, barW, dp(10f))

        // Tiny readiness dot
        dotPaint.color = if (state == PillVisualState.IDLE) {
            Color.parseColor("#D4A373")
        } else {
            Color.parseColor("#73737E")
        }
        canvas.drawCircle(r.right - dp(9.5f), r.top + dp(9.5f), dp(2.4f), dotPaint)
    }

    private fun drawListening(canvas: Canvas, r: RectF) {
        val cy = r.centerY()
        // Cancel button (left)
        val cancelCx = r.left + dp(25f)
        strokeIconPaint.color = Color.parseColor("#9A9AA6")
        val xSize = dp(4.8f)
        canvas.drawLine(cancelCx - xSize, cy - xSize, cancelCx + xSize, cy + xSize, strokeIconPaint)
        canvas.drawLine(cancelCx - xSize, cy + xSize, cancelCx + xSize, cy - xSize, strokeIconPaint)

        // Reactive 5-bar waveform (center)
        val waveCx = r.centerX()
        val spacing = dp(8.5f)
        val barW = dp(3.1f)
        barPaint.color = Color.parseColor("#D4A373")
        for (i in -2..2) {
            val weight = when (abs(i)) {
                0 -> 1.0f
                1 -> 0.78f
                else -> 0.52f
            }
            val wave = (0.35f + 0.65f * abs(sin(phaseTime * 6.5f + i * 0.9f))).toFloat()
            val h = dp(5.5f) + dp(18f) * weight * max(0.18f, smoothAmp * 1.15f + 0.14f * wave)
            drawRoundedBar(canvas, waveCx + i * spacing, cy, barW, h)
        }

        // Done / stop button (right)
        val stopCx = r.right - dp(25f)
        dotPaint.color = Color.parseColor("#D4A373")
        canvas.drawCircle(stopCx, cy, dp(13f), dotPaint)
        val sq = dp(4.5f)
        barPaint.color = Color.parseColor("#111114")
        canvas.drawRoundRect(stopCx - sq, cy - sq, stopCx + sq, cy + sq, dp(1.5f), dp(1.5f), barPaint)
    }

    private fun drawProcessing(canvas: Canvas, r: RectF) {
        val cy = r.centerY()
        val spinCx = r.left + dp(24f)
        val sr = dp(7.5f)
        strokeIconPaint.color = Color.parseColor("#D4A373")
        val sweepStart = (phaseTime * 280f) % 360f
        canvas.drawArc(spinCx - sr, cy - sr, spinCx + sr, cy + sr, sweepStart, 220f, false, strokeIconPaint)

        val text = statusText.ifEmpty { "Working" }
        val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(text, spinCx + dp(16f), textY, labelPaint)
    }

    private fun drawDone(canvas: Canvas, r: RectF) {
        val cy = r.centerY()
        val iconCx = r.left + dp(24f)
        strokeIconPaint.color = Color.parseColor("#D4A373")
        checkPath.reset()
        checkPath.moveTo(iconCx - dp(5.5f), cy + dp(0.5f))
        checkPath.lineTo(iconCx - dp(1.5f), cy + dp(4.5f))
        checkPath.lineTo(iconCx + dp(6f), cy - dp(4f))
        canvas.drawPath(checkPath, strokeIconPaint)

        val text = statusText.ifEmpty { "Done" }
        val textY = cy - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(text, iconCx + dp(15f), textY, labelPaint)
    }

    private fun drawError(canvas: Canvas, r: RectF) {
        val cy = r.centerY()
        val iconCx = r.left + dp(23f)
        dotPaint.color = Color.parseColor("#E07A5F")
        canvas.drawCircle(iconCx, cy, dp(3.5f), dotPaint)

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
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    onDragEnd(event.rawX, event.rawY)
                    dragging = false
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    private fun handleTap(localX: Float) {
        if (state == PillVisualState.LISTENING) {
            val pw = pillWidthPx().toFloat()
            val pillLeft = (width - pw) / 2f
            val relX = localX - pillLeft
            when {
                relX < dp(48f) -> onCancelTap()
                relX > pw - dp(50f) -> onStopTap()
                else -> onStopTap()
            }
        } else {
            onMicTap()
        }
    }
}
