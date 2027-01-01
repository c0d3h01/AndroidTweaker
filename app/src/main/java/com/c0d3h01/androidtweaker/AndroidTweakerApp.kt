package com.c0d3h01.androidtweaker

import android.app.Application
import android.os.StrictMode
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.common.CrashLog
import com.c0d3h01.androidtweaker.core.live.WidgetButtons
import com.c0d3h01.androidtweaker.core.monitor.BatterySampleWorker
import com.c0d3h01.androidtweaker.core.update.UpdateCheckWorker
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class AndroidTweakerApp : Application() {
  @Inject lateinit var buttons: Lazy<WidgetButtons>
  @Inject @ApplicationScope lateinit var scope: CoroutineScope

  override fun onCreate() {
    super.onCreate()
    if (BuildConfig.DEBUG) {
      StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectNetwork().detectCustomSlowCalls().penaltyLog().build())
      StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectActivityLeaks().penaltyLog().build())
    }
    CrashLog.install(this)
    scope.launch { buttons.get().follow() }
    // The worker itself honours the "check automatically" setting.
    thread(name = "schedule") {
      runCatching { UpdateCheckWorker.schedule(this) }
      runCatching { BatterySampleWorker.schedule(this) }
    }
  }
}
