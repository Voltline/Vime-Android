// JNI functions for com.voltline.vime.engine.NativeEngine. Only built for
// Android: the NDK provides <jni.h> and <android/looper.h>.
#if defined(__ANDROID__)
#include <jni.h>
#include <unistd.h>
#include <stdint.h>
#include <android/looper.h>
#include "VimeEngineJNI.h"
#include "VimeABI.h"

// libdispatch's main queue, which Swift's main actor runs on. On Linux-like
// systems nothing drains it unless a run loop asks: it signals this eventfd
// when work is queued, and the callback runs that work. Android's main Looper
// watches the fd, so main-actor work runs on the app's main thread.
extern int _dispatch_get_main_queue_handle_4CF(void);
extern void _dispatch_main_queue_callback_4CF(void *message);

static int drain_main_queue(int fd, int events, void *data) {
    uint64_t count;
    (void)read(fd, &count, sizeof count);
    _dispatch_main_queue_callback_4CF(NULL);
    return 1; // keep watching
}

static JavaVM *vm;
static jclass engine_class;
static jmethodID on_update;

static void listener(const char *state) {
    JNIEnv *env;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    jstring text = (*env)->NewStringUTF(env, state);
    (*env)->CallStaticVoidMethod(env, engine_class, on_update, text);
    (*env)->DeleteLocalRef(env, text);
}

static jstring take(JNIEnv *env, char *text) {
    jstring result = (*env)->NewStringUTF(env, text ? text : "{}");
    vime_engine_free(text);
    return result;
}

#define JNI(name) Java_com_voltline_vime_engine_NativeEngine_##name
#define WITH_STRING(value, body) do { \
    const char *chars = (*env)->GetStringUTFChars(env, value, NULL); \
    char *state = body; \
    (*env)->ReleaseStringUTFChars(env, value, chars); \
    return take(env, state); } while (0)

JNIEXPORT jboolean JNICALL JNI(start)(JNIEnv *env, jclass cls, jstring data, jstring resources, jstring cache) {
    if (vime_v1_version() != 1) return JNI_FALSE;
    static int watching = 0;
    if (!watching) {
        (*env)->GetJavaVM(env, &vm);
        engine_class = (*env)->NewGlobalRef(env, cls);
        on_update = (*env)->GetStaticMethodID(env, cls, "onUpdate", "(Ljava/lang/String;)V");
        ALooper *looper = ALooper_forThread();
        if (!looper) return JNI_FALSE;
        ALooper_addFd(looper, _dispatch_get_main_queue_handle_4CF(), ALOOPER_POLL_CALLBACK,
                      ALOOPER_EVENT_INPUT, drain_main_queue, NULL);
        watching = 1;
    }
    const char *d = (*env)->GetStringUTFChars(env, data, NULL);
    const char *r = (*env)->GetStringUTFChars(env, resources, NULL);
    const char *c = (*env)->GetStringUTFChars(env, cache, NULL);
    bool ok = vime_engine_start(d, r, c, listener);
    (*env)->ReleaseStringUTFChars(env, data, d);
    (*env)->ReleaseStringUTFChars(env, resources, r);
    (*env)->ReleaseStringUTFChars(env, cache, c);
    return ok;
}

JNIEXPORT jstring JNICALL JNI(setMode)(JNIEnv *env, jclass cls, jint language, jint layout) {
    return take(env, vime_engine_set_mode(language, layout));
}
JNIEXPORT jstring JNICALL JNI(startInput)(JNIEnv *env, jclass cls) { return take(env, vime_engine_start_input()); }
JNIEXPORT jstring JNICALL JNI(hostChanged)(JNIEnv *env, jclass cls, jstring left) {
    WITH_STRING(left, vime_engine_host_changed(chars));
}
JNIEXPORT void JNICALL JNI(setLeftContext)(JNIEnv *env, jclass cls, jstring left) {
    const char *chars = (*env)->GetStringUTFChars(env, left, NULL);
    vime_engine_set_left_context(chars);
    (*env)->ReleaseStringUTFChars(env, left, chars);
}
JNIEXPORT jstring JNICALL JNI(type)(JNIEnv *env, jclass cls, jstring text) { WITH_STRING(text, vime_engine_type(chars)); }
JNIEXPORT jstring JNICALL JNI(insertLiteral)(JNIEnv *env, jclass cls, jstring text) {
    WITH_STRING(text, vime_engine_insert_literal(chars));
}
JNIEXPORT jstring JNICALL JNI(backspace)(JNIEnv *env, jclass cls) { return take(env, vime_engine_backspace()); }
JNIEXPORT jstring JNICALL JNI(space)(JNIEnv *env, jclass cls) { return take(env, vime_engine_space()); }
JNIEXPORT jstring JNICALL JNI(enter)(JNIEnv *env, jclass cls) { return take(env, vime_engine_enter()); }
JNIEXPORT jstring JNICALL JNI(confirm)(JNIEnv *env, jclass cls) { return take(env, vime_engine_confirm()); }
JNIEXPORT jstring JNICALL JNI(select)(JNIEnv *env, jclass cls, jint index) { return take(env, vime_engine_select(index)); }
JNIEXPORT jstring JNICALL JNI(chooseSyllable)(JNIEnv *env, jclass cls, jstring syllable) {
    WITH_STRING(syllable, vime_engine_choose_syllable(chars));
}
JNIEXPORT jstring JNICALL JNI(kana)(JNIEnv *env, jclass cls, jint key, jint flick) {
    return take(env, vime_engine_kana(key, flick));
}
JNIEXPORT jstring JNICALL JNI(kanaModifier)(JNIEnv *env, jclass cls) { return take(env, vime_engine_kana_modifier()); }
JNIEXPORT jstring JNICALL JNI(kanaPunctuation)(JNIEnv *env, jclass cls, jint flick) {
    return take(env, vime_engine_kana_punctuation(flick));
}
JNIEXPORT jstring JNICALL JNI(call)(JNIEnv *env, jclass cls, jstring name, jint value, jstring text) {
    const char *n = (*env)->GetStringUTFChars(env, name, NULL);
    const char *t = (*env)->GetStringUTFChars(env, text, NULL);
    char *state = vime_engine_call(n, value, t);
    (*env)->ReleaseStringUTFChars(env, name, n);
    (*env)->ReleaseStringUTFChars(env, text, t);
    return take(env, state);
}
#endif
