package com.c0d3h01.androidtweaker.core.live

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.c0d3h01.androidtweaker.BatteryWidgetProvider
import com.c0d3h01.androidtweaker.LiveWidgetProvider
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.live.LiveCell
import com.c0d3h01.androidtweaker.domain.live.LiveHistory
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.live.LiveBoard
import com.c0d3h01.androidtweaker.ui.live.drawBatteryFlower
import com.c0d3h01.androidtweaker.ui.live.paint
import com.c0d3h01.androidtweaker.ui.live.short
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Draws the widgets as pictures, with the same code as the overlay and the app. */
@Singleton
class WidgetPainter @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val live: LiveSettingsStore,
  private val selection: ProfileSelectionStore,
  private val app: AppSettingsStore,
) {
  private val manager get() = AppWidgetManager.getInstance(context)
  private val density get() = Density(context.resources.displayMetrics.density, 1f)
  private val night get() = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
  private val measurer by lazy { TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr) }
  private val lock = Mutex()
  private val histories = Reading.entries.associateWith { LiveHistory() }

  /** The live widgets. Without a new [sample] they only get their look again. */
  suspend fun live(sample: LiveSample?, fresh: Boolean = true) = paint(LiveWidgetProvider::class.java) { ids ->
    if (sample == null) return@paint
    if (fresh) histories.forEach { (reading, history) -> history.add(reading.of(sample)?.share) }
    val settings = live.current().sanitized()
    val profile = selection.current().profile
    val trait = BloomTrait.of(app.current().patternSeed)
    val refresh = PendingIntent.getBroadcast(
      context, 0, Intent(context, LiveWidgetProvider::class.java).setAction(LiveWidgetProvider.ACTION_REFRESH),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    ids.forEach { id ->
      val look = settings.lookOf(id)
      show(id, spoken(look.cells(sample)), refresh, board(look, sample, profile, trait))
    }
  }

  suspend fun battery(reading: BatteryReading?) = paint(BatteryWidgetProvider::class.java) { ids ->
    val level = reading?.level
    val status = context.getString(reading?.statusLabel ?: R.string.status_reading)
    val words = if (reading == null || level == null) context.getString(R.string.widget_desc_unavailable) else context.getString(
      R.string.widget_desc, context.getString(R.string.level_percent_spoken, level), status, formatTemp(reading.tempC), formatPower(reading.powerW),
    )
    val open = PendingIntent.getActivity(
      context, DeepLink.BATTERY.ordinal, DeepLink.BATTERY.intent(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val settings = live.current().sanitized()
    ids.forEach { id -> show(id, words, open, flower(reading, settings.lookOf(id))) }
  }

  /** What Android shows before the live widget is added. */
  suspend fun livePreview(sample: LiveSample): RemoteViews = withContext(Dispatchers.Default) {
    val look = live.current().sanitized().widgetLook
    val draw = board(look, sample, selection.current().profile, BloomTrait.of(app.current().patternSeed))
    lock.withLock { views(spoken(look.cells(sample)), picture(px(320), px(150), draw)) }
  }

  /** What Android shows before the battery widget is added. */
  suspend fun batteryPreview(reading: BatteryReading?): RemoteViews = withContext(Dispatchers.Default) {
    val flower = flower(reading, live.current().sanitized().widgetLook)
    lock.withLock { views(context.getString(R.string.widget_battery_name), picture(px(150), px(150), flower)) }
  }

  private suspend fun flower(reading: BatteryReading?, look: LiveLook): DrawScope.() -> Unit {
    val trait = BloomTrait.of(app.current().patternSeed)
    val profile = selection.current().profile
    val colors = look.paint(profile, night)
    val status = context.getString(reading?.statusLabel ?: R.string.status_reading)
    val details = listOf(formatTemp(reading?.tempC), formatPower(reading?.powerW)).joinToString("   ")
    return { drawBatteryFlower(reading?.level, status, details, profile, trait, colors, measurer) }
  }

  private fun board(look: LiveLook, sample: LiveSample, profile: Profile?, trait: BloomTrait): DrawScope.() -> Unit {
    val cells = look.cells(sample)
    val history = cells.firstOrNull()?.let { histories.getValue(it.reading).all }.orEmpty()
    val colors = look.paint(profile, night)
    return { LiveBoard(measurer, this@WidgetPainter.density, profile, trait) { context.getString(it.short) }.fit(size, cells, look, colors, history).draw(this) }
  }

  /** The widgets on the home screen, with whether they show live values. */
  fun placed(): Map<Int, Boolean> = listOf(LiveWidgetProvider::class.java to true, BatteryWidgetProvider::class.java to false).flatMap { (provider, live) ->
    manager?.getAppWidgetIds(ComponentName(context, provider))?.map { it to live }.orEmpty()
  }.toMap()

  private fun px(dp: Int) = (dp * context.resources.displayMetrics.density).toInt()

  private fun spoken(cells: List<LiveCell>) =
    cells.joinToString(", ") { "${context.getString(it.reading.label)} ${it.value.number}${it.value.unit}" }

  private suspend fun paint(provider: Class<*>, work: suspend (IntArray) -> Unit) = withContext(Dispatchers.Default) {
    val ids = manager?.getAppWidgetIds(ComponentName(context, provider)) ?: return@withContext
    // Two updates at once would leave the older one on the screen.
    if (ids.isNotEmpty()) lock.withLock { work(ids) }
  }

  private fun show(id: Int, words: String, tap: PendingIntent, draw: DrawScope.() -> Unit) {
    val (width, height) = sizeOf(id)
    val views = views(words, picture(width, height, draw))
    views.setOnClickPendingIntent(R.id.widget_picture, tap)
    manager.updateAppWidget(id, views)
  }

  private fun views(words: String, picture: Bitmap) = RemoteViews(context.packageName, R.layout.widget_board).apply {
    setImageViewBitmap(R.id.widget_picture, picture)
    setContentDescription(R.id.widget_picture, words)
  }

  /** The place on the home screen, in pixels. */
  private fun sizeOf(id: Int): Pair<Int, Int> {
    val options = manager.getAppWidgetOptions(id)
    val metrics = context.resources.displayMetrics
    val upright = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
    fun side(name: String, most: Int): Int {
      val dp = options.getInt(name).takeIf { it > 0 } ?: 150
      return (dp * metrics.density).toInt().coerceIn(1, most)
    }
    return side(if (upright) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, metrics.widthPixels) to
      side(if (upright) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, metrics.heightPixels * 2 / 3)
  }

  private fun picture(width: Int, height: Int, draw: DrawScope.() -> Unit): Bitmap {
    val image = ImageBitmap(width, height)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(width.toFloat(), height.toFloat()), draw)
    return image.asAndroidBitmap()
  }
}
