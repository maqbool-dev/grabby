package dev.azm.grabby.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import dev.azm.grabby.model.AudioFormat
import dev.azm.grabby.model.DownloadJob
import dev.azm.grabby.model.JobState
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.model.MediaInfo
import dev.azm.grabby.model.Mode
import dev.azm.grabby.service.DownloadService
import dev.azm.grabby.ui.theme.Platform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The "Copied just now" card on Home. */
data class ClipCard(
    val url: String,
    val copiedAt: Long,
    val info: MediaInfo? = null,
    val loading: Boolean = true,
    val error: String? = null,
)

/**
 * Owns the download queue and the on-disk library. Application-scoped so a
 * download survives the user leaving the screen it was started from.
 */
class DownloadRepository(private val context: Context, val prefs: Prefs) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val history = History(context)

    val jobs: SnapshotStateList<DownloadJob> = mutableStateListOf()
    val library: SnapshotStateList<LibraryItem> = mutableStateListOf()

    /** Aggregate MB/s, one sample a second; the Downloads sparkline draws the last 16. */
    val throughput: SnapshotStateList<Float> = mutableStateListOf()

    var toast by mutableStateOf("")
    var clip by mutableStateOf<ClipCard?>(null)
        private set

    private val running = ConcurrentHashMap<String, Job>()
    private val lastEmit = ConcurrentHashMap<String, Long>()
    private val infoById = ConcurrentHashMap<String, MediaInfo>()

    /** App-specific storage: writable with no permission. Each job gets its own folder. */
    val downloadDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "Grabby").also { it.mkdirs() }

    private fun workDir(id: String) = File(downloadDir, id)

    private val cookiesFile: File?
        get() = prefs.cookiesPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }

    val badgeCount: Int get() = jobs.count { it.state == JobState.QUEUED || it.state.isActive }
    private val runningCount: Int get() = jobs.count { it.state == JobState.RUNNING }

    init {
        // Sample once a second; cheap, and it is what draws the throughput graph.
        scope.launch {
            while (true) {
                val mbps = jobs.filter { it.state == JobState.RUNNING }
                    .sumOf { it.speedBps } / 1_000_000.0
                withContext(Dispatchers.Main) {
                    throughput.add(mbps.toFloat())
                    while (throughput.size > 16) throughput.removeAt(0)
                }
                delay(1000)
            }
        }
        // Wi-Fi only holds the queue; this is what lets it go again.
        context.getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = pump()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = pump()
            }
        )
    }

    // ------------------------------------------------------------------ probe

    suspend fun probe(url: String): Result<MediaInfo> = YtDlpEngine.probe(context, url, cookiesFile)

    /**
     * Called by the activity when a new link turns up on the clipboard. The card
     * appears at once with the link, then fills in once yt-dlp has read it.
     */
    fun offerClip(url: String, copiedAt: Long) {
        if (clip?.url == url) return
        clip = ClipCard(url, copiedAt)
        scope.launch {
            probe(url)
                .onSuccess { info ->
                    if (clip?.url == url) clip = clip?.copy(info = info, loading = false)
                }
                .onFailure { e ->
                    if (clip?.url != url) return@onFailure
                    val message = Errors.human(e.message)
                    // A link yt-dlp has no extractor for is not worth a card at all.
                    clip = if (message.contains("does not recognise", true)) null
                    else clip?.copy(loading = false, error = message)
                }
        }
    }

    fun dismissClip() { clip = null }

    // ------------------------------------------------------------------ queue

    fun enqueue(info: MediaInfo, mode: Mode, quality: String, label: String, audio: AudioFormat, mp3Kbps: Int): DownloadJob {
        val platform = Platform.from(info.source)
        val expected = when (mode) {
            Mode.VIDEO -> (info.tiers.firstOrNull { it.shortSide.toString() == quality } ?: info.best)
                ?.bytes ?: 0L
            Mode.AUDIO -> when (audio) {
                AudioFormat.M4A -> info.m4a?.bytes ?: 0L
                AudioFormat.OPUS -> info.opus?.bytes ?: 0L
                AudioFormat.MP3 -> info.durationSec * mp3Kbps * 1000L / 8
            }
        }
        val job = DownloadJob(
            id = UUID.randomUUID().toString(),
            url = info.url,
            title = info.title,
            source = platform?.label ?: info.source ?: "Link",
            platform = platform?.code,
            thumbnail = info.thumbnail,
            durationSec = info.durationSec,
            mode = mode,
            quality = if (mode == Mode.AUDIO) mp3Kbps.toString() else quality,
            qualityLabel = label,
            audioFormat = audio,
            expectedBytes = expected,
            statusLine = "Waiting",
        )
        infoById[job.id] = info
        jobs.add(job)
        pump()
        return job
    }

    @Synchronized
    private fun update(id: String, transform: (DownloadJob) -> DownloadJob) {
        val index = jobs.indexOfFirst { it.id == id }
        if (index >= 0) jobs[index] = transform(jobs[index])
        DownloadService.sync(context, runningCount)
    }

    /** Starts queued jobs, oldest first, until the parallel limit is reached. */
    @Synchronized
    fun pump() {
        val queued = jobs.filter { it.state == JobState.QUEUED }
        if (queued.isEmpty()) return

        if (prefs.wifiOnly && !onUnmeteredNetwork()) {
            queued.forEach { q -> update(q.id) { it.copy(statusLine = "Waiting for Wi-Fi") } }
            return
        }
        val free = (prefs.parallel - runningCount).coerceAtLeast(0)
        queued.take(free).forEach { start(it.id) }
        jobs.filter { it.state == JobState.QUEUED }.forEach { q ->
            if (q.statusLine != "Waiting") update(q.id) { it.copy(statusLine = "Waiting") }
        }
    }

    private fun start(id: String) {
        val job = jobs.firstOrNull { it.id == id } ?: return
        val info = infoById[id]
        update(id) { it.copy(state = JobState.RUNNING, statusLine = "Starting…", error = null) }

        val spec = DownloadSpec(
            url = job.url,
            mode = job.mode,
            quality = job.quality,
            portrait = info?.best?.let { it.width in 1 until it.height } ?: false,
            audioFormat = job.audioFormat,
            mp3Kbps = job.quality.toIntOrNull() ?: 320,
            preferMp4 = prefs.preferMp4,
            fileNames = prefs.fileNames,
        )

        val task = scope.launch {
            val result = YtDlpEngine.download(
                context = context,
                spec = spec,
                workDir = workDir(id),
                cookies = cookiesFile,
                processId = id,
                onAttempt = { attempt ->
                    update(id) {
                        it.copy(
                            attempt = attempt,
                            statusLine = if (attempt == 1) "Starting…" else "Retrying — attempt $attempt of 4",
                        )
                    }
                },
                onWaiting = { seconds, next ->
                    update(id) {
                        it.copy(statusLine = "Refused by the server — retrying in ${seconds}s · $next of 4",
                            speedBps = 0.0)
                    }
                },
                onProgress = { p ->
                    // yt-dlp reports many times a second; four redraws a second is plenty.
                    val now = SystemClock.uptimeMillis()
                    if (now - (lastEmit[id] ?: 0L) >= 250 || p.fraction >= 1f) {
                        lastEmit[id] = now
                        update(id) {
                            if (it.state != JobState.RUNNING) it
                            else it.copy(
                                progress = p.fraction,
                                downloadedBytes = p.downloadedBytes,
                                totalBytes = p.totalBytes,
                                speedBps = p.speedBps,
                                etaSec = p.etaSec,
                                statusLine = "Downloading",
                            )
                        }
                    }
                },
            )
            finish(id, result)
        }
        running[id] = task
        task.invokeOnCompletion {
            running.remove(id)
            lastEmit.remove(id)
            pump()
        }
    }

    private suspend fun finish(id: String, result: Result<File>) {
        val current = jobs.firstOrNull { it.id == id } ?: return
        // Paused or cancelled: the process was killed on purpose; leave the state be.
        if (current.state != JobState.RUNNING) return

        result.onSuccess { file ->
            val folder = if (current.mode == Mode.AUDIO) prefs.audioFolder else prefs.videoFolder
            val published = MediaLibrary.publish(context, file, folder)
            workDir(id).deleteRecursively()
            history.add(
                History.Record(
                    uri = published,
                    title = current.title,
                    platform = current.platform,
                    thumbnail = current.thumbnail,
                    durationSec = current.durationSec,
                    format = current.formatLabel,
                    addedAt = System.currentTimeMillis() / 1000,
                )
            )
            update(id) {
                it.copy(state = JobState.COMPLETED, progress = 1f, speedBps = 0.0,
                    statusLine = "Saved", filePath = published)
            }
            toast = "Saved to $folder"
            refreshLibrary()
        }.onFailure { error ->
            update(id) {
                it.copy(state = JobState.FAILED, statusLine = "Failed", speedBps = 0.0,
                    error = Errors.human(error.message ?: error.javaClass.simpleName))
            }
        }
    }

    /**
     * yt-dlp cannot pause, so pausing kills the process and leaves its .part file
     * behind; resuming starts it again in the same folder, where yt-dlp picks the
     * partial file up and carries on.
     */
    fun pause(id: String) {
        val job = jobs.firstOrNull { it.id == id } ?: return
        if (job.state != JobState.RUNNING && job.state != JobState.QUEUED) return
        update(id) { it.copy(state = JobState.PAUSED, statusLine = "Paused", speedBps = 0.0, etaSec = 0) }
        YtDlpEngine.cancel(id)
        running[id]?.cancel()
    }

    fun resume(id: String) {
        val job = jobs.firstOrNull { it.id == id } ?: return
        if (job.state != JobState.PAUSED) return
        update(id) { it.copy(state = JobState.QUEUED, statusLine = "Waiting") }
        pump()
    }

    fun pauseAll() = jobs.filter { it.state == JobState.RUNNING || it.state == JobState.QUEUED }
        .forEach { pause(it.id) }

    fun resumeAll() = jobs.filter { it.state == JobState.PAUSED }.forEach { resume(it.id) }

    fun retry(id: String) {
        update(id) { it.copy(state = JobState.QUEUED, progress = 0f, error = null, attempt = 1,
            statusLine = "Waiting") }
        pump()
    }

    fun remove(id: String) {
        update(id) { it.copy(state = JobState.CANCELLED) }
        YtDlpEngine.cancel(id)
        running[id]?.cancel()
        jobs.removeAll { it.id == id }
        infoById.remove(id)
        workDir(id).deleteRecursively()
    }

    fun clearToast() { toast = "" }

    private fun onUnmeteredNetwork(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    // ---------------------------------------------------------------- library

    suspend fun refreshLibrary() = withContext(Dispatchers.IO) {
        val published = MediaLibrary.query(context)
        history.retainOnly(published.map { it.uri }.toSet() + localFiles().map { it.absolutePath })

        val items = published.map { e ->
            val r = history.get(e.uri)
            LibraryItem(
                uri = e.uri,
                title = r?.title ?: titleFrom(e.name),
                meta = "${r?.format ?: e.name.substringAfterLast('.').uppercase()} · ${Fmt.bytes(e.size)}",
                isAudio = e.audio,
                sizeBytes = e.size,
                mimeType = e.mime,
                addedAt = e.addedAt,
                durationSec = r?.durationSec?.takeIf { it > 0 } ?: (e.durationMs / 1000).toInt(),
                platform = r?.platform,
                thumbnail = r?.thumbnail,
            )
        } + localFiles().map { file ->
            // Devices older than Android 10 keep files in the app folder.
            val r = history.get(file.absolutePath)
            LibraryItem(
                uri = file.absolutePath,
                title = r?.title ?: titleFrom(file.name),
                meta = "${file.extension.uppercase()} · ${Fmt.bytes(file.length())}",
                isAudio = MediaLibrary.isAudio(file.name),
                sizeBytes = file.length(),
                mimeType = MediaLibrary.mimeFor(file.name),
                addedAt = file.lastModified() / 1000,
                durationSec = r?.durationSec ?: 0,
                platform = r?.platform,
                thumbnail = r?.thumbnail,
            )
        }

        withContext(Dispatchers.Main) {
            library.clear()
            library.addAll(items)
        }
    }

    /** Finished files left in the app folder, skipping any job still working in it. */
    private fun localFiles(): List<File> {
        val busy = jobs.filter { !it.state.isFinished }.map { it.id }.toSet()
        return downloadDir.walkTopDown()
            .filter { f ->
                f.isFile && f.parentFile?.name !in busy &&
                    !f.name.endsWith(".part") && !f.name.endsWith(".ytdl") &&
                    !f.name.contains(".part-Frag") && !f.name.endsWith(".temp")
            }
            .toList()
    }

    private fun titleFrom(name: String) =
        name.substringBeforeLast('.').substringBeforeLast(" [").ifBlank { name }

    val storageBytes: Long get() = library.sumOf { it.sizeBytes }
}
