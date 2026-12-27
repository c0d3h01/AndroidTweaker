package com.c0d3h01.androidtweaker.ui.components

import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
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

/** Full-row switch with title and note; the whole row toggles. */
@Composable
fun SwitchRow(
  title: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  description: String? = null,
  icon: ImageVector? = null,
  enabled: Boolean = true,
) {
  val haptic = rememberHaptic()
  OptionRow(
    title, description, icon, enabled,
    modifier.toggleable(checked, enabled = enabled, role = Role.Switch) {
      haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
      onChange(it)
    },
  ) { Switch(checked = checked, onCheckedChange = null, enabled = enabled) }
}

/**
 * Opens something: a page, a sheet or a dialog. [accent] marks a [value] that differs from the default.
 * With [open], the row unfolds in place and its arrow shows which way.
 */
@Composable
fun NavRow(
  title: String,
  modifier: Modifier = Modifier,
  description: String? = null,
  value: String? = null,
  accent: Boolean = false,
  icon: ImageVector? = null,
  enabled: Boolean = true,
  open: Boolean? = null,
  onClick: () -> Unit,
) {
  val haptic = rememberHaptic()
  OptionRow(
    title, description, icon, enabled,
    modifier.clickable(enabled = enabled, role = Role.Button) {
      haptic(HapticFeedbackType.ContextClick)
      onClick()
    },
  ) {
    if (value != null) {
      Text(
        value, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp),
        style = if (accent) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
        color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    val arrow = when (open) {
      null -> Icons.AutoMirrored.Rounded.KeyboardArrowRight
      true -> Icons.Rounded.ExpandLess
      false -> Icons.Rounded.ExpandMore
    }
    Icon(arrow, open?.let { stringResource(if (it) R.string.row_close else R.string.row_open) }, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

/** Does something at once, and shows that while it runs. */
@Composable
fun ActionRow(title: String, running: Boolean, enabled: Boolean = true, description: String? = null, onClick: () -> Unit) {
  val haptic = rememberHaptic()
  val ready = enabled && !running
  OptionRow(
    title, description, null, enabled || running,
    Modifier.clickable(enabled = ready, role = Role.Button) {
      haptic(HapticFeedbackType.ContextClick)
      onClick()
    },
  ) { if (running) BusyIndicator() }
}

/** Shows something that is set elsewhere. */
@Composable
fun ValueRow(title: String, value: String, description: String? = null) =
  OptionRow(title, description, null, true, Modifier) {
    Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }

/** The one layout of every option: icon, title with a note, and what stands at its end. */
@Composable
private fun OptionRow(
  title: String,
  description: String?,
  icon: ImageVector?,
  enabled: Boolean,
  modifier: Modifier,
  end: @Composable RowScope.() -> Unit,
) {
  val fade by animateFloatAsState(if (enabled) 1f else 0.45f, Motion.effects(), label = "rowAlpha")
  Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp).alpha(fade),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (icon != null) Icon(icon, null, Modifier.padding(end = 6.dp).size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    end()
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

/** Hairline between two rows. */
@Composable
fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

/** Rows that belong together share one surface. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  Column(
    modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
      .background(MaterialTheme.colorScheme.surfaceContainer)
      .animateContentSize(Motion.size),
  ) { content() }
}

/** The surface of [RowGroup] for the rows of a lazy list, which are drawn one by one. */
@Composable
fun Modifier.groupItem(index: Int, count: Int): Modifier {
  val corner = MaterialTheme.shapes.large
  val shape = corner.copy(
    topStart = if (index == 0) corner.topStart else ZeroCornerSize, topEnd = if (index == 0) corner.topEnd else ZeroCornerSize,
    bottomStart = if (index == count - 1) corner.bottomStart else ZeroCornerSize, bottomEnd = if (index == count - 1) corner.bottomEnd else ZeroCornerSize,
  )
  return fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
}

/** A short state in its color. */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier, dot: Boolean = false) {
  Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (dot) PulsingDot(color)
    Text(text, style = MaterialTheme.typography.labelLarge, color = color)
  }
}

/** Quiet title above a group, closer to that group than to the one before it. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
  Row(
    modifier.fillMaxWidth().padding(start = 2.dp, top = 8.dp).heightIn(min = 28.dp).semantics { heading() },
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(title, style = MaterialTheme.typography.bodySmallEmphasized, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    // Drawn small to keep the title near its group; Compose still takes taps on 48 dp.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) { trailing() }
  }
}

/** The one action a [SectionHeader] can offer. */
@Composable
fun HeaderAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
  TextButton(onClick, Modifier.heightIn(min = 28.dp), enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp)) {
    Text(text, style = MaterialTheme.typography.bodySmallEmphasized)
  }
}

/** A risk that is in effect right now. */
@Composable
fun WarningNote(lead: String, body: String) {
  val warn = LocalSignals.current.warn
  Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(Icons.Outlined.WarningAmber, null, Modifier.size(22.dp), tint = warn)
    Text(
      buildAnnotatedString {
        withStyle(SpanStyle(color = warn, fontWeight = FontWeight.SemiBold)) { append(lead) }
        append(" $body")
      },
      style = MaterialTheme.typography.bodyMedium,
    )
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
