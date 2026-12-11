// JNI functions for com.voltline.vime.engine.NativeEngine. Only built for
// Android: the NDK provides <jni.h>.
#if defined(__ANDROID__)
#include <jni.h>
#include "VimeEngineJNI.h"

static jstring take(JNIEnv *env, char *text) {
    jstring result = (*env)->NewStringUTF(env, text ? text : "{}");
    vime_engine_free(text);
    return result;
}

#define JNI(name) Java_com_voltline_vime_engine_NativeEngine_##name

JNIEXPORT jboolean JNICALL JNI(start)(JNIEnv *env, jclass cls, jstring directory) {
    const char *path = (*env)->GetStringUTFChars(env, directory, NULL);
    bool ok = vime_engine_start(path);
    (*env)->ReleaseStringUTFChars(env, directory, path);
    return ok;
}

JNIEXPORT void JNICALL JNI(setMode)(JNIEnv *env, jclass cls, jint language, jint layout) {
    vime_engine_set_mode(language, layout);
}

JNIEXPORT jstring JNICALL JNI(type)(JNIEnv *env, jclass cls, jstring key) {
    const char *text = (*env)->GetStringUTFChars(env, key, NULL);
    char *state = vime_engine_type(text);
    (*env)->ReleaseStringUTFChars(env, key, text);
    return take(env, state);
}

JNIEXPORT jstring JNICALL JNI(backspace)(JNIEnv *env, jclass cls) { return take(env, vime_engine_backspace()); }
JNIEXPORT jstring JNICALL JNI(select)(JNIEnv *env, jclass cls, jint index) { return take(env, vime_engine_select(index)); }
JNIEXPORT jstring JNICALL JNI(commitComposition)(JNIEnv *env, jclass cls) { return take(env, vime_engine_commit_composition()); }
JNIEXPORT void JNICALL JNI(clear)(JNIEnv *env, jclass cls) { vime_engine_clear(); }
#endif
