package com.c0d3h01.androidtweaker.domain.update

import com.c0d3h01.androidtweaker.domain.measure.asked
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
  /** The build number in its name. */
  val versionCode: Int? get() = name.asked("buildNumber")
}

/** A newer build the app can download and install. */
@Serializable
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

@Serializable
private data class Offer(val current: Version, val releases: List<GitHubRelease>, val skipped: String?, val versionCode: Int, val abis: List<String>)

@Serializable
private data class Waiting(val current: Version, val available: String?, val skipped: String?)

/** The rules are in Rust, in `measure/src/updates.rs`. */
object UpdatePolicy {
  /**
   * The newest stable release above [current] with an APK. An APK that names its build number must
   * have a higher one than [currentVersionCode], because Android would refuse it. [abis] are the
   * phone's, the best one first: it gets the APK for that one, or else the universal one.
   */
  fun newest(
    current: Version,
    releases: List<GitHubRelease>,
    skipped: String? = null,
    currentVersionCode: Int = 0,
    abis: List<String> = emptyList(),
  ): UpdateInfo? = Offer(current, releases, skipped, currentVersionCode, abis).asked("newestRelease")

  /** Release notes are Markdown, and the app shows plain text. */
  fun plainNotes(markdown: String): String = markdown.asked("plainNotes")

  /** Whether an update found earlier still has to be offered. */
  fun isWaiting(current: Version, available: String?, skipped: String?): Boolean = Waiting(current, available, skipped).asked("updateWaits")

  /** The hash at the start of a file from `sha256sum`. */
  fun parseChecksum(text: String): String? = text.asked("checksum")
}
