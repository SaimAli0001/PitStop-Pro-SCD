import java.util.Properties
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    alias(libs.plugins.android.application)
    jacoco
}

val jacocoToolVersion = "0.8.16"

jacoco {
    toolVersion = jacocoToolVersion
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
            enableUnitTestCoverage = true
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
    testCoverage {
        jacocoVersion = jacocoToolVersion
    }
}

tasks.withType<Test>().configureEach {
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    })
    extensions.configure(JacocoTaskExtension::class.java) {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

val generatedCoverageExcludes = listOf(
    "**/R.class",
    "**/R$*.class",
    "**/BuildConfig.*",
    "**/Manifest*.*",
    "**/*_Impl.class",
    "**/*_Impl$*.class",
    "**/*Test*.*"
)

val coreLogicCoverageIncludes = listOf(
    "com/example/pitstoppro/control/**",
    "com/example/pitstoppro/entity/**",
    "com/example/pitstoppro/exception/**",
    "com/example/pitstoppro/data/backup/**",
    "com/example/pitstoppro/data/mapper/**",
    "com/example/pitstoppro/data/repository/**",
    "com/example/pitstoppro/data/remote/**",
    "com/example/pitstoppro/utils/**"
)

val serviceCoverageIncludes = listOf(
    "com/example/pitstoppro/service/**"
)

val debugClassesDir = layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")
val mainJavaSrcDir = layout.projectDirectory.dir("src/main/java")
val debugUnitTestExecData = layout.buildDirectory.asFileTree.matching {
    include(
        "outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec",
        "jacoco/testDebugUnitTest.exec"
    )
}

tasks.register<JacocoReport>("jacocoFullTestReport") {
    group = "verification"
    description = "Generates full application JaCoCo XML and HTML unit test coverage reports (excluding generated code only)."
    dependsOn("testDebugUnitTest")
    classDirectories.setFrom(
        debugClassesDir.map { dir ->
            fileTree(dir) {
                exclude(generatedCoverageExcludes)
            }
        }
    )
    sourceDirectories.setFrom(files(mainJavaSrcDir))
    executionData.setFrom(debugUnitTestExecData)
    reports {
        xml.required.set(true)
        xml.outputLocation.set(layout.buildDirectory.file("reports/jacoco/full/jacocoFullTestReport.xml"))
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.dir("reports/jacoco/full/html"))
        csv.required.set(false)
    }
}

tasks.register<JacocoReport>("jacocoCoreLogicTestReport") {
    group = "verification"
    description = "Generates core business-logic JaCoCo XML and HTML unit test coverage reports."
    dependsOn("testDebugUnitTest")
    classDirectories.setFrom(
        debugClassesDir.map { dir ->
            fileTree(dir) {
                include(coreLogicCoverageIncludes)
                exclude(generatedCoverageExcludes)
            }
        }
    )
    sourceDirectories.setFrom(files(mainJavaSrcDir))
    executionData.setFrom(debugUnitTestExecData)
    reports {
        xml.required.set(true)
        xml.outputLocation.set(layout.buildDirectory.file("reports/jacoco/core/jacocoCoreLogicTestReport.xml"))
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.dir("reports/jacoco/core/html"))
        csv.required.set(false)
    }
}

tasks.register<JacocoReport>("jacocoServiceTestReport") {
    group = "verification"
    description = "Generates service-layer JaCoCo XML and HTML unit test coverage reports."
    dependsOn("testDebugUnitTest")
    classDirectories.setFrom(
        debugClassesDir.map { dir ->
            fileTree(dir) {
                include(serviceCoverageIncludes)
                exclude(generatedCoverageExcludes)
            }
        }
    )
    sourceDirectories.setFrom(files(mainJavaSrcDir))
    executionData.setFrom(debugUnitTestExecData)
    reports {
        xml.required.set(true)
        xml.outputLocation.set(layout.buildDirectory.file("reports/jacoco/service/jacocoServiceTestReport.xml"))
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.dir("reports/jacoco/service/html"))
        csv.required.set(false)
    }
}

tasks.register("jacocoTestReport") {
    group = "verification"
    description = "Generates Full, Core Business-Logic, and Service JaCoCo XML and HTML unit test coverage reports."
    dependsOn("jacocoFullTestReport", "jacocoCoreLogicTestReport", "jacocoServiceTestReport")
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