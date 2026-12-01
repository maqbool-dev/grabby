package dev.azm.grabby.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import dev.azm.grabby.data.DownloadRepository
import dev.azm.grabby.data.Errors
import dev.azm.grabby.model.JobState
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.model.MediaInfo
import dev.azm.grabby.model.Mode
import dev.azm.grabby.ui.components.FloatingNav
import dev.azm.grabby.ui.components.GrainOverlay
import dev.azm.grabby.ui.components.SavedToast
import dev.azm.grabby.ui.components.Tab
import dev.azm.grabby.ui.screens.*
import dev.azm.grabby.ui.theme.D
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GrabbyRoot(
    repo: DownloadRepository,
    ytdlpVersion: String?,
    updatingEngine: Boolean,
    engineMessage: String?,
    onUpdateEngine: () -> Unit,
    sharedUrl: String?,
    onSharedConsumed: () -> Unit,
    onReadClipboard: () -> String?,
    onPickCookies: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenMedia: (LibraryItem) -> Unit,
    updates: dev.azm.grabby.data.Updates,
    onAllowInstalls: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val prefs = repo.prefs
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var grab by remember { mutableStateOf<Pair<MediaInfo, Mode>?>(null) }
    var url by rememberSaveable { mutableStateOf("") }
    var probing by remember { mutableStateOf(false) }
    var probeError by remember { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { repo.refreshLibrary() }

    fun fetch(target: String) {
        val link = target.trim()
        if (link.isBlank() || probing) return
        focus.clearFocus()
        keyboard?.hide()
        probing = true
        probeError = null
        scope.launch {
            repo.probe(link)
                .onSuccess { grab = it to (if (it.hasVideo) Mode.VIDEO else Mode.AUDIO); url = "" }
                .onFailure { probeError = Errors.human(it.message) }
            probing = false
        }
    }

    // A link shared from another app goes straight to the format picker.
    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            tab = Tab.HOME
            url = sharedUrl
            onSharedConsumed()
            fetch(sharedUrl)
        }
    }

    BackHandler(enabled = grab != null || tab != Tab.HOME) {
        if (grab != null) grab = null else tab = Tab.HOME
    }

    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 66dp bar + 16dp margin + a little air, so the last row clears the pill.
    val bottomPadding = navInset + 106.dp

    Box(Modifier.fillMaxSize().background(D.Ground)) {
        when (tab) {
            Tab.HOME -> HomeScreen(
                clip = repo.clip.takeIf { prefs.watchClipboard },
                url = url,
                onUrlChange = { url = it; probeError = null },
                probing = probing,
                probeError = probeError,
                onPaste = { onReadClipboard()?.let { url = it; fetch(it) } },
                onSubmit = { fetch(url) },
                active = repo.jobs.filter { it.state == JobState.RUNNING } +
                    repo.jobs.filter { it.state == JobState.PAUSED } +
                    repo.jobs.filter { it.state == JobState.QUEUED },
                activeCount = repo.badgeCount,
                onPause = { repo.pause(it.id) },
                onResume = { repo.resume(it.id) },
                recent = repo.library.take(8),
                onGrabClip = { mode -> repo.clip?.info?.let { grab = it to mode } },
                onDismissClip = repo::dismissClip,
                onSearch = { searchOpen = true; tab = Tab.LIBRARY },
                onOpenDownloads = { tab = Tab.DOWNLOADS },
                onOpenLibrary = { tab = Tab.LIBRARY },
                onOpenItem = onOpenMedia,
                bottomPadding = bottomPadding,
                banner = { if (updates.showOnHome) UpdateCard(updates, onAllowInstalls) },
            )

            Tab.DOWNLOADS -> DownloadsScreen(
                jobs = repo.jobs,
                throughput = repo.throughput,
                onPause = { repo.pause(it.id) },
                onResume = { repo.resume(it.id) },
                onPauseAll = repo::pauseAll,
                onResumeAll = repo::resumeAll,
                onRetry = { repo.retry(it.id) },
                onRemove = { repo.remove(it.id) },
                bottomPadding = bottomPadding,
            )

            Tab.LIBRARY -> LibraryScreen(
                items = repo.library,
                searchOpen = searchOpen,
                onSearchOpen = { searchOpen = it },
                onOpen = onOpenMedia,
                bottomPadding = bottomPadding,
            )

            Tab.SETTINGS -> SettingsScreen(
                prefs = prefs,
                ytdlpVersion = ytdlpVersion,
                updatingEngine = updatingEngine,
                engineMessage = engineMessage,
                onParallelChanged = repo::pump,
                onPickCookies = onPickCookies,
                onUpdateEngine = onUpdateEngine,
                updates = updates,
                onAllowInstalls = onAllowInstalls,
                bottomPadding = bottomPadding,
            )
        }

        if (grab == null) {
            FloatingNav(
                current = tab,
                badge = repo.badgeCount,
                onSelect = { tab = it; if (it != Tab.LIBRARY) searchOpen = false },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            )
        }

        val toast = repo.toast
        if (toast.isNotBlank() && grab == null) {
            SavedToast(
                toast,
                onView = { repo.clearToast(); tab = Tab.LIBRARY },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 94.dp),
            )
            LaunchedEffect(toast) { delay(4000); repo.clearToast() }
        }

        grab?.let { (info, mode) ->
            GrabScreen(
                info = info,
                initialMode = mode,
                prefs = prefs,
                onClose = { grab = null },
                onOpenOriginal = { onOpenUrl(info.url) },
                onDownload = { m, quality, label, audio, kbps ->
                    repo.enqueue(info, m, quality, label, audio, kbps)
                    if (repo.clip?.url == info.url) repo.dismissClip()
                    grab = null
                    tab = Tab.DOWNLOADS
                },
            )
        }

        // The film grain sits over everything, as in the design; it takes no touches.
        GrainOverlay()
    }
}
