package io.github.akrishna87.sievr.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Swipe left for the next tab, right for the previous one. Anything inside that scrolls sideways (chip rows,
 * wide tables) takes the drag first, so swiping there still scrolls it.
 */
fun Modifier.swipeTabs(current: Int, count: Int, onChange: (Int) -> Unit): Modifier = composed {
    val tab by rememberUpdatedState(current)
    val change by rememberUpdatedState(onChange)
    pointerInput(count) {
        val enough = 64.dp.toPx()
        var moved = 0f
        detectHorizontalDragGestures(
            onDragStart = { moved = 0f },
            onDragEnd = {
                if (moved <= -enough && tab < count - 1) change(tab + 1)
                else if (moved >= enough && tab > 0) change(tab - 1)
            },
        ) { event, amount ->
            moved += amount
            event.consume()
        }
    }
}
