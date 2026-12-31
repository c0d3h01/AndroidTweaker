package com.c0d3h01.androidtweaker.domain.update

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

/**
 * Semantic version as used in release tags ("v3.1.0", "3.1.0-beta.2").
 * Pre-release versions sort below their release, per semver.org.
 */
@Serializable
data class Version(
  val major: Int,
  val minor: Int,
  val patch: Int,
  val preRelease: List<String> = emptyList(),
) : Comparable<Version> {
  val isStable: Boolean get() = preRelease.isEmpty()

  override fun compareTo(other: Version): Int = listOf(this, other).asked("compareVersions")

  override fun toString(): String =
    "$major.$minor.$patch" + if (preRelease.isEmpty()) "" else "-" + preRelease.joinToString(".")

  companion object {
    fun parse(text: String?): Version? = text?.asked("version")
  }
}
