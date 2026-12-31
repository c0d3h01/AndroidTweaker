package com.c0d3h01.androidtweaker

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.live.LiveController
import com.c0d3h01.androidtweaker.core.live.WidgetPainter
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Android opens this from the menu of a widget. It leads to that widget's page in the app. */
@AndroidEntryPoint
class WidgetSetupActivity : ComponentActivity() {
  @Inject lateinit var live: LiveController
  @Inject lateinit var painter: WidgetPainter

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
    // The widget is good as it is, so it stays whatever happens next.
    setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
    if (id in painter.placed()) {
      live.editing.value = id
      startActivity(DeepLink.WIDGET.intent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    finish()
  }
}
