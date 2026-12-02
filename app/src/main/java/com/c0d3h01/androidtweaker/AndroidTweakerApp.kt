package com.c0d3h01.androidtweaker

import android.app.Application
import android.os.StrictMode
import com.c0d3h01.androidtweaker.core.common.CrashLog
import com.c0d3h01.androidtweaker.core.update.UpdateCheckWorker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AndroidTweakerApp : Application() {
  override fun onCreate() {
    super.onCreate()
    if (BuildConfig.DEBUG) {
      StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectNetwork().detectCustomSlowCalls().penaltyLog().build())
      StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectActivityLeaks().penaltyLog().build())
    }
    CrashLog.install(this)
    // The worker itself honours the "check automatically" setting.
    runCatching { UpdateCheckWorker.schedule(this) }
  }
}
