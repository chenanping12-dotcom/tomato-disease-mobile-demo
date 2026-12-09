import PhotosUI
import SwiftUI
import UIKit

struct RecognizeView: View {
    @EnvironmentObject private var model: RecognitionModel
    @State private var photoItem: PhotosPickerItem?
    @State private var cameraPresented = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                modeSelector
                imagePicker
                if model.selectedImage != nil && model.selectedMode != .maturity && model.selectedMode != .stem {
                    Button(action: model.recognize) {
                        HStack {
                            if model.isAnalyzing { ProgressView().tint(.white) }
                            Text(model.isAnalyzing ? "正在识别…" : "开始识别")
                        }
                        .font(.headline)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 13)
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(model.isAnalyzing || !model.isModelReady)
                } else if model.selectedImage != nil {
                    Button("查看功能状态", action: model.recognize)
                        .buttonStyle(.borderedProminent)
                        .frame(maxWidth: .infinity)
                }
                if let error = model.analysisError {
                    Label(error, systemImage: "exclamationmark.triangle.fill")
                        .font(.subheadline)
                        .foregroundStyle(.orange)
                        .padding(14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color.orange.opacity(0.1), in: RoundedRectangle(cornerRadius: 14))
                }
                if let result = model.result {
                    resultView(result)
                }
            }
            .padding(16)
        }
        .background(Color(uiColor: .systemGroupedBackground))
        .navigationTitle("叶片识别")
        .onChange(of: photoItem) { item in
            guard let item else { return }
            Task {
                guard let data = try? await item.loadTransferable(type: Data.self),
                      let image = UIImage(data: data) else {
                    model.analysisError = InferenceError.invalidImage.localizedDescription
                    return
                }
                model.select(image: image, name: "相册图片")
            }
        }
        .sheet(isPresented: $cameraPresented) {
            CameraPicker { image in
                model.select(image: image, name: "拍摄照片")
            }
            .ignoresSafeArea()
        }
    }

    private var modeSelector: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("识别模式").font(.headline)
            Picker("识别模式", selection: Binding(
                get: { model.selectedMode },
                set: { model.select(mode: $0) }
            )) {
                ForEach(RecognitionMode.allCases) { mode in
                    Text(mode.title).tag(mode)
                }
            }
            .pickerStyle(.segmented)
        }
    }

    @ViewBuilder
    private var imagePicker: some View {
        if let image = model.selectedImage {
            VStack(spacing: 8) {
                GeometryReader { geometry in
                    ZStack {
                        Image(uiImage: image)
                            .resizable()
                            .scaledToFit()
                        if let result = model.result, result.mode == .detect {
                            DetectionOverlay(result: result)
                        }
                    }
                    .frame(width: geometry.size.width, height: geometry.size.height)
                    .background(Color.black)
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                }
                .aspectRatio(image.size.width / max(image.size.height, 1), contentMode: .fit)
                HStack {
                    Text("\(Int(image.size.width)) × \(Int(image.size.height))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Spacer()
                    PhotosPicker(selection: $photoItem, matching: .images) {
                        Label("换一张", systemImage: "photo")
                    }
                    Button("移除", role: .destructive) {
                        model.selectedImage = nil
                        model.result = nil
                        model.analysisError = nil
                    }
                }
            }
            .padding(12)
            .background(.background, in: RoundedRectangle(cornerRadius: 18))
        } else {
            VStack(spacing: 12) {
                Image(systemName: "leaf.circle")
                    .font(.system(size: 44))
                    .foregroundStyle(Color(hex: "18764B"))
                Text("选择一张番茄叶片照片")
                    .font(.headline)
                Text("照片仅用于本机离线识别，不会上传。")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                HStack(spacing: 12) {
                    PhotosPicker(selection: $photoItem, matching: .images) {
                        Label("相册", systemImage: "photo.on.rectangle")
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                    }
                    .buttonStyle(.bordered)
                    Button {
                        cameraPresented = true
                    } label: {
                        Label("拍照", systemImage: "camera")
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                    }
                    .buttonStyle(.borderedProminent)
                }
            }
            .frame(maxWidth: .infinity)
            .padding(24)
            .background(.background, in: RoundedRectangle(cornerRadius: 18))
        }
    }

    @ViewBuilder
    private func resultView(_ result: RecognitionResult) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("识别结果").font(.headline)
                Spacer()
                Text("\(result.inferenceMilliseconds) ms")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(.secondary)
            }
            if result.mode == .classify,
               let classID = result.classificationID,
               let confidence = result.classificationConfidence {
                DiseaseResultCard(info: DiseaseCatalog.classification(classID),
                                  confidence: confidence,
                                  severity: "待评估")
            } else if result.detections.isEmpty {
                Text("未检出病斑")
                    .font(.title3.weight(.semibold))
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(.background, in: RoundedRectangle(cornerRadius: 14))
            } else {
                ForEach(result.detections) { detection in
                    DiseaseResultCard(info: detection.disease,
                                      confidence: detection.confidence,
                                      severity: detection.severity(imageWidth: result.imageWidth,
                                                                  imageHeight: result.imageHeight))
                }
            }
        }
    }
}

private struct DiseaseResultCard: View {
    let info: DiseaseInfo
    let confidence: Float
    let severity: String

    var body: some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack(alignment: .firstTextBaseline) {
                Circle().fill(info.color).frame(width: 10, height: 10)
                Text(info.name).font(.title3.weight(.bold))
                Spacer()
                Text("\(Int(confidence * 100))%")
                    .font(.headline.monospacedDigit())
                    .foregroundStyle(info.color)
            }
            Text(info.englishName)
                .font(.caption)
                .foregroundStyle(.secondary)
            HStack {
                Text("程度")
                Text(severity).fontWeight(.semibold)
                Spacer()
            }
            .font(.subheadline)
            Text(info.advice)
                .font(.subheadline)
                .foregroundStyle(.secondary)
        }
        .padding(15)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.background, in: RoundedRectangle(cornerRadius: 16))
        .overlay(alignment: .leading) {
            RoundedRectangle(cornerRadius: 4)
                .fill(info.color)
                .frame(width: 4)
                .padding(.vertical, 12)
        }
    }
}

private struct DetectionOverlay: View {
    let result: RecognitionResult

    var body: some View {
        GeometryReader { geometry in
            let scaleX = geometry.size.width / CGFloat(max(result.imageWidth, 1))
            let scaleY = geometry.size.height / CGFloat(max(result.imageHeight, 1))
            ForEach(result.detections) { detection in
                let box = detection.box
                let color = detection.disease.color
                Rectangle()
                    .stroke(color, lineWidth: 2)
                    .frame(width: CGFloat(box.x2 - box.x1) * scaleX,
                           height: CGFloat(box.y2 - box.y1) * scaleY)
                    .position(x: CGFloat(box.x1 + box.x2) / 2 * scaleX,
                              y: CGFloat(box.y1 + box.y2) / 2 * scaleY)
                Text("\(detection.disease.name) \(Int(detection.confidence * 100))%")
                    .font(.system(size: 10, weight: .semibold))
                    .padding(.horizontal, 5)
                    .padding(.vertical, 3)
                    .foregroundStyle(.white)
                    .background(color)
                    .position(x: min(geometry.size.width - 48, max(48, CGFloat(box.x1) * scaleX + 48)),
                              y: max(9, CGFloat(box.y1) * scaleY - 8))
            }
        }
        .allowsHitTesting(false)
    }
}

private struct CameraPicker: UIViewControllerRepresentable {
    let onCapture: (UIImage) -> Void
    @Environment(\.dismiss) private var dismiss

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = UIImagePickerController.isSourceTypeAvailable(.camera) ? .camera : .photoLibrary
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ controller: UIImagePickerController, context: Context) {}

    func makeCoordinator() -> Coordinator {
        Coordinator(onCapture: onCapture, dismiss: dismiss)
    }

    final class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        let onCapture: (UIImage) -> Void
        let dismiss: DismissAction

        init(onCapture: @escaping (UIImage) -> Void, dismiss: DismissAction) {
            self.onCapture = onCapture
            self.dismiss = dismiss
        }

        func imagePickerController(_ picker: UIImagePickerController,
                                   didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            if let image = info[.originalImage] as? UIImage { onCapture(image) }
            dismiss()
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            dismiss()
        }
    }
}
