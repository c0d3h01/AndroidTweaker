package com.c0d3h01.androidtweaker.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.update.UpdateError
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.charts.DotMeter
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.LocalStage
import com.c0d3h01.androidtweaker.ui.components.sheets.Message
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import java.util.Locale

interface UpdateActions {
  fun check()
  fun download(info: UpdateInfo)
  fun cancel()
  fun install()
  fun skip(info: UpdateInfo)
  fun openPage(url: String)
  fun setAutoCheck(enabled: Boolean)
}

/** The whole update in one row: it checks, opens the notes, shows the download and installs. */
@Composable
fun UpdateRow(current: String, state: UpdateState, actions: UpdateActions) {
  val stage = LocalStage.current
  val latest = stringResource(R.string.update_up_to_date)
  var notes by remember { mutableStateOf<UpdateInfo?>(null) }
  // Only a check that the user asked for gets an answer when there is nothing new.
  var asked by remember { mutableStateOf(false) }
  LaunchedEffect(state) {
    if (asked && state is UpdateState.UpToDate) stage.say(Message(latest, good = true))
    if (state !is UpdateState.Checking && state !is UpdateState.Idle) asked = false
  }
  AnimatedContent(state, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade(120)) }, contentKey = { it::class }, label = "update") { s ->
    val version = stringResource(R.string.update_version, current)
    @Composable
    fun row(title: String, description: String?, action: String?, busy: Boolean = false, onClick: () -> Unit = {}) =
      NavRow(title, description = description, value = action, accent = true, icon = Icons.Down, arrow = false, busy = busy, onClick = onClick)
    when (s) {
      is UpdateState.Checking -> row(stringResource(R.string.update_checking), null, null, busy = true)
      is UpdateState.Available -> row(stringResource(R.string.update_available, s.info.version.toString()), null, stringResource(R.string.update_view)) { notes = s.info }
      is UpdateState.Downloading -> Downloading(s.progress, actions::cancel)
      is UpdateState.Ready -> row(
        stringResource(R.string.update_ready, s.info.version.toString()), null, stringResource(R.string.update_install), onClick = actions::install,
      )
      is UpdateState.NeedsPermission -> row(
        stringResource(R.string.update_ready, s.info.version.toString()), stringResource(R.string.update_needs_permission), stringResource(R.string.update_install), onClick = actions::install,
      )
      is UpdateState.Installing -> row(stringResource(R.string.update_ready, s.info.version.toString()), stringResource(R.string.update_installing), null, busy = true)
      is UpdateState.Failed -> {
        val info = s.info
        val foreign = s.error == UpdateError.SIGNATURE || s.error == UpdateError.BUILD
        row(
          stringResource(R.string.update_failed),
          stringResource(
            when (s.error) {
              UpdateError.NETWORK -> R.string.update_error_network
              UpdateError.CHECKSUM -> R.string.update_error_checksum
              UpdateError.SIGNATURE -> R.string.update_error_signature
              UpdateError.BUILD -> R.string.update_error_build
              UpdateError.INSTALL -> R.string.update_error_install
            },
          ),
          stringResource(if (info == null) R.string.update_check else if (foreign) R.string.update_open else R.string.update_retry),
        ) { if (info == null) actions.check() else if (foreign) actions.openPage(info.pageUrl) else actions.download(info) }
      }
      else -> row(version, null, stringResource(R.string.update_check)) {
        asked = true
        actions.check()
      }
    }
  }
  notes?.let { info -> Notes(info, current, actions) { notes = null } }
}

@Composable
private fun Downloading(progress: Float, onCancel: () -> Unit) = Row(
  Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 4.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
) {
  Icon(Icons.Down, null, Modifier.size(20.dp), tint = LocalPaint.current.mode.text)
  Column(Modifier.weight(1f)) {
    Text(stringResource(R.string.update_downloading, (progress * 100).toInt()), Modifier.padding(bottom = 3.dp), style = Type.row)
    DotMeter(progress)
  }
  RoundButton(Icons.Close, stringResource(R.string.action_cancel), onClick = onCancel)
}

@Composable
private fun Notes(info: UpdateInfo, current: String, actions: UpdateActions, onDismiss: () -> Unit) = Sheet(
  info.title, onDismiss,
  foot = {
    PetalButton(stringResource(R.string.update_download, sizeText(info.apk.size))) { close { actions.download(info) } }
    PetalButton(stringResource(R.string.update_skip), weight = Weight.QUIET) { close { actions.skip(info) } }
  },
) {
  Lead(stringResource(R.string.update_installed, current))
  val lines = remember(info) { info.notes.lines().map { it.trim() }.filter { it.isNotEmpty() } }
  if (lines.isEmpty()) Text(stringResource(R.string.update_no_notes), style = Type.body)
  lines.forEach { line ->
    val point = line.removePrefix("- ").removePrefix("* ").takeIf { it != line }
    if (point == null) Text(line.trimStart('#', ' '), Modifier.padding(vertical = 3.dp), style = if (line.startsWith("#")) Type.section else Type.body)
    else Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Check, null, Modifier.size(14.dp), tint = LocalPaint.current.ink3)
      Text(point, style = Type.row)
    }
  }
}

private fun sizeText(bytes: Long): String = if (bytes <= 0) "" else String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
