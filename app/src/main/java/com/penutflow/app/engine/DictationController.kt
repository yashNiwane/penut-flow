package com.penutflow.app.engine

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.penutflow.app.data.AppPrefs
import com.penutflow.app.data.InsertMode
import com.penutflow.app.data.LanguageCatalog
import com.penutflow.app.data.ModelManager
import com.penutflow.app.service.PenutAccessibilityService
import com.penutflow.app.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

enum class DictationPhase {
    IDLE,
    LOADING,
    LISTENING,
    PROCESSING,
    DONE,
    ERROR
}

data class DictationUiState(
    val phase: DictationPhase = DictationPhase.IDLE,
    val liveText: String = "",
    val finalText: String = "",
    val statusLabel: String = "",
    val amplitude: Float = 0f,
    val isFromOverlay: Boolean = false,
    val isLiveTyping: Boolean = false
)

class DictationController(
    private val context: Context,
    private val prefs: AppPrefs,
    private val modelManager: ModelManager,
    private val engine: TinyAsrEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(DictationUiState())
    val state: StateFlow<DictationUiState> = _state.asStateFlow()

    @Volatile
    private var recording = false
    @Volatile
    private var liveSessionStarted = false
    private var captureJob: Job? = null
    private var statusResetJob: Job? = null
    private var audioRecord: AudioRecord? = null

    fun hasActiveModel(): Boolean {
        val packId = prefs.activePackId.value ?: return false
        return modelManager.isPackInstalled(packId)
    }

    fun toggleDictation(fromOverlay: Boolean) {
        when (_state.value.phase) {
            DictationPhase.LISTENING -> stopDictation(insertIntoTarget = fromOverlay)
            DictationPhase.IDLE, DictationPhase.DONE, DictationPhase.ERROR -> startDictation(fromOverlay)
            else -> Unit
        }
    }

    @SuppressLint("MissingPermission")
    fun startDictation(fromOverlay: Boolean) {
        if (recording || _state.value.phase == DictationPhase.LOADING || _state.value.phase == DictationPhase.PROCESSING) {
            return
        }
        statusResetJob?.cancel()

        if (!PermissionHelper.hasMicrophone(context)) {
            showTransient(DictationPhase.ERROR, "Mic required", fromOverlay)
            return
        }

        val packId = prefs.activePackId.value
        val langCode = prefs.activeLangCode.value
        if (packId == null || langCode == null || !modelManager.isPackInstalled(packId)) {
            showTransient(DictationPhase.ERROR, "No language", fromOverlay)
            return
        }

        // Snapshot target editable field immediately before focus or UI changes
        liveSessionStarted = if (fromOverlay && prefs.insertMode.value == InsertMode.AUTO) {
            PenutAccessibilityService.beginLiveSession()
        } else {
            false
        }

        val packFile = modelManager.packFile(packId) ?: return
        _state.value = DictationUiState(
            phase = DictationPhase.LOADING,
            statusLabel = "Loading",
            isFromOverlay = fromOverlay,
            isLiveTyping = liveSessionStarted
        )

        captureJob = scope.launch {
            val loaded = engine.ensureLoaded(
                packFile = packFile,
                vadFile = modelManager.vadFile,
                paraFile = modelManager.paraFile,
                useParagraphs = prefs.useParagraphs.value
            )
            if (loaded.isFailure) {
                if (liveSessionStarted) {
                    PenutAccessibilityService.cancelLiveSession()
                    liveSessionStarted = false
                }
                showTransient(DictationPhase.ERROR, "Model error", fromOverlay)
                return@launch
            }

            val sessionResult = engine.startSession(
                langCode = langCode,
                beam = prefs.beamWidth.value
            )
            if (sessionResult.isFailure) {
                if (liveSessionStarted) {
                    PenutAccessibilityService.cancelLiveSession()
                    liveSessionStarted = false
                }
                showTransient(DictationPhase.ERROR, "Start failed", fromOverlay)
                return@launch
            }

            val record = createAudioRecord()
            if (record == null) {
                engine.cancelSession()
                if (liveSessionStarted) {
                    PenutAccessibilityService.cancelLiveSession()
                    liveSessionStarted = false
                }
                showTransient(DictationPhase.ERROR, "Audio busy", fromOverlay)
                return@launch
            }

            audioRecord = record
            recording = true
            hapticTick()

            _state.value = DictationUiState(
                phase = DictationPhase.LISTENING,
                statusLabel = "Listening",
                isFromOverlay = fromOverlay,
                isLiveTyping = liveSessionStarted
            )

            try {
                record.startRecording()
                val shortBuf = ShortArray(CHUNK_SAMPLES)
                val floatBuf = FloatArray(CHUNK_SAMPLES)
                var lastStreamed = ""

                while (isActive && recording) {
                    val read = record.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val v = shortBuf[i] / 32768f
                            floatBuf[i] = v
                            sumSq += (v * v).toDouble()
                        }
                        val rms = sqrt(sumSq / read).toFloat()
                        val normalized = ((rms - 0.008f) * 10.5f).coerceIn(0f, 1f)

                        val snap = engine.pushAudio(floatBuf, read)
                        val liveText = snap?.combined ?: _state.value.liveText

                        if (recording && liveSessionStarted && liveText != lastStreamed) {
                            val typed = PenutAccessibilityService.updateLiveSession(liveText)
                            if (typed) lastStreamed = liveText
                        }

                        if (recording) {
                            _state.value = _state.value.copy(
                                amplitude = normalized,
                                liveText = liveText
                            )
                        }
                    } else if (read < 0) {
                        Log.w(TAG, "AudioRecord.read returned $read")
                        break
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Audio capture error", t)
            } finally {
                stopAndReleaseAudioRecord()
            }
        }
    }

    fun stopDictation(insertIntoTarget: Boolean) {
        if (!recording && _state.value.phase != DictationPhase.LISTENING) return
        val fromOverlay = _state.value.isFromOverlay
        val hadLiveSession = liveSessionStarted
        recording = false
        hapticTick()

        _state.value = _state.value.copy(
            phase = DictationPhase.PROCESSING,
            statusLabel = "Finishing",
            amplitude = 0f
        )

        val prevJob = captureJob
        scope.launch {
            prevJob?.join()
            val text = engine.finishSession().trim()
            liveSessionStarted = false

            if (text.isEmpty()) {
                if (hadLiveSession) {
                    PenutAccessibilityService.finishLiveSession("")
                }
                _state.value = DictationUiState(phase = DictationPhase.IDLE)
                return@launch
            }

            val packId = prefs.activePackId.value
            val langCode = prefs.activeLangCode.value
            val badge = if (packId != null && langCode != null) {
                LanguageCatalog.findLanguage(packId, langCode)?.badge ?: langCode.uppercase().take(3)
            } else {
                ""
            }
            prefs.addHistory(text, badge)

            val outcome = if (insertIntoTarget) {
                if (prefs.insertMode.value == InsertMode.AUTO) {
                    val inserted = if (hadLiveSession) {
                        PenutAccessibilityService.finishLiveSession(text)
                    } else {
                        PenutAccessibilityService.insertText(text)
                    }
                    if (inserted) {
                        "Inserted"
                    } else {
                        copyToClipboard(text)
                        "Copied"
                    }
                } else {
                    if (hadLiveSession) PenutAccessibilityService.cancelLiveSession()
                    copyToClipboard(text)
                    "Copied"
                }
            } else {
                if (hadLiveSession) PenutAccessibilityService.cancelLiveSession()
                copyToClipboard(text)
                "Copied"
            }

            _state.value = DictationUiState(
                phase = DictationPhase.DONE,
                liveText = "",
                finalText = text,
                statusLabel = outcome,
                amplitude = 0f,
                isFromOverlay = fromOverlay,
                isLiveTyping = false
            )
            scheduleIdleReset(1500L)
        }
    }

    fun cancelDictation() {
        recording = false
        val hadLiveSession = liveSessionStarted
        liveSessionStarted = false
        val prevJob = captureJob
        _state.value = DictationUiState(phase = DictationPhase.IDLE)
        scope.launch {
            prevJob?.join()
            stopAndReleaseAudioRecord()
            engine.cancelSession()
            if (hadLiveSession) {
                PenutAccessibilityService.cancelLiveSession()
            }
        }
    }

    fun preloadActiveModel() {
        val packId = prefs.activePackId.value ?: return
        if (!modelManager.isPackInstalled(packId)) return
        val packFile = modelManager.packFile(packId) ?: return
        scope.launch {
            engine.ensureLoaded(
                packFile = packFile,
                vadFile = modelManager.vadFile,
                paraFile = modelManager.paraFile,
                useParagraphs = prefs.useParagraphs.value
            )
        }
    }

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Penut Flow", text))
    }

    fun unloadModel() {
        if (!recording) {
            engine.unloadAsync()
        }
    }

    private fun showTransient(phase: DictationPhase, label: String, fromOverlay: Boolean) {
        _state.value = DictationUiState(
            phase = phase,
            statusLabel = label,
            isFromOverlay = fromOverlay
        )
        scheduleIdleReset(1900L)
    }

    private fun scheduleIdleReset(delayMs: Long) {
        statusResetJob?.cancel()
        statusResetJob = scope.launch {
            delay(delayMs)
            if (_state.value.phase == DictationPhase.DONE || _state.value.phase == DictationPhase.ERROR) {
                _state.value = _state.value.copy(
                    phase = DictationPhase.IDLE,
                    statusLabel = "",
                    amplitude = 0f,
                    isLiveTyping = false
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(CHUNK_SAMPLES * 4)

        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (source in sources) {
            try {
                val rec = AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    return rec
                }
                rec.release()
            } catch (t: Throwable) {
                Log.w(TAG, "AudioRecord source $source unavailable: ${t.message}")
            }
        }
        return null
    }

    private fun stopAndReleaseAudioRecord() {
        val rec = audioRecord ?: return
        audioRecord = null
        try {
            if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                rec.stop()
            }
        } catch (_: Throwable) {
        }
        try {
            rec.release()
        } catch (_: Throwable) {
        }
    }

    private fun hapticTick() {
        if (!prefs.hapticsEnabled.value) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(16L, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val TAG = "DictationController"
        const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 1920 // 120 ms chunks for crisp live typing latency
    }
}
