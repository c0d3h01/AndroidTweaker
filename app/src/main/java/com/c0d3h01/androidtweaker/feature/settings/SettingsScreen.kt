package com.c0d3h01.androidtweaker.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.c0d3h01.androidtweaker.ui.components.UserGuide
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.domain.update.UpdateChannel
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.ShapedIcon
import com.c0d3h01.androidtweaker.ui.components.Silhouette
import com.c0d3h01.androidtweaker.ui.theme.AppShape
import com.c0d3h01.androidtweaker.ui.components.InfoRow
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.Reveal
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals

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
      override fun setBetaUpdates(enabled: Boolean) =
        model.updates.setChannel(if (enabled) UpdateChannel.BETA else UpdateChannel.STABLE)
    }
  }
  val showAccess = LocalShowAccess.current
  val askNotifications = com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission()
  val context = LocalContext.current
  var guide by rememberSaveable { mutableStateOf(false) }
  var uninstall by rememberSaveable { mutableStateOf(false) }
  val signals = LocalSignals.current
  val version = model.updates.currentVersion
  LifecycleResumeEffect(Unit) {
    model.refresh()
    onPauseOrDispose {}
  }

  ScreenScaffold(title = stringResource(R.string.nav_settings)) {
    item(key = "guide") {
      RowGroup { NavRow(stringResource(R.string.guide_title), icon = Icons.Outlined.Info, iconShape = Silhouette.SoftBurst) { guide = true } }
    }
    item(key = "access") {
      SectionHeader(stringResource(R.string.access_title))
      val accessTint = if (state.mode.isRoot) signals.good else if (state.mode.hasShell) signals.info else MaterialTheme.colorScheme.error
      AppCard(onClick = showAccess, container = MaterialTheme.colorScheme.surfaceContainerHigh, shape = AppShape.hero) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          ShapedIcon(Icons.Rounded.AdminPanelSettings, shape = Silhouette.Clover, container = accessTint.copy(alpha = 0.2f), content = accessTint, size = 56.dp, iconSize = 28.dp)
          Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(stringResource(state.mode.label), style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
              state.root?.takeIf { it.granted }?.let { listOfNotNull(it.manager, it.managerVersion).joinToString(" ") }
                ?: stringResource(if (state.mode.hasShell) R.string.settings_access_ready else R.string.settings_access_none),
              style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          FilledTonalButton(onClick = showAccess) { Text(stringResource(R.string.settings_manage)) }
        }
        state.root?.takeIf { it.granted }?.let { root ->
          VSpace(8.dp)
          root.selinux?.let { InfoRow("SELinux", it) }
          root.suPath?.let { InfoRow("su", it) }
        }
      }
    }
    item(key = "updates") {
      SectionHeader(stringResource(R.string.settings_updates))
      UpdateCard(
        version,
        update,
        state.app.autoUpdateCheck,
        state.app.lastUpdateCheck,
        updateActions,
        betaUpdates = (state.app.updateChannel ?: model.updates.defaultChannel) == UpdateChannel.BETA,
      )
    }
    item(key = "appearance") {
      SectionHeader(stringResource(R.string.settings_appearance))
      AppearanceCard(state.app, model::update)
    }
    item(key = "notifications") {
      SectionHeader(stringResource(R.string.settings_notifications))
      RowGroup {
        SwitchRow(stringResource(R.string.channel_activity_name), state.app.activityNotifications, { v -> if (v) askNotifications(); model.update { it.copy(activityNotifications = v) } }, description = stringResource(R.string.channel_activity_desc), icon = Icons.Rounded.Notifications, iconShape = Silhouette.Clover)
        Reveal(state.app.activityNotifications && !state.notificationsAllowed) {
          Column {
            RowDivider()
            NavRow(stringResource(R.string.settings_notifications_blocked), description = stringResource(R.string.settings_notifications_blocked_desc), onClick = model::openNotificationSettings)
          }
        }
        RowDivider()
        NavRow(stringResource(R.string.battery_alerts), description = stringResource(R.string.settings_battery_alerts_desc), icon = Icons.Rounded.BatteryChargingFull, iconShape = Silhouette.Sunny) { onOpen(Route.BatteryAlerts) }
      }
    }
    item(key = "tools") {
      SectionHeader(stringResource(R.string.settings_tools))
      RowGroup {
        NavRow(stringResource(R.string.logs_title), description = stringResource(R.string.settings_logs_desc), icon = Icons.Rounded.Receipt, iconShape = Silhouette.Pill) { onOpen(Route.Logs) }
        RowDivider()
        NavRow(stringResource(R.string.diag_title), description = stringResource(R.string.settings_diag_desc), icon = Icons.Rounded.Science, iconShape = Silhouette.Flower) { onOpen(Route.Diagnostics) }
      }
    }
    item(key = "support") {
      SectionHeader(stringResource(R.string.settings_support))
      AppCard(onClick = model::openSponsors, container = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.extraLarge) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          ShapedIcon(Icons.Rounded.Favorite, shape = Silhouette.Heart, container = MaterialTheme.colorScheme.tertiary, content = MaterialTheme.colorScheme.onTertiary, size = 52.dp, iconSize = 22.dp)
          Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(stringResource(R.string.settings_support_title), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onTertiaryContainer)
            Text(stringResource(R.string.settings_support_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
          }
        }
      }
    }
    item(key = "about") {
      SectionHeader(stringResource(R.string.settings_about))
      RowGroup {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
          InfoRow(stringResource(R.string.settings_version), version)
          InfoRow(stringResource(R.string.settings_engine), TweakEngine.ENGINE_VERSION)
          state.selection.profile?.let { InfoRow(stringResource(R.string.settings_active_profile), stringResource(it.label)) }
        }
        RowDivider()
        NavRow(stringResource(R.string.settings_source), description = "github.com/c0d3h01/AndroidTweaker", icon = Icons.Rounded.Code, iconShape = Silhouette.Gem) {
          model.openUrl("https://github.com/c0d3h01/AndroidTweaker")
        }
      }
      if (state.engine.busy) {
        VSpace(8.dp)
        StatusPill(stringResource(R.string.engine_running), MaterialTheme.colorScheme.primary, dot = true)
      }
    }
    item(key = "uninstall") {
      RowGroup {
        NavRow(stringResource(R.string.remove_title), icon = Icons.Outlined.DeleteForever, enabled = !state.engine.busy) { uninstall = true }
      }
    }
  }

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
