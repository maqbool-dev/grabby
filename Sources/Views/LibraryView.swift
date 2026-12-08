import AppKit
import SwiftUI

struct LibraryView: View {
    @EnvironmentObject private var downloads: DownloadManager
    var body: some View { LibraryContent(library: downloads.library) }
}

private struct LibraryContent: View {
    @ObservedObject var library: Library
    @EnvironmentObject private var model: AppModel
    @EnvironmentObject private var prefs: Prefs
    @Environment(\.accent) private var accent

    @State private var filter = "all"
    @State private var query = ""
    @State private var searchOpen = false
    @FocusState private var searchFocused: Bool

    private var filters: [(id: String, label: String)] {
        [("all", "All"), ("video", "Video"), ("audio", "Audio")] + Platform.allCases.map { ($0.rawValue, $0.label) }
    }

    private var shown: [LibraryItem] {
        library.items.filter { item in
            switch filter {
            case "all": break
            case "video": if item.isAudio { return false }
            case "audio": if !item.isAudio { return false }
            default: if item.platform != filter { return false }
            }
            return query.isEmpty || item.title.localizedCaseInsensitiveContains(query)
        }
    }

    var body: some View {
        Page(maxWidth: 980) {
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Library").pageTitle()
                    Text("\(library.items.count) file\(library.items.count == 1 ? "" : "s") · \(Pretty.bytes(library.totalBytes))")
                        .monoMeta(D.text3, size: 12)
                }
                Spacer()
                IconBox(symbol: .folder, label: "Open the download folder in Finder") {
                    NSWorkspace.shared.open(URL(fileURLWithPath: prefs.destination))
                }
                IconBox(symbol: searchOpen ? .close : .search, label: searchOpen ? "Close search" : "Search library") {
                    searchOpen.toggle()
                    if searchOpen { searchFocused = true } else { query = "" }
                }
            }

            if searchOpen {
                HStack(spacing: 10) {
                    GIconView(icon: .search, color: D.muted).frame(width: 18, height: 18)
                    ZStack(alignment: .leading) {
                        if query.isEmpty { Text("Search by title").body15(D.muted) }
                        TextField("", text: $query).textFieldStyle(.plain)
                            .font(GFont.inter(15)).foregroundStyle(D.text)
                            .focused($searchFocused)
                    }
                }
                .padding(.horizontal, 16).frame(height: 50)
                .background(RoundedRectangle(cornerRadius: 16).fill(D.field))
                .overlay(RoundedRectangle(cornerRadius: 16).strokeBorder(searchFocused ? accent.opacity(0.6) : D.lineStrong, lineWidth: 1))
                .padding(.top, 18)
            }

            ScrollView(.horizontal) {
                HStack(spacing: 8) {
                    ForEach(filters, id: \.id) { f in
                        let on = filter == f.id
                        Button { filter = f.id } label: {
                            Text(f.label).font(GFont.inter(13.5, 600)).foregroundStyle(on ? D.ink : D.text2)
                                .padding(.horizontal, 14).frame(height: 36)
                                .background(Capsule().fill(on ? accent : D.card))
                                .overlay(Capsule().strokeBorder(on ? .clear : D.lineStrong, lineWidth: 1))
                                .contentShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .scrollIndicators(.never)
            .padding(.top, 18)

            if shown.isEmpty {
                Text(library.items.isEmpty ? "Nothing saved yet." : "Nothing matches that.").sub()
                    .padding(.horizontal, 4).padding(.top, 24)
            } else {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 200, maximum: 280), spacing: 14)], spacing: 18) {
                    ForEach(shown) { item in
                        LibraryTile(item: item)
                            .contextMenu { ItemMenu(item: item) }
                    }
                }
                .padding(.top, 18)
            }
        }
        .onAppear {
            library.refresh()
            if model.searchRequested { openSearch() }
        }
        .onChange(of: model.searchRequested) { _, wanted in if wanted { openSearch() } }
    }

    private func openSearch() {
        model.searchRequested = false
        searchOpen = true
        DispatchQueue.main.async { searchFocused = true }
    }
}

private struct LibraryTile: View {
    var item: LibraryItem
    @Environment(\.accent) private var accent
    @State private var hover = false

    var body: some View {
        Button { NSWorkspace.shared.open(item.url) } label: {
            VStack(alignment: .leading, spacing: 10) {
                ZStack {
                    if item.isAudio {
                        accent.opacity(0.11)
                        Waveform(heights: Waveform.large, played: 18, color: accent)
                            .frame(height: 50).padding(.horizontal, 16)
                    } else {
                        Thumb(url: item.thumbnail.flatMap(URL.init(string:)), fallbackPath: item.path)
                    }
                    if hover {
                        Color.black.opacity(0.25)
                        Circle().fill(Color(hex: 0x08080A).opacity(0.6)).frame(width: 44, height: 44)
                            .overlay(GIconView(icon: .play, color: .white).frame(width: 17, height: 17))
                    }
                }
                .aspectRatio(16 / 10, contentMode: .fit)
                .overlay(alignment: .topLeading) {
                    HStack(spacing: 6) {
                        PlatformBadge(platform: item.platform.flatMap(Platform.init(rawValue:)))
                        if item.isNew {
                            Text("NEW").font(GFont.mono(9.5, 700)).foregroundStyle(D.ink)
                                .padding(.horizontal, 5).frame(height: 20)
                                .background(RoundedRectangle(cornerRadius: 6).fill(accent))
                        }
                    }
                    .padding(8)
                }
                .overlay(alignment: .bottomTrailing) {
                    DurationBadge(text: Pretty.duration(item.durationSec)).padding(8)
                }
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))

                VStack(alignment: .leading, spacing: 4) {
                    Text(item.title).font(GFont.inter(13.5, 600)).foregroundStyle(D.text)
                        .lineLimit(2).multilineTextAlignment(.leading)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    Text(item.meta).monoMeta(size: 11)
                }
                .padding(.horizontal, 2)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .onHover { hover = $0 }
        .help(item.path)
    }
}
