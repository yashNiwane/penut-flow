package com.penutflow.app.service

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ImeState(
    val visible: Boolean = false,
    val keyboardTopPx: Int = 0
)

/**
 * Tracks soft keyboard (IME) visibility and provides real-time live typing
 * directly into the currently focused editable field across apps.
 */
class PenutAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val rect = Rect()

    private var pendingHideRunnable: Runnable? = null

    private data class LiveSession(
        val windowId: Int,
        val prefix: String,
        val suffix: String,
        val leadingSpace: String,
        val trailingSpace: String,
        var lastWrittenFull: String,
        var lastPartialText: String = "",
        var lastUpdateMs: Long = 0L,
        var setTextSupported: Boolean = true,
        var hasWrittenAnything: Boolean = false
    )

    @Volatile
    private var liveSession: LiveSession? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _serviceRunning.value = true
        updateImeStateImmediate()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> {
                scheduleImeCheck()
            }
            else -> Unit
        }
    }

    override fun onInterrupt() {
        // No persistent feedback owned by this service.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacksAndMessages(null)
        liveSession = null
        if (instance === this) {
            instance = null
            _serviceRunning.value = false
            _imeState.value = ImeState(visible = false, keyboardTopPx = 0)
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        liveSession = null
        if (instance === this) {
            instance = null
            _serviceRunning.value = false
            _imeState.value = ImeState(visible = false, keyboardTopPx = 0)
        }
        super.onDestroy()
    }

    private fun scheduleImeCheck() {
        val (visible, topPx) = detectIme()
        if (visible) {
            pendingHideRunnable?.let { handler.removeCallbacks(it) }
            pendingHideRunnable = null
            val current = _imeState.value
            if (!current.visible || kotlin.math.abs(current.keyboardTopPx - topPx) > 12) {
                _imeState.value = ImeState(visible = true, keyboardTopPx = topPx)
            }
        } else {
            // Short debounce prevents flickering during rapid focus switches between input fields
            if (pendingHideRunnable == null && _imeState.value.visible) {
                val r = Runnable {
                    pendingHideRunnable = null
                    val (stillHiddenCheckVisible, latestTop) = detectIme()
                    if (!stillHiddenCheckVisible) {
                        _imeState.value = ImeState(visible = false, keyboardTopPx = 0)
                    } else {
                        _imeState.value = ImeState(visible = true, keyboardTopPx = latestTop)
                    }
                }
                pendingHideRunnable = r
                handler.postDelayed(r, 180L)
            }
        }
    }

    private fun updateImeStateImmediate() {
        val (visible, topPx) = detectIme()
        _imeState.value = ImeState(visible = visible, keyboardTopPx = if (visible) topPx else 0)
    }

    private fun detectIme(): Pair<Boolean, Int> {
        val windowList = windows ?: return false to 0
        var imeTop = 0
        var found = false
        for (win in windowList) {
            if (win.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                win.getBoundsInScreen(rect)
                // Guard against zero-height hidden IME windows some OEM keyboards retain
                if (rect.height() > 120) {
                    imeTop = rect.top
                    found = true
                    break
                }
            }
        }
        return found to imeTop
    }

    private fun startLiveInternal(): Boolean {
        val node = findFocusedEditableNode() ?: return false
        return try {
            val existing = readNodeText(node)
            val selStart = node.textSelectionStart
            val selEnd = node.textSelectionEnd
            val hasSelection = selStart in 0..existing.length && selEnd in 0..existing.length
            val start = if (hasSelection) minOf(selStart, selEnd) else existing.length
            val end = if (hasSelection) maxOf(selStart, selEnd) else existing.length

            val prefix = existing.substring(0, start)
            val suffix = existing.substring(end)
            val leadingSpace = if (prefix.isNotEmpty() && !prefix.last().isWhitespace()) " " else ""
            val trailingSpace = if (suffix.isNotEmpty() && !suffix.first().isWhitespace()) " " else ""

            liveSession = LiveSession(
                windowId = node.windowId,
                prefix = prefix,
                suffix = suffix,
                leadingSpace = leadingSpace,
                trailingSpace = trailingSpace,
                lastWrittenFull = existing
            )
            true
        } catch (_: Throwable) {
            liveSession = null
            false
        }
    }

    private fun updateLiveInternal(rawText: String, force: Boolean): Boolean {
        val session = liveSession ?: return false
        if (!session.setTextSupported) return false

        val clean = rawText.trim()
        val now = System.currentTimeMillis()
        if (!force && (clean == session.lastPartialText || now - session.lastUpdateMs < 95L)) {
            return session.hasWrittenAnything
        }

        val node = findFocusedEditableNode() ?: return false
        if (node.windowId != session.windowId) {
            return false
        }

        return try {
            val inserted = if (clean.isEmpty()) {
                ""
            } else {
                val lead = if (clean.first().isWhitespace()) "" else session.leadingSpace
                val trail = if (clean.last().isWhitespace()) "" else session.trailingSpace
                "$lead$clean$trail"
            }
            val updated = session.prefix + inserted + session.suffix
            val cursor = session.prefix.length +
                (if (clean.isNotEmpty() && !clean.first().isWhitespace()) session.leadingSpace.length else 0) +
                clean.length

            val ok = applySetText(node, updated, cursor)
            if (ok) {
                session.lastWrittenFull = updated
                session.lastPartialText = clean
                session.lastUpdateMs = now
                if (clean.isNotEmpty()) session.hasWrittenAnything = true
            } else if (!session.hasWrittenAnything) {
                // Node rejects ACTION_SET_TEXT (e.g., WebView/Chrome): wait for finish and paste once
                session.setTextSupported = false
            }
            ok
        } catch (_: Throwable) {
            false
        }
    }

    private fun finishLiveInternal(rawFinalText: String): Boolean {
        val session = liveSession
        liveSession = null
        val text = rawFinalText.trim()
        if (text.isEmpty()) {
            // If we streamed draft words but final result is empty, restore original field content
            if (session != null && session.hasWrittenAnything && session.setTextSupported) {
                val node = findFocusedEditableNode()
                if (node != null && node.windowId == session.windowId) {
                    applySetText(node, session.prefix + session.suffix, session.prefix.length)
                }
            }
            return false
        }

        if (session != null) {
            val node = findFocusedEditableNode()
            if (node != null && node.windowId == session.windowId) {
                val lead = if (text.first().isWhitespace()) "" else session.leadingSpace
                val trail = if (text.last().isWhitespace()) "" else session.trailingSpace
                val inserted = "$lead$text$trail"
                if (session.setTextSupported) {
                    val updated = session.prefix + inserted + session.suffix
                    val cursor = session.prefix.length + lead.length + text.length
                    if (applySetText(node, updated, cursor)) {
                        return true
                    }
                }
                return pasteViaClipboard(node, inserted)
            }
        }
        return performInsert(text)
    }

    private fun cancelLiveInternal() {
        val session = liveSession ?: return
        liveSession = null
        if (!session.hasWrittenAnything || !session.setTextSupported) return
        val node = findFocusedEditableNode() ?: return
        if (node.windowId != session.windowId) return
        try {
            applySetText(node, session.prefix + session.suffix, session.prefix.length)
        } catch (_: Throwable) {
        }
    }

    private fun performInsert(rawText: String): Boolean {
        val text = rawText.trim()
        if (text.isEmpty()) return false

        val node = findFocusedEditableNode() ?: return false
        return try {
            val existing = readNodeText(node)
            val selStart = node.textSelectionStart
            val selEnd = node.textSelectionEnd
            val hasSelection = selStart in 0..existing.length && selEnd in 0..existing.length
            val start = if (hasSelection) minOf(selStart, selEnd) else existing.length
            val end = if (hasSelection) maxOf(selStart, selEnd) else existing.length

            val prefix = existing.substring(0, start)
            val suffix = existing.substring(end)
            val leadingSpace = if (prefix.isNotEmpty() && !prefix.last().isWhitespace() && !text.first().isWhitespace()) " " else ""
            val trailingSpace = if (suffix.isNotEmpty() && !suffix.first().isWhitespace() && !text.last().isWhitespace()) " " else ""
            val inserted = "$leadingSpace$text$trailingSpace"
            val updated = prefix + inserted + suffix
            val newCursor = prefix.length + leadingSpace.length + text.length

            if (applySetText(node, updated, newCursor)) {
                true
            } else {
                pasteViaClipboard(node, inserted)
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun readNodeText(node: AccessibilityNodeInfo): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && node.isShowingHintText) {
            ""
        } else {
            node.text?.toString().orEmpty()
        }
    }

    private fun applySetText(node: AccessibilityNodeInfo, updated: String, cursor: Int): Boolean {
        val setArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
        if (ok) {
            val selArgs = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
        }
        return ok
    }

    private fun pasteViaClipboard(node: AccessibilityNodeInfo, text: String): Boolean {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        cm.setPrimaryClip(ClipData.newPlainText("Penut Flow", text))
        return node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    private fun findFocusedEditableNode(): AccessibilityNodeInfo? {
        val activeRoot = rootInActiveWindow
        activeRoot?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused ->
            if (focused.isEditable) return focused
        }
        val windowList = windows ?: return null
        for (window in windowList) {
            if (window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
                window.type == AccessibilityWindowInfo.TYPE_SYSTEM
            ) {
                continue
            }
            val root = window.root ?: continue
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null && focused.isEditable) {
                return focused
            }
        }
        return null
    }

    companion object {
        @Volatile
        private var instance: PenutAccessibilityService? = null

        private val _serviceRunning = MutableStateFlow(false)
        val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

        private val _imeState = MutableStateFlow(ImeState())
        val imeState: StateFlow<ImeState> = _imeState.asStateFlow()

        val isRunning: Boolean
            get() = instance != null

        fun refreshIme() {
            instance?.updateImeStateImmediate()
        }

        fun beginLiveSession(): Boolean = instance?.startLiveInternal() ?: false

        fun updateLiveSession(text: String, force: Boolean = false): Boolean =
            instance?.updateLiveInternal(text, force) ?: false

        fun finishLiveSession(finalText: String): Boolean =
            instance?.finishLiveInternal(finalText) ?: false

        fun cancelLiveSession() {
            instance?.cancelLiveInternal()
        }

        fun insertText(text: String): Boolean = instance?.performInsert(text) ?: false
    }
}
