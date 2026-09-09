package dev.azm.grabby.model

enum class Mode { VIDEO, AUDIO }

/** One selectable output, shown as a row in the format sheet. */
data class FormatOption(
    val key: String,
    val label: String,
    val detail: String,
    val sizeLabel: String,
)

/**
 * [height] is yt-dlp's own height and is what the format selector filters on.
 * [shortSide] is what gets shown: a 1080x1920 portrait reel is "1080p" to a
 * person, even though its height is 1920.
 */
data class VideoTier(val height: Int, val width: Int, val fps: Int, val bytes: Long) {

    val shortSide: Int get() = if (width > 0) minOf(width, height) else height

    /** 60 fps is worth surfacing; 24/25/30 is the unremarkable default. */
    val label: String get() = if (fps > 40) "${shortSide}p$fps" else "${shortSide}p"

    /** Selector key, carrying the real height so portrait video still matches. */
    val key: String get() = "h$height"

    val friendly: String? get() = when {
        shortSide >= 4320 -> "8K"
        shortSide >= 2160 -> "4K"
        shortSide >= 1440 -> "2K"
        shortSide >= 1080 -> "Full HD"
        shortSide >= 720 -> "HD"
        else -> null
    }
}

data class MediaInfo(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSec: Int,
    val thumbnail: String?,
    val source: String?,
    val tiers: List<VideoTier>,
    val bestAudioBytes: Long,
) {
    val hasVideo: Boolean get() = tiers.isNotEmpty()
}

enum class JobState {
    QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED;

    val isFinished: Boolean get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

data class DownloadJob(
    val id: String,
    val url: String,
    val title: String,
    val source: String,
    val thumbnail: String?,
    val mode: Mode,
    /** Selector key: "best", "h1080", or an audio bitrate. */
    val quality: String,
    /** What the row shows — "1080p", "320 kbps". */
    val qualityLabel: String,
    val state: JobState = JobState.QUEUED,
    val progress: Float = 0f,          // 0..1
    val statusLine: String = "Waiting",
    val speed: String = "",
    val eta: String = "",
    val attempt: Int = 1,
    val filePath: String? = null,
    val error: String? = null,
) {
    /** "YouTube · MP4 1080p" — the meta line every list row shows. */
    val meta: String get() = buildString {
        append(source)
        append(" · ")
        append(if (mode == Mode.AUDIO) "MP3 $qualityLabel" else "MP4 $qualityLabel")
    }
}

data class LibraryItem(
    /** content:// once published to shared storage; a file path on old devices. */
    val uri: String,
    val title: String,
    val meta: String,
    val isAudio: Boolean,
    val sizeBytes: Long,
    val mimeType: String = "*/*",
    val addedAt: Long = 0L,
)
