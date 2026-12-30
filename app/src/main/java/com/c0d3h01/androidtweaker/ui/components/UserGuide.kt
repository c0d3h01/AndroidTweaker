package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap

/** What a page is for, in a few sentences. */
@Composable
fun HelpSheet(@StringRes title: Int, @StringRes text: Int, onDismiss: () -> Unit) =
  
  // "About heat", but "About CPU usage".
  Sheet(stringResource(R.string.help_about, stringResource(title).let { if (it.take(2).all(Char::isUpperCase)) it else it.replaceFirstChar(Char::lowercase) }), onDismiss) {
    Lead(stringResource(text), small = true, color = LocalPaint.current.ink)
  }

private class GuidePage(@param:StringRes val title: Int, @param:StringRes val summary: Int, val topics: List<Pair<Int, Int>>)

private val pages = listOf(
  GuidePage(R.string.guide_home, R.string.guide_home_body, listOf(
    R.string.guide_access_title to R.string.guide_access_detail,
    R.string.guide_shortcuts_title to R.string.guide_shortcuts_detail,
  )),
  GuidePage(R.string.guide_tune, R.string.guide_tune_body, listOf(
    R.string.guide_profiles_title to R.string.guide_profiles_detail,
    R.string.tune_boot_reapply to R.string.guide_reapply_detail,
    R.string.clean_art to R.string.guide_art_detail,
  )),
  GuidePage(R.string.guide_battery, R.string.guide_battery_body, listOf(
    R.string.battery_tab_usage to R.string.guide_usage_detail,
    R.string.battery_monitor to R.string.guide_history_detail,
    R.string.feat_charging to R.string.help_feat_charging,
  )),
  GuidePage(R.string.guide_monitor, R.string.guide_monitor_body, listOf(
    R.string.monitor_cpu_usage to R.string.monitor_cpu_help,
    R.string.monitor_comparison to R.string.monitor_comparison_note,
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
      Dots(step + 1, pages.size)
      PetalButton(stringResource(if (step == pages.lastIndex) R.string.guide_done else R.string.guide_next)) { if (step == pages.lastIndex) close() else step++ }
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
        Bloom(profile.bloom, LocalPaint.current.of(profile).fill, Modifier.padding(bottom = 14.dp).offset(x = (-8).dp).size(150.dp), count = 100, lit = 25f * (shown + 1))
        Text(stringResource(page.title), Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Type.sheetTitle.copy(fontSize = 28.sp, lineHeight = 31.4.sp))
        Lead(stringResource(page.summary), small = true)
        page.topics.forEach { (topic, detail) ->
          Column(Modifier.padding(vertical = 10.dp).semantics(mergeDescendants = true) {}) {
            Text(stringResource(topic), style = Type.row)
            Text(stringResource(detail), Modifier.padding(top = 1.dp), style = Type.second, color = LocalPaint.current.ink2)
          }
        }
        Spacer(Modifier.height(30.dp))
      }
    }
  }
}

@Composable
private fun Dots(step: Int, steps: Int) {
  val paint = LocalPaint.current
  val label = stringResource(R.string.guide_progress, step, steps)
  Row(Modifier.padding(top = 2.dp, bottom = 8.dp).clearAndSetSemantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    repeat(steps) { index ->
      val on by animateFloatAsState(if (index < step) 1f else 0f, motionOrSnap(Motion.pop(450)), label = "dot")
      val path = remember { Path() }
      Canvas(Modifier.size(12.dp)) { seed(path, center, size.minDimension / 2 * (0.7f + 0.3f * on), on.coerceIn(0f, 1f), 0f, lerp(paint.off, paint.mode.fill, on.coerceIn(0f, 1f))) }
    }
  }
}
