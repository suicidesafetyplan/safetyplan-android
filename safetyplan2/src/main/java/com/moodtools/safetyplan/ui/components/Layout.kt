package com.moodtools.safetyplan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.ui.theme.isLargeText

/** Between the screen's edge and its cards. */
val PagePadding: Dp = 16.dp

/** Between the cards of one group. */
val GroupGap: Dp = 3.dp

/** Keeps lines readable on a tablet or in landscape: at most this wide, in the middle. */
fun Modifier.readableWidth(): Modifier = fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth()

/** The shape of card [index] of [count] in a group: round outside, nearly square between. */
fun groupedShape(index: Int, count: Int): Shape {
    val top = if (index == 0) 28.dp else 6.dp
    val bottom = if (index == count - 1) 28.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** One card, alone or in a group (then with [groupedShape]). */
@Composable
fun Card(modifier: Modifier = Modifier, shape: Shape = groupedShape(0, 1), content: @Composable () -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLowest, content = content)
}

/** Rows shown as one group of cards. */
@Composable
fun CardGroup(rows: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(GroupGap)) {
        rows.forEachIndexed { index, row -> Card(shape = groupedShape(index, rows.size), content = row) }
    }
}

/** A plain blue icon with a line of text, and an arrow when it opens something. */
@Composable
fun CardRow(text: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge) {
    Surface(onClick, modifier.fillMaxWidth().semantics { role = Role.Button }, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Row(
            Modifier.heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Text(text, Modifier.weight(1f), style = style)
            Chevron()
        }
    }
}

/** The arrow at the end of a row that opens something. */
@Composable
fun Chevron(modifier: Modifier = Modifier) {
    Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A small heading above a card. */
@Composable
fun SmallHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall,
    )
}

/** The bar of a tab: its name, and icon buttons at the end. */
@Composable
fun TabBar(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        actions()
    }
}

/** The bar of a screen with a back arrow. [isInPage] is false on a tab, which isn't a [Page]: the tabs already stand beside the content there. */
@Composable
fun BackBar(title: String, onBack: () -> Unit, backLabel: String = stringResource(R.string.common_back), isInPage: Boolean = true) {
    if (isInPage && hasSideBar()) {
        SideBar({ BarIcon(R.drawable.ic_arrow_back, backLabel, onBack); SideTitle(title) })
        return
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BarIcon(R.drawable.ic_arrow_back, backLabel, onBack)
        Text(title, Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

/** The bar of a sheet: text buttons at the sides and the title between them, or below them when text is large. */
@Composable
fun SheetBar(title: String, start: @Composable () -> Unit = {}, end: @Composable () -> Unit = {}) {
    if (hasSideBar()) {
        SideBar({ start(); SideTitle(title) }, end)
        return
    }
    val heading: @Composable (Modifier) -> Unit = {
        Text(title, it.semantics { heading() }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), Alignment.CenterStart) { start() }
            if (!isLargeText()) heading(Modifier.weight(1.6f).padding(horizontal = 8.dp))
            Box(Modifier.weight(1f), Alignment.CenterEnd) { end() }
        }
        if (isLargeText()) heading(Modifier.fillMaxWidth().padding(8.dp))
    }
}

/** A phone on its side, or a low split screen. With the keyboard up there is hardly any height left. */
@Composable
fun isShort(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp

/** [isShort], with room beside the content for a [SideBar]. */
@Composable
fun hasSideBar(): Boolean = isShort() && with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp

/** The share of the width on each side of the content that [SideBar] has. */
private const val SIDE = 0.18f

/** A [Page]'s bar when the screen [hasSideBar]: its buttons stand beside the content, so they are in reach and take no height from what is being typed. */
@Composable
fun SideBar(start: @Composable ColumnScope.() -> Unit, end: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        Column(Modifier.weight(SIDE), content = start)
        Spacer(Modifier.weight(1 - 2 * SIDE))
        Box(Modifier.weight(SIDE), Alignment.TopEnd) { end() }
    }
}

@Composable
private fun SideTitle(title: String) {
    // It names the page and is never the only place that does, so the largest text sizes don't break it into pieces here.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
        Text(title, Modifier.padding(horizontal = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(hyphens = Hyphens.Auto))
    }
}

@Composable
fun BarIcon(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(48.dp)) { Icon(painterResource(icon), contentDescription = label) }
}

/** A whole screen over the tabs: [bar] stays, [content] scrolls under or, when the screen [hasSideBar], beside it. Clear of the keyboard and the system bars. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Page(bar: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(density) { RoomToType(density) }) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                // The bar comes first, also for Tab. The content is one and the same when the phone turns, so its field keeps the cursor and the keyboard.
                val isBeside = hasSideBar()
                if (isBeside) bar()
                Column(Modifier.fillMaxSize()) {
                    if (!isBeside) Box(Modifier.readableWidth()) { bar() }
                    Row(Modifier.weight(1f)) {
                        if (isBeside) Spacer(Modifier.weight(SIDE))
                        Column(Modifier.weight(if (isBeside) 1 - 2 * SIDE else 1f).fillMaxHeight(), content = content)
                        if (isBeside) Spacer(Modifier.weight(SIDE))
                    }
                }
                SnackbarHost(LocalNotices.current.host, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}
