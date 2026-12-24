package ca.huprinsystems.penbridge.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import ca.huprinsystems.penbridge.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Describes the release advertised by the repo's version.json. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val notes: String
)

/** Result of an update check. */
sealed interface UpdateCheck {
    data object UpToDate : UpdateCheck
    data class Available(val info: UpdateInfo) : UpdateCheck
    data class Error(val message: String) : UpdateCheck
}

/**
 * Checks GitHub Releases for a newer PenBridge build and, if the user agrees, downloads and
 * launches the APK installer.
 *
 * The manifest version.json is published by CI to the "latest" release at the well-known URL
 * https://github.com/<owner>/<repo>/releases/latest/download/version.json and has the shape:
 *   {"versionCode":N,"versionName":"1.0.N","url":"<apk download url>","notes":"..."}
 */
class Updater(private val context: Context) {

    suspend fun check(): UpdateCheck = withContext(Dispatchers.IO) {
        try {
            val body = httpGet(VERSION_URL)
            val json = JSONObject(body)
            val info = UpdateInfo(
                versionCode = json.optInt("versionCode", 0),
                versionName = json.optString("versionName", ""),
                url = json.optString("url", ""),
                notes = json.optString("notes", "")
            )
            if (info.versionCode > BuildConfig.VERSION_CODE) {
                UpdateCheck.Available(info)
            } else {
                UpdateCheck.UpToDate
            }
        } catch (e: Exception) {
            UpdateCheck.Error(e.message ?: "update_check_failed")
        }
    }

    /**
     * Downloads the APK for [info] into the external cache ("updates/") and returns the file,
     * or throws on failure. Progress is reported through [onProgress] as 0..1 (or -1 when the
     * total size is unknown).
     */
    suspend fun download(
        info: UpdateInfo,
        onProgress: (Float) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.externalCacheDir ?: context.cacheDir, "updates")
        if (!dir.exists()) dir.mkdirs()
        val outFile = File(dir, "PenBridge-${info.versionName}.apk")

        val conn = (URL(info.url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15000
            readTimeout = 30000
        }
        try {
            conn.connect()
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            val total = conn.contentLength.toLong()
            conn.inputStream.use { input ->
                outFile.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    var read: Int
                    var downloaded = 0L
                    while (input.read(buf).also { read = it } >= 0) {
                        output.write(buf, 0, read)
                        downloaded += read
                        onProgress(if (total > 0) downloaded.toFloat() / total else -1f)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        outFile
    }

    /** Launches the system package installer for a downloaded APK via a FileProvider URI. */
    fun install(apk: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.files",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 10000
            readTimeout = 10000
        }
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val VERSION_URL =
            "https://github.com/landrywandji1/penbridge-android/releases/latest/download/version.json"
    }
}
