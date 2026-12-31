package com.c0d3h01.androidtweaker.core.platform

import android.content.Intent
import com.c0d3h01.androidtweaker.domain.settings.LauncherIcon
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class LauncherIconsTest {
  private val context = RuntimeEnvironment.getApplication()

  private fun entries(): List<String> =
    context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0)
      .map { it.activityInfo.name.removePrefix("com.c0d3h01.androidtweaker.") }

  /** Home screens know the app by this name since version 2. */
  @Test fun theFirstEntryKeepsItsOldName() = assertEquals(listOf("MainActivity"), entries())

  @Test fun everyIconIsTheOnlyEntry() {
    for (icon in LauncherIcon.entries + LauncherIcon.FLOWER) {
      LauncherIcons.show(context, icon)
      val name = if (icon == LauncherIcon.FLOWER) "MainActivity" else "icon." + icon.name.lowercase().replaceFirstChar(Char::uppercase)
      assertEquals(listOf(name), entries())
    }
  }
}
