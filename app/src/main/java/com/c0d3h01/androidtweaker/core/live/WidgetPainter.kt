package com.c0d3h01.androidtweaker.core.live

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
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
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveHistory
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.live.LiveTap
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.live.LiveBoard
import com.c0d3h01.androidtweaker.ui.live.paint
import com.c0d3h01.androidtweaker.ui.live.short
import com.c0d3h01.androidtweaker.ui.text.label
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt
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
  private val density get() = context.resources.displayMetrics.density
  private val night get() = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
  private val measurer by lazy { TextMeasurer(createFontFamilyResolver(context), Density(density, 1f), LayoutDirection.Ltr) }
  private val lock = Mutex()
  private val histories = Reading.entries.associateWith { LiveHistory() }

  /** Draws every widget from [samples], the newest last. Without [fresh] ones they only get their look again. */
  suspend fun live(samples: List<LiveSample>, fresh: Boolean = true) = paint { ids, settings, style ->
    val sample = samples.lastOrNull() ?: return@paint
    if (fresh) samples.forEach { moment -> histories.forEach { (reading, history) -> history.add(reading.of(moment)?.share) } }
    ids.forEach { show(it, settings.lookOf(it), sample, style) }
  }

  /** A new battery reading, for the widgets that show nothing else. */
  suspend fun battery(reading: BatteryReading) = paint { ids, settings, style ->
    val sample = LiveSample(powerW = reading.powerW, batteryTemp = reading.tempC, battery = reading.level)
    ids.forEach { id -> settings.lookOf(id).takeIf { it.batteryOnly }?.let { show(id, it, sample, style) } }
  }

  /** What Android shows before the widget is added. */
  suspend fun preview(sample: LiveSample): RemoteViews = withContext(Dispatchers.Default) {
    val look = live.current().sanitized().widgetLook
    val style = style()
    lock.withLock { views(look, sample, style, SizeF(320f, 150f), 1f) }
  }

  /** The widgets on the home screen by their number, with the place that each has now. */
  fun placed(): Map<Int, WidgetPlace> = listOf(LiveWidgetProvider::class.java, BatteryWidgetProvider::class.java).flatMap { provider ->
    ids(provider).map { id -> id to sizes(id).first().let { WidgetPlace(it.width.toInt(), it.height.toInt(), provider == BatteryWidgetProvider::class.java) } }
  }.toMap()

  private fun ids(provider: Class<*>): List<Int> = manager?.getAppWidgetIds(ComponentName(context, provider))?.asList().orEmpty()

  private class Style(val profile: Profile?, val trait: BloomTrait)

  private suspend fun style() = Style(selection.current().profile, BloomTrait.of(app.current().patternSeed))

  private suspend fun paint(work: (List<Int>, LiveSettings, Style) -> Unit) = withContext(Dispatchers.Default) {
    val ids = ids(LiveWidgetProvider::class.java) + ids(BatteryWidgetProvider::class.java)
    // Two updates at once would leave the older one on the screen.
    if (ids.isNotEmpty()) lock.withLock { work(ids, live.current().sanitized(), style()) }
  }

  private fun show(id: Int, look: LiveLook, sample: LiveSample, style: Style) = try {
    val sizes = sizes(id)
    // Android refuses pictures that need more memory than one and a half screens.
    val metrics = context.resources.displayMetrics
    val pixels = sizes.sumOf { (it.width * it.height * density * density).toDouble() } * if (look.switches) 2 else 1
    val scale = sqrt(metrics.widthPixels * metrics.heightPixels * 1.2 / pixels).toFloat().coerceAtMost(1f)
    val each = sizes.map { views(look, sample, style, it, scale) }
    manager.updateAppWidget(
      id,
      when {
        sizes.size == 1 -> each.single()
        Build.VERSION.SDK_INT >= 31 -> RemoteViews(sizes.zip(each).toMap())
        else -> RemoteViews(each[1], each[0])
      },
    )
  } catch (failure: RuntimeException) {
    // The other widgets still get theirs.
    Log.w("Widgets", "Unable to draw widget $id", failure)
  }

  /** Android can change between two pictures by itself when the phone gets dark. */
  private val LiveLook.switches get() = Build.VERSION.SDK_INT >= 31 && background == LiveBackground.PHONE

  private fun views(look: LiveLook, sample: LiveSample, style: Style, size: SizeF, scale: Float): RemoteViews {
    val cells = look.cells(sample)
    val history = cells.firstOrNull()?.let { histories.getValue(it.reading).all }.orEmpty()
    fun picture(night: Boolean): Bitmap {
      val density = Density(density * scale, 1f)
      val room = Size((size.width * density.density).coerceAtLeast(1f), (size.height * density.density).coerceAtLeast(1f))
      val image = ImageBitmap(room.width.toInt(), room.height.toInt())
      CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), room) {
        LiveBoard(measurer, this, style.profile, style.trait) { context.getString(it.short) }.fit(room, cells, look, look.paint(style.profile, night), history).draw(this)
      }
      return image.asAndroidBitmap()
    }
    return RemoteViews(context.packageName, R.layout.widget_board).apply {
      if (look.switches) setIcon(R.id.widget_picture, "setImageIcon", Icon.createWithBitmap(picture(false)), Icon.createWithBitmap(picture(true)))
      else setImageViewBitmap(R.id.widget_picture, picture(night))
      setContentDescription(R.id.widget_picture, cells.joinToString(", ") { "${context.getString(it.reading.label)} ${it.value.number}${it.value.unit}" })
      setOnClickPendingIntent(R.id.widget_picture, tap(look))
    }
  }

  private fun tap(look: LiveLook): PendingIntent {
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    if (look.tap == LiveTap.REFRESH) return PendingIntent.getBroadcast(context, 0, Intent(context, LiveWidgetProvider::class.java).setAction(LiveWidgetProvider.ACTION_REFRESH), flags)
    val page = if (look.batteryOnly) DeepLink.BATTERY else DeepLink.PERFORMANCE
    return PendingIntent.getActivity(context, page.ordinal, page.intent(context), flags)
  }

  /** The places that a widget has, in dp: upright and sideways, or as many as the home screen of a foldable names. */
  private fun sizes(id: Int): List<SizeF> {
    val options = manager.getAppWidgetOptions(id)
    @Suppress("DEPRECATION")
    val named = if (Build.VERSION.SDK_INT >= 31) options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty() else emptyList()
    named.filter { it.width > 0 && it.height > 0 }.distinct().take(4).ifEmpty { null }?.let { return it }
    fun side(name: String) = (options.getInt(name).takeIf { it > 0 } ?: 150).toFloat()
    return listOf(
      SizeF(side(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), side(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)),
      SizeF(side(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), side(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)),
    ).distinct()
  }
}

/** Where a widget stands, in dp. [battery]: it was added as the battery widget. */
data class WidgetPlace(val width: Int, val height: Int, val battery: Boolean = false)
