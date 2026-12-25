import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

fun properties(name: String): Properties? =
    rootProject.file(name).takeIf { it.exists() }?.let { file -> Properties().apply { file.inputStream().use(::load) } }

val version = properties("version.properties")!!
val signing = properties("keystore.properties")

android {
    namespace = "app.calcounter"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.calcounter"
        minSdk = 34
        targetSdk = 36
        // tools/update_test.py updates to a later version of this same code, which it offers from its own computer.
        val laterVersion = providers.gradleProperty("testLaterVersion").orNull
        val testReleases = providers.gradleProperty("testReleases").orNull
        versionCode = if (laterVersion == null) version.getProperty("versionCode").toInt() else 1_000_000
        versionName = laterVersion ?: version.getProperty("versionName")
        buildConfigField("String", "LATEST_RELEASE", "\"${testReleases ?: "https://api.github.com/repos/oliverinhalo/CalCounter/releases/latest"}\"")
        manifestPlaceholders["withoutEncryption"] = testReleases != null
        ndk {
            // The Galaxy S26 Ultra is arm64. Emulator builds pass -PtestAbi=x86_64.
            abiFilters += providers.gradleProperty("testAbi").getOrElse("arm64-v8a")
        }
    }

    signingConfigs {
        if (signing != null) {
            create("release") {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1,LICENSE*,NOTICE*}"
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxParallelForks = 2
                // Each test that starts the app unpacks the food database in memory, which is too much for the usual 512 MB.
                it.maxHeapSize = "1g"
            }
        }
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = true
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(project(":domain"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appfunctions)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.compose)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.core)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.glance)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.health.connect)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.androidx.work)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.mlkit.barcode)
    implementation(libs.mlkit.genai.prompt)
    implementation(libs.mlkit.text)
    implementation(libs.okhttp)
    ksp(libs.androidx.appfunctions.compiler)
    ksp(libs.androidx.room.compiler)

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.androidx.sqlite.bundled.jvm)
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
