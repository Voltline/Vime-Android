package com.voltline.vime.keyboard

import kotlin.math.abs

/**
 * Behavioral guard for accidental language-switch taps, matching iOS's
 * `LanguageSwitchGuard.swift` thresholds and rules.
 *
 * The language key sits right next to Space and below the bottom letter row.
 * During fast typing, edge grazes or rolling overlaps are suppressed so they
 * don't unexpectedly flip global input mode.
 */
object LanguageSwitchGuard {
    data class TapContext(
        /** Normalized coordinates relative to the key body (`-0.5..0.5`). */
        val dx: Double,
        val dy: Double,
        /** Seconds since the previous letter key touch-down, or null if none. */
        val ikiSinceLastLetterSec: Double?,
        /** True if another key was simultaneously held down at press time. */
        val hasOtherHeldKey: Boolean,
        /** Whether the input session was composing at tap time. */
        val isComposing: Boolean,
    )

    private const val LEFT_EDGE_FAST_IKI = 0.20
    private const val LEFT_EDGE_THRESHOLD = -0.25
    private const val FAST_EDGE_IKI = 0.22
    private const val FAST_EDGE_X = 0.22
    private const val FAST_EDGE_TOP_Y = -0.22
    private const val COMPOSING_FAST_IKI = 0.25
    private const val COMPOSING_EDGE_X = 0.25
    private const val COMPOSING_TOP_Y = -0.18
    private const val FAST_HALF_IKI = 0.30
    private const val FAST_HALF_X = 0.0
    private const val FAST_HALF_TOP_Y = 0.0

    /** Returns true when the tap should toggle language; false if classified as an accidental graze. */
    fun shouldAllow(context: TapContext): Boolean {
        if (context.hasOtherHeldKey) return false
        val iki = context.ikiSinceLastLetterSec ?: return true
        if (context.dx <= LEFT_EDGE_THRESHOLD && iki <= LEFT_EDGE_FAST_IKI) return false
        if (iki <= FAST_EDGE_IKI && (abs(context.dx) >= FAST_EDGE_X || context.dy <= FAST_EDGE_TOP_Y)) return false
        if (context.isComposing && iki <= COMPOSING_FAST_IKI &&
            (context.dy <= COMPOSING_TOP_Y || abs(context.dx) >= COMPOSING_EDGE_X)
        ) return false
        if (iki <= FAST_HALF_IKI && (context.dx <= FAST_HALF_X || context.dy <= FAST_HALF_TOP_Y)) return false
        return true
    }
}
