import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing lives outside the repo: keystore.properties (gitignored) points at the keystore.
// Without it, release builds come out unsigned.
val releaseKeys = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }
}

// Settings > About > Open-source licenses reads this file from the APK's assets.
abstract class BundleNoticeTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val notice: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val license: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun bundle() {
        license.get().asFile.copyTo(outputDir.get().file("GPL-3.0.txt").asFile, overwrite = true)
        notice.get().asFile.copyTo(outputDir.get().file("NOTICE").asFile, overwrite = true)
    }
}

val bundleNotice = tasks.register<BundleNoticeTask>("bundleNotice") {
    license.set(rootProject.layout.projectDirectory.file("LICENSE"))
    notice.set(rootProject.layout.projectDirectory.file("NOTICE"))
    outputDir.set(layout.buildDirectory.dir("generated/notice/assets"))
}

android {
    namespace = "org.openminimal.launcher"
    compileSdk = 37

    defaultConfig {
        applicationId = "org.openminimal.launcher"
        minSdk = 29
        targetSdk = 36
        // Above the pre-rewrite app (versionCode 12), so release installs update it in place.
        versionCode = 103
        versionName = "1.1.0"
    }

    androidResources {
        generateLocaleConfig = true
    }

    // Omit Google's encrypted dependency metadata block so F-Droid and IzzyOnDroid accept the APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        if (releaseKeys != null) create("release") {
            storeFile = file(releaseKeys.getProperty("storeFile"))
            storePassword = releaseKeys.getProperty("storePassword")
            keyAlias = releaseKeys.getProperty("keyAlias")
            keyPassword = releaseKeys.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        release {
            isDebuggable = false
            if (releaseKeys != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release build's code (R8, baseline profile, not debuggable) installed as the .dev package.
        // A debuggable Compose app runs far slower than what ships, so jank is judged and measured on this.
        create("perf") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-perf"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    sourceSets {
        // Same label as the debug install it replaces; only this variant allows shell profiling.
        getByName("perf") {
            res.directories.add("src/debug/res")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = true
        // English is the source language; a missing translation falls back to it, so it must not block builds.
        warning += "MissingTranslation"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleNotice, BundleNoticeTask::outputDir)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    // Artifact + metadata are cached locally; validated with --offline.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons.core)

    testImplementation(libs.junit)
}

composeCompiler {
    // Truthful stability for model snapshots the compiler cannot prove; see the file for the rule.
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose_compiler_config.conf"))
}

// perf compiles the release variant's sources and rules; release's own lint-vital pass already covers them.
tasks.matching { it.name.startsWith("lintVital") && it.name.endsWith("Perf") }.configureEach { enabled = false }

// Opt in per build; release tasks never receive diagnostic compiler options.
val composeCompilerReports = providers.gradleProperty("composeCompilerReports").map(String::toBoolean).orElse(false)
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    if (name == "compileDebugKotlin" && composeCompilerReports.get()) {
        val reportDirectory = layout.buildDirectory.dir("compose-reports/debug/main")
        outputs.dir(reportDirectory)
        val output = reportDirectory.get().asFile.absolutePath
        compilerOptions.freeCompilerArgs.addAll(
            "-P", "plugin:androidx.compose.compiler.plugins.kotlin:metricsDestination=$output",
            "-P", "plugin:androidx.compose.compiler.plugins.kotlin:reportsDestination=$output",
        )
    }
}
