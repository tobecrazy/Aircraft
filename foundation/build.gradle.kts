import aircraft.buildlogic.registerLogCheck
import aircraft.buildlogic.registerStringUsageCheck

plugins {
    id("aircraft.android.library")
}

android {
    namespace = "com.young.foundation"
    buildFeatures { buildConfig = true }
}

registerLogCheck("checkFoundationLogUsage", "/AppLog.kt", "Only AppLog in :foundation may use android.util.Log")
registerStringUsageCheck(
    "checkFoundationStringUsage",
    listOf("src", "../app/src", "../developtools/src", "../ondeviceai/src", "../NFCTools/src", "../richtexteditor/src"),
)
