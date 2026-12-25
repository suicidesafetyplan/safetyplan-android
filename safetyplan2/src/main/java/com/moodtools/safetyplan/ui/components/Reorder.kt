package com.moodtools.safetyplan.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.moodtools.safetyplan.R

/** Dragging the rows of a column into another order. [move] moves a row one place up (-1) or down (1). */
class ReorderState internal constructor(private val move: (id: String, steps: Int) -> Boolean, private val gap: Float) {
    /** The row being dragged, and how far it is from its place. */
    var draggedId by mutableStateOf<String?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set

    internal val rows = mutableMapOf<String, LayoutCoordinates>()

    /** The rows' ids from top to bottom, as they are now. */
    internal var order: () -> List<String> = { emptyList() }

    internal fun start(id: String) {
        draggedId = id
        offset = 0f
    }

    internal fun stop() {
        draggedId = null
        offset = 0f
    }

    /** Follows the finger; past the middle of its neighbour, the row takes the neighbour's place. */
    internal fun dragBy(amount: Float) {
        val id = draggedId ?: return
        offset += amount
        while (true) {
            val ids = order()
            val index = ids.indexOf(id)
            val step = if (offset > 0) 1 else -1
            val neighbour = ids.getOrNull(index + step) ?: return
            val distance = (rows[neighbour]?.takeIf { it.isAttached }?.size?.height ?: return) + gap
            if (step * offset <= distance / 2 || !move(id, step)) return
            offset -= step * distance
        }
    }
}

/**
 * @param ids the rows from top to bottom, read again after every move.
 * @param scroll the column's own scrolling: it moves along when a row is dragged to the edge.
 */
@Composable
fun rememberReorderState(ids: () -> List<String>, gap: Dp, scroll: ScrollState, viewport: () -> LayoutCoordinates?, move: (id: String, steps: Int) -> Boolean): ReorderState {
    val density = LocalDensity.current
    val currentMove by rememberUpdatedState(move)
    val state = remember(density) { ReorderState({ id, steps -> currentMove(id, steps) }, with(density) { gap.toPx() }) }
    state.order = ids
    val dragged = state.draggedId
    if (dragged != null) LaunchedEffect(dragged) {
        val edge = with(density) { 56.dp.toPx() }
        val speed = with(density) { 7.dp.toPx() }
        while (true) {
            withFrameNanos {}
            val row = state.rows[dragged]?.takeIf { it.isAttached } ?: continue
            val view = viewport()?.takeIf { it.isAttached }?.boundsInRoot() ?: continue
            val top = row.positionInRoot().y + state.offset
            val bottom = top + row.size.height
            val by = if (top < view.top + edge) -speed else if (bottom > view.bottom - edge) speed else 0f
            if (by != 0f) state.dragBy(scroll.scrollBy(by))
        }
    }
    return state
}

/** On each row that can be moved. */
fun Modifier.reorderable(state: ReorderState, id: String): Modifier =
    // Placed before the layer, so what is measured is the row's own place and not where it is dragged to.
    zIndex(if (state.draggedId == id) 1f else 0f).onGloballyPositioned { state.rows[id] = it }.graphicsLayer {
        if (state.draggedId == id) {
            translationY = state.offset
            shadowElevation = 6.dp.toPx()
        }
    }

/** "Move up" and "Move down" for screen readers, on a row's field and its handle. */
@Composable
fun Modifier.moveActions(canMoveUp: Boolean, canMoveDown: Boolean, move: (steps: Int) -> Boolean): Modifier {
    val up = stringResource(R.string.editor_moveUp)
    val down = stringResource(R.string.editor_moveDown)
    return semantics {
        customActions = buildList {
            if (canMoveUp) add(CustomAccessibilityAction(up) { move(-1) })
            if (canMoveDown) add(CustomAccessibilityAction(down) { move(1) })
        }
    }
}

/** The handle at the end of a row: drag it, or tap it for Move up and Move down. */
@Composable
fun ReorderHandle(state: ReorderState, id: String, label: String, canMoveUp: Boolean, canMoveDown: Boolean, move: (steps: Int) -> Boolean) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(
            { isOpen = true },
            Modifier.size(48.dp).moveActions(canMoveUp, canMoveDown, move).pointerInput(state, id) {
                detectDragGestures(onDragStart = { state.start(id) }, onDragEnd = state::stop, onDragCancel = state::stop) { change, amount ->
                    change.consume()
                    state.dragBy(amount.y)
                }
            },
        ) { Icon(painterResource(R.drawable.ic_reorder), contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        DropdownMenu(isOpen, { isOpen = false }, Modifier.focusMark { isOpen = false; true }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            for ((text, icon, steps) in listOf(Triple(R.string.editor_moveUp, R.drawable.ic_arrow_up, -1), Triple(R.string.editor_moveDown, R.drawable.ic_arrow_down, 1))) {
                DropdownMenuItem(
                    { Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) }, { move(steps); isOpen = false },
                    enabled = if (steps < 0) canMoveUp else canMoveDown, leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
                )
            }
        }
    }
}
