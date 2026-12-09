import SwiftUI

struct DiseaseInfo: Identifiable, Hashable {
    let id: String
    let name: String
    let englishName: String
    let colorHex: String
    let advice: String

    var color: Color {
        Color(hex: colorHex)
    }
}

enum DiseaseCatalog {
    static let detection: [DiseaseInfo] = [
        .init(id: "bacterial_spot", name: "细菌性斑点病", englishName: "Bacterial Spot", colorHex: "A7553A", advice: "避免叶面喷水，清除病残体并做好工具消毒。"),
        .init(id: "early_blight", name: "早疫病", englishName: "Early Blight", colorHex: "E09F3E", advice: "清除重病叶，降低叶面湿度并加强通风。"),
        .init(id: "healthy", name: "健康", englishName: "Healthy", colorHex: "26A269", advice: "叶片状态良好，维持当前水肥与通风管理。"),
        .init(id: "late_blight", name: "晚疫病", englishName: "Late Blight", colorHex: "D94F4F", advice: "隔离病株并清除病残体，避免高湿环境扩散。"),
        .init(id: "leaf_mold", name: "叶霉病", englishName: "Leaf Mold", colorHex: "8B6F47", advice: "加强温室通风控湿，及时摘除病叶。"),
        .init(id: "leaf_miner", name: "斑潜蝇", englishName: "Leaf Miner", colorHex: "B7791F", advice: "清除受害叶片并监测成虫，按规范采取防治措施。"),
        .init(id: "mosaic_virus", name: "花叶病毒病", englishName: "Mosaic Virus", colorHex: "789F4A", advice: "隔离疑似病株，消毒工具并控制传毒害虫。"),
        .init(id: "septoria", name: "斑枯病", englishName: "Septoria", colorHex: "B65C46", advice: "清理落叶和病残体，减少雨水飞溅传播。"),
        .init(id: "spider_mites", name: "红蜘蛛", englishName: "Spider Mites", colorHex: "D36B32", advice: "检查叶背虫口密度，优先采用物理和生物防治。"),
        .init(id: "yellow_leaf_curl_virus", name: "黄叶卷曲病毒病", englishName: "Yellow Leaf Curl Virus", colorHex: "C7A62D", advice: "清除重病株，重点监测并控制烟粉虱。")
    ]

    static let classification: [DiseaseInfo] = [
        detection[0], detection[1], detection[3], detection[2], detection[4], detection[6], detection[7], detection[9]
    ]

    static func detection(_ classID: Int) -> DiseaseInfo {
        detection[safe: classID] ?? unknown
    }

    static func classification(_ classID: Int) -> DiseaseInfo {
        classification[safe: classID] ?? unknown
    }

    private static let unknown = DiseaseInfo(
        id: "unknown",
        name: "未知类别",
        englishName: "Unknown",
        colorHex: "4C7A68",
        advice: "请结合田间症状与专业植保意见进一步确认。"
    )
}

struct BoundingBox: Codable, Hashable {
    let x1: Float
    let y1: Float
    let x2: Float
    let y2: Float
}

struct Detection: Identifiable, Codable, Hashable {
    var id: String { "\(classID)-\(box.x1)-\(box.y1)-\(box.x2)-\(box.y2)-\(confidence)" }
    let classID: Int
    let confidence: Float
    let box: BoundingBox

    var disease: DiseaseInfo {
        DiseaseCatalog.detection(classID)
    }

    func severity(imageWidth: Int, imageHeight: Int) -> String {
        let area = max(0, box.x2 - box.x1) * max(0, box.y2 - box.y1)
        let total = Float(imageWidth * imageHeight)
        guard total > 0 else { return "待评估" }
        let ratio = area / total
        if ratio >= 0.35 { return "重度" }
        if ratio >= 0.15 { return "中度" }
        return "轻度"
    }
}

struct RecognitionResult: Identifiable, Codable, Hashable {
    let id: UUID
    let createdAt: Date
    let mode: RecognitionMode
    let imageName: String
    let imageWidth: Int
    let imageHeight: Int
    let detections: [Detection]
    let classificationID: Int?
    let classificationConfidence: Float?
    let inferenceMilliseconds: Int

    var summary: String {
        if mode == .classify, let classificationID, let classificationConfidence {
            return "\(DiseaseCatalog.classification(classificationID).name) \(Int(classificationConfidence * 100))%"
        }
        guard let first = detections.first else { return "未检出病斑" }
        return "\(first.disease.name) \(Int(first.confidence * 100))%"
    }

    var count: Int {
        mode == .classify ? 1 : detections.count
    }
}

enum RecognitionMode: String, CaseIterable, Codable, Hashable, Identifiable {
    case detect
    case classify
    case maturity
    case stem

    var id: String { rawValue }

    var title: String {
        switch self {
        case .detect: return "病害检测"
        case .classify: return "整图分类"
        case .maturity: return "成熟度"
        case .stem: return "茎粗测量"
        }
    }
}

extension Color {
    init(hex: String) {
        let value = UInt64(hex, radix: 16) ?? 0x26A269
        self.init(
            .sRGB,
            red: Double((value >> 16) & 0xFF) / 255,
            green: Double((value >> 8) & 0xFF) / 255,
            blue: Double(value & 0xFF) / 255,
            opacity: 1
        )
    }
}

private extension Collection {
    subscript(safe index: Index) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}
