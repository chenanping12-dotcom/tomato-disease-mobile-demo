import SwiftUI

struct HistoryView: View {
    @EnvironmentObject private var model: RecognitionModel

    var body: some View {
        Group {
            if model.history.isEmpty {
                VStack(spacing: 10) {
                    Image(systemName: "clock.arrow.circlepath")
                        .font(.system(size: 38))
                        .foregroundStyle(.secondary)
                    Text("暂无识别记录").font(.headline)
                    Text("完成识别后，记录会保存在本机。")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                List {
                    ForEach(model.history) { result in
                        NavigationLink(value: result) {
                            HistoryRow(result: result)
                        }
                        .listRowInsets(EdgeInsets(top: 8, leading: 16, bottom: 8, trailing: 16))
                        .listRowSeparator(.hidden)
                        .listRowBackground(Color.clear)
                    }
                }
                .listStyle(.plain)
                .scrollContentBackground(.hidden)
                .background(Color(uiColor: .systemGroupedBackground))
            }
        }
        .background(Color(uiColor: .systemGroupedBackground))
        .navigationTitle("识别历史")
        .toolbar {
            if !model.history.isEmpty {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("清空", role: .destructive, action: model.clearHistory)
                }
            }
        }
        .navigationDestination(for: RecognitionResult.self) { result in
            HistoryDetailView(result: result)
        }
    }
}

struct HistoryRow: View {
    let result: RecognitionResult

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: result.mode == .classify ? "square.grid.2x2" : "viewfinder")
                .font(.title3)
                .foregroundStyle(Color(hex: "18764B"))
                .frame(width: 42, height: 42)
                .background(Color(hex: "E0F2E8"), in: RoundedRectangle(cornerRadius: 12))
            VStack(alignment: .leading, spacing: 4) {
                Text(result.summary)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                Text("\(result.createdAt.formatted(date: .abbreviated, time: .shortened)) · \(result.mode.title) · \(result.count) 项")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
        }
        .padding(12)
        .background(.background, in: RoundedRectangle(cornerRadius: 16))
    }
}

private struct HistoryDetailView: View {
    let result: RecognitionResult

    var body: some View {
        List {
            Section("识别信息") {
                LabeledContent("结果", value: result.summary)
                LabeledContent("模式", value: result.mode.title)
                LabeledContent("时间", value: result.createdAt.formatted(date: .long, time: .shortened))
                LabeledContent("耗时", value: "\(result.inferenceMilliseconds) ms")
                LabeledContent("检测数量", value: "\(result.count)")
            }
            if result.mode == .classify,
               let classID = result.classificationID,
               let confidence = result.classificationConfidence {
                Section("识别建议") {
                    Text(DiseaseCatalog.classification(classID).advice)
                        .foregroundStyle(.secondary)
                    LabeledContent("置信度", value: "\(Int(confidence * 100))%")
                }
            } else if !result.detections.isEmpty {
                ForEach(Array(result.detections.enumerated()), id: \.element.id) { entry in
                    let detection = entry.element
                    Section("目标 \(entry.offset + 1) · \(detection.disease.name)") {
                        LabeledContent("置信度", value: "\(Int(detection.confidence * 100))%")
                        LabeledContent("程度", value: detection.severity(imageWidth: result.imageWidth,
                                                                         imageHeight: result.imageHeight))
                        Text(detection.disease.advice)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
        .navigationTitle("识别详情")
        .navigationBarTitleDisplayMode(.inline)
    }
}
