import AppKit
import SwiftUI

private let videoQualities = ["Best available", "2160p", "1440p", "1080p", "720p", "480p"]

struct SettingsView: View {
    @EnvironmentObject private var prefs: Prefs
    @Environment(\.accent) private var accent

    @State private var ytdlpPath: String?
    @State private var ffmpegPath: String?
    @State private var ytdlpVersion: String?
    @State private var updatingEngine = false
    @State private var engineNote: String?
    @ObservedObject private var cookies = CookieStatus.shared

    var body: some View {
        Page {
            Text("Settings").pageTitle()

            group("Downloads") {
                MenuRow(title: "Video quality", value: prefs.videoQuality, sub: "Preselected in the format sheet") {
                    ForEach(videoQualities, id: \.self) { q in pick(q, current: prefs.videoQuality) { prefs.videoQuality = q } }
                }
                divider
                MenuRow(title: "Audio format", value: prefs.audioFormat.label, sub: "For Audio only grabs") {
                    ForEach(AudioFormat.allCases) { f in pick(f.label, current: prefs.audioFormat.label) { prefs.audioFormat = f } }
                }
                divider
                MenuRow(title: "MP3 quality", value: mp3Name(prefs.audioBitrate),
                        sub: "M4A and Opus keep the source's own stream") {
                    ForEach(AudioBitrate.allCases) { b in
                        pick(mp3Name(b), current: mp3Name(prefs.audioBitrate)) { prefs.audioBitrate = b }
                    }
                }
                divider
                ValueRow(title: "Save to", value: (prefs.destination as NSString).abbreviatingWithTildeInPath, mono: true) {
                    chooseFolder()
                }
                divider
                MenuRow(title: "File names", value: prefs.fileNames, mono: true) {
                    ForEach(YTDLP.fileNameChoices, id: \.self) { c in pick(c, current: prefs.fileNames) { prefs.fileNames = c } }
                }
            }

            group("Automation") {
                SwitchRow(title: "Watch clipboard", sub: "Show a ready-to-grab card when you copy a link",
                          on: $prefs.watchClipboard)
                divider
                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Parallel downloads").itemMedium()
                        Text("Others wait in the queue").sub()
                    }
                    Spacer()
                    HStack(spacing: 6) {
                        IconBox(symbol: .minus, label: "Fewer parallel downloads", size: 36, iconSize: 15, radius: 11,
                                background: D.raised, border: D.lineRaised) {
                            prefs.maxConcurrentDownloads = max(1, prefs.maxConcurrentDownloads - 1)
                        }
                        Text("\(prefs.maxConcurrentDownloads)").font(GFont.grotesk(18, 600)).foregroundStyle(D.text)
                            .monospacedDigit().frame(width: 30)
                        IconBox(symbol: .plus, label: "More parallel downloads", size: 36, iconSize: 15, radius: 11,
                                background: D.raised, border: D.lineRaised) {
                            prefs.maxConcurrentDownloads = min(5, prefs.maxConcurrentDownloads + 1)
                        }
                    }
                }
                .padding(.horizontal, 18).frame(minHeight: 68)
                divider
                SwitchRow(title: "Sound when done", sub: "A chime when a download lands", on: $prefs.playSoundOnFinish)
            }

            Eyebrow(text: "Accent").padding(.horizontal, 4).padding(.top, 28).padding(.bottom, 10)
            HStack(spacing: 10) {
                ForEach(Accent.allCases) { a in
                    let on = prefs.accent == a
                    Button { prefs.accent = a } label: {
                        HStack(spacing: 10) {
                            Circle().fill(a.color).frame(width: 22, height: 22)
                                .overlay { if on { GIconView(icon: .check, color: D.ink).frame(width: 13, height: 13) } }
                            Text(a.label).font(GFont.inter(14, 600)).foregroundStyle(on ? D.text : D.text3)
                        }
                        .frame(maxWidth: .infinity).frame(height: 54)
                        .background(RoundedRectangle(cornerRadius: 16).fill(on ? a.color.opacity(0.08) : D.card))
                        .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(on ? a.color : D.line, lineWidth: on ? 1.5 : 1))
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }

            group("Engine") {
                MenuRow(title: "Browser cookies",
                        value: prefs.cookieSource == .none ? "None"
                            : prefs.cookieSource.label + (cookies.problem != nil ? " — can't read" : ""),
                        sub: "Your signed-in session — fixes most 403 and sign-in errors") {
                    ForEach(CookieSource.allCases) { c in
                        pick(c.label, current: prefs.cookieSource.label) { prefs.cookieSource = c; cookies.reset() }
                    }
                }
                divider
                SwitchRow(title: "Prefer MP4 / H.264", sub: "Plays anywhere; can cap the top resolution", on: $prefs.preferMP4)
                divider
                SwitchRow(title: "Embed subtitles", sub: "English tracks, when the video has them", on: $prefs.embedSubtitles)
                divider
                SwitchRow(title: "Embed cover art", sub: "The thumbnail, inside the file", on: $prefs.embedArtwork)
                divider
                toolRow("yt-dlp", path: ytdlpPath, version: ytdlpVersion, override: $prefs.ytdlpOverride,
                        missing: "Not found — brew install yt-dlp", update: true)
                divider
                toolRow("ffmpeg", path: ffmpegPath, version: nil, override: $prefs.ffmpegOverride,
                        missing: "Not found — brew install ffmpeg")
            }

            Text("Grabby \(Bundle.main.shortVersion) · Only download content you have the rights to save.")
                .sub(D.faint).padding(.horizontal, 4).padding(.top, 24)
        }
        .task(id: prefs.ytdlpOverride + "|" + prefs.ffmpegOverride) { await refreshTools() }
    }

    // MARK: Pieces

    private func mp3Name(_ b: AudioBitrate) -> String { b == .best ? "Best (VBR V0)" : b.label }

    private var divider: some View { Rectangle().fill(D.line).frame(height: 1).padding(.leading, 18) }

    private func group<Content: View>(_ title: String, @ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Eyebrow(text: title).padding(.horizontal, 4)
            VStack(spacing: 0) { content() }.darkCard()
        }
        .padding(.top, 28)
    }

    private func pick(_ label: String, current: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            if label == current { Label(label, systemImage: "checkmark") } else { Text(label) }
        }
    }

    private func toolRow(_ name: String, path: String?, version: String?, override: Binding<String>,
                         missing: String, update: Bool = false) -> some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 8) {
                    Text(name).itemMedium()
                    if let version { Text(version).font(GFont.mono(11, 500)).foregroundStyle(D.text3) }
                }
                Text(path.map { ($0 as NSString).abbreviatingWithTildeInPath } ?? missing)
                    .font(GFont.mono(11.5)).foregroundStyle(path == nil ? D.errorText : D.muted)
                    .lineLimit(1).truncationMode(.middle)
                if update, let engineNote {
                    Text(engineNote).sub(D.text3).fixedSize(horizontal: false, vertical: true)
                }
            }
            Spacer()
            if update, let path {
                if updatingEngine {
                    Spinner().frame(width: 34, height: 34)
                } else {
                    Button { Task { await updateEngine(path) } } label: {
                        Text("Update").font(GFont.inter(13, 600)).foregroundStyle(D.text)
                            .padding(.horizontal, 12).frame(height: 34)
                            .background(RoundedRectangle(cornerRadius: 11).fill(D.raised))
                            .overlay(RoundedRectangle(cornerRadius: 11).strokeBorder(D.lineRaised, lineWidth: 1))
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .help("Sites change often; a current yt-dlp keeps 2K/4K and fast downloads working")
                }
            }
            Menu {
                Button("Choose…") { chooseTool(name, into: override) }
                if !override.wrappedValue.isEmpty { Button("Use the one on PATH") { override.wrappedValue = "" } }
                if let path {
                    Button("Show in Finder") {
                        NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath: path)])
                    }
                }
            } label: {
                Text(override.wrappedValue.isEmpty ? "Auto" : "Custom").font(GFont.inter(13, 600)).foregroundStyle(D.text)
                    .padding(.horizontal, 12).frame(height: 34)
                    .background(RoundedRectangle(cornerRadius: 11).fill(D.raised))
                    .overlay(RoundedRectangle(cornerRadius: 11).strokeBorder(D.lineRaised, lineWidth: 1))
            }
            .menuStyle(.button).buttonStyle(.plain).menuIndicator(.hidden).fixedSize()
        }
        .padding(.horizontal, 18).frame(minHeight: 68)
    }

    // MARK: Actions

    private func refreshTools() async {
        let y = YTDLP.ytdlpPath(preferring: prefs.ytdlpOverride)
        ytdlpPath = y
        ffmpegPath = YTDLP.ffmpegPath(preferring: prefs.ffmpegOverride)
        ytdlpVersion = nil
        if let y { ytdlpVersion = await YTDLP.version(at: y) }
    }

    /// Homebrew installs must be upgraded through brew; yt-dlp's own -U covers the rest.
    private func updateEngine(_ path: String) async {
        updatingEngine = true
        engineNote = nil
        defer { updatingEngine = false }
        let before = ytdlpVersion
        let resolved = (try? FileManager.default.destinationOfSymbolicLink(atPath: path)) ?? path
        let viaBrew = path.hasPrefix("/opt/homebrew/") || resolved.contains("/Cellar/")
        let result: CapturedOutput?
        if viaBrew, let brew = ToolLocator.find("brew") {
            result = try? await Runner.capture(brew, ["upgrade", "yt-dlp"])
        } else {
            result = try? await Runner.capture(path, ["-U"])
        }
        await refreshTools()
        if let result, result.exitCode == 0 {
            engineNote = ytdlpVersion != before ? "Updated to \(ytdlpVersion ?? "the latest")." : "Already the latest version."
        } else {
            let detail = result.flatMap { YTDLP.cleanErrorText($0.stderr) }
            engineNote = "Couldn't update" + (detail.map { ": \($0)" } ?? ".")
                + (viaBrew ? " In Terminal: brew upgrade yt-dlp" : "")
        }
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

    private func chooseTool(_ name: String, into binding: Binding<String>) {
        let panel = NSOpenPanel()
        panel.canChooseFiles = true
        panel.canChooseDirectories = false
        panel.message = "Choose the \(name) executable"
        panel.directoryURL = URL(fileURLWithPath: "/opt/homebrew/bin")
        if panel.runModal() == .OK, let url = panel.url { binding.wrappedValue = url.path }
    }
}

// MARK: - Rows

private struct MenuRow<Items: View>: View {
    var title: String
    var value: String
    var sub: String? = nil
    var mono = false
    @ViewBuilder var items: Items

    var body: some View {
        Menu { items } label: {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).itemMedium()
                    if let sub { Text(sub).sub() }
                }
                Spacer(minLength: 12)
                Text(value).font(mono ? GFont.mono(12.5) : GFont.inter(14)).foregroundStyle(D.text3).lineLimit(1)
                GIconView(icon: .chevron, color: D.faint).frame(width: 14, height: 14)
            }
            .padding(.horizontal, 18).frame(minHeight: 64)
            .contentShape(Rectangle())
        }
        .menuStyle(.button).buttonStyle(.plain).menuIndicator(.hidden)
    }
}

private struct ValueRow: View {
    var title: String
    var value: String
    var mono = false
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Text(title).itemMedium()
                Spacer(minLength: 12)
                Text(value).font(mono ? GFont.mono(12.5) : GFont.inter(14)).foregroundStyle(D.text3)
                    .lineLimit(1).truncationMode(.head)
                GIconView(icon: .chevron, color: D.faint).frame(width: 14, height: 14)
            }
            .padding(.horizontal, 18).frame(minHeight: 64)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

private struct SwitchRow: View {
    var title: String
    var sub: String
    @Binding var on: Bool

    var body: some View {
        Button { on.toggle() } label: {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(title).itemMedium()
                    Text(sub).sub()
                }
                Spacer(minLength: 12)
                GSwitch(on: on)
            }
            .padding(.horizontal, 18).frame(minHeight: 68)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityValue(on ? "On" : "Off")
    }
}

extension Bundle {
    var shortVersion: String { infoDictionary?["CFBundleShortVersionString"] as? String ?? "" }
}
