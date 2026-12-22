package com.voltline.vime.ime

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
        controller = KeyboardController(this)
        controller.start()
        // Keyboard-only users never open the app, so the keyboard schedules it too.
        com.voltline.vime.backup.BackupJob.schedule(this)
    }

    override fun onCreateInputView(): View {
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
        controller.startInput(restarting)
        if (!restarting && !controller.editorField.privateInput) controller.prefs.lastKeyboardUse = System.currentTimeMillis()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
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
        // UI_HIDDEN arrives whenever the keyboard closes. It is no memory warning, and
        // treating it as one paused the language model for 15 s, then longer each time.
        if (level != TRIM_MEMORY_UI_HIDDEN && ::controller.isInitialized) controller.trimMemory()
    }

    override fun onDestroy() {
        // Switching to another keyboard while this one shows: super.onDestroy()
        // finishes the input view first, which needs the controller and a live lifecycle.
        super.onDestroy()
        controller.stop()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}
