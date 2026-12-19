package com.voltline.vime

import android.app.Application
import com.voltline.vime.backup.LocalBackups

class VimeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before the app or keyboard opens a preference file or an engine store.
        runCatching { LocalBackups.applyPendingRestore(this) }
    }
}
