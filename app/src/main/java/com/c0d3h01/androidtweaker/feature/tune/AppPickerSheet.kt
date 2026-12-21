package com.c0d3h01.androidtweaker.feature.tune

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.ui.components.Caption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PickerKind(val title: Int, val body: Int, val systemByDefault: Boolean) {
  HEAVY(R.string.picker_heavy, R.string.picker_heavy_body, false),
  LIGHT(R.string.picker_light, R.string.picker_light_body, false),
  WHITELIST(R.string.picker_whitelist, R.string.picker_whitelist_body, false),
  BLOAT(R.string.picker_bloat, R.string.picker_bloat_body, true),
  AUTO_PERFORMANCE(R.string.auto_perf_apps, R.string.picker_auto_perf_body, false),
  AUTO_BATTERY(R.string.auto_battery_apps, R.string.picker_auto_battery_body, false),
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
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
      Text(stringResource(kind.title), style = MaterialTheme.typography.headlineSmall)
      Caption(stringResource(kind.body))
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        placeholder = { Text(stringResource(R.string.action_search)) },
        singleLine = true,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
      )
      Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = system, onClick = { system = !system }, label = { Text(stringResource(R.string.picker_show_system)) })
        Text(stringResource(R.string.picker_selected, picked.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
      }
    }
    if (apps == null) {
      Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { com.c0d3h01.androidtweaker.ui.components.BusyIndicator(size = 56.dp) }
    } else {
      val filtered = remember(apps, query, system, picked) {
        apps.filter { (system || !it.system || it.packageName in picked) && (query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true)) }
      }
      LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
        items(filtered, key = { it.packageName }) { app ->
          val checked = app.packageName in picked
          Row(
            Modifier.fillMaxWidth().clickable(role = Role.Checkbox) {
              picked = if (checked) picked - app.packageName else picked + app.packageName
            }.padding(horizontal = 20.dp, vertical = 8.dp).animateItem(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            AppIcon(app.packageName, icon)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
              Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
              Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Checkbox(checked = checked, onCheckedChange = null)
          }
        }
      }
    }
    Button(
      onClick = { onSave(picked) },
      modifier = Modifier.fillMaxWidth().padding(20.dp).navigationBarsPadding(),
    ) { Text(stringResource(R.string.action_save)) }
  }
}

@Composable
private fun AppIcon(packageName: String, load: (String) -> Drawable?) {
  val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, packageName) {
    value = withContext(Dispatchers.IO) { runCatching { load(packageName)?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() }
  }
  val current = bitmap
  if (current != null) {
    Image(current, null, Modifier.size(40.dp).clip(MaterialTheme.shapes.small))
  } else {
    Icon(Icons.Rounded.Android, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
