package com.c0d3h01.androidtweaker.core.data

import android.app.Application
import androidx.room.Room
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryDatabase
import com.c0d3h01.androidtweaker.core.data.history.SampleEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class BatteryHistoryTest {
  private val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BatteryHistoryDatabase::class.java).build()
  private val dao = database.dao()

  @After
  fun tearDown() = database.close()

  private suspend fun fill(times: LongRange) = dao.insertSamples(times.map { SampleEntity(it, 50, null, null, null, false, true) })

  @Test
  fun pruningKeepsTheNewestSamples() = runBlocking {
    fill(1L..10L)
    dao.pruneSamples(cutoff = 0, keep = 4)
    assertEquals((7L..10L).toList(), dao.samplesNow().map { it.at })
    dao.pruneSamples(cutoff = 9, keep = 100)
    assertEquals(listOf(9L, 10L), dao.samplesNow().map { it.at })
  }

  @Test
  fun readsOnlyTheRequestedPeriod() = runBlocking {
    fill(1L..10L)
    assertEquals(listOf(8L, 9L, 10L), dao.samplesSince(8).map { it.at })
  }
}
