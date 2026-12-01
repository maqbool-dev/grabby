package dev.azm.grabby.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.azm.grabby.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** One Android release on GitHub, already matched to this phone's CPU. */
data class AppRelease(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkBytes: Long,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class NeedsPermission(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val done: Long, val total: Long) : UpdateState
    data class Installing(val release: AppRelease) : UpdateState
    data class Failed(val message: String, val release: AppRelease?) : UpdateState
}

/**
 * Updates the app itself from GitHub Releases.
 *
 * The repository's releases also carry the macOS app, so GitHub's "latest
 * release" can easily be a DMG; Android releases are tagged `android-v<version>`
 * and only those are considered.
 */
class Updates(private val context: Context, private val prefs: Prefs) {

    companion object {
        const val REPO = "maqbool-dev/grabby"
        const val TAG_PREFIX = "android-v"
        const val ACTION_INSTALL_STATUS = "dev.azm.grabby.INSTALL_STATUS"

        /** Release asset suffix per ABI, as android/release.sh names them. */
        private val ABI_ASSET = mapOf("arm64-v8a" to "arm64", "armeabi-v7a" to "armv7", "x86_64" to "x86_64")

        fun parse(version: String): List<Int> =
            version.trim().removePrefix("v").split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

        fun newer(candidate: String, installed: String): Boolean {
            val a = parse(candidate); val b = parse(installed)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var state: UpdateState by mutableStateOf(UpdateState.Idle)
        private set

    val installedVersion: String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "?"

    private val installedCode: Long =
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        }.getOrDefault(0L)

    /** The Home card shows unless this exact version was dismissed. */
    val showOnHome: Boolean get() {
        val release = when (val s = state) {
            is UpdateState.Available -> s.release
            is UpdateState.NeedsPermission -> s.release
            is UpdateState.Downloading -> s.release
            is UpdateState.Installing -> s.release
            is UpdateState.Failed -> s.release
            else -> null
        } ?: return false
        return release.version != prefs.dismissedUpdate || state !is UpdateState.Available
    }

    fun dismiss() {
        (state as? UpdateState.Available)?.let { prefs.dismissedUpdate = it.release.version }
    }

    /** At most once a day on its own; [force] for the Settings row. */
    fun check(force: Boolean) {
        if (state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing) return
        val aDay = 24 * 60 * 60 * 1000L
        if (!force && System.currentTimeMillis() - prefs.lastAppCheck < aDay) return

        state = UpdateState.Checking
        scope.launch {
            state = runCatching { latest() }.fold(
                onSuccess = { release ->
                    prefs.lastAppCheck = System.currentTimeMillis()
                    if (release == null) UpdateState.UpToDate else UpdateState.Available(release)
                },
                onFailure = { UpdateState.Failed("Couldn't reach GitHub — check your connection.", null) },
            )
        }
    }

    private fun latest(): AppRelease? {
        val body = get("https://api.github.com/repos/$REPO/releases?per_page=30")
        val releases = JSONArray(body)
        var best: Pair<String, org.json.JSONObject>? = null
        for (i in 0 until releases.length()) {
            val r = releases.getJSONObject(i)
            if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
            val tag = r.optString("tag_name")
            if (!tag.startsWith(TAG_PREFIX)) continue
            val version = tag.removePrefix(TAG_PREFIX)
            if (best == null || newer(version, best.first)) best = version to r
        }
        val (version, release) = best ?: return null
        if (!newer(version, installedVersion)) return null

        // Pick the build for this CPU, falling back to the universal APK.
        val assets = release.getJSONArray("assets")
        val wanted = Build.SUPPORTED_ABIS.mapNotNull { ABI_ASSET[it] } + "universal"
        for (suffix in wanted) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith("-$suffix.apk")) {
                    return AppRelease(
                        version = version,
                        notes = release.optString("body").trim(),
                        apkUrl = a.getString("browser_download_url"),
                        apkBytes = a.optLong("size"),
                    )
                }
            }
        }
        return null
    }

    private fun get(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Grabby/$installedVersion")
        }
        if (connection.responseCode != 200) {
            throw IllegalStateException("GitHub answered ${connection.responseCode}")
        }
        return connection.inputStream.bufferedReader().use { it.readText() }
    }

    /** Download, verify, then hand to the system installer. */
    fun start() {
        val release = when (val s = state) {
            is UpdateState.Available -> s.release
            is UpdateState.NeedsPermission -> s.release
            is UpdateState.Failed -> s.release
            else -> null
        } ?: return

        // Sideloaded apps need "Install unknown apps" granted once.
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            state = UpdateState.NeedsPermission(release)
            return
        }

        state = UpdateState.Downloading(release, 0, release.apkBytes)
        scope.launch {
            runCatching {
                val apk = download(release)
                verify(apk)
                state = UpdateState.Installing(release)
                withContext(Dispatchers.Main) { install(apk) }
            }.onFailure {
                state = UpdateState.Failed(it.message ?: "Update failed.", release)
            }
        }
    }

    /** Called when the user returns from the permission screen. */
    fun resumeAfterPermission() {
        val s = state as? UpdateState.NeedsPermission ?: return
        if (Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()) {
            state = UpdateState.Available(s.release)
            start()
        }
    }

    private fun download(release: AppRelease): File {
        val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val target = File(dir, "grabby-${release.version}.apk")
        val connection = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Grabby/$installedVersion")
        }
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkBytes
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                var lastReport = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    done += n
                    if (done - lastReport > 512 * 1024) {
                        lastReport = done
                        state = UpdateState.Downloading(release, done, total)
                    }
                }
                if (total > 0 && done != total) throw IllegalStateException("Download was cut short — try again.")
            }
        }
        return target
    }

    /**
     * Android refuses an update signed with a different key on its own; this
     * catches the cheaper mistakes first — a wrong file, or not actually newer.
     */
    private fun verify(apk: File) {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
            ?: throw IllegalStateException("The download isn't a valid app package.")
        if (info.packageName != context.packageName) {
            throw IllegalStateException("The download isn't Grabby.")
        }
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        if (code <= installedCode) throw IllegalStateException("That release isn't newer than this one.")
    }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // Android 12+: once Grabby has installed itself, later updates may go
            // through without a prompt. The system decides; it asks when it must.
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("grabby.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val status = Intent(context, MainActivity::class.java)
                .setAction(ACTION_INSTALL_STATUS)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getActivity(context, sessionId, status, flags).intentSender)
        }
    }

    /** The installer reports back through MainActivity; this interprets it. */
    fun onInstallStatus(intent: Intent, launch: (Intent) -> Unit) {
        val release = (state as? UpdateState.Installing)?.release
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                (intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))?.let(launch)
            }
            PackageInstaller.STATUS_SUCCESS -> state = UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                state = release?.let { UpdateState.Available(it) } ?: UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                state = UpdateState.Failed(
                    "Android refused the update: it's signed differently from this copy. " +
                        "Uninstall Grabby and install the new version by hand.", release,
                )
            else -> state = UpdateState.Failed(
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed.", release,
            )
        }
    }
}
