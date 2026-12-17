package com.genggamdana.updates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

class GitHubReleaseClient : ReleaseSource {
    private fun connection(url: String): HttpURLConnection {
        require(URL(url).protocol == "https")
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("User-Agent", "GenggamDana-Android")
        }
    }

    private fun text(url: String, limit: Int): String? {
        val conn = connection(url)
        try {
            if (conn.responseCode == 404) return null
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            return conn.inputStream.use {
                val bytes = it.readBytesLimited(limit)
                bytes.toString(Charsets.UTF_8)
            }
        } finally { conn.disconnect() }
    }

    override suspend fun latest(): StableRelease? = withContext(Dispatchers.IO) {
        val body = text("https://api.github.com/repos/$DISTRIBUTION_REPO/releases/latest", 524288)
            ?: return@withContext null
        val json = JSONObject(body)
        val array = json.getJSONArray("assets")
        StableRelease(!json.getBoolean("draft") && !json.getBoolean("prerelease"),
            (0 until array.length()).map {
                val asset = array.getJSONObject(it)
                ReleaseAsset(asset.getString("name"), asset.getString("browser_download_url"), asset.getLong("size"))
            })
    }

    override suspend fun metadata(asset: ReleaseAsset): UpdateMetadata = withContext(Dispatchers.IO) {
        val json = JSONObject(text(asset.url, 65536) ?: error("Metadata tidak tersedia"))
        val code = json.get("versionCode")
        require(code is Number && code.toString().matches(Regex("[0-9]+")))
        UpdateMetadata(json.getLong("versionCode"), json.getString("versionName"),
            json.getString("apkName"), json.getString("sha256"))
    }

    suspend fun download(asset: ReleaseAsset, file: File, progress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        file.delete()
        val conn = connection(asset.url)
        try {
            check(conn.responseCode == 200) { "Unduhan gagal (HTTP ${conn.responseCode})" }
            var count = 0L
            var last = -1
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        count += read
                        require(count <= asset.size && count <= MAX_APK_BYTES)
                        output.write(buffer, 0, read)
                        val percent = (count * 100 / asset.size).toInt()
                        if (last != percent) { progress(percent); last = percent }
                    }
                }
            }
            check(count == asset.size) { "Unduhan APK tidak lengkap" }
            file
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally { conn.disconnect() }
    }
}

private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        require(output.size() + read <= limit)
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}
