import AppKit
import Foundation

/// The "Copied just now" card on Home.
struct ClipCard: Equatable {
    var url: String
    var noticedAt: Date
    var info: MediaInfo?
    var loading = true
    var error: String?

    static func == (a: ClipCard, b: ClipCard) -> Bool {
        a.url == b.url && a.loading == b.loading && a.error == b.error && (a.info?.id == b.info?.id)
    }
}

/**
 * Watch clipboard. macOS now asks the user before an app reads the clipboard
 * on its own ("Grabby would like to paste from Safari"), so this reads as
 * little as it can:
 *
 * 1. The change count — readable freely — tells an unchanged clip apart, and
 *    an unchanged clip is never read twice.
 * 2. On macOS 15.4+, the system's pattern detector says whether the clip holds
 *    a web link without reading it, and so without a prompt.
 * 3. Only a new clip that holds a link is read.
 *
 * It only looks while Grabby is the frontmost app, never in the background.
 */
@MainActor
final class ClipboardWatcher: ObservableObject {

    @Published private(set) var card: ClipCard?

    private let prefs = Prefs.shared
    private var timer: Timer?
    private var observers: [NSObjectProtocol] = []

    func start() {
        let center = NotificationCenter.default
        observers.append(center.addObserver(forName: NSApplication.didBecomeActiveNotification,
                                            object: nil, queue: .main) { [weak self] _ in
            Task { @MainActor in self?.beginPolling() }
        })
        observers.append(center.addObserver(forName: NSApplication.didResignActiveNotification,
                                            object: nil, queue: .main) { [weak self] _ in
            Task { @MainActor in self?.stopPolling() }
        })
        if NSApp.isActive { beginPolling() }
    }

    private func beginPolling() {
        check()
        timer?.invalidate()
        // Also catches a copy made while Grabby is in front, e.g. in split view.
        timer = Timer.scheduledTimer(withTimeInterval: 1.5, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.check() }
        }
    }

    private func stopPolling() {
        timer?.invalidate()
        timer = nil
    }

    func dismiss() { card = nil }

    func check() {
        guard prefs.watchClipboard else { return }
        let pasteboard = NSPasteboard.general
        let count = pasteboard.changeCount
        guard count != prefs.lastClipChange else { return }
        prefs.lastClipChange = count

        if #available(macOS 15.4, *) {
            // The person said never: respect it rather than prompting again.
            if pasteboard.accessBehavior == .alwaysDeny { return }
            Task { @MainActor in
                let found = (try? await pasteboard.detectedPatterns(for: [\.probableWebURL])) ?? []
                guard found.contains(\.probableWebURL) else { return }
                self.readAndOffer(pasteboard)
            }
        } else {
            readAndOffer(pasteboard)
        }
    }

    private func readAndOffer(_ pasteboard: NSPasteboard) {
        guard let text = pasteboard.string(forType: .string), let url = Self.firstURL(in: text) else { return }
        offer(url)
    }

    /// Share text is often "Check this out https://…"; keep just the link.
    static func firstURL(in text: String) -> String? {
        guard let match = text.range(of: #"https?://\S+"#, options: .regularExpression) else { return nil }
        return String(text[match]).trimmingCharacters(in: CharacterSet(charactersIn: ".,)]\"'"))
    }

    private func offer(_ url: String) {
        guard card?.url != url else { return }
        card = ClipCard(url: url, noticedAt: Date())
        guard let tool = YTDLP.ytdlpPath(preferring: prefs.ytdlpOverride) else {
            card?.loading = false
            card?.error = RunnerError.toolMissing("yt-dlp").localizedDescription
            return
        }
        Task {
            do {
                let info = try await CookieStatus.shared.probe(url: url, tool: tool)
                if card?.url == url { card?.info = info; card?.loading = false }
            } catch {
                guard card?.url == url else { return }
                let message = error.localizedDescription
                // A link yt-dlp has no extractor for isn't worth a card at all.
                if message.localizedCaseInsensitiveContains("unsupported url") { card = nil; return }
                card?.loading = false
                card?.error = message
            }
        }
    }
}
