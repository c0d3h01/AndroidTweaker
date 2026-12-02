package com.c0d3h01.androidtweaker.domain.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The subset of the GitHub Releases API the updater reads. */
@Serializable
data class GitHubRelease(
  @SerialName("tag_name") val tag: String,
  val name: String? = null,
  val body: String? = null,
  val draft: Boolean = false,
  val prerelease: Boolean = false,
  @SerialName("html_url") val htmlUrl: String = "",
  @SerialName("published_at") val publishedAt: String? = null,
  val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
data class GitHubAsset(
  val name: String,
  @SerialName("browser_download_url") val url: String,
  val size: Long = 0,
  /** "sha256:<hex>" when GitHub computed it. */
  val digest: String? = null,
  @SerialName("content_type") val contentType: String? = null,
)

/** A newer stable build the app can download and install. */
data class UpdateInfo(
  val version: Version,
  val tag: String,
  val title: String,
  val notes: String,
  val pageUrl: String,
  val publishedAt: String?,
  val apk: GitHubAsset,
  /** Expected SHA-256 (lowercase hex) when known from the API digest. */
  val sha256: String?,
  /** A "<apk>.sha256" asset to fetch when the API did not provide a digest. */
  val checksumAsset: GitHubAsset?,
)

object UpdatePolicy {
  /**
   * Picks the newest published stable release that is newer than [current] and
   * carries an APK. Drafts, pre-releases and pre-release tags are ignored, and
   * a version the user chose to skip is not offered again.
   */
  fun newest(current: Version, releases: List<GitHubRelease>, skipped: String? = null): UpdateInfo? =
    releases.asSequence()
      .filter { !it.draft && !it.prerelease }
      .mapNotNull { r -> Version.parse(r.tag)?.takeIf { it.isStable }?.let { it to r } }
      .filter { (v, _) -> v > current && v.toString() != skipped }
      .sortedByDescending { it.first }
      .mapNotNull { (v, r) ->
        val apk = r.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
          .sortedByDescending { it.name.contains("androidtweaker", ignoreCase = true) }
          .firstOrNull() ?: return@mapNotNull null
        UpdateInfo(
          version = v,
          tag = r.tag,
          title = r.name?.takeIf { it.isNotBlank() } ?: r.tag,
          notes = r.body.orEmpty().trim(),
          pageUrl = r.htmlUrl,
          publishedAt = r.publishedAt,
          apk = apk,
          sha256 = apk.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
          checksumAsset = r.assets.firstOrNull { it.name.equals("${apk.name}.sha256", ignoreCase = true) },
        )
      }
      .firstOrNull()

  /** Reads the first hex token of a `sha256sum`-style file. */
  fun parseChecksum(text: String): String? =
    text.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
}
