package com.c0d3h01.androidtweaker.domain.tuning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The numbers mirror `cpu()` and `gpu()` in engine/src/profile.rs. */
class SpeedRangeTest {
  private val stock = ProfileSettings()

  @Test fun everyProfileHasItsRange() {
    assertEquals(SpeedRange(0..70, 0..70), Profile.BATTERY.speedRange(stock))
    assertEquals(SpeedRange(0..100, 0..100), Profile.BALANCED.speedRange(stock))
    assertEquals(SpeedRange(30..100, 40..100), Profile.PERFORMANCE.speedRange(stock))
    assertEquals(SpeedRange(100..100, 100..100), Profile.GAMING.speedRange(stock))
  }

  @Test fun theUsersLimitCapsTheLowestSpeedToo() =
    assertEquals(90..90, Profile.GAMING.speedRange(stock.copy(gpuCeiling = 90)).gpu)

  @Test fun aGroupThatIsOffLeavesTheSpeedAlone() =
    assertNull(Profile.BATTERY.speedRange(stock.toggle(ProfileGroup.CPU, false)).cpu)
}
