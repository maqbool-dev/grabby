package dev.azm.grabby

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.azm.grabby.data.MediaLibrary
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.ui.GrabbyRoot
import dev.azm.grabby.ui.theme.GrabbyTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private var sharedUrl by mutableStateOf<String?>(null)

    private val pickCookies = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let { importCookies(it) } }

    private val askNotifications = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Declined only costs the progress notification. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as GrabbyApp
        sharedUrl = urlFromIntent(intent)
        requestNotificationsIfNeeded()

        setContent {
            GrabbyTheme {
                GrabbyRoot(
                    repo = app.repository,
                    player = app.audioPlayer,
                    ytdlpVersion = app.ytdlpVersion,
                    updatingEngine = app.updatingEngine,
                    engineMessage = app.engineMessage,
                    onUpdateEngine = { app.refreshEngine(force = true) },
                    sharedUrl = sharedUrl,
                    onReadClipboard = ::clipboardText,
                    onPickCookies = { pickCookies.launch(arrayOf("text/*", "application/octet-stream")) },
                    onOpenUrl = ::openExternally,
                    onOpenMedia = ::openMedia,
                    onShare = ::shareFile,
                    onPlay = { app.audioPlayer.open(this, it) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        urlFromIntent(intent)?.let { sharedUrl = it }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) (application as GrabbyApp).audioPlayer.release()
    }

    private fun urlFromIntent(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return intent.getStringExtra(Intent.EXTRA_TEXT)
            ?.split(Regex("\\s+"))
            ?.firstOrNull { it.startsWith("http", ignoreCase = true) }
    }

    private fun clipboardText(): String? {
        val clip = getSystemService(ClipboardManager::class.java) ?: return null
        return clip.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    /** Copies the picked cookies.txt into app storage so yt-dlp can read a real path. */
    private fun importCookies(uri: Uri) {
        runCatching {
            val target = File(filesDir, "cookies.txt")
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
            (application as GrabbyApp).prefs.cookiesPath = target.absolutePath
        }
    }

    private fun openExternally(target: String) {
        runCatching {
            val uri = if (target.startsWith("http")) Uri.parse(target) else uriFor(target)
            startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        }
    }

    /**
     * ACTION_VIEW with no MIME type leaves Android guessing, which is what
     * produced "We can't open this file type" even for an ordinary MP4.
     */
    private fun openMedia(item: LibraryItem) {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uriFor(item.uri), item.mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            )
        }.onFailure {
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uriFor(item.uri), "video/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    "Open with",
                )
            )
        }
    }

    private fun uriFor(target: String): Uri =
        if (target.startsWith("content://")) Uri.parse(target) else fileUri(File(target))

    private fun shareFile(target: String) {
        runCatching {
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = MediaLibrary.mimeFor(target)
                        putExtra(Intent.EXTRA_STREAM, uriFor(target))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    "Share file",
                )
            )
        }
    }

    private fun fileUri(file: File): Uri =
        FileProvider.getUriForFile(this, "$packageName.files", file)

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
        if (granted != PackageManager.PERMISSION_GRANTED) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
