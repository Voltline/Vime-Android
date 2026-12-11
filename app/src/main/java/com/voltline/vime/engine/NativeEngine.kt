package com.voltline.vime.engine

/** JNI functions of libVimeEngine.so (engine/Sources/VimeEngineJNI/jni.c). Each
 *  String result is a JSON engine state. */
object NativeEngine {
    init {
        System.loadLibrary("c++_shared")
        System.loadLibrary("VimeEngine")
    }

    @JvmStatic external fun start(dataDirectory: String): Boolean
    @JvmStatic external fun setMode(language: Int, layout: Int)
    @JvmStatic external fun type(key: String): String
    @JvmStatic external fun backspace(): String
    @JvmStatic external fun select(index: Int): String
    @JvmStatic external fun commitComposition(): String
    @JvmStatic external fun clear()
}
