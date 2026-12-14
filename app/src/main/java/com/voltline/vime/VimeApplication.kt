package com.voltline.vime

import android.app.Application
import com.voltline.vime.engine.NativeEngine

/** Gives NativeEngine the context it chooses its library with (vime.nativeEngine)
 *  before any activity, service or instrumentation touches it. */
class VimeApplication : Application() {
    override fun onCreate() {
        NativeEngine.appContext = this
        super.onCreate()
    }
}
