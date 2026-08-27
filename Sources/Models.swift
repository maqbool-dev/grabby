import Foundation

// MARK: - Decoding `yt-dlp -J`

/// Only the fields we actually use. yt-dlp's info dict has hundreds more.
struct RawFormat: Decodable {
    let formatID: String?
    let ext: String?
    let height: Int?
    let width: Int?
    let fps: Double?
    let vcodec: String?
    let acodec: String?
    let filesize: Int64?
    let filesizeApprox: Int64?
    let tbr: Double?
    let abr: Double?
    let formatNote: String?

    enum CodingKeys: String, CodingKey {
        case formatID = "format_id"
        case ext, height, width, fps, vcodec, acodec, filesize, tbr, abr
        case filesizeApprox = "filesize_approx"
        case formatNote = "format_note"
    }

    var hasVideo: Bool {
        let codec = vcodec ?? "none"
        return codec != "none" && !codec.isEmpty
    }

    var hasAudio: Bool {
        let codec = acodec ?? "none"
        return codec != "none" && !codec.isEmpty
    }

    var bytes: Int64? { filesize ?? filesizeApprox }
}

struct RawInfo: Decodable {
    let type: String?
    let id: String?
    let title: String?
    let uploader: String?
    let channel: String?
    let duration: Double?
    let thumbnail: String?
    let webpageURL: String?
    let originalURL: String?
    let extractorKey: String?
    let liveStatus: String?
    let isLive: Bool?
    let formats: [RawFormat]?
    let entries: [RawInfo]?
    let playlistCount: Int?
    let url: String?

    enum CodingKeys: String, CodingKey {
        case type = "_type"
        case id, title, uploader, channel, duration, thumbnail, formats, entries, url
        case webpageURL = "webpage_url"
        case originalURL = "original_url"
        case extractorKey = "extractor_key"
        case liveStatus = "live_status"
        case isLive = "is_live"
        case playlistCount = "playlist_count"
    }
}

// MARK: - App-facing model

/// One selectable video resolution, derived from the formats yt-dlp reported.
struct VideoTier: Identifiable, Hashable {
    let height: Int
    let fps: Double?
    let estimatedBytes: Int64?

    var id: Int { height }

    var label: String {
        let rounded = fps.map { Int($0.rounded()) } ?? 0
        // Only surface high frame rates; 24/25/30 is the unremarkable default.
        return rounded > 40 ? "\(height)p\(rounded)" : "\(height)p"
    }

    var friendlyName: String? {
        switch height {
        case 4320...: return "8K"
        case 2160..<4320: return "4K"
        case 1440..<2160: return "2K"
        case 1080..<1440: return "Full HD"
        case 720..<1080: return "HD"
        default: return nil
        }
    }
}

struct MediaInfo: Identifiable {
    let id: String
    let title: String
    let uploader: String?
    let duration: Double?
    let thumbnailURL: URL?
    let sourceName: String?
    let isLive: Bool
    let isPlaylist: Bool
    let playlistCount: Int
    let tiers: [VideoTier]
    let hasVideoStreams: Bool

    /// The URL the user actually pasted — what we hand back to yt-dlp for the download.
    let requestedURL: String

    var subtitle: String {
        var parts: [String] = []
        if let uploader, !uploader.isEmpty { parts.append(uploader) }
        if isPlaylist {
            parts.append("\(playlistCount) item\(playlistCount == 1 ? "" : "s")")
        } else if let text = Optional(Pretty.duration(duration)), !text.isEmpty {
            parts.append(text)
        }
        if let sourceName, !sourceName.isEmpty { parts.append(sourceName) }
        return parts.joined(separator: "  ·  ")
    }
}

// MARK: - Download options

enum OutputKind: String, CaseIterable, Identifiable {
    case video
    case audio

    var id: String { rawValue }

    var label: String {
        switch self {
        case .video: return "Video"
        case .audio: return "Audio only"
        }
    }

    var symbol: String {
        switch self {
        case .video: return "film"
        case .audio: return "music.note"
        }
    }
}

enum VideoQuality: Hashable, Identifiable {
    /// Highest resolution and bitrate available, merging separate streams.
    case best
    case height(Int)

    var id: String {
        switch self {
        case .best: return "best"
        case .height(let value): return "h\(value)"
        }
    }
}

enum AudioFormat: String, CaseIterable, Identifiable {
    case mp3, m4a, opus, flac, wav

    var id: String { rawValue }

    var label: String {
        switch self {
        case .mp3: return "MP3"
        case .m4a: return "M4A (AAC)"
        case .opus: return "Opus"
        case .flac: return "FLAC (lossless)"
        case .wav: return "WAV (uncompressed)"
        }
    }

    /// Lossless and uncompressed targets ignore a bitrate setting.
    var supportsBitrate: Bool {
        switch self {
        case .mp3, .m4a, .opus: return true
        case .flac, .wav: return false
        }
    }

    /// ffmpeg cannot attach cover art to a raw WAV stream.
    var supportsArtwork: Bool { self != .wav }
}

enum AudioBitrate: String, CaseIterable, Identifiable {
    case best = "0"
    case k320 = "320K"
    case k256 = "256K"
    case k192 = "192K"
    case k128 = "128K"

    var id: String { rawValue }

    var label: String {
        switch self {
        case .best: return "Best available"
        case .k320: return "320 kbps"
        case .k256: return "256 kbps"
        case .k192: return "192 kbps"
        case .k128: return "128 kbps"
        }
    }
}

enum CookieSource: String, CaseIterable, Identifiable {
    case none, safari, chrome, firefox, edge, brave

    var id: String { rawValue }

    var label: String {
        switch self {
        case .none: return "Don't use cookies"
        case .safari: return "Safari"
        case .chrome: return "Chrome"
        case .firefox: return "Firefox"
        case .edge: return "Edge"
        case .brave: return "Brave"
        }
    }
}

/// Everything needed to build a yt-dlp invocation.
struct DownloadRequest {
    var url: String
    var kind: OutputKind
    var quality: VideoQuality
    var audioFormat: AudioFormat
    var audioBitrate: AudioBitrate
    var preferMP4: Bool
    var embedSubtitles: Bool
    var embedArtwork: Bool
    var wholePlaylist: Bool
    var destination: String
    /// Downloads need the signed-in session as much as metadata does — without
    /// it a site may serve URLs that stop partway through a large file.
    var cookies: CookieSource

    // Carried through for the queue row's display only.
    var displayTitle: String
    var displaySubtitle: String
    var thumbnailURL: URL?
}
