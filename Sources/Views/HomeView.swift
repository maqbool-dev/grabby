import AppKit
import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var downloads: DownloadManager

    /// The Library lives on the manager; observe it directly so new files show.
    var body: some View { HomeContent(library: downloads.library) }
}

private struct HomeContent: View {
    @ObservedObject var library: Library
    @EnvironmentObject private var downloads: DownloadManager
    @EnvironmentObject private var clipboard: ClipboardWatcher
    @EnvironmentObject private var model: AppModel
    @Environment(\.accent) private var accent
    @ObservedObject private var cookies = CookieStatus.shared
    @FocusState private var linkFocused: Bool

    var body: some View {
        Page {
            header
            if let browser = cookies.problem { cookieBanner(browser).padding(.top, 20) }
            if let card = clipboard.card {
                ClipboardCardView(card: card,
                                  onGrab: { mode in if let info = card.info { clipboard.dismiss(); model.open(info, mode: mode) } },
                                  onDismiss: { clipboard.dismiss() })
                    .padding(.top, 24)
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
            linkField.padding(.top, clipboard.card == nil ? 24 : 14)
            if let error = model.probeError {
                Text(error).sub(D.errorText).padding(.horizontal, 4).padding(.top, 10)
                    .fixedSize(horizontal: false, vertical: true)
            }

            let active = downloads.jobs.filter { $0.state.isActive || $0.state == .queued }
            if let current = active.first(where: { $0.state.isActive }) ?? active.first {
                SectionHeader(title: "In progress", link: "\(active.count) active →", linkColor: accent) {
                    model.tab = .downloads
                }
                .padding(.top, 32)
                ActiveRow(job: current).padding(.top, 12)
            }

            SectionHeader(title: "Recent", link: "Library →") { model.tab = .library }
                .padding(.top, 32)
            if library.items.isEmpty {
                Text("Nothing yet. Copy a link anywhere and it shows up here.").sub()
                    .padding(.vertical, 12).padding(.horizontal, 4)
            } else {
                ScrollView(.horizontal) {
                    LazyHStack(spacing: 12) {
                        ForEach(library.items.prefix(12)) { item in
                            RecentTile(item: item) { NSWorkspace.shared.open(item.url) }
                                .contextMenu { ItemMenu(item: item) }
                        }
                    }
                }
                .scrollIndicators(.never)
                .padding(.top, 12)
            }
        }
        .animation(.easeOut(duration: 0.2), value: clipboard.card)
    }

    private func cookieBanner(_ browser: CookieSource) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 10) {
                GIconView(icon: .alert, color: D.errorIcon).frame(width: 18, height: 18)
                Text("Grabby can't read \(browser.label)'s cookies").label14()
            }
            Text("Links still work without them. For age-restricted, members-only or rate-limited videos, "
                 + "allow Grabby in System Settings › Privacy & Security › Full Disk Access, then try again — "
                 + "or pick another browser in Settings.")
                .sub(D.text3).fixedSize(horizontal: false, vertical: true)
            HStack(spacing: 8) {
                PillButton(title: "Open Privacy Settings", icon: .external, primary: false, height: 40) {
                    CookieStatus.openPrivacySettings()
                }
                PillButton(title: "Try again", icon: .retry, primary: false, height: 40) { cookies.reset() }
            }
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(D.errorTile))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(D.errorIcon.opacity(0.25), lineWidth: 1))
    }

    private var header: some View {
        HStack {
            HStack(spacing: 12) {
                ClawMark(size: 40)
                Text("grabby").wordmark()
            }
            Spacer()
            IconBox(symbol: .search, label: "Search downloads") {
                model.tab = .library
                model.searchRequested = true
            }
        }
    }

    private var linkField: some View {
        HStack(spacing: 12) {
            GIconView(icon: .link, color: D.muted).frame(width: 20, height: 20)
            ZStack(alignment: .leading) {
                if model.link.isEmpty {
                    Text("Paste a link — YouTube, Instagram, TikTok, X…").body15(D.muted).lineLimit(1)
                }
                TextField("", text: $model.link)
                    .textFieldStyle(.plain)
                    .font(GFont.inter(15))
                    .foregroundStyle(D.text)
                    .focused($linkFocused)
                    .onSubmit { model.fetch() }
            }
            if model.probing {
                Spinner().frame(width: 44, height: 44)
            } else {
                let empty = model.link.trimmingCharacters(in: .whitespaces).isEmpty
                Button {
                    empty ? model.pasteAndFetch() : model.fetch()
                } label: {
                    HStack(spacing: 7) {
                        GIconView(icon: empty ? .paste : .grab, color: D.text).frame(width: 16, height: 16)
                        Text(empty ? "Paste" : "Fetch").label14()
                    }
                    .padding(.horizontal, 14).frame(height: 44)
                    .background(RoundedRectangle(cornerRadius: 14).fill(D.raised))
                    .overlay(RoundedRectangle(cornerRadius: 14).strokeBorder(D.lineRaised, lineWidth: 1))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .keyboardShortcut(.return, modifiers: .command)
            }
        }
        .padding(.leading, 18).padding(.trailing, 8)
        .frame(height: 62)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(D.field))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(linkFocused ? accent.opacity(0.6) : D.lineDashed,
                              style: StrokeStyle(lineWidth: 1.5, dash: linkFocused ? [] : [6, 5]))
        )
        .contentShape(Rectangle())
        .onTapGesture { linkFocused = true }
    }
}

// MARK: - Clipboard card

private struct ClipboardCardView: View {
    var card: ClipCard
    var onGrab: (OutputKind) -> Void
    var onDismiss: () -> Void
    @Environment(\.accent) private var accent

    var body: some View {
        let info = card.info
        let ready = info != nil
        let hasVideo = info?.hasVideoStreams ?? true

        VStack(alignment: .leading, spacing: 16) {
            HStack {
                HStack(spacing: 8) {
                    PulseDot(color: card.error != nil ? D.faint : accent)
                    TimelineView(.periodic(from: .now, by: 20)) { _ in
                        Eyebrow(text: "Copied \(ago(card.noticedAt))")
                    }
                }
                Spacer()
                IconBox(symbol: .close, label: "Dismiss", size: 32, iconSize: 16, radius: 10,
                        background: .clear, border: nil, tint: D.muted, action: onDismiss)
            }

            HStack(alignment: .center, spacing: 16) {
                ZStack(alignment: .bottomLeading) {
                    Thumb(url: info?.thumbnailURL)
                    if card.loading { Spinner().frame(maxWidth: .infinity, maxHeight: .infinity) }
                    DurationBadge(text: Pretty.duration(info?.duration)).padding(6)
                }
                .frame(width: info?.portrait == true ? 84 : 150, height: info?.portrait == true ? 112 : 96)
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))

                VStack(alignment: .leading, spacing: 7) {
                    if let info {
                        HStack(spacing: 7) {
                            PlatformBadge(platform: info.platform)
                            Text("\(info.platform?.label ?? info.sourceName ?? "Link") · \(kindOf(card.url, hasVideo: hasVideo))")
                                .font(GFont.inter(12.5)).foregroundStyle(D.text2)
                        }
                        Text(info.title).cardTitle().lineLimit(2)
                    } else if let error = card.error {
                        Text(error).font(GFont.inter(13)).foregroundStyle(D.errorText).lineLimit(3)
                    } else {
                        Text("Reading the link…").cardTitle()
                    }
                    Text(shortURL(card.url)).monoMeta().lineLimit(1).truncationMode(.middle)
                }
                Spacer(minLength: 0)
            }

            HStack(spacing: 10) {
                PillButton(title: "Grab video", icon: .grab, height: 54, enabled: ready && hasVideo) { onGrab(.video) }
                PillButton(title: "Audio", icon: .music, primary: false, height: 54, enabled: ready) { onGrab(.audio) }
            }
        }
        .padding(18)
        .darkCard(radius: 28)
    }
}

// MARK: - Rows and tiles

/// The compact "In progress" row on Home.
struct ActiveRow: View {
    @ObservedObject var job: DownloadJob
    @EnvironmentObject private var downloads: DownloadManager
    @Environment(\.accent) private var accent

    var body: some View {
        let paused = job.state == .paused
        HStack(spacing: 14) {
            Thumb(url: job.request.thumbnailURL)
                .frame(width: 56, height: 56)
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 10) {
                    Text(job.title).label14().lineLimit(1)
                    Spacer(minLength: 8)
                    Text("\(Int(job.fraction * 100))%").font(GFont.grotesk(15, 600))
                        .foregroundStyle(paused ? D.text3 : accent).monospacedDigit()
                }
                SegmentedBar(fraction: job.fraction, height: 8, fill: paused ? D.faint : accent)
                Text(rowMeta(job)).monoMeta().lineLimit(1)
            }
            IconBox(symbol: paused ? .play : .pause, label: paused ? "Resume download" : "Pause download",
                    iconSize: 18, background: D.raised, border: D.lineRaised) {
                paused ? downloads.resume(job) : downloads.pause(job)
            }
        }
        .padding(12)
        .darkCard()
    }
}

/// "1080p · 3.2 MB/s · 0:12 left"
@MainActor
func rowMeta(_ job: DownloadJob) -> String {
    let what = job.request.qualityLabel
    switch job.state {
    case .paused: return "\(what) · Paused"
    case .queued: return "\(what) · \(job.statusLine)"
    default:
        guard job.speed > 0 else { return "\(what) · \(job.statusLine)" }
        return [what, Pretty.rate(job.speed), Pretty.eta(job.eta)].filter { !$0.isEmpty }.joined(separator: " · ")
    }
}

private struct RecentTile: View {
    var item: LibraryItem
    var onOpen: () -> Void
    @Environment(\.accent) private var accent

    var body: some View {
        Button(action: onOpen) {
            ZStack(alignment: .bottomLeading) {
                if item.isAudio {
                    accent.opacity(0.11)
                    Waveform(heights: Waveform.small, played: 15, color: accent)
                        .frame(height: 40).padding(.horizontal, 14)
                        .frame(maxHeight: .infinity, alignment: .top).padding(.top, 26)
                } else {
                    Thumb(url: item.thumbnail.flatMap(URL.init(string:)), fallbackPath: item.path)
                }
                LinearGradient(stops: [.init(color: .black.opacity(0), location: 0.3),
                                       .init(color: Color(hex: 0x08080A).opacity(0.82), location: 1)],
                               startPoint: .top, endPoint: .bottom)
                Text(item.title).font(GFont.inter(12.5, 600)).foregroundStyle(D.text)
                    .lineLimit(2).multilineTextAlignment(.leading)
                    .padding(.horizontal, 11).padding(.bottom, 10)
            }
            .frame(width: 176, height: 124)
            .overlay(alignment: .topLeading) {
                DurationBadge(text: Pretty.duration(item.durationSec)).padding(8)
            }
            .overlay(alignment: .topTrailing) {
                PlatformBadge(platform: item.platform.flatMap(Platform.init(rawValue:))).padding(8)
            }
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .help(item.title)
    }
}

/// Open / Show in Finder / Copy path, for any finished file.
struct ItemMenu: View {
    var item: LibraryItem
    var body: some View {
        Button("Open") { NSWorkspace.shared.open(item.url) }
        Button("Show in Finder") { NSWorkspace.shared.activateFileViewerSelecting([item.url]) }
        Divider()
        Button("Copy Path") {
            NSPasteboard.general.clearContents()
            NSPasteboard.general.setString(item.path, forType: .string)
        }
    }
}
