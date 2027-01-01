package com.c0d3h01.androidtweaker.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.feature.guide.UserGuide
import com.c0d3h01.androidtweaker.feature.settings.look.IconImage
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.LocalShowAccess
import com.c0d3h01.androidtweaker.ui.components.controls.Chips
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.components.rows.ActionCell
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.rows.Reveal
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.components.sheets.LocalStage
import com.c0d3h01.androidtweaker.ui.components.sheets.Message
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile
import com.c0d3h01.androidtweaker.ui.theme.animate

@Composable
fun SettingsScreen(onOpen: (Route) -> Unit, model: SettingsViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val update by model.updateState.collectAsStateWithLifecycle()
  val updateActions = remember(model) {
    object : UpdateActions {
      override fun check() = model.updates.checkNow()
      override fun download(info: UpdateInfo) = model.updates.download(info)
      override fun cancel() = model.updates.cancelDownload()
      override fun install() = model.updates.install()
      override fun skip(info: UpdateInfo) = model.updates.skip(info)
      override fun openPage(url: String) = model.openUrl(url)
      override fun setAutoCheck(enabled: Boolean) = model.updates.setAutoCheck(enabled)
    }
  }
  val context = LocalContext.current
  val stage = LocalStage.current
  val unavailable = stringResource(R.string.remove_unavailable)
  var guide by rememberSaveable { mutableStateOf(false) }
  var uninstall by rememberSaveable { mutableStateOf(false) }
  LifecycleResumeEffect(Unit) {
    model.updates.resume()
    model.refresh()
    onPauseOrDispose {}
  }

  SettingsContent(
    state, updates = { UpdateRow(model.updates.currentVersion, update, state.app.lastUpdateCheck, updateActions) },
    onOpen, onAutoCheck = updateActions::setAutoCheck, onGuide = { guide = true }, onUninstall = { uninstall = true }, model,
  )

  if (guide) UserGuide { guide = false }
  if (uninstall) Ask(stringResource(R.string.remove_ask), stringResource(R.string.remove_body), { uninstall = false }) { close ->
    PetalButton(stringResource(R.string.remove_continue), weight = Weight.SOLID_DANGER, enabled = !state.engine.busy) {
      close {
        try {
          context.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", context.packageName, null)))
        } catch (_: ActivityNotFoundException) {
          stage.say(Message(unavailable, good = false))
        } catch (_: SecurityException) {
          stage.say(Message(unavailable, good = false))
        }
      }
    }
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET) { close {} }
  }
}

@Composable
internal fun SettingsContent(
  state: SettingsUiState,
  updates: @Composable () -> Unit,
  onOpen: (Route) -> Unit,
  onAutoCheck: (Boolean) -> Unit,
  onGuide: () -> Unit,
  onUninstall: () -> Unit,
  model: SettingsActions,
) {
  val askNotifications = rememberNotificationPermission()
  Page(stringResource(R.string.nav_settings)) {
    item(key = "look") {
      Section {
        NavRow(
          stringResource(R.string.pattern_title), description = stringResource(R.string.pattern_number, state.app.patternSeed),
          lead = { Bloom((LocalProfile.current ?: Profile.BALANCED).bloom, LocalPaint.current.mode.fill, Modifier.size(38.dp), count = 100) },
        ) { onOpen(Route.Pattern) }
        NavRow(stringResource(R.string.icon_title), value = stringResource(state.app.icon.label), lead = { IconImage(state.app.icon, 34.dp, Modifier.padding(horizontal = 2.dp)) }) { onOpen(Route.Icon) }
      }
    }
    item(key = "theme") {
      Section(stringResource(R.string.settings_theme)) {
        Chips(
          stringResource(R.string.settings_theme), listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM), state.app.theme,
          { stringResource(it.label) }, { mode -> model.update { it.copy(theme = mode) } },
        )
        // Only the dark theme has a black to choose.
        Reveal(LocalPaint.current.dark) {
          SwitchRow(stringResource(R.string.settings_black), state.app.pureBlack, { value -> model.update { it.copy(pureBlack = value) } }, description = stringResource(R.string.settings_black_desc))
        }
      }
    }
    item(key = "phone") {
      val showAccess = LocalShowAccess.current
      Section(stringResource(R.string.settings_phone)) {
        updates()
        NavRow(stringResource(R.string.battery_alerts), icon = Icons.Bell) { onOpen(Route.BatteryAlerts) }
        NavRow(stringResource(R.string.home_device_details), icon = Icons.Phone) { onOpen(Route.Device) }
        NavRow(
          stringResource(R.string.access_title), icon = Icons.Shield,
          value = stringResource(
            when (state.mode) {
              AccessMode.ROOT -> R.string.access_root
              AccessMode.SHIZUKU, AccessMode.SHIZUKU_ROOT -> R.string.access_shizuku_title
              AccessMode.NONE -> R.string.access_optional
            },
          ),
        ) { showAccess(null) }
      }
    }
    item(key = "general") {
      Section(stringResource(R.string.settings_general)) {
        SwitchRow(
          stringResource(R.string.channel_activity_name), state.app.activityNotifications,
          { on -> if (on) askNotifications(); model.update { it.copy(activityNotifications = on) } },
          description = stringResource(R.string.channel_activity_desc),
        )
        Reveal(state.app.activityNotifications && !state.notificationsAllowed) {
          NavRow(stringResource(R.string.settings_notifications_blocked), description = stringResource(R.string.settings_notifications_blocked_desc), onClick = model::openNotificationSettings)
        }
        SwitchRow(
          stringResource(R.string.settings_animations), state.app.animate(LocalContext.current), { value -> model.update { it.copy(animations = value) } },
          description = stringResource(R.string.settings_animations_desc),
        )
        SwitchRow(stringResource(R.string.settings_haptics), state.app.haptics, { value -> model.update { it.copy(haptics = value) } })
        SwitchRow(stringResource(R.string.update_auto), state.app.autoUpdateCheck, onAutoCheck, description = stringResource(R.string.update_auto_desc))
      }
    }
    item(key = "help") {
      Section(stringResource(R.string.settings_help), foot = stringResource(R.string.settings_engine, TweakEngine.ENGINE_VERSION)) {
        CellGrid(listOf(R.string.guide_title, R.string.logs_title, R.string.diag_title, R.string.settings_source, R.string.settings_support_title, R.string.remove_title)) { title, modifier ->
          val danger = title == R.string.remove_title
          ActionCell(stringResource(title), modifier, plain = true, danger = danger, enabled = !danger || !state.engine.busy) {
            when (title) {
              R.string.guide_title -> onGuide()
              R.string.logs_title -> onOpen(Route.Logs)
              R.string.diag_title -> onOpen(Route.Diagnostics)
              R.string.settings_source -> model.openUrl("https://github.com/c0d3h01/AndroidTweaker")
              R.string.settings_support_title -> model.openSponsors()
              else -> onUninstall()
            }
          }
        }
      }
    }
  }
}
