package com.voltline.vime.ime

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.voltline.vime.R
import kotlin.math.roundToInt
import kotlin.random.Random

/** KeyboardHaptics.Style: distinguishes press categories for tactile and throttle behavior. */
enum class HapticStyle {
    Letter,
    Utility,
    RepeatDelete,
    Tick,
    CursorTick,
}

/**
 * Plays key sounds (system click or 5 bundled 3-variant WAV packs via SoundPool)
 * and 6 haptic styles mapped from iOS KeyboardHaptics recipes.
 */
class KeyFeedback(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private var soundPool: SoundPool? = null
    private val loadedPacks = HashMap<KeySoundScheme, IntArray>()
    private val readyIds = HashSet<Int>()
    private val pendingPlayIds = HashSet<Int>()
    private val sampleRunnables = ArrayList<Runnable>()

    private var lastRepeatDeleteAt = Long.MIN_VALUE / 4
    private var lastCursorTickAt = Long.MIN_VALUE / 4

    /** Preloads a sound scheme's 3 WAV variants into SoundPool. Cheap when already loaded. */
    fun prepare(scheme: KeySoundScheme) {
        if (scheme == KeySoundScheme.System || loadedPacks.containsKey(scheme)) return
        val resIds = packResources(scheme) ?: return
        val pool = ensureSoundPool()
        loadedPacks[scheme] = IntArray(resIds.size) { i -> pool.load(appContext, resIds[i], 1) }
    }

    /**
     * Plays key sound and haptic feedback for one key event.
     * Returns true if the event passed throttling (matching KeyboardHaptics.play).
     */
    fun play(
        sound: KeySound = KeySound.Standard,
        style: HapticStyle = HapticStyle.Letter,
        soundEnabled: Boolean,
        soundScheme: KeySoundScheme,
        hapticIntensity: Float,
        hapticPreset: HapticPreset,
    ): Boolean {
        val now = SystemClock.uptimeMillis()
        when (style) {
            HapticStyle.RepeatDelete -> {
                if (now - lastRepeatDeleteAt < REPEAT_DELETE_INTERVAL_MS) return false
                lastRepeatDeleteAt = now
            }
            HapticStyle.CursorTick -> {
                if (now - lastCursorTickAt < CURSOR_TICK_INTERVAL_MS) return false
                lastCursorTickAt = now
            }
            else -> {}
        }

        if (soundEnabled && style != HapticStyle.CursorTick && style != HapticStyle.Tick) {
            playSound(sound, soundScheme)
        }
        playHaptic(hapticIntensity, hapticPreset, style)
        return true
    }

    /** Plays a single sound under the chosen scheme. Respects silent/vibrate ringer mode. */
    fun playSound(sound: KeySound = KeySound.Standard, scheme: KeySoundScheme) {
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        if (scheme == KeySoundScheme.System) {
            audio.playSoundEffect(
                when (sound) {
                    KeySound.Standard -> AudioManager.FX_KEYPRESS_STANDARD
                    KeySound.Delete -> AudioManager.FX_KEYPRESS_DELETE
                    KeySound.Space -> AudioManager.FX_KEYPRESS_SPACEBAR
                    KeySound.Return -> AudioManager.FX_KEYPRESS_RETURN
                },
                0.5f,
            )
            return
        }
        prepare(scheme)
        val ids = loadedPacks[scheme] ?: return
        if (ids.isEmpty()) return
        val chosen = ids[Random.nextInt(ids.size)]
        if (readyIds.contains(chosen)) {
            soundPool?.play(chosen, 0.7f, 0.7f, 1, 0, 1.0f)
        } else {
            pendingPlayIds.add(chosen)
        }
    }

    /** Plays haptic feedback for the given preset, intensity (0..1), and style. */
    fun playHaptic(intensity: Float, preset: HapticPreset, style: HapticStyle = HapticStyle.Letter) {
        val clamped = intensity.coerceIn(0f, 1f)
        if (clamped <= 0f) return
        val vib = vibrator?.takeIf { it.hasVibrator() } ?: return
        val hasAmp = vib.hasAmplitudeControl()

        fun amp(scale: Float): Int = if (hasAmp) {
            (clamped * scale * 255f).roundToInt().coerceIn(1, 255)
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }

        fun oneShot(durationMs: Long, scale: Float) {
            runCatching { vib.vibrate(VibrationEffect.createOneShot(durationMs, amp(scale))) }
        }

        fun doubleTap(firstMs: Long, firstScale: Float, gapMs: Long, secondMs: Long, secondScale: Float) {
            val timings = longArrayOf(0L, firstMs, gapMs, secondMs)
            runCatching {
                if (hasAmp) {
                    val amps = intArrayOf(0, amp(firstScale), 0, amp(secondScale))
                    vib.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
                } else {
                    vib.vibrate(VibrationEffect.createWaveform(timings, -1))
                }
            }
        }

        if (style == HapticStyle.Tick || style == HapticStyle.CursorTick) {
            oneShot(6L, 0.50f)
            return
        }

        when (preset) {
            HapticPreset.Standard -> when (style) {
                HapticStyle.Letter -> oneShot(12L, 1.00f)
                HapticStyle.Utility -> oneShot(16L, 1.00f)
                HapticStyle.RepeatDelete -> oneShot(8L, 0.40f)
                else -> {}
            }
            HapticPreset.Crisp -> when (style) {
                HapticStyle.Letter -> oneShot(7L, 1.00f)
                HapticStyle.Utility -> oneShot(9L, 1.00f)
                HapticStyle.RepeatDelete -> oneShot(6L, 0.35f)
                else -> {}
            }
            HapticPreset.Soft -> when (style) {
                HapticStyle.Letter -> oneShot(16L, 0.65f)
                HapticStyle.Utility -> oneShot(20L, 0.80f)
                HapticStyle.RepeatDelete -> oneShot(10L, 0.40f)
                else -> {}
            }
            HapticPreset.Heavy -> when (style) {
                HapticStyle.Letter -> oneShot(22L, 1.00f)
                HapticStyle.Utility -> oneShot(28L, 1.00f)
                HapticStyle.RepeatDelete -> oneShot(12L, 0.50f)
                else -> {}
            }
            HapticPreset.Light -> when (style) {
                HapticStyle.Letter -> oneShot(6L, 0.55f)
                HapticStyle.Utility -> oneShot(8L, 0.75f)
                HapticStyle.RepeatDelete -> oneShot(5L, 0.35f)
                else -> {}
            }
            HapticPreset.Double -> when (style) {
                HapticStyle.Letter -> doubleTap(9L, 0.90f, 45L, 6L, 0.65f)
                HapticStyle.Utility -> doubleTap(14L, 1.00f, 55L, 8L, 0.75f)
                HapticStyle.RepeatDelete -> oneShot(8L, 0.40f)
                else -> {}
            }
        }
    }

    /** Plays a 4-press typing rhythm sample matching iOS KeyboardFeedbackSettingsView.playSoundSample. */
    fun playSoundSample(scheme: KeySoundScheme) {
        cancelSamples()
        prepare(scheme)
        for (delayMs in longArrayOf(0L, 140L, 270L, 450L)) {
            scheduleSample(delayMs) { playSound(KeySound.Standard, scheme) }
        }
    }

    /** Plays 2 letter presses + 1 utility press matching iOS KeyboardFeedbackSettingsView.playSample. */
    fun playHapticSample(preset: HapticPreset, intensity: Float) {
        cancelSamples()
        if (intensity <= 0f) return
        scheduleSample(0L) { playHaptic(intensity, preset, HapticStyle.Letter) }
        scheduleSample(160L) { playHaptic(intensity, preset, HapticStyle.Letter) }
        scheduleSample(420L) { playHaptic(intensity, preset, HapticStyle.Utility) }
    }

    fun release() {
        cancelSamples()
        soundPool?.release()
        soundPool = null
        loadedPacks.clear()
        readyIds.clear()
        pendingPlayIds.clear()
    }

    private fun ensureSoundPool(): SoundPool {
        soundPool?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()
        pool.setOnLoadCompleteListener { sp, sampleId, status ->
            if (status == 0) {
                readyIds.add(sampleId)
                if (pendingPlayIds.remove(sampleId) && audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                    sp.play(sampleId, 0.7f, 0.7f, 1, 0, 1.0f)
                }
            }
        }
        soundPool = pool
        return pool
    }

    private fun scheduleSample(delayMs: Long, action: () -> Unit) {
        val r = Runnable { action() }
        sampleRunnables.add(r)
        if (delayMs == 0L) main.post(r) else main.postDelayed(r, delayMs)
    }

    private fun cancelSamples() {
        for (r in sampleRunnables) main.removeCallbacks(r)
        sampleRunnables.clear()
    }

    private fun packResources(scheme: KeySoundScheme): IntArray? = when (scheme) {
        KeySoundScheme.System -> null
        KeySoundScheme.Mechanical -> intArrayOf(
            R.raw.keysound_mechanical_1,
            R.raw.keysound_mechanical_2,
            R.raw.keysound_mechanical_3,
        )
        KeySoundScheme.Typewriter -> intArrayOf(
            R.raw.keysound_typewriter_1,
            R.raw.keysound_typewriter_2,
            R.raw.keysound_typewriter_3,
        )
        KeySoundScheme.Wooden -> intArrayOf(
            R.raw.keysound_wooden_1,
            R.raw.keysound_wooden_2,
            R.raw.keysound_wooden_3,
        )
        KeySoundScheme.Bubble -> intArrayOf(
            R.raw.keysound_bubble_1,
            R.raw.keysound_bubble_2,
            R.raw.keysound_bubble_3,
        )
        KeySoundScheme.Soft -> intArrayOf(
            R.raw.keysound_soft_1,
            R.raw.keysound_soft_2,
            R.raw.keysound_soft_3,
        )
    }

    companion object {
        const val REPEAT_DELETE_INTERVAL_MS = 85L
        const val CURSOR_TICK_INTERVAL_MS = 50L
    }
}
