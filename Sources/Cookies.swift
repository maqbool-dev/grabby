import AppKit
import Foundation

/**
 * Whether the browser chosen in Settings can actually lend its cookies.
 *
 * Newer macOS versions guard other apps' data, so Grabby may be refused
 * Chrome's or Safari's cookie store until it's allowed in Privacy & Security.
 * Rather than fail every link, a refused browser is set aside for the session:
 * links are fetched without cookies, and Home says how to fix it.
 */
@MainActor
final class CookieStatus: ObservableObject {

    static let shared = CookieStatus()

    @Published private(set) var unreadable: Set<CookieSource> = []

    private let prefs = Prefs.shared

    /// The source to hand yt-dlp right now.
    var effective: CookieSource {
        unreadable.contains(prefs.cookieSource) ? .none : prefs.cookieSource
    }

    /// The browser in Settings, if it was refused.
    var problem: CookieSource? {
        unreadable.contains(prefs.cookieSource) ? prefs.cookieSource : nil
    }

    func markUnreadable(_ source: CookieSource) {
        guard source != .none else { return }
        unreadable.insert(source)
    }

    /// After granting access, try the browser again.
    func reset() { unreadable.removeAll() }

    /// Probes with cookies, and once more without if the cookie store was the problem.
    func probe(url: String, tool: String) async throws -> MediaInfo {
        let source = effective
        do {
            return try await YTDLP.probe(url: url, tool: tool, cookies: source)
        } catch {
            guard source != .none, YTDLP.isCookieFailure(error.localizedDescription) else { throw error }
            markUnreadable(source)
            return try await YTDLP.probe(url: url, tool: tool, cookies: .none)
        }
    }

    static func openPrivacySettings() {
        if let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_AllFiles") {
            NSWorkspace.shared.open(url)
        }
    }
}
