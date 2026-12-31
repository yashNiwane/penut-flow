#define _GNU_SOURCE
#include <jni.h>
#include <android/log.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#include "tinyasr.h"

#define TAG "TinyAsrJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static double monotonic_seconds(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (double)ts.tv_sec + (double)ts.tv_nsec * 1e-9;
}

static int pin_to_big_cores(void) {
    int cap[CPU_SETSIZE];
    int n = 0;
    int max = 0;
    int big = 0;

    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(path, "r");
        if (f == NULL) break;
        if (fscanf(f, "%d", &cap[n]) != 1) cap[n] = 0;
        fclose(f);
        if (cap[n] > max) max = cap[n];
    }

    if (max <= 0 || n <= 1) {
        return 1;
    }

    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < n; i++) {
        if (cap[i] * 10 >= max * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }

    if (big > 0) {
        if (sched_setaffinity(0, sizeof(set), &set) != 0) {
            LOGW("sched_setaffinity failed; continuing unpinned");
            return 1;
        }
        if (big > 4) big = 4;
        return big;
    }
    return 1;
}

static void throw_runtime(JNIEnv *env, const char *msg) {
    jclass cls = (*env)->FindClass(env, "java/lang/RuntimeException");
    if (cls != NULL) {
        (*env)->ThrowNew(env, cls, msg ? msg : "TinyASR native error");
    }
}

static jbyteArray to_utf8_bytes(JNIEnv *env, const char *s) {
    if (s == NULL) {
        jbyteArray empty = (*env)->NewByteArray(env, 0);
        return empty;
    }
    jsize len = (jsize)strlen(s);
    jbyteArray arr = (*env)->NewByteArray(env, len);
    if (arr != NULL && len > 0) {
        (*env)->SetByteArrayRegion(env, arr, 0, len, (const jbyte *)s);
    }
    return arr;
}

JNIEXPORT jint JNICALL
Java_com_penutflow_app_engine_TinyAsrNative_nativeVersion(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return (jint)tinyasr_version();
}

JNIEXPORT jlong JNICALL
Java_com_penutflow_app_engine_TinyAsrNative_nativeLoad(
    JNIEnv *env,
    jobject thiz,
    jstring asrPath,
    jstring vadPath,
    jstring paraPath
) {
    (void)thiz;
    if (asrPath == NULL || vadPath == NULL) {
        throw_runtime(env, "Model or VAD path is null");
        return 0;
    }

    const char *asr_c = (*env)->GetStringUTFChars(env, asrPath, NULL);
    const char *vad_c = (*env)->GetStringUTFChars(env, vadPath, NULL);
    const char *para_c = (paraPath != NULL) ? (*env)->GetStringUTFChars(env, paraPath, NULL) : NULL;

    char err[512];
    err[0] = '\0';

    tinyasr_models *models = tinyasr_load_file(asr_c, vad_c, err, sizeof(err));
    if (models == NULL) {
        LOGE("tinyasr_load_file failed: %s", err);
        (*env)->ReleaseStringUTFChars(env, asrPath, asr_c);
        (*env)->ReleaseStringUTFChars(env, vadPath, vad_c);
        if (para_c != NULL) (*env)->ReleaseStringUTFChars(env, paraPath, para_c);
        throw_runtime(env, err[0] ? err : "Failed to load TinyASR model");
        return 0;
    }

    if (para_c != NULL && para_c[0] != '\0') {
        char para_err[256];
        para_err[0] = '\0';
        if (!tinyasr_set_para_file(models, para_c, para_err, sizeof(para_err))) {
            LOGW("tinyasr_set_para_file skipped: %s", para_err);
        }
    }

    int threads = pin_to_big_cores();
    tinyasr_set_threads(models, (uint32_t)threads);
    LOGI("Loaded TinyASR model v%u with %d thread(s), %u language(s)",
         tinyasr_version(), threads, tinyasr_lang_count(models));

    (*env)->ReleaseStringUTFChars(env, asrPath, asr_c);
    (*env)->ReleaseStringUTFChars(env, vadPath, vad_c);
    if (para_c != NULL) (*env)->ReleaseStringUTFChars(env, paraPath, para_c);

    return (jlong)(uintptr_t)models;
}

JNIEXPORT void JNICALL
Java_com_penutflow_app_engine_TinyAsrNative_nativeFree(JNIEnv *env, jobject thiz, jlong handle) {
    (void)env;
    (void)thiz;
    if (handle != 0) {
        tinyasr_free((tinyasr_models *)(uintptr_t)handle);
    }
}

JNIEXPORT jobjectArray JNICALL
Java_com_penutflow_app_engine_TinyAsrNative_nativeGetLanguages(
    JNIEnv *env,
    jobject thiz,
    jlong handle
) {
    (void)thiz;
    jclass strCls = (*env)->FindClass(env, "java/lang/String");
    if (handle == 0 || strCls == NULL) {
        return (*env)->NewObjectArray(env, 0, strCls, NULL);
    }

    const tinyasr_models *models = (const tinyasr_models *)(uintptr_t)handle;
    uint32_t count = tinyasr_lang_count(models);
    jobjectArray result = (*env)->NewObjectArray(env, (jsize)count, strCls, NULL);
    for (uint32_t i = 0; i < count; i++) {
        const char *code = tinyasr_lang(models, i);
        jstring s = (*env)->NewStringUTF(env, code ? code : "");
        (*env)->SetObjectArrayElement(env, result, (jsize)i, s);
        (*env)->DeleteLocalRef(env, s);
    }
    return result;
}

JNIEXPORT jlong JNICALL
Java_com_penutflow_app_engine_TinyAsrNative_nativeSessionNew(
    JNIEnv *env,
    jobject thiz,
    jlong handle,
    jstring lang,
    jint beam,
    jint lowCpu
) {
    (void)thiz;
    if (handle == 0 || lang == NULL) {
        throw_runtime(env, "Model handle or language is invalid");
        return 0;
    }

    const tinyasr_models *models = (const tinyasr_models *)(uintptr_t)handle;
    const char *lang_c = (*env)->GetStringUTFChars(env, lang, NULL);

    char err[512];
    err[0] = '\0';
    tinyasr_session *session = tinyasr_session_new(
        models,
        lang_c,
        monotonic_seconds,
        (uint32_t)(beam >= 0 ? beam : 0),
        lowCpu ? 1 : 0,
        err,
        sizeof(err)
    );

    (*env)->ReleaseStringUTFChars(env, lang, lang_c);

    if (session == NULL) {
        LOGE("tinyasr_session_new failed: %s", err);
        throw_runtime(env, err[0] ? err : "Failed to create TinyASR session");
        return 0;
    }

    return (jlong)(uintptr_t)session;
}

JNIEXPORT jbyteArray JNICALL
Java_com_penutflow_app_engine_TinyAsrNative_nativeSessionPush(
    JNIEnv *env,
    jobject thiz,
    jlong sessionHandle,
    jfloatArray pcm,
    jint count
) {
    (void)thiz;
    if (sessionHandle == 0 || pcm == NULL || count <= 0) {
        return to_utf8_bytes(env, "[]");
    }

    jsize arrLen = (*env)->GetArrayLength(env, pcm);
    if (count > arrLen) count = arrLen;

    jfloat *samples = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (samples == NULL) {
        return to_utf8_bytes(env, "[]");
    }

    tinyasr_session *session = (tinyasr_session *)(uintptr_t)sessionHandle;
    const char *json = tinyasr_session_push(session, samples, (size_t)count);

    (*env)->ReleaseFloatArrayElements(env, pcm, samples, JNI_ABORT);
    return to_utf8_bytes(env, json ? json : "[]");
}

JNIEXPORT jbyteArray JNICALL
Java_com_penutflow_app_engine_TinyAsrNative_nativeSessionFinish(
    JNIEnv *env,
    jobject thiz,
    jlong sessionHandle
) {
    (void)thiz;
    if (sessionHandle == 0) {
        return to_utf8_bytes(env, "[]");
    }
    tinyasr_session *session = (tinyasr_session *)(uintptr_t)sessionHandle;
    const char *json = tinyasr_session_finish(session);
    return to_utf8_bytes(env, json ? json : "[]");
}

JNIEXPORT void JNICALL
Java_com_penutflow_app_engine_TinyAsrNative_nativeSessionFree(
    JNIEnv *env,
    jobject thiz,
    jlong sessionHandle
) {
    (void)env;
    (void)thiz;
    if (sessionHandle != 0) {
        tinyasr_session_free((tinyasr_session *)(uintptr_t)sessionHandle);
    }
}
