import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun String.asBuildConfigString(): String =
    "\"${replace("\\", "\\\\").replace("\"", "\\\"")}\""

val danfangContentManifestUrl = providers.gradleProperty("danfangContentManifestUrl")
    .orElse("https://content.danfang.invalid/v1/manifest.json")
val danfangContentHosts = providers.gradleProperty("danfangContentHosts")
    .orElse("content.danfang.invalid")
val danfangMediaHosts = providers.gradleProperty("danfangMediaHosts")
    .orElse("media.danfang.invalid")

android {
    namespace = "com.example.calmmoment"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.calmmoment"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "0.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "DANFANG_CONTENT_MANIFEST_URL", danfangContentManifestUrl.get().asBuildConfigString())
        buildConfigField("String", "DANFANG_CONTENT_HOSTS", danfangContentHosts.get().asBuildConfigString())
        buildConfigField("String", "DANFANG_MEDIA_HOSTS", danfangMediaHosts.get().asBuildConfigString())
        buildConfigField("String", "DANFANG_DEFAULT_REVIEW_ASSET", "".asBuildConfigString())
    }

    buildTypes {
        create("formalDelivery") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            buildConfigField("String", "DANFANG_DEFAULT_REVIEW_ASSET", "".asBuildConfigString())
        }
        create("pilotReview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".pilot"
            versionNameSuffix = "-content-v2-pilot"
            matchingFallbacks += listOf("debug")
            buildConfigField(
                "String",
                "DANFANG_DEFAULT_REVIEW_ASSET",
                "content-v2-pilot.v3.json".asBuildConfigString(),
            )
            resValue("string", "app_name", "蛋房 内容2.0审阅")
        }
        create("experienceReview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".experience"
            versionNameSuffix = "-high-cognition-review"
            matchingFallbacks += listOf("debug")
            buildConfigField(
                "String",
                "DANFANG_DEFAULT_REVIEW_ASSET",
                "high-cognition-experience.v4.json".asBuildConfigString(),
            )
            resValue("string", "app_name", "蛋房 高认知体验审阅")
        }
        create("breathingReview") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".breathing"
            versionNameSuffix = "-breathing-review"
            matchingFallbacks += listOf("debug")
            buildConfigField(
                "String",
                "DANFANG_DEFAULT_REVIEW_ASSET",
                "breathing-review.v3.json".asBuildConfigString(),
            )
            resValue("string", "app_name", "蛋房 呼吸审阅")
        }
    }

    sourceSets {
        getByName("main").assets.srcDir("../../contracts/bundled")
        getByName("pilotReview").assets.srcDir("src/debug/assets")
        getByName("experienceReview").assets.srcDir("src/experienceReview/assets")
        getByName("breathingReview").assets.srcDir("src/breathingReview/assets")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

val verifyProductionIdentity by tasks.registering {
    group = "verification"
    description = "Rejects placeholder identity or incomplete production content configuration."
    doLast {
        check(android.defaultConfig.applicationId != "com.example.calmmoment") {
            "Production applicationId is still the placeholder com.example.calmmoment"
        }
        val manifest = runCatching { URI(danfangContentManifestUrl.get()) }.getOrNull()
        check(manifest?.scheme == "https" && !manifest.host.isNullOrBlank()) {
            "danfangContentManifestUrl must be an HTTPS URL"
        }
        check(!manifest!!.host.endsWith(".invalid")) {
            "danfangContentManifestUrl must not use the safe invalid default"
        }
        check(danfangContentHosts.get().split(',').any { it.isNotBlank() }) {
            "danfangContentHosts must not be empty"
        }
        check(danfangMediaHosts.get().split(',').any { it.isNotBlank() }) {
            "danfangMediaHosts must not be empty"
        }
    }
}

tasks.configureEach {
    if (name in setOf("assembleRelease", "bundleRelease", "installRelease", "packageRelease")) {
        dependsOn(verifyProductionIdentity)
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.database)
    implementation(libs.media3.ui)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
