package com.moodtools.safetyplan.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.onFocusedBoundsChanged
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.ui.theme.OwnText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A field for the person's own words that grows with them. The line being typed always stays in view, also in a
 * note longer than the screen. Coming to a line with the keyboard, typing goes on at its end.
 *
 * @param onEnter what Enter does, on the screen's keyboard and on a real one. Null: a new line.
 * @param onDeleteEmpty Backspace in the empty field.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnTextField(
    text: String, onType: (String) -> Unit, label: String, modifier: Modifier, options: KeyboardOptions,
    padding: Dp = 13.dp, hint: String? = null, onDeleteEmpty: (() -> Unit)? = null, onEnter: (() -> Unit)? = null,
) {
    // Not at the end of a long note: tapping into it would first jump there.
    var value by remember { mutableStateOf(TextFieldValue(text, TextRange(if (onEnter == null) 0 else text.length))) }
    if (value.text != text) value = TextFieldValue(text, TextRange(text.length)) // Added or cleared from elsewhere.
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var isFocused by remember { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }

    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    val keyboardAtRest = WindowInsets.imeAnimationTarget.getBottom(density)
    LaunchedEffect(isFocused, value.text, value.selection, keyboardAtRest) {
        if (!isFocused) return@LaunchedEffect
        withTimeoutOrNull(600) { snapshotFlow { keyboard.getBottom(density) }.first { it == keyboardAtRest } }
        withFrameNanos {} // A line added above has moved this one by then.
        val shown = layout ?: return@LaunchedEffect
        requester.bringIntoView(shown.getCursorRect(value.selection.end.coerceAtMost(shown.layoutInput.text.length)))
    }

    BasicTextField(
        value,
        {
            val isTyped = it.text != value.text
            value = it
            if (isTyped) onType(it.text)
        },
        modifier.onFocusChanged { isFocused = it.isFocused }.typingKeys(text.isEmpty(), onEnter, onDeleteEmpty)
            .semantics { contentDescription = label }.padding(vertical = padding).bringIntoViewRequester(requester),
        textStyle = OwnText.line.copy(color = MaterialTheme.colorScheme.onSurface),
        keyboardOptions = options, keyboardActions = if (onEnter == null) KeyboardActions.Default else KeyboardActions { onEnter() },
        onTextLayout = { layout = it }, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
    ) { field ->
        Box {
            if (hint != null && text.isEmpty()) {
                Text(hint, Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
            field()
        }
    }
}

/**
 * A real keyboard's keys in a text field: Tab goes to the next control instead of into the text, and Enter does what
 * the on-screen keyboard's does. Every text field has this.
 */
@Composable
fun Modifier.typingKeys(isEmpty: Boolean = false, onEnter: (() -> Unit)? = null, onDeleteEmpty: (() -> Unit)? = null): Modifier {
    val focus = LocalFocusManager.current
    val mark = LocalFocusMark.current
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onPlaced { place = it }.onFocusChanged { if (it.isFocused) mark.field = place else if (mark.field == place) mark.field = null }.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return@onPreviewKeyEvent false
        when (event.key) {
            Key.Tab -> focus.moveFocus(if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next).let { true }
            Key.Enter, Key.NumPadEnter -> onEnter?.invoke() != null
            Key.Backspace -> if (isEmpty) onDeleteEmpty?.invoke() != null else false
            else -> false
        }
    }
}

/** Room kept around whatever has the focus when it is scrolled into view, so the line being typed isn't squeezed against the keyboard, and Add under it shows. */
@OptIn(ExperimentalFoundationApi::class)
class RoomToType(private val density: Density) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val spare = ((containerSize - size) / 2).coerceAtLeast(0f)
        val above = with(density) { 12.dp.toPx() }.coerceAtMost(spare)
        val below = with(density) { 88.dp.toPx() }.coerceAtMost(spare)
        val top = offset - above
        val bottom = offset + size + below
        return when {
            top >= 0 && bottom <= containerSize -> 0f
            // A long note: it can't all be shown, and its cursor asks for itself.
            size > containerSize && offset < containerSize && offset + size > 0 -> 0f
            top < 0 -> top
            else -> bottom - containerSize
        }
    }
}

/** What [focusMark] needs to know. */
class FocusMark {
    /** The text field being typed in. */
    var field by mutableStateOf<LayoutCoordinates?>(null)
}

val LocalFocusMark = staticCompositionLocalOf { FocusMark() }

/**
 * A ring around the control that a real keyboard's Tab or arrows have reached. Goes on a whole window: the app, and
 * each dialog or menu. Text fields show their cursor instead.
 *
 * @param onEscape what the Escape key does there: the same as Back. False when it does nothing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.focusMark(onEscape: () -> Boolean): Modifier {
    val mark = LocalFocusMark.current
    val mode = LocalInputModeManager.current
    val color = MaterialTheme.colorScheme.onSurface
    var window by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var focused by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    return onKeyEvent { it.key == Key.Escape && it.type == KeyEventType.KeyDown && onEscape() }.onPlaced { window = it }.onFocusedBoundsChanged { focused = it }.drawWithContent {
        drawContent()
        val control = focused?.takeIf { it.isAttached } ?: return@drawWithContent
        val whole = window?.takeIf { it.isAttached } ?: return@drawWithContent
        val isTyping = mark.field?.takeIf { it.isAttached }?.findRootCoordinates() == whole.findRootCoordinates() // Not when it is under this dialog.
        if (isTyping || mode.inputMode != InputMode.Keyboard) return@drawWithContent
        val bounds = whole.localBoundingBoxOf(control)
        if (bounds.isEmpty) return@drawWithContent
        ring(color, bounds.inflate(3.dp.toPx()))
    }
}

private fun DrawScope.ring(color: Color, around: Rect) = drawRoundRect(color, around.topLeft, around.size, CornerRadius(14.dp.toPx()), Stroke(3.dp.toPx()))

/** A page to read, with little or nothing on it to press: a real keyboard can reach the text itself and turn it. Goes before [scroll]'s own modifier. */
@Composable
fun Modifier.pageKeys(scroll: ScrollState): Modifier {
    val scope = rememberCoroutineScope()
    val mode = LocalInputModeManager.current
    val color = MaterialTheme.colorScheme.onSurface
    var isReached by remember { mutableStateOf(false) }
    return onFocusChanged { isReached = it.isFocused }.onKeyEvent { event ->
        if (!isReached || event.type != KeyEventType.KeyDown) return@onKeyEvent false
        val page = scroll.viewportSize * 0.85f
        val by = when (event.key) {
            Key.DirectionDown -> page / 6
            Key.DirectionUp -> -page / 6
            Key.PageDown, Key.Spacebar -> if (event.isShiftPressed) -page else page
            Key.PageUp -> -page
            Key.MoveHome -> -scroll.value.toFloat()
            Key.MoveEnd -> (scroll.maxValue - scroll.value).toFloat()
            else -> return@onKeyEvent false
        }
        scope.launch { scroll.animateScrollBy(by) }
        true
    }.drawWithContent {
        drawContent()
        if (isReached && mode.inputMode == InputMode.Keyboard) ring(color, Rect(Offset.Zero, size).deflate(5.dp.toPx()))
    }.focusTarget()
}
