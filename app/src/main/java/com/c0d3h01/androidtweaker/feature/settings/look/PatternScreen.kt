package com.c0d3h01.androidtweaker.feature.settings.look

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.settings.SettingsViewModel
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.rowOut
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlin.random.Random
import kotlinx.coroutines.delay

private val FIRST = listOf(BloomTrait.DEFAULT_SEED, 8, 144, 377, 55, 21)

@Composable
fun PatternScreen(onBack: () -> Unit, model: SettingsViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  PatternContent(state.app, model::update, onBack)
}

/** Six patterns to choose from. The one the user has stays when six more grow. */
@Composable
fun PatternContent(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit) {
  var seeds by rememberSaveable { mutableStateOf(if (settings.patternSeed in FIRST) FIRST else listOf(settings.patternSeed) + FIRST.dropLast(1)) }
  var grown by remember { mutableStateOf(false) }
  val haptic = rememberHaptic()
  Page(stringResource(R.string.pattern_title), onBack = onBack) {
    item(key = "seeds") {
      Column(Modifier.rowOut().padding(bottom = 14.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        seeds.chunked(3).forEachIndexed { y, row ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEachIndexed { x, seed ->
              androidx.compose.runtime.key(seed) {
                Choice(seed, seed == settings.patternSeed, if (grown) y * 3 + x else 0, Modifier.weight(1f)) {
                  haptic(HapticFeedbackType.SegmentTick)
                  update { it.copy(patternSeed = seed) }
                }
              }
            }
          }
        }
      }
    }
    item(key = "more") {
      PetalButton(stringResource(R.string.pattern_more), Modifier.padding(bottom = 28.dp), Weight.QUIET, icon = Icons.Refresh) {
        grown = true
        val fresh = generateSequence { Random.nextInt(1, 10_000) }.distinct().filter { it != settings.patternSeed }.take(5)
        seeds = listOf(settings.patternSeed) + fresh
      }
    }
    item(key = "theme") {
      Sentence {
        words(stringResource(R.string.pattern_colors))
        pick(
          listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM), settings.theme,
          {
            stringResource(
              when (it) {
                ThemeMode.LIGHT -> R.string.pattern_light
                ThemeMode.DARK -> R.string.pattern_dark
                ThemeMode.SYSTEM -> R.string.pattern_system
              },
            )
          },
          { mode -> update { it.copy(theme = mode) } },
        )
      }
      Foot(stringResource(R.string.pattern_foot), Modifier.padding(bottom = PAGE_END))
    }
  }
}

/** One pattern with its number. A new one spins up out of nothing, [order] says after how many others. */
@Composable
private fun Choice(seed: Int, chosen: Boolean, order: Int, modifier: Modifier, onClick: () -> Unit) {
  val paint = LocalPaint.current
  val interaction = rememberInteraction()
  val still = LocalReduceMotion.current
  val open = remember { Animatable(if (order == 0 || still) 1f else 0f) }
  LaunchedEffect(Unit) {
    if (open.value < 1f) {
      delay(order * 45L)
      open.animateTo(1f, Motion.pop(600))
    }
  }
  Column(
    modifier.pressScale(interaction, 0.94f).clip(petal(34.dp, 9.dp)).background(if (chosen) paint.tint else Color.Transparent)
      .selectable(chosen, interaction, indication = null, role = Role.RadioButton, onClick = onClick).padding(top = 12.dp, bottom = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Bloom(
      (LocalProfile.current ?: Profile.BALANCED).bloom, paint.mode.fill,
      Modifier.size(88.dp).graphicsLayer {
        scaleX = 0.2f + 0.8f * open.value
        scaleY = scaleX
        rotationZ = -90 * (1 - open.value)
      },
      count = 100, trait = remember(seed) { BloomTrait.of(seed) },
    )
    Text("$seed", style = Type.label.copy(fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold), color = if (chosen) paint.mode.text else paint.ink2)
  }
}
