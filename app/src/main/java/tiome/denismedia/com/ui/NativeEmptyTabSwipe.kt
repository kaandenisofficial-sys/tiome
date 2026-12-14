package tiome.denismedia.com.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import tiome.denismedia.com.NativeTab
import tiome.denismedia.com.nativeSwipedTab
import kotlin.math.abs

@Composable
internal fun Modifier.nativeEmptyTabSwipe(tab: NativeTab, enabled: Boolean, footerPx: Int, onSelect: (NativeTab) -> Unit): Modifier {
    val select by rememberUpdatedState(onSelect)
    return pointerInput(tab, enabled, footerPx) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            // Final pass gives text fields, cards, rows and sliders first refusal.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            if (down.isConsumed || down.position.y >= size.height - footerPx) return@awaitEachGesture
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.isConsumed || event.changes.count { it.pressed } > 1) break
                val delta = change.position - down.position
                if (abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) >= abs(delta.x)) break
                if (!change.pressed) {
                    nativeSwipedTab(tab, delta.x, delta.y, 48.dp.toPx())?.let(select)
                    break
                }
                if (abs(delta.x) > viewConfiguration.touchSlop && abs(delta.x) > abs(delta.y) * 1.4f) change.consume()
            }
        }
    }
}
