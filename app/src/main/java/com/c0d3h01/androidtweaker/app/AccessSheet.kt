package com.c0d3h01.androidtweaker.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Pill
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.page.dottedAbove
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

/** Explains the two ways to reach Android's own settings, and connects either in place. [need]: what the tapped tweak misses. */
@Composable
fun AccessSheet(
  need: Need?,
  mode: AccessMode,
  connecting: Boolean,
  shizukuRunning: Boolean,
  onRoot: () -> Unit,
  onShizuku: () -> Unit,
  onOpenShizuku: () -> Unit,
  onDismiss: () -> Unit,
) = Sheet(
  stringResource(
    when (need) {
      Need.ROOT -> R.string.access_need_root
      Need.SHELL -> R.string.access_need_shell
      null -> R.string.access_title
    },
  ),
  onDismiss,
) {
  Lead(
    stringResource(
      when (need) {
        Need.ROOT -> R.string.access_need_root_body
        Need.SHELL -> R.string.access_need_shell_body
        null -> R.string.access_body
      },
    ),
  )
  if (need != Need.ROOT) Backend(
    Icons.Terminal, stringResource(R.string.access_shizuku_title), stringResource(R.string.access_shizuku_body),
    mode == AccessMode.SHIZUKU || mode == AccessMode.SHIZUKU_ROOT,
  ) {
    // Whether it asks, starts Shizuku or gets it first depends on the phone. For the user it is one step.
    PetalButton(stringResource(R.string.access_grant_shizuku), enabled = !connecting, height = 44.dp, wide = false, onClick = if (shizukuRunning) onShizuku else onOpenShizuku)
  }
  Backend(Icons.Shield, stringResource(R.string.access_root_title), stringResource(R.string.access_root_body), mode == AccessMode.ROOT) {
    PetalButton(stringResource(R.string.access_connect_root), weight = if (need == Need.ROOT) Weight.MAIN else Weight.QUIET, busy = connecting, height = 44.dp, wide = false, onClick = onRoot)
  }
  if (need != null) PetalButton(stringResource(R.string.access_not_now), Modifier.padding(top = 10.dp), Weight.QUIET) { close() }
}

@Composable
private fun Backend(icon: ImageVector, title: String, body: String, connected: Boolean, action: @Composable () -> Unit) {
  val paint = LocalPaint.current
  Row(Modifier.dottedAbove().fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(22.dp), tint = paint.mode.text)
    Column(Modifier.weight(1f)) {
      Text(title, style = Type.strong)
      Text(body, style = Type.second, color = paint.ink2)
    }
    if (connected) Pill(stringResource(R.string.access_connected), paint.mode.fill) else action()
  }
}
