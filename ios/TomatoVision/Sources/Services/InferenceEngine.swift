import Foundation
import UIKit

final class InferenceEngine {
    private let environment: ORTEnv
    private let detector: ORTSession
    private let classifier: ORTSession

    init() throws {
        guard let detectorURL = Bundle.main.url(forResource: "best_dynamic", withExtension: "onnx", subdirectory: "Models") else {
            throw InferenceError.modelUnavailable("best_dynamic.onnx")
        }
        guard let classifierURL = Bundle.main.url(forResource: "best_n_cls", withExtension: "onnx", subdirectory: "Models") else {
            throw InferenceError.modelUnavailable("best_n_cls.onnx")
        }
        environment = try ORTEnv(loggingLevel: ORTLoggingLevel.warning)
        detector = try ORTSession(env: environment, modelPath: detectorURL.path, sessionOptions: nil)
        classifier = try ORTSession(env: environment, modelPath: classifierURL.path, sessionOptions: nil)
    }

    func recognize(_ image: UIImage, mode: RecognitionMode, fileName: String) throws -> RecognitionResult {
        let start = Date()
        switch mode {
        case .detect:
            let prepared = try ImagePreprocessor.detectionInput(image)
            let raw = try run(session: detector, data: prepared.data,
                              shape: [1, 3, prepared.height, prepared.width])
            let detections = Self.decode(raw: raw,
                                         originalWidth: prepared.originalWidth,
                                         originalHeight: prepared.originalHeight,
                                         gain: prepared.gain,
                                         padX: prepared.padX,
                                         padY: prepared.padY)
            return RecognitionResult(id: UUID(), createdAt: Date(), mode: mode, imageName: fileName,
                                     imageWidth: prepared.originalWidth, imageHeight: prepared.originalHeight,
                                     detections: detections, classificationID: nil, classificationConfidence: nil,
                                     inferenceMilliseconds: Int(Date().timeIntervalSince(start) * 1000))
        case .classify:
            let input = try ImagePreprocessor.classificationInput(image)
            let probabilities = try run(session: classifier, data: input, shape: [1, 3, 224, 224])
            guard let best = probabilities.enumerated().max(by: { $0.element < $1.element }) else {
                throw InferenceError.runtime("分类模型没有返回结果")
            }
            return RecognitionResult(id: UUID(), createdAt: Date(), mode: mode, imageName: fileName,
                                     imageWidth: image.cgImage?.width ?? Int(image.size.width),
                                     imageHeight: image.cgImage?.height ?? Int(image.size.height),
                                     detections: [], classificationID: best.offset,
                                     classificationConfidence: best.element,
                                     inferenceMilliseconds: Int(Date().timeIntervalSince(start) * 1000))
        case .maturity, .stem:
            throw InferenceError.runtime("该功能尚未实现")
        }
    }

    private func run(session: ORTSession, data: Data, shape: [Int]) throws -> [Float] {
        guard let inputName = try session.inputNames().first,
              let outputName = try session.outputNames().first else {
            throw InferenceError.runtime("模型输入或输出签名无效")
        }
        let input = try ORTValue(tensorData: NSMutableData(data: data),
                                 elementType: ORTTensorElementDataType.float,
                                 shape: shape.map { NSNumber(value: $0) })
        let outputs = try session.run(withInputs: [inputName: input], outputNames: [outputName], runOptions: nil)
        guard let output = outputs[outputName] else {
            throw InferenceError.runtime("无法读取模型输出")
        }
        let values = try output.tensorData() as Data
        return values.withUnsafeBytes { buffer in
            Array(buffer.bindMemory(to: Float.self))
        }
    }

    private static func decode(raw: [Float], originalWidth: Int, originalHeight: Int,
                               gain: Float, padX: Float, padY: Float,
                               confidenceThreshold: Float = 0.35,
                               iouThreshold: Float = 0.45,
                               maxDetections: Int = 300) -> [Detection] {
        let classCount = 10
        guard raw.count >= classCount + 4, raw.count % (classCount + 4) == 0 else { return [] }
        let anchors = raw.count / (classCount + 4)
        var candidates: [(classID: Int, confidence: Float, box: BoundingBox)] = []

        for anchor in 0..<anchors {
            var bestClass = -1
            var bestScore = confidenceThreshold
            for classID in 0..<classCount {
                let score = raw[(classID + 4) * anchors + anchor]
                if score > bestScore {
                    bestScore = score
                    bestClass = classID
                }
            }
            guard bestClass >= 0 else { continue }

            let centerX = raw[anchor]
            let centerY = raw[anchors + anchor]
            let width = raw[anchors * 2 + anchor]
            let height = raw[anchors * 3 + anchor]
            let box = BoundingBox(
                x1: min(Float(originalWidth), max(0, (centerX - width / 2 - padX) / gain)),
                y1: min(Float(originalHeight), max(0, (centerY - height / 2 - padY) / gain)),
                x2: min(Float(originalWidth), max(0, (centerX + width / 2 - padX) / gain)),
                y2: min(Float(originalHeight), max(0, (centerY + height / 2 - padY) / gain))
            )
            candidates.append((bestClass, bestScore, box))
        }

        candidates.sort { $0.confidence > $1.confidence }
        var kept: [(classID: Int, confidence: Float, box: BoundingBox)] = []
        for candidate in candidates {
            let overlaps = kept.contains { prior in
                prior.classID == candidate.classID && intersectionOverUnion(prior.box, candidate.box) > iouThreshold
            }
            if !overlaps {
                kept.append(candidate)
                if kept.count == maxDetections { break }
            }
        }
        return kept.map { Detection(classID: $0.classID, confidence: $0.confidence, box: $0.box) }
    }

    private static func intersectionOverUnion(_ lhs: BoundingBox, _ rhs: BoundingBox) -> Float {
        let width = max(0, min(lhs.x2, rhs.x2) - max(lhs.x1, rhs.x1))
        let height = max(0, min(lhs.y2, rhs.y2) - max(lhs.y1, rhs.y1))
        let intersection = width * height
        let leftArea = max(0, lhs.x2 - lhs.x1) * max(0, lhs.y2 - lhs.y1)
        let rightArea = max(0, rhs.x2 - rhs.x1) * max(0, rhs.y2 - rhs.y1)
        let union = leftArea + rightArea - intersection
        return union > 0 ? intersection / union : 0
    }
}
