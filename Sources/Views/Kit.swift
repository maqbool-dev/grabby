import AppKit
import QuickLookThumbnailing
import SwiftUI

// MARK: - Texture and marks

/// The design's film grain: its own 220px tile, at 35% over everything.
struct GrainOverlay: View {
    private static let tile: NSImage? = {
        guard let url = Bundle.main.url(forResource: "grain", withExtension: "png"),
              let image = NSImage(contentsOf: url) else { return nil }
        image.size = NSSize(width: 220, height: 220)
        return image
    }()

    var body: some View {
        if let tile = Self.tile {
            Image(nsImage: tile).resizable(resizingMode: .tile)
                .opacity(0.35).allowsHitTesting(false).ignoresSafeArea()
        }
    }
}

/// The Claw, from Logo.dc.html: a 120-unit box with the mark dropped 13.5.
struct ClawGlyph: View {
    var color: Color

    var body: some View {
        Canvas { ctx, size in
            let s = size.width / 120
            let t = CGAffineTransform(scaleX: s, y: s).translatedBy(x: 0, y: 13.5)
            var arms = Path()
            arms.move(to: CGPoint(x: 60, y: 16)); arms.addLine(to: CGPoint(x: 60, y: 38))
            arms.move(to: CGPoint(x: 45, y: 38)); arms.addLine(to: CGPoint(x: 75, y: 38))
            arms.move(to: CGPoint(x: 47, y: 38)); arms.addLine(to: CGPoint(x: 30, y: 53)); arms.addLine(to: CGPoint(x: 37, y: 77))
            arms.move(to: CGPoint(x: 73, y: 38)); arms.addLine(to: CGPoint(x: 90, y: 53)); arms.addLine(to: CGPoint(x: 83, y: 77))
            ctx.stroke(arms.applying(t), with: .color(color),
                       style: StrokeStyle(lineWidth: 9 * s, lineCap: .round, lineJoin: .round))
            var gem = Path()
            gem.move(to: CGPoint(x: 48, y: 55)); gem.addLine(to: CGPoint(x: 72, y: 55)); gem.addLine(to: CGPoint(x: 60, y: 72)); gem.closeSubpath()
            ctx.fill(gem.applying(t), with: .color(color))
            ctx.stroke(gem.applying(t), with: .color(color), style: StrokeStyle(lineWidth: 6 * s, lineJoin: .round))
        }
        .aspectRatio(1, contentMode: .fit)
    }
}

/// The Claw in its accent square, as the Home header and lockup draw it.
struct ClawMark: View {
    var size: CGFloat
    @Environment(\.accent) private var accent

    var body: some View {
        RoundedRectangle(cornerRadius: size * 34 / 120, style: .continuous)
            .fill(accent)
            .frame(width: size, height: size)
            .overlay(ClawGlyph(color: D.ink))
    }
}

/// The "live" dot: opacity 1→0.35 and scale 1→0.8 over 1.6s.
struct PulseDot: View {
    var color: Color
    var animate = true
    @State private var dim = false

    var body: some View {
        Circle().fill(color).frame(width: 7, height: 7)
            .scaleEffect(dim && animate ? 0.8 : 1)
            .opacity(dim && animate ? 0.35 : 1)
            .onAppear {
                withAnimation(.easeInOut(duration: 0.8).repeatForever(autoreverses: true)) { dim = true }
            }
    }
}

/// 2px ticks every 5px — filled ticks in the accent over grey ones.
struct SegmentedBar: View {
    var fraction: Double
    var height: CGFloat
    var fill: Color

    var body: some View {
        Canvas { ctx, size in
            let cut = size.width * min(max(fraction, 0), 1)
            var x: CGFloat = 0
            while x < size.width {
                ctx.fill(Path(CGRect(x: x, y: 0, width: 2, height: size.height)),
                         with: .color(x < cut ? fill : D.track))
                x += 5
            }
        }
        .frame(height: height)
    }
}

struct PlatformBadge: View {
    var platform: Platform?
    var size: CGFloat = 20

    var body: some View {
        if let platform {
            Text(platform.rawValue)
                .font(GFont.mono(size * 0.45, 600)).foregroundStyle(D.ink)
                .frame(width: size, height: size)
                .background(RoundedRectangle(cornerRadius: size * 0.3).fill(platform.color))
        }
    }
}

struct DurationBadge: View {
    var text: String
    var body: some View {
        if !text.isEmpty {
            Text(text).font(GFont.mono(10, 500)).foregroundStyle(D.text)
                .padding(.horizontal, 6).padding(.vertical, 2)
                .background(RoundedRectangle(cornerRadius: 6).fill(Color.black.opacity(0.7)))
        }
    }
}

// MARK: - Controls

/// 44pt square icon button — the design's minimum target.
struct IconBox: View {
    var symbol: GIcon
    var label: String
    var size: CGFloat = 44
    var iconSize: CGFloat = 20
    var radius: CGFloat = 14
    var background: Color = D.card
    var border: Color? = D.lineStrong
    var tint: Color = D.text
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            GIconView(icon: symbol, color: tint).frame(width: iconSize, height: iconSize)
                .frame(width: size, height: size)
                .background(RoundedRectangle(cornerRadius: radius).fill(background))
                .overlay(RoundedRectangle(cornerRadius: radius).strokeBorder(border ?? .clear, lineWidth: 1))
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .help(label)
        .accessibilityLabel(label)
    }
}

/// A solid action button: the accent CTA, or the raised secondary one.
struct PillButton: View {
    var title: String
    var icon: GIcon?
    var primary = true
    var height: CGFloat = 52
    var trailing: String? = nil
    var enabled = true
    var action: () -> Void
    @Environment(\.accent) private var accent

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                if let icon { GIconView(icon: icon, color: fg).frame(width: 19, height: 19) }
                Text(title).font(primary ? GFont.grotesk(16.5, 700) : GFont.inter(14.5, 600)).foregroundStyle(fg)
                if let trailing { Text(trailing).font(GFont.mono(12.5, 600)).foregroundStyle(fg.opacity(0.7)) }
            }
            .padding(.horizontal, 18)
            .frame(maxWidth: primary ? .infinity : nil, minHeight: height)
            .background(RoundedRectangle(cornerRadius: 18).fill(bg))
            .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(primary ? .clear : D.lineRaised, lineWidth: 1))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }

    private var bg: Color { !enabled ? D.raised : primary ? accent : D.raised }
    private var fg: Color { !enabled ? D.faint : primary ? D.ink : D.text }
}

/// 52×32 switch: accent track with an ink knob when on.
struct GSwitch: View {
    var on: Bool
    @Environment(\.accent) private var accent

    var body: some View {
        Capsule().fill(on ? accent : D.lineDashed)
            .frame(width: 52, height: 32)
            .overlay(alignment: on ? .trailing : .leading) {
                Circle().fill(on ? D.ink : D.text2).frame(width: 26, height: 26)
                    .shadow(color: .black.opacity(0.35), radius: 3, y: 2).padding(3)
            }
            .animation(.easeOut(duration: 0.15), value: on)
    }
}

/// Uppercase mono label above each group.
struct Eyebrow: View {
    var text: String
    var color: Color = D.text3
    var body: some View { Text(text).eyebrow(color) }
}

struct Spinner: View {
    var body: some View { ProgressView().controlSize(.small).tint(D.text2) }
}

// MARK: - Pictures

/// Cover image from the source site, on the design's #222 placeholder.
struct Thumb: View {
    var url: URL?
    var fallbackPath: String? = nil

    var body: some View {
        ZStack {
            D.placeholder
            if let url {
                AsyncImage(url: url) { phase in
                    if let image = phase.image { image.resizable().scaledToFill() }
                }
            } else if let fallbackPath {
                LocalThumb(path: fallbackPath)
            }
        }
        .clipped()
    }
}

/// A frame from the file itself, for downloads with no cover on record.
struct LocalThumb: View {
    var path: String
    @State private var image: NSImage?

    var body: some View {
        ZStack {
            if let image { Image(nsImage: image).resizable().scaledToFill() }
        }
        .task(id: path) {
            let request = QLThumbnailGenerator.Request(
                fileAt: URL(fileURLWithPath: path), size: CGSize(width: 360, height: 360),
                scale: 2, representationTypes: .thumbnail)
            if let rep = try? await QLThumbnailGenerator.shared.generateBestRepresentation(for: request) {
                image = rep.nsImage
            }
        }
    }
}

/// Decorative waveform for audio tiles; the design draws fixed heights too.
struct Waveform: View {
    var heights: [CGFloat]
    var played: Int
    var color: Color

    var body: some View {
        HStack(alignment: .center, spacing: 2) {
            ForEach(heights.indices, id: \.self) { i in
                RoundedRectangle(cornerRadius: 2).fill(color.opacity(i < played ? 1 : 0.35))
                    .frame(height: heights[i])
            }
        }
    }

    static let small: [CGFloat] = [10, 18, 26, 14, 32, 22, 38, 16, 28, 34, 12, 24, 36, 20, 30, 14, 26, 38, 18, 28, 12, 22, 32, 16]
    static let large: [CGFloat] = [14, 26, 18, 34, 22, 40, 28, 46, 20, 36, 30, 50, 24, 42, 32, 18, 38, 26, 44, 16, 30, 22, 36, 14, 28, 20, 32, 12]
}

/// Throughput: dashed baseline, tinted area, the latest point marked.
struct Sparkline: View {
    var samples: [Double]
    var color: Color

    var body: some View {
        Canvas { ctx, size in
            let base = size.height - 3.5
            var dash = Path(); dash.move(to: CGPoint(x: 0, y: base)); dash.addLine(to: CGPoint(x: size.width, y: base))
            ctx.stroke(dash, with: .color(D.track), style: StrokeStyle(lineWidth: 1, dash: [3, 4]))
            guard samples.count > 1 else { return }
            let peak = max(samples.max() ?? 0, 0.5)
            let step = size.width / CGFloat(samples.count - 1)
            let pts = samples.enumerated().map { i, v in
                CGPoint(x: CGFloat(i) * step, y: base - CGFloat(v / peak) * (size.height - 12))
            }
            var line = Path(); line.addLines(pts)
            var area = line; area.addLine(to: CGPoint(x: pts.last!.x, y: base)); area.addLine(to: CGPoint(x: 0, y: base)); area.closeSubpath()
            ctx.fill(area, with: .color(color.opacity(0.12)))
            ctx.stroke(line, with: .color(color), style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
            let end = pts.last!
            ctx.fill(Path(ellipseIn: CGRect(x: end.x - 6, y: end.y - 6, width: 12, height: 12)), with: .color(color.opacity(0.2)))
            ctx.fill(Path(ellipseIn: CGRect(x: end.x - 3, y: end.y - 3, width: 6, height: 6)), with: .color(color))
        }
    }
}

// MARK: - Surfaces

extension View {
    /// The bordered dark card every group sits in.
    func darkCard(radius: CGFloat = 22, fill: Color = D.card) -> some View {
        background(RoundedRectangle(cornerRadius: radius, style: .continuous).fill(fill))
            .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).strokeBorder(D.line, lineWidth: 1))
    }
}

enum Tab: String, CaseIterable, Identifiable {
    case home = "Home", downloads = "Downloads", library = "Library", settings = "Settings"
    var id: String { rawValue }

    var icon: GIcon {
        switch self {
        case .home: return .home
        case .downloads: return .downloads
        case .library: return .library
        case .settings: return .settings
        }
    }
}

/// The floating pill bar: the current tab is an accent pill with its label,
/// the others bare icons, and Downloads carries the active count.
struct PillNav: View {
    @Binding var current: Tab
    var badge: Int
    @Environment(\.accent) private var accent

    var body: some View {
        HStack(spacing: 6) {
            ForEach(Tab.allCases) { tab in
                Button { current = tab } label: {
                    if tab == current {
                        HStack(spacing: 8) {
                            GIconView(icon: tab.icon, color: D.ink).frame(width: 19, height: 19)
                            Text(tab.rawValue).font(GFont.inter(14, 600)).foregroundStyle(D.ink)
                        }
                        .padding(.horizontal, 18).frame(height: 46)
                        .background(RoundedRectangle(cornerRadius: 16).fill(accent))
                    } else {
                        GIconView(icon: tab.icon, color: D.text3).frame(width: 21, height: 21)
                            .frame(width: 60, height: 46)
                            .overlay(alignment: .topTrailing) {
                                if tab == .downloads && badge > 0 {
                                    Text("\(badge)").font(GFont.mono(10, 600)).foregroundStyle(D.ink)
                                        .padding(.horizontal, 4).frame(minWidth: 16, minHeight: 16)
                                        .background(Capsule().fill(accent)).offset(x: -10, y: 6)
                                }
                            }
                            .contentShape(Rectangle())
                    }
                }
                .buttonStyle(.plain)
                .help(tab.rawValue)
                .keyboardShortcut(KeyEquivalent(Character("\(Tab.allCases.firstIndex(of: tab)! + 1)")), modifiers: .command)
            }
        }
        .padding(.horizontal, 9).frame(height: 64)
        .background(RoundedRectangle(cornerRadius: 24, style: .continuous).fill(D.navGlass))
        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(D.lineNav, lineWidth: 1))
        .shadow(color: .black.opacity(0.55), radius: 20, y: 18)
        .animation(.easeOut(duration: 0.15), value: current)
    }
}

/// Confirmation that a download landed, with a jump to it.
struct SavedToast: View {
    var text: String
    var action: String
    var onAction: () -> Void
    @Environment(\.accent) private var accent

    var body: some View {
        HStack(spacing: 10) {
            GIconView(icon: .check, color: accent).frame(width: 15, height: 15)
            Text(text).font(GFont.inter(13.5, 600)).foregroundStyle(D.text).lineLimit(1)
            Spacer(minLength: 12)
            Button(action: onAction) { Text(action).font(GFont.mono(12, 500)).foregroundStyle(accent) }
                .buttonStyle(.plain)
        }
        .padding(.horizontal, 16).frame(height: 48).frame(maxWidth: 440)
        .background(RoundedRectangle(cornerRadius: 18).fill(D.raised))
        .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(D.lineRaised, lineWidth: 1))
        .shadow(color: .black.opacity(0.5), radius: 16, y: 8)
    }
}
