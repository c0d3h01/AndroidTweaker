package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.domain.pattern.Garden
import com.c0d3h01.androidtweaker.feature.live.LiveShape
import com.c0d3h01.androidtweaker.feature.scripts.ScriptsShape
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.flower.Glyph
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.rows.rowOut
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap

@Composable
fun TuneScreen(onOpen: (Route) -> Unit, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  TuneContent(state, onOpen)
}

/** One page of the garden. */
private class Plot(val label: Int, val state: String, val on: Boolean, val shape: BloomShape, val route: Route, val size: Double)

@Composable
fun TuneContent(state: TuneUiState, onOpen: (Route) -> Unit) {
  val resources = LocalResources.current
  fun plot(label: Int, summary: String, on: Boolean, needsRoot: Boolean, shape: BloomShape, route: Route, large: Boolean = false): Plot {
    val usable = if (needsRoot) state.mode.isRoot else state.mode.hasShell
    val text = if (usable) summary else resources.getString(if (needsRoot) R.string.needs_root else R.string.sum_not_connected)
    return Plot(label, text, on && usable, shape, route, if (large) 160.0 else if (on && usable) 132.0 else 120.0)
  }
  fun page(category: FeatureCategory, large: Boolean = false) =
    plot(category.label, category.summary(state.features, resources), category.isOn(state.features), category.needsRoot && category != FeatureCategory.MAINTENANCE, category.shape, Route.Feature(category.name), large)
  val auto = state.auto.enabled
  val plots = listOf(
    page(FeatureCategory.CHARGING, large = true),
    plot(R.string.auto_enable, resources.getString(if (auto) R.string.on else R.string.off), auto, true, SmartShape, Route.Smart, large = true),
  ) + listOf(
    FeatureCategory.HEAT, FeatureCategory.DISPLAY, FeatureCategory.STANDBY, FeatureCategory.NETWORK,
    FeatureCategory.APP_MODES, FeatureCategory.REMOVE_APPS, FeatureCategory.MAINTENANCE,
  ).filter { it.visible(state.features) }.map { page(it) } +
    plot(R.string.tune_advanced, resources.getString(R.string.sum_advanced), false, true, AdvancedShape, Route.Advanced) +
    // Reading and writing scripts needs no shell.
    Plot(R.string.scripts_title, if (state.scripts == 0) resources.getString(R.string.scripts_read_and_edit) else resources.getQuantityString(R.plurals.scripts_yours, state.scripts, state.scripts), state.scripts > 0, ScriptsShape, Route.Scripts, 132.0) +
    // Neither do the readings that Android gives every app.
    Plot(R.string.live_title, resources.getString(if (state.overlay) R.string.on else R.string.live_plot), state.overlay, LiveShape, Route.Live, 132.0)

  Page(stringResource(R.string.nav_tune)) {
    if (!state.mode.isRoot) item(key = "access") { AccessBanner(state.mode) }
    item(key = "garden") { Plots(plots, onOpen) }
  }
}

@Composable
private fun Plots(plots: List<Plot>, onOpen: (Route) -> Unit) {
  // Names that a large font makes wider need larger circles.
  val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.3f).toDouble()
  BoxWithConstraints(Modifier.rowOut(6.dp)) {
    val width = maxWidth.value.toDouble()
    // The two large ones stand side by side on a small phone too.
    val scale = if (fontScale > 1) fontScale else minOf(1.0, width / 326)
    val garden = remember(plots.map { it.size }, width, scale) { Garden.pack(plots.map { minOf(it.size * scale, width) }, width) }
    Box(Modifier.fillMaxWidth().padding(bottom = PAGE_END).height(garden.height.dp)) {
      plots.forEachIndexed { i, plot ->
        val place = garden.plots[i]
        // They come out of the middle, one after another.
        val still = LocalReduceMotion.current
        val grown = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(Unit) { grown.animateTo(1f, tween(750, delayMillis = i * 18, easing = Motion.bounce)) }
        PlotCircle(
          plot,
          Modifier.offset((place.x - place.radius).dp, (place.y - place.radius).dp).size((place.radius * 2).dp).graphicsLayer {
            val away = 1 - grown.value
            translationX = ((width / 2 - place.x) * away).dp.toPx()
            translationY = ((garden.height / 2 - place.y) * away).dp.toPx()
            scaleX = 0.2f + 0.8f * grown.value
            scaleY = scaleX
            alpha = (grown.value * 2).coerceIn(0f, 1f)
          },
        ) { onOpen(plot.route) }
      }
    }
  }
}

@Composable
private fun PlotCircle(plot: Plot, modifier: Modifier, onClick: () -> Unit) {
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  val down by interaction.collectIsPressedAsState()
  val pressed by animateFloatAsState(if (down) 1f else 0f, motionOrSnap(Motion.pop()), label = "plot")
  val fill by animateColorAsState(if (plot.on) paint.tint else paint.soft, Motion.fade(500), label = "plotFill")
  Column(
    modifier.graphicsLayer { scaleX = 1 - 0.05f * pressed; scaleY = scaleX }.clip(CircleShape).background(fill)
      .clickable(interaction, indication = null, role = Role.Button) {
        haptic(HapticFeedbackType.ContextClick)
        onClick()
      }.padding(horizontal = 10.dp),
    Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
  ) {
    Glyph(plot.shape, plot.on, 40.dp, Modifier.padding(bottom = 1.dp).graphicsLayer { scaleX = 1 + 0.25f * pressed; scaleY = scaleX; rotationZ = 20 * pressed })
    Text(stringResource(plot.label), style = Type.value.copy(fontWeight = FontWeight.Bold, lineHeight = 17.4.sp, letterSpacing = (-0.015).em), textAlign = TextAlign.Center)
    Text(plot.state, style = Type.label.copy(fontSize = 12.5.sp, lineHeight = 15.sp), color = paint.ink2, textAlign = TextAlign.Center)
  }
}

/** Says what is missing without root, and connects it. */
@Composable
internal fun AccessBanner(mode: AccessMode) = Note(
  stringResource(if (mode.hasShell) R.string.tune_banner_shizuku else R.string.tune_banner_none),
  stringResource(if (mode.hasShell) R.string.tune_banner_shizuku_body else R.string.tune_banner_none_body),
  icon = Icons.Plug, action = stringResource(R.string.access_connect), onAction = LocalShowAccess.current,
)
