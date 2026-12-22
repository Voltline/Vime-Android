// JNI functions for com.voltline.vime.engine.NativeEngine. Only built for
// Android: the NDK provides <jni.h> and <android/looper.h>.
#if defined(__ANDROID__)
#include <jni.h>
#include <unistd.h>
#include <stdint.h>
#include <android/looper.h>
#include <string.h>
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

static void listener(void *unused, const uint16_t *state, size_t length) {
    JNIEnv *env;
    if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    jstring text = (*env)->NewString(env, state, length);
    if (!text) return;
    (*env)->CallStaticVoidMethod(env, engine_class, on_update, text);
    (*env)->DeleteLocalRef(env, text);
}

typedef struct { JNIEnv *env; jstring result; } Reply;

static void receive(void *context, const uint16_t *state, size_t length) {
    Reply *reply = context;
    reply->result = (*reply->env)->NewString(reply->env, state, length);
}

static jstring send_command(JNIEnv *env, int command, jint value, jint extra, const char *name, jstring text) {
    Reply reply = {env, NULL};
    jsize length = text ? (*env)->GetStringLength(env, text) : 0;
    const jchar *chars = text ? (*env)->GetStringChars(env, text, NULL) : NULL;
    if (text && !chars) return NULL;
    int32_t code = vime_v1_host_send(command, value, extra, name, chars, length,
                                     command == VIME1_LEFT_CONTEXT ? NULL : receive, &reply);
    if (chars) (*env)->ReleaseStringChars(env, text, chars);
    return code == VIME1_OK ? reply.result : (*env)->NewStringUTF(env, "{}");
}

#define JNI(name) Java_com_voltline_vime_engine_NativeEngine_##name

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
    jboolean ok = vime_v1_host_start(d, r, c, listener) == VIME1_OK;
    (*env)->ReleaseStringUTFChars(env, data, d);
    (*env)->ReleaseStringUTFChars(env, resources, r);
    (*env)->ReleaseStringUTFChars(env, cache, c);
    return ok;
}

JNIEXPORT jstring JNICALL JNI(setMode)(JNIEnv *env, jclass cls, jint language, jint layout) {
    return send_command(env, VIME1_MODE, language, layout, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(startInput)(JNIEnv *env, jclass cls) {
    return send_command(env, VIME1_START_INPUT, 0, 0, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(hostChanged)(JNIEnv *env, jclass cls, jstring text) {
    return send_command(env, VIME1_HOST_CHANGED, 0, 0, NULL, text);
}
JNIEXPORT void JNICALL JNI(setLeftContext)(JNIEnv *env, jclass cls, jstring text) {
    send_command(env, VIME1_LEFT_CONTEXT, 0, 0, NULL, text);
}
JNIEXPORT jstring JNICALL JNI(type)(JNIEnv *env, jclass cls, jstring text) {
    return send_command(env, VIME1_TYPE, 0, 0, NULL, text);
}
JNIEXPORT jstring JNICALL JNI(insertLiteral)(JNIEnv *env, jclass cls, jstring text) {
    return send_command(env, VIME1_LITERAL, 0, 0, NULL, text);
}
JNIEXPORT jstring JNICALL JNI(backspace)(JNIEnv *env, jclass cls) {
    return send_command(env, VIME1_BACKSPACE, 0, 0, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(space)(JNIEnv *env, jclass cls) {
    return send_command(env, VIME1_SPACE, 0, 0, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(enter)(JNIEnv *env, jclass cls) {
    return send_command(env, VIME1_ENTER, 0, 0, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(confirm)(JNIEnv *env, jclass cls) {
    return send_command(env, VIME1_CONFIRM, 0, 0, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(select)(JNIEnv *env, jclass cls, jint index, jstring exposure) {
    return send_command(env, VIME1_SELECT, index, 0, NULL, exposure);
}
JNIEXPORT jstring JNICALL JNI(chooseSyllable)(JNIEnv *env, jclass cls, jstring text) {
    return send_command(env, VIME1_SYLLABLE, 0, 0, NULL, text);
}
JNIEXPORT jstring JNICALL JNI(kana)(JNIEnv *env, jclass cls, jint key, jint flick) {
    return send_command(env, VIME1_KANA, key, flick, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(kanaModifier)(JNIEnv *env, jclass cls) {
    return send_command(env, VIME1_KANA_MODIFIER, 0, 0, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(kanaPunctuation)(JNIEnv *env, jclass cls, jint flick) {
    return send_command(env, VIME1_KANA_PUNCTUATION, flick, 0, NULL, NULL);
}
JNIEXPORT jstring JNICALL JNI(call)(JNIEnv *env, jclass cls, jstring name, jint value, jstring text) {
    const char *n = (*env)->GetStringUTFChars(env, name, NULL);
    if (!n) return NULL;
    int command = !strcmp(n, "moveCaret") ? VIME1_CARET :
                  !strcmp(n, "clearComposition") ? VIME1_RESET : VIME1_CONTROL;
    jstring result = send_command(env, command, value, 0, n, text);
    (*env)->ReleaseStringUTFChars(env, name, n);
    return result;
}
#endif
