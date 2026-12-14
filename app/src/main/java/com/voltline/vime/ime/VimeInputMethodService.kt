package com.voltline.vime.ime

import com.voltline.vime.diagnostics.DiagnosticLog
import com.voltline.vime.engine.NativeEngine
import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.voltline.vime.keyboard.KeyboardScreen

/** The keyboard. Compose needs a lifecycle and saved-state owner on the IME
 *  window, which a service doesn't provide by itself. */
class VimeInputMethodService : InputMethodService(), LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    lateinit var controller: KeyboardController
        private set

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        // Before the controller opens the engine, so opening it is logged.
        DiagnosticLog.start(this, DiagnosticLog.Process.Keyboard)
        DiagnosticLog.record(DiagnosticLog.Event.ProcessStarted, DiagnosticLog.memory())
        controller = KeyboardController(this)
        controller.start()
    }

    override fun onCreateInputView(): View {
        DiagnosticLog.record(DiagnosticLog.Event.ViewDidLoad, DiagnosticLog.memory())
        window.window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        // Into the display cutout, as iOS's keyboard spans the width in
        // landscape: the backing reaches the edge, the keys keep clear of it.
        window.window?.let { w ->
            w.attributes = w.attributes.apply {
                layoutInDisplayCutoutMode = if (android.os.Build.VERSION.SDK_INT >= 30)
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        return ComposeView(this).apply { setContent { KeyboardScreen(controller) } }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        if (!restarting) {
            DiagnosticLog.setVisible(true)
            DiagnosticLog.record(DiagnosticLog.Event.ViewWillAppear, DiagnosticLog.memory(),
                mapOf("engine" to NativeEngine.kind.tag, "language" to controller.language.diagnosticName))
        }
        controller.startInput(restarting)
        if (!restarting && !controller.editorField.privateInput) controller.prefs.lastKeyboardUse = System.currentTimeMillis()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        DiagnosticLog.record(DiagnosticLog.Event.ViewDidAppear)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        DiagnosticLog.record(DiagnosticLog.Event.ViewDidDisappear, DiagnosticLog.memory())
        DiagnosticLog.setVisible(false)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        DiagnosticLog.record(DiagnosticLog.Event.ViewWillDisappear, DiagnosticLog.memory())
        controller.finishInput()
        // Also reached from super.onDestroy() while the keyboard is showing;
        // a destroyed lifecycle can't move back.
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED))
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        controller.selectionChanged(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::controller.isInitialized) controller.trimMemory(level)
    }

    override fun onDestroy() {
        // Switching to another keyboard while this one shows: super.onDestroy()
        // finishes the input view first, which needs the controller and a live lifecycle.
        super.onDestroy()
        controller.stop()
        DiagnosticLog.flush()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}
