import AppKit
import CoreText
import SwiftUI

/// "Darkroom" — the redesign's palette, shared with the Android app so the two
/// stay one product. Names follow role, not value.
enum D {
    static let ground = Color(hex: 0x0C0C0E)
    static let card = Color(hex: 0x151517)
    static let field = Color(hex: 0x111113)
    static let sheet = Color(hex: 0x141416)
    static let option = Color(hex: 0x18181B)
    static let raised = Color(hex: 0x1F1F23)
    static let chip = Color(hex: 0x26262A)
    static let placeholder = Color(hex: 0x222222)

    static let line = Color(hex: 0x232327)
    static let lineStrong = Color(hex: 0x26262A)
    static let lineRaised = Color(hex: 0x2E2E33)
    static let lineNav = Color(hex: 0x2A2A2F)
    static let lineDashed = Color(hex: 0x34343A)
    static let track = Color(hex: 0x2C2C31)
    static let ring = Color(hex: 0x4A4A50)

    static let text = Color(hex: 0xF3F3EF)
    static let text2 = Color(hex: 0xC8C8CD)
    static let text3 = Color(hex: 0xA4A4AA)
    static let muted = Color(hex: 0x8E8E94)
    static let faint = Color(hex: 0x6A6A70)
    static let ink = Color(hex: 0x0C0C0E)
    static let navGlass = Color(hex: 0x161619).opacity(0.94)

    static let errorTile = Color(hex: 0xFF6B5A).opacity(0.12)
    static let errorIcon = Color(hex: 0xFF7B6B)
    static let errorText = Color(hex: 0xFF8A7D)
}

extension Color {
    init(hex: UInt32) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255,
            opacity: 1)
    }
}

/// The four accents the Settings swatches offer.
enum Accent: String, CaseIterable, Identifiable {
    case lime, ember, ice, lilac

    var id: String { rawValue }
    var label: String { rawValue.capitalized }

    var color: Color {
        switch self {
        case .lime: return Color(hex: 0xD4FF3F)
        case .ember: return Color(hex: 0xFF8A3D)
        case .ice: return Color(hex: 0x5BE7FF)
        case .lilac: return Color(hex: 0xB9A6FF)
        }
    }
}

/// Source badges: the two-letter tiles on every thumbnail.
enum Platform: String, CaseIterable, Identifiable {
    case youtube = "YT", instagram = "IG", tiktok = "TT", x = "X"

    var id: String { rawValue }

    var label: String {
        switch self {
        case .youtube: return "YouTube"
        case .instagram: return "Instagram"
        case .tiktok: return "TikTok"
        case .x: return "X"
        }
    }

    var color: Color {
        switch self {
        case .youtube: return Color(hex: 0xFF6A5E)
        case .instagram: return Color(hex: 0xFF8A5B)
        case .tiktok: return Color(hex: 0x5EE6EB)
        case .x: return Color(hex: 0xEDEDED)
        }
    }

    /// From yt-dlp's extractor key: "Youtube", "YoutubeTab", "Twitter"…
    static func from(extractor: String?) -> Platform? {
        guard let e = extractor?.lowercased() else { return nil }
        if e.hasPrefix("youtube") { return .youtube }
        if e.hasPrefix("instagram") { return .instagram }
        if e.hasPrefix("tiktok") { return .tiktok }
        if e.hasPrefix("twitter") || e == "x" { return .x }
        return nil
    }
}

private struct AccentKey: EnvironmentKey {
    static let defaultValue = Accent.lime.color
}

extension EnvironmentValues {
    var accent: Color {
        get { self[AccentKey.self] }
        set { self[AccentKey.self] = newValue }
    }
}

// MARK: - Type

/// The bundled fonts are variable; weights are picked on the wght axis rather
/// than relying on named instances, which SwiftUI's `.weight()` may not reach.
enum GFont {

    /// Registers the fonts shipped in Contents/Resources/Fonts. Called once at launch.
    static func register() {
        guard let dir = Bundle.main.resourceURL?.appendingPathComponent("Fonts"),
              let files = try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)
        else { return }
        for url in files where url.pathExtension == "ttf" {
            CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
        }
    }

    private static let wght = NSNumber(value: 0x7767_6874)   // 'wght'

    static func make(_ family: String, _ size: CGFloat, _ weight: CGFloat) -> Font {
        let descriptor = NSFontDescriptor(fontAttributes: [.family: family])
            .addingAttributes([.variation: [wght: weight]])
        let font = NSFont(descriptor: descriptor, size: size) ?? .systemFont(ofSize: size)
        return Font(font)
    }

    static func grotesk(_ size: CGFloat, _ weight: CGFloat = 600) -> Font { make("Space Grotesk", size, weight) }
    static func mono(_ size: CGFloat, _ weight: CGFloat = 400) -> Font { make("JetBrains Mono", size, weight) }
    static func inter(_ size: CGFloat, _ weight: CGFloat = 400) -> Font { make("Inter", size, weight) }
}

/// Text roles from the design, with their letter-spacing in ems.
extension View {
    func wordmark() -> some View { font(GFont.grotesk(25, 700)).tracking(-1.0).foregroundStyle(D.text) }
    func pageTitle() -> some View { font(GFont.grotesk(31, 700)).tracking(-1.24).foregroundStyle(D.text) }
    func sectionTitle() -> some View { font(GFont.grotesk(18, 600)).tracking(-0.36).foregroundStyle(D.text) }
    func cardTitle() -> some View { font(GFont.grotesk(21, 600)).tracking(-0.42).foregroundStyle(D.text) }
    func eyebrow(_ color: Color = D.text3) -> some View {
        font(GFont.mono(11, 500)).tracking(1.1).textCase(.uppercase).foregroundStyle(color)
    }
    func monoMeta(_ color: Color = D.muted, size: CGFloat = 11) -> some View {
        font(GFont.mono(size, 400)).foregroundStyle(color)
    }
    func body15(_ color: Color = D.text) -> some View { font(GFont.inter(15, 400)).foregroundStyle(color) }
    func item(_ color: Color = D.text) -> some View { font(GFont.inter(14.5, 600)).foregroundStyle(color) }
    func itemMedium(_ color: Color = D.text) -> some View { font(GFont.inter(14.5, 500)).foregroundStyle(color) }
    func label14(_ color: Color = D.text) -> some View { font(GFont.inter(14, 600)).foregroundStyle(color) }
    func sub(_ color: Color = D.muted) -> some View { font(GFont.inter(12.5, 400)).foregroundStyle(color) }
}
