# 番茄叶片病害识别移动端 Demo

本仓库包含 Android 和 iOS 原生 Demo 源码、端侧 ONNX 模型，以及 Android 调试版 APK。

## Android

- 工程目录：`android/`
- Android Studio 打开 `android` 目录后即可加载 Gradle 工程。
- APK 下载：[`releases/android-debug.apk`](releases/android-debug.apk)。这是用于演示和测试的 debug 构建。
- ONNX 模型位于 `android/app/src/main/assets/`，`android/models/` 保留了模型副本和开发工具使用的文件。
- Gradle 缓存、构建中间文件和本机 `local.properties` 不属于源码提交内容。

## iOS

- XcodeGen 工程描述：`ios/TomatoVision/project.yml`
- 项目使用 CocoaPods 集成 ONNX Runtime。需要在 macOS 上安装 Xcode、XcodeGen 和 CocoaPods 后生成并打开 workspace，步骤见 [`ios/TomatoVision/README.md`](ios/TomatoVision/README.md)。
- Windows 环境不能构建或签名 iOS App，本仓库提供完整 iOS 源码和模型资源。

## 内容范围

两个端侧工程都包含推理代码、界面、历史记录功能和各自使用的 ONNX 模型。仓库不包含训练数据、研究材料或模型训练检查点。
