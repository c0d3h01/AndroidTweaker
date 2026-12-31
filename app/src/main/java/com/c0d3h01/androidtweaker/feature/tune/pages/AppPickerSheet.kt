package com.c0d3h01.androidtweaker.feature.tune.pages

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.SearchField
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.rows.AppIcon
import com.c0d3h01.androidtweaker.ui.components.rows.CheckRow
import com.c0d3h01.androidtweaker.ui.components.rows.EmptyState
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

enum class PickerKind(val title: Int, val body: Int, val systemByDefault: Boolean) {
  HEAVY(R.string.picker_heavy, R.string.picker_heavy_body, false),
  LIGHT(R.string.picker_light, R.string.picker_light_body, false),
  WHITELIST(R.string.picker_whitelist, R.string.picker_whitelist_body, false),
  BLOAT(R.string.picker_bloat, R.string.picker_bloat_body, true),
}

/** Searchable multi-select over installed apps, with lazily loaded icons. */
@Composable
fun AppPickerSheet(
  kind: PickerKind,
  apps: List<InstalledApp>?,
  initial: Set<String>,
  icon: (String) -> Drawable?,
  onSave: (Set<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by rememberSaveable { mutableStateOf("") }
  var system by rememberSaveable { mutableStateOf(kind.systemByDefault) }
  var picked by remember { mutableStateOf(initial) }
  Sheet(
    stringResource(kind.title), onDismiss, scrolls = false,
    foot = { PetalButton(stringResource(R.string.picker_save, picked.size), enabled = apps != null) { close { onSave(picked) } } },
  ) {
    Lead(stringResource(kind.body), bottom = 12.dp)
    SearchField(query, stringResource(R.string.search_apps)) { query = it }
    if (apps == null) {
      Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { Spinner(size = 36.dp) }
    } else {
      val shown = remember(apps, query, system) {
        apps.filter { (system || !it.system || it.packageName in initial) && (query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true)) }
      }
      LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
        item(key = "system") { SwitchRow(stringResource(R.string.picker_show_system), system, { system = it }, Modifier.padding(bottom = 30.dp)) }
        if (shown.isEmpty()) item(key = "none") { EmptyState(Icons.Search, stringResource(R.string.search_none), stringResource(R.string.search_none_body)) }
        items(shown, key = { it.packageName }) { app ->
          CheckRow(
            app.label, app.packageName in picked, { on -> picked = if (on) picked + app.packageName else picked - app.packageName },
            description = app.packageName, lead = { AppIcon(app.packageName, app.label, icon) },
          )
        }
      }
    }
  }
}

/** An app with its icon, and what [trailing] does with it. */
@Composable
internal fun AppRow(packageName: String, label: String, icon: (String) -> Drawable?, description: String?, trailing: @Composable () -> Unit) = AppFrame(packageName, label, icon, trailing) {
  Text(label, style = Type.row, maxLines = 2, overflow = TextOverflow.Ellipsis)
  if (description != null) Text(description, Modifier.padding(top = 1.dp), style = Type.second, color = LocalPaint.current.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun AppFrame(packageName: String, label: String, icon: (String) -> Drawable?, trailing: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) = Row(
  Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
  AppIcon(packageName, label, icon)
  Column(Modifier.weight(1f), content = content)
  trailing()
}
