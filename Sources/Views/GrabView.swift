import AppKit
import SwiftUI

/// One row of the format sheet.
struct FormatOption: Identifiable, Equatable {
    let id: String
    let label: String
    let tag: String
    let sub: String
    let bytes: Int64
}

/// "New grab": the link's preview beside the format sheet.
struct GrabView: View {
    let target: AppModel.GrabTarget

    @EnvironmentObject private var prefs: Prefs
    @EnvironmentObject private var downloads: DownloadManager
    @EnvironmentObject private var model: AppModel
    @Environment(\.accent) private var accent

    @State private var mode: OutputKind = .video
    @State private var pickedVideo = "best"
    @State private var pickedAudio = AudioFormat.mp3.rawValue
    @State private var wholePlaylist = true

    private var info: MediaInfo { target.info }

    var body: some View {
        ZStack(alignment: .topLeading) {
            D.ground
            // Ambient colour pulled from the clip's own frame.
            Thumb(url: info.thumbnailURL)
                .frame(width: 640, height: 560)
                .saturation(1.4).blur(radius: 60).opacity(0.30)
                .offset(x: -100, y: -100)
                .allowsHitTesting(false)
            LinearGradient(stops: [.init(color: D.ground.opacity(0.25), location: 0),
                                   .init(color: D.ground.opacity(0.85), location: 0.45),
                                   .init(color: D.ground, location: 0.7)],
                           startPoint: .top, endPoint: .bottom)

            VStack(spacing: 0) {
                topBar
                ScrollView {
                    HStack(alignment: .top, spacing: 36) {
                        preview.frame(width: 300)
                        sheet.frame(maxWidth: 480)
                    }
                    .padding(.horizontal, 32).padding(.top, 18).padding(.bottom, 32)
                    .frame(maxWidth: 900)
                    .frame(maxWidth: .infinity)
                }
                .scrollIndicators(.never)
            }
        }
        .ignoresSafeArea()
        .onAppear(perform: setDefaults)
    }

    // MARK: Top bar

    private var topBar: some View {
        HStack {
            glassButton(.close, "Close (Esc)") { model.grab = nil }
                .keyboardShortcut(.cancelAction)
            Spacer()
            Eyebrow(text: "New grab", color: D.text2)
            Spacer()
            glassButton(.external, "Open the original post") {
                if let url = URL(string: info.requestedURL) { NSWorkspace.shared.open(url) }
            }
        }
        .padding(.horizontal, 24)
        .padding(.top, 40)
    }

    private func glassButton(_ icon: GIcon, _ label: String, action: @escaping () -> Void) -> some View {
        IconBox(symbol: icon, label: label, iconSize: 18, radius: 22,
                background: .white.opacity(0.08), border: .white.opacity(0.10), action: action)
    }

    // MARK: Preview

    private var preview: some View {
        VStack(alignment: .leading, spacing: 16) {
            ZStack {
                Thumb(url: info.thumbnailURL)
                Circle().fill(Color(hex: 0x08080A).opacity(0.55)).frame(width: 52, height: 52)
                    .overlay(GIconView(icon: .play, color: .white).frame(width: 20, height: 20))
            }
            .frame(width: info.portrait ? 210 : 300, height: info.portrait ? 280 : 170)
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            .shadow(color: .black.opacity(0.5), radius: 20, y: 12)

            HStack(spacing: 7) {
                PlatformBadge(platform: info.platform)
                Text("\(info.platform?.label ?? info.sourceName ?? "Link") · \(kindOf(info.requestedURL, hasVideo: info.hasVideoStreams))")
                    .font(GFont.inter(12.5)).foregroundStyle(D.text2)
            }
            Text(info.title).font(GFont.grotesk(24, 600)).tracking(-0.6).foregroundStyle(D.text)
                .lineLimit(4).fixedSize(horizontal: false, vertical: true)
            if let uploader = info.uploader, !uploader.isEmpty {
                Text(uploader).sub(D.text3)
            }
            HStack(spacing: 6) {
                if info.isLive { chip("LIVE", color: D.errorText) }
                let duration = Pretty.duration(info.duration)
                if !duration.isEmpty { chip(duration) }
                if let best = info.best, best.width > 0 { chip("\(best.width)×\(best.height)") }
                if info.isPlaylist { chip("\(info.playlistCount) items") }
            }
        }
    }

    private func chip(_ text: String, color: Color = D.text2) -> some View {
        Text(text).font(GFont.mono(11, 500)).foregroundStyle(color)
            .padding(.horizontal, 8).padding(.vertical, 4)
            .background(RoundedRectangle(cornerRadius: 8).fill(.white.opacity(0.07)))
    }

    // MARK: Format sheet

    private var sheet: some View {
        let options = mode == .video ? videoOptions : audioOptions
        let picked = mode == .video ? pickedVideo : pickedAudio
        let chosen = options.first { $0.id == picked } ?? options.first

        return VStack(alignment: .leading, spacing: 0) {
            modeToggle

            VStack(spacing: 8) {
                ForEach(options) { option in
                    OptionRow(option: option, selected: option.id == chosen?.id) {
                        if mode == .video { pickedVideo = option.id } else { pickedAudio = option.id }
                    }
                }
            }
            .padding(.top, 14)

            if info.isPlaylist {
                Button { wholePlaylist.toggle() } label: {
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("Whole playlist").itemMedium()
                            Text("\(info.playlistCount) items, in their own folder").sub()
                        }
                        Spacer()
                        GSwitch(on: wholePlaylist)
                    }
                    .padding(.horizontal, 16).frame(height: 64)
                    .background(RoundedRectangle(cornerRadius: 18).fill(D.option))
                    .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(D.lineStrong, lineWidth: 1))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .padding(.top, 8)
            }

            HStack(spacing: 10) {
                GIconView(icon: .folder, color: D.muted).frame(width: 18, height: 18)
                Text("Save to").font(GFont.inter(13)).foregroundStyle(D.muted)
                Text((prefs.destination as NSString).abbreviatingWithTildeInPath)
                    .font(GFont.mono(12.5)).foregroundStyle(D.text).lineLimit(1).truncationMode(.head)
                Spacer(minLength: 8)
                Button("Change") { chooseFolder() }
                    .buttonStyle(.plain)
                    .font(GFont.inter(13.5, 600)).foregroundStyle(accent)
            }
            .padding(.horizontal, 4).frame(height: 44)
            .padding(.top, 12)

            ctaButton(chosen)
                .padding(.top, 8)
        }
        .padding(.horizontal, 20).padding(.top, 20).padding(.bottom, 22)
        .background(RoundedRectangle(cornerRadius: 32, style: .continuous).fill(D.sheet))
        .overlay(RoundedRectangle(cornerRadius: 32, style: .continuous).strokeBorder(D.lineNav, lineWidth: 1))
        .shadow(color: .black.opacity(0.6), radius: 40, y: 20)
    }

    private var modeToggle: some View {
        HStack(spacing: 4) {
            modeTab(.video, icon: .video, label: "Video", enabled: info.hasVideoStreams)
            modeTab(.audio, icon: .music, label: "Audio only", enabled: true)
        }
        .padding(4).frame(height: 52)
        .background(RoundedRectangle(cornerRadius: 17).fill(D.ground))
        .overlay(RoundedRectangle(cornerRadius: 17).strokeBorder(Color(hex: 0x222226), lineWidth: 1))
    }

    private func modeTab(_ kind: OutputKind, icon: GIcon, label: String, enabled: Bool) -> some View {
        let selected = mode == kind
        let fg = !enabled ? D.faint : selected ? D.text : D.text3
        return Button { mode = kind } label: {
            HStack(spacing: 8) {
                GIconView(icon: icon, color: fg).frame(width: 17, height: 17)
                Text(label).font(GFont.inter(14.5, 600)).foregroundStyle(fg)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(RoundedRectangle(cornerRadius: 13).fill(selected ? D.chip : .clear))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }

    private func ctaButton(_ chosen: FormatOption?) -> some View {
        Button { if let chosen { download(chosen) } } label: {
            HStack(spacing: 10) {
                GIconView(icon: .grab, color: D.ink).frame(width: 20, height: 20)
                Text(mode == .video ? "Download video" : "Download audio")
                    .font(GFont.grotesk(17, 700)).foregroundStyle(D.ink)
                if let bytes = chosen?.bytes, bytes > 0 {
                    Text("· \(Pretty.bytes(bytes))").font(GFont.mono(13, 500)).foregroundStyle(D.ink.opacity(0.7))
                }
            }
            .frame(maxWidth: .infinity).frame(height: 60)
            .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(accent))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .keyboardShortcut(.defaultAction)
        .disabled(chosen == nil)
    }

    // MARK: Options

    private var plan: FormatPlan { FormatPlan(info: info, prefs: prefs) }
    private var videoOptions: [FormatOption] { plan.videoOptions }
    private var audioOptions: [FormatOption] { plan.audioOptions }

    private func setDefaults() {
        mode = info.hasVideoStreams ? target.mode : .audio
        wholePlaylist = info.isPlaylist
        pickedVideo = plan.defaultVideo
        pickedAudio = plan.defaultAudio
    }

    private func chooseFolder() {
        let panel = NSOpenPanel()
        panel.canChooseDirectories = true
        panel.canChooseFiles = false
        panel.canCreateDirectories = true
        panel.prompt = "Save Here"
        panel.directoryURL = URL(fileURLWithPath: prefs.destination)
        if panel.runModal() == .OK, let url = panel.url { prefs.destination = url.path }
    }

    private func download(_ chosen: FormatOption) {
        downloads.enqueue(plan.request(mode: mode, option: chosen, wholePlaylist: wholePlaylist))
        model.grab = nil
        model.tab = .home
    }
}

/**
 * What the format sheet offers for one link, and the request each row makes.
 * Shared with grabby://download, which takes the Settings defaults directly.
 */
@MainActor
struct FormatPlan {
    let info: MediaInfo
    let prefs: Prefs

    /// The tallest H.264 encode the source has, if any.
    var h264Max: Int? { info.tiers.first(where: { $0.codecName == "H.264" })?.shortSide }

    /**
     * Prefer MP4 asks for H.264 where it exists. Above the tallest H.264 encode
     * (YouTube's 2K and 4K are VP9/AV1 only) it would silently fall back to a
     * smaller size, so those tiers are fetched in their own codec instead.
     */
    func usesH264(_ shortSide: Int) -> Bool {
        guard prefs.preferMP4, let h264Max else { return false }
        return shortSide <= h264Max
    }

    var videoOptions: [FormatOption] {
        let tiers = info.tiers
        guard let best = tiers.first else { return [] }
        var bestSub = [best.friendlyName, "highest resolution and bitrate"].compactMap { $0 }.joined(separator: " · ")
        if usesH264(best.shortSide) { bestSub += " · MP4" } else if best.shortSide > 1080 { bestSub += " · VP9/AV1" }
        var options = [FormatOption(id: "best", label: "Best", tag: best.label, sub: bestSub,
                                    bytes: best.estimatedBytes ?? 0)]
        for tier in tiers.dropFirst().filter({ $0.shortSide >= 360 }).prefix(5) {
            var parts: [String] = []
            if tier.shortSide <= 360 {
                parts = ["Data saver"]
            } else if usesH264(tier.shortSide) {
                parts = ["MP4", "H.264"]
            } else if tier.shortSide > 1080 {
                parts = ["VP9/AV1 — plays in VLC, IINA, browsers"]
            }
            if tier.shortSide > 360, let fps = tier.fps, fps > 40 { parts.append("\(Int(fps.rounded())) fps") }
            options.append(FormatOption(id: String(tier.shortSide), label: tier.label, tag: tier.friendlyName ?? "",
                                        sub: parts.isEmpty ? "Smaller file" : parts.joined(separator: " · "),
                                        bytes: tier.estimatedBytes ?? 0))
        }
        return options
    }

    var audioOptions: [FormatOption] {
        let seconds = info.duration ?? 0
        let kbps: Int = {
            switch prefs.audioBitrate {
            case .best: return 245          // LAME V0 averages about this
            case .k320: return 320
            case .k256: return 256
            case .k192: return 192
            case .k128: return 128
            }
        }()
        var options = [FormatOption(id: AudioFormat.mp3.rawValue, label: "MP3",
                                    tag: prefs.audioBitrate == .best ? "V0" : "\(kbps)k",
                                    sub: "Plays everywhere", bytes: Int64(seconds * Double(kbps) * 125))]
        if let m4a = info.m4a {
            options.append(FormatOption(id: AudioFormat.m4a.rawValue, label: "M4A", tag: m4a.abrKbps > 0 ? "\(m4a.abrKbps)k" : "",
                                        sub: "Original stream, no re-encode", bytes: m4a.bytes ?? 0))
        }
        if let opus = info.opus {
            options.append(FormatOption(id: AudioFormat.opus.rawValue, label: "OPUS", tag: opus.abrKbps > 0 ? "\(opus.abrKbps)k" : "",
                                        sub: "Smallest file at this quality", bytes: opus.bytes ?? 0))
        }
        options.append(FormatOption(id: AudioFormat.flac.rawValue, label: "FLAC", tag: "Lossless",
                                    sub: "Bit-exact copy of the decoded audio · large", bytes: 0))
        options.append(FormatOption(id: AudioFormat.wav.rawValue, label: "WAV", tag: "",
                                    sub: "Uncompressed, for editing · largest", bytes: Int64(seconds * 1536 * 125)))
        return options
    }

    /// The Settings default: "Best" whenever the source tops out at or below it.
    var defaultVideo: String {
        guard let want = Int(prefs.videoQuality.replacingOccurrences(of: "p", with: "")),
              let top = info.best?.shortSide, top > want else { return "best" }
        return videoOptions.first { Int($0.id).map { $0 <= want } ?? false }?.id ?? "best"
    }

    var defaultAudio: String {
        audioOptions.contains { $0.id == prefs.audioFormat.rawValue } ? prefs.audioFormat.rawValue : AudioFormat.mp3.rawValue
    }

    /// The row a Settings-default grab would pick.
    func defaultOption(for mode: OutputKind) -> FormatOption? {
        let options = mode == .video ? videoOptions : audioOptions
        let id = mode == .video ? defaultVideo : defaultAudio
        return options.first { $0.id == id } ?? options.first
    }

    func request(mode: OutputKind, option: FormatOption, wholePlaylist: Bool) -> DownloadRequest {
        let label: String
        if mode == .video {
            label = option.id == "best" ? option.tag : option.label
        } else {
            label = option.tag.isEmpty ? option.label : "\(option.label) \(option.tag)"
        }
        let size = option.id == "best" ? (info.best?.shortSide ?? 0) : (Int(option.id) ?? 0)
        return DownloadRequest(
            url: info.requestedURL,
            kind: mode,
            quality: option.id == "best" ? .best : .height(size),
            audioFormat: AudioFormat(rawValue: option.id) ?? .mp3,
            audioBitrate: prefs.audioBitrate,
            preferMP4: usesH264(size),
            embedSubtitles: prefs.embedSubtitles,
            embedArtwork: prefs.embedArtwork,
            wholePlaylist: info.isPlaylist && wholePlaylist,
            destination: prefs.destination,
            cookies: CookieStatus.shared.effective,
            portrait: info.portrait,
            fileNames: prefs.fileNames,
            qualityLabel: label,
            expectedBytes: option.bytes,
            platform: info.platform,
            durationSec: info.duration,
            displayTitle: info.title,
            displaySubtitle: info.subtitle,
            thumbnailURL: info.thumbnailURL)
    }
}

private struct OptionRow: View {
    var option: FormatOption
    var selected: Bool
    var action: () -> Void
    @Environment(\.accent) private var accent

    var body: some View {
        Button(action: action) {
            HStack(spacing: 14) {
                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 8) {
                        Text(option.label).font(GFont.grotesk(17, 600)).foregroundStyle(D.text)
                        if !option.tag.isEmpty {
                            Text(option.tag).font(GFont.mono(10.5, 600)).foregroundStyle(D.text2)
                                .padding(.horizontal, 6).padding(.vertical, 2)
                                .background(RoundedRectangle(cornerRadius: 6).fill(D.chip))
                        }
                    }
                    Text(option.sub).sub().lineLimit(1)
                }
                Spacer(minLength: 8)
                if option.bytes > 0 {
                    Text(Pretty.bytes(option.bytes)).font(GFont.mono(12.5, 500)).foregroundStyle(D.text3)
                }
                Circle().strokeBorder(selected ? accent : D.ring, lineWidth: 2)
                    .frame(width: 22, height: 22)
                    .overlay { if selected { Circle().fill(accent).frame(width: 10, height: 10) } }
            }
            .padding(.horizontal, 16).frame(height: 64)
            .background(RoundedRectangle(cornerRadius: 18).fill(selected ? accent.opacity(0.08) : D.option))
            .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(selected ? accent : D.lineStrong, lineWidth: 1.5))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}
