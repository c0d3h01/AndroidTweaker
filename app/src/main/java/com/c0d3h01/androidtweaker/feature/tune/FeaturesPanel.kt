package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SectionHeader

/** The feature pages, each with what is on. */
@Composable
fun FeaturesPanel(state: TuneUiState, onOpen: (Route) -> Unit) {
  val resources = LocalResources.current
  FeatureCategory.entries.filter { it.visible(state.features) }.groupBy { it.section }.forEach { (section, categories) ->
    SectionHeader(stringResource(section))
    RowGroup {
      categories.forEachIndexed { i, category ->
        if (i > 0) RowDivider()
        NavRow(stringResource(category.label), description = category.summary(state.features, resources), icon = category.icon) {
          onOpen(Route.Feature(category.name))
        }
      }
    }
  }
}
