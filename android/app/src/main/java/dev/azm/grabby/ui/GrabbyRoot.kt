package dev.azm.grabby.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.azm.grabby.data.AudioPlayer
import dev.azm.grabby.data.DownloadRepository
import dev.azm.grabby.data.Errors
import dev.azm.grabby.data.YtDlpEngine
import dev.azm.grabby.model.JobState
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.model.MediaInfo
import dev.azm.grabby.model.Mode
import dev.azm.grabby.ui.components.*
import dev.azm.grabby.ui.screens.*
import dev.azm.grabby.ui.theme.G
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Screen { ONBOARDING, HOME, SEARCH, DOWNLOADS, LIBRARY, PLAYER, SETTINGS }

@Composable
fun GrabbyRoot(
    repo: DownloadRepository,
    player: AudioPlayer,
    ytdlpVersion: String?,
    updatingEngine: Boolean,
    engineMessage: String?,
    onUpdateEngine: () -> Unit,
    sharedUrl: String?,
    onReadClipboard: () -> String?,
    onPickCookies: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenMedia: (LibraryItem) -> Unit,
    onShare: (String) -> Unit,
    onPlay: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val prefs = repo.prefs

    var screen by rememberSaveable {
        mutableStateOf(if (prefs.onboarded) Screen.HOME else Screen.ONBOARDING)
    }
    var url by rememberSaveable { mutableStateOf("") }
    var fetching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<MediaInfo?>(null) }
    var mode by remember { mutableStateOf(Mode.VIDEO) }
    var quality by remember { mutableStateOf(prefs.videoQuality) }
    var libraryVideoTab by rememberSaveable { mutableStateOf(true) }
    var nowPlaying by remember { mutableStateOf<LibraryItem?>(null) }
    val recentSearches = remember { mutableStateListOf<String>() }

    LaunchedEffect(Unit) { repo.refreshLibrary() }

    // A link shared from another app lands straight in the field and fetches.
    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            url = sharedUrl
            screen = Screen.HOME
        }
    }

    fun fetch() {
        val target = url.trim()
        if (target.isBlank() || fetching) return
        fetching = true
        error = null
        scope.launch {
            YtDlpEngine.probe(repo.context(), target, repo.cookies())
                .onSuccess { info ->
                    pending = info
                    mode = if (info.hasVideo) Mode.VIDEO else Mode.AUDIO
                    quality = if (mode == Mode.VIDEO) defaultVideoKey(info, prefs.videoQuality)
                              else prefs.audioBitrate
                    if (recentSearches.none { it == target }) recentSearches.add(0, target)
                }
                .onFailure { error = Errors.human(it.message) }
            fetching = false
        }
    }

    val currentTab = when (screen) {
        Screen.DOWNLOADS -> Tab.DOWNLOADS
        Screen.LIBRARY -> Tab.LIBRARY
        Screen.SETTINGS -> Tab.SETTINGS
        else -> Tab.HOME
    }
    val showTabs = screen in setOf(Screen.HOME, Screen.DOWNLOADS, Screen.LIBRARY, Screen.SETTINGS)

    Box(Modifier.fillMaxSize().background(G.White)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (screen) {
                    Screen.ONBOARDING -> OnboardingScreen {
                        prefs.onboarded = true
                        screen = Screen.HOME
                    }

                    Screen.HOME -> HomeScreen(
                        url = url,
                        onUrlChange = { url = it; error = null },
                        fetching = fetching,
                        error = error,
                        recent = repo.jobs.take(3),
                        onPaste = { onReadClipboard()?.let { url = it; fetch() } },
                        onFetch = ::fetch,
                        onSearch = { screen = Screen.SEARCH },
                        onSeeAll = { screen = Screen.LIBRARY },
                        onOpenRecent = { job ->
                            if (job.state == JobState.COMPLETED && job.mode == Mode.AUDIO) {
                                job.filePath?.let { path ->
                                    nowPlaying = LibraryItem(
                                        uri = path, title = job.title, meta = job.meta,
                                        isAudio = true, sizeBytes = 0,
                                    )
                                    onPlay(path)
                                    screen = Screen.PLAYER
                                }
                            } else screen = Screen.DOWNLOADS
                        },
                    )

                    Screen.SEARCH -> SearchScreen(
                        recentSearches = recentSearches,
                        onBack = { screen = Screen.HOME },
                        onOpenSource = onOpenUrl,
                        onPickRecent = { url = it; screen = Screen.HOME; fetch() },
                        onClearRecent = { recentSearches.remove(it) },
                    )

                    Screen.DOWNLOADS -> DownloadsScreen(
                        jobs = repo.jobs,
                        onCancel = { repo.cancel(it.id) },
                        onRetry = { repo.retry(it.id) },
                        onRemove = { repo.remove(it.id) },
                    )

                    Screen.LIBRARY -> LibraryScreen(
                        items = repo.library,
                        videoTab = libraryVideoTab,
                        onTab = { libraryVideoTab = it },
                        onOpen = { item ->
                            if (item.isAudio) {
                                nowPlaying = item
                                onPlay(item.uri)
                                screen = Screen.PLAYER
                            } else onOpenMedia(item)
                        },
                    )

                    Screen.PLAYER -> PlayerScreen(
                        player = player,
                        title = nowPlaying?.title ?: "Nothing playing",
                        meta = nowPlaying?.meta ?: "",
                        onBack = { screen = Screen.LIBRARY },
                        onShare = { nowPlaying?.let { onShare(it.uri) } },
                    )

                    Screen.SETTINGS -> SettingsScreen(
                        prefs = prefs,
                        storageUsed = repo.storageUsed,
                        fileCount = repo.library.size,
                        saveLocation = repo.downloadDir.absolutePath,
                        ytdlpVersion = ytdlpVersion,
                        updatingEngine = updatingEngine,
                        engineMessage = engineMessage,
                        onPickCookies = onPickCookies,
                        onUpdateEngine = onUpdateEngine,
                    )
                }
            }

            if (showTabs) {
                TabBar(currentTab, repo.activeCount) { tab ->
                    screen = when (tab) {
                        Tab.HOME -> Screen.HOME
                        Tab.DOWNLOADS -> Screen.DOWNLOADS
                        Tab.LIBRARY -> Screen.LIBRARY
                        Tab.SETTINGS -> Screen.SETTINGS
                    }
                }
            }
        }

        val toast = repo.toast.value
        if (toast.isNotBlank()) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = if (showTabs) 82.dp else 24.dp),
            ) {
                GrabbyToast(toast) { repo.clearToast(); screen = Screen.LIBRARY }
            }
            LaunchedEffect(toast) { delay(4000); repo.clearToast() }
        }
    }

    pending?.let { info ->
        FormatSheet(
            info = info,
            mode = mode,
            selectedKey = quality,
            onMode = { next ->
                mode = next
                quality = if (next == Mode.VIDEO) defaultVideoKey(info, prefs.videoQuality)
                          else prefs.audioBitrate
            },
            onSelect = { quality = it },
            onDownload = {
                repo.enqueue(info, mode, quality, qualityLabel(info, mode, quality))
                pending = null
                url = ""
                screen = Screen.DOWNLOADS
            },
            onDismiss = { pending = null },
        )
    }
}

/** Falls back to the closest tier when the preferred quality is not on offer. */
private fun defaultVideoKey(info: MediaInfo, preferred: String): String {
    if (preferred == "Best available") return "best"
    val wanted = preferred.removeSuffix("p").toIntOrNull() ?: return "best"
    val match = info.tiers.firstOrNull { it.shortSide == wanted }
        ?: info.tiers.firstOrNull { it.shortSide <= wanted }
    return match?.key ?: "best"
}

/** Turns a selector key back into something worth showing in the queue. */
private fun qualityLabel(info: MediaInfo, mode: Mode, key: String): String = when {
    mode == Mode.AUDIO -> "$key kbps"
    key == "best" -> "best"
    else -> info.tiers.firstOrNull { it.key == key }?.label
        ?: (key.removePrefix("h") + "p")
}
