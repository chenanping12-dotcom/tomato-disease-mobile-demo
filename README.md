# 叶诊｜番茄叶片病害识别移动端 Demo

Android 与 iOS 原生应用，面向番茄叶片照片提供本地病害检测和整图分类。模型随应用打包，图片选择、推理和结果展示都在设备端完成，无需连接 Python 后端或云端推理服务。

- Android：Kotlin、Jetpack Compose、ONNX Runtime Mobile
- iOS：SwiftUI、ONNX Runtime、XcodeGen、CocoaPods
- 应用名：叶诊
- Android 最低版本：Android 8.0（API 26）
- iOS 最低版本：iOS 16.0

## Demo 功能

应用包含首页、识别、历史和设置四个页面。

| 页面/能力 | 说明 |
| --- | --- |
| 首页 | 显示端侧模型状态、功能入口和最近识别记录 |
| 选择图像 | 从系统相册选图，或调用系统相机拍摄。支持预览、更换和移除图片 |
| 病害检测 | 检出叶片上的目标，显示中文/英文类别、置信度、数量、检测框、严重程度、防治建议和推理耗时 |
| 整图分类 | 对整张叶片图像给出一个类别和置信度，不生成定位框 |
| 历史记录 | 本地保存最多 50 条识别记录，可查看和清空 |
| 设置 | Android 可查看模型状态、离线与隐私说明并清理图片缓存；iOS 可查看模型状态、模型名称、隐私说明和功能状态 |
| 未实现入口 | 果实成熟度识别和茎粗测量目前没有对应模型，页面会明确标注未实现 |

检测结果中的严重程度依据检测框面积占比计算。整图分类没有目标定位框，严重程度显示为待评估。

## 数据与类别

项目数据审计记录的主检测数据包含 **27,356 张图像**。原始划分如下。

| 原始划分 | 图像数 |
| --- | ---: |
| 训练集 | 22,856 |
| 验证集 | 3,300 |
| 测试集 | 1,200 |

主检测模型包含 10 个类别。

| 英文类别 | 中文显示名 |
| --- | --- |
| Bacterial Spot | 细菌性斑点病 |
| Early Blight | 早疫病 |
| Healthy | 健康 |
| Late Blight | 晚疫病 |
| Leaf Mold | 叶霉病 |
| Leaf Miner | 斑潜蝇 |
| Mosaic Virus | 花叶病毒病 |
| Septoria | 斑枯病 |
| Spider Mites | 红蜘蛛 |
| Yellow Leaf Curl Virus | 黄叶卷曲病毒病 |

数据审计发现原始训练、验证、测试划分间存在 **16 组跨划分的精确重复图像**，因此不能把原始测试集指标当作无泄漏泛化结果。项目另有按 source group 重划的少标签基线数据，训练/验证/测试分别为 **21,566 / 2,896 / 2,894 张**，source group 与 source key 跨划分重叠均为 0。该清洁划分用于少标签基线，不代表随 App 发布的模型已基于此划分重新训练。

完整原始图片数据集没有放入本仓库。仓库包含应用运行所需的 ONNX 模型，以及 Android 推理一致性测试使用的 7 组样例夹具。

## 端侧模型

| 用途 | 文件 | 任务与类别 | 模型输入 |
| --- | --- | --- | --- |
| 主识别 | `best_dynamic.onnx`（42.5 MB） | YOLO 检测，10 类，输出目标类别和位置 | imgsz=640，按图像宽高比进行 stride=32 对齐的动态 letterbox |
| 整图分类 | `best_n_cls.onnx`（5.5 MB） | 图像分类，8 类，输出整图类别概率 | 224 × 224 |

检测模型由 `best.pt` 转为动态尺寸 ONNX，分类模型由 `best_n.pt` 转换。模型转换不重新训练权重。Android 使用 ONNX Runtime Mobile CPU 推理，预处理、输出解码、NMS、坐标还原和类别映射在 App 内完成。检测置信度阈值为 0.35，NMS IoU 阈值为 0.45，单张图最多保留 300 个检测结果。

分类模型包含细菌性斑点病、早疫病、晚疫病、健康、叶霉病、花叶病毒病、斑枯病和黄叶卷曲病毒病。该分类模型不包含斑潜蝇和红蜘蛛类别。

## 评测与已知边界

移动端交付报告中的一致性验证结果如下。

- Python 侧对 7 张测试图逐图比较 PyTorch 与 ONNX 检测结果，7/7 通过，置信度差和检测框差均为 0。
- 整图分类的 PyTorch 与 ONNX 逐图比较为 7/7 通过。
- Android Kotlin 预处理、几何计算和检测后处理的 JVM 测试为 3/3 通过。
- Android Debug APK 已成功构建。交付报告记录的 APK 大小为 91,153,333 字节，包名为 `com.hqu.tomatovision`，版本名为 `2.0.0-offline`。

以上属于模型转换与推理链路的一致性验证，**不等同于模型准确率或真实田间泛化能力**。项目对已有检测权重做过探索性外部评测。PlantDoc 测试划分的 239 张图像中，69 张含可映射的番茄检测框，AP50 为 0.1511，AP50:0.95 为 0.1043。SLIF Detection_Dataset 有 2,466 张图像含共有类别标注，AP50 为 0.0365，AP50:0.95 为 0.0204。SLIF 图像包含增强后代，PlantDoc 结果只覆盖映射后的番茄类别子集，这些数字不应解释为独立田间样本上的总体表现。

Android 真机交互与推理耗时仍需在实际设备上复核。iOS 工程源码与模型资源已提交，当前没有在 Mac/Xcode 环境完成编译、签名或 iPhone 真机验证。iOS 侧检测框精度也需要使用同一批样例进一步核对。

## 下载与运行

### Android

可直接下载 [Android Debug APK](https://github.com/chenanping12-dotcom/tomato-disease-mobile-demo/blob/main/releases/android-debug.apk)。安装后无需填写服务器地址，也无需启动后端。Android Studio 可直接打开 `android/` 工程目录。

APK 是用于演示和测试的 Debug 构建。初次启动时 App 会加载随包提供的模型，模型就绪后即可从相册选择叶片照片或现场拍照进行识别。

### iOS

iOS 工程位于 `ios/TomatoVision/`，使用 `project.yml` 描述 XcodeGen 工程，并通过 CocoaPods 集成 ONNX Runtime。构建步骤、签名和设备要求见 [iOS 工程说明](ios/TomatoVision/README.md)。iOS 构建需要 macOS、Xcode、XcodeGen 和 CocoaPods。

## 目录结构

```text
.
├── android/                  # Android Studio / Kotlin 工程、模型、测试与夹具
├── ios/TomatoVision/         # SwiftUI 工程、模型资源与构建配置
├── releases/
│   └── android-debug.apk     # 可安装的 Android Debug APK
├── README.md
└── .gitignore
```
