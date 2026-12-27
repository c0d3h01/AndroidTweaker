package com.c0d3h01.androidtweaker.feature.settings

import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import com.c0d3h01.androidtweaker.ui.components.ChoiceRow
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.BarEffect
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.settings.ThemePalette
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.appPalette

@Composable
internal fun AppearanceCard(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
  val supportsWallpaper = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  val dark = settings.theme == ThemeMode.DARK || (settings.theme == ThemeMode.SYSTEM && isSystemInDarkTheme())
  val defaults = AppSettings()
  // No palette stands for the colors of the wallpaper, which is the default where Android offers them.
  val palettes = (if (supportsWallpaper) listOf(null) else emptyList()) + ThemePalette.entries
  val wallpaper = stringResource(R.string.palette_wallpaper)
  val names = ThemePalette.entries.associateWith { stringResource(it.label) }
  val themes = ThemeMode.entries.associateWith { stringResource(it.label) }
  val bars = BarEffect.entries.associateWith { stringResource(it.label) }
  RowGroup {
    ChoiceRow(stringResource(R.string.settings_theme), ThemeMode.entries, settings.theme, themes::getValue, { mode -> update { it.copy(theme = mode) } })
    RowDivider()
    ChoiceRow(
      stringResource(R.string.settings_palette), palettes, settings.palette.takeUnless { supportsWallpaper && settings.dynamicColor },
      { it?.let(names::getValue) ?: wallpaper },
      { palette -> update { if (palette == null) it.copy(dynamicColor = true) else it.copy(palette = palette, dynamicColor = false) } },
      leading = { palette ->
        if (palette == null) Icon(Icons.Rounded.Wallpaper, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Box(Modifier.size(18.dp).background(appPalette(palette, dark).primary, CircleShape))
      },
    )
    RowDivider()
    ChoiceRow(
      stringResource(R.string.settings_bar_effect), BarEffect.entries.sortedByDescending { it == defaults.barEffect }, settings.barEffect, bars::getValue,
      { effect -> update { it.copy(barEffect = effect) } }, sheetNote = stringResource(R.string.settings_bar_effect_desc),
    )
    RowDivider()
    SwitchRow(
      stringResource(R.string.settings_black), settings.pureBlack, { value -> update { it.copy(pureBlack = value) } },
      description = stringResource(R.string.settings_black_desc),
    )
    RowDivider()
    SwitchRow(stringResource(R.string.settings_haptics), settings.haptics, { value -> update { it.copy(haptics = value) } })
  }
}
