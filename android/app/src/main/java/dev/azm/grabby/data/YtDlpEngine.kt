package dev.azm.grabby.data

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dev.azm.grabby.model.MediaInfo
import dev.azm.grabby.model.Mode
import dev.azm.grabby.model.VideoTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Wraps the bundled yt-dlp. The argument choices here are the ones the desktop
 * build arrived at the hard way — see the comments on each.
 */
object YtDlpEngine {

    private const val TAG = "YtDlpEngine"

    @Volatile private var ready = false
    @Volatile var initError: String? = null
        private set

    /**
     * YouTube withdraws the 1440p and 2160p streams once a signed-in session is in
     * play, and the URLs its default client hands out for large files stop serving
     * partway through with a 403. Adding the embedded-player client restores the
     * high-resolution formats and returns URLs that survive a whole download.
     * Scoped to the youtube extractor, so every other site ignores it.
     */
    private const val YOUTUBE_CLIENTS = "youtube:player_client=default,web_embedded"

    /**
     * A 403 normally means the connection is being rate-limited rather than that a
     * single URL went stale, and the amount served before the cut-off shrinks with
     * each attempt. Short retries deepen the block, so the gaps widen enough to
     * give the limit real time to lapse.
     */
    private val RETRY_BACKOFF_SECONDS = listOf(5L, 20L, 60L)
    private const val MAX_ATTEMPTS = 4

    private val TRANSIENT = listOf(
        "http error 403", "forbidden",
        "http error 429", "too many requests",
        "http error 500", "http error 503",
        "unable to download video data",
        "connection reset", "connection aborted",
        "timed out", "timeout", "temporary failure",
    )

    suspend fun ensureInit(context: Context) = withContext(Dispatchers.IO) {
        if (ready) return@withContext
        synchronized(this@YtDlpEngine) {
            if (ready) return@synchronized
            try {
                YoutubeDL.init(context)
                FFmpeg.init(context)
                ready = true
                initError = null
            } catch (t: Throwable) {
                initError = t.message ?: t.javaClass.simpleName
                Log.e(TAG, "init failed", t)
            }
        }
    }

    fun version(context: Context): String? = runCatching { YoutubeDL.version(context) }.getOrNull()

    /**
     * The yt-dlp bundled in the AAR is only as fresh as the AAR itself, which
     * goes stale fast — sites change constantly. The library can pull a newer
     * yt-dlp straight from its GitHub releases at runtime, which is the only way
     * this app keeps working between store-less app updates.
     */
    suspend fun update(context: Context): Result<Boolean> = withContext(Dispatchers.IO) {
        ensureInit(context)
        initError?.let { return@withContext Result.failure(IllegalStateException(it)) }
        runCatching {
            val status = YoutubeDL.updateYoutubeDL(context, YoutubeDL.UpdateChannel._STABLE)
            status == YoutubeDL.UpdateStatus.DONE
        }
    }

    // ---------------------------------------------------------------- probing

    suspend fun probe(context: Context, url: String, cookies: File?): Result<MediaInfo> =
        withContext(Dispatchers.IO) {
            ensureInit(context)
            initError?.let { return@withContext Result.failure(IllegalStateException(it)) }

            runCatching {
                val request = YoutubeDLRequest(url).apply {
                    addOption("--no-playlist")
                    addOption("--extractor-args", YOUTUBE_CLIENTS)
                    addOption("--socket-timeout", "20")
                    cookies?.let { addOption("--cookies", it.absolutePath) }
                }
                val info = YoutubeDL.getInfo(request)

                val formats = info.formats.orEmpty()
                val bestAudio = formats
                    .filter { it.acodec.isPresent() && !it.vcodec.isPresent() }
                    .maxOfOrNull { it.bestSize() } ?: 0L

                // Collapse to one entry per resolution, keeping the largest estimate
                // so the sheet can show a believable size.
                val tiers = formats
                    .filter { it.vcodec.isPresent() && it.height > 0 }
                    // Group by the short side so a portrait and landscape encode of
                    // the same quality do not become two separate rows.
                    .groupBy { if (it.width > 0) minOf(it.width, it.height) else it.height }
                    .map { (_, group) ->
                        val best = group.maxByOrNull { it.bestSize() } ?: group.first()
                        val progressive = group.any { it.acodec.isPresent() }
                        val video = group.maxOfOrNull { it.bestSize() } ?: 0L
                        VideoTier(
                            height = best.height,
                            width = best.width,
                            fps = group.maxOfOrNull { it.fps } ?: 0,
                            bytes = if (progressive) video else video + bestAudio,
                        )
                    }
                    .sortedByDescending { it.shortSide }

                MediaInfo(
                    url = url,
                    title = info.title ?: "Untitled",
                    uploader = info.uploader,
                    durationSec = info.duration,
                    thumbnail = info.thumbnail,
                    source = info.extractorKey ?: info.extractor,
                    tiers = tiers,
                    bestAudioBytes = bestAudio,
                )
            }
        }

    private fun String?.isPresent(): Boolean =
        this != null && this.isNotBlank() && this != "none" && this != "NA"

    private fun com.yausername.youtubedl_android.mapper.VideoFormat.bestSize(): Long =
        if (fileSize > 0) fileSize else fileSizeApproximate

    // -------------------------------------------------------------- downloads

    data class Progress(val fraction: Float, val etaSeconds: Long, val line: String)

    /**
     * Runs a download, re-running yt-dlp from scratch when the failure looks like
     * throttling. Returns the final file path.
     */
    suspend fun download(
        context: Context,
        url: String,
        mode: Mode,
        quality: String,
        preferMp4: Boolean,
        destination: File,
        cookies: File?,
        processId: String,
        onAttempt: (Int) -> Unit,
        onWaiting: (Int, Int) -> Unit,
        onProgress: (Progress) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        ensureInit(context)
        initError?.let { return@withContext Result.failure(IllegalStateException(it)) }
        destination.mkdirs()

        var lastError: Throwable? = null

        for (attempt in 1..MAX_ATTEMPTS) {
            onAttempt(attempt)
            val before = finishedFiles(destination).map { it.absolutePath }.toSet()
            val outcome = runCatching {
                val request = buildRequest(url, mode, quality, preferMp4, destination, cookies)
                YoutubeDL.execute(request, processId) { pct, eta, line ->
                    onProgress(Progress((pct / 100f).coerceIn(0f, 1f), eta, line))
                }
                // Diff the folder rather than taking the newest file, so two
                // downloads finishing together cannot be attributed to each other.
                val appeared = finishedFiles(destination).filter { it.absolutePath !in before }
                (appeared.maxByOrNull { it.lastModified() } ?: finishedFiles(destination)
                    .maxByOrNull { it.lastModified() })?.absolutePath
                    ?: throw IllegalStateException("Download finished but no file appeared")
            }

            outcome.onSuccess { return@withContext Result.success(it) }
            val error = outcome.exceptionOrNull() ?: return@withContext Result.failure(
                IllegalStateException("Unknown failure")
            )
            lastError = error

            if (error is InterruptedException) return@withContext Result.failure(error)
            val text = (error.message ?: "").lowercase()
            val worthRetrying = TRANSIENT.any { text.contains(it) }
            if (!worthRetrying || attempt == MAX_ATTEMPTS) break

            val wait = RETRY_BACKOFF_SECONDS[(attempt - 1).coerceAtMost(RETRY_BACKOFF_SECONDS.lastIndex)]
            onWaiting(wait.toInt(), attempt + 1)
            delay(wait * 1000)
        }

        Result.failure(lastError ?: IllegalStateException("Download failed"))
    }

    private fun buildRequest(
        url: String,
        mode: Mode,
        quality: String,
        preferMp4: Boolean,
        destination: File,
        cookies: File?,
    ) = YoutubeDLRequest(url).apply {
        addOption("--no-playlist")
        addOption("--extractor-args", YOUTUBE_CLIENTS)
        addOption("--socket-timeout", "20")
        addOption("--retries", "5")
        addOption("--fragment-retries", "10")
        addOption("--no-mtime")
        addOption("--embed-metadata")
        addOption("-o", File(destination, "%(title).150B [%(id)s].%(ext)s").absolutePath)
        cookies?.let { addOption("--cookies", it.absolutePath) }

        when (mode) {
            Mode.AUDIO -> {
                addOption("-f", "bestaudio/best")
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", quality + "K")
                addOption("--embed-thumbnail")
            }
            Mode.VIDEO -> {
                val height = quality.removePrefix("h").toIntOrNull()
                val selector = when {
                    height == null && preferMp4 ->
                        "bv*[vcodec^=avc1]+ba[acodec^=mp4a]/bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/bv*+ba/b"
                    height == null -> "bv*+ba/b"
                    preferMp4 ->
                        "bv*[height<=$height][vcodec^=avc1]+ba[acodec^=mp4a]/" +
                            "bv*[height<=$height][ext=mp4]+ba[ext=m4a]/" +
                            "bv*[height<=$height]+ba/b[height<=$height]/b"
                    else -> "bv*[height<=$height]+ba/b[height<=$height]/b"
                }
                addOption("-f", selector)
                // Force the container home even when the fallback picks something
                // exotic: an MKV plays nowhere on a stock Android install.
                if (preferMp4) addOption("--remux-video", "mp4")
                // MP4 when the winning streams fit one, MKV when they do not —
                // YouTube's best is often VP9/AV1 with Opus, which MP4 cannot hold.
                addOption("--merge-output-format", if (preferMp4) "mp4" else "mp4/mkv")
            }
        }
    }

    fun cancel(processId: String) {
        runCatching { YoutubeDL.destroyProcessById(processId) }
    }

    private fun finishedFiles(dir: File): List<File> =
        dir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            .orEmpty()
}
