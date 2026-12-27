package ru.borizzzru.englishquest

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

private const val releaseRoot = "https://github.com/borizzzru-dot/ES/releases"
private const val maxApkSize = 60L * 1024 * 1024
private val githubHosts = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")

data class Release(val code: Long, val name: String, val sha256: String, val bytes: Long) {
    val apkUrl get() = "$releaseRoot/download/v$name/english-quest.apk"
}

sealed interface UpdateState {
    data object Unchecked : UpdateState
    data object Checking : UpdateState
    data object Current : UpdateState
    data object Unavailable : UpdateState
    data object Offline : UpdateState
    data class Available(val release: Release) : UpdateState
}

class Updates(private val context: Context) {
    private val cache = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    fun cached(): UpdateState = when {
        cache.getLong("code", 0L) > BuildConfig.VERSION_CODE -> UpdateState.Available(
            Release(cache.getLong("code", 0L), cache.getString("name", "").orEmpty(),
                cache.getString("sha", "").orEmpty(), cache.getLong("bytes", 0L))
        )
        cache.getBoolean("known", false) -> UpdateState.Current
        cache.contains("time") -> UpdateState.Unavailable
        else -> UpdateState.Unchecked
    }

    suspend fun check(force: Boolean = false): UpdateState = withContext(Dispatchers.IO) {
        val elapsed = System.currentTimeMillis() - cache.getLong("time", 0L)
        if (!force && elapsed in 0 until 12 * 60 * 60 * 1000L) return@withContext cached()
        try {
            val response = connect("$releaseRoot/latest/download/update.json")
            val release = try {
                if (response.responseCode == 404) null else {
                    if (response.responseCode != 200) throw IOException("Manifest unavailable")
                    val json = response.inputStream.use { input ->
                        val bytes = ByteArray(4097)
                        var size = 0
                        while (size < bytes.size) {
                            val read = input.read(bytes, size, bytes.size - size)
                            if (read == -1) break
                            size += read
                        }
                        if (size == bytes.size) throw IOException("Manifest too large")
                        JSONObject(String(bytes, 0, size, Charsets.UTF_8))
                    }
                    Release(json.getLong("versionCode"), json.getString("versionName"),
                        json.getString("sha256"), json.getLong("size")).also {
                        require(it.code > 0 && it.name.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")))
                        require(it.sha256.matches(Regex("[a-f0-9]{64}")) && it.bytes in 1..maxApkSize)
                    }
                }
            } finally {
                response.disconnect()
            }
            cache.edit {
                putLong("time", System.currentTimeMillis())
                putBoolean("known", release != null)
                putLong("code", release?.code ?: 0L)
                putString("name", release?.name)
                putString("sha", release?.sha256)
                putLong("bytes", release?.bytes ?: 0L)
            }
            cached()
        } catch (_: IOException) {
            UpdateState.Offline
        } catch (_: org.json.JSONException) {
            UpdateState.Offline
        } catch (_: IllegalArgumentException) {
            UpdateState.Offline
        }
    }

    suspend fun download(release: Release, progress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        require(release.code > BuildConfig.VERSION_CODE)
        val directory = File(context.filesDir, "updates").apply { mkdirs() }
        val apk = File(directory, "english-quest.apk")
        val partial = File.createTempFile("download-", ".tmp", directory)
        val hash = MessageDigest.getInstance("SHA-256")
        try {
            val response = connect(release.apkUrl)
            try {
                if (response.responseCode != 200) throw IOException("APK unavailable")
                response.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var total = 0L
                        var percent = -1
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            total += count
                            if (total > release.bytes) throw IOException("Unexpected APK size")
                            output.write(buffer, 0, count)
                            hash.update(buffer, 0, count)
                            val next = (total * 100L / release.bytes).toInt()
                            if (next != percent) {
                                percent = next
                                withContext(Dispatchers.Main) { progress(next) }
                            }
                        }
                        if (total != release.bytes) throw IOException("Incomplete APK")
                    }
                }
            } finally {
                response.disconnect()
            }
            val digest = hash.digest().joinToString("") { "%02x".format(it) }
            if (!digest.equals(release.sha256, true)) throw IOException("APK checksum mismatch")
            if (!partial.renameTo(apk)) throw IOException("Cannot save APK")
            val info = context.packageManager.getPackageArchiveInfo(apk.path, 0)
            if (info == null || info.packageName != context.packageName ||
                PackageInfoCompat.getLongVersionCode(info) != release.code
            ) {
                apk.delete()
                throw IOException("Wrong APK package or build number")
            }
            apk
        } finally {
            partial.delete()
        }
    }

    fun allowInstall() {
        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
    }

    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }
}

private fun connect(address: String): HttpURLConnection {
    var url = URL(address)
    repeat(6) {
        if (url.protocol != "https" || url.host !in githubHosts || url.port !in listOf(-1, 443) || url.userInfo != null) {
            throw IOException("Unexpected update host")
        }
        val response = (url.openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 8000
            readTimeout = 10000
        }
        val code = try {
            response.responseCode
        } catch (exception: IOException) {
            response.disconnect()
            throw exception
        }
        if (code !in listOf(301, 302, 303, 307, 308)) return response
        val location = response.getHeaderField("Location")
        response.disconnect()
        url = URL(url, location ?: throw IOException("Missing redirect URL"))
    }
    throw IOException("Too many redirects")
}
