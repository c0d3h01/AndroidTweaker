package com.c0d3h01.androidtweaker.domain.pattern

import com.c0d3h01.androidtweaker.domain.tuning.Profile
import org.junit.Assert.assertEquals
import org.junit.Test

/** The numbers come from the approved design prototype, so the app draws the same flowers. */
class BloomTest {
  private data class Seed(val index: Int, val x: Float, val y: Float, val angle: Float, val halfLength: Float, val halfWidth: Float, val opening: Float, val part: SeedPart)

  private val trait = BloomTrait.of(BloomTrait.DEFAULT_SEED)

  private fun BloomFrame.seeds(): Map<Int, Seed> {
    var index = count
    return buildMap {
      layOut(300f) { _, x, y, angle, halfLength, halfWidth, opening, part ->
        index--
        put(index, Seed(index, x, y, angle, halfLength, halfWidth, opening, part))
      }
    }
  }

  private fun check(frame: BloomFrame, vararg expected: Seed) {
    val seeds = frame.seeds()
    assertEquals(frame.count, seeds.size)
    expected.forEach { e ->
      val s = seeds.getValue(e.index)
      assertEquals(e.part, s.part)
      listOf(e.x to s.x, e.y to s.y, e.angle to s.angle, e.halfLength to s.halfLength, e.halfWidth to s.halfWidth, e.opening to s.opening)
        .forEach { (want, got) -> assertEquals("seed ${e.index}", want, got, 0.01f) }
    }
  }

  @Test fun theSameSeedGivesTheSameTrait() {
    val t = BloomTrait.of(777)
    assertEquals(listOf(-1, 8, 6), listOf(t.direction, t.heart, t.wobbleRate))
    assertEquals(0.4849f, t.rotation, 0.001f)
    assertEquals(1.0554f, t.fatness, 0.001f)
    assertEquals(0.1095f, t.wobble, 0.001f)
    assertEquals(0.0594f, t.length, 0.001f)
  }

  @Test fun oneSeedPerPercentIsLit() {
    listOf(0, 1, 50, 99, 100).forEach { level ->
      assertEquals(level, BloomFrame(Profile.BATTERY.bloom, trait, level.toFloat()).seeds().values.count { it.part != SeedPart.OFF })
    }
  }

  @Test fun everySeedStaysInTheSquare() = Profile.entries.forEach { profile ->
    BloomFrame(profile.bloom, trait, 100f).seeds().values.forEach { s ->
      assert(kotlin.math.hypot(s.x, s.y) + s.halfWidth <= 150f) { "$profile seed ${s.index}" }
    }
  }

  @Test fun batteryIsRoundSeeds() = check(
    BloomFrame(Profile.BATTERY.bloom, trait, 76f),
    Seed(0, 4.386f, 8.479f, 1.093f, 8.136f, 8.093f, 0.005f, SeedPart.HEART),
    Seed(4, -17.387f, -22.756f, -8.506f, 8.960f, 8.912f, 0.005f, SeedPart.HEART),
    Seed(30, -16.251f, -72.764f, -70.906f, 10.225f, 10.171f, 0.005f, SeedPart.PETAL),
    Seed(76, 72.627f, 93.099f, -181.304f, 4.866f, 4.866f, 0.000f, SeedPart.OFF),
    Seed(99, -85.398f, 104.120f, -236.503f, 4.840f, 4.840f, 0.000f, SeedPart.OFF),
  )

  @Test fun balancedIsShortPetals() = check(
    BloomFrame(Profile.BALANCED.bloom, trait, 76f),
    Seed(0, 4.386f, 8.479f, 1.093f, 11.618f, 6.261f, 0.770f, SeedPart.HEART),
    Seed(4, -17.387f, -22.756f, -8.506f, 12.794f, 6.894f, 0.770f, SeedPart.HEART),
    Seed(30, -16.251f, -72.764f, -70.906f, 14.601f, 7.868f, 0.770f, SeedPart.PETAL),
    Seed(76, 72.627f, 93.099f, -181.304f, 3.945f, 3.945f, 0.000f, SeedPart.OFF),
    Seed(99, -85.398f, 104.120f, -236.503f, 3.925f, 3.925f, 0.000f, SeedPart.OFF),
  )

  @Test fun seedsPastTheLimitStaySmall() = check(
    BloomFrame(Profile.PERFORMANCE.bloom, trait, 76f, limit = 80f),
    Seed(0, 4.386f, 8.479f, 2.093f, 12.682f, 4.573f, 1.000f, SeedPart.HEART),
    Seed(4, -14.728f, -24.560f, -7.394f, 13.965f, 5.036f, 1.000f, SeedPart.HEART),
    Seed(30, 43.454f, -60.584f, -69.064f, 15.938f, 5.748f, 1.000f, SeedPart.PETAL),
    Seed(76, -117.483f, 11.830f, -178.171f, 3.025f, 3.025f, 0.000f, SeedPart.OFF),
    Seed(99, 42.841f, -127.666f, -232.725f, 1.655f, 1.655f, 0.000f, SeedPart.OFF),
  )

  @Test fun breathGrowthAndTouch() = check(
    BloomFrame(Profile.GAMING.bloom, trait, 76f, time = 3f, breath = 1f, growth = 0.4f, turn = 1.1f, touchX = 40f, touchY = -30f, touch = 0.8f),
    Seed(0, -9.229f, 11.901f, 3.093f, 5.869f, 1.710f, 1.000f, SeedPart.HEART),
    Seed(4, -2.464f, -29.547f, -6.820f, 17.856f, 5.203f, 1.000f, SeedPart.HEART),
    Seed(30, -74.723f, -7.412f, -71.258f, 18.528f, 5.399f, 1.000f, SeedPart.PETAL),
    Seed(76, -81.754f, 85.624f, -185.262f, 2.806f, 2.806f, 0.000f, SeedPart.OFF),
    Seed(99, -40.969f, 128.563f, -242.265f, 2.701f, 2.701f, 0.000f, SeedPart.OFF),
  )

  @Test fun smallBlooms() = check(
    BloomFrame(Profile.BALANCED.bloom, trait, 100f, count = 55),
    Seed(0, 5.914f, 11.433f, 1.093f, 15.666f, 8.442f, 0.770f, SeedPart.HEART),
    Seed(4, -23.444f, -30.684f, -8.506f, 17.838f, 9.612f, 0.770f, SeedPart.HEART),
    Seed(30, -21.913f, -98.114f, -70.906f, 21.255f, 11.454f, 0.770f, SeedPart.PETAL),
    Seed(50, 115.003f, 59.231f, -118.905f, 23.357f, 12.586f, 0.770f, SeedPart.PETAL),
    Seed(54, -128.362f, -39.779f, -128.505f, 23.803f, 12.827f, 0.770f, SeedPart.PETAL),
  )
}
