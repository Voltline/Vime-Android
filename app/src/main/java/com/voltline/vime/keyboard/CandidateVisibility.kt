package com.voltline.vime.keyboard

import android.view.View
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import com.voltline.vime.ime.KeyboardController
import com.voltline.vime.ime.Panel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Which candidates the user had time to read, for 减少纠错干扰: a skipped
 *  correction counts only if it was in full view on a strip that held still
 *  (iOS's CorrectionVisibility). Any scroll, new list or new field ends it. */
internal class CandidateVisibility(private val now: () -> Position) {
    /** Where the strip stands, and the positions in full view. */
    data class Position(val visible: List<Int>, val scrolling: Boolean, val item: Int, val offset: Int)

    private var seen: Position? = null

    /** What was seen when [picked] is tapped; empty when it does not count. */
    fun seenWith(picked: Int): List<Int> {
        val at = seen ?: return emptyList()
        return if (picked in at.visible && now() == at) at.visible else emptyList()
    }

    /** Follows one list until it moves or the caller is cancelled. */
    suspend fun watch() {
        seen = null
        try {
            delay(SETTLE_MS)
            val start = now()
            if (start.scrolling || start.visible.isEmpty()) return
            if (withTimeoutOrNull(READ_MS) { snapshotFlow(now).first { it != start } } != null) return
            seen = start
            snapshotFlow(now).first { it != start }
        } finally { seen = null }
    }

    companion object {
        const val SETTLE_MS = 50L
        const val READ_MS = 300L

        /** The items wholly inside the viewport; [items] are index, offset and size. */
        fun fullyVisible(items: List<Triple<Int, Int, Int>>, start: Int, end: Int): List<Int> =
            items.filter { (_, offset, size) -> size > 0 && offset >= start && offset + size <= end }.map { it.first }

        fun fullyVisible(info: LazyListLayoutInfo): List<Int> =
            fullyVisible(info.visibleItemsInfo.map { Triple(it.index, it.offset, it.size) }, info.viewportStartOffset, info.viewportEndOffset)
    }
}

@Composable
internal fun rememberCandidateVisibility(c: KeyboardController, list: LazyListState, active: Boolean): CandidateVisibility {
    val view = LocalView.current
    val visibility = remember(list, view) {
        CandidateVisibility {
            val shown = view.isShown && view.windowVisibility == View.VISIBLE && c.panel == Panel.Keyboard
            CandidateVisibility.Position(if (shown) CandidateVisibility.fullyVisible(list.layoutInfo) else emptyList(),
                list.isScrollInProgress, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
    }
    val watching = active && c.prefs.personalCorrections && !c.editorField.privateInput && !c.state.stale
    // The whole state, not just the list: the same words after another key are a new menu.
    LaunchedEffect(visibility, watching, c.state, c.editorField) { if (watching) visibility.watch() }
    return visibility
}
