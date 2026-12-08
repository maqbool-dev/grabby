import Foundation

/// Builds yt-dlp invocations and interprets what comes back.
enum YTDLP {

    // Markers we inject into yt-dlp's output templates so the lines we care about
    // are unambiguous, rather than scraping human-readable log text.
    static let progressMarker = "@P@"
    static let postProcessMarker = "@PP@"
    static let finishedMarker = "@DONE@"

    /// `info` here is the *current stream*, so vcodec/acodec tell us whether yt-dlp
    /// is fetching the video half or the audio half of an adaptive pair.
    /// Title goes last so a `|` inside it cannot shift the other fields.
    private static let downloadTemplate = """
        download:\(progressMarker)%(progress.status)s|%(progress.downloaded_bytes)s|\
        %(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|\
        %(progress.eta)s|%(info.playlist_index)s|%(info.n_entries)s|%(info.vcodec)s|\
        %(info.acodec)s|%(info.title)s
        """

    private static let postProcessTemplate =
        "postprocess:\(postProcessMarker)%(progress.status)s|%(progress.postprocessor)s"

    /// YouTube's default player client drops the 1440p and 2160p streams as soon
    /// as a signed-in session is in play, and the URLs it does hand out for large
    /// files stop serving partway through with a 403. Adding the embedded-player
    /// client to the list puts the high-resolution formats back and returns URLs
    /// that survive a full download. Scoped to the youtube extractor, so every
    /// other site ignores it.
    static let youtubeClientArgs = [
        "--extractor-args", "youtube:player_client=default,web_embedded",
    ]

    // MARK: - Tool resolution

    static func ytdlpPath(preferring override: String) -> String? {
        if !override.isEmpty, FileManager.default.isExecutableFile(atPath: override) { return override }
        return ToolLocator.find("yt-dlp")
    }

    static func ffmpegPath(preferring override: String) -> String? {
        if !override.isEmpty, FileManager.default.isExecutableFile(atPath: override) { return override }
        return ToolLocator.find("ffmpeg")
    }

    static func version(at path: String) async -> String? {
        guard let output = try? await Runner.capture(path, ["--version"]) else { return nil }
        let text = String(decoding: output.stdout, as: UTF8.self)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return text.isEmpty ? nil : text
    }

    // MARK: - Probing

    enum ProbeError: LocalizedError {
        case failed(String)
        case emptyResponse

        var errorDescription: String? {
            switch self {
            case .failed(let message): return message
            case .emptyResponse: return "yt-dlp returned nothing for that URL."
            }
        }
    }

    /// Fetches metadata without downloading. Playlists are read flat (entry titles
    /// only) so a 200-video playlist still resolves in a second or two.
    static func probe(url: String, tool: String, cookies: CookieSource) async throws -> MediaInfo {
        var arguments = [
            "-J",
            "--flat-playlist",
            "--no-warnings",
            "--ignore-config",
            "--socket-timeout", "20",
        ] + youtubeClientArgs
        if cookies != .none {
            arguments += ["--cookies-from-browser", cookies.rawValue]
        }
        arguments.append(url)

        let result = try await Runner.capture(tool, arguments)
        guard result.exitCode == 0, !result.stdout.isEmpty else {
            throw ProbeError.failed(cleanErrorText(result.stderr) ?? "Could not read that URL.")
        }

        let decoder = JSONDecoder()
        guard let info = try? decoder.decode(RawInfo.self, from: result.stdout) else {
            throw ProbeError.emptyResponse
        }

        let isPlaylist = (info.type == "playlist" || info.type == "multi_video")
        var tiers = videoTiers(from: info.formats)
        var formats = info.formats
        var thumbnail = info.thumbnail
        var duration = info.duration

        // A flat playlist carries no formats, so probe the first entry to learn
        // which resolutions this source offers.
        if isPlaylist, tiers.isEmpty, let first = info.entries?.first,
           let entryURL = first.url ?? first.webpageURL {
            if let detail = try? await probeSingle(url: entryURL, tool: tool, cookies: cookies) {
                tiers = videoTiers(from: detail.formats)
                formats = detail.formats
                thumbnail = thumbnail ?? detail.thumbnail
                duration = duration ?? detail.duration
            }
        }
        if thumbnail == nil, let first = info.entries?.first { thumbnail = first.thumbnail }

        let count = info.playlistCount ?? info.entries?.count ?? 0

        return MediaInfo(
            id: info.id ?? UUID().uuidString,
            title: info.title ?? "Untitled",
            uploader: info.uploader ?? info.channel,
            duration: duration,
            thumbnailURL: thumbnail.flatMap(URL.init(string:)),
            sourceName: info.extractorKey,
            isLive: info.isLive ?? (info.liveStatus == "is_live"),
            isPlaylist: isPlaylist,
            playlistCount: count,
            tiers: tiers,
            hasVideoStreams: !tiers.isEmpty,
            m4a: audioSource(formats) { $0.ext == "m4a" || ($0.acodec ?? "").hasPrefix("mp4a") },
            opus: audioSource(formats) { ($0.acodec ?? "").hasPrefix("opus") },
            requestedURL: url)
    }

    private static func probeSingle(
        url: String, tool: String, cookies: CookieSource
    ) async throws -> RawInfo {
        var arguments = ["-J", "--no-playlist", "--no-warnings", "--ignore-config",
                         "--socket-timeout", "20"] + youtubeClientArgs
        if cookies != .none { arguments += ["--cookies-from-browser", cookies.rawValue] }
        arguments.append(url)

        let result = try await Runner.capture(tool, arguments)
        guard result.exitCode == 0 else {
            throw ProbeError.failed(cleanErrorText(result.stderr) ?? "Probe failed.")
        }
        return try JSONDecoder().decode(RawInfo.self, from: result.stdout)
    }

    /// Collapses the format list into one entry per resolution, keeping the
    /// largest estimated size so the UI can show a rough download size. Grouped by
    /// the short side so a portrait and a landscape encode of one quality merge.
    private static func videoTiers(from formats: [RawFormat]?) -> [VideoTier] {
        guard let formats else { return [] }

        let bestAudioBytes = formats
            .filter { $0.hasAudio && !$0.hasVideo }
            .compactMap(\.bytes)
            .max() ?? 0

        let video = formats.filter { $0.hasVideo && ($0.height ?? 0) > 0 }
        let groups = Dictionary(grouping: video) { f -> Int in
            let h = f.height ?? 0, w = f.width ?? 0
            return w > 0 ? min(w, h) : h
        }
        return groups.values.map { group in
            let biggest = group.max { ($0.bytes ?? 0) < ($1.bytes ?? 0) } ?? group[0]
            let h264 = group.first { ($0.vcodec ?? "").hasPrefix("avc") }
            let progressive = group.contains { $0.hasAudio }
            let bytes = biggest.bytes.map { $0 + (progressive ? 0 : bestAudioBytes) }
            let fps = group.compactMap(\.fps).max()
            return VideoTier(
                height: biggest.height ?? 0,
                width: biggest.width ?? 0,
                fps: fps,
                estimatedBytes: bytes.flatMap { $0 > 0 ? $0 : nil },
                vcodec: (h264 ?? biggest).vcodec)
        }
        .sorted { $0.shortSide > $1.shortSide }
    }

    /// The best audio-only stream matching [match], if the source has one.
    private static func audioSource(_ formats: [RawFormat]?, _ match: (RawFormat) -> Bool) -> AudioSource? {
        guard let formats else { return nil }
        let candidates = formats.filter { $0.hasAudio && !$0.hasVideo && match($0) }
        guard let best = candidates.max(by: { ($0.abr ?? 0) < ($1.abr ?? 0) }) else { return nil }
        return AudioSource(abrKbps: Int((best.abr ?? 0).rounded()), bytes: best.bytes)
    }

    // MARK: - Building the download command

    /**
     * How yt-dlp ranks the streams it may pick. Its default puts codec ahead of
     * bitrate, so at equal resolution a lean AV1 encode beats a richer VP9 or
     * H.264 one. Here, after keeping the original-language track and the
     * site's own quality ranking, it is resolution, then frame rate, then the
     * most video bits; for audio, the most channels and then the most bits.
     */
    static let formatSort = ["-S", "lang,quality,res,fps,hdr:12,vbr,channels,abr"]

    /// The browser's cookie store couldn't be read, as opposed to the site
    /// refusing the request.
    static func isCookieFailure(_ text: String) -> Bool {
        let t = text.lowercased()
        return t.contains("cookies database") || t.contains("failed to decrypt")
            || t.contains("could not copy") && t.contains("cookie")
            || (t.contains("cookie") && (t.contains("not permitted") || t.contains("permission denied")
                                         || t.contains("keyring") || t.contains("keychain")))
    }

    static func downloadArguments(
        for request: DownloadRequest, ffmpeg: String?
    ) -> [String] {
        var arguments = [
            "--ignore-config",
            "--no-color",
            "--newline",
            "--progress",
            "--progress-template", downloadTemplate,
            "--progress-template", postProcessTemplate,
            "--print", "after_move:\(finishedMarker)%(filepath)s",
            "--no-simulate",
            "--retries", "5",
            "--fragment-retries", "10",
            "--concurrent-fragments", "4",
            "--socket-timeout", "20",
            "--embed-metadata",
            "-P", request.destination,
        ] + youtubeClientArgs + formatSort

        if let ffmpeg {
            // Point at the directory: yt-dlp needs ffprobe alongside ffmpeg.
            arguments += ["--ffmpeg-location", (ffmpeg as NSString).deletingLastPathComponent]
        }

        if request.cookies != .none {
            arguments += ["--cookies-from-browser", request.cookies.rawValue]
        }

        arguments += request.wholePlaylist ? ["--yes-playlist"] : ["--no-playlist"]
        arguments += ["-o", outputTemplate(request.fileNames, playlist: request.wholePlaylist)]

        switch request.kind {
        case .video:
            arguments += videoSelectorArguments(request)
            if request.embedSubtitles {
                arguments += ["--embed-subs", "--sub-langs", "en.*,en"]
            }
            if request.embedArtwork {
                arguments += ["--embed-thumbnail"]
            }

        case .audio:
            let selector: String
            switch request.audioFormat {
            case .m4a: selector = "bestaudio[ext=m4a]/bestaudio[acodec^=mp4a]/bestaudio/best"
            case .opus: selector = "bestaudio[acodec^=opus]/bestaudio/best"
            default: selector = "bestaudio/best"
            }
            arguments += ["-f", selector, "-x", "--audio-format", request.audioFormat.rawValue]
            if request.audioFormat.supportsBitrate {
                arguments += ["--audio-quality", request.audioBitrate.rawValue]
            }
            if request.embedArtwork && request.audioFormat.supportsArtwork {
                arguments += ["--embed-thumbnail"]
            }
        }

        arguments.append(request.url)
        return arguments
    }

    private static func videoSelectorArguments(_ request: DownloadRequest) -> [String] {
        let axis = request.portrait ? "width" : "height"
        let cap: String
        switch request.quality {
        case .best: cap = ""
        case .height(let limit): cap = "[\(axis)<=\(limit)]"
        }
        if request.preferMP4 {
            // H.264 + AAC plays anywhere, at the cost of the very highest
            // resolutions on sources that only offer VP9/AV1 up there.
            return [
                "-f", "bv*\(cap)[vcodec^=avc1]+ba[acodec^=mp4a]/bv*\(cap)[ext=mp4]+ba[ext=m4a]/"
                    + "bv*\(cap)+ba/b\(cap)/b",
                "--merge-output-format", "mp4",
            ]
        }
        // Truly the best streams; MKV is the fallback container when the
        // winning codecs will not fit in MP4.
        return ["-f", "bv*\(cap)+ba/b\(cap)/b", "--merge-output-format", "mp4/mkv"]
    }

    static let fileNameChoices = [
        "{title} – {uploader}", "{uploader} – {title}", "{title}", "{title} [{id}]",
    ]

    /// Maps the Settings choice to a yt-dlp output template.
    static func outputTemplate(_ choice: String, playlist: Bool) -> String {
        let name: String
        switch choice {
        case "{title}": name = "%(title).150B"
        case "{uploader} – {title}": name = "%(uploader,channel|unknown).60B – %(title).120B"
        case "{title} [{id}]": name = "%(title).150B [%(id)s]"
        default: name = "%(title).120B – %(uploader,channel|unknown).60B"
        }
        return playlist
            ? "%(playlist_title,playlist_id,playlist)s/%(playlist_index)03d - \(name).%(ext)s"
            : "\(name).%(ext)s"
    }

    // MARK: - Interpreting output

    /// Which half of an adaptive video+audio pair the current stream is.
    enum StreamRole {
        case videoOnly
        case audioOnly
        case combined
    }

    struct ProgressUpdate {
        var status: String
        var downloadedBytes: Int64?
        var totalBytes: Int64?
        var speed: Double?
        var eta: Double?
        var playlistIndex: Int?
        var playlistTotal: Int?
        var vcodec: String?
        var acodec: String?
        var title: String?

        var fraction: Double? {
            guard let downloadedBytes, let totalBytes, totalBytes > 0 else { return nil }
            return min(1, max(0, Double(downloadedBytes) / Double(totalBytes)))
        }

        var role: StreamRole {
            let hasVideo = Self.isPresent(vcodec)
            let hasAudio = Self.isPresent(acodec)
            if hasVideo && !hasAudio { return .videoOnly }
            if hasAudio && !hasVideo { return .audioOnly }
            return .combined
        }

        private static func isPresent(_ codec: String?) -> Bool {
            guard let codec = codec?.trimmingCharacters(in: .whitespaces), !codec.isEmpty
            else { return false }
            return codec != "none" && codec != "NA" && codec != "None"
        }
    }

    enum Event {
        case progress(ProgressUpdate)
        case postProcess(stage: String)
        case finished(path: String)
        case message(String)
    }

    static func parse(line: String) -> Event? {
        let trimmed = line.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return nil }

        if let range = trimmed.range(of: progressMarker) {
            return parseProgress(String(trimmed[range.upperBound...])).map(Event.progress)
        }
        if let range = trimmed.range(of: postProcessMarker) {
            let fields = String(trimmed[range.upperBound...]).components(separatedBy: "|")
            let stage = fields.count > 1 ? fields[1] : (fields.first ?? "")
            return .postProcess(stage: friendlyStage(stage))
        }
        if let range = trimmed.range(of: finishedMarker) {
            let path = String(trimmed[range.upperBound...])
            return path.isEmpty ? nil : .finished(path: path)
        }
        if trimmed.hasPrefix("ERROR:") || trimmed.hasPrefix("WARNING:") {
            return .message(trimmed)
        }
        return nil
    }

    private static func parseProgress(_ payload: String) -> ProgressUpdate? {
        let fields = payload.components(separatedBy: "|")
        guard fields.count >= 6 else { return nil }

        func text(_ index: Int) -> String? {
            guard index < fields.count else { return nil }
            let raw = fields[index].trimmingCharacters(in: .whitespaces)
            return (raw.isEmpty || raw == "NA" || raw == "None") ? nil : raw
        }

        func number(_ index: Int) -> Double? {
            text(index).flatMap(Double.init)
        }

        // Everything from index 10 on is the title, rejoined in case it contained `|`.
        let title = fields.count > 10
            ? fields[10...].joined(separator: "|").trimmingCharacters(in: .whitespaces)
            : nil

        return ProgressUpdate(
            status: fields[0].trimmingCharacters(in: .whitespaces),
            downloadedBytes: number(1).map { Int64($0) },
            totalBytes: (number(2) ?? number(3)).map { Int64($0) },
            speed: number(4),
            eta: number(5),
            playlistIndex: number(6).map { Int($0) },
            playlistTotal: number(7).map { Int($0) },
            vcodec: text(8),
            acodec: text(9),
            title: (title?.isEmpty == false && title != "NA") ? title : nil)
    }

    private static func friendlyStage(_ raw: String) -> String {
        switch raw {
        case "Merger": return "Merging video and audio…"
        case "ExtractAudio": return "Converting audio…"
        case "VideoRemuxer", "VideoConvertor": return "Converting video…"
        case "EmbedThumbnail": return "Embedding artwork…"
        case "Metadata", "FFmpegMetadata": return "Writing tags…"
        case "EmbedSubtitle": return "Embedding subtitles…"
        case "MoveFiles": return "Finishing up…"
        default: return raw.isEmpty ? "Processing…" : "\(raw)…"
        }
    }

    /// yt-dlp errors arrive with a lot of traceback noise; keep the useful line.
    static func cleanErrorText(_ stderr: String) -> String? {
        let lines = stderr
            .components(separatedBy: .newlines)
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }

        guard var message = lines.last(where: { $0.hasPrefix("ERROR:") }) ?? lines.last
        else { return nil }

        message = message
            .replacingOccurrences(of: "ERROR: ", with: "")
            .replacingOccurrences(of: "ERROR:", with: "")

        // yt-dlp repeats itself as "<reason> (caused by <the same reason>)".
        if let repeated = message.range(of: " (caused by ") {
            message = String(message[..<repeated.lowerBound])
        }
        return message.trimmingCharacters(in: .whitespaces)
    }
}
