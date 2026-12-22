import java.text.SimpleDateFormat
import java.util.Date

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.baselineprofile)
}

val backVersionCode = 129
val baseVersionCode = 11
val baseVersionName = "26.12.07"

fun Project.gitCommitCount(): Int = try {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
} catch (_: Exception) { backVersionCode }

fun Project.gitHash(): String = try {
    providers.exec { commandLine("git", "rev-parse", "--short=7", "HEAD") }
        .standardOutput.asText.get().trim()
} catch (_: Exception) {
    SimpleDateFormat("MMddHHmm").format(Date())
}

val appVersionCode = baseVersionCode + gitCommitCount()
val appVersionName = "${baseVersionName}.${gitCommitCount()}.${gitHash()}"

android {
    namespace = "me.huidoudour.file.manager"
    ndkVersion = "30.0.16248370"
    buildToolsVersion = "37.0.0"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = namespace
        minSdk = 28
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += setOf( "arm64-v8a" , "x86_64" )
        }
    }

    val useSignKey = rootProject.hasProperty("storeFile") &&
            rootProject.hasProperty("storePassword") &&
            rootProject.hasProperty("keyAlias") &&
            rootProject.hasProperty("keyPassword")

    signingConfigs {
        if (useSignKey) {
            create("sign_key") {
                storeFile = file(rootProject.property("storeFile") as String)
                storePassword = rootProject.property("storePassword") as String
                keyAlias = rootProject.property("keyAlias") as String
                keyPassword = rootProject.property("keyPassword") as String
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = false
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = if (useSignKey) {
                signingConfigs.getByName("sign_key")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            optimization {
                enable = false
            }
            signingConfig = if (useSignKey) {
                signingConfigs.getByName("sign_key")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/versions/**"
            )
        }
        jniLibs {
            excludes += setOf(
                "lib/armeabi-v7a/libavcodec_neon.so",
                "lib/armeabi-v7a/libavdevice_neon.so",
                "lib/armeabi-v7a/libavfilter_neon.so",
                "lib/armeabi-v7a/libavformat_neon.so",
                "lib/armeabi-v7a/libavutil_neon.so",
                "lib/armeabi-v7a/libffmpegkit_armv7a_neon.so",
                "lib/armeabi-v7a/libswresample_neon.so",
                "lib/armeabi-v7a/libswscale_neon.so"
            )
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
            "NewerVersionAvailable",   // 不强制更新到最新版本
            "SelectedPhotoAccess",     // 忽略照片权限警告
            "PhotoAndVideoPolicy",     // 忽略照片权限警告
            "FragmentTagUsage",        // 允许使用fragment标签
            "GradleDependency",        // 不强制更新依赖
            "UnusedResources",         // 允许未使用资源(可能被动态引用)
            "UseTomlInstead",          // 暂不强制使用版本目录
            "ObsoleteSdkInt",          // 允许过时的SDK版本检查
            "HardcodedText",           // 允许硬编码文本(调试阶段)
            "UselessParent",           // 允许冗余父布局
            "DefaultLocale",           // 允许默认Locale
            "SetTextI18n",             // 允许文本拼接
            "SdCardPath",              // 允许硬编码路径(系统工具)
            "Overdraw",                // 允许过度绘制
            "Autofill",                // 不强制自动填充提示
        )
        checkOnly += setOf(
            "DuplicateIds",            // 必须检查重复ID
            "NotSibling",              // 必须检查布局引用错误
            "UnknownId"                // 必须检查未知ID引用
        )
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)

    implementation(libs.androidx.profileinstaller)
    "baselineProfile"(project(":baseline"))

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.material3.adaptive.navigation.suite)

    implementation(libs.androidx.compose.ui.test.manifest)
    implementation("androidx.compose.ui:ui-tooling-preview:1.14.0-alpha03")

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)
    implementation(libs.dev.ffmpegkit.min)
    //implementation(files("libs/ffmpeg-kit.aar"))
    implementation(libs.smart.exception.java)

    implementation(libs.acra.core)
    implementation(libs.apksig)
    // 大文件文本编辑: 行虚拟化的代码编辑器 (View 体系, Compose AndroidView 嵌入)
    implementation(libs.sora.editor)
    // Shizuku: 以 shell/root 身份运行 UserService, 用于访问 Android/data 与 Android/obb
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    // 压缩包读取/解压: 基于 libarchive, 支持 zip / rar / 7z / tar 等格式
    implementation(libs.libarchive)
    implementation(project(":dependent:xCrash"))
    implementation(project(":dependent:SQLite"))
    // 图标资源集中管理模块 (非 launcher 图标全部存放于此)
    implementation(project(":icons"))

    // aar 目录下所有本地 AAR 仅用于 debug 构建，目录不存在或为空时跳过
    val localAarDir = file("aar")
    if (localAarDir.isDirectory) {
        implementation(
            fileTree(localAarDir) {
                include("*.aar")
            }
        )
    }
}

val localLibModules = listOf(":dependent:xCrash", ":dependent:SQLite")

tasks.configureEach {
    if (name.startsWith("assemble") || name.startsWith("install")) {
        val libTask = if (name.contains("Release", ignoreCase = true)) {
            "assembleRelease"
        } else {
            "assembleDebug"
        }
        localLibModules.forEach { dependsOn("$it:$libTask") }
    }
}
