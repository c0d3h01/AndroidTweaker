package com.c0d3h01.androidtweaker.ui.components.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.upTo

internal val PAGE_WIDTH = 640.dp
private val BAR = 48.dp
private val SIDE = 16.dp
/** The space under each section, and under anything else that ends a page. */
internal val PAGE_END = 16.dp

/** Ends a page whose last rows are no [Section]. */
internal fun LazyListScope.pageEnd() = item(key = "end") { Spacer(Modifier.height(PAGE_END)) }

/** What the tabs at the bottom and the pages above them tell each other. */
class Dock {
  /** The height of the tabs with the bar of the system. Pages end above it. */
  var height by mutableStateOf(0.dp)
  /** The room below the last part of a page. The [PAGE_END] that every last part has comes on top. */
  var end by mutableStateOf(0.dp)
  /** Counts the taps on the tab that is open already. They bring its page back to the top. */
  var toTop by mutableStateOf(0)
}

internal val LocalDock = staticCompositionLocalOf { Dock() }

/**
 * A page: a slim bar with the title, which stays, and rows without boxes below it. [lead] stands before
 * the title, and [dock] above the tabs. A [plain] page starts with its content; only screen readers say its title.
 */
@Composable
fun Page(
  title: String, modifier: Modifier = Modifier, plain: Boolean = false, onBack: (() -> Unit)? = null, lead: (@Composable () -> Unit)? = null,
  actions: @Composable RowScope.() -> Unit = {}, listState: LazyListState = rememberLazyListState(), dock: (@Composable () -> Unit)? = null,
  content: LazyListScope.() -> Unit,
) {
  val paint = LocalPaint.current
  val tabs = LocalDock.current
  val cutout = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
  val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding() + 6.dp
  var topped by remember(tabs) { mutableStateOf(tabs.toTop) }
  LaunchedEffect(tabs.toTop) {
    if (tabs.toTop != topped) {
      topped = tabs.toTop
      listState.animateScrollToItem(0)
    }
  }
  Box(modifier.fillMaxSize().background(paint.page).windowInsetsPadding(cutout), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      Modifier.widthIn(max = PAGE_WIDTH).fillMaxSize(), listState,
      contentPadding = PaddingValues(
        start = SIDE, end = SIDE, top = top + if (plain) 2.dp else BAR + 4.dp,
        bottom = if (dock == null) tabs.end else tabs.height + 46.dp,
      ),
    ) {
      if (plain) item(key = "title") { Spacer(Modifier.fillMaxWidth().height(1.dp).semantics { heading(); contentDescription = title }) }
      content()
    }
    if (plain) Box(Modifier.fillMaxWidth().height(top).background(paint.page)) else Bar(title, top, onBack, lead, actions)
    if (dock != null) {
      // The page fades out behind the button, so that nothing shows in the gap above the tabs.
      Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(tabs.height + 66.dp).background(Brush.verticalGradient(0f to paint.page.copy(alpha = 0f), 0.25f to paint.page)))
      Box(Modifier.align(Alignment.BottomCenter).padding(bottom = tabs.height + 6.dp).widthIn(max = PAGE_WIDTH - SIDE * 2).padding(horizontal = SIDE)) { dock() }
    }
  }
}

@Composable
private fun Bar(title: String, top: Dp, onBack: (() -> Unit)?, lead: (@Composable () -> Unit)?, actions: @Composable RowScope.() -> Unit) {
  val paint = LocalPaint.current
  Box(Modifier.fillMaxWidth().background(paint.page), contentAlignment = Alignment.Center) {
    Row(
      Modifier.widthIn(max = PAGE_WIDTH).fillMaxWidth().padding(top = top).height(BAR).padding(start = if (onBack == null) SIDE else 4.dp, end = 8.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (onBack != null) RoundButton(Icons.Left, stringResource(R.string.action_back), onClick = onBack)
      lead?.invoke()
      // A long name or a large font makes the letters smaller before it cuts them.
      BasicText(
        title, Modifier.weight(1f).padding(start = if (lead == null) 0.dp else 4.dp).semantics { heading() }, style = Type.pageTitle.upTo(1.3f).copy(color = paint.ink),
        maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = Type.pageTitle.upTo(1.3f).fontSize, stepSize = 0.5.sp),
      )
      actions()
    }
  }
}
