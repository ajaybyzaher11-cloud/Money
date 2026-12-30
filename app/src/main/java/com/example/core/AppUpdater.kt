package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class UpdateInfo(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val downloadUrl: String?,
    val releasePageUrl: String,
    val isUpdateAvailable: Boolean,
    val releaseNotes: String = ""
)

sealed class UpdateCheckResult {
    data class Success(val info: UpdateInfo) : UpdateCheckResult()
    data class Error(val message: String, val fallbackUrl: String) : UpdateCheckResult()
}

/**
 * Checks GitHub Releases for newer builds of Money and safely downloads/installs the APK via FileProvider.
 */
class AppUpdater(
    private val context: Context,
    private val client: OkHttpClient
) {
    suspend fun checkForUpdate(
        repo: String,
        token: String = "",
        isArabic: Boolean = true
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanRepo = repo.trim().trim('/')
        val fallbackPage = "https://github.com/$cleanRepo/releases"
        if (!cleanRepo.contains('/')) {
            val msg = if (isArabic) "مسار المستودع غير صحيح" else "Invalid repository path"
            return@withContext UpdateCheckResult.Error(msg, fallbackPage)
        }
        val url = "https://api.github.com/repos/$cleanRepo/releases/latest"
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Money-Android-Updater")
        if (token.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${token.trim()}")
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 404) {
                    val msg = if (isArabic) {
                        if (token.isBlank()) {
                            "المستودع خاص أو لا يوجد إصدار منشور بعد — أضف رمز الوصول أو اجعل المستودع عاماً"
                        } else {
                            "لا يوجد إصدار منشور بعد أو رمز الوصول لا يملك صلاحية القراءة"
                        }
                    } else {
                        if (token.isBlank()) {
                            "Repository is private or no release published yet — add a token or make it public"
                        } else {
                            "No release published yet or token lacks read permission"
                        }
                    }
                    return@withContext UpdateCheckResult.Error(msg, fallbackPage)
                }
                if (resp.code == 401 || resp.code == 403) {
                    val msg = if (isArabic) {
                        "تعذّر الوصول للمستودع — تحقق من صلاحية رمز الوصول"
                    } else {
                        "Access denied — check your token permissions"
                    }
                    return@withContext UpdateCheckResult.Error(msg, fallbackPage)
                }
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("HTTP ${resp.code}", fallbackPage)
                }
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "v1.0.0")
                val htmlUrl = json.optString("html_url", fallbackPage)
                val notes = json.optString("body", "")
                val remoteCode = parseBuildCode(tag)
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("url").takeIf { token.isNotBlank() && it.isNotBlank() }
                                ?: asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            break
                        }
                    }
                }
                val currentCode = BuildConfig.VERSION_CODE
                val remoteName = tag.removePrefix("v")
                val isNewer = if (remoteCode > 0) {
                    remoteCode > currentCode
                } else {
                    remoteName != BuildConfig.VERSION_NAME
                }
                UpdateCheckResult.Success(
                    UpdateInfo(
                        latestVersionName = remoteName,
                        latestVersionCode = remoteCode,
                        downloadUrl = apkUrl,
                        releasePageUrl = htmlUrl,
                        isUpdateAvailable = isNewer,
                        releaseNotes = notes
                    )
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Network error", fallbackPage)
        }
    }

    suspend fun downloadAndInstallApk(
        downloadUrl: String,
        token: String = "",
        onProgress: (Int) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val reqBuilder = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "Money-Android-Updater")
                .header("Accept", if (token.isNotBlank()) "application/octet-stream" else "*/*")
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${token.trim()}")
            }

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "Money-latest.apk")

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) error("Download HTTP ${resp.code}")
                val body = resp.body ?: error("Empty APK body")
                val total = body.contentLength()
                var readTotal = 0L
                val buf = ByteArray(8192)
                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        var n = input.read(buf)
                        while (n >= 0) {
                            output.write(buf, 0, n)
                            readTotal += n
                            if (total > 0L) {
                                onProgress(((readTotal * 100L) / total).toInt().coerceIn(0, 100))
                            }
                            n = input.read(buf)
                        }
                        output.flush()
                    }
                }
            }

            if (!apkFile.exists() || apkFile.length() < 100_000L) {
                runCatching { apkFile.delete() }
                error("Downloaded file is invalid or incomplete")
            }

            withContext(Dispatchers.Main) {
                launchInstaller(apkFile)
            }
        }
    }

    private fun launchInstaller(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(installIntent)
    }

    fun openUrlInBrowser(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun parseBuildCode(tag: String): Int {
        // Expects e.g. v1.0.12 or v1.2.3 -> extracts last numeric segment if format v1.0.<runNumber>
        val parts = tag.removePrefix("v").split(".")
        return parts.lastOrNull()?.toIntOrNull() ?: 0
    }
}
