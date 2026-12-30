package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.IconButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R

private val CONTENT_MAX_WIDTH = 640.dp

/** Clearance for the content and bottom actions drawn underneath the phone dock. */
internal val LocalDockClearance = staticCompositionLocalOf { 0.dp }

/**
 * A screen: a slim title bar, [tabs] pinned under it, and a width-capped list that
 * scrolls behind the bars. [bottomAction] stays above the navigation dock and the list
 * ends clear of it; wrap it in a [BottomActionBar] so the list also fades out under it.
 * Without a [title] the list starts at the top of the screen.
 */
@Composable
fun ScreenScaffold(
  title: String?,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
  actions: @Composable RowScope.() -> Unit = {},
  tabs: (@Composable () -> Unit)? = null,
  refreshing: Boolean = false,
  onRefresh: (() -> Unit)? = null,
  listState: LazyListState = rememberLazyListState(),
  bottomAction: (@Composable () -> Unit)? = null,
  spacing: Dp = 12.dp,
  content: LazyListScope.() -> Unit,
) {
  val dockClearance = LocalDockClearance.current
  val colors = MaterialTheme.colorScheme
  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    containerColor = colors.surface,
    topBar = {
      Box(
        Modifier.fillMaxWidth().background(colors.surface)
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.Center,
      ) {
        if (title != null) Column(Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth()) {
          Row(
            Modifier.fillMaxWidth().heightIn(min = if (onBack == null) 64.dp else 52.dp).padding(start = if (onBack == null) 16.dp else 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (onBack != null) {
              IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
            }
            Text(
              title, Modifier.weight(1f).semantics { heading() }, style = if (onBack == null) MaterialTheme.typography.headlineLargeEmphasized else MaterialTheme.typography.titleLarge, color = colors.onSurface,
              maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            actions()
          }
          tabs?.invoke()
        }
      }
    },
    bottomBar = {
      Column(Modifier.fillMaxWidth()) {
        bottomAction?.invoke()
        Spacer(Modifier.height(dockClearance))
      }
    },
  ) { padding ->
    Box(
      Modifier.fillMaxSize().background(colors.surface)
        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
    ) {
      val list: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
          LazyColumn(
            state = listState,
            overscrollEffect = null,
            modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
            contentPadding = PaddingValues(
              start = 16.dp, end = 16.dp,
              top = padding.calculateTopPadding() + 12.dp,
              bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing),
          ) {
            content()
          }
        }
      }
      if (onRefresh != null) {
        val refreshState = rememberPullToRefreshState()
        PullToRefreshBox(
          isRefreshing = refreshing, onRefresh = onRefresh, state = refreshState, modifier = Modifier.fillMaxSize(),
          indicator = {
            PullToRefreshDefaults.LoadingIndicator(
              state = refreshState, isRefreshing = refreshing,
              modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding()),
            )
          },
        ) { list() }
      } else {
        list()
      }
    }
  }
}

/** Text tabs for the title bar. They scroll when they don't fit. */
@Composable
fun PageTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
  val haptic = rememberHaptic()
  PrimaryScrollableTabRow(selected, containerColor = Color.Transparent, edgePadding = 4.dp, minTabWidth = 0.dp) {
    labels.forEachIndexed { index, label ->
      Tab(
        selected = index == selected,
        onClick = {
          if (index != selected) haptic(HapticFeedbackType.SegmentTick)
          onSelect(index)
        },
        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContentColor = MaterialTheme.colorScheme.onSurface,
      ) {
        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
          Text(label, style = if (index == selected) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.titleMedium, maxLines = 1)
        }
      }
    }
  }
}

/** The backing for a [ScreenScaffold] bottom action: fades from clear to the screen color. */
@Composable
fun BottomActionBar(content: @Composable () -> Unit) {
  val surface = MaterialTheme.colorScheme.surface
  Box(
    Modifier.fillMaxWidth()
      .drawWithCache {
        val fade = Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface), endY = 24.dp.toPx())
        onDrawBehind { drawRect(fade) }
      }
      .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
      .padding(top = 24.dp, bottom = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth().padding(horizontal = 16.dp)) { content() }
  }
}
