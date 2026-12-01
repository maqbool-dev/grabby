package dev.azm.grabby

import android.Manifest
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.textclassifier.TextClassifier
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.azm.grabby.data.MediaLibrary
import dev.azm.grabby.data.Updates
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.ui.GrabbyRoot
import dev.azm.grabby.ui.theme.Accent
import dev.azm.grabby.ui.theme.GrabbyTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private val app get() = application as GrabbyApp
    private var sharedUrl by mutableStateOf<String?>(null)

    private val pickCookies = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let { importCookies(it) } }

    private val askNotifications = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Declined only costs the progress notification. */ }

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { checkClipboard() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        sharedUrl = urlFrom(intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT))
        requestNotificationsIfNeeded()

        setContent {
            GrabbyTheme(accent = Accent.of(app.prefs.accent).color) {
                GrabbyRoot(
                    repo = app.repository,
                    ytdlpVersion = app.ytdlpVersion,
                    updatingEngine = app.updatingEngine,
                    engineMessage = app.engineMessage,
                    onUpdateEngine = { app.refreshEngine(force = true) },
                    sharedUrl = sharedUrl,
                    onSharedConsumed = { sharedUrl = null },
                    onReadClipboard = ::clipboardText,
                    onPickCookies = { pickCookies.launch(arrayOf("text/*", "application/octet-stream")) },
                    onOpenUrl = ::openExternally,
                    onOpenMedia = ::openMedia,
                    updates = app.updates,
                    onAllowInstalls = ::openInstallPermission,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Updates.ACTION_INSTALL_STATUS) {
            app.updates.onInstallStatus(intent) { confirm ->
                runCatching { startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            urlFrom(intent.getStringExtra(Intent.EXTRA_TEXT))?.let { sharedUrl = it }
        }
    }

    override fun onStart() {
        super.onStart()
        getSystemService(ClipboardManager::class.java)?.addPrimaryClipChangedListener(clipListener)
    }

    override fun onStop() {
        super.onStop()
        getSystemService(ClipboardManager::class.java)?.removePrimaryClipChangedListener(clipListener)
    }

    /**
     * Android 10+ only lets an app read the clipboard while it has input focus,
     * so focus — not onResume — is the moment to look.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            checkClipboard()
            // Back from "Install unknown apps": carry on with the update.
            app.updates.resumeAfterPermission()
        }
    }

    /**
     * Watch clipboard. Android 12+ shows a "pasted from your clipboard" notice on
     * every read, so this works hard not to read: an unchanged clip is recognised
     * by its timestamp alone, and on Android 12+ the system's own link classifier
     * rules out clips with no link in them. A new clip that might hold a link is
     * read exactly once.
     */
    private fun checkClipboard() {
        if (!app.prefs.watchClipboard) return
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        val description = clipboard.primaryClipDescription ?: return

        val stamp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) description.timestamp else 0L
        if (stamp != 0L && stamp == app.prefs.lastClipStamp) return

        val notALink = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            description.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE &&
            description.getConfidenceScore(TextClassifier.TYPE_URL) == 0f
        if (notALink || !description.hasMimeType("text/*")) {
            app.prefs.lastClipStamp = stamp
            return
        }

        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() ?: return
        app.prefs.lastClipStamp = stamp
        val link = urlFrom(text) ?: return
        app.repository.offerClip(link, if (stamp != 0L) stamp else System.currentTimeMillis())
    }

    /** Share text is often "Check this out https://…"; keep just the link. */
    private fun urlFrom(text: String?): String? =
        text?.let { Regex("""https?://\S+""").find(it)?.value?.trimEnd('.', ',', ')', ']', '"', '\'') }

    private fun clipboardText(): String? {
        val clip = getSystemService(ClipboardManager::class.java) ?: return null
        val text = clip.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
        return urlFrom(text) ?: text?.takeIf { it.isNotBlank() }
    }

    /** Copies the picked cookies.txt into app storage so yt-dlp can read a real path. */
    private fun importCookies(uri: Uri) {
        runCatching {
            val target = File(filesDir, "cookies.txt")
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
            app.prefs.cookiesPath = target.absolutePath
        }
    }

    private fun openExternally(target: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
        }
    }

    /**
     * ACTION_VIEW with no MIME type leaves Android guessing, which is what
     * produced "We can't open this file type" even for an ordinary MP4.
     */
    private fun openMedia(item: LibraryItem) {
        val uri = uriFor(item.uri)
        val type = item.mimeType.takeUnless { it == "*/*" } ?: MediaLibrary.mimeFor(item.uri)
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, type)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        }.onFailure {
            runCatching {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, if (item.isAudio) "audio/*" else "video/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, "Open with"))
            }
        }
    }

    private fun uriFor(target: String): Uri =
        if (target.startsWith("content://")) Uri.parse(target)
        else FileProvider.getUriForFile(this, "$packageName.files", File(target))

    private fun openInstallPermission() {
        runCatching {
            startActivity(
                Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            )
        }
    }

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
        if (granted != PackageManager.PERMISSION_GRANTED) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
