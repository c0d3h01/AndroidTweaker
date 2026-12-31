package com.c0d3h01.androidtweaker.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Pill
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

/** Explains the two privileged backends and connects either in place. */
@Composable
fun AccessSheet(
  mode: AccessMode,
  connecting: Boolean,
  shizukuRunning: Boolean,
  shizukuInstalled: Boolean,
  onRoot: () -> Unit,
  onShizuku: () -> Unit,
  onOpenShizuku: () -> Unit,
  onDismiss: () -> Unit,
) = Sheet(stringResource(R.string.access_title), onDismiss) {
  Lead(stringResource(R.string.access_body))
  Backend(Icons.Shield, stringResource(R.string.access_root_title), stringResource(R.string.access_root_body), mode == AccessMode.ROOT) {
    PetalButton(stringResource(R.string.access_connect_root), busy = connecting, onClick = onRoot)
  }
  Backend(
    Icons.Terminal, stringResource(R.string.access_shizuku_title), stringResource(R.string.access_shizuku_body),
    mode == AccessMode.SHIZUKU || mode == AccessMode.SHIZUKU_ROOT,
  ) {
    if (shizukuRunning) PetalButton(stringResource(R.string.access_grant_shizuku), weight = Weight.QUIET, enabled = !connecting, onClick = onShizuku)
    else PetalButton(stringResource(if (shizukuInstalled) R.string.access_start_shizuku else R.string.access_get_shizuku), weight = Weight.QUIET, onClick = onOpenShizuku)
  }
}

@Composable
private fun Backend(icon: ImageVector, title: String, body: String, connected: Boolean, action: @Composable () -> Unit) {
  val paint = LocalPaint.current
  Column(Modifier.padding(top = 10.dp, bottom = 22.dp)) {
    Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
      Icon(icon, null, Modifier.size(22.dp), tint = paint.ink)
      Column(Modifier.weight(1f)) {
        Text(title, style = Type.row)
        Text(body, style = Type.label.copy(lineHeight = 19.3.sp), color = paint.ink2)
      }
    }
    if (connected) Pill(stringResource(R.string.access_connected), paint.mode.fill) else action()
  }
}
