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

    // macOS icons leave a margin and use a continuous-corner rounded square.
    let inset = size * 0.085
    let body = NSRect(x: inset, y: inset, width: size - inset * 2, height: size - inset * 2)
    let corner = size * 0.2237
    let squircle = NSBezierPath(roundedRect: body, xRadius: corner, yRadius: corner)

    let gradient = NSGradient(colors: [
        NSColor(srgbRed: 0.38, green: 0.29, blue: 0.93, alpha: 1),
        NSColor(srgbRed: 0.60, green: 0.31, blue: 0.93, alpha: 1),
    ])
    gradient?.draw(in: squircle, angle: -90)

    // Thin light rim so the icon keeps definition on dark backgrounds.
    NSColor(white: 1, alpha: 0.18).setStroke()
    squircle.lineWidth = max(1, size * 0.006)
    squircle.stroke()

    NSColor.white.setFill()

    // Downward arrow: stem, then head.
    let stem = NSRect(
        x: size * 0.455, y: size * 0.455,
        width: size * 0.09, height: size * 0.28)
    NSBezierPath(
        roundedRect: stem, xRadius: size * 0.045, yRadius: size * 0.045
    ).fill()

    let head = NSBezierPath()
    head.move(to: NSPoint(x: size * 0.365, y: size * 0.475))
    head.line(to: NSPoint(x: size * 0.635, y: size * 0.475))
    head.line(to: NSPoint(x: size * 0.500, y: size * 0.320))
    head.close()
    head.fill()

    // Tray line underneath.
    let tray = NSRect(
        x: size * 0.315, y: size * 0.235,
        width: size * 0.370, height: size * 0.055)
    NSBezierPath(
        roundedRect: tray, xRadius: size * 0.027, yRadius: size * 0.027
    ).fill()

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
