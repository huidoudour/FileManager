plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "me.huidoudour.file.manager.icons"
    buildToolsVersion = "37.0.0"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 28
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        disable += setOf(
            "UnusedResources",         // 允许未使用资源 (图标为阶段性创建的储备资源)
            "GradleDependency",        // 不强制更新依赖
            "NewerVersionAvailable"    // 不强制更新到最新版本
        )
    }
}
