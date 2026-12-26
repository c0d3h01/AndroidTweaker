package com.c0d3h01.androidtweaker.ui.components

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import dev.chrisbanes.haze.rememberHazeState

private const val TITLE_KEY = "screen-title"
private val CONTENT_MAX_WIDTH = 840.dp

/**
 * A screen with an expressive collapsing header. The title opens large and
 * emphasized at the top of the list; as it scrolls away, the same title fades into
 * the pinned glass bar, which stays put above a width-capped list that scrolls
 * behind both bars. [bottomAction] stays above the navigation dock and the list ends
 * clear of it; wrap it in a [BottomActionBar] so the list also fades out under it.
 */
@Composable
fun ScreenScaffold(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  onBack: (() -> Unit)? = null,
  actions: @Composable RowScope.() -> Unit = {},
  refreshing: Boolean = false,
  onRefresh: (() -> Unit)? = null,
  listState: LazyListState = rememberLazyListState(),
  bottomAction: (@Composable () -> Unit)? = null,
  content: LazyListScope.() -> Unit,
) {
  val haze = LocalBarBackdrop.current ?: rememberHazeState()
  val dockClearance = LocalDockClearance.current
  val colors = MaterialTheme.colorScheme
  // 0 while the large title is fully visible, 1 once it has scrolled under the bar.
  // Read while drawing: a scrolled pixel must not rebuild the bar and the title.
  val collapse = remember(listState) {
    derivedStateOf {
      val title = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == TITLE_KEY }
      when {
        listState.firstVisibleItemIndex > 0 || title == null -> 1f
        else -> (listState.firstVisibleItemScrollOffset / (title.size * 0.6f).coerceAtLeast(1f)).coerceIn(0f, 1f)
      }
    }
  }
  val collapsed by remember(collapse) { derivedStateOf { collapse.value > 0.5f } }
  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    containerColor = colors.surface,
    topBar = {
      Box(
        Modifier.fillMaxWidth().glassBar(haze, RectangleShape, edge = BarEdge.BOTTOM)
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.Center,
      ) {
        Row(
          Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (onBack != null) {
            FilledTonalIconButton(
              onClick = onBack,
              colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = colors.surfaceContainerHighest),
            ) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
            }
          } else {
            Image(
              painterResource(R.drawable.ic_launcher_foreground), null,
              Modifier.padding(start = 4.dp).size(40.dp).clip(rememberPolygonShape(Silhouette.Cookie))
                .background(colors.surfaceContainerHighest),
            )
          }
          // The small title appears only once the large one is gone, so screen readers hear it once.
          Column(
            Modifier.weight(1f).graphicsLayer { alpha = collapse.value; translationY = (1f - collapse.value) * 12.dp.toPx() }
              .then(if (collapsed) Modifier.semantics { heading() } else Modifier.clearAndSetSemantics {}),
          ) {
            Text(
              title, style = MaterialTheme.typography.titleLargeEmphasized, color = colors.onSurface,
              maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
          }
          actions()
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
      Modifier.fillMaxSize().background(colors.surface).barBackdrop(haze)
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
              top = padding.calculateTopPadding(),
              bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item(key = TITLE_KEY) { LargeTitle(title, subtitle, fade = { 1f - collapse.value }) }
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

@Composable
private fun LargeTitle(title: String, subtitle: String?, fade: () -> Float) {
  Column(
    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
      .graphicsLayer { alpha = 0.2f + 0.8f * fade() },
  ) {
    Text(
      title, Modifier.semantics { heading() },
      style = MaterialTheme.typography.displaySmallEmphasized, color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
    subtitle?.let {
      Text(
        it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
      )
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
