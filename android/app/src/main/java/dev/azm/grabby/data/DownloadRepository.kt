package dev.azm.grabby.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import dev.azm.grabby.model.DownloadJob
import dev.azm.grabby.model.JobState
import dev.azm.grabby.model.LibraryItem
import dev.azm.grabby.model.MediaInfo
import dev.azm.grabby.model.Mode
import dev.azm.grabby.service.DownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Owns the download queue and the on-disk library. Application-scoped so a
 * download survives the user leaving the screen it was started from.
 */
class DownloadRepository(private val context: Context, val prefs: Prefs) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val jobs: SnapshotStateList<DownloadJob> = mutableStateListOf()
    val library: SnapshotStateList<LibraryItem> = mutableStateListOf()

    var toast = mutableStateOf("")
        private set

    private val running = mutableMapOf<String, Job>()

    private var resolvedDir: File? = null

    /**
     * App-specific external storage: writable with no runtime permission at all.
     *
     * A folder left behind by a previous install belongs to that install's UID,
     * and the new one cannot write into it — so the location is probed rather
     * than assumed, falling back to internal storage when it is not usable.
     */
    val downloadDir: File
        get() = resolvedDir ?: run {
            val external = File(context.getExternalFilesDir(null) ?: context.filesDir, "Grabby")
            val chosen = if (isWritable(external)) external
            else File(context.filesDir, "Grabby").also { it.mkdirs() }
            resolvedDir = chosen
            chosen
        }

    private fun isWritable(dir: File): Boolean = runCatching {
        dir.mkdirs()
        val probe = File(dir, ".write-probe")
        probe.writeText("ok")
        probe.delete()
        true
    }.getOrDefault(false)

    private val cookiesFile: File?
        get() = prefs.cookiesPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }

    val activeCount: Int get() = jobs.count { !it.state.isFinished }

    /** Exposed so the UI can reach the engine without holding its own Context. */
    fun context(): Context = context
    fun cookies(): File? = cookiesFile

    // ------------------------------------------------------------------ queue

    fun enqueue(info: MediaInfo, mode: Mode, quality: String, qualityLabel: String): DownloadJob {
        val job = DownloadJob(
            id = UUID.randomUUID().toString(),
            url = info.url,
            title = info.title,
            source = info.source ?: "Link",
            thumbnail = info.thumbnail,
            mode = mode,
            quality = quality,
            qualityLabel = qualityLabel,
            statusLine = "Starting…",
        )
        jobs.add(0, job)
        start(job.id)
        return job
    }

    private fun update(id: String, transform: (DownloadJob) -> DownloadJob) {
        val index = jobs.indexOfFirst { it.id == id }
        if (index >= 0) jobs[index] = transform(jobs[index])
        DownloadService.sync(context, activeCount)
    }

    private fun start(id: String) {
        val job = jobs.firstOrNull { it.id == id } ?: return

        if (prefs.wifiOnly && !onUnmeteredNetwork()) {
            update(id) {
                it.copy(state = JobState.FAILED, statusLine = "Paused",
                    error = "Wi-Fi only is on and you are on mobile data.")
            }
            return
        }

        running[id] = scope.launch {
            update(id) { it.copy(state = JobState.RUNNING, statusLine = "Starting…") }

            val result = YtDlpEngine.download(
                context = context,
                url = job.url,
                mode = job.mode,
                quality = job.quality,
                preferMp4 = prefs.preferMp4,
                destination = downloadDir,
                cookies = cookiesFile,
                processId = job.id,
                onAttempt = { attempt ->
                    update(id) {
                        it.copy(
                            attempt = attempt,
                            progress = 0f,
                            state = JobState.RUNNING,
                            statusLine = if (attempt == 1) "Starting…" else "Retrying — attempt $attempt of 4",
                        )
                    }
                },
                onWaiting = { seconds, next ->
                    update(id) {
                        it.copy(
                            statusLine = "Refused by the server — retrying in ${seconds}s",
                            speed = "Attempt $next of 4",
                            progress = 0f,
                        )
                    }
                },
                onProgress = { p ->
                    update(id) {
                        it.copy(
                            progress = p.fraction,
                            state = JobState.RUNNING,
                            statusLine = "Downloading",
                            eta = Fmt.eta(p.etaSeconds),
                            speed = "",
                        )
                    }
                },
            )

            result.onSuccess { path ->
                // Hand the finished file to MediaStore so it lands in Movies/Grabby
                // (or Music/Grabby) and the gallery can actually see it.
                val published = MediaLibrary.publish(context, File(path))
                update(id) {
                    it.copy(state = JobState.COMPLETED, progress = 1f,
                        statusLine = "Completed", filePath = published, eta = "", speed = "")
                }
                toast.value = "Download finished"
                refreshLibrary()
            }.onFailure { error ->
                val cancelled = jobs.firstOrNull { it.id == id }?.state == JobState.CANCELLED
                if (!cancelled) {
                    update(id) {
                        it.copy(state = JobState.FAILED, statusLine = "Failed",
                            error = readableError(error), eta = "", speed = "")
                    }
                }
            }
            running.remove(id)
        }
    }

    private fun readableError(error: Throwable): String =
        Errors.human(error.message ?: error.javaClass.simpleName)

    fun cancel(id: String) {
        update(id) { it.copy(state = JobState.CANCELLED, statusLine = "Cancelled") }
        YtDlpEngine.cancel(id)
        running.remove(id)?.cancel()
    }

    fun retry(id: String) {
        update(id) { it.copy(state = JobState.QUEUED, progress = 0f, error = null, attempt = 1) }
        start(id)
    }

    fun remove(id: String) {
        cancel(id)
        jobs.removeAll { it.id == id }
    }

    fun clearToast() { toast.value = "" }

    private fun onUnmeteredNetwork(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    // ---------------------------------------------------------------- library

    suspend fun refreshLibrary() = withContext(Dispatchers.IO) {
        // Published files first; anything still sitting in the app folder (an old
        // download, or a device too old for MediaStore) is listed after.
        val published = MediaLibrary.query(context)

        val leftovers = downloadDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
            .map { file ->
                LibraryItem(
                    uri = file.absolutePath,
                    title = file.nameWithoutExtension.substringBeforeLast(" [").ifBlank { file.name },
                    meta = "${file.extension.uppercase()} · ${Fmt.bytes(file.length())}",
                    isAudio = MediaLibrary.isAudio(file.name),
                    sizeBytes = file.length(),
                    mimeType = MediaLibrary.mimeFor(file.name),
                    addedAt = file.lastModified() / 1000,
                )
            }

        withContext(Dispatchers.Main) {
            library.clear()
            library.addAll(published + leftovers)
        }
    }

    val storageUsed: String get() = Fmt.bytes(library.sumOf { it.sizeBytes })
}
