package com.c0d3h01.androidtweaker.feature.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.BarEffect
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.settings.ThemePalette
import androidx.compose.ui.draw.clip
import com.c0d3h01.androidtweaker.ui.components.IconBadge
import com.c0d3h01.androidtweaker.ui.components.Silhouette
import com.c0d3h01.androidtweaker.ui.components.rememberPolygonShape
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SegmentedControl
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.appPalette

@Composable
internal fun AppearanceCard(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
  val supportsWallpaper = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  val dark = settings.theme == ThemeMode.DARK || (settings.theme == ThemeMode.SYSTEM && isSystemInDarkTheme())
  RowGroup {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(Icons.Rounded.DarkMode, shape = Silhouette.Arch)
        Text(
          stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(start = 16.dp),
        )
      }
      VSpace(12.dp)
      SegmentedControl(ThemeMode.entries.map { stringResource(it.label) }, settings.theme.ordinal, { index ->
        update { it.copy(theme = ThemeMode.entries[index]) }
      })
    }
    RowDivider()
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
      Text(stringResource(R.string.settings_palette), style = MaterialTheme.typography.titleMedium)
      VSpace(4.dp)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemePalette.entries.forEach { palette ->
          FilterChip(
            selected = !(supportsWallpaper && settings.dynamicColor) && settings.palette == palette,
            onClick = { update { it.copy(palette = palette, dynamicColor = false) } },
            label = { Text(stringResource(palette.label)) },
            leadingIcon = {
              Box(Modifier.size(18.dp).clip(rememberPolygonShape(Silhouette.Cookie)).background(appPalette(palette, dark).primary))
            },
            shape = CircleShape,
          )
        }
      }
    }
    RowDivider()
    if (supportsWallpaper) {
      SwitchRow(
        stringResource(R.string.settings_dynamic), settings.dynamicColor, { value -> update { it.copy(dynamicColor = value) } },
        description = stringResource(R.string.settings_dynamic_desc), icon = Icons.Rounded.Palette,
      )
      RowDivider()
    }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
      Text(stringResource(R.string.settings_bar_effect), style = MaterialTheme.typography.titleMedium)
      VSpace(3.dp)
      Text(
        stringResource(R.string.settings_bar_effect_desc), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      VSpace(10.dp)
      SegmentedControl(BarEffect.entries.map { stringResource(it.label) }, settings.barEffect.ordinal, { index ->
        update { it.copy(barEffect = BarEffect.entries[index]) }
      })
    }
    RowDivider()
    SwitchRow(
      stringResource(R.string.settings_black), settings.pureBlack, { value -> update { it.copy(pureBlack = value) } },
      description = stringResource(R.string.settings_black_desc), icon = Icons.Rounded.Contrast,
    )
    RowDivider()
    SwitchRow(
      stringResource(R.string.settings_haptics), settings.haptics, { value -> update { it.copy(haptics = value) } },
      description = stringResource(R.string.settings_haptics_desc), icon = Icons.Rounded.Vibration,
    )
  }
}
