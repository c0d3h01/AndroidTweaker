package com.c0d3h01.androidtweaker.domain.update

/**
 * Semantic version as used in release tags ("v3.1.0", "3.1.0-beta.2").
 * Pre-release versions sort below their release, per semver.org.
 */
data class Version(
  val major: Int,
  val minor: Int,
  val patch: Int,
  val preRelease: List<String> = emptyList(),
) : Comparable<Version> {
  val isStable: Boolean get() = preRelease.isEmpty()
  val isBeta: Boolean get() = preRelease.size == 2 && preRelease[0] == "beta" &&
    !preRelease[1].startsWith('0') && (preRelease[1].toIntOrNull() ?: 0) > 0

  override fun compareTo(other: Version): Int {
    compareValues(major, other.major).takeIf { it != 0 }?.let { return it }
    compareValues(minor, other.minor).takeIf { it != 0 }?.let { return it }
    compareValues(patch, other.patch).takeIf { it != 0 }?.let { return it }
    if (preRelease.isEmpty() && other.preRelease.isEmpty()) return 0
    if (preRelease.isEmpty()) return 1
    if (other.preRelease.isEmpty()) return -1
    for (i in 0 until maxOf(preRelease.size, other.preRelease.size)) {
      val a = preRelease.getOrNull(i) ?: return -1
      val b = other.preRelease.getOrNull(i) ?: return 1
      val an = a.toIntOrNull()
      val bn = b.toIntOrNull()
      val c = when {
        an != null && bn != null -> an.compareTo(bn)
        an != null -> -1
        bn != null -> 1
        else -> a.compareTo(b)
      }
      if (c != 0) return c
    }
    return 0
  }

  override fun toString(): String =
    "$major.$minor.$patch" + if (preRelease.isEmpty()) "" else "-" + preRelease.joinToString(".")

  companion object {
    private val PATTERN = Regex("""^[vV]?(\d+)\.(\d+)(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""")

    fun parse(text: String?): Version? {
      val m = PATTERN.matchEntire(text?.trim() ?: return null) ?: return null
      return Version(
        m.groupValues[1].toIntOrNull() ?: return null,
        m.groupValues[2].toIntOrNull() ?: return null,
        m.groupValues[3].ifEmpty { "0" }.toIntOrNull() ?: return null,
        m.groupValues[4].takeIf { it.isNotEmpty() }?.split('.') ?: emptyList(),
      )
    }
  }
}
