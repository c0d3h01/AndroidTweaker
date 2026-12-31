package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.upTo

internal val PAGE_WIDTH = 640.dp
private val BAR = 54.dp

/** The space under each section, and under anything else that ends a page. */
internal val PAGE_END = 30.dp

/** Ends a page whose last rows are no [Section]. */
internal fun LazyListScope.pageEnd() = item(key = "end") { Spacer(Modifier.height(PAGE_END)) }

/** What the tabs at the bottom and the pages above them tell each other. */
class Dock {
  /** The height of the tabs with the bar of the system. Pages end above it. */
  var height by mutableStateOf(0.dp)
  /** The room below the last part of a page. The [PAGE_END] that every last part has comes on top. */
  var end by mutableStateOf(0.dp)
  /** The tabs lose their labels while the user reads down a page. */
  var small by mutableStateOf(false)
  /** Counts the taps on the tab that is open already. They bring its page back to the top. */
  var toTop by mutableStateOf(0)
}

internal val LocalDock = staticCompositionLocalOf { Dock() }

/**
 * A page: a large title that moves into the slim bar as the list scrolls, and rows without boxes.
 * A page that [onBack] leaves shows the pattern of its [glyph] beside the title. [dock] stays above the tabs.
 * A [plain] page starts with its content; only the bar and screen readers say its title.
 */
@Composable
fun Page(
  title: String, modifier: Modifier = Modifier, plain: Boolean = false, onBack: (() -> Unit)? = null, glyph: BloomShape? = null, glyphOn: Boolean = true,
  actions: @Composable RowScope.() -> Unit = {}, listState: LazyListState = rememberLazyListState(), dock: (@Composable () -> Unit)? = null,
  content: LazyListScope.() -> Unit,
) {
  val paint = LocalPaint.current
  val tabs = LocalDock.current
  val density = LocalDensity.current
  val cutout = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
  val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
  val stuck by remember(density) {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > with(density) { 34.dp.toPx() } }
  }
  LaunchedEffect(listState, tabs) {
    val far = with(density) { 60.dp.toPx() }
    val step = with(density) { 6.dp.toPx() }
    var before = 0f
    tabs.small = false
    snapshotFlow { listState.firstVisibleItemIndex * 4000f + listState.firstVisibleItemScrollOffset }.collect { at ->
      if (at <= far) tabs.small = false else if (at > before + step) tabs.small = true else if (at < before - step) tabs.small = false
      if (kotlin.math.abs(at - before) > step || at <= far) before = at
    }
  }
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
        start = 20.dp, end = 20.dp, top = top + if (onBack == null) 8.dp else 60.dp,
        bottom = if (dock == null) tabs.end else tabs.height + 78.dp,
      ),
    ) {
      item(key = "title") {
        if (plain) Spacer(Modifier.fillMaxWidth().height(1.dp).semantics { heading(); contentDescription = title }) else Row(
          Modifier.fillMaxWidth().padding(bottom = if (onBack == null) 10.dp else 18.dp).heightIn(min = if (onBack == null) 44.dp else if (glyph != null) 58.dp else 0.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(title, Modifier.weight(1f).padding(end = if (onBack == null) 88.dp else 0.dp).semantics { heading() }, style = Type.pageTitle.upTo(1.05f))
          if (glyph != null) Glyph(glyph, glyphOn, 58.dp)
        }
      }
      content()
    }
    val gone by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    // The buttons lie over a page that goes back, so nothing may slide under them.
    val covered by remember(density) {
      derivedStateOf { stuck || onBack != null && listState.firstVisibleItemScrollOffset > with(density) { 6.dp.toPx() } }
    }
    Bar(title, stuck, covered, gone, top, onBack, actions)
    if (dock != null) {
      // The page fades out behind the button, so that nothing shows in the gap above the tabs.
      Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(tabs.height + 96.dp).background(Brush.verticalGradient(0f to paint.page.copy(alpha = 0f), 0.4f to paint.page)))
      Box(Modifier.align(Alignment.BottomCenter).padding(bottom = tabs.height + 12.dp).widthIn(max = PAGE_WIDTH - 40.dp).padding(horizontal = 20.dp)) { dock() }
    }
  }
}

/** The slim bar. It names the page to screen readers once the large title is [gone]. */
@Composable
private fun Bar(title: String, stuck: Boolean, covered: Boolean, gone: Boolean, top: Dp, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit) {
  val paint = LocalPaint.current
  val shown by animateFloatAsState(if (stuck) 1f else 0f, motionOrSnap(Motion.fade(280)), label = "bar")
  val cover by animateFloatAsState(if (covered) 1f else 0f, motionOrSnap(Motion.fade(200)), label = "barCover")
  Box(Modifier.fillMaxWidth()) {
    Box(Modifier.matchParentSize().graphicsLayer { alpha = 0.96f * cover }.background(paint.page))
    Layout(
      {
        Box { if (onBack != null) RoundButton(Icons.Left, stringResource(R.string.action_back), onClick = onBack) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        Text(
          title,
          Modifier.graphicsLayer {
            alpha = shown
            translationY = (1 - shown) * 8.dp.toPx()
          }.clearAndSetSemantics {
            if (gone) {
              text = AnnotatedString(title)
              heading()
            }
          },
          style = Type.strong.upTo(1.2f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
      },
      Modifier.align(Alignment.Center).widthIn(max = PAGE_WIDTH).fillMaxWidth().padding(top = top).height(BAR).padding(horizontal = 14.dp),
    ) { (back, buttons, words), constraints ->
      val loose = constraints.copy(minWidth = 0, minHeight = 0)
      val start = back.measure(loose)
      val end = buttons.measure(loose)
      val gap = 8.dp.roundToPx()
      val room = (constraints.maxWidth - start.width - end.width - 2 * gap).coerceAtLeast(0)
      val name = words.measure(loose.copy(maxWidth = room))
      layout(constraints.maxWidth, constraints.maxHeight) {
        fun middle(height: Int) = (constraints.maxHeight - height) / 2
        start.placeRelative(0, middle(start.height))
        end.placeRelative(constraints.maxWidth - end.width, middle(end.height))
        // In the middle of the page, unless the buttons need that room.
        val from = start.width + gap
        name.placeRelative(((constraints.maxWidth - name.width) / 2).coerceIn(from, from + room - name.width), middle(name.height))
      }
    }
  }
}

/** The parts of a page. A seed under the words slides to the chosen one: its front leaves first, its back follows. */
@Composable
fun PageTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
  val haptic = rememberHaptic()
  val paint = LocalPaint.current
  val places = remember { mutableStateMapOf<Int, Float>() }
  val density = LocalDensity.current
  val quick = spring<Dp>(0.9f, 520f)
  val late = spring<Dp>(0.95f, 190f)
  val still = LocalReduceMotion.current
  val target = with(density) { (places[selected] ?: 0f).toDp() }
  var before by remember { mutableStateOf(target) }
  val right = target >= before
  LaunchedEffect(target) { before = target }
  val start by animateDpAsState(target, if (still) androidx.compose.animation.core.snap() else if (right) late else quick, label = "tabStart")
  val end by animateDpAsState(target, if (still) androidx.compose.animation.core.snap() else if (right) quick else late, label = "tabEnd")
  Box(Modifier.padding(bottom = 20.dp).height(46.dp).horizontalScroll(rememberScrollState())) {
    if (places.isNotEmpty()) {
      Canvas(Modifier.matchParentSize()) {
        val seed = 7.dp.toPx()
        val from = minOf(start, end).toPx()
        drawRoundRect(paint.mode.fill, Offset(from, 38.dp.toPx()), Size(maxOf(start, end).toPx() - from + seed, seed), CornerRadius(seed / 2))
      }
    }
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
      labels.forEachIndexed { index, label ->
        val active = index == selected
        val color by animateColorAsState(if (active) paint.ink else paint.ink2, Motion.fade(), label = "tab")
        Box(
          Modifier.onGloballyPositioned { places[index] = it.positionInParent().x }.height(44.dp)
            .selectable(active, rememberInteraction(), indication = null, role = Role.Tab) {
              if (!active) haptic(HapticFeedbackType.SegmentTick)
              onSelect(index)
            },
          contentAlignment = Alignment.CenterStart,
        ) { Text(label, style = Type.row.copy(fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold), color = color, maxLines = 1) }
      }
    }
  }
}

/** The content of [PageTabs]: it comes from the side of the word that was tapped. */
@Composable
fun TabContent(selected: Int, content: @Composable ColumnScope.(Int) -> Unit) {
  val still = LocalReduceMotion.current
  val slide = with(LocalDensity.current) { 14.dp.roundToPx() }
  AnimatedContent(
    selected,
    transitionSpec = {
      if (still) return@AnimatedContent fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap())
      val to = if (targetState > initialState) slide else -slide
      (fadeIn(Motion.fade(260)) + slideInHorizontally(Motion.fade(260)) { to }) togetherWith
        (fadeOut(Motion.fade(120)) + slideOutHorizontally(Motion.fade(260)) { -to }) using SizeTransform(clip = false)
    },
    label = "tabContent",
  ) { tab -> Column(Modifier.fillMaxWidth()) { content(tab) } }
}
