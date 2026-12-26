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
) {
  val versionCode: Int?
    get() = BUILD_SUFFIX.find(name)?.groupValues?.get(1)?.toIntOrNull()

  private companion object {
    val BUILD_SUFFIX = Regex("""-build\.([1-9][0-9]*)\.apk$""")
  }
}

/** A newer build the app can download and install. */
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
   * Offers the newest stable release above the installed one. Prereleases left
   * over from the old beta channel are never offered. When an asset advertises
   * its Android build number, reject non-upgrade builds early.
   */
  fun newest(
    current: Version,
    releases: List<GitHubRelease>,
    skipped: String? = null,
    currentVersionCode: Int = 0,
  ): UpdateInfo? =
    releases.asSequence()
      .filterNot { it.draft }
      .mapNotNull { r -> Version.parse(r.tag)?.let { it to r } }
      // A release must be stable by both its tag and its GitHub flag, so one mistake can't ship a prerelease.
      .filter { (v, r) -> v.isStable && !r.prerelease }
      .filter { (v, _) -> v > current && v.toString() != skipped }
      .sortedByDescending { it.first }
      .mapNotNull { (v, r) ->
        val apks = r.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val apk = apks.firstOrNull { it.name.startsWith("androidtweaker-$v-build.") && it.versionCode != null }
          ?: apks.firstOrNull { it.name.contains("androidtweaker", ignoreCase = true) }
          ?: apks.firstOrNull() ?: return@mapNotNull null
        if (apk.versionCode?.let { it <= currentVersionCode } == true) return@mapNotNull null
        UpdateInfo(
          version = v,
          tag = r.tag,
          title = r.name?.takeIf { it.isNotBlank() } ?: r.tag,
          notes = plainNotes(r.body.orEmpty()),
          pageUrl = r.htmlUrl,
          publishedAt = r.publishedAt,
          apk = apk,
          sha256 = apk.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
          checksumAsset = r.assets.firstOrNull { it.name.equals("${apk.name}.sha256", ignoreCase = true) },
        )
      }
      .firstOrNull()

  /** Release notes are Markdown, and the app shows plain text. */
  fun plainNotes(markdown: String): String = markdown.lineSequence().joinToString("\n") { line ->
    line.replace(Regex("^#{1,6}\\s+"), "").replace(Regex("^(\\s*)[-*]\\s+"), "$1• ")
      .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1").replace("**", "").replace("`", "").trimEnd()
  }.trim()

  /** Whether an update found earlier still has to be offered. */
  fun isWaiting(current: Version, available: String?, skipped: String?): Boolean =
    available != null && available != skipped && Version.parse(available)?.let { it > current } == true

  /** Reads the first hex token of a `sha256sum`-style file. */
  fun parseChecksum(text: String): String? =
    text.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
}
