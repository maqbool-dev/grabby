import Foundation

/// One finished download, as the Library and Home's Recent row show it.
struct LibraryItem: Identifiable, Codable, Hashable {
    var path: String
    var title: String
    var platform: String?        // Platform raw value, when the site was recognised
    var thumbnail: String?
    var durationSec: Double?
    var format: String           // "MP4 1080p", "MP3 320k"
    var addedAt: Date
    var sizeBytes: Int64 = 0

    var id: String { path }
    var url: URL { URL(fileURLWithPath: path) }
    var isAudio: Bool { ["mp3", "m4a", "opus", "ogg", "flac", "wav"].contains(url.pathExtension.lowercased()) }
    var isNew: Bool { Date().timeIntervalSince(addedAt) < 86_400 }
    var meta: String { "\(format) · \(Pretty.bytes(sizeBytes))" }
}

/**
 * What Grabby has downloaded. The destination is usually ~/Downloads, full of
 * other files, so the Library lists what we recorded rather than the folder —
 * and keeps the title, site and cover image a file name can't carry.
 */
@MainActor
final class Library: ObservableObject {

    @Published private(set) var items: [LibraryItem] = []

    private var records: [LibraryItem] = []
    private let file: URL = {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("Grabby", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("library.json")
    }()

    init() {
        if let data = try? Data(contentsOf: file),
           let saved = try? JSONDecoder().decode([LibraryItem].self, from: data) {
            records = saved
        }
        refresh()
    }

    var totalBytes: Int64 { items.reduce(0) { $0 + $1.sizeBytes } }

    func add(path: String, request: DownloadRequest) {
        records.removeAll { $0.path == path }
        // A playlist's items each carry their own title in the file name ("003 - Title – Channel").
        var title = request.displayTitle
        if request.wholePlaylist {
            title = ((path as NSString).lastPathComponent as NSString).deletingPathExtension
                .replacingOccurrences(of: #"^\d{3} - "#, with: "", options: .regularExpression)
        }
        records.append(LibraryItem(
            path: path,
            title: title,
            platform: request.platform?.rawValue,
            thumbnail: request.thumbnailURL?.absoluteString,
            durationSec: request.durationSec,
            format: request.qualityLabel,
            addedAt: Date()))
        save()
        refresh()
    }

    /// Drops files the user has since moved or deleted, and re-reads sizes.
    func refresh() {
        let fm = FileManager.default
        items = records.compactMap { record in
            guard let attrs = try? fm.attributesOfItem(atPath: record.path) else { return nil }
            var item = record
            item.sizeBytes = (attrs[.size] as? NSNumber)?.int64Value ?? 0
            return item
        }
        .sorted { $0.addedAt > $1.addedAt }
    }

    /**
     * Before the redesign nothing was recorded, so pick up earlier downloads once:
     * the old naming ended every file in " [<video id>]", which ordinary
     * downloads in the same folder don't.
     */
    func importLegacy(from folder: String) {
        let fm = FileManager.default
        guard let names = try? fm.contentsOfDirectory(atPath: folder) else { return }
        let pattern = try? NSRegularExpression(
            pattern: #" \[[A-Za-z0-9_-]{6,}\]\.(mp4|mkv|webm|mov|mp3|m4a|opus|flac|wav)$"#,
            options: .caseInsensitive)
        let known = Set(records.map(\.path))
        for name in names {
            let range = NSRange(name.startIndex..., in: name)
            guard pattern?.firstMatch(in: name, range: range) != nil else { continue }
            let path = (folder as NSString).appendingPathComponent(name)
            guard !known.contains(path) else { continue }
            let added = (try? fm.attributesOfItem(atPath: path)[.creationDate] as? Date) ?? Date()
            let ext = (name as NSString).pathExtension.uppercased()
            let title = (name as NSString).deletingPathExtension
                .replacingOccurrences(of: #" \[[A-Za-z0-9_-]+\]$"#, with: "", options: .regularExpression)
            records.append(LibraryItem(path: path, title: title, platform: nil, thumbnail: nil,
                                       durationSec: nil, format: ext, addedAt: added))
        }
        save()
        refresh()
    }

    private func save() {
        if let data = try? JSONEncoder().encode(records) { try? data.write(to: file, options: .atomic) }
    }
}
