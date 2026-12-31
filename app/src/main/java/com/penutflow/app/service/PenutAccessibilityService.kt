package com.penutflow.app.service

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class PenutAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Focus lookup runs on-demand during dictation finish to stay idle and battery-friendly.
    }

    override fun onInterrupt() {
        // No persistent speech/audio feedback owned by this service.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun performInsert(rawText: String): Boolean {
        val text = rawText.trim()
        if (text.isEmpty()) return false

        val node = findFocusedEditableNode() ?: return false
        return try {
            val existing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && node.isShowingHintText) {
                ""
            } else {
                node.text?.toString().orEmpty()
            }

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

            val setArgs = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated)
            }
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)) {
                val selArgs = Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, newCursor)
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, newCursor)
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
                true
            } else {
                // Fallback for WebViews and custom editors that reject ACTION_SET_TEXT
                pasteViaClipboard(node, inserted)
            }
        } catch (_: Throwable) {
            false
        }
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

        val isRunning: Boolean
            get() = instance != null

        fun insertText(text: String): Boolean {
            return instance?.performInsert(text) ?: false
        }
    }
}
