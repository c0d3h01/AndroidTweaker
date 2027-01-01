package com.c0d3h01.androidtweaker.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.feature.guide.UserGuide
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.press
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.rows.Reveal
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.components.sheets.LocalStage
import com.c0d3h01.androidtweaker.ui.components.sheets.Message
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.animate
import com.c0d3h01.androidtweaker.ui.theme.petal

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
    PetalButton(stringResource(R.string.remove_continue), weight = Weight.SOLID_DANGER, enabled = !state.engine.busy, height = 50.dp) {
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
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET, height = 50.dp) { close {} }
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
    item(key = "pattern") { PatternBanner(state.app.patternSeed) { onOpen(Route.Pattern) } }
    item(key = "access") {
      Section {
        NavRow(
          stringResource(R.string.access_title),
          description = stringResource(
            when (state.mode) {
              AccessMode.ROOT -> R.string.settings_access_root
              AccessMode.SHIZUKU, AccessMode.SHIZUKU_ROOT -> R.string.settings_access_shizuku
              AccessMode.NONE -> R.string.settings_access_none
            },
          ),
          value = if (state.mode.hasShell) null else stringResource(R.string.access_connect), accent = true,
          icon = if (state.mode.hasShell) Icons.Shield else Icons.Plug, onClick = LocalShowAccess.current,
        )
        updates()
      }
    }
    item(key = "phone") {
      Section {
        NavRow(stringResource(R.string.battery_alerts), description = stringResource(R.string.settings_battery_alerts_desc), icon = Icons.Bell) { onOpen(Route.BatteryAlerts) }
        NavRow(stringResource(R.string.home_device_details), icon = Icons.Phone) { onOpen(Route.Device) }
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
        ChoiceRow(
          stringResource(R.string.settings_theme), listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM), state.app.theme,
          { stringResource(it.label) }, { mode -> model.update { it.copy(theme = mode) } },
        )
        // Only the dark theme has a black to choose.
        Reveal(LocalPaint.current.dark) {
          SwitchRow(
            stringResource(R.string.settings_black), state.app.pureBlack, { value -> model.update { it.copy(pureBlack = value) } },
            description = stringResource(R.string.settings_black_desc),
          )
        }
        NavRow(stringResource(R.string.icon_title), value = stringResource(state.app.icon.label)) { onOpen(Route.Icon) }
        SwitchRow(
          stringResource(R.string.settings_animations), state.app.animate(LocalContext.current), { value -> model.update { it.copy(animations = value) } },
          description = stringResource(R.string.settings_animations_desc),
        )
        SwitchRow(stringResource(R.string.settings_haptics), state.app.haptics, { value -> model.update { it.copy(haptics = value) } })
        SwitchRow(stringResource(R.string.update_auto), state.app.autoUpdateCheck, onAutoCheck, description = stringResource(R.string.update_auto_desc))
      }
    }
    item(key = "help") {
      Section(stringResource(R.string.settings_help)) {
        NavRow(stringResource(R.string.guide_title), onClick = onGuide)
        NavRow(stringResource(R.string.logs_title)) { onOpen(Route.Logs) }
        NavRow(stringResource(R.string.diag_title), description = stringResource(R.string.settings_diag_desc)) { onOpen(Route.Diagnostics) }
      }
    }
    item(key = "about") {
      Section(stringResource(R.string.settings_about)) {
        InfoRow(stringResource(R.string.settings_engine), TweakEngine.ENGINE_VERSION)
        NavRow(stringResource(R.string.settings_source), description = "github.com/c0d3h01/AndroidTweaker") { model.openUrl("https://github.com/c0d3h01/AndroidTweaker") }
        NavRow(stringResource(R.string.settings_support_title), description = stringResource(R.string.settings_support_body), onClick = model::openSponsors)
      }
      Section {
        ActionRow(
          stringResource(R.string.remove_title), description = if (state.engine.busy) stringResource(R.string.engine_running) else null,
          danger = true, enabled = !state.engine.busy, onClick = onUninstall,
        )
      }
    }
  }
}

/** The pattern that the user grew. It opens the page to grow another. */
@Composable
private fun PatternBanner(seed: Int, onClick: () -> Unit) {
  val paint = LocalPaint.current
  val shape = petal(44.dp, 12.dp)
  Row(
    Modifier.padding(bottom = 26.dp).fillMaxWidth().press(shape, shrink = 0.97f, onClick = onClick).clip(shape).background(paint.tint)
      .semantics(mergeDescendants = true) {}.padding(horizontal = 18.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Bloom((LocalProfile.current ?: Profile.BALANCED).bloom, paint.mode.fill, Modifier.size(92.dp), count = 100)
    Column(Modifier.weight(1f)) {
      Text(stringResource(R.string.pattern_title), style = Type.section)
      Text(stringResource(R.string.pattern_number, seed), style = Type.second.copy(fontSize = 15.sp), color = paint.ink2)
    }
  }
}
