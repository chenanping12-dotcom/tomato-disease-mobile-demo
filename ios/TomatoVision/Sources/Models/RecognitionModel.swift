import Foundation
import SwiftUI
import UIKit

@MainActor
final class RecognitionModel: ObservableObject {
    @Published var selectedImage: UIImage?
    @Published var selectedImageName = ""
    @Published var selectedMode: RecognitionMode = .detect
    @Published var result: RecognitionResult?
    @Published var history: [RecognitionResult] = []
    @Published var isAnalyzing = false
    @Published private(set) var isModelReady = false
    @Published private(set) var modelError: String?
    @Published var analysisError: String?

    private var engine: InferenceEngine?
    private let historyStore = HistoryStore()

    init() {
        history = historyStore.load()
        Task { await loadModels() }
    }

    func select(image: UIImage, name: String) {
        guard let normalized = ImagePreprocessor.normalized(image) else {
            analysisError = InferenceError.invalidImage.localizedDescription
            return
        }
        selectedImage = normalized
        selectedImageName = name
        result = nil
        analysisError = nil
    }

    func select(mode: RecognitionMode) {
        selectedMode = mode
        result = nil
        analysisError = nil
    }

    func recognize() {
        guard let selectedImage else {
            analysisError = "请先从相册选择或拍摄一张图片。"
            return
        }
        guard selectedMode == .detect || selectedMode == .classify else {
            analysisError = selectedMode == .maturity
                ? "果实成熟度识别尚未实现，项目中没有对应模型。"
                : "茎粗测量尚未实现，项目中没有对应模型。"
            return
        }
        guard isModelReady, let engine else {
            analysisError = modelError ?? "模型仍在加载，请稍候再试。"
            return
        }

        isAnalyzing = true
        analysisError = nil
        Task {
            do {
                let imageName = selectedImageName
                let mode = selectedMode
                let recognition = try await Task.detached(priority: .userInitiated) {
                    try engine.recognize(selectedImage, mode: mode, fileName: imageName)
                }.value
                result = recognition
                history = historyStore.add(recognition)
            } catch {
                analysisError = error.localizedDescription
            }
            isAnalyzing = false
        }
    }

    func clearHistory() {
        historyStore.clear()
        history = []
    }

    private func loadModels() async {
        do {
            let loadedEngine = try await Task.detached(priority: .userInitiated) {
                try InferenceEngine()
            }.value
            engine = loadedEngine
            isModelReady = true
        } catch {
            modelError = error.localizedDescription
        }
    }
}

private struct HistoryStore {
    private let fileURL: URL

    init() {
        let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        fileURL = documents.appendingPathComponent("recognition-history.json")
    }

    func load() -> [RecognitionResult] {
        guard let data = try? Data(contentsOf: fileURL),
              let results = try? JSONDecoder().decode([RecognitionResult].self, from: data) else {
            return []
        }
        return results.sorted { $0.createdAt > $1.createdAt }
    }

    func add(_ result: RecognitionResult) -> [RecognitionResult] {
        let results = Array(([result] + load()).prefix(50))
        do {
            let data = try JSONEncoder().encode(Array(results))
            try data.write(to: fileURL, options: .atomic)
        } catch {
            // Keep the current recognition visible even if local history cannot be saved.
        }
        return results
    }

    func clear() {
        try? FileManager.default.removeItem(at: fileURL)
    }
}
