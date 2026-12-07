package com.c0d3h01.androidtweaker.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.core.update.UpdateError
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.IconBadge
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import androidx.compose.ui.platform.LocalContext

interface UpdateActions {
  fun check()
  fun download(info: UpdateInfo)
  fun cancel()
  fun install()
  fun skip(info: UpdateInfo)
  fun openPage(url: String)
  fun setAutoCheck(enabled: Boolean)
  fun setBetaUpdates(enabled: Boolean)
}

/** One surface for the whole update flow; its content follows the state. */
@Composable
fun UpdateCard(
  current: String,
  state: UpdateState,
  autoCheck: Boolean,
  lastChecked: Long,
  actions: UpdateActions,
  betaUpdates: Boolean,
) {
  val context = LocalContext.current
  val signals = LocalSignals.current
  var notes by remember(betaUpdates) { mutableStateOf<UpdateInfo?>(null) }
  AppCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 20.dp, bottom = 6.dp)) {
    AnimatedContent(state, contentKey = { it::class }, label = "update") { s ->
      Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        val info = when (s) {
          is UpdateState.Available -> s.info
          is UpdateState.Downloading -> s.info
          is UpdateState.Ready -> s.info
          is UpdateState.Installing -> s.info
          is UpdateState.NeedsPermission -> s.info
          is UpdateState.Failed -> s.info
          else -> null
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconBadge(
            when {
              s is UpdateState.Failed -> Icons.Rounded.ErrorOutline
              info != null -> Icons.Rounded.NewReleases
              s is UpdateState.UpToDate -> Icons.Rounded.CheckCircle
              else -> Icons.Rounded.SystemUpdate
            },
            when {
              s is UpdateState.Failed -> MaterialTheme.colorScheme.error
              info != null -> MaterialTheme.colorScheme.primary
              s is UpdateState.UpToDate -> signals.good
              else -> MaterialTheme.colorScheme.secondary
            },
          )
          Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(
              when {
                info != null && s !is UpdateState.Failed -> stringResource(R.string.update_available, info.version.toString())
                s is UpdateState.Failed -> stringResource(R.string.update_failed)
                s is UpdateState.Checking -> stringResource(R.string.update_checking)
                s is UpdateState.UpToDate -> stringResource(R.string.update_up_to_date)
                else -> stringResource(R.string.update_title)
              },
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              when (s) {
                is UpdateState.Failed -> stringResource(
                  when (s.error) {
                    UpdateError.NETWORK -> R.string.update_error_network
                    UpdateError.CHECKSUM -> R.string.update_error_checksum
                    UpdateError.SIGNATURE -> R.string.update_error_signature
                    UpdateError.BUILD -> R.string.update_error_build
                    UpdateError.INSTALL -> R.string.update_error_install
                  },
                )
                is UpdateState.NeedsPermission -> stringResource(R.string.update_needs_permission)
                else -> if (lastChecked > 0) stringResource(R.string.update_installed_checked, current, TimeText.dateClock(context, lastChecked))
                else stringResource(R.string.update_installed, current)
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        VSpace(16.dp)
        when (s) {
          is UpdateState.Downloading -> {
            LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
            VSpace(8.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(stringResource(R.string.update_downloading, (s.progress * 100).toInt()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
              TextButton(onClick = actions::cancel) { Text(stringResource(R.string.action_cancel)) }
            }
          }
          is UpdateState.Installing -> LinearProgressIndicator(Modifier.fillMaxWidth())
          is UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
          else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
              s is UpdateState.Ready || s is UpdateState.NeedsPermission -> Button(onClick = actions::install) { Text(stringResource(R.string.update_install)) }
              s is UpdateState.Failed && (s.error == UpdateError.SIGNATURE || s.error == UpdateError.BUILD) && info != null ->
                Button(onClick = { actions.openPage(info.pageUrl) }) { Text(stringResource(R.string.update_open_page)) }
              info != null -> Button(onClick = { actions.download(info) }) { Text(stringResource(R.string.update_download, sizeText(info.apk.size))) }
              else -> FilledTonalButton(onClick = actions::check) { Text(stringResource(R.string.update_check)) }
            }
            if (info != null) TextButton(onClick = { notes = info }) { Text(stringResource(R.string.update_whats_new)) }
          }
        }
        VSpace(8.dp)
      }
    }
    RowDivider()
    SwitchRow(
      stringResource(R.string.update_beta),
      betaUpdates,
      actions::setBetaUpdates,
      description = stringResource(if (betaUpdates) R.string.update_beta_on else R.string.update_beta_off),
      enabled = state.canChangeChannel,
    )
    RowDivider()
    SwitchRow(stringResource(R.string.update_auto), autoCheck, actions::setAutoCheck, description = stringResource(R.string.update_auto_desc))
  }

  notes?.let { info ->
    ModalBottomSheet(onDismissRequest = { notes = null }) {
      Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(info.title, style = MaterialTheme.typography.headlineSmall)
        info.publishedAt?.take(10)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        VSpace(12.dp)
        Text(
          info.notes.ifBlank { stringResource(R.string.update_no_notes) },
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
        )
        VSpace(16.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(onClick = { notes = null; actions.download(info) }) { Text(stringResource(R.string.update_download, sizeText(info.apk.size))) }
          TextButton(onClick = { notes = null; actions.skip(info) }) { Text(stringResource(R.string.update_skip)) }
          TextButton(onClick = { actions.openPage(info.pageUrl) }) { Text(stringResource(R.string.update_on_github)) }
        }
      }
    }
  }
}

private fun sizeText(bytes: Long): String = if (bytes <= 0) "" else String.format(java.util.Locale.US, "%.1f MB", bytes / 1_048_576.0)
