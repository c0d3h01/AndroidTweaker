package com.c0d3h01.androidtweaker.core.update

import com.c0d3h01.androidtweaker.BuildConfig
import com.c0d3h01.androidtweaker.domain.update.GitHubRelease
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json

/**
 * Talks to the public GitHub Releases API and downloads assets. No account,
 * token or personal data is sent; only the app name as User-Agent.
 */
@Singleton
open class GitHubReleaseClient @Inject constructor() {
  private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

  open suspend fun releases(): List<GitHubRelease> {
    val releases = mutableListOf<GitHubRelease>()
    var page = 1
    do {
      currentCoroutineContext().ensureActive()
      val url = "https://api.github.com/repos/${BuildConfig.UPDATE_REPOSITORY}/releases?per_page=100&page=$page"
      val hasNext = open(url, accept = "application/vnd.github+json").use { response ->
        releases += response.inputStream.bufferedReader().use { json.decodeFromString<List<GitHubRelease>>(it.readText()) }
        response.linkHeader?.contains("rel=\"next\"") == true
      }
      page++
    } while (hasNext)
    return releases
  }

  open fun text(url: String): String = open(url).use { it.inputStream.bufferedReader().readText() }

  /** Streams [url] into [target], reporting progress 0..1, and returns the SHA-256 hex. */
  open suspend fun download(url: String, target: File, expectedSize: Long, onProgress: (Float) -> Unit): String {
    val digest = MessageDigest.getInstance("SHA-256")
    target.parentFile?.mkdirs()
    open(url).use { connection ->
      val total = connection.contentLengthLong.takeIf { it > 0 } ?: expectedSize
      connection.inputStream.use { input ->
        target.outputStream().use { output ->
          val buffer = ByteArray(64 * 1024)
          var read = 0L
          var lastReported = -1
          while (true) {
            currentCoroutineContext().ensureActive()
            val n = input.read(buffer)
            if (n < 0) break
            output.write(buffer, 0, n)
            digest.update(buffer, 0, n)
            read += n
            if (total > 0) {
              val percent = (read * 100 / total).toInt()
              if (percent != lastReported) {
                lastReported = percent
                onProgress((read.toFloat() / total).coerceIn(0f, 1f))
              }
            }
          }
        }
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun open(url: String, accept: String? = null): Closeable {
    var current = URL(url)
    repeat(5) {
      val c = (current.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = false
        setRequestProperty("User-Agent", "AndroidTweaker-Updater")
        accept?.let { setRequestProperty("Accept", it) }
      }
      val code = c.responseCode
      if (code in 300..399) {
        val location = c.getHeaderField("Location") ?: throw IOException("Redirect without location")
        c.disconnect()
        current = URL(current, location)
        require(current.protocol == "https") { "Refusing non-HTTPS redirect" }
        return@repeat
      }
      if (code !in 200..299) {
        c.disconnect()
        throw IOException(if (code == 403 || code == 429) "GitHub rate limit reached, try again later" else "HTTP $code")
      }
      return Closeable(c)
    }
    throw IOException("Too many redirects")
  }

  class Closeable(private val connection: HttpURLConnection) : java.io.Closeable {
    val inputStream get() = connection.inputStream
    val contentLengthLong get() = connection.contentLengthLong
    val linkHeader: String? get() = connection.getHeaderField("Link")
    override fun close() = connection.disconnect()
  }
}
