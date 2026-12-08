import AppKit
import Foundation

// Draws the app icon at every size macOS asks for and writes an .iconset folder.
// Everything is vector, so each size is rendered fresh rather than downscaled.

func renderIcon(pixels: Int) -> Data? {
    let size = CGFloat(pixels)

    guard let rep = NSBitmapImageRep(
        bitmapDataPlanes: nil,
        pixelsWide: pixels,
        pixelsHigh: pixels,
        bitsPerSample: 8,
        samplesPerPixel: 4,
        hasAlpha: true,
        isPlanar: false,
        colorSpaceName: .deviceRGB,
        bytesPerRow: 0,
        bitsPerPixel: 0)
    else { return nil }

    NSGraphicsContext.saveGraphicsState()
    defer { NSGraphicsContext.restoreGraphicsState() }
    NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: rep)
    NSGraphicsContext.current?.imageInterpolation = .high
    NSGraphicsContext.current?.shouldAntialias = true

    // Apple's icon grid: an 824-unit body centred on a 1024 canvas.
    let unit = size / 1024
    let body = NSRect(x: 100 * unit, y: 100 * unit, width: 824 * unit, height: 824 * unit)
    let squircle = NSBezierPath(roundedRect: body, xRadius: 185 * unit, yRadius: 185 * unit)

    // The drop shadow every macOS icon sits on.
    NSGraphicsContext.saveGraphicsState()
    let shadow = NSShadow()
    shadow.shadowColor = NSColor(white: 0, alpha: 0.35)
    shadow.shadowOffset = NSSize(width: 0, height: -10 * unit)
    shadow.shadowBlurRadius = 18 * unit
    shadow.set()
    let lime = NSColor(srgbRed: 0xD4 / 255.0, green: 0xFF / 255.0, blue: 0x3F / 255.0, alpha: 1)
    lime.setFill()
    squircle.fill()
    NSGraphicsContext.restoreGraphicsState()

    // A faint top sheen keeps the flat lime from reading as a sticker.
    NSGradient(colors: [NSColor(white: 1, alpha: 0.16), NSColor(white: 1, alpha: 0)])?
        .draw(in: squircle, angle: -90)

    // The Claw, from the logo sheet: a 120-unit box (y down), mark dropped 13.5.
    let s = body.width / 120
    func p(_ x: CGFloat, _ y: CGFloat) -> NSPoint {
        NSPoint(x: body.minX + x * s, y: body.maxY - (y + 13.5) * s)
    }
    let ink = NSColor(srgbRed: 0x0C / 255.0, green: 0x0C / 255.0, blue: 0x0E / 255.0, alpha: 1)
    ink.setStroke()
    ink.setFill()

    let arms = NSBezierPath()
    arms.lineWidth = 9 * s
    arms.lineCapStyle = .round
    arms.lineJoinStyle = .round
    arms.move(to: p(60, 16)); arms.line(to: p(60, 38))
    arms.move(to: p(45, 38)); arms.line(to: p(75, 38))
    arms.move(to: p(47, 38)); arms.line(to: p(30, 53)); arms.line(to: p(37, 77))
    arms.move(to: p(73, 38)); arms.line(to: p(90, 53)); arms.line(to: p(83, 77))
    arms.stroke()

    let gem = NSBezierPath()
    gem.move(to: p(48, 55)); gem.line(to: p(72, 55)); gem.line(to: p(60, 72)); gem.close()
    gem.lineWidth = 6 * s
    gem.lineJoinStyle = .round
    gem.fill()
    gem.stroke()

    return rep.representation(using: .png, properties: [:])
}

// MARK: - Entry point

let arguments = CommandLine.arguments
guard arguments.count > 1 else {
    FileHandle.standardError.write(Data("usage: makeicon <output.iconset>\n".utf8))
    exit(2)
}

let outputPath = arguments[1]
let fileManager = FileManager.default
try? fileManager.removeItem(atPath: outputPath)
try fileManager.createDirectory(atPath: outputPath, withIntermediateDirectories: true)

// (base point size, scale) pairs required by iconutil.
let variants: [(Int, Int)] = [
    (16, 1), (16, 2),
    (32, 1), (32, 2),
    (128, 1), (128, 2),
    (256, 1), (256, 2),
    (512, 1), (512, 2),
]

for (base, scale) in variants {
    let pixels = base * scale
    guard let data = renderIcon(pixels: pixels) else {
        FileHandle.standardError.write(Data("failed to render \(pixels)px\n".utf8))
        exit(1)
    }
    let suffix = scale == 1 ? "" : "@\(scale)x"
    let name = "icon_\(base)x\(base)\(suffix).png"
    try data.write(to: URL(fileURLWithPath: outputPath).appendingPathComponent(name))
}

print("wrote \(variants.count) images to \(outputPath)")
