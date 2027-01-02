package com.c0d3h01.androidtweaker.feature.tune.sleep

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.platform.Keep
import com.c0d3h01.androidtweaker.domain.tuning.SleepGroup
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.NeedTag
import com.c0d3h01.androidtweaker.ui.components.controls.SearchField
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.rows.AppIcon
import com.c0d3h01.androidtweaker.ui.components.rows.EmptyState
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.rows.PlainRow
import com.c0d3h01.androidtweaker.ui.theme.Type
import kotlin.math.roundToInt

@Composable
fun SleepingAppsScreen(onBack: () -> Unit, model: SleepViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  SleepingAppsContent(state, model, onBack)
}

/** Every app in one of four groups, each with the reason, and what can be done with it. */
@Composable
internal fun SleepingAppsContent(state: SleepUiState, model: SleepActions, onBack: () -> Unit) {
  var query by rememberSaveable { mutableStateOf("") }
  val resources = LocalResources.current
  val shown = remember(state.rows, query) {
    state.rows.orEmpty().filter { row ->
      // Android's own apps only when they sleep or someone looks for them.
      if (query.isBlank()) !row.app.system || row.judged.group == SleepGroup.ASLEEP
      else row.app.label.contains(query, true) || row.app.packageName.contains(query, true)
    }.groupBy { it.judged.group }
  }
  val need = Need.SHELL.unmet(state.mode)
  Page(stringResource(R.string.sleep_title), onBack = onBack, actions = { NeedTag(need) }) {
    item(key = "search") { SearchField(query, stringResource(R.string.search_apps)) { query = it } }
    if (state.rows == null) {
      item(key = "loading") { Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { Spinner(size = 36.dp) } }
    } else {
      SleepGroup.entries.forEach { group ->
        val rows = shown[group] ?: return@forEach
        item(key = group.name) { Text(stringResource(group.label), Modifier.padding(top = 4.dp, bottom = 6.dp).semantics { heading() }, style = Type.section) }
        items(rows, key = { it.app.packageName }) { row ->
          val action = row.action
          val name = row.app.packageName
          Locked(need) {
            val reason = row.reason(resources, state.measured)
            val icon = @Composable { AppIcon(name, row.app.label, load = model::icon) }
            if (action == null) PlainRow(row.app.label, reason, icon)
            else NavRow(row.app.label, description = reason, lead = icon, value = stringResource(action.label), accent = true, arrow = false, busy = state.busy == name) {
              when (action) {
                SleepAction.SLEEP -> model.sleep(name)
                SleepAction.DEEP_SLEEP -> model.deepSleep(name)
                SleepAction.WAKE -> model.wake(name)
              }
            }
          }
        }
        item(key = "${group.name} end") { Spacer(Modifier.height(PAGE_END)) }
      }
      if (shown.isEmpty()) item(key = "none") { EmptyState(Icons.Search, stringResource(R.string.search_none), stringResource(R.string.search_none_body)) }
    }
  }
}

internal enum class SleepAction(@param:StringRes val label: Int) { SLEEP(R.string.sleep_do), DEEP_SLEEP(R.string.sleep_do_deep), WAKE(R.string.sleep_wake) }

@get:StringRes private val SleepGroup.label: Int
  get() = when (this) {
    SleepGroup.READY -> R.string.sleep_ready
    SleepGroup.ASLEEP -> R.string.sleep_asleep
    SleepGroup.AWAKE -> R.string.sleep_awake
    SleepGroup.OTHER -> R.string.sleep_other
  }

/** What the phone needs, or the user keeps awake under Standby, can't be changed here. */
internal val SleepRow.action: SleepAction?
  get() = when (judged.group) {
    SleepGroup.READY -> SleepAction.DEEP_SLEEP
    SleepGroup.ASLEEP -> SleepAction.WAKE
    SleepGroup.AWAKE -> SleepAction.SLEEP.takeIf { woken && keep == null && !chosen }
    SleepGroup.OTHER -> SleepAction.SLEEP
  }

private const val MINUTE = 60_000L

internal fun SleepRow.reason(resources: Resources, measured: Boolean): String {
  fun used(percent: Float, awakeMs: Long): String? = when {
    percent >= 1f -> resources.getString(R.string.sleep_used, percent.roundToInt())
    awakeMs >= 10 * MINUTE -> (awakeMs / MINUTE).toInt().let { resources.getString(R.string.sleep_kept_awake, it) }
    else -> null
  }
  return when (judged.group) {
    SleepGroup.READY -> (judged.unusedDays ?: 0).toInt().let { resources.getQuantityString(R.plurals.sleep_unused, it, it) }
    SleepGroup.ASLEEP -> when {
      sleeper?.deep == true -> resources.getString(R.string.sleep_until_opened)
      sleeper?.auto == true -> used(sleeper.percent, sleeper.awakeMs) ?: resources.getString(R.string.sleep_drained)
      else -> resources.getString(R.string.sleep_by_you)
    }
    SleepGroup.AWAKE -> resources.getString(
      when (keep) {
        Keep.CALLS -> R.string.keep_calls
        Keep.MESSAGES -> R.string.keep_messages
        Keep.HOME -> R.string.keep_home
        Keep.KEYBOARD -> R.string.keep_keyboard
        Keep.HELPER -> R.string.keep_helper
        Keep.ADMIN -> R.string.keep_admin
        Keep.NOTIFICATIONS -> R.string.keep_notifications
        Keep.VPN -> R.string.keep_vpn
        Keep.ALARM -> R.string.keep_alarm
        Keep.WALLPAPER -> R.string.keep_wallpaper
        Keep.SHIZUKU -> R.string.keep_shizuku
        null -> if (chosen) R.string.keep_chosen else R.string.keep_woken
      },
    )
    SleepGroup.OTHER -> used(judged.percent, judged.awakeMs)
      ?: resources.getString(if (judged.service) R.string.sleep_serves else if (measured) R.string.sleep_hardly else R.string.app_found_not_yet)
  }
}
