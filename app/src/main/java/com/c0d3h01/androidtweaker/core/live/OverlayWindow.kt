package com.c0d3h01.androidtweaker.core.live

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.c0d3h01.androidtweaker.domain.live.LiveHistory
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.live.Board
import com.c0d3h01.androidtweaker.ui.live.LiveBoard
import com.c0d3h01.androidtweaker.ui.live.paint
import com.c0d3h01.androidtweaker.ui.live.short
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The window that floats above other apps. It draws only when a new value comes, so it doesn't
 * add to the frames that it counts. Drag moves it, a tap folds it to its first reading, and a
 * long press opens its settings.
 */
class OverlayWindow(private val context: Context, private val onMoved: (x: Int, y: Int) -> Unit, private val onOpen: () -> Unit) {
  private val windows = context.getSystemService(WindowManager::class.java)
  private val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
  private val density get() = Density(context.resources.displayMetrics.density, 1f)
  private val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)
  private val history = LiveHistory()

  private var settings = LiveSettings()
  private var profile: Profile? = null
  private var sample: LiveSample? = null
  private var folded = false
  private var dragging = false
  private var view: BoardView? = null
  private val params = LayoutParams(
    1, 1, LayoutParams.TYPE_APPLICATION_OVERLAY, 0, PixelFormat.TRANSLUCENT,
  ).apply {
    // The engine leaves out the frames of the window with this title.
    title = "TweakerOverlay"
    gravity = Gravity.TOP or Gravity.LEFT
    if (Build.VERSION.SDK_INT >= 30) {
      layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
      fitInsetsTypes = 0
    } else if (Build.VERSION.SDK_INT >= 28) {
      layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
  }

  fun update(settings: LiveSettings, profile: Profile?) {
    if (settings.overlayLook.readings.firstOrNull() != this.settings.overlayLook.readings.firstOrNull()) history.clear()
    this.settings = settings
    this.profile = profile
    redraw()
  }

  fun show(sample: LiveSample) {
    this.sample = sample
    history.add(settings.overlayLook.cells(sample, display.refreshRate).firstOrNull()?.value?.share)
    redraw()
  }

  /** The screen turned, or the phone went dark or light. */
  fun redraw() {
    val sample = sample
    if (!settings.overlay || sample == null) return if (!settings.overlay) hide() else Unit
    val look = settings.overlayLook
    val cells = look.cells(sample, display.refreshRate).let { if (folded) it.take(1) else it }
    if (cells.isEmpty()) return
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val board = LiveBoard(measurer, density) { context.getString(it.short) }.natural(cells, look, look.paint(profile, night), history.all)
    place(board)
  }

  fun hide() {
    view?.let { runCatching { windows.removeViewImmediate(it) } }
    view = null
    dragging = false
  }

  private fun place(board: Board) {
    val width = ceil(board.size.width).toInt()
    val height = ceil(board.size.height).toInt()
    val screen = Point()
    @Suppress("DEPRECATION")
    display.getRealSize(screen)
    val before = listOf(params.x, params.y, params.width, params.height, params.flags, params.alpha)
    params.width = width
    params.height = height
    if (!dragging) {
      params.x = (screen.x - width).coerceAtLeast(0) * settings.x / 1000
      params.y = (screen.y - height).coerceAtLeast(0) * settings.y / 1000
    }
    var flags = LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS
    if (settings.locked) flags = flags or LayoutParams.FLAG_NOT_TOUCHABLE
    params.flags = flags
    // Since Android 12 touches only go through windows that are a little transparent.
    params.alpha = if (settings.locked && Build.VERSION.SDK_INT >= 31) context.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch else 1f
    val shown = view
    try {
      if (shown == null) {
        view = BoardView(context).also { it.board = board; windows.addView(it, params) }
      } else {
        shown.board = board
        if (before != listOf(params.x, params.y, params.width, params.height, params.flags, params.alpha)) windows.updateViewLayout(shown, params)
        shown.invalidate()
      }
    } catch (failure: RuntimeException) {
      // The permission was taken away.
      Log.w("OverlayWindow", "Unable to show the overlay", failure)
      hide()
    }
  }

  private inner class BoardView(context: Context) : View(context) {
    var board: Board? = null
    private val scope = CanvasDrawScope()
    private var fromX = 0f
    private var fromY = 0f

    private val gestures = GestureDetector(
      context,
      object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
          fromX = params.x - e.rawX
          fromY = params.y - e.rawY
          return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean = performClick()

        override fun onLongPress(e: MotionEvent) {
          if (!dragging) onOpen()
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
          dragging = true
          val screen = Point()
          @Suppress("DEPRECATION")
          display.getRealSize(screen)
          params.x = (fromX + e2.rawX).roundToInt().coerceIn(0, (screen.x - width).coerceAtLeast(0))
          params.y = (fromY + e2.rawY).roundToInt().coerceIn(0, (screen.y - height).coerceAtLeast(0))
          runCatching { windows.updateViewLayout(this@BoardView, params) }
          return true
        }
      },
    )

    init {
      // It changes every second. A screen reader would never stop.
      importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onDraw(canvas: Canvas) {
      val board = board ?: return
      scope.draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), board.size, board.draw)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
      gestures.onTouchEvent(event)
      if (dragging && (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)) {
        val screen = Point()
        @Suppress("DEPRECATION")
        display.getRealSize(screen)
        val x = params.x * 1000 / (screen.x - width).coerceAtLeast(1)
        val y = params.y * 1000 / (screen.y - height).coerceAtLeast(1)
        // Saving takes a moment. Until then the next value must not bring it back.
        settings = settings.copy(x = x, y = y)
        dragging = false
        onMoved(x, y)
      }
      return true
    }

    override fun performClick(): Boolean {
      super.performClick()
      folded = !folded
      redraw()
      return true
    }
  }
}
