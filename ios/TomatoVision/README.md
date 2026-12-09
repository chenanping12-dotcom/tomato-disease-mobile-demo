# 叶诊 iOS 原生 Demo

SwiftUI iPhone App，对应项目中的 Kotlin + Jetpack Compose Android App。识别在手机本地运行，使用与 Android 相同的 ONNX 检测和分类权重。ONNX Runtime iOS 官方 Objective-C API 可从 Swift 调用，工程通过 CocoaPods 集成。

## 已实现

- 原生首页、识别页、历史页和设置页
- 从系统照片选择照片或调用系统相机
- ONNX Runtime 本地病害检测和整图分类
- 检测框、类别、置信度、严重程度、防治建议
- 本地保存最多 50 条识别历史
- 未实现的成熟度和茎粗功能明确标注为未实现

## Windows 开发

Swift 源码可以直接用 VS Code 编辑。当前 iOS 工程由 `project.yml` 描述，模型文件在 `Resources/Models/`。

Windows 没有 Xcode 和 iOS SDK，因此不能在本机编译、运行 Simulator 或签名。可以在 Windows 完成页面和业务代码，再把 `ios/TomatoVision` 推到自己的私有 Git 仓库。

## 借用 Mac 或短期云 Mac 构建

需要运行 XcodeGen、CocoaPods 和 Xcode：

```sh
brew install xcodegen cocoapods
cd ios/TomatoVision
xcodegen generate
pod install
open TomatoVision.xcworkspace
```

在 Xcode 中打开 `TomatoVision` 工程，连接 iPhone，在 `Signing & Capabilities` 里选择自己的 Apple Account 的 Personal Team，再点 Run。第一次在手机运行需要启用开发者模式。免费 Personal Team 的本地安装配置文件有效期为 7 天，到期后需要重新构建并安装。

云 Mac 方案要允许安装 Xcode、XcodeGen 和 CocoaPods 依赖，并能通过设备映射或云端真机服务完成手机侧验证。只使用 GitHub macOS CI 可以编译项目，但 CI 的 iOS 模拟器不能替代 iPhone 真机测试。

免费 Personal Team 方案需要 Xcode 能连接到你的 iPhone 来建立设备配置。如果短期云 Mac 服务不能连接或配对这台 iPhone，免费签名流程就无法直接安装到真机。优先借一台可连接 iPhone 的 Mac 完成首次安装；云 Mac 适合编译和模拟器演示。TestFlight 则需要付费 Apple Developer Program 会员。

## ONNX 推理注意事项

检测与分类模型及类别顺序沿用 Android 端。iOS 预处理使用 CoreGraphics 高质量缩放，坐标、阈值、类别 NMS 和显示结果由 Swift 代码处理。iOS 侧的检测框精确度需在 Mac 上使用 Android 端同一批 parity fixture 与真实 iPhone 继续复核。
