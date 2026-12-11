package com.voltline.vime.engine

import android.graphics.Paint
import java.text.BreakIterator

/**
 * Checks whether the device's system font cascade can render a candidate, symbol,
 * or emoji without falling back to missing-glyph boxes (.notdef / tofu).
 * Mirrors iOS's `SystemGlyphs` and `KeyboardEmojiAvailability`.
 */
object GlyphSupport {
    private val paint = Paint()
    private val cache = HashMap<String, Boolean>(1024)
    private const val MAX_CACHE_ENTRIES = 8192

    private const val EXCLUDED_SEQ = "\uD83C\uDDF9\uD83C\uDDFC"

    /** True when a single grapheme cluster (e.g. an emoji ZWJ sequence or symbol) has a real glyph. */
    fun canDisplayCluster(cluster: String): Boolean {
        if (cluster.isEmpty() || cluster.contains(EXCLUDED_SEQ)) return false
        if (containsUnsupportedCodePoint(cluster)) return false
        if (isPurePrintableAscii(cluster)) return true
        synchronized(cache) {
            cache[cluster]?.let { return it }
        }
        val ok = runCatching { paint.hasGlyph(cluster) }.getOrDefault(true)
        synchronized(cache) {
            if (cache.size >= MAX_CACHE_ENTRIES) cache.clear()
            cache[cluster] = ok
        }
        return ok
    }

    /** True when every grapheme cluster in [text] can be rendered by the system fonts. */
    fun canDisplayText(text: String): Boolean {
        if (text.isEmpty() || text.contains(EXCLUDED_SEQ)) return false
        if (isPurePrintableAscii(text)) return true
        if (containsUnsupportedCodePoint(text)) return false

        val breaks = BreakIterator.getCharacterInstance()
        breaks.setText(text)
        var start = breaks.first()
        var end = breaks.next()
        while (end != BreakIterator.DONE) {
            val cluster = text.substring(start, end)
            if (!isPurePrintableAscii(cluster) && !isIgnorableFormat(cluster)) {
                if (!canDisplayCluster(cluster)) return false
            }
            start = end
            end = breaks.next()
        }
        return true
    }

    private fun isPurePrintableAscii(s: String): Boolean {
        for (i in s.indices) {
            val c = s[i].code
            if (c > 0x7F || (c < 0x20 && c != '\t'.code && c != '\n'.code && c != '\r'.code)) {
                return false
            }
        }
        return true
    }

    private fun isIgnorableFormat(s: String): Boolean {
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            val type = Character.getType(cp)
            if (type != Character.FORMAT.toInt() && type != Character.SPACE_SEPARATOR.toInt()) {
                return false
            }
            i += Character.charCount(cp)
        }
        return true
    }

    private fun containsUnsupportedCodePoint(s: String): Boolean {
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            if (cp == 0xFFFD || // Unicode replacement character
                cp in 0xE000..0xF8FF || // BMP Private Use Area
                cp in 0xF0000..0xFFFFD || // Plane 15 PUA
                cp in 0x100000..0x10FFFD // Plane 16 PUA
            ) {
                return true
            }
            i += Character.charCount(cp)
        }
        return false
    }
}
