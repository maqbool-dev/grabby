import AppKit
import SwiftUI

struct ContentView: View {

    @EnvironmentObject private var prefs: Prefs
    @EnvironmentObject private var downloads: DownloadManager

    @State private var urlText = ""
    @State private var info: MediaInfo?
    @State private var isProbing = false
    @State private var probeError: String?
    @State private var quality: VideoQuality = .best
    @State private var kind: OutputKind = .video
    @State private var wholePlaylist = true
    @State private var toolPath: String?
    @State private var checkedForTools = false

    var body: some View {
        VStack(spacing: 0) {
            if checkedForTools && toolPath == nil {
                MissingToolBanner()
            }

            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    linkField
                    if let probeError {
                        Label(probeError, systemImage: "exclamationmark.triangle.fill")
                            .font(.callout)
                            .foregroundStyle(.red)
                            .textSelection(.enabled)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    if let info {
                        MediaCard(info: info, wholePlaylist: $wholePlaylist)
                        optionsSection(for: info)
                        downloadButton(for: info)
                    }
                }
                .padding(20)
            }
            .frame(maxHeight: info == nil ? 210 : 460)

            Divider()
            QueueSection()
        }
        .background(Color(nsColor: .windowBackgroundColor))
        .task {
            toolPath = YTDLP.ytdlpPath(preferring: prefs.ytdlpOverride)
            checkedForTools = true
        }
    }

    // MARK: - Link entry

    private var linkField: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Video link")
                .font(.subheadline.weight(.medium))
                .foregroundStyle(.secondary)

            HStack(spacing: 10) {
                TextField("https://…", text: $urlText)
                    .textFieldStyle(.roundedBorder)
                    .font(.system(size: 13))
                    .onSubmit { fetch() }

                Button {
                    pasteFromClipboard()
                } label: {
                    Image(systemName: "doc.on.clipboard")
                }
                .help("Paste the link on the clipboard and fetch it")

                Button(action: fetch) {
                    if isProbing {
                        ProgressView()
                            .controlSize(.small)
                            .frame(width: 44)
                    } else {
                        Text("Fetch").frame(width: 44)
                    }
                }
                .buttonStyle(.borderedProminent)
                .disabled(isProbing || urlText.trimmingCharacters(in: .whitespaces).isEmpty)
                .keyboardShortcut(.return, modifiers: .command)
            }

            Text("Works with YouTube, Vimeo, X, TikTok, Twitch, SoundCloud and "
                 + "hundreds of other sites yt-dlp supports.")
                .font(.caption)
                .foregroundStyle(.tertiary)
        }
    }

    // MARK: - Options

    @ViewBuilder
    private func optionsSection(for info: MediaInfo) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Picker("", selection: $kind) {
                ForEach(OutputKind.allCases) { option in
                    Label(option.label, systemImage: option.symbol).tag(option)
                }
            }
            .pickerStyle(.segmented)
            .labelsHidden()
            .frame(maxWidth: 260)

            if kind == .video {
                videoOptions(for: info)
            } else {
                audioOptions
            }

            destinationRow
        }
    }

    @ViewBuilder
    private func videoOptions(for info: MediaInfo) -> some View {
        HStack(spacing: 16) {
            Picker("Quality", selection: $quality) {
                Text("Best available").tag(VideoQuality.best)
                if !info.tiers.isEmpty {
                    Divider()
                    ForEach(info.tiers) { tier in
                        Text(tierLabel(tier)).tag(VideoQuality.height(tier.height))
                    }
                }
            }
            .frame(maxWidth: 280)

            Toggle("Prefer MP4 / H.264", isOn: $prefs.preferMP4)
                .help("Forces a widely compatible container and codec. May cap the "
                      + "resolution on sources that only offer VP9 or AV1 at the top end.")

            Spacer()
        }

        HStack(spacing: 16) {
            Toggle("Embed subtitles", isOn: $prefs.embedSubtitles)
            Toggle("Embed thumbnail", isOn: $prefs.embedArtwork)
            Spacer()
        }
        .font(.callout)

        if !info.hasVideoStreams {
            Label("This link has no video streams — try Audio only.",
                  systemImage: "info.circle")
                .font(.caption)
                .foregroundStyle(.secondary)
        } else if !prefs.preferMP4 {
            Label("Saves as MP4 when possible, or MKV when the highest-quality streams "
                  + "can't go in an MP4. Turn on Prefer MP4 for files QuickTime always opens.",
                  systemImage: "info.circle")
                .font(.caption)
                .foregroundStyle(.tertiary)
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    @ViewBuilder
    private var audioOptions: some View {
        HStack(spacing: 16) {
            Picker("Format", selection: $prefs.audioFormat) {
                ForEach(AudioFormat.allCases) { format in
                    Text(format.label).tag(format)
                }
            }
            .frame(maxWidth: 230)

            if prefs.audioFormat.supportsBitrate {
                Picker("Bitrate", selection: $prefs.audioBitrate) {
                    ForEach(AudioBitrate.allCases) { rate in
                        Text(rate.label).tag(rate)
                    }
                }
                .frame(maxWidth: 200)
            }

            Spacer()
        }

        HStack {
            Toggle("Embed artwork and tags", isOn: $prefs.embedArtwork)
                .disabled(!prefs.audioFormat.supportsArtwork)
                .font(.callout)
            Spacer()
        }
    }

    private var destinationRow: some View {
        HStack(spacing: 8) {
            Image(systemName: "folder")
                .foregroundStyle(.secondary)
            Text((prefs.destination as NSString).abbreviatingWithTildeInPath)
                .font(.callout)
                .foregroundStyle(.secondary)
                .lineLimit(1)
                .truncationMode(.middle)
            Button("Change…") { chooseDestination() }
                .buttonStyle(.link)
            Spacer()
        }
    }

    private func downloadButton(for info: MediaInfo) -> some View {
        HStack {
            Button {
                startDownload(info)
            } label: {
                Label(buttonTitle(for: info), systemImage: "arrow.down.circle.fill")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .disabled(toolPath == nil)
        }
    }

    private func buttonTitle(for info: MediaInfo) -> String {
        if info.isPlaylist && wholePlaylist {
            return "Download \(info.playlistCount) items"
        }
        return kind == .audio ? "Download audio" : "Download video"
    }

    private func tierLabel(_ tier: VideoTier) -> String {
        var text = tier.label
        if let friendly = tier.friendlyName { text += " · \(friendly)" }
        if let bytes = tier.estimatedBytes, bytes > 0 {
            text += "  (~\(Pretty.bytes(bytes)))"
        }
        return text
    }

    // MARK: - Actions

    private func pasteFromClipboard() {
        guard let text = NSPasteboard.general.string(forType: .string)?
            .trimmingCharacters(in: .whitespacesAndNewlines), !text.isEmpty else { return }
        urlText = text
        fetch()
    }

    private func fetch() {
        let target = urlText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !target.isEmpty, !isProbing else { return }

        guard let tool = YTDLP.ytdlpPath(preferring: prefs.ytdlpOverride) else {
            probeError = RunnerError.toolMissing("yt-dlp").localizedDescription
            return
        }
        toolPath = tool

        isProbing = true
        probeError = nil

        Task {
            do {
                let result = try await YTDLP.probe(
                    url: target, tool: tool, cookies: prefs.cookieSource)
                info = result
                quality = .best
                wholePlaylist = result.isPlaylist
                if !result.hasVideoStreams { kind = .audio }
            } catch {
                info = nil
                probeError = error.localizedDescription
            }
            isProbing = false
        }
    }

    private func startDownload(_ info: MediaInfo) {
        let request = DownloadRequest(
            url: info.requestedURL,
            kind: kind,
            quality: quality,
            audioFormat: prefs.audioFormat,
            audioBitrate: prefs.audioBitrate,
            preferMP4: prefs.preferMP4,
            embedSubtitles: prefs.embedSubtitles,
            embedArtwork: prefs.embedArtwork,
            wholePlaylist: info.isPlaylist && wholePlaylist,
            destination: prefs.destination,
            cookies: prefs.cookieSource,
            displayTitle: info.title,
            displaySubtitle: info.subtitle,
            thumbnailURL: info.thumbnailURL)

        downloads.enqueue(request)
    }

    private func chooseDestination() {
        let panel = NSOpenPanel()
        panel.canChooseDirectories = true
        panel.canChooseFiles = false
        panel.canCreateDirectories = true
        panel.prompt = "Choose"
        panel.directoryURL = URL(fileURLWithPath: prefs.destination)
        if panel.runModal() == .OK, let url = panel.url {
            prefs.destination = url.path
        }
    }
}

// MARK: - Pieces

private struct MissingToolBanner: View {
    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
            VStack(alignment: .leading, spacing: 2) {
                Text("yt-dlp was not found").font(.callout.weight(.semibold))
                Text("Install it with `brew install yt-dlp ffmpeg`, then reopen this app — "
                     + "or set the path in Settings.")
                    .font(.caption)
            }
            Spacer()
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.orange.opacity(0.18))
        .foregroundStyle(.primary)
    }
}

struct MediaCard: View {

    let info: MediaInfo
    @Binding var wholePlaylist: Bool

    var body: some View {
        HStack(alignment: .top, spacing: 14) {
            Thumbnail(url: info.thumbnailURL, width: 160, height: 90)

            VStack(alignment: .leading, spacing: 6) {
                Text(info.title)
                    .font(.headline)
                    .lineLimit(2)
                    .fixedSize(horizontal: false, vertical: true)

                Text(info.subtitle)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)

                if info.isLive {
                    Label("Live stream — the download continues until you stop it.",
                          systemImage: "dot.radiowaves.left.and.right")
                        .font(.caption)
                        .foregroundStyle(.orange)
                }

                if info.isPlaylist {
                    Toggle(isOn: $wholePlaylist) {
                        Text("Download the whole playlist (\(info.playlistCount) items)")
                            .font(.callout)
                    }
                    .padding(.top, 2)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(14)
        .background(
            RoundedRectangle(cornerRadius: 10)
                .fill(Color(nsColor: .controlBackgroundColor)))
    }
}

struct Thumbnail: View {

    let url: URL?
    var width: CGFloat
    var height: CGFloat

    var body: some View {
        RoundedRectangle(cornerRadius: 6)
            .fill(Color(nsColor: .separatorColor).opacity(0.4))
            .frame(width: width, height: height)
            .overlay {
                if let url {
                    AsyncImage(url: url) { image in
                        image.resizable().aspectRatio(contentMode: .fill)
                    } placeholder: {
                        ProgressView().controlSize(.small)
                    }
                } else {
                    Image(systemName: "film")
                        .foregroundStyle(.secondary)
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: 6))
    }
}
