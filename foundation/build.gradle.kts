import aircraft.buildlogic.registerLogCheck
import aircraft.buildlogic.registerStringUsageCheck

plugins {
    id("aircraft.android.library")
    id("aircraft.android.compose")
}

android {
    namespace = "com.young.foundation"
    buildFeatures { buildConfig = true }
}

registerLogCheck("checkFoundationLogUsage", "/AppLog.kt", "Only AppLog in :foundation may use android.util.Log")
registerStringUsageCheck(
    "checkFoundationStringUsage",
    listOf("src", "../app/src", "../developtools/src", "../ondeviceai/src", "../NFCTools/src", "../richtexteditor/src", "../gomoku/src"),
)

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    implementation(libs.compose.foundation)
    api(libs.compose.material3)

    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.lifecycle.runtime.compose)
}