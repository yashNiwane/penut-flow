package com.penutflow.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val id: Long,
    val text: String,
    val langBadge: String,
    val timestampMs: Long
)

enum class InsertMode(val id: String, val label: String) {
    AUTO("auto", "Auto-insert"),
    COPY("copy", "Copy only");

    companion object {
        fun fromId(id: String?): InsertMode = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class OverlayMode(val id: String, val label: String) {
    KEYBOARD("keyboard", "Keyboard"),
    ALWAYS("always", "Always");

    companion object {
        fun fromId(id: String?): OverlayMode = entries.firstOrNull { it.id == id } ?: KEYBOARD
    }
}

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("penut_flow_prefs", Context.MODE_PRIVATE)

    private val _onboardingDone = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING_DONE, false))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone.asStateFlow()

    private val _activePackId = MutableStateFlow(prefs.getString(KEY_ACTIVE_PACK, null))
    val activePackId: StateFlow<String?> = _activePackId.asStateFlow()

    private val _activeLangCode = MutableStateFlow(prefs.getString(KEY_ACTIVE_LANG, null))
    val activeLangCode: StateFlow<String?> = _activeLangCode.asStateFlow()

    private val _beamWidth = MutableStateFlow(prefs.getInt(KEY_BEAM, 4))
    val beamWidth: StateFlow<Int> = _beamWidth.asStateFlow()

    private val _useParagraphs = MutableStateFlow(prefs.getBoolean(KEY_PARAGRAPHS, true))
    val useParagraphs: StateFlow<Boolean> = _useParagraphs.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(prefs.getBoolean(KEY_HAPTICS, true))
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    private val _insertMode = MutableStateFlow(InsertMode.fromId(prefs.getString(KEY_INSERT_MODE, InsertMode.AUTO.id)))
    val insertMode: StateFlow<InsertMode> = _insertMode.asStateFlow()

    private val _overlayMode = MutableStateFlow(OverlayMode.fromId(prefs.getString(KEY_OVERLAY_MODE, OverlayMode.KEYBOARD.id)))
    val overlayMode: StateFlow<OverlayMode> = _overlayMode.asStateFlow()

    private val _overlayDesired = MutableStateFlow(prefs.getBoolean(KEY_OVERLAY_DESIRED, false))
    val overlayDesired: StateFlow<Boolean> = _overlayDesired.asStateFlow()

    private val _hasCustomOverlayPos = MutableStateFlow(prefs.getBoolean(KEY_OVERLAY_CUSTOM, false))
    val hasCustomOverlayPos: StateFlow<Boolean> = _hasCustomOverlayPos.asStateFlow()

    private val _history = MutableStateFlow(readHistory())
    val history: StateFlow<List<HistoryItem>> = _history.asStateFlow()

    fun setOnboardingDone(done: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply()
        _onboardingDone.value = done
    }

    fun setActiveLanguage(packId: String?, langCode: String?) {
        prefs.edit()
            .putString(KEY_ACTIVE_PACK, packId)
            .putString(KEY_ACTIVE_LANG, langCode)
            .apply()
        _activePackId.value = packId
        _activeLangCode.value = langCode
    }

    fun setBeamWidth(beam: Int) {
        prefs.edit().putInt(KEY_BEAM, beam).apply()
        _beamWidth.value = beam
    }

    fun setUseParagraphs(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PARAGRAPHS, enabled).apply()
        _useParagraphs.value = enabled
    }

    fun setHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
        _hapticsEnabled.value = enabled
    }

    fun setInsertMode(mode: InsertMode) {
        prefs.edit().putString(KEY_INSERT_MODE, mode.id).apply()
        _insertMode.value = mode
    }

    fun setOverlayMode(mode: OverlayMode) {
        prefs.edit().putString(KEY_OVERLAY_MODE, mode.id).apply()
        _overlayMode.value = mode
    }

    fun setOverlayDesired(desired: Boolean) {
        prefs.edit().putBoolean(KEY_OVERLAY_DESIRED, desired).apply()
        _overlayDesired.value = desired
    }

    fun saveCustomOverlayAnchor(centerX: Int, bottomY: Int) {
        prefs.edit()
            .putBoolean(KEY_OVERLAY_CUSTOM, true)
            .putInt(KEY_OVERLAY_CENTER_X, centerX)
            .putInt(KEY_OVERLAY_BOTTOM_Y, bottomY)
            .apply()
        _hasCustomOverlayPos.value = true
    }

    fun resetOverlayPosition() {
        prefs.edit()
            .putBoolean(KEY_OVERLAY_CUSTOM, false)
            .remove(KEY_OVERLAY_CENTER_X)
            .remove(KEY_OVERLAY_BOTTOM_Y)
            .apply()
        _hasCustomOverlayPos.value = false
    }

    fun hasCustomOverlayPosition(): Boolean = prefs.getBoolean(KEY_OVERLAY_CUSTOM, false)
    fun getOverlayCenterX(defaultCenterX: Int): Int = prefs.getInt(KEY_OVERLAY_CENTER_X, defaultCenterX)
    fun getOverlayBottomY(defaultBottomY: Int): Int = prefs.getInt(KEY_OVERLAY_BOTTOM_Y, defaultBottomY)

    fun addHistory(text: String, langBadge: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val next = (listOf(HistoryItem(System.currentTimeMillis(), clean, langBadge, System.currentTimeMillis())) + _history.value)
            .take(MAX_HISTORY)
        writeHistory(next)
        _history.value = next
    }

    fun deleteHistoryItem(id: Long) {
        val next = _history.value.filterNot { it.id == id }
        writeHistory(next)
        _history.value = next
    }

    fun clearHistory() {
        writeHistory(emptyList())
        _history.value = emptyList()
    }

    private fun readHistory(): List<HistoryItem> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        HistoryItem(
                            id = obj.optLong("id"),
                            text = obj.optString("text"),
                            langBadge = obj.optString("badge"),
                            timestampMs = obj.optLong("ts")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeHistory(items: List<HistoryItem>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("badge", item.langBadge)
                    put("ts", item.timestampMs)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    companion object {
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_ACTIVE_PACK = "active_pack_id"
        private const val KEY_ACTIVE_LANG = "active_lang_code"
        private const val KEY_BEAM = "beam_width"
        private const val KEY_PARAGRAPHS = "use_paragraphs"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_INSERT_MODE = "insert_mode"
        private const val KEY_OVERLAY_MODE = "overlay_mode"
        private const val KEY_OVERLAY_DESIRED = "overlay_desired"
        private const val KEY_OVERLAY_CUSTOM = "overlay_custom_pos"
        private const val KEY_OVERLAY_CENTER_X = "overlay_center_x"
        private const val KEY_OVERLAY_BOTTOM_Y = "overlay_bottom_y"
        private const val KEY_HISTORY = "history_json"
        private const val MAX_HISTORY = 30
    }
}
