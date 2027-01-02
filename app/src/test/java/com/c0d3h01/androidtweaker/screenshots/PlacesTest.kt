package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.app.AppNavigation
import com.c0d3h01.androidtweaker.app.TopLevel
import com.c0d3h01.androidtweaker.core.scripts.ScriptOrigin
import com.c0d3h01.androidtweaker.core.scripts.ScriptShelf
import com.c0d3h01.androidtweaker.core.scripts.TweakScript
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.live.LivePreset
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.logs.LogLevel
import com.c0d3h01.androidtweaker.domain.logs.LogLine
import com.c0d3h01.androidtweaker.domain.logs.LogResult
import com.c0d3h01.androidtweaker.domain.logs.LogSource
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.LauncherIcon
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.battery.BatteryAlertsContent
import com.c0d3h01.androidtweaker.feature.battery.BatteryContent
import com.c0d3h01.androidtweaker.feature.battery.UsagePanel
import com.c0d3h01.androidtweaker.feature.device.DeviceContent
import com.c0d3h01.androidtweaker.feature.device.MonitorContent
import com.c0d3h01.androidtweaker.feature.home.HomeContent
import com.c0d3h01.androidtweaker.feature.live.LiveContent
import com.c0d3h01.androidtweaker.feature.live.LiveUiState
import com.c0d3h01.androidtweaker.feature.live.WidgetContent
import com.c0d3h01.androidtweaker.feature.scripts.ScriptContent
import com.c0d3h01.androidtweaker.feature.scripts.ScriptPage
import com.c0d3h01.androidtweaker.feature.scripts.ScriptsContent
import com.c0d3h01.androidtweaker.feature.scripts.ScriptsUiState
import com.c0d3h01.androidtweaker.feature.settings.SettingsContent
import com.c0d3h01.androidtweaker.feature.settings.SettingsUiState
import com.c0d3h01.androidtweaker.feature.settings.UpdateRow
import com.c0d3h01.androidtweaker.feature.settings.logs.DiagnosticsContent
import com.c0d3h01.androidtweaker.feature.settings.logs.LogState
import com.c0d3h01.androidtweaker.feature.settings.logs.LogsContent
import com.c0d3h01.androidtweaker.feature.settings.look.IconContent
import com.c0d3h01.androidtweaker.feature.settings.look.PatternContent
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.TuneContent
import com.c0d3h01.androidtweaker.feature.tune.advanced.AdvancedContent
import com.c0d3h01.androidtweaker.feature.tune.advanced.GroupsContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.AppRuleContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.AppRulesContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.SmartContent
import com.c0d3h01.androidtweaker.feature.tune.pages.FeatureContent
import com.c0d3h01.androidtweaker.feature.tune.sleep.SleepingAppsContent
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.github.takahirom.roborazzi.captureRoboImage
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Everything has its own place on every page: nothing lies behind the tabs, over other words, or outside. */
class PlacesTest : UiTest() {
  private val tune = RecordingTune()
  private val scripts = ScriptsUiState(
    AccessMode.ROOT, ScriptShelf(listOf(TweakScript("zram", "Bigger zram", "Gives compressed memory more room.", ScriptOrigin.OWN, false, "h1")), emptyList()),
  )
  private inline fun <reified T> quiet(): T = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> } as T

  private val pages: List<Pair<String, @Composable () -> Unit>> = listOf<Pair<String, @Composable () -> Unit>>(
    "home" to { HomeContent(Fixtures.home, {}, RecordingHome()) },
    "home-no-access" to { HomeContent(Fixtures.home.copy(mode = AccessMode.NONE), {}, RecordingHome()) },
    "home-shizuku" to { HomeContent(Fixtures.home.copy(mode = AccessMode.SHIZUKU), {}, RecordingHome()) },
    "tweaks" to { TuneContent(Fixtures.tune) {} },
    "tweaks-shizuku" to { TuneContent(Fixtures.tune.copy(mode = AccessMode.SHIZUKU)) {} },
    "tweaks-no-access" to { TuneContent(Fixtures.tune.copy(mode = AccessMode.NONE)) {} },
    "advanced" to { AdvancedContent(Fixtures.tune, tune, {}) {} },
    "advanced-no-access" to { AdvancedContent(Fixtures.tune.copy(mode = AccessMode.NONE), tune, {}) {} },
    "groups" to { GroupsContent(Profile.PERFORMANCE, Fixtures.tune, tune) {} },
    "automatic" to { SmartContent(Fixtures.tune, tune, {}) {} },
    "automatic-no-access" to { SmartContent(Fixtures.tune.copy(mode = AccessMode.NONE), tune, {}) {} },
    "app-rules" to { AppRulesContent(Fixtures.tune.auto.apps, Fixtures.apps, { null }, {}, Fixtures.tune.detected) {} },
    "app-rule" to { AppRuleContent("com.game.one", "Game One", Fixtures.tune.auto.apps["com.game.one"], { null }, {}) {} },
    "sleeping-apps" to { SleepingAppsContent(Fixtures.sleeping, RecordingSleep()) {} },
    "sleeping-apps-no-access" to { SleepingAppsContent(Fixtures.sleeping.copy(mode = AccessMode.NONE), RecordingSleep()) {} },
    "battery" to { BatteryContent(Fixtures.battery, {}, QuietBattery()) },
    "usage" to { Page("Battery") { item { UsagePanel(Fixtures.battery, QuietBattery()) } } },
    "health" to { BatteryContent(Fixtures.battery, {}, QuietBattery(), showHealth = true) },
    "alerts" to { BatteryAlertsContent(BatterySettings(), QuietBattery()) {} },
    "device" to { DeviceContent(Fixtures.device, {}) {} },
    "monitor" to { MonitorContent(Fixtures.device) {} },
    "monitor-no-access" to { MonitorContent(Fixtures.device.copy(mode = AccessMode.NONE)) {} },
    "pattern" to { PatternContent(AppSettings(), {}) {} },
    "icon" to { IconContent(AppSettings(icon = LauncherIcon.NEON), {}) {} },
    "diagnostics" to { DiagnosticsContent(SettingsUiState(mode = AccessMode.ROOT), Fixtures.device.snapshot, null, {}, {}) {} },
    "settings" to {
      SettingsContent(SettingsUiState(mode = AccessMode.ROOT), { UpdateRow("3.6.0", UpdateState.Available(Fixtures.update), quiet()) }, {}, {}, {}, {}, quiet())
    },
    "logs" to { LogsContent(LogState(LogResult.Lines(LogSource.TWEAKS, List(30) { LogLine("set /sys/block/sda/queue/read_ahead_kb $it", LogLevel.OK) })), {}, {}, { _, _ -> }) {} },
    "scripts" to { ScriptsContent(scripts, quiet(), {}, {}) {} },
    "script" to { ScriptContent(ScriptPage(scripts.shelf!!.scripts.first(), "#!/system/bin/sh\n" + "write /proc/sys/vm/swappiness 60\n".repeat(20), null), scripts, quiet(), {}) },
    "live" to { LiveContent(LiveUiState(LiveSettings(overlay = true), AccessMode.ROOT, emptyList()), quiet(), {}, {}) },
    "widgets" to { LiveContent(LiveUiState(LiveSettings(), AccessMode.NONE, emptyList()), quiet(), {}, {}, widgets = true) },
    "widget" to { WidgetContent(LiveUiState(LiveSettings(), AccessMode.ROOT, emptyList()), quiet()) {} },
    "widget-buttons" to { WidgetContent(LiveUiState(LiveSettings(widgetLook = LivePreset.PANEL.look), AccessMode.ROOT, emptyList()), quiet()) {} },
  ) + FeatureCategory.entries.map { it.name.lowercase() to @Composable { FeatureContent(it, Fixtures.tune, Fixtures.apps, tune, {}) {} } } +
    FeatureCategory.entries.map { "${it.name.lowercase()}-no-access" to @Composable { FeatureContent(it, Fixtures.tune.copy(mode = AccessMode.NONE), Fixtures.apps, tune, {}) {} } }

  @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun smallPhone() = check("small")
  @Test @Config(qualifiers = "w411dp-h891dp-xhdpi") fun phone() = check("phone")
  @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun largeText() = check("large-text", 1.5f)
  @Test @Config(qualifiers = "w891dp-h411dp-xhdpi") fun lying() = check("lying")
  @Test @Config(qualifiers = "w900dp-h1200dp-xhdpi") fun tablet() = check("tablet")

  private fun check(device: String, fontScale: Float = 1f) {
    RuntimeEnvironment.setFontScale(fontScale)
    var page by mutableStateOf(pages.first())
    show { AppNavigation(TopLevel.TUNE, {}) { key(page.first) { page.second() } } }
    val wrong = pages.flatMap { shown ->
      page = shown
      compose.mainClock.advanceTimeBy(3_000)
      val found = problems(false).toMutableList()
      var before = Float.NaN
      while (at() != before) {
        before = at()
        compose.onNode(scrolls).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 400f) }
        compose.mainClock.advanceTimeBy(1_000)
        found += problems(false)
      }
      found += problems(true)
      compose.onRoot().captureRoboImage("build/outputs/roborazzi/places/$device-${shown.first}.png")
      found.distinct().map { "${shown.first}: $it" }
    }
    assertEquals(device, "", wrong.joinToString("\n"))
  }

  private val scrolls = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
    SemanticsMatcher("is the page") { it.config.getOrNull(SemanticsProperties.CollectionInfo) != null || it.config.getOrNull(SemanticsActions.ScrollToIndex) != null }

  private fun at() = compose.onNode(scrolls).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

  private fun problems(atEnd: Boolean): List<String> {
    val root = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()
    val list = compose.onNode(scrolls, useUnmergedTree = true).fetchSemanticsNode()
    val words = texts(list)
    // Up to 600 dp the tabs are at the bottom: 10 dp where the page fades out, 48 dp of tabs and 4 dp under them.
    val room = with(compose.density) { if (root.boundsInRoot.width < 600.dp.toPx()) 62.dp.toPx() else 12.dp.toPx() }
    val wide = root.boundsInRoot.width
    val found = mutableListOf<String>()
    words.forEach { (node, layout) ->
      val name = layout.layoutInput.text.text.take(30)
      val box = bounds(node)
      if (cut(layout, node)) found += "\"$name\" is cut off"
      if (!sideways(node) && (box.left < -1 || box.right > wide + 1)) found += "\"$name\" is outside"
      if (atEnd && box.bottom > root.boundsInRoot.height - room) found += "\"$name\" is behind the tabs"
    }
    words.forEachIndexed { i, (a, first) ->
      words.drop(i + 1).forEach { (b, second) ->
        if (bounds(a).deflate(2f).overlaps(bounds(b).deflate(2f))) found += "\"${first.layoutInput.text.text.take(20)}\" is over \"${second.layoutInput.text.text.take(20)}\""
      }
    }
    return found
  }

  /** `hasVisualOverflow` is true for less than a pixel already. */
  private fun cut(layout: TextLayoutResult, node: SemanticsNode) = layout.multiParagraph.didExceedMaxLines || layout.multiParagraph.height > node.size.height + 2 ||
    (0 until layout.lineCount).any { layout.isLineEllipsized(it) || layout.getLineRight(it) - layout.getLineLeft(it) > node.size.width + 2 }

  private fun bounds(node: SemanticsNode) = Rect(node.positionInRoot, androidx.compose.ui.geometry.Size(node.size.width.toFloat(), node.size.height.toFloat()))
  private fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
  private fun sideways(node: SemanticsNode) = generateSequence(node) { it.parent }.any { it.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null }

  private fun texts(root: SemanticsNode) = all(root).mapNotNull { node ->
    val layouts = mutableListOf<TextLayoutResult>()
    node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
    layouts.firstOrNull()?.takeIf { it.layoutInput.text.isNotBlank() && node.layoutInfo.isPlaced && !node.boundsInRoot.isEmpty }?.let { node to it }
  }
}
