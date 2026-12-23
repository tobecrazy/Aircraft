plugins {
    id("aircraft.android.library")
}

android {
    namespace = "com.young.richtext"

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
}

tasks.configureEach { if (name.startsWith("lint")) dependsOn(":foundation:checkFoundationStringUsage") }

dependencies {
    implementation(project(":foundation"))
    implementation(libs.androidx.appcompat.richtext)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.junit)
}
