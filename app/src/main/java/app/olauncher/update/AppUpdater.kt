package app.olauncher.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.edit
import app.olauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Self-updates from this fork's GitHub releases. CI replaces the `latest` pre-release on every
 * push to main and targets it at the pushed commit; a build whose commit differs from that one is
 * out of date and asks to be replaced.
 *
 * A launcher never locks itself while an update is pending: GitHub being down or an install
 * failing would leave the phone with no home screen. It asks again every time the home screen
 * comes back instead.
 *
 * The repo must be public: a phone has no GitHub login, and a private repo answers 404.
 */
object AppUpdater {
    private const val TAG = "AppUpdater"
    private const val PREFS = "app_update"
    private const val CHECK_INTERVAL_MS = 30 * 60 * 1000L
    private val FULL_SHA = Regex("^[0-9a-f]{40}$")

    /** Baked in by CI on main builds. Empty means a local or branch build: never asks. */
    val currentCommit: String get() = BuildConfig.UPDATE_COMMIT
    val enabled: Boolean get() = currentCommit.isNotBlank() && BuildConfig.UPDATE_REPO.isNotBlank()

    private val releaseApi: String
        get() = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/tags/latest"

    /** True when the last check could not reach GitHub. */
    @Volatile
    var lastCheckFailed = false
        private set

    data class Release(val commit: String, val apkUrl: String, val apkSize: Long)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The update this device still owes, kept across launches so going offline does not skip it. */
    fun pending(context: Context): Release? {
        if (!enabled) return null
        val p = prefs(context)
        val commit = p.getString("commit", null) ?: return null
        val url = p.getString("url", null) ?: return null
        if (commit == currentCommit) {
            clearPending(context)
            return null
        }
        return Release(commit, url, p.getLong("size", -1L))
    }

    private fun savePending(context: Context, release: Release) = prefs(context).edit {
        putString("commit", release.commit)
        putString("url", release.apkUrl)
        putLong("size", release.apkSize)
    }

    private fun clearPending(context: Context) = prefs(context).edit {
        remove("commit"); remove("url"); remove("size")
    }

    /** True when the last GitHub check is recent enough to skip asking again. */
    fun checkedRecently(context: Context): Boolean =
        System.currentTimeMillis() - prefs(context).getLong("checked_at", 0L) < CHECK_INTERVAL_MS

    /**
     * Asks GitHub for the `latest` release. Returns the pending release when this build is out of
     * date (including one remembered from an earlier check while GitHub is unreachable), null
     * when it is current. [force] ignores the 30-minute throttle.
     */
    suspend fun check(context: Context, force: Boolean = false): Release? {
        if (!enabled) return null
        if (!force && checkedRecently(context)) {
            lastCheckFailed = false
            return pending(context)
        }
        val latest = fetchLatest()
        lastCheckFailed = latest == null
        if (latest == null) return pending(context)
        prefs(context).edit { putLong("checked_at", System.currentTimeMillis()) }
        return if (latest.commit == currentCommit) {
            clearPending(context)
            null
        } else {
            savePending(context, latest)
            latest
        }
    }

    private suspend fun fetchLatest(): Release? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(releaseApi).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "olauncher-updater")
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    Log.w(TAG, "Release check answered ${conn.responseCode}")
                    return@withContext null
                }
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                // CI creates the release with --target <full sha>. A branch name would never
                // equal a commit and would ask for an update on every launch.
                val commit = json.optString("target_commitish")
                if (!FULL_SHA.matches(commit)) {
                    Log.w(TAG, "Release target is not a commit: $commit")
                    return@withContext null
                }
                val assets = json.getJSONArray("assets")
                val apk = (0 until assets.length())
                    .map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name") == "olauncher.apk" }
                    ?: (0 until assets.length()).map { assets.getJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk") }
                    ?: return@withContext null
                val url = apk.getString("browser_download_url")
                // Only this repository's own release files, over HTTPS
                if (!url.startsWith("https://github.com/${BuildConfig.UPDATE_REPO}/releases/download/")) {
                    Log.w(TAG, "Release asset is not from this repository: $url")
                    return@withContext null
                }
                Release(commit, url, apk.optLong("size", -1L))
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Release check failed: ${e.message}")
            null
        }
    }

    /** Whether Android lets this app open the package installer (Android 8+ asks per app). */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /**
     * Downloads the APK into app storage (not the cache, which the launcher clears every few
     * hours). A dropped download resumes from where it stopped with an HTTP Range request.
     */
    suspend fun download(context: Context, release: Release, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "update").apply { mkdirs() }
            val target = File(dir, "${release.commit}.apk")
            if (target.exists() && (release.apkSize <= 0 || target.length() == release.apkSize)) {
                onProgress(1f)
                return@withContext target
            }
            val partName = "${release.commit}.apk.part"
            dir.listFiles()?.forEach { if (it.name != partName) it.delete() }
            val part = File(dir, partName)
            val already = if (part.exists()) part.length() else 0L
            val conn = URL(release.apkUrl).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", "olauncher-updater")
            if (already > 0) conn.setRequestProperty("Range", "bytes=$already-")
            try {
                val code = conn.responseCode
                val resumed = code == HttpURLConnection.HTTP_PARTIAL
                if (code != HttpURLConnection.HTTP_OK && !resumed) error("HTTP $code")
                val offset = if (resumed) already else 0L
                val total = if (release.apkSize > 0) release.apkSize else offset + conn.contentLengthLong
                var done = offset
                conn.inputStream.use { input ->
                    FileOutputStream(part, resumed).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if (total > 0 && done != total) error("Incomplete download: $done of $total bytes")
                if (!part.renameTo(target)) error("Could not move the download into place")
                target
            } finally {
                conn.disconnect()
            }
        }

    private fun certDigests(signatures: Array<Signature>?): Set<String> =
        signatures.orEmpty().map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()

    @Suppress("DEPRECATION")
    private fun signerDigests(context: Context, archive: File?): Set<String> {
        val pm = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = if (archive == null)
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            else pm.getPackageArchiveInfo(archive.path, PackageManager.GET_SIGNING_CERTIFICATES)
            val si = info?.signingInfo ?: return emptySet()
            certDigests(if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory)
        } else {
            val info = if (archive == null)
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            else pm.getPackageArchiveInfo(archive.path, PackageManager.GET_SIGNATURES)
            certDigests(info?.signatures)
        }
    }

    /**
     * True when [apk] is this app, signed with a key this installed copy was signed with. Android
     * refuses a mismatched update anyway; checking first means a wrong or tampered file is
     * deleted and never reaches the installer.
     */
    fun isSignedLikeThisApp(context: Context, apk: File): Boolean = try {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apk.path, 0)
        val mine = signerDigests(context, null)
        val theirs = signerDigests(context, apk)
        archive?.packageName == context.packageName && mine.isNotEmpty() && theirs.isNotEmpty() && theirs.any { it in mine }
    } catch (e: Exception) {
        Log.w(TAG, "Signature check failed: ${e.message}")
        false
    }

    /** Hands the APK to the system installer, which replaces this app in place (same key). */
    fun install(context: Context, apk: File) {
        if (!isSignedLikeThisApp(context, apk)) {
            apk.delete()
            error("The downloaded file is not signed by this launcher's key")
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
