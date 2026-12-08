import AppKit
import SwiftUI

/// Navigation and the link-to-format-sheet flow, shared by every screen.
@MainActor
final class AppModel: ObservableObject {

    struct GrabTarget: Identifiable {
        let info: MediaInfo
        let mode: OutputKind
        var id: String { info.id + info.requestedURL }
    }

    @Published var tab: Tab = .home
    @Published var link = ""
    @Published var probing = false
    @Published var probeError: String?
    @Published var grab: GrabTarget?
    /// Asks the Library to open with its search field focused.
    @Published var searchRequested = false

    private let prefs = Prefs.shared

    func open(_ info: MediaInfo, mode: OutputKind) {
        probeError = nil
        grab = GrabTarget(info: info, mode: info.hasVideoStreams ? mode : .audio)
    }

    /// Reads the pasteboard only because the person asked to paste.
    func pasteAndFetch() {
        guard let text = NSPasteboard.general.string(forType: .string) else { return }
        link = ClipboardWatcher.firstURL(in: text) ?? text.trimmingCharacters(in: .whitespacesAndNewlines)
        fetch()
    }

    /**
     * grabby://grab?url=<link>                     opens the format sheet
     * grabby://download?url=<link>[&kind=audio]    downloads with the Settings defaults
     *
     * For a browser bookmarklet or a Shortcut.
     */
    func handle(_ url: URL, downloads: DownloadManager) {
        // grabby://show/downloads — jump to a tab.
        if url.scheme == "grabby", url.host == "show" {
            let name = url.lastPathComponent.lowercased()
            if let target = Tab.allCases.first(where: { $0.rawValue.lowercased() == name }) { grab = nil; tab = target }
            return
        }
        guard url.scheme == "grabby",
              let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems,
              let link = items.first(where: { $0.name == "url" })?.value else { return }
        tab = .home
        grab = nil
        if url.host == "download" {
            let kind: OutputKind = items.first(where: { $0.name == "kind" })?.value == "audio" ? .audio : .video
            fetch(link) { [prefs] info in
                let mode: OutputKind = info.hasVideoStreams ? kind : .audio
                let plan = FormatPlan(info: info, prefs: prefs)
                guard let option = plan.defaultOption(for: mode) else { return false }
                downloads.enqueue(plan.request(mode: mode, option: option, wholePlaylist: info.isPlaylist))
                return true
            }
        } else {
            fetch(link)
        }
    }

    /// Probes the link, then opens the format sheet — unless `then` takes it
    /// from there and returns true.
    func fetch(_ url: String? = nil, then: ((MediaInfo) -> Bool)? = nil) {
        let target = (url ?? link).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !target.isEmpty, !probing else { return }
        guard target.lowercased().hasPrefix("http") else {
            probeError = "That doesn't look like a link. Copy the address of a video and try again."
            return
        }
        guard let tool = YTDLP.ytdlpPath(preferring: prefs.ytdlpOverride) else {
            probeError = RunnerError.toolMissing("yt-dlp").localizedDescription
            return
        }
        link = target
        probing = true
        probeError = nil
        Task {
            defer { probing = false }
            do {
                let info = try await CookieStatus.shared.probe(url: target, tool: tool)
                if then?(info) != true { open(info, mode: .video) }
                link = ""
            } catch {
                probeError = error.localizedDescription
            }
        }
    }
}

struct RootView: View {
    @EnvironmentObject private var prefs: Prefs
    @EnvironmentObject private var downloads: DownloadManager
    @EnvironmentObject private var clipboard: ClipboardWatcher
    @EnvironmentObject private var model: AppModel

    var body: some View {
        ZStack {
            D.ground.ignoresSafeArea()

            Group {
                switch model.tab {
                case .home: HomeView()
                case .downloads: DownloadsView()
                case .library: LibraryView()
                case .settings: SettingsView()
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .transition(.opacity)

            VStack(spacing: 12) {
                Spacer()
                if let toast = downloads.toast {
                    SavedToast(text: toast, action: "Show") {
                        downloads.clearToast()
                        model.tab = .library
                    }
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                    .task(id: toast) {
                        try? await Task.sleep(nanoseconds: 4_000_000_000)
                        if downloads.toast == toast { withAnimation { downloads.clearToast() } }
                    }
                }
                PillNav(current: $model.tab, badge: downloads.badgeCount)
            }
            .padding(.bottom, 22)
            .padding(.horizontal, 20)

            if let target = model.grab {
                GrabView(target: target)
                    .transition(.opacity.combined(with: .scale(scale: 0.98)))
                    .zIndex(2)
            }

            GrainOverlay().zIndex(3)
        }
        .animation(.easeOut(duration: 0.18), value: model.tab)
        .animation(.easeOut(duration: 0.2), value: model.grab?.id)
        .animation(.easeOut(duration: 0.2), value: downloads.toast)
        .environment(\.accent, prefs.accent.color)
        .preferredColorScheme(.dark)
        .tint(prefs.accent.color)
        .onOpenURL { model.handle($0, downloads: downloads) }
        // Dropping a link (from a browser's address bar, say) fetches it.
        .dropDestination(for: URL.self) { urls, _ in
            guard let url = urls.first(where: { $0.scheme?.hasPrefix("http") == true }) else { return false }
            model.tab = .home
            model.fetch(url.absoluteString)
            return true
        }
    }
}

/// Every page: a centred column that scrolls under the floating nav.
struct Page<Content: View>: View {
    var maxWidth: CGFloat = 760
    @ViewBuilder var content: Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) { content }
                .frame(maxWidth: maxWidth, alignment: .leading)
                .padding(.horizontal, 28)
                .padding(.top, 40)        // clears the traffic lights
                .padding(.bottom, 120)    // clears the nav
                .frame(maxWidth: .infinity)
        }
        .scrollIndicators(.never)
    }
}

/// "Section ……… link →" header row.
struct SectionHeader: View {
    var title: String
    var link: String? = nil
    var linkColor: Color = D.text3
    var action: () -> Void = {}

    var body: some View {
        HStack {
            Text(title).sectionTitle()
            Spacer()
            if let link {
                Button(action: action) {
                    Text(link).font(GFont.mono(12, 500)).foregroundStyle(linkColor).padding(4)
                }
                .buttonStyle(.plain)
            }
        }
    }
}

/// "Reel", "Short", "Post"… — what kind of thing a link points at.
func kindOf(_ url: String, hasVideo: Bool) -> String {
    let u = url.lowercased()
    if !hasVideo { return "Audio" }
    if u.contains("/reel") { return "Reel" }
    if u.contains("/shorts/") { return "Short" }
    if u.contains("/status/") || u.contains("instagram.com/p/") { return "Post" }
    if u.contains("list=") || u.contains("/playlist") { return "Playlist" }
    return "Video"
}

/// "youtube.com/watch?v=…" without the scheme or www.
func shortURL(_ url: String) -> String {
    var s = url
    for prefix in ["https://", "http://", "www.", "m."] where s.hasPrefix(prefix) { s.removeFirst(prefix.count) }
    return s
}

/// "just now", "2 min ago".
func ago(_ date: Date) -> String {
    let s = Int(Date().timeIntervalSince(date))
    switch s {
    case ..<45: return "just now"
    case ..<3600: return "\(max(1, s / 60)) min ago"
    case ..<86_400: return "\(s / 3600) h ago"
    default: return "\(s / 86_400) d ago"
    }
}
