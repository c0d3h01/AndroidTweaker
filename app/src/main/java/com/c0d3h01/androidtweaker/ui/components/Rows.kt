package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.graphics.shapes.RoundedPolygon
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Readout

/**
 * Leading icon for rows and cards: the icon sits in a tinted expressive silhouette
 * (a nine-sided cookie by default) rather than a plain rounded square.
 */
@Composable
fun IconBadge(
  icon: ImageVector,
  tint: Color = MaterialTheme.colorScheme.primary,
  modifier: Modifier = Modifier,
  shape: RoundedPolygon = Silhouette.Cookie,
) {
  ShapedIcon(icon, modifier, shape = shape, container = tint.copy(alpha = 0.16f), content = tint, size = 40.dp, iconSize = 22.dp)
}

/** Full-row switch with title, description and optional badge; the whole row toggles. */
@Composable
fun SwitchRow(
  title: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  description: String? = null,
  icon: ImageVector? = null,
  enabled: Boolean = true,
  badge: String? = null,
  iconShape: RoundedPolygon = Silhouette.Cookie,
) {
  val haptic = rememberHaptic()
  val fade by animateFloatAsState(if (enabled) 1f else 0.45f, Motion.effects(), label = "rowAlpha")
  Row(
    modifier
      .fillMaxWidth()
      .heightIn(min = 64.dp)
      .toggleable(checked, enabled = enabled, role = Role.Switch) {
        haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        onChange(it)
      }
      .padding(horizontal = 20.dp, vertical = 12.dp)
      .alpha(fade),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null && !compactWidth()) {
      IconBadge(icon, shape = iconShape)
      Spacer(Modifier.width(16.dp))
    }
    Column(Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
        if (badge != null) {
          Spacer(Modifier.width(8.dp))
          StatusPill(badge, MaterialTheme.colorScheme.tertiary)
        }
      }
      if (description != null) {
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
    Spacer(Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = null,
      enabled = enabled,
      thumbContent = if (checked) {
        { Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
      } else null,
    )
  }
}

/** Navigational row with trailing value and chevron. */
@Composable
fun NavRow(
  title: String,
  modifier: Modifier = Modifier,
  description: String? = null,
  value: String? = null,
  icon: ImageVector? = null,
  enabled: Boolean = true,
  iconShape: RoundedPolygon = Silhouette.Cookie,
  onClick: () -> Unit,
) {
  val haptic = rememberHaptic()
  Row(
    modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .clickable(enabled = enabled, role = Role.Button) {
        haptic(HapticFeedbackType.ContextClick)
        onClick()
      }
      .padding(horizontal = 20.dp, vertical = 12.dp)
      .alpha(if (enabled) 1f else 0.45f),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null && !compactWidth()) {
      IconBadge(icon, shape = iconShape)
      Spacer(Modifier.width(16.dp))
    }
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      if (description != null) Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (value != null) {
      Text(value, style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.primary, maxLines = 1)
      Spacer(Modifier.width(4.dp))
    }
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

/** Label / monospaced value pair. */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
  Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    Spacer(Modifier.width(12.dp))
    Text(value, style = Readout.small, color = valueColor, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1.2f))
  }
}

/** True inside a [RowGroup], where dividers become gaps between list segments. */
internal val LocalSegmented = staticCompositionLocalOf { false }

/**
 * Separates rows. Inside a [RowGroup] it opens a thin gap to the page so each row
 * reads as its own segment; elsewhere it is an inset hairline.
 */
@Composable
fun RowDivider() {
  if (LocalSegmented.current) {
    Spacer(Modifier.fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.surface))
  } else {
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
  }
}

/**
 * A segmented list: rows share one container with large outer corners and are
 * split by small gaps, the Material 3 Expressive list treatment.
 */
@Composable
fun RowGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  Column(
    modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
      .background(MaterialTheme.colorScheme.surfaceContainer)
      .animateContentSize(Motion.size)
      .padding(vertical = 4.dp),
  ) {
    CompositionLocalProvider(LocalSegmented provides true) { content() }
  }
}

/** Small capsule label. */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier, dot: Boolean = false) {
  Surface(shape = CircleShape, color = color.copy(alpha = 0.16f), modifier = modifier) {
    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      if (dot) PulsingDot(color)
      Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
  }
}

/** Section title above a group: emphasized and tinted so sections scan quickly. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
  Row(
    modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 8.dp, end = 4.dp, top = 16.dp, bottom = 2.dp).semantics { heading() },
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
    trailing()
  }
}

/** Content that slides open/closed with springs. */
@Composable
fun Reveal(visible: Boolean, content: @Composable () -> Unit) {
  AnimatedVisibility(
    visible,
    enter = expandVertically(Motion.size) + fadeIn(Motion.effects()),
    exit = shrinkVertically(Motion.size) + fadeOut(Motion.effects()),
  ) { content() }
}

/** Phones narrower than 360 dp (or zoomed displays) drop decorative row icons to keep text readable. */
@Composable
internal fun compactWidth(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360
