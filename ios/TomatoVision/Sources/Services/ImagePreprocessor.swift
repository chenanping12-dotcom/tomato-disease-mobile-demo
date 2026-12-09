import CoreGraphics
import Foundation
import UIKit

struct PreparedImage {
    let data: Data
    let width: Int
    let height: Int
    let originalWidth: Int
    let originalHeight: Int
    let gain: Float
    let padX: Float
    let padY: Float
}

enum ImagePreprocessor {
    static let detectionSize = 640
    static let classificationSize = 224
    static let stride = 32
    static let paddingValue: UInt8 = 114

    static func normalized(_ image: UIImage, maxEdge: CGFloat = 1280) -> UIImage? {
        guard image.size.width > 0, image.size.height > 0 else { return nil }
        let scale = min(1, maxEdge / max(image.size.width, image.size.height))
        let size = CGSize(width: max(1, (image.size.width * scale).rounded()),
                          height: max(1, (image.size.height * scale).rounded()))
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: size, format: format)
        return renderer.image { _ in image.draw(in: CGRect(origin: .zero, size: size)) }
    }

    static func detectionInput(_ image: UIImage) throws -> PreparedImage {
        guard let cgImage = image.cgImage else { throw InferenceError.invalidImage }
        let sourceWidth = cgImage.width
        let sourceHeight = cgImage.height
        let gain = min(Double(detectionSize) / Double(sourceWidth), Double(detectionSize) / Double(sourceHeight))
        let resizedWidth = max(1, Int((Double(sourceWidth) * gain).rounded(.toNearestOrEven)))
        let resizedHeight = max(1, Int((Double(sourceHeight) * gain).rounded(.toNearestOrEven)))
        let padWidth = (detectionSize - resizedWidth) % stride
        let padHeight = (detectionSize - resizedHeight) % stride
        let left = Int((Double(padWidth) / 2 - 0.1).rounded(.toNearestOrEven))
        let top = Int((Double(padHeight) / 2 - 0.1).rounded(.toNearestOrEven))
        let right = padWidth - left
        let bottom = padHeight - top
        let width = left + resizedWidth + right
        let height = top + resizedHeight + bottom

        var pixels = try makeRGBA(width: width, height: height, cgImage: cgImage,
                                  drawRect: CGRect(x: left, y: top, width: resizedWidth, height: resizedHeight),
                                  background: paddingValue)
        return PreparedImage(
            data: nchwData(&pixels, width: width, height: height),
            width: width,
            height: height,
            originalWidth: sourceWidth,
            originalHeight: sourceHeight,
            gain: Float(gain),
            padX: Float(left),
            padY: Float(top)
        )
    }

    static func classificationInput(_ image: UIImage) throws -> Data {
        guard let cgImage = image.cgImage else { throw InferenceError.invalidImage }
        let sourceWidth = cgImage.width
        let sourceHeight = cgImage.height
        let size = classificationSize
        let scale = Double(size) / Double(min(sourceWidth, sourceHeight))
        let resizedWidth = sourceWidth <= sourceHeight ? size : max(size, Int((Double(sourceWidth) * scale).rounded(.toNearestOrEven)))
        let resizedHeight = sourceWidth <= sourceHeight ? max(size, Int((Double(sourceHeight) * scale).rounded(.toNearestOrEven))) : size
        let left = (resizedWidth - size) / 2
        let top = (resizedHeight - size) / 2
        var pixels = try makeRGBA(width: size, height: size, cgImage: cgImage,
                                  drawRect: CGRect(x: -left, y: -top, width: resizedWidth, height: resizedHeight),
                                  background: 0)
        return nchwData(&pixels, width: size, height: size)
    }

    private static func makeRGBA(width: Int, height: Int, cgImage: CGImage,
                                 drawRect: CGRect, background: UInt8) throws -> [UInt8] {
        var pixels = [UInt8](repeating: background, count: width * height * 4)
        let rendered = pixels.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(data: buffer.baseAddress,
                                          width: width,
                                          height: height,
                                          bitsPerComponent: 8,
                                          bytesPerRow: width * 4,
                                          space: CGColorSpaceCreateDeviceRGB(),
                                          bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue | CGBitmapInfo.byteOrder32Big.rawValue)
            else { return false }
            context.interpolationQuality = .high
            context.translateBy(x: 0, y: CGFloat(height))
            context.scaleBy(x: 1, y: -1)
            context.draw(cgImage, in: drawRect)
            return true
        }
        guard rendered else { throw InferenceError.preprocessingFailed }
        return pixels
    }

    private static func nchwData(_ pixels: inout [UInt8], width: Int, height: Int) -> Data {
        let pixelCount = width * height
        var values = [Float](repeating: 0, count: pixelCount * 3)
        for index in 0..<pixelCount {
            values[index] = Float(pixels[index * 4]) / 255
            values[pixelCount + index] = Float(pixels[index * 4 + 1]) / 255
            values[pixelCount * 2 + index] = Float(pixels[index * 4 + 2]) / 255
        }
        return values.withUnsafeBufferPointer { buffer in
            Data(bytes: buffer.baseAddress!, count: buffer.count * MemoryLayout<Float>.stride)
        }
    }
}

enum InferenceError: LocalizedError {
    case invalidImage
    case preprocessingFailed
    case modelUnavailable(String)
    case runtime(String)

    var errorDescription: String? {
        switch self {
        case .invalidImage: "无法读取该图片，请换一张图片再试。"
        case .preprocessingFailed: "图片预处理失败，请换一张图片再试。"
        case .modelUnavailable(let name): "找不到模型文件：\(name)"
        case .runtime(let message): "模型推理失败：\(message)"
        }
    }
}
