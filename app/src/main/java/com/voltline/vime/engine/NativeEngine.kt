package com.voltline.vime.engine

/** JNI functions of libVimeEngine.so (engine/Sources/VimeEngineJNI/jni.c),
 *  called on the main thread. Each String result is a JSON engine state. */
object NativeEngine {
    init {
        System.loadLibrary("c++_shared")
        System.loadLibrary("VimeEngine")
    }

    /** States the engine publishes outside a call (background candidates,
     *  commits that finish later), on the main thread. */
    var listener: ((String) -> Unit)? = null

    @JvmStatic fun onUpdate(state: String) { listener?.invoke(state) }

    @JvmStatic external fun start(data: String, resources: String, cache: String): Boolean
    @JvmStatic external fun setMode(language: Int, layout: Int): String
    @JvmStatic external fun startInput(): String
    @JvmStatic external fun hostChanged(left: String): String
    @JvmStatic external fun setLeftContext(left: String)
    @JvmStatic external fun type(text: String): String
    @JvmStatic external fun insertLiteral(text: String): String
    @JvmStatic external fun backspace(): String
    @JvmStatic external fun space(): String
    @JvmStatic external fun enter(): String
    @JvmStatic external fun confirm(): String
    /** [exposure]: {"visible": [Int]}, or empty (Docs/Integration.md, 个性化选项). */
    @JvmStatic external fun select(index: Int, exposure: String): String
    @JvmStatic external fun chooseSyllable(syllable: String): String
    @JvmStatic external fun kana(key: Int, flick: Int): String
    @JvmStatic external fun kanaModifier(): String
    @JvmStatic external fun kanaPunctuation(flick: Int): String
    /** The other controls by name (EngineHost+Keyboard.swift, HostABI.swift). */
    @JvmStatic external fun call(name: String, value: Int, text: String): String
}
