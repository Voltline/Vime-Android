package com.voltline.vime

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.voltline.vime.app.SetupState
import com.voltline.vime.app.VimeApp
import com.voltline.vime.ime.KeyboardPrefs
import com.voltline.vime.update.UpdateJob
import com.voltline.vime.update.UpdateManager

/** The app: 试打, 定制 and 设置, as on iOS. */
class MainActivity : ComponentActivity() {
    private lateinit var prefs: KeyboardPrefs
    private var setup by mutableStateOf(SetupState(enabled = false, selected = false))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        prefs = KeyboardPrefs(this)
        com.voltline.vime.diagnostics.DiagnosticLog.start(this, com.voltline.vime.diagnostics.DiagnosticLog.Process.App)
        UpdateJob.schedule(this)
        // Opened from the update notification: fetch it again so the card shows.
        if (savedInstanceState == null && intent?.getBooleanExtra(UpdateJob.EXTRA, false) == true)
            UpdateManager.check(this, manual = true)
        setContent {
            val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            VimeApp(prefs, setup, dark, initialPage = intent?.getStringExtra("open_page"))
        }
    }

    override fun onResume() {
        super.onResume()
        // Back from the system's keyboard settings, or the keyboard changed something.
        prefs.reload()
        setup = SetupState.read(this)
        // Back from allowing Vime to install apps: carry on with the update.
        UpdateManager.resume(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The input method picker is a dialog over this window.
        if (hasFocus) setup = SetupState.read(this)
    }
}
