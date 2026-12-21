package com.c0d3h01.androidtweaker.core.platform

import android.content.Context
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.view.Display
import com.c0d3h01.androidtweaker.domain.device.NetworkInfo
import com.c0d3h01.androidtweaker.domain.device.NetworkState
import com.c0d3h01.androidtweaker.domain.device.NetworkTransport
import com.c0d3h01.androidtweaker.domain.device.SystemStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Framework state that never needs a shell, network request or privileged API. */
@Singleton
class SystemStatusReader @Inject constructor(@param:ApplicationContext private val context: Context) {
  fun read(): SystemStatus {
    val power = context.getSystemService(PowerManager::class.java)
    val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    val mode = display?.takeIf { it.isValid }?.mode
    return SystemStatus(
      powerSaver = power?.isPowerSaveMode,
      thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) power?.currentThermalStatus else null,
      refreshRateHz = mode?.refreshRate,
      resolution = mode?.let { "${it.physicalWidth}×${it.physicalHeight}" },
      network = network(),
    )
  }

  private fun network(): NetworkInfo? {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
    val caps = try {
      val active = manager.activeNetwork ?: return NetworkInfo(NetworkState.DISCONNECTED)
      manager.getNetworkCapabilities(active) ?: return null
    } catch (_: SecurityException) {
      return null
    }
    val state = when {
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) -> NetworkState.CAPTIVE_PORTAL
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> NetworkState.VALIDATED
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkState.UNVALIDATED
      else -> NetworkState.LOCAL_ONLY
    }
    val transport = when {
      caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
      caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WI_FI
      caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
      caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
      caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> NetworkTransport.BLUETOOTH
      else -> NetworkTransport.OTHER
    }
    return NetworkInfo(state, transport, !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
  }
}
