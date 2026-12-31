package com.c0d3h01.androidtweaker.domain.update

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {
  private fun v(s: String) = Version.parse(s)!!

  @Test fun versionsParseAndOrderLikeSemver() {
    assertEquals(Version(3, 1, 0), Version.parse("v3.1.0"))
    assertEquals(Version(1, 5, 0), Version.parse("1.5"))
    assertNull(Version.parse("latest"))
    assertNull(Version.parse("2147483648.0.0"))
    assertTrue(v("3.0.10") > v("3.0.9"))
    assertTrue(v("3.1.0") > v("3.1.0-rc.1"))
    assertTrue(v("3.1.0-rc.2") > v("3.1.0-rc.1"))
    assertTrue(v("3.1.0-beta") < v("3.1.0-rc"))
    assertEquals(0, v("v3.1.0").compareTo(v("3.1.0")))
  }

  private fun release(tag: String, prerelease: Boolean = false, draft: Boolean = false, apk: Boolean = true) = GitHubRelease(
    tag = tag, prerelease = prerelease, draft = draft, htmlUrl = "https://x/$tag",
    assets = if (apk) listOf(GitHubAsset("androidtweaker-$tag.apk", "https://dl/$tag.apk", 10, "sha256:ABC123")) else emptyList(),
  )

  @Test fun picksNewestStableReleaseWithAnApk() {
    val releases = listOf(
      release("v3.3.0-beta.1", prerelease = false),
      release("v3.2.0", prerelease = true),
      release("v3.4.0", draft = true),
      release("v3.1.5", apk = false),
      release("v3.1.2"),
      release("v3.1.1"),
      release("1.5.0"),
    )
    val info = UpdatePolicy.newest(v("3.0.3"), releases)!!
    assertEquals(v("3.1.2"), info.version)
    assertEquals("abc123", info.sha256)
    assertEquals("https://dl/v3.1.2.apk", info.apk.url)
  }

  @Test fun aPhoneGetsTheApkForItsProcessor() {
    val names = listOf("androidtweaker-3.7.0-build.360.apk", "android-tweaker-3.7.0-arm64-v8a-build.360.apk")
    val releases = listOf(release("v3.7.0").copy(assets = names.map { GitHubAsset(it, "https://dl/$it") }))
    fun pick(vararg abis: String) = UpdatePolicy.newest(v("3.6.0"), releases, currentVersionCode = 353, abis = abis.asList())?.apk?.name
    assertEquals(names[1], pick("arm64-v8a", "armeabi-v7a"))
    assertEquals(names[0], pick("armeabi-v7a"))
    assertEquals(names[0], pick())
  }

  @Test fun oldBetaReleasesAreNeverOfferedAndBetaInstallsMoveToStable() {
    val stable = release("v3.3.0")
    val releases = listOf(release("v3.4.0-beta.2", prerelease = true), stable, release("v3.4.0-beta.10", prerelease = true))
    assertEquals(stable.tag, UpdatePolicy.newest(v("3.2.0"), releases)?.tag)
    assertEquals(stable.tag, UpdatePolicy.newest(v("3.3.0-beta.1"), releases)?.tag)
    assertNull(UpdatePolicy.newest(v("3.3.0"), releases))
  }

  @Test fun stableReleasesNeedMatchingMetadataAndANewerBuildCode() {
    fun build(tag: String, code: Int, prerelease: Boolean = false, draft: Boolean = false): GitHubRelease {
      val asset = GitHubAsset("androidtweaker-${v(tag)}-build.$code.apk", "https://dl/$tag.apk")
      return release(tag, prerelease, draft).copy(assets = listOf(asset))
    }
    val releases = listOf(
      build("v3.9.0-beta.1", 390),
      build("v3.8.0", 380, prerelease = true),
      build("v3.7.0", 370, draft = true),
      build("v3.6.0", 330),
      build("v3.5.1", 331),
      build("v3.5.0", 332),
    )
    val current = v("3.3.0")
    assertEquals(331, UpdatePolicy.newest(current, releases, currentVersionCode = 330)?.apk?.versionCode)
    assertEquals("v3.5.0", UpdatePolicy.newest(current, releases, currentVersionCode = 331)?.tag)
    assertNull(UpdatePolicy.newest(current, releases, currentVersionCode = 332))
    assertEquals("v3.5.0", UpdatePolicy.newest(current, releases, "3.5.1", 330)?.tag)
  }

  @Test fun nothingWhenCurrentIsNewestOrSkipped() {
    assertNull(UpdatePolicy.newest(v("3.1.2"), listOf(release("v3.1.2"), release("v3.0.0"))))
    assertNull(UpdatePolicy.newest(v("3.0.0"), listOf(release("v3.1.2")), skipped = "3.1.2"))
  }

  @Test fun decodesTheGitHubPayload() {
    val json = Json { ignoreUnknownKeys = true }
    val raw = """[{"tag_name":"v3.1.0","name":"3.1.0","body":"Notes","draft":false,"prerelease":false,
      "html_url":"https://github.com/r/releases/tag/v3.1.0","published_at":"2026-12-02T10:00:00Z","author":{"login":"x"},
      "assets":[{"name":"androidtweaker-3.1.0.apk","browser_download_url":"https://github.com/a.apk","size":4000000,
      "digest":"sha256:0123","content_type":"application/vnd.android.package-archive","uploader":{}},
      {"name":"androidtweaker-3.1.0.apk.sha256","browser_download_url":"https://github.com/a.sha256","size":90}]}]"""
    val releases = json.decodeFromString<List<GitHubRelease>>(raw)
    val info = UpdatePolicy.newest(v("3.0.3"), releases)!!
    assertEquals("androidtweaker-3.1.0.apk.sha256", info.checksumAsset?.name)
    assertEquals("Notes", info.notes)
  }

  @Test fun checksumFilesAreParsedStrictly() {
    val hex = "a".repeat(64)
    assertEquals(hex, UpdatePolicy.parseChecksum("$hex  androidtweaker.apk\n"))
    assertNull(UpdatePolicy.parseChecksum("not a checksum"))
  }

  @Test
  fun notesAreReadableWithoutMarkdown() {
    val notes = "## New\n- **Fast** `apply`\n* See [the docs](https://example.com)\n"
    org.junit.Assert.assertEquals("New\n• Fast apply\n• See the docs", UpdatePolicy.plainNotes(notes))
  }

  @Test
  fun aFoundUpdateWaitsUntilItIsInstalledOrSkipped() {
    val current = Version(3, 5, 1)
    org.junit.Assert.assertTrue(UpdatePolicy.isWaiting(current, "3.6.0", null))
    org.junit.Assert.assertFalse(UpdatePolicy.isWaiting(current, "3.6.0", "3.6.0"))
    org.junit.Assert.assertFalse(UpdatePolicy.isWaiting(Version(3, 6, 0), "3.6.0", null))
    org.junit.Assert.assertFalse(UpdatePolicy.isWaiting(current, null, null))
  }
}
