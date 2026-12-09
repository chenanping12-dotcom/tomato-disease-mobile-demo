import SwiftUI

@main
struct TomatoVisionApp: App {
    @StateObject private var model = RecognitionModel()

    var body: some Scene {
        WindowGroup {
            RootTabView()
                .environmentObject(model)
                .tint(Color(hex: "18764B"))
        }
    }
}

struct RootTabView: View {
    var body: some View {
        TabView {
            NavigationStack { HomeView() }
                .tabItem { Label("首页", systemImage: "leaf") }
            NavigationStack { RecognizeView() }
                .tabItem { Label("识别", systemImage: "viewfinder") }
            NavigationStack { HistoryView() }
                .tabItem { Label("历史", systemImage: "clock.arrow.circlepath") }
            NavigationStack { SettingsView() }
                .tabItem { Label("设置", systemImage: "gearshape") }
        }
    }
}
