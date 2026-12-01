package dev.azm.grabby.data

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
import dev.azm.grabby.model.AudioFormat
import dev.azm.grabby.model.AudioSource
import dev.azm.grabby.model.MediaInfo
import dev.azm.grabby.model.Mode
import dev.azm.grabby.model.VideoTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Everything needed to run one download, independent of the queue. */
data class DownloadSpec(
    val url: String,
    val mode: Mode,
    /** "best", or the short side of the wanted resolution ("720"). */
    val quality: String,
    /** Portrait sources are filtered on width, landscape on height. */
    val portrait: Boolean,
    val audioFormat: AudioFormat,
    val mp3Kbps: Int,
    val preferMp4: Boolean,
    val fileNames: String,
)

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

    // Markers injected through yt-dlp's own templates, so progress and the final
    // path arrive as delimited records rather than log text to be scraped. This
    // is the same protocol the macOS build uses.
    private const val PROGRESS = "@P@"
    private const val DONE = "@DONE@"
    private const val PROGRESS_TEMPLATE =
        "download:$PROGRESS%(progress.status)s|%(progress.downloaded_bytes)s|" +
            "%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|" +
            "%(progress.eta)s|%(info.vcodec)s|%(info.acodec)s"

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

                val audioOnly = formats.filter { it.acodec.isPresent() && !it.vcodec.isPresent() }
                val bestAudio = audioOnly.maxOfOrNull { it.bestSize() } ?: 0L

                // Group by the short side so a portrait and a landscape encode of the
                // same quality do not become two separate rows.
                val tiers = formats
                    .filter { it.vcodec.isPresent() && it.height > 0 }
                    .groupBy { if (it.width > 0) minOf(it.width, it.height) else it.height }
                    .map { (_, group) ->
                        val biggest = group.maxByOrNull { it.bestSize() } ?: group.first()
                        val h264 = group.firstOrNull { it.vcodec.orEmpty().startsWith("avc") }
                        val progressive = group.any { it.acodec.isPresent() }
                        val video = biggest.bestSize()
                        VideoTier(
                            height = biggest.height,
                            width = biggest.width,
                            fps = group.maxOfOrNull { it.fps } ?: 0,
                            bytes = if (progressive) video else video + bestAudio,
                            // Report the codec a Prefer-MP4 download will actually get.
                            vcodec = (h264 ?: biggest).vcodec,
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
                    // Offer M4A and Opus only when the source has that stream; otherwise
                    // "no re-encode" would be a lie and yt-dlp would transcode.
                    m4a = audioOnly
                        .filter { it.ext == "m4a" || it.acodec.orEmpty().startsWith("mp4a") }
                        .maxByOrNull { it.abr }
                        ?.let { AudioSource(it.abr, it.bestSize()) },
                    opus = audioOnly
                        .filter { it.acodec.orEmpty().startsWith("opus") }
                        .maxByOrNull { it.abr }
                        ?.let { AudioSource(it.abr, it.bestSize()) },
                )
            }
        }

    private fun String?.isPresent(): Boolean =
        this != null && this.isNotBlank() && this != "none" && this != "NA"

    private fun VideoFormat.bestSize(): Long =
        if (fileSize > 0) fileSize else fileSizeApproximate

    // -------------------------------------------------------------- downloads

    /** One progress record from the template above. */
    data class Progress(
        val fraction: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBps: Double,
        val etaSec: Long,
    )

    /**
     * Runs a download into [workDir], re-running yt-dlp from scratch when the
     * failure looks like throttling. Returns the finished file.
     */
    suspend fun download(
        context: Context,
        spec: DownloadSpec,
        workDir: File,
        cookies: File?,
        processId: String,
        onAttempt: (Int) -> Unit,
        onWaiting: (Int, Int) -> Unit,
        onProgress: (Progress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        ensureInit(context)
        initError?.let { return@withContext Result.failure(IllegalStateException(it)) }
        workDir.mkdirs()

        var lastError: Throwable? = null

        for (attempt in 1..MAX_ATTEMPTS) {
            onAttempt(attempt)
            val meter = Meter()
            var finalPath: String? = null

            val outcome = runCatching {
                YoutubeDL.execute(buildRequest(spec, workDir, cookies), processId) { _, _, line ->
                    when {
                        line.contains(DONE) -> finalPath = line.substringAfter(DONE).trim()
                        line.contains(PROGRESS) -> meter.read(line.substringAfter(PROGRESS))
                            ?.let(onProgress)
                    }
                }
                // Each job downloads into its own folder, so whatever finished file is
                // in it is ours — the printed path is just the precise version of that.
                finalPath?.let(::File)?.takeIf { it.exists() }
                    ?: finishedFiles(workDir).maxByOrNull { it.lastModified() }
                    ?: throw IllegalStateException("Download finished but no file appeared")
            }

            outcome.onSuccess { return@withContext Result.success(it) }
            val error = outcome.exceptionOrNull() ?: return@withContext Result.failure(
                IllegalStateException("Unknown failure")
            )
            lastError = error

            // A pause or cancel kills the process; that is not a failure to retry.
            if (error is InterruptedException || error is YoutubeDL.CanceledException) {
                return@withContext Result.failure(error)
            }
            val text = (error.message ?: "").lowercase()
            val worthRetrying = TRANSIENT.any { text.contains(it) }
            if (!worthRetrying || attempt == MAX_ATTEMPTS) break

            val wait = RETRY_BACKOFF_SECONDS[(attempt - 1).coerceAtMost(RETRY_BACKOFF_SECONDS.lastIndex)]
            onWaiting(wait.toInt(), attempt + 1)
            delay(wait * 1000)
        }

        Result.failure(lastError ?: IllegalStateException("Download failed"))
    }

    /**
     * Folds the separate video and audio downloads of an adaptive pair into one
     * forward-moving fraction. Each half runs 0→100% on its own; weighting them
     * stops the bar resetting to zero halfway through.
     */
    private class Meter {
        private var sawVideoStream = false
        private var floor = 0f

        fun read(payload: String): Progress? {
            val f = payload.split('|')
            if (f.size < 6) return null
            fun num(i: Int) = f.getOrNull(i)?.trim()?.takeUnless { it == "NA" || it == "None" }
                ?.toDoubleOrNull()

            val done = num(1)?.toLong() ?: 0L
            val total = (num(2) ?: num(3))?.toLong() ?: 0L
            val stream = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f

            val hasVideo = present(f.getOrNull(6))
            val hasAudio = present(f.getOrNull(7))
            if (hasVideo && !hasAudio) sawVideoStream = true

            val item = when {
                hasVideo && !hasAudio -> stream * VIDEO_SHARE
                hasAudio && !hasVideo && sawVideoStream -> VIDEO_SHARE + stream * (1 - VIDEO_SHARE)
                else -> stream
            }
            floor = maxOf(floor, item)
            return Progress(floor, done, total, num(4) ?: 0.0, num(5)?.toLong() ?: 0L)
        }

        private fun present(codec: String?) =
            codec != null && codec.isNotBlank() && codec != "none" && codec != "NA"

        companion object { const val VIDEO_SHARE = 0.92f }
    }

    private fun buildRequest(spec: DownloadSpec, workDir: File, cookies: File?) =
        YoutubeDLRequest(spec.url).apply {
            addOption("--no-playlist")
            addOption("--extractor-args", YOUTUBE_CLIENTS)
            addOption("--socket-timeout", "20")
            addOption("--retries", "5")
            addOption("--fragment-retries", "10")
            addOption("--no-mtime")
            addOption("--embed-metadata")
            addOption("--newline")
            addOption("--progress")
            addOption("--progress-template", PROGRESS_TEMPLATE)
            // --print implies --quiet and --simulate; --progress and --no-simulate
            // undo both, leaving just our two kinds of record on stdout.
            addOption("--print", "after_move:$DONE%(filepath)s")
            addOption("--no-simulate")
            addOption("-o", File(workDir, outputTemplate(spec.fileNames)).absolutePath)
            cookies?.let { addOption("--cookies", it.absolutePath) }

            when (spec.mode) {
                Mode.AUDIO -> when (spec.audioFormat) {
                    AudioFormat.MP3 -> {
                        addOption("-f", "bestaudio/best")
                        addOption("-x")
                        addOption("--audio-format", "mp3")
                        addOption("--audio-quality", "${spec.mp3Kbps}K")
                        addOption("--embed-thumbnail")
                    }
                    // Picking the matching stream means -x only rewraps it.
                    AudioFormat.M4A -> {
                        addOption("-f", "bestaudio[ext=m4a]/bestaudio[acodec^=mp4a]/bestaudio/best")
                        addOption("-x")
                        addOption("--audio-format", "m4a")
                    }
                    AudioFormat.OPUS -> {
                        addOption("-f", "bestaudio[acodec^=opus]/bestaudio/best")
                        addOption("-x")
                        addOption("--audio-format", "opus")
                    }
                }
                Mode.VIDEO -> {
                    addOption("-f", videoSelector(spec))
                    // Force the container home even when the fallback picks something
                    // exotic: an MKV plays nowhere on a stock Android install.
                    if (spec.preferMp4) addOption("--remux-video", "mp4")
                    addOption("--merge-output-format", if (spec.preferMp4) "mp4" else "mp4/mkv")
                }
            }
        }

    private fun videoSelector(spec: DownloadSpec): String {
        val limit = spec.quality.toIntOrNull()
        // A 720×1280 reel has height 1280, so [height<=720] would skip it entirely.
        val axis = if (spec.portrait) "width" else "height"
        val cap = if (limit != null) "[$axis<=$limit]" else ""
        return if (spec.preferMp4) {
            "bv*$cap[vcodec^=avc1]+ba[acodec^=mp4a]/bv*$cap[ext=mp4]+ba[ext=m4a]/" +
                "bv*$cap+ba/b$cap/b"
        } else {
            "bv*$cap+ba/b$cap/b"
        }
    }

    /** Maps the Settings choice to a yt-dlp output template. */
    fun outputTemplate(choice: String): String = when (choice) {
        "{title}" -> "%(title).150B.%(ext)s"
        "{uploader} – {title}" -> "%(uploader,channel|unknown).60B – %(title).120B.%(ext)s"
        "{title} [{id}]" -> "%(title).150B [%(id)s].%(ext)s"
        else -> "%(title).120B – %(uploader,channel|unknown).60B.%(ext)s"
    }

    val FILE_NAME_CHOICES = listOf(
        "{title} – {uploader}",
        "{uploader} – {title}",
        "{title}",
        "{title} [{id}]",
    )

    fun cancel(processId: String) {
        runCatching { YoutubeDL.destroyProcessById(processId) }
    }

    private fun finishedFiles(dir: File): List<File> =
        dir.listFiles()
            ?.filter {
                it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") &&
                    !it.name.contains(".part-Frag") && !it.name.endsWith(".temp")
            }
            .orEmpty()
}
