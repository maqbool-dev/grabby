import Foundation

/// User settings, mirrored into `UserDefaults` as they change.
/// Only ever touched from the main thread (SwiftUI views and the download manager).
final class Prefs: ObservableObject {

    static let shared = Prefs()

    private let store = UserDefaults.standard

    @Published var destination: String {
        didSet { store.set(destination, forKey: Key.destination) }
    }
    @Published var preferMP4: Bool {
        didSet { store.set(preferMP4, forKey: Key.preferMP4) }
    }
    @Published var embedSubtitles: Bool {
        didSet { store.set(embedSubtitles, forKey: Key.embedSubtitles) }
    }
    @Published var embedArtwork: Bool {
        didSet { store.set(embedArtwork, forKey: Key.embedArtwork) }
    }
    @Published var audioFormat: AudioFormat {
        didSet { store.set(audioFormat.rawValue, forKey: Key.audioFormat) }
    }
    @Published var audioBitrate: AudioBitrate {
        didSet { store.set(audioBitrate.rawValue, forKey: Key.audioBitrate) }
    }
    @Published var cookieSource: CookieSource {
        didSet { store.set(cookieSource.rawValue, forKey: Key.cookieSource) }
    }
    @Published var maxConcurrentDownloads: Int {
        didSet { store.set(maxConcurrentDownloads, forKey: Key.maxConcurrent) }
    }
    @Published var playSoundOnFinish: Bool {
        didSet { store.set(playSoundOnFinish, forKey: Key.playSound) }
    }
    @Published var ytdlpOverride: String {
        didSet { store.set(ytdlpOverride, forKey: Key.ytdlpPath) }
    }
    @Published var ffmpegOverride: String {
        didSet { store.set(ffmpegOverride, forKey: Key.ffmpegPath) }
    }
    @Published var accent: Accent {
        didSet { store.set(accent.rawValue, forKey: Key.accent) }
    }
    @Published var watchClipboard: Bool {
        didSet { store.set(watchClipboard, forKey: Key.watchClipboard) }
    }
    @Published var fileNames: String {
        didSet { store.set(fileNames, forKey: Key.fileNames) }
    }
    /// The resolution the format sheet preselects ("Best available", "1080p"…).
    @Published var videoQuality: String {
        didSet { store.set(videoQuality, forKey: Key.videoQuality) }
    }

    /// The pasteboard's change count when we last looked. An unchanged count
    /// means an unchanged clip, so it is never read twice.
    var lastClipChange: Int {
        get { store.integer(forKey: Key.lastClipChange) }
        set { store.set(newValue, forKey: Key.lastClipChange) }
    }
    var importedLegacyLibrary: Bool {
        get { store.bool(forKey: Key.importedLegacy) }
        set { store.set(newValue, forKey: Key.importedLegacy) }
    }

    private init() {
        let defaultDestination = FileManager.default
            .urls(for: .downloadsDirectory, in: .userDomainMask).first?.path
            ?? NSHomeDirectory() + "/Downloads"

        destination = store.string(forKey: Key.destination) ?? defaultDestination
        preferMP4 = store.bool(forKey: Key.preferMP4)
        embedSubtitles = store.bool(forKey: Key.embedSubtitles)
        embedArtwork = store.object(forKey: Key.embedArtwork) as? Bool ?? true
        audioFormat = AudioFormat(rawValue: store.string(forKey: Key.audioFormat) ?? "") ?? .mp3
        audioBitrate = AudioBitrate(rawValue: store.string(forKey: Key.audioBitrate) ?? "") ?? .k320
        cookieSource = CookieSource(rawValue: store.string(forKey: Key.cookieSource) ?? "") ?? .none
        maxConcurrentDownloads = store.object(forKey: Key.maxConcurrent) as? Int ?? 2
        playSoundOnFinish = store.object(forKey: Key.playSound) as? Bool ?? true
        ytdlpOverride = store.string(forKey: Key.ytdlpPath) ?? ""
        ffmpegOverride = store.string(forKey: Key.ffmpegPath) ?? ""
        accent = Accent(rawValue: store.string(forKey: Key.accent) ?? "") ?? .lime
        watchClipboard = store.object(forKey: Key.watchClipboard) as? Bool ?? true
        fileNames = store.string(forKey: Key.fileNames) ?? "{title} – {uploader}"
        videoQuality = store.string(forKey: Key.videoQuality) ?? "Best available"
    }

    private enum Key {
        static let destination = "destination"
        static let preferMP4 = "preferMP4"
        static let embedSubtitles = "embedSubtitles"
        static let embedArtwork = "embedArtwork"
        static let audioFormat = "audioFormat"
        static let audioBitrate = "audioBitrate"
        static let cookieSource = "cookieSource"
        static let maxConcurrent = "maxConcurrentDownloads"
        static let playSound = "playSoundOnFinish"
        static let ytdlpPath = "ytdlpPath"
        static let ffmpegPath = "ffmpegPath"
        static let accent = "accent"
        static let watchClipboard = "watchClipboard"
        static let fileNames = "fileNames"
        static let videoQuality = "videoQualityDefault"
        static let lastClipChange = "lastClipChange"
        static let importedLegacy = "importedLegacyLibrary"
    }
}
