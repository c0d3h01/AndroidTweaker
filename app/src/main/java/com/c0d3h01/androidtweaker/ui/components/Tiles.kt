package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Readout

/** A compact instrument: icon, caption and a rolling monospaced value. */
@Composable
fun StatTile(
  label: String,
  value: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  tint: Color = MaterialTheme.colorScheme.primary,
  onClick: (() -> Unit)? = null,
  footer: @Composable (() -> Unit)? = null,
) {
  AppCard(modifier = modifier, onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
      Spacer(Modifier.size(8.dp))
      Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Spacer(Modifier.height(10.dp))
    RollingText(value, Readout.medium)
    if (footer != null) {
      Spacer(Modifier.height(8.dp))
      footer()
    }
  }
}

/** Lays tiles out two per row. */
@Composable
fun TileGrid(tiles: List<@Composable (Modifier) -> Unit>, modifier: Modifier = Modifier) = androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
  val columns = when {
    maxWidth < 300.dp -> 1
    maxWidth >= 600.dp && tiles.size >= 4 -> 4
    else -> 2
  }
  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    tiles.chunked(columns).forEach { row ->
      Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        row.forEach { tile -> tile(Modifier.weight(1f).fillMaxHeight()) }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) =
  Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(horizontal = 4.dp))
