import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var model: RecognitionModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                hero
                modelStatus
                featureSummary
                recentHistory
            }
            .padding(18)
        }
        .background(Color(uiColor: .systemGroupedBackground))
        .navigationTitle("叶诊")
    }

    private var hero: some View {
        VStack(alignment: .leading, spacing: 14) {
            Image(systemName: "leaf.fill")
                .font(.system(size: 26, weight: .semibold))
                .foregroundStyle(.white.opacity(0.9))
            Text("番茄叶片病害识别")
                .font(.system(size: 23, weight: .bold))
                .foregroundStyle(.white)
            Text("选择或拍摄叶片照片，在手机本地完成识别。")
                .font(.subheadline)
                .foregroundStyle(.white.opacity(0.86))
            NavigationLink {
                RecognizeView()
            } label: {
                Label("开始识别", systemImage: "viewfinder")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .foregroundStyle(Color(hex: "18764B"))
                    .background(.white, in: RoundedRectangle(cornerRadius: 14))
            }
            .buttonStyle(.plain)
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LinearGradient(colors: [Color(hex: "18764B"), Color(hex: "3D9A68")], startPoint: .topLeading, endPoint: .bottomTrailing), in: RoundedRectangle(cornerRadius: 24))
    }

    private var modelStatus: some View {
        HStack(spacing: 12) {
            Image(systemName: model.isModelReady ? "checkmark.circle.fill" : "arrow.triangle.2.circlepath")
                .font(.title2)
                .foregroundStyle(model.isModelReady ? Color(hex: "18764B") : .orange)
            VStack(alignment: .leading, spacing: 3) {
                Text("端侧模型")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Text(model.isModelReady ? "模型已就绪 · 离线运行" : "模型加载中…")
                    .font(.subheadline.weight(.semibold))
            }
            Spacer()
            if !model.isModelReady {
                ProgressView()
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.background, in: RoundedRectangle(cornerRadius: 18))
    }

    private var featureSummary: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("识别能力")
                .font(.headline)
            FeatureRow(title: "病害检测", subtitle: "定位叶片上的病斑并提供建议", ready: true)
            FeatureRow(title: "整图分类", subtitle: "判断叶片整体类别", ready: true)
            FeatureRow(title: "成熟度与茎粗", subtitle: "当前版本尚未实现", ready: false)
        }
    }

    private var recentHistory: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("最近识别")
                    .font(.headline)
                Spacer()
                if !model.history.isEmpty {
                    NavigationLink("查看全部") { HistoryView() }
                        .font(.subheadline)
                }
            }
            if let latest = model.history.first {
                NavigationLink(value: latest) {
                    HistoryRow(result: latest)
                }
                .buttonStyle(.plain)
            } else {
                Text("完成第一次识别后，结果会显示在这里。")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16)
                    .background(.background, in: RoundedRectangle(cornerRadius: 16))
            }
        }
        .navigationDestination(for: RecognitionResult.self) { result in
            HistoryDetailView(result: result)
        }
    }
}

private struct FeatureRow: View {
    let title: String
    let subtitle: String
    let ready: Bool

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: ready ? "checkmark.seal.fill" : "clock")
                .foregroundStyle(ready ? Color(hex: "18764B") : .secondary)
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.subheadline.weight(.semibold))
                Text(subtitle).font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            Text(ready ? "可用" : "计划中")
                .font(.caption.weight(.medium))
                .foregroundStyle(ready ? Color(hex: "18764B") : .secondary)
                .padding(.horizontal, 9)
                .padding(.vertical, 5)
                .background(ready ? Color(hex: "E0F2E8") : Color(uiColor: .tertiarySystemGroupedBackground), in: Capsule())
        }
        .padding(14)
        .background(.background, in: RoundedRectangle(cornerRadius: 16))
    }
}
