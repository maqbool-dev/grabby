package dev.azm.grabby.model

enum class Mode { VIDEO, AUDIO }

enum class AudioFormat(val ext: String, val label: String) {
    MP3("mp3", "MP3"),
    M4A("m4a", "M4A"),
    OPUS("opus", "OPUS"),
}

data class VideoTier(
    val height: Int,
    val width: Int,
    val fps: Int,
    val bytes: Long,
    val vcodec: String?,
) {
    /** Portrait video is named by its short side: a 1080×1920 reel is "1080p". */
    val shortSide: Int get() = if (width in 1 until height) width else height

    val label: String get() = if (fps > 40) "${shortSide}p$fps" else "${shortSide}p"

    val friendly: String? get() = when {
        shortSide >= 4320 -> "8K"
        shortSide >= 2160 -> "4K"
        shortSide >= 1440 -> "2K"
        shortSide >= 1080 -> "Full HD"
        shortSide >= 720 -> "HD"
        else -> null
    }

    val codecName: String? get() {
        val v = vcodec?.lowercase() ?: return null
        return when {
            v.startsWith("avc") || v.startsWith("h264") -> "H.264"
            v.startsWith("hev") || v.startsWith("hvc") || v.startsWith("h265") -> "HEVC"
            v.startsWith("vp09") || v.startsWith("vp9") -> "VP9"
            v.startsWith("av01") -> "AV1"
            else -> null
        }
    }
}

/** What the source offers for an audio-only grab, if anything. */
data class AudioSource(val abrKbps: Int, val bytes: Long)

data class MediaInfo(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSec: Int,
    val thumbnail: String?,
    val source: String?,
    val tiers: List<VideoTier>,
    val bestAudioBytes: Long,
    val m4a: AudioSource?,
    val opus: AudioSource?,
) {
    val hasVideo: Boolean get() = tiers.isNotEmpty()
    val best: VideoTier? get() = tiers.firstOrNull()
}

enum class JobState {
    QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED;

    val isFinished: Boolean get() = this == COMPLETED || this == FAILED || this == CANCELLED
    val isActive: Boolean get() = this == RUNNING || this == PAUSED
}

data class DownloadJob(
    val id: String,
    val url: String,
    val title: String,
    val source: String,
    val platform: String?,          // Platform.code, when we recognise the site
    val thumbnail: String?,
    val durationSec: Int,
    val mode: Mode,
    val quality: String,            // "best", a short side ("720"), or the audio bitrate
    val qualityLabel: String = "",  // what the sheet showed: "1080p60", "720p"
    val audioFormat: AudioFormat = AudioFormat.MP3,
    val expectedBytes: Long = 0,
    val state: JobState = JobState.QUEUED,
    val progress: Float = 0f,       // 0..1, monotonic across the video and audio halves
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val speedBps: Double = 0.0,
    val etaSec: Long = 0,
    val statusLine: String = "Waiting",
    val attempt: Int = 1,
    val filePath: String? = null,
    val error: String? = null,
) {
    /** "Instagram · MP4 720p" — the meta line under every row. */
    val formatLabel: String get() = when (mode) {
        Mode.AUDIO -> when (audioFormat) {
            AudioFormat.MP3 -> "MP3 ${quality}k"
            else -> audioFormat.label
        }
        Mode.VIDEO -> "MP4 " + qualityLabel.ifBlank { if (quality == "best") "best" else "${quality}p" }
    }

    val meta: String get() = "$source · $formatLabel"
}

data class LibraryItem(
    /** content:// once published to shared storage; a file path on old devices. */
    val uri: String,
    val title: String,
    val meta: String,
    val isAudio: Boolean,
    val sizeBytes: Long,
    val mimeType: String = "*/*",
    val addedAt: Long = 0L,         // seconds
    val durationSec: Int = 0,
    val platform: String? = null,
    val thumbnail: String? = null,
)
