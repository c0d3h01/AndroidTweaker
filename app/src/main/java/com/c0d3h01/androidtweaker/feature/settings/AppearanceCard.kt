package com.c0d3h01.androidtweaker.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.ui.components.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
internal fun AppearanceCard(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
  val themes = ThemeMode.entries.associateWith { stringResource(it.label) }
  RowGroup {
    ChoiceRow(stringResource(R.string.settings_theme), ThemeMode.entries, settings.theme, themes::getValue, { mode -> update { it.copy(theme = mode) } })
    RowDivider()
    SwitchRow(
      stringResource(R.string.settings_black), settings.pureBlack, { value -> update { it.copy(pureBlack = value) } },
      description = stringResource(R.string.settings_black_desc),
    )
    RowDivider()
    SwitchRow(stringResource(R.string.settings_haptics), settings.haptics, { value -> update { it.copy(haptics = value) } })
  }
}
