import java.net.URL
import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.videoeditor.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.videoeditor.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 70
        versionName = "0.70"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // speech recognition (Auto Captions) is native code: phones (arm64) and the CI emulator (x86_64)
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    ndkVersion = "27.2.12479018"

    // Fixed debug key kept in the repository so every build has the same signature and a new
    // version installs over the old one without uninstalling (which would erase saved libraries).
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        dex.useLegacyPackaging = true
        jniLibs.useLegacyPackaging = true
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=androidx.media3.common.util.UnstableApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
        )
    }
}

// Package the verified model so no photo or video leaves the device.
val cutoutAssets = layout.buildDirectory.dir("generated/cutout")
val prepareCutout by tasks.registering {
    val model = cutoutAssets.map { it.file("u2netp.onnx") }
    outputs.file(model)
    doLast {
        val out = model.get().asFile
        out.parentFile.mkdirs()
        val data = URL("https://github.com/danielgatis/rembg/releases/download/v0.0.0/u2netp.onnx").openConnection().apply {
            connectTimeout=30000
            readTimeout=90000
        }.getInputStream().use { it.readBytes() }
        val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        check(sha == "309c8469258dda742793dce0ebea8e6dd393174f89934733ecc8b14c76f4ddd8")
        out.writeBytes(data)
    }
}
android.sourceSets.getByName("main").assets.srcDir(cutoutAssets)
tasks.named("preBuild").configure { dependsOn(prepareCutout) }

dependencies {
    listOf("camera-camera2","camera-lifecycle","camera-video","camera-view").forEach { implementation("androidx.camera:$it:1.4.2") }
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    implementation(project(":core"))

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
}
