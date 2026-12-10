package com.anon.privacy.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.anon.privacy.BuildConfig
import com.anon.privacy.data.PendingAppUpdate
import com.anon.privacy.data.SessionRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The newest published GitHub release that can be downloaded as an APK. */
data class LatestRelease(
    val tag: String,
    val versionLabel: String,
    val apkUrl: String,
    val assetName: String,
    val publishedAt: String? = null,
)

/** A pending update plus the version currently installed. */
data class AvailableUpdate(
    val latest: LatestRelease,
    val currentVersionName: String,
    val currentVersionCode: Long,
)

/**
 * Daily GitHub-release update checks.
 *
 * A successful login calls [checkOnLogin]. It normally contacts GitHub at most
 * once every 24 hours. If the user declines an available update, that update is
 * kept as pending and offered again on the next login without flooding GitHub.
 */
@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: SessionRepository,
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun checkOnLogin(): AvailableUpdate? = withContext(Dispatchers.IO) {
        try {
            val pending = session.getPendingAppUpdate()
            if (pending != null) {
                val pendingRelease = pending.toLatestRelease()
                if (isNewerThanCurrent(pendingRelease)) {
                    return@withContext availableUpdate(pendingRelease)
                }
                session.clearPendingAppUpdate()
            }

            val now = System.currentTimeMillis()
            val lastCheck = session.getLastUpdateCheckAt()
            if (lastCheck > 0L && now - lastCheck < CHECK_INTERVAL_MS) {
                return@withContext null
            }

            val latest = fetchLatestRelease()
            session.setLastUpdateCheckAt(now)

            if (latest == null || !isNewerThanCurrent(latest)) {
                session.clearPendingAppUpdate()
                return@withContext null
            }

            session.setPendingAppUpdate(latest.toPendingAppUpdate())
            availableUpdate(latest)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A failed check is silent and does not advance the daily timer, so
            // it will be retried on a later login.
            null
        }
    }

    suspend fun downloadUpdate(update: AvailableUpdate): File = withContext(Dispatchers.IO) {
        val release = update.latest
        if (release.apkUrl.isBlank()) {
            throw IOException("No APK download URL was provided by the latest release")
        }

        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeLabel = release.versionLabel
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "latest" }
        val target = File(dir, "anon-update-$safeLabel.apk")
        val temp = File(dir, "anon-update-$safeLabel.tmp")

        try {
            val request = Request.Builder()
                .url(release.apkUrl)
                .header("User-Agent", "AnonPrivacy-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Update download failed (${response.code})")
                }
                val body = response.body ?: throw IOException("Update download was empty")
                body.byteStream().use { input ->
                    temp.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }

            if (!temp.exists() || temp.length() == 0L) {
                throw IOException("Downloaded update was empty")
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            target
        } catch (e: Exception) {
            if (temp.exists()) temp.delete()
            throw e
        }
    }

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun unknownAppSourcesIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun clearPendingUpdate() {
        session.clearPendingAppUpdate()
    }

    private fun fetchLatestRelease(): LatestRelease? {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AnonPrivacy-Android")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GitHub release check failed (${response.code})")
            }

            val json = JSONObject(response.body?.string().orEmpty())
            val tag = json.optString("tag_name")
            val name = json.optString("name")
            val assets = json.optJSONArray("assets") ?: return null

            var selected: JSONObject? = null
            var selectedName = ""
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name")
                val lowerName = assetName.lowercase(Locale.ROOT)
                if (!lowerName.endsWith(".apk")) continue

                val preferred = if (BuildConfig.DEBUG) {
                    "debug" in lowerName
                } else {
                    "debug" !in lowerName
                }
                if (preferred) {
                    selected = asset
                    selectedName = assetName
                    break
                }
                if (selected == null) {
                    selected = asset
                    selectedName = assetName
                }
            }

            val asset = selected ?: return null
            val apkUrl = asset.optString("browser_download_url")
            if (apkUrl.isBlank()) return null

            val versionLabel = extractSemverLabel(tag)
                ?: extractSemverLabel(name)
                ?: tag.ifBlank { name }.removePrefix("v")

            return LatestRelease(
                tag = tag.ifBlank { name },
                versionLabel = versionLabel.ifBlank { tag },
                apkUrl = apkUrl,
                assetName = selectedName,
                publishedAt = json.optString("published_at").takeIf { it.isNotBlank() },
            )
        }
    }

    private fun availableUpdate(latest: LatestRelease): AvailableUpdate =
        AvailableUpdate(
            latest = latest,
            currentVersionName = BuildConfig.VERSION_NAME ?: "unknown",
            currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
        )

    private fun isNewerThanCurrent(release: LatestRelease): Boolean {
        val currentSha = BuildConfig.GIT_SHA.trim().lowercase(Locale.ROOT)
        val tagSha = extractTagSha(release.tag)
        if (tagSha != null) {
            return currentSha.length >= 7 && !currentSha.startsWith(tagSha)
        }

        val latestSemver = parseSemver(release.versionLabel) ?: parseSemver(release.tag)
        val currentSemver = parseSemver(BuildConfig.VERSION_NAME.orEmpty())
        if (latestSemver != null && currentSemver != null) {
            val comparison = compareSemver(latestSemver, currentSemver)
            if (comparison != 0) return comparison > 0

            val latestBuild = extractBuildNumber(release.tag)
            return latestBuild != null && latestBuild > BuildConfig.VERSION_CODE
        }

        return false
    }

    private fun extractTagSha(tag: String): String? =
        tag.split(Regex("[^A-Za-z0-9]+"))
            .filter { segment ->
                segment.length in 7..40 && segment.all { char ->
                    char in '0'..'9' || char in 'a'..'f' || char in 'A'..'F'
                }
            }
            .lastOrNull()
            ?.lowercase(Locale.ROOT)

    private fun parseSemver(value: String): Triple<Int, Int, Int>? {
        val match = SEMVER_REGEX.find(value) ?: return null
        return Triple(
            match.groupValues[1].toIntOrNull() ?: return null,
            match.groupValues[2].toIntOrNull() ?: return null,
            match.groupValues[3].toIntOrNull() ?: return null,
        )
    }

    private fun extractSemverLabel(value: String): String? =
        parseSemver(value)?.let { "${it.first}.${it.second}.${it.third}" }

    private fun compareSemver(
        left: Triple<Int, Int, Int>,
        right: Triple<Int, Int, Int>,
    ): Int {
        val first = left.first.compareTo(right.first)
        if (first != 0) return first
        val second = left.second.compareTo(right.second)
        if (second != 0) return second
        return left.third.compareTo(right.third)
    }

    private fun extractBuildNumber(tag: String): Int? {
        val afterPlus = tag.substringAfter('+', missingDelimiterValue = "")
        return afterPlus.takeWhile { it.isDigit() }.toIntOrNull()
    }

    private fun PendingAppUpdate.toLatestRelease(): LatestRelease =
        LatestRelease(
            tag = tag,
            versionLabel = versionLabel,
            apkUrl = apkUrl,
            assetName = assetName,
            publishedAt = publishedAt,
        )

    private fun LatestRelease.toPendingAppUpdate(): PendingAppUpdate =
        PendingAppUpdate(
            tag = tag,
            versionLabel = versionLabel,
            apkUrl = apkUrl,
            assetName = assetName,
            publishedAt = publishedAt,
        )

    private companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/nails808/anon-app/releases/latest"
        const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
        val SEMVER_REGEX = Regex("""(\d+)\.(\d+)\.(\d+)""")
    }
}
