package com.c0d3h01.androidtweaker.feature.tune

import android.graphics.drawable.Drawable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.domain.tuning.AppRule
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.ui.components.BusyIndicator
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChoiceChips
import com.c0d3h01.androidtweaker.ui.text.label

/** Every app with its rule. A tap opens the choices; each one is saved at once. */
@Composable
internal fun AppRulesContent(
  rules: Map<String, AppRule>,
  apps: List<InstalledApp>?,
  icon: (String) -> Drawable?,
  onChange: (String, AppRule) -> Unit,
  initiallyOpen: String? = null,
) {
  var query by rememberSaveable { mutableStateOf("") }
  var open by rememberSaveable { mutableStateOf(initiallyOpen) }
  // The order is fixed while the sheet is open, so a row never jumps away under the finger.
  val ruledFirst = remember(apps) { rules.keys }
  val shown = remember(apps, query) {
    val known = apps.orEmpty()
    val gone = (ruledFirst - known.map { it.packageName }.toSet()).map { InstalledApp(it, it, system = false) }
    (known + gone)
      .filter { app ->
        if (query.isBlank()) !app.system || app.packageName in ruledFirst
        else app.label.contains(query, true) || app.packageName.contains(query, true)
      }
      .sortedBy { it.packageName !in ruledFirst }
  }
  Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
    Text(stringResource(R.string.auto_apps), style = MaterialTheme.typography.headlineSmall)
    Caption(stringResource(R.string.app_rules_body))
    OutlinedTextField(
      value = query,
      onValueChange = { query = it },
      leadingIcon = { Icon(Icons.Rounded.Search, null) },
      placeholder = { Text(stringResource(R.string.action_search)) },
      singleLine = true,
      shape = CircleShape,
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    )
  }
  if (apps == null) {
    Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { BusyIndicator(size = 56.dp) }
    return
  }
  LazyColumn(Modifier.fillMaxWidth().height(520.dp).navigationBarsPadding()) {
    items(shown, key = { it.packageName }) { app ->
      val name = app.packageName
      AppRuleRow(
        app, rules[name], expanded = open == name, icon = icon,
        onToggle = { open = if (open == name) null else name },
        onChange = { onChange(name, it) },
      )
    }
  }
}

@Composable
private fun AppRuleRow(
  app: InstalledApp,
  rule: AppRule?,
  expanded: Boolean,
  icon: (String) -> Drawable?,
  onToggle: () -> Unit,
  onChange: (AppRule) -> Unit,
) {
  val resources = LocalResources.current
  val current = rule ?: AppRule()
  Column(Modifier.fillMaxWidth()) {
    Row(
      Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).padding(horizontal = 20.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AppIcon(app.packageName, icon)
      Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Text(
          summary(current) ?: app.packageName,
          style = MaterialTheme.typography.bodySmall, maxLines = 1,
          color = if (rule != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
        stringResource(if (expanded) R.string.app_rule_close else R.string.app_rule_open),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (expanded) {
      ChipRow(stringResource(R.string.app_rule_profile), null) {
        ChoiceChips(
          listOf<Profile?>(null) + Profile.entries, current.profile,
          { it?.let { p -> resources.getString(p.label) } ?: resources.getString(R.string.auto_keep) },
          { onChange(current.copy(profileCode = it?.code ?: -1)) },
        )
      }
      ChipRow(stringResource(R.string.app_rule_refresh), null) {
        ChoiceChips(
          (TuningSettings.FPS_OPTIONS + current.refreshHz).distinct(), current.refreshHz,
          { if (it == 0) resources.getString(R.string.auto_keep) else resources.getString(R.string.app_rule_hz, it) },
          { onChange(current.copy(refreshHz = it)) },
        )
      }
      ChipRow(stringResource(R.string.tune_cpu_ceiling), stringResource(R.string.app_rule_cpu_desc)) {
        ChoiceChips(
          (listOf<Int?>(null) + ProfileSettings.CEILING_OPTIONS + current.cpuCeiling).distinct(), current.cpuCeiling,
          { it?.let { percent -> "$percent%" } ?: resources.getString(R.string.tune_profile_default) },
          { onChange(current.copy(cpuCeiling = it)) },
        )
      }
      if (rule != null) {
        TextButton(onClick = { onChange(AppRule()) }, modifier = Modifier.padding(horizontal = 12.dp)) {
          Text(stringResource(R.string.app_rule_remove))
        }
      }
    }
  }
}

/** Such as "Performance · 120 Hz · CPU 90%", or null for an app without a rule. */
@Composable
private fun summary(rule: AppRule): String? = listOfNotNull(
  rule.profile?.let { stringResource(it.label) },
  rule.refreshHz.takeIf { it != 0 }?.let { stringResource(R.string.app_rule_hz, it) },
  rule.cpuCeiling?.let { stringResource(R.string.app_rule_cpu, it) },
).joinToString(" · ").ifEmpty { null }
