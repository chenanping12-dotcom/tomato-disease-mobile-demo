plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.hqu.tomatovision"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hqu.tomatovision"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "2.0.0-offline"

        // 只保留主流 ABI；x86_64 用于模拟器验证
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // ONNX 权重不压缩：避免首次拷贝时重复解压，且便于 mmap
    androidResources {
        noCompress += listOf("onnx")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // ORT 自带多 ABI so，已通过 abiFilters 裁剪
            useLegacyPackaging = true
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
        freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

dependencies {
    // 注意：Compose BOM 不能使用 2026.x（其 Compose 1.12 要求 compileSdk 37 + AGP 9.1），
    // 本机 SDK 仅装到 android-36，因此锁定在 compileSdk 36 兼容档位。
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("io.coil-kt:coil-compose:2.7.0")

    // ---- 端侧 AI 推理（完全离线，无任何网络依赖）----
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")

    // 本地历史记录序列化（不引入 Room/KSP，保持构建链路最小可用）
    implementation("com.google.code.gson:gson:2.11.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    // ---- 单元测试（真实执行 Kotlin 预处理/后处理代码，与 Python 侧比对）----
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.google.code.gson:gson:2.11.0")
}
