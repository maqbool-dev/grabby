import SwiftUI

/**
 * The redesign's own icon paths, verbatim from the canvas, drawn in a 24-unit
 * box. SwiftUI has no SVG parser, so `SVGPath` below reads the subset these
 * icons use: M L H V A Z in both cases.
 */
enum GIcon {
    case search, close, grab, music, link, paste, pause, play, home, downloads, library,
         settings, external, folder, video, minus, plus, alert, retry, chevron, check, reveal

    fileprivate enum Part {
        case stroke(String)
        case fill(String)
        case circle(CGFloat, CGFloat, CGFloat)
        case rect(CGFloat, CGFloat, CGFloat, CGFloat, CGFloat)
    }

    fileprivate var width: CGFloat {
        switch self {
        case .close, .chevron, .retry: return 2.2
        case .grab, .pause, .minus, .plus, .check: return 2.4
        default: return 2
        }
    }

    fileprivate var parts: [Part] {
        switch self {
        case .search: return [.circle(11, 11, 7), .stroke("M20 20l-3.5-3.5")]
        case .close: return [.stroke("M6 6l12 12M18 6L6 18")]
        case .grab: return [.stroke("M12 4v11"), .stroke("M7 10.5l5 5 5-5"), .stroke("M5 20h14")]
        case .music: return [.stroke("M9 18V5l11-2v13"), .circle(6.5, 18, 2.5), .circle(17.5, 16, 2.5)]
        case .link: return [
            .stroke("M10 14a4.5 4.5 0 0 0 6.36 0l3.18-3.18a4.5 4.5 0 0 0-6.36-6.36L12 5.64"),
            .stroke("M14 10a4.5 4.5 0 0 0-6.36 0l-3.18 3.18a4.5 4.5 0 0 0 6.36 6.36L12 18.36"),
        ]
        case .paste: return [
            .stroke("M9 3.5h6v3H9z"),
            .stroke("M8 5H6.5A1.5 1.5 0 0 0 5 6.5v13A1.5 1.5 0 0 0 6.5 21h11a1.5 1.5 0 0 0 1.5-1.5v-13A1.5 1.5 0 0 0 17.5 5H16"),
        ]
        case .pause: return [.stroke("M9 5.5v13M15 5.5v13")]
        case .play: return [.fill("M8 5.5v13l11-6.5z")]
        case .home: return [.stroke("M3.5 10.5L12 3.5l8.5 7V19a2 2 0 0 1-2 2H15v-6H9v6H5.5a2 2 0 0 1-2-2z")]
        case .downloads: return [.stroke("M12 3v12"), .stroke("M7 10l5 5 5-5"), .stroke("M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2")]
        case .library: return [.rect(3.5, 3.5, 7, 7, 2), .rect(13.5, 3.5, 7, 7, 2), .rect(3.5, 13.5, 7, 7, 2), .rect(13.5, 13.5, 7, 7, 2)]
        case .settings: return [.stroke("M4 7h9"), .stroke("M17.5 7H20"), .circle(15.2, 7, 2.2),
                                .stroke("M4 17h2.5"), .stroke("M11 17h9"), .circle(8.8, 17, 2.2)]
        case .external: return [.stroke("M14 4h6v6"), .stroke("M20 4l-9 9"),
                                .stroke("M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4")]
        case .folder: return [.stroke("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")]
        case .video: return [.rect(3, 5, 18, 14, 3), .fill("M10 9.5v5l4.5-2.5z")]
        case .minus: return [.stroke("M6 12h12")]
        case .plus: return [.stroke("M6 12h12M12 6v12")]
        case .alert: return [.circle(12, 12, 9), .stroke("M12 7.5v5.5"), .stroke("M12 16.5v.01")]
        case .retry: return [.stroke("M20 12a8 8 0 1 1-2.34-5.66"), .stroke("M20 4v5h-5")]
        case .chevron: return [.stroke("M9 6l6 6-6 6")]
        case .check: return [.stroke("M20 6 9 17l-5-5")]
        case .reveal: return [.circle(11, 11, 7), .stroke("M20 20l-3.5-3.5"), .stroke("M8.5 11h5M11 8.5v5")]
        }
    }
}

struct GIconView: View {
    var icon: GIcon
    var color: Color

    var body: some View {
        Canvas { ctx, size in
            let s = size.width / 24
            let t = CGAffineTransform(scaleX: s, y: s)
            let style = StrokeStyle(lineWidth: icon.width * s, lineCap: .round, lineJoin: .round)
            for part in icon.parts {
                switch part {
                case .stroke(let d):
                    ctx.stroke(SVGPath.parse(d).applying(t), with: .color(color), style: style)
                case .fill(let d):
                    ctx.fill(SVGPath.parse(d).applying(t), with: .color(color))
                case .circle(let cx, let cy, let r):
                    ctx.stroke(Path(ellipseIn: CGRect(x: cx - r, y: cy - r, width: 2 * r, height: 2 * r)).applying(t),
                               with: .color(color), style: style)
                case .rect(let x, let y, let w, let h, let r):
                    ctx.stroke(Path(roundedRect: CGRect(x: x, y: y, width: w, height: h), cornerRadius: r).applying(t),
                               with: .color(color), style: style)
                }
            }
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityHidden(true)
    }
}

/// Minimal SVG path reader: M L H V A Z, absolute and relative, with implicit
/// repeats ("M20 6 9 17" is a move then a line). Arcs become cubic Béziers.
enum SVGPath {

    static func parse(_ d: String) -> Path {
        var path = Path()
        let tokens = tokenize(d)
        var i = 0
        var cmd: Character = "M"
        var cur = CGPoint.zero
        var start = CGPoint.zero

        func num() -> CGFloat {
            defer { i += 1 }
            if case .number(let v) = tokens[i] { return v }
            return 0
        }
        func hasNumber() -> Bool {
            if i < tokens.count, case .number = tokens[i] { return true }
            return false
        }

        while i < tokens.count {
            if case .command(let c) = tokens[i] { cmd = c; i += 1 }
            let rel = cmd.isLowercase
            switch cmd.uppercased().first! {
            case "M":
                let x = num(), y = num()
                cur = rel ? CGPoint(x: cur.x + x, y: cur.y + y) : CGPoint(x: x, y: y)
                path.move(to: cur); start = cur
                cmd = rel ? "l" : "L"              // further pairs are lines
            case "L":
                let x = num(), y = num()
                cur = rel ? CGPoint(x: cur.x + x, y: cur.y + y) : CGPoint(x: x, y: y)
                path.addLine(to: cur)
            case "H":
                let x = num(); cur.x = rel ? cur.x + x : x; path.addLine(to: cur)
            case "V":
                let y = num(); cur.y = rel ? cur.y + y : y; path.addLine(to: cur)
            case "A":
                let rx = num(); _ = num(); _ = num()
                let large = num() != 0, sweep = num() != 0
                let x = num(), y = num()
                let end = rel ? CGPoint(x: cur.x + x, y: cur.y + y) : CGPoint(x: x, y: y)
                arc(&path, from: cur, to: end, r: rx, large: large, sweep: sweep)
                cur = end
            case "Z":
                path.closeSubpath(); cur = start
                if !hasNumber() { continue }
            default:
                i += 1
            }
        }
        return path
    }

    /// SVG endpoint arc (circular, unrotated) → centre form → cubic Béziers.
    private static func arc(_ path: inout Path, from p1: CGPoint, to p2: CGPoint, r rIn: CGFloat, large: Bool, sweep: Bool) {
        guard rIn > 0, p1 != p2 else { path.addLine(to: p2); return }
        var r = rIn
        let x1p = (p1.x - p2.x) / 2, y1p = (p1.y - p2.y) / 2
        let lambda = (x1p * x1p + y1p * y1p) / (r * r)
        if lambda > 1 { r *= lambda.squareRoot() }
        let sign: CGFloat = large == sweep ? -1 : 1
        let num = max(0, r * r - x1p * x1p - y1p * y1p)
        let den = x1p * x1p + y1p * y1p
        let coef = sign * (num / den).squareRoot()
        let cxp = coef * y1p, cyp = -coef * x1p
        let c = CGPoint(x: cxp + (p1.x + p2.x) / 2, y: cyp + (p1.y + p2.y) / 2)

        func angle(_ ux: CGFloat, _ uy: CGFloat, _ vx: CGFloat, _ vy: CGFloat) -> CGFloat {
            atan2(ux * vy - uy * vx, ux * vx + uy * vy)
        }
        let ux = (x1p - cxp) / r, uy = (y1p - cyp) / r
        let vx = (-x1p - cxp) / r, vy = (-y1p - cyp) / r
        let theta1 = angle(1, 0, ux, uy)
        var delta = angle(ux, uy, vx, vy)
        if !sweep && delta > 0 { delta -= 2 * .pi }
        if sweep && delta < 0 { delta += 2 * .pi }

        let segments = Int(ceil(abs(delta) / (.pi / 2)))
        let step = delta / CGFloat(segments)
        let k = 4 / 3 * tan(step / 4)
        var a = theta1
        for _ in 0..<segments {
            let b = a + step
            let s0 = CGPoint(x: c.x + r * cos(a), y: c.y + r * sin(a))
            let s3 = CGPoint(x: c.x + r * cos(b), y: c.y + r * sin(b))
            let c1 = CGPoint(x: s0.x - k * r * sin(a), y: s0.y + k * r * cos(a))
            let c2 = CGPoint(x: s3.x + k * r * sin(b), y: s3.y - k * r * cos(b))
            path.addCurve(to: s3, control1: c1, control2: c2)
            a = b
        }
    }

    private enum Token { case command(Character), number(CGFloat) }

    private static func tokenize(_ d: String) -> [Token] {
        var tokens: [Token] = []
        var buffer = ""
        func flush() {
            if !buffer.isEmpty, let v = Double(buffer) { tokens.append(.number(CGFloat(v))) }
            buffer = ""
        }
        for ch in d {
            if ch.isLetter {
                flush(); tokens.append(.command(ch))
            } else if ch == "-" {
                // A minus starts a new number unless it follows an exponent.
                if !buffer.isEmpty && !buffer.hasSuffix("e") { flush() }
                buffer.append(ch)
            } else if ch == "." {
                if buffer.contains(".") { flush() }
                buffer.append(ch)
            } else if ch.isNumber {
                buffer.append(ch)
            } else {
                flush()
            }
        }
        flush()
        return tokens
    }
}
