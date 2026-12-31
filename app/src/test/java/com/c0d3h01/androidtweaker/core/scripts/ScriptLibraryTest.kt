package com.c0d3h01.androidtweaker.core.scripts

import android.app.Application
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.domain.scripts.ScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class ScriptLibraryTest {
  private val context: Application = RuntimeEnvironment.getApplication()
  private val library = ScriptLibrary(context, EngineFiles(context), Dispatchers.Unconfined)

  @Test fun theTweaksOfTheAppAreThere() = runBlocking<Unit> {
    val shelf = library.refresh()
    assertEquals(15, shelf.scripts.count { it.origin == ScriptOrigin.MODE })
    assertEquals(4, shelf.scripts.count { it.origin == ScriptOrigin.CLEAN })
    assertTrue(shelf.scripts.all { it.about != null && !it.foreign })
    assertEquals("CPU", shelf["cpu"]?.name)
  }

  @Test fun anEditReplacesATweakUntilItIsRestored() = runBlocking<Unit> {
    val original = library.text("cpu")
    library.save("cpu", "# name: Mine\n")
    assertEquals("# name: Mine\n", library.text("cpu"))
    val edited = library.shelf.value!!["cpu"]!!
    assertEquals(listOf("Mine", true, ScriptOrigin.MODE), listOf(edited.name, edited.edited, edited.origin))
    library.delete("cpu")
    assertEquals(original, library.text("cpu"))
    assertEquals(false, library.shelf.value!!["cpu"]!!.edited)
  }

  @Test fun aNewScriptNeverTakesTheNameOfAnother() = runBlocking<Unit> {
    library.refresh()
    val first = library.create("CPU", ScriptText.template("CPU", "Mine"))
    val second = library.create("CPU", ScriptText.template("CPU", "Mine"))
    assertEquals("cpu-2", first)
    assertNotEquals(first, second)
    assertEquals(ScriptOrigin.OWN, library.shelf.value!![first]!!.origin)
    library.delete(first)
    assertNull(library.shelf.value!![first])
  }
}
