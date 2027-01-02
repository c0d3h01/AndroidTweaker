package com.c0d3h01.androidtweaker.feature.guide

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.components.flower.seed
import com.c0d3h01.androidtweaker.ui.components.page.Hero
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap

private class GuidePage(@param:StringRes val title: Int, @param:StringRes val summary: Int, val topics: List<Pair<Int, Int>>)

private val pages = listOf(
  GuidePage(R.string.guide_home, R.string.guide_home_body, listOf(
    R.string.guide_access_title to R.string.guide_access_detail,
    R.string.guide_shortcuts_title to R.string.guide_shortcuts_detail,
  )),
  GuidePage(R.string.guide_tune, R.string.guide_tune_body, listOf(
    R.string.guide_profiles_title to R.string.guide_profiles_detail,
    R.string.tune_boot_reapply to R.string.guide_reapply_detail,
  )),
  GuidePage(R.string.guide_battery, R.string.guide_battery_body, listOf(
    R.string.battery_tab_usage to R.string.guide_usage_detail,
    R.string.battery_monitor to R.string.guide_history_detail,
  )),
  GuidePage(R.string.guide_monitor, R.string.guide_monitor_body, listOf(
    R.string.monitor_comparison to R.string.guide_comparison_detail,
    R.string.logs_title to R.string.guide_logs_detail,
  )),
)

/** Four steps through the app. Each one opens a quarter of the flower. */
@Composable
fun UserGuide(onClose: () -> Unit) {
  var step by rememberSaveable { mutableIntStateOf(0) }
  val still = LocalReduceMotion.current
  val slide = with(LocalDensity.current) { 26.dp.roundToPx() }
  Sheet(
    stringResource(R.string.guide_title), onClose,
    foot = {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Dots(step + 1, pages.size) }
        PetalButton(stringResource(if (step == pages.lastIndex) R.string.guide_done else R.string.guide_next), wide = false) { if (step == pages.lastIndex) close() else step++ }
      }
    },
  ) {
    AnimatedContent(
      step, transitionSpec = {
        if (still) fadeIn(snap()) togetherWith fadeOut(snap())
        else (fadeIn(Motion.fade(400)) + slideInHorizontally(Motion.fade(400)) { slide }) togetherWith fadeOut(Motion.fade(120))
      },
      label = "guide",
    ) { shown ->
      val page = pages[shown]
      val profile = Profile.entries[shown]
      Column {
        Hero({ Bloom(profile.bloom, LocalPaint.current.of(profile).fill, it, count = 100, lit = 25f * (shown + 1)) }, size = 92.dp) {
          Text(stringResource(page.title), Modifier.semantics { heading() }, style = Type.name.copy(fontSize = 19.sp, lineHeight = 22.8.sp))
        }
        Lead(stringResource(page.summary), color = LocalPaint.current.ink)
        page.topics.forEach { (topic, detail) ->
          Column(Modifier.heightIn(min = 46.dp).padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, Arrangement.Center) {
            Text(stringResource(topic), style = Type.row)
            Text(stringResource(detail), style = Type.second, color = LocalPaint.current.ink2)
          }
        }
      }
    }
  }
}

@Composable
private fun Dots(step: Int, steps: Int) {
  val paint = LocalPaint.current
  val label = stringResource(R.string.guide_progress, step, steps)
  Row(Modifier.clearAndSetSemantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    repeat(steps) { index ->
      val on by animateFloatAsState(if (index < step) 1f else 0f, motionOrSnap(Motion.pop(450)), label = "dot")
      val path = remember { Path() }
      Canvas(Modifier.size(12.dp)) { seed(path, center, size.minDimension / 2 * (0.7f + 0.3f * on), on.coerceIn(0f, 1f), 0f, lerp(paint.off, paint.mode.fill, on.coerceIn(0f, 1f))) }
    }
  }
}
