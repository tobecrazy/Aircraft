import aircraft.buildlogic.registerLogCheck
import aircraft.buildlogic.registerStringUsageCheck

plugins {
    id("aircraft.android.library")
    id("aircraft.android.compose")
}

android {
    namespace = "com.young.ondeviceai"

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildFeatures {
        // Used by OnDeviceAiGate: debug builds skip the developer unlock check.
        buildConfig = true
    }
}

// android.util.Log is only legal inside AiLog.kt.
registerLogCheck(
    "checkAiLogUsage",
    "/utils/AiLog.kt",
    "Use AiLog instead of android.util.Log in ondeviceai production sources"
)

// Fails on keys in values/strings.xml that no shipped source references.
registerStringUsageCheck("checkAiStringUsage")

dependencies {
    implementation(libs.litertlm.android)
    // QR encoding for the chat's QR skill; small, no native code.
    implementation(libs.zxing)
    // Model downloads from the hub mirror (HttpModelDownloader).
    implementation(libs.okhttp)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.material)
    implementation(libs.activity.compose)

    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)

    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.runner)
}
