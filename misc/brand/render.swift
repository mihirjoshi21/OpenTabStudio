// Draws an SVG file as a PNG file: render.swift input.svg output.png width height [margin]
import AppKit

let args = CommandLine.arguments
guard args.count >= 5, let image = NSImage(contentsOfFile: args[1]), let width = Int(args[3]), let height = Int(args[4]) else {
	print("usage: render input.svg output.png width height [margin]")
	exit(1)
}
let margin = args.count > 5 ? Double(args[5])! : 0
let bitmap = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: width, pixelsHigh: height, bitsPerSample: 8, samplesPerPixel: 4,
	hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: bitmap)
NSGraphicsContext.current!.imageInterpolation = .high
image.draw(in: NSRect(x: margin, y: margin, width: Double(width) - 2 * margin, height: Double(height) - 2 * margin))
NSGraphicsContext.current!.flushGraphics()
try! bitmap.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: args[2]))
