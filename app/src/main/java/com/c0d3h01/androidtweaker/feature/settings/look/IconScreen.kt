package com.c0d3h01.androidtweaker.feature.settings.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.LauncherIcon
import com.c0d3h01.androidtweaker.feature.settings.SettingsViewModel
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

@get:DrawableRes
private val LauncherIcon.image: Int
  get() = when (this) {
    LauncherIcon.FLOWER -> R.mipmap.ic_launcher
    LauncherIcon.NEON -> R.mipmap.ic_icon_neon
    LauncherIcon.REACTOR -> R.mipmap.ic_icon_reactor
    LauncherIcon.TARGET -> R.mipmap.ic_icon_target
    LauncherIcon.PIXEL -> R.mipmap.ic_icon_pixel
    LauncherIcon.INFERNO -> R.mipmap.ic_icon_inferno
    LauncherIcon.STEALTH -> R.mipmap.ic_icon_stealth
  }

@Composable
fun IconScreen(onBack: () -> Unit, model: SettingsViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  IconContent(state.app, model::update, onBack)
}

@Composable
fun IconContent(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit) {
  val haptic = rememberHaptic()
  Page(stringResource(R.string.icon_title), onBack = onBack) {
    item(key = "icons") {
      Column(Modifier.padding(bottom = 8.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LauncherIcon.entries.chunked(4).forEach { row ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { icon ->
              Choice(icon, icon == settings.icon, Modifier.weight(1f)) {
                haptic(HapticFeedbackType.SegmentTick)
                update { it.copy(icon = icon) }
              }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
          }
        }
      }
      Foot(stringResource(R.string.icon_foot), Modifier.padding(bottom = PAGE_END))
    }
  }
}

@Composable
private fun Choice(icon: LauncherIcon, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val paint = LocalPaint.current
  val interaction = rememberInteraction()
  Column(
    modifier.pressScale(interaction, 0.94f).clip(petal(22.dp, 7.dp)).background(if (chosen) paint.tint else Color.Transparent)
      .selectable(chosen, interaction, indication = null, role = Role.RadioButton, onClick = onClick).padding(top = 8.dp, bottom = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    IconImage(icon, 54.dp)
    Text(
      stringResource(icon.label), style = Type.label.copy(fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold),
      color = if (chosen) paint.mode.text else paint.ink2,
    )
  }
}

/** The icon itself, with corners of the same share at every [size]. The home screen cuts it in its own shape. */
@Composable
internal fun IconImage(icon: LauncherIcon, size: Dp, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val pixels = with(LocalDensity.current) { size.roundToPx() }
  val image = remember(icon, pixels) { ContextCompat.getDrawable(context, icon.image)!!.whole(pixels).asImageBitmap() }
  Image(image, null, modifier.size(size).clip(RoundedCornerShape(size * 0.3f)))
}

/** Both layers of an adaptive icon without the mask of the phone. A launcher shows the middle two thirds of them. */
private fun Drawable.whole(pixels: Int): Bitmap {
  if (this !is AdaptiveIconDrawable) return toBitmap(pixels, pixels)
  val bitmap = createBitmap(pixels, pixels)
  val canvas = Canvas(bitmap)
  val more = pixels / 4
  listOfNotNull(background, foreground).forEach {
    it.setBounds(-more, -more, pixels + more, pixels + more)
    it.draw(canvas)
  }
  return bitmap
}
