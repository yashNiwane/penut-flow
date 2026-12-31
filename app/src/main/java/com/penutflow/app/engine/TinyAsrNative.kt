package com.penutflow.app.engine

object TinyAsrNative {
    init {
        System.loadLibrary("tinyasr_jni")
    }

    external fun nativeVersion(): Int
    external fun nativeLoad(asrPath: String, vadPath: String, paraPath: String?): Long
    external fun nativeFree(handle: Long)
    external fun nativeGetLanguages(handle: Long): Array<String>
    external fun nativeSessionNew(handle: Long, lang: String, beam: Int, lowCpu: Int): Long
    external fun nativeSessionPush(sessionHandle: Long, pcm: FloatArray, count: Int): ByteArray
    external fun nativeSessionFinish(sessionHandle: Long): ByteArray
    external fun nativeSessionFree(sessionHandle: Long)
}
