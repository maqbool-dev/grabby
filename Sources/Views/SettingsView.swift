import AppKit
import SwiftUI

struct SettingsView: View {

    @EnvironmentObject private var prefs: Prefs

    @State private var ytdlpVersion: String?
    @State private var resolvedYTDLP: String?
    @State private var resolvedFFmpeg: String?

    var body: some View {
        TabView {
            general.tabItem { Label("General", systemImage: "gearshape") }
            tools.tabItem { Label("Tools", systemImage: "wrench.and.screwdriver") }
        }
        .frame(width: 520, height: 340)
        .task { await refreshToolInfo() }
    }

    // MARK: - General

    private var general: some View {
        Form {
            Section {
                LabeledContent("Save to") {
                    HStack {
                        Text((prefs.destination as NSString).abbreviatingWithTildeInPath)
                            .lineLimit(1)
                            .truncationMode(.middle)
                        Button("Change…") { chooseDestination() }
                    }
                }
            }

            Section {
                Picker("Sign in with cookies from", selection: $prefs.cookieSource) {
                    ForEach(CookieSource.allCases) { source in
                        Text(source.label).tag(source)
                    }
                }
                Text("Lets yt-dlp reuse a browser session for age-restricted, "
                     + "members-only or private videos you already have access to.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            Section {
                Stepper(value: $prefs.maxConcurrentDownloads, in: 1...5) {
                    Text("Download \(prefs.maxConcurrentDownloads) item"
                         + "\(prefs.maxConcurrentDownloads == 1 ? "" : "s") at a time")
                }
                Toggle("Play a sound when a download finishes", isOn: $prefs.playSoundOnFinish)
            }
        }
        .formStyle(.grouped)
    }

    // MARK: - Tools

    private var tools: some View {
        Form {
            Section("yt-dlp") {
                LabeledContent("Found at") {
                    Text(resolvedYTDLP ?? "Not found")
                        .foregroundStyle(resolvedYTDLP == nil ? .red : .secondary)
                        .lineLimit(1)
                        .truncationMode(.middle)
                        .textSelection(.enabled)
                }
                if let ytdlpVersion {
                    LabeledContent("Version") {
                        Text(ytdlpVersion).foregroundStyle(.secondary)
                    }
                }
                pathOverride(
                    title: "Custom path",
                    text: $prefs.ytdlpOverride,
                    placeholder: "/opt/homebrew/bin/yt-dlp")
            }

            Section("ffmpeg") {
                LabeledContent("Found at") {
                    Text(resolvedFFmpeg ?? "Not found")
                        .foregroundStyle(resolvedFFmpeg == nil ? .red : .secondary)
                        .lineLimit(1)
                        .truncationMode(.middle)
                        .textSelection(.enabled)
                }
                pathOverride(
                    title: "Custom path",
                    text: $prefs.ffmpegOverride,
                    placeholder: "/opt/homebrew/bin/ffmpeg")
                Text("ffmpeg merges separate video and audio streams and handles "
                     + "audio conversion. Without it, only single-stream downloads work.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }

            Section {
                HStack {
                    Button("Re-check") { Task { await refreshToolInfo() } }
                    Spacer()
                    Text("Keep yt-dlp current with `brew upgrade yt-dlp` — sites change often.")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .formStyle(.grouped)
    }

    private func pathOverride(
        title: String, text: Binding<String>, placeholder: String
    ) -> some View {
        LabeledContent(title) {
            HStack {
                TextField(placeholder, text: text)
                    .textFieldStyle(.roundedBorder)
                if !text.wrappedValue.isEmpty {
                    Button("Clear") {
                        text.wrappedValue = ""
                        Task { await refreshToolInfo() }
                    }
                }
            }
        }
    }

    private func refreshToolInfo() async {
        resolvedYTDLP = YTDLP.ytdlpPath(preferring: prefs.ytdlpOverride)
        resolvedFFmpeg = YTDLP.ffmpegPath(preferring: prefs.ffmpegOverride)
        if let resolvedYTDLP {
            ytdlpVersion = await YTDLP.version(at: resolvedYTDLP)
        } else {
            ytdlpVersion = nil
        }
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
