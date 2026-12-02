package com.c0d3h01.androidtweaker

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Home-screen battery widget. Class name is kept so placed 2.x widgets keep working. */
class BatteryWidgetProvider : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = BatteryWidget()

  companion object {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lastLevel: Int? = null
    private var lastStatus: Any? = null

    /** Called by the monitor; only redraws when something visible changed. */
    fun push(context: Context, reading: BatteryReading) {
      if (lastLevel == reading.level && lastStatus == reading.status) return
      lastLevel = reading.level
      lastStatus = reading.status
      scope.launch { runCatching { BatteryWidget().updateAll(context.applicationContext) } }
    }
  }
}

class BatteryWidget : GlanceAppWidget() {
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val reading = runCatching { BatteryReader(context.applicationContext).read() }.getOrNull()
    provideContent { GlanceTheme { Content(reading) } }
  }

  @Composable
  private fun Content(reading: BatteryReading?) {
    val context = LocalContext.current
    val level = reading?.level
    val colors = GlanceTheme.colors
    val accent = when {
      reading?.isCharging == true -> colors.primary
      (level ?: 100) <= 15 -> colors.error
      else -> colors.secondary
    }
    val description = if (reading == null || level == null) {
      context.getString(R.string.widget_desc_unavailable)
    } else {
      context.getString(
        R.string.widget_desc, context.getString(R.string.level_percent_spoken, level),
        context.getString(reading.statusLabel), formatTemp(reading.tempC), formatPower(reading.powerW),
      )
    }
    Column(
      modifier = GlanceModifier
        .fillMaxSize()
        .background(colors.widgetBackground)
        .cornerRadius(24.dp)
        .padding(16.dp)
        .clickable(actionStartActivity(DeepLink.BATTERY.intent(context)))
        .semantics { contentDescription = description },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.Bottom, modifier = GlanceModifier.fillMaxWidth()) {
        Text(
          text = level?.toString() ?: "—",
          style = TextStyle(color = colors.onSurface, fontSize = 40.sp, fontWeight = FontWeight.Bold),
        )
        Text(text = "%", style = TextStyle(color = colors.onSurfaceVariant, fontSize = 18.sp, fontWeight = FontWeight.Medium))
      }
      Text(
        text = reading?.let { context.getString(it.statusLabel) } ?: context.getString(R.string.status_reading),
        style = TextStyle(color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium),
        maxLines = 1,
      )
      Spacer(GlanceModifier.height(10.dp))
      LinearProgressIndicator(
        progress = (level ?: 0) / 100f,
        modifier = GlanceModifier.fillMaxWidth().height(8.dp).cornerRadius(4.dp),
        color = accent,
        backgroundColor = colors.surfaceVariant,
      )
      Spacer(GlanceModifier.height(10.dp))
      Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text(formatTemp(reading?.tempC), style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp), modifier = GlanceModifier.defaultWeight())
        Text(formatPower(reading?.powerW), style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp))
      }
    }
  }
}

