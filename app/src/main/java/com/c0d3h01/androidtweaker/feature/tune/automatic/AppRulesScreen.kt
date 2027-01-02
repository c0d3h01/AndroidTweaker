package com.c0d3h01.androidtweaker.feature.tune.automatic

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.domain.tuning.AppRule
import com.c0d3h01.androidtweaker.domain.tuning.FoundApp
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.tune.TuneViewModel
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.SearchField
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.page.pageEnd
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.AppIcon
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.EmptyState
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.rows.PickCell
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.Type

@Composable
fun AppRulesScreen(onBack: () -> Unit, onOpen: (String) -> Unit, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val apps by model.apps.collectAsStateWithLifecycle()
  LaunchedEffect(model) { model.loadApps() }
  AppRulesContent(state.auto.apps, apps, model::icon, onOpen, state.detected.takeIf { state.auto.enabled && state.auto.detect }, onBack)
}

/** Every app: first those with a rule, then the rest with what was [detected]. That is null while nothing looks for it. */
@Composable
internal fun AppRulesContent(rules: Map<String, AppRule>, apps: List<InstalledApp>?, icon: (String) -> Drawable?, onOpen: (String) -> Unit, detected: Map<String, FoundApp>? = null, onBack: () -> Unit) {
  var query by rememberSaveable { mutableStateOf("") }
  val shown = remember(apps, query, rules.keys) {
    val known = apps.orEmpty()
    val gone = (rules.keys - known.map { it.packageName }.toSet()).map { InstalledApp(it, it, system = false) }
    (known + gone).filter { app ->
      if (query.isBlank()) !app.system || app.packageName in rules
      else app.label.contains(query, true) || app.packageName.contains(query, true)
    }
  }
  val (ruled, others) = shown.partition { it.packageName in rules }
  Page(stringResource(R.string.auto_apps), onBack = onBack) {
    item(key = "search") { SearchField(query, stringResource(R.string.search_apps)) { query = it } }
    if (apps == null) {
      item(key = "loading") { Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { Spinner(size = 36.dp) } }
    } else {
      if (ruled.isNotEmpty()) {
        heading("ruled", R.string.app_rules_with)
        rows(ruled, rules, icon, onOpen, null)
        item(key = "foot") { Foot(stringResource(R.string.app_rules_foot), Modifier.padding(bottom = PAGE_END)) }
      }
      if (others.isNotEmpty()) {
        heading("others", R.string.app_rules_all)
        rows(others, rules, icon, onOpen, detected)
        pageEnd()
      }
      if (shown.isEmpty()) item(key = "none") { EmptyState(Icons.Search, stringResource(R.string.search_none), stringResource(R.string.search_none_body)) }
    }
  }
}

private fun LazyListScope.heading(key: String, title: Int) = item(key = key) {
  Text(stringResource(title), Modifier.padding(bottom = 6.dp).semantics { heading() }, style = Type.section)
}

private fun LazyListScope.rows(apps: List<InstalledApp>, rules: Map<String, AppRule>, icon: (String) -> Drawable?, onOpen: (String) -> Unit, detected: Map<String, FoundApp>?) =
  items(apps, key = { it.packageName }) { app ->
    val rule = rules[app.packageName]?.let { summary(it) }
    val found = detected?.let { stringResource(it[app.packageName].label) }
    NavRow(
      app.label, description = rule ?: found, colored = rule != null, lead = { AppIcon(app.packageName, app.label, load = icon) },
      value = if (rule == null) stringResource(R.string.app_rule_add) else null, accent = true, arrow = false,
    ) { onOpen(app.packageName) }
  }

@Composable
fun AppRuleScreen(packageName: String, onBack: () -> Unit, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val apps by model.apps.collectAsStateWithLifecycle()
  LaunchedEffect(model) { model.loadApps() }
  val label = apps?.firstOrNull { it.packageName == packageName }?.label ?: packageName
  AppRuleContent(packageName, label, state.auto.apps[packageName], model::icon, { rule -> model.updateSmart { it.withApp(packageName, rule) } }, onBack)
}

/** What one app gets. Each choice is saved at once. */
@Composable
internal fun AppRuleContent(packageName: String, label: String, rule: AppRule?, icon: (String) -> Drawable?, onChange: (AppRule) -> Unit, onBack: () -> Unit) {
  val current = rule ?: AppRule()
  val keep = stringResource(R.string.auto_keep)
  Page(label, onBack = onBack, lead = { AppIcon(packageName, label, load = icon) }) {
    item(key = "app") {
      Section(foot = stringResource(R.string.app_rule_foot, label)) {
        CellGrid(listOf(R.string.app_rule_profile, R.string.app_rule_refresh, R.string.tune_cpu_ceiling)) { title, modifier ->
          when (title) {
            R.string.app_rule_profile -> PickCell(
              stringResource(title), listOf<Profile?>(null) + Profile.entries, current.profile, { it?.let { profile -> stringResource(profile.label) } ?: keep },
              { onChange(current.copy(profileCode = it?.code ?: -1)) }, modifier, changed = current.profile != null,
            )
            R.string.app_rule_refresh -> PickCell(
              stringResource(title), TuningSettings.FPS_OPTIONS, current.refreshHz, { if (it == 0) keep else stringResource(R.string.app_rule_hz, it) },
              { onChange(current.copy(refreshHz = it)) }, modifier, changed = current.refreshHz != 0,
            )
            else -> PickCell(
              stringResource(title), listOf<Int?>(null) + ProfileSettings.CEILING_OPTIONS, current.cpuCeiling, { it?.let { percent -> "$percent%" } ?: stringResource(R.string.tune_profile_default) },
              { onChange(current.copy(cpuCeiling = it)) }, modifier, changed = current.cpuCeiling != null,
            )
          }
        }
      }
      if (rule != null) ActionRow(stringResource(R.string.app_rule_remove), Modifier.padding(bottom = PAGE_END), danger = true) { onChange(AppRule()) }
    }
  }
}

/** Such as "Performance, 120 Hz, CPU 90%", or null for an app without a rule. */
@Composable
private fun summary(rule: AppRule): String? = listOfNotNull(
  rule.profile?.let { stringResource(it.label) },
  rule.refreshHz.takeIf { it != 0 }?.let { stringResource(R.string.app_rule_hz, it) },
  rule.cpuCeiling?.let { stringResource(R.string.app_rule_cpu, it) },
).joinToString(", ").ifEmpty { null }
