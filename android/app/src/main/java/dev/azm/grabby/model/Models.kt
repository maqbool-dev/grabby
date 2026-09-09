package dev.azm.grabby.model

enum class Mode { VIDEO, AUDIO }

/** One selectable output, shown as a row in the format sheet. */
data class FormatOption(
    val key: String,
    val label: String,
    val detail: String,
    val sizeLabel: String,
)

data class VideoTier(val height: Int, val fps: Int, val bytes: Long) {
    /** 60 fps is worth surfacing; 24/25/30 is the unremarkable default. */
    val label: String get() = if (fps > 40) "${height}p$fps" else "${height}p"

    val friendly: String? get() = when {
        height >= 4320 -> "8K"
        height >= 2160 -> "4K"
        height >= 1440 -> "2K"
        height >= 1080 -> "Full HD"
        height >= 720 -> "HD"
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
    val quality: String,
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
        append(if (mode == Mode.AUDIO) "MP3 $quality kbps" else "MP4 $quality")
    }
}

data class LibraryItem(
    val path: String,
    val title: String,
    val meta: String,
    val isAudio: Boolean,
    val sizeBytes: Long,
)
