import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val localProps = Properties().apply {
    val propsFile = rootProject.file("local.properties")
    if (propsFile.exists()) {
        propsFile.inputStream().use { load(it) }
    }
}
val debugAiBackendUrl = (localProps.getProperty("AI_BACKEND_BASE_URL") ?: "http://10.0.2.2:8000/")
    .let { if (it.endsWith("/")) it else "$it/" }
    .replace("\"", "")
val releaseAiBackendUrl = (localProps.getProperty("AI_BACKEND_RELEASE_URL") ?: "https://api.pitstoppro.invalid/")
    .let { if (it.endsWith("/")) it else "$it/" }
    .replace("\"", "")
val debugAiBackendToken = (localProps.getProperty("AI_BACKEND_ACCESS_TOKEN") ?: "")
    .trim()
    .replace("\\", "\\\\")
    .replace("\"", "")
val releaseAiBackendToken = (localProps.getProperty("AI_BACKEND_RELEASE_ACCESS_TOKEN") ?: "")
    .trim()
    .replace("\\", "\\\\")
    .replace("\"", "")

android {
    namespace = "com.example.pitstoppro"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.pitstoppro"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
                arguments["room.incremental"] = "true"
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            buildConfigField("String", "AI_BACKEND_BASE_URL", "\"$debugAiBackendUrl\"")
            buildConfigField("String", "AI_BACKEND_ACCESS_TOKEN", "\"$debugAiBackendToken\"")
        }
        release {
            buildConfigField("String", "AI_BACKEND_BASE_URL", "\"$releaseAiBackendUrl\"")
            buildConfigField("String", "AI_BACKEND_ACCESS_TOKEN", "\"$releaseAiBackendToken\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

tasks.withType<Test>().configureEach {
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    })
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)
    implementation(libs.lifecycle.livedata)
    implementation(libs.work.runtime)
    implementation(libs.gson)
    implementation(libs.play.services.location)
    implementation(libs.maplibre.android)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    testImplementation(libs.junit)
    testImplementation(libs.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}