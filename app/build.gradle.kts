import java.util.Properties
import com.github.spotbugs.snom.SpotBugsTask
import org.gradle.api.plugins.quality.Checkstyle
import org.gradle.api.plugins.quality.Pmd
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.external.javadoc.JavadocMemberLevel
import org.gradle.external.javadoc.StandardJavadocDocletOptions
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoCoverageVerification
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    alias(libs.plugins.android.application)
    jacoco
    checkstyle
    pmd
    alias(libs.plugins.spotbugs.base)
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
fun resolveBackendSetting(key: String, defaultValue: String): String {
    val fromLocal = localProps.getProperty(key)?.trim()
    if (!fromLocal.isNullOrEmpty()) return fromLocal
    val fromEnv = providers.environmentVariable(key).orNull?.trim()
    if (!fromEnv.isNullOrEmpty()) return fromEnv
    return defaultValue
}

val debugAiBackendUrl = resolveBackendSetting("AI_BACKEND_BASE_URL", "http://10.0.2.2:8000/")
    .let { if (it.endsWith("/")) it else "$it/" }
    .replace("\"", "")
val releaseAiBackendUrl = resolveBackendSetting("AI_BACKEND_RELEASE_URL", "https://api.pitstoppro.invalid/")
    .let { if (it.endsWith("/")) it else "$it/" }
    .replace("\"", "")
val debugAiBackendToken = resolveBackendSetting("AI_BACKEND_ACCESS_TOKEN", "")
    .replace("\\", "\\\\")
    .replace("\"", "")
val releaseAiBackendToken = resolveBackendSetting("AI_BACKEND_RELEASE_ACCESS_TOKEN", "")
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
        versionCode = 2
        versionName = "1.0.0"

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

tasks.register<JacocoCoverageVerification>("jacocoCoreCoverageVerification") {
    group = "verification"
    description = "Verifies core business-logic LINE coverage is at least 70%."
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
    violationRules {
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.70".toBigDecimal()
            }
        }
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

// -----------------------------------------------------------------------------
// SCD Phase C — Static Analysis (Checkstyle, PMD, SpotBugs)
// AGP does not create Java plugin main sourceSets, so tasks target explicit
// Android source and compiled debug bytecode inputs (configuration-cache safe).
// -----------------------------------------------------------------------------
checkstyle {
    toolVersion = "14.5.0"
    isIgnoreFailures = true
    isShowViolations = false
}

pmd {
    toolVersion = "7.24.0"
    isIgnoreFailures = true
    isConsoleOutput = false
}

spotbugs {
    toolVersion.set("4.10.5")
    ignoreFailures.set(true)
    excludeFilter.set(rootProject.file("config/spotbugs/exclude.xml"))
}

tasks.register<Checkstyle>("checkstyleMain") {
    group = "verification"
    description = "Runs Checkstyle static analysis on src/main/java."
    source = fileTree(mainJavaSrcDir) {
        include("**/*.java")
    }
    classpath = files()
    configFile = rootProject.file("config/checkstyle/checkstyle.xml")
    isIgnoreFailures = true
    isShowViolations = false
    reports {
        xml.required.set(true)
        xml.outputLocation.set(layout.buildDirectory.file("reports/checkstyle/main.xml"))
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.file("reports/checkstyle/main.html"))
    }
}

tasks.register<Pmd>("pmdMain") {
    group = "verification"
    description = "Runs PMD 7 static analysis on src/main/java."
    source = fileTree(mainJavaSrcDir) {
        include("**/*.java")
    }
    ruleSetFiles = files(rootProject.file("config/pmd/ruleset.xml"))
    ruleSets = emptyList()
    ignoreFailures = true
    isConsoleOutput = false
    reports {
        xml.required.set(true)
        xml.outputLocation.set(layout.buildDirectory.file("reports/pmd/main.xml"))
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.file("reports/pmd/main.html"))
    }
}

tasks.register<SpotBugsTask>("spotbugsDebug") {
    group = "verification"
    description = "Runs SpotBugs bytecode analysis on compiled debug classes."
    val debugCompileClassesJars = configurations.named("debugCompileClasspath").map { cfg ->
        cfg.incoming.artifactView {
            attributes {
                attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar")
            }
        }.files
    }
    val debugRClassJar = layout.buildDirectory.file("intermediates/compile_r_class_jar/debug/generateDebugRFile/R.jar")
    dependsOn("compileDebugJavaWithJavac", "generateDebugRFile")
    classes = fileTree(debugClassesDir)
    sourceDirs.setFrom(files(mainJavaSrcDir))
    auxClassPaths.setFrom(
        debugCompileClassesJars,
        debugRClassJar,
        androidComponents.sdkComponents.bootClasspath
    )
    excludeFilter.set(rootProject.file("config/spotbugs/exclude.xml"))
    ignoreFailures = true
    reports {
        create("xml") {
            required.set(true)
            outputLocation.set(layout.buildDirectory.file("reports/spotbugs/debug.xml"))
        }
        create("html") {
            required.set(true)
            outputLocation.set(layout.buildDirectory.file("reports/spotbugs/debug.html"))
        }
    }
}

tasks.register("staticAnalysis") {
    group = "verification"
    description = "Runs Checkstyle, PMD, and SpotBugs static analysis and generates XML/HTML reports."
    dependsOn("checkstyleMain", "pmdMain", "spotbugsDebug")
}

// -----------------------------------------------------------------------------
// SCD Phase E — HTML Javadoc Generation (public production API)
// -----------------------------------------------------------------------------
tasks.register<Javadoc>("generateDebugJavadoc") {
    group = "documentation"
    description = "Generates HTML Javadoc for production Java sources in app/build/docs/javadoc/."
    val debugCompileClassesJars = configurations.named("debugCompileClasspath").map { cfg ->
        cfg.incoming.artifactView {
            attributes {
                attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar")
            }
        }.files
    }
    val debugRClassJar = layout.buildDirectory.file("intermediates/compile_r_class_jar/debug/generateDebugRFile/R.jar")
    dependsOn("compileDebugJavaWithJavac", "generateDebugRFile")
    javadocTool.set(javaToolchains.javadocToolFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    })
    source = fileTree(mainJavaSrcDir) {
        include("**/*.java")
    }
    setDestinationDir(layout.buildDirectory.dir("docs/javadoc").get().asFile)
    classpath = files(
        debugClassesDir,
        debugCompileClassesJars,
        debugRClassJar,
        androidComponents.sdkComponents.bootClasspath
    )
    isFailOnError = true
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        charSet = "UTF-8"
        docEncoding = "UTF-8"
        memberLevel = JavadocMemberLevel.PUBLIC
        windowTitle = "PitStop Pro SCD API Documentation"
        docTitle = "PitStop Pro SCD — Public Application API"
        noTimestamp(true)
        addBooleanOption("Xdoclint:all,-missing", true)
    }
}

tasks.register<Checkstyle>("verifyJavadocCompleteness") {
    group = "verification"
    description = "Fails if any public class, interface, enum, constructor, or method lacks Javadoc."
    source = fileTree(mainJavaSrcDir) {
        include("**/*.java")
    }
    classpath = files()
    configFile = rootProject.file("config/checkstyle/javadoc-completeness.xml")
    isIgnoreFailures = false
    isShowViolations = false
    reports {
        xml.required.set(true)
        xml.outputLocation.set(layout.buildDirectory.file("reports/checkstyle/javadoc-completeness.xml"))
        html.required.set(true)
        html.outputLocation.set(layout.buildDirectory.file("reports/checkstyle/javadoc-completeness.html"))
    }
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