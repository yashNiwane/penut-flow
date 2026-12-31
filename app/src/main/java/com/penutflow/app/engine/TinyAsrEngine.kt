package com.penutflow.app.engine

import android.os.Process
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import java.io.File
import java.util.concurrent.Executors

data class TranscriptWord(
    val text: String,
    val join: Boolean
)

data class TranscriptSnapshot(
    val committed: String,
    val partial: String,
    val combined: String
)

/**
 * Single-threaded wrapper around TinyASR native state.
 * Keeping all native calls on one dedicated thread satisfies TinyASR's
 * affinity model so worker threads inherit big-core CPU pinning.
 */
class TinyAsrEngine {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_MORE_FAVORABLE)
            runnable.run()
        }, "tinyasr-worker").apply { isDaemon = true }
    }

    private var modelHandle: Long = 0L
    private var loadedPackPath: String? = null
    private var loadedParaEnabled: Boolean = false
    private var loadedLanguages: Set<String> = emptySet()

    private var sessionHandle: Long = 0L
    private val committedWords = mutableListOf<TranscriptWord>()
    private var partialWords: List<TranscriptWord> = emptyList()

    val isModelLoaded: Boolean
        get() = modelHandle != 0L

    suspend fun ensureLoaded(
        packFile: File,
        vadFile: File,
        paraFile: File?,
        useParagraphs: Boolean
    ): Result<Set<String>> {
        val deferred = CompletableDeferred<Result<Set<String>>>()
        executor.execute {
            try {
                val paraPath = if (useParagraphs && paraFile != null && paraFile.exists()) {
                    paraFile.absolutePath
                } else {
                    null
                }
                val wantPara = paraPath != null
                if (modelHandle != 0L && loadedPackPath == packFile.absolutePath && loadedParaEnabled == wantPara) {
                    deferred.complete(Result.success(loadedLanguages))
                    return@execute
                }

                closeSessionInternal()
                freeModelInternal()

                val handle = TinyAsrNative.nativeLoad(
                    packFile.absolutePath,
                    vadFile.absolutePath,
                    paraPath
                )
                if (handle == 0L) {
                    error("Native loader returned null handle")
                }
                modelHandle = handle
                loadedPackPath = packFile.absolutePath
                loadedParaEnabled = wantPara
                loadedLanguages = TinyAsrNative.nativeGetLanguages(handle).toSet()
                Log.i(TAG, "Loaded ${packFile.name} langs=$loadedLanguages para=$wantPara")
                deferred.complete(Result.success(loadedLanguages))
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to load model ${packFile.name}", t)
                deferred.complete(Result.failure(t))
            }
        }
        return deferred.await()
    }

    suspend fun startSession(langCode: String, beam: Int, lowCpu: Boolean = false): Result<Unit> {
        val deferred = CompletableDeferred<Result<Unit>>()
        executor.execute {
            try {
                closeSessionInternal()
                if (modelHandle == 0L) {
                    error("Model is not loaded")
                }
                val session = TinyAsrNative.nativeSessionNew(
                    modelHandle,
                    langCode,
                    beam,
                    if (lowCpu) 1 else 0
                )
                if (session == 0L) {
                    error("Failed to start TinyASR session for $langCode")
                }
                sessionHandle = session
                committedWords.clear()
                partialWords = emptyList()
                deferred.complete(Result.success(Unit))
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to start session for $langCode", t)
                deferred.complete(Result.failure(t))
            }
        }
        return deferred.await()
    }

    suspend fun pushAudio(pcm: FloatArray, count: Int): TranscriptSnapshot? {
        if (count <= 0) return null
        val copy = pcm.copyOf(count)
        val deferred = CompletableDeferred<TranscriptSnapshot?>()
        executor.execute {
            val s = sessionHandle
            if (s == 0L) {
                deferred.complete(null)
                return@execute
            }
            try {
                val jsonBytes = TinyAsrNative.nativeSessionPush(s, copy, copy.size)
                applyEvents(String(jsonBytes, Charsets.UTF_8))
                deferred.complete(buildSnapshot())
            } catch (t: Throwable) {
                Log.e(TAG, "pushAudio error", t)
                deferred.complete(null)
            }
        }
        return deferred.await()
    }

    suspend fun finishSession(): String {
        val deferred = CompletableDeferred<String>()
        executor.execute {
            val s = sessionHandle
            if (s == 0L) {
                deferred.complete("")
                return@execute
            }
            try {
                val jsonBytes = TinyAsrNative.nativeSessionFinish(s)
                applyEvents(String(jsonBytes, Charsets.UTF_8))
                val result = joinWords(committedWords).trim()
                closeSessionInternal()
                deferred.complete(result)
            } catch (t: Throwable) {
                Log.e(TAG, "finishSession error", t)
                closeSessionInternal()
                deferred.complete(joinWords(committedWords).trim())
            }
        }
        return deferred.await()
    }

    suspend fun cancelSession() {
        val deferred = CompletableDeferred<Unit>()
        executor.execute {
            closeSessionInternal()
            deferred.complete(Unit)
        }
        deferred.await()
    }

    fun unloadAsync() {
        executor.execute {
            closeSessionInternal()
            freeModelInternal()
        }
    }

    fun release() {
        executor.execute {
            closeSessionInternal()
            freeModelInternal()
        }
        executor.shutdown()
    }

    private fun closeSessionInternal() {
        if (sessionHandle != 0L) {
            TinyAsrNative.nativeSessionFree(sessionHandle)
            sessionHandle = 0L
        }
        committedWords.clear()
        partialWords = emptyList()
    }

    private fun freeModelInternal() {
        if (modelHandle != 0L) {
            TinyAsrNative.nativeFree(modelHandle)
            modelHandle = 0L
        }
        loadedPackPath = null
        loadedParaEnabled = false
        loadedLanguages = emptySet()
    }

    private fun applyEvents(json: String) {
        if (json.isBlank() || json == "[]") return
        val events = JSONArray(json)
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            when (ev.optString("type")) {
                "commit" -> {
                    val ws = parseWords(ev.optJSONArray("words"))
                    committedWords.addAll(ws)
                    partialWords = emptyList()
                }
                "replace" -> {
                    val ws = parseWords(ev.optJSONArray("words"))
                    committedWords.clear()
                    committedWords.addAll(ws)
                    partialWords = emptyList()
                }
                "partial" -> {
                    val open = parseWords(ev.optJSONArray("open"))
                    val tail = parseWords(ev.optJSONArray("tail"))
                    partialWords = open + tail
                }
            }
        }
    }

    private fun parseWords(arr: JSONArray?): List<TranscriptWord> {
        if (arr == null || arr.length() == 0) return emptyList()
        val list = ArrayList<TranscriptWord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val text = obj.optString("text", "")
            val join = obj.optBoolean("join", false)
            if (text.isNotEmpty()) {
                list.add(TranscriptWord(text, join))
            }
        }
        return list
    }

    private fun buildSnapshot(): TranscriptSnapshot {
        val committed = joinWords(committedWords).trim()
        val partial = joinWords(partialWords).trim()
        val combined = when {
            committed.isEmpty() -> partial
            partial.isEmpty() -> committed
            else -> joinWords(committedWords + partialWords).trim()
        }
        return TranscriptSnapshot(committed, partial, combined)
    }

    private fun joinWords(words: List<TranscriptWord>): String {
        if (words.isEmpty()) return ""
        val sb = StringBuilder()
        var prevEndedWithNewline = false
        for (word in words) {
            val t = word.text
            if (sb.isEmpty()) {
                sb.append(t)
            } else if (word.join || t.startsWith('\n') || prevEndedWithNewline) {
                sb.append(t)
            } else {
                sb.append(' ').append(t)
            }
            prevEndedWithNewline = t.endsWith('\n')
        }
        return sb.toString()
    }

    companion object {
        private const val TAG = "TinyAsrEngine"
    }
}
