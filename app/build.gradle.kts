import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.jarvis.assistant"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.jarvis.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "1.4.2"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("xyz.rementia:openwakeword:0.1.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

val jarvisWakeAssets = layout.projectDirectory.dir("src/main/assets").asFile
val wakeAssetUrls = mapOf(
    "hey_jarvis_v0.1.onnx" to "https://github.com/dscripka/openWakeWord/releases/download/v0.5.1/hey_jarvis_v0.1.onnx",
    "embedding_model.onnx" to "https://github.com/dscripka/openWakeWord/releases/download/v0.5.1/embedding_model.onnx",
    "melspectrogram.onnx" to "https://github.com/dscripka/openWakeWord/releases/download/v0.5.1/melspectrogram.onnx"
)
tasks.register("downloadJarvisWakeAssets") {
    outputs.files(wakeAssetUrls.keys.map { File(jarvisWakeAssets, it) })
    doLast {
        jarvisWakeAssets.mkdirs()
        wakeAssetUrls.forEach { (name, source) ->
            val target = File(jarvisWakeAssets, name)
            if (!target.exists() || target.length() < 10000L) {
                URL(source).openStream().use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
            check(target.length() >= 10000L) { "Wake-word model download failed: $name" }
        }
    }
}
tasks.named("preBuild").configure { dependsOn("downloadJarvisWakeAssets") }
