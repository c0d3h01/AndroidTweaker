package com.c0d3h01.androidtweaker.screenshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.ui.theme.AppTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What tests of screens and components share. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h1600dp-xxhdpi")
abstract class UiTest {
  @get:Rule val compose = createComposeRule()

  protected fun show(content: @Composable () -> Unit) = compose.setContent {
    AppTheme(AppSettings(theme = ThemeMode.DARK, dynamicColor = false)) { androidx.compose.material3.Surface { content() } }
  }

  protected fun text(value: String) = compose.onNodeWithText(value, useUnmergedTree = true)
  protected fun bounds(node: SemanticsNodeInteraction) = node.getUnclippedBoundsInRoot()
  protected fun top(value: String) = bounds(text(value)).top

  protected fun layoutOf(value: String): TextLayoutResult = mutableListOf<TextLayoutResult>().also {
    text(value).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it)
  }.single()
}
