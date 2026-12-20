package com.keyboardtv.ime.update

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val tagName: String,
    val downloadUrl: String,
    val releaseUrl: String,
    val notes: String,
    val sizeBytes: Long
)

/**
 * Manual update check against the latest GitHub Release of KeyboardTV.
 * Only runs when the user explicitly taps "Check for updates" on the home screen.
 */
object UpdateManager {

    const val REPOSITORY = "hongqiang-liu/KeyboardTV"
    private const val API_LATEST = "https://api.github.com/repos/$REPOSITORY/releases/latest"
    private const val USER_AGENT = "KeyboardTV-Android"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 5

    @Throws(IOException::class)
    fun fetchLatestRelease(): UpdateInfo {
        val conn = openWithRedirects(
            API_LATEST,
            mapOf(
                "Accept" to "application/vnd.github+json",
                "X-GitHub-Api-Version" to "2022-11-28"
            )
        )
        val body = try {
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }

        val json = JSONObject(body)
        val tagName = json.optString("tag_name").trim()
        if (tagName.isEmpty()) throw IOException("Latest release has no version tag")

        val assets = json.optJSONArray("assets")
        var downloadUrl: String? = null
        var sizeBytes = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                if (name.contains("unsigned", ignoreCase = true)) continue
                val url = asset.optString("browser_download_url")
                if (url.isNullOrBlank()) continue
                downloadUrl = url
                sizeBytes = asset.optLong("size")
                break
            }
        }
        val url = downloadUrl ?: throw IOException("Latest release has no installable APK")

        return UpdateInfo(
            versionName = normalizeVersion(tagName),
            tagName = tagName,
            downloadUrl = url,
            releaseUrl = json.optString("html_url"),
            notes = if (json.isNull("body")) "" else json.optString("body"),
            sizeBytes = sizeBytes
        )
    }

    @Throws(IOException::class)
    fun downloadApk(url: String, dest: File, onProgress: (Int) -> Unit) {
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")
        if (part.exists()) part.delete()

        val conn = openWithRedirects(url)
        try {
            val total = conn.getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
            conn.inputStream.use { input ->
                FileOutputStream(part).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var written = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            val percent = ((written * 100) / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                    output.fd.sync()
                }
            }
        } catch (e: Exception) {
            part.delete()
            throw if (e is IOException) e else IOException(e.message, e)
        } finally {
            conn.disconnect()
        }

        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) {
            part.copyTo(dest, overwrite = true)
            part.delete()
        }
        onProgress(100)
    }

    fun isRemoteNewer(remoteVersion: String, localVersion: String): Boolean {
        val remote = parseVersion(remoteVersion) ?: return false
        val local = parseVersion(localVersion) ?: return false
        val length = maxOf(remote.size, local.size)
        for (i in 0 until length) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    fun normalizeVersion(raw: String): String {
        val match = Regex("""\d+(\.\d+)+""").find(raw)
        if (match != null) return match.value
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    private fun parseVersion(version: String): List<Int>? {
        val value = normalizeVersion(version)
        if (value.isEmpty()) return null
        val parts = value.split('.')
        val numbers = ArrayList<Int>(parts.size)
        for (part in parts) {
            numbers.add(part.toIntOrNull() ?: return null)
        }
        return numbers
    }

    private fun openWithRedirects(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        var current = URL(url)
        var redirects = 0
        while (true) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                conn.disconnect()
                throw e
            }
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                    throw IOException("Too many redirects (HTTP $code)")
                }
                current = URL(current, location)
                redirects++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw IOException(describeHttpError(code))
            }
            return conn
        }
    }

    private fun describeHttpError(code: Int): String = when (code) {
        404 -> "No release published yet"
        403, 429 -> "GitHub API rate limit reached, try again later"
        else -> "Server returned HTTP $code"
    }
}
