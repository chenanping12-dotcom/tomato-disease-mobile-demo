import SwiftUI

struct SettingsView: View {
    @EnvironmentObject private var model: RecognitionModel

    var body: some View {
        List {
            Section("端侧模型") {
                LabeledContent("状态", value: model.isModelReady ? "已就绪" : "加载中")
                LabeledContent("运行方式", value: "本地离线推理")
                LabeledContent("检测模型", value: "best_dynamic.onnx")
                LabeledContent("分类模型", value: "best_n_cls.onnx")
            }

            Section("隐私") {
                Label("识别过程不上传图片", systemImage: "lock.shield")
                Text("选择的照片只在本机内存中处理。历史记录以 JSON 形式保存在 App 私有目录。")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }

            Section("功能状态") {
                LabeledContent("番茄叶片病害检测", value: "已实现")
                LabeledContent("番茄叶片整图分类", value: "已实现")
                LabeledContent("果实成熟度识别", value: "未实现")
                LabeledContent("茎粗测量", value: "未实现")
            }

            Section("关于") {
                LabeledContent("版本", value: "1.0 · iOS Demo")
                Text("使用 SwiftUI 和 ONNX Runtime 构建的原生 iPhone Demo。")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("设置")
        .listStyle(.insetGrouped)
    }
}
