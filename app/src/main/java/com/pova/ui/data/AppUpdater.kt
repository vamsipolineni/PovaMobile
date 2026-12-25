package com.pova.ui.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.pova.ui.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tag: String,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val assetName: String,
    val isPrerelease: Boolean = false,
)

object AppUpdater {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/vamsipolineni/PovaMobile/releases/latest"
    private const val ALL_RELEASES_API = "https://api.github.com/repos/vamsipolineni/PovaMobile/releases?per_page=10"

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getCurrentVersion(context: Context): String {
        return try {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            pi.versionName ?: "0.0.0"
        } catch (_: Exception) {
            "0.0.0"
        }
    }

    /** One release carries both apps: pova-android-1.4.0.apk and pova-tv-1.4.0.apk. */
    internal fun isForThisApp(file: String, isTv: Boolean) =
        file.endsWith(".apk", ignoreCase = true) && Regex("""(^|[-_. ])tv([-_. ]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(file) == isTv

    fun isNewer(remoteTag: String, localVersion: String): Boolean = VersionOrder.isNewer(remoteTag, localVersion)

    private fun parseRelease(json: JSONObject, currentVersion: String): ReleaseInfo? {
        val tag = json.optString("tag_name", "")
        if (tag.isBlank() || !isNewer(tag, currentVersion)) return null
        val assets = json.optJSONArray("assets") ?: return null
        var apkUrl: String? = null
        var assetName = "pova-$tag.apk"
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            if (isForThisApp(name, BuildConfig.IS_TV)) {
                apkUrl = a.optString("browser_download_url").takeIf { it.startsWith("https://") }
                assetName = name
                break
            }
        }
        if (apkUrl == null) return null
        return ReleaseInfo(
            tag = tag,
            title = json.optString("name", "pova $tag").ifBlank { "pova $tag" },
            notes = json.optString("body", "").replace("\\n", "\n").trim(),
            apkUrl = apkUrl,
            assetName = assetName,
            isPrerelease = json.optBoolean("prerelease", false),
        )
    }

    suspend fun checkLatestRelease(
        currentVersion: String,
        includeBeta: Boolean = false,
    ): ReleaseInfo? = withContext(Dispatchers.IO) {
        val url = if (includeBeta) ALL_RELEASES_API else LATEST_RELEASE_API
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "pova-android/$currentVersion")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val body = resp.body?.string().orEmpty()
            if (!includeBeta) {
                parseRelease(JSONObject(body), currentVersion)
            } else {
                val arr = org.json.JSONArray(body)
                var best: ReleaseInfo? = null
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft", false)) continue
                    val candidate = parseRelease(obj, currentVersion) ?: continue
                    if (best == null || isNewer(candidate.tag, best.tag)) best = candidate
                }
                best
            }
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Float) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val apkFile = File(dir, release.assetName)

        val req = Request.Builder()
            .url(release.apkUrl)
            .header("User-Agent", "pova-android")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Download failed (HTTP ${resp.code})")
            val body = resp.body ?: throw IllegalStateException("Empty download body")
            val total = body.contentLength()
            var copied = 0L
            body.byteStream().use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        copied += read
                        if (total > 0L) {
                            onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
        onProgress(1f)
        withContext(Dispatchers.Main) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
