package com.c0d3h01.androidtweaker.feature.settings

import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.components.ValueRow
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.c0d3h01.androidtweaker.ui.components.UserGuide
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.Reveal
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
fun SettingsScreen(onOpen: (Route) -> Unit, model: SettingsViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val update by model.updateState.collectAsStateWithLifecycle()
  val updateActions = remember(model) {
    object : UpdateActions {
      override fun check() = model.updates.checkNow()
      override fun download(info: com.c0d3h01.androidtweaker.domain.update.UpdateInfo) = model.updates.download(info)
      override fun cancel() = model.updates.cancelDownload()
      override fun install() = model.updates.install()
      override fun skip(info: com.c0d3h01.androidtweaker.domain.update.UpdateInfo) = model.updates.skip(info)
      override fun openPage(url: String) {
        model.openUrl(url)
      }
      override fun setAutoCheck(enabled: Boolean) = model.updates.setAutoCheck(enabled)
    }
  }
  val context = LocalContext.current
  var guide by rememberSaveable { mutableStateOf(false) }
  var uninstall by rememberSaveable { mutableStateOf(false) }
  LifecycleResumeEffect(Unit) {
    model.updates.resume()
    model.refresh()
    onPauseOrDispose {}
  }

  SettingsContent(
    state,
    updates = { UpdateCard(model.updates.currentVersion, update, state.app.autoUpdateCheck, state.app.lastUpdateCheck, updateActions) },
    onOpen, onGuide = { guide = true }, onUninstall = { uninstall = true }, model,
  )

  if (guide) UserGuide { guide = false }
  if (uninstall) AlertDialog(
    onDismissRequest = { uninstall = false },
    title = { Text(stringResource(R.string.remove_title)) },
    text = { Text(stringResource(R.string.remove_body)) },
    confirmButton = {
      TextButton(enabled = !state.engine.busy, onClick = {
        uninstall = false
        try {
          context.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", context.packageName, null)))
        } catch (_: ActivityNotFoundException) {
          Toast.makeText(context, R.string.remove_unavailable, Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
          Toast.makeText(context, R.string.remove_unavailable, Toast.LENGTH_LONG).show()
        }
      }) { Text(stringResource(R.string.remove_continue)) }
    },
    dismissButton = { TextButton(onClick = { uninstall = false }) { Text(stringResource(R.string.action_cancel)) } },
  )
}

@Composable
internal fun SettingsContent(
  state: SettingsUiState,
  updates: @Composable () -> Unit,
  onOpen: (Route) -> Unit,
  onGuide: () -> Unit,
  onUninstall: () -> Unit,
  model: SettingsActions,
) {
  val askNotifications = rememberNotificationPermission()
  ScreenScaffold(title = stringResource(R.string.nav_settings)) {
    item(key = "access") {
      val root = state.root?.takeIf { it.granted }
      RowGroup {
        NavRow(
          stringResource(R.string.access_title),
          description = if (!state.mode.hasShell) stringResource(R.string.settings_access_none) else listOfNotNull(
            stringResource(state.mode.label),
            root?.manager?.let { listOfNotNull(it, root.managerVersion).joinToString(" ") },
            root?.selinux?.let { "SELinux $it" },
            root?.suPath,
          ).joinToString(", "),
          value = stringResource(if (state.mode.hasShell) R.string.settings_manage else R.string.access_connect),
          accent = !state.mode.hasShell, onClick = LocalShowAccess.current,
        )
        RowDivider()
        updates()
      }
    }
    item(key = "appearance") {
      SectionHeader(stringResource(R.string.settings_appearance))
      AppearanceCard(state.app, model::update)
    }
    item(key = "notifications") {
      SectionHeader(stringResource(R.string.settings_notifications))
      RowGroup {
        NavRow(stringResource(R.string.battery_alerts), description = stringResource(R.string.settings_battery_alerts_desc)) { onOpen(Route.BatteryAlerts) }
        RowDivider()
        SwitchRow(
          stringResource(R.string.channel_activity_name), state.app.activityNotifications,
          { on -> if (on) askNotifications(); model.update { it.copy(activityNotifications = on) } },
          description = stringResource(R.string.channel_activity_desc),
        )
        Reveal(state.app.activityNotifications && !state.notificationsAllowed) {
          Column {
            RowDivider()
            NavRow(stringResource(R.string.settings_notifications_blocked), description = stringResource(R.string.settings_notifications_blocked_desc), onClick = model::openNotificationSettings)
          }
        }
      }
    }
    item(key = "help") {
      SectionHeader(stringResource(R.string.settings_help))
      RowGroup {
        NavRow(stringResource(R.string.guide_title), onClick = onGuide)
        RowDivider()
        NavRow(stringResource(R.string.home_device_details)) { onOpen(Route.Device) }
        RowDivider()
        NavRow(stringResource(R.string.logs_title)) { onOpen(Route.Logs) }
        RowDivider()
        NavRow(stringResource(R.string.diag_title), description = stringResource(R.string.settings_diag_desc)) { onOpen(Route.Diagnostics) }
      }
    }
    item(key = "about") {
      SectionHeader(stringResource(R.string.settings_about))
      RowGroup {
        ValueRow(stringResource(R.string.settings_engine), TweakEngine.ENGINE_VERSION)
        RowDivider()
        state.selection.profile?.let {
          ValueRow(stringResource(R.string.settings_active_profile), stringResource(it.label))
          RowDivider()
        }
        NavRow(stringResource(R.string.settings_source), description = "github.com/c0d3h01/AndroidTweaker") { model.openUrl("https://github.com/c0d3h01/AndroidTweaker") }
        RowDivider()
        NavRow(stringResource(R.string.settings_support_title), description = stringResource(R.string.settings_support_body), onClick = model::openSponsors)
        RowDivider()
        NavRow(
          stringResource(R.string.remove_title), description = if (state.engine.busy) stringResource(R.string.engine_running) else null,
          enabled = !state.engine.busy, onClick = onUninstall,
        )
      }
    }
  }
}
