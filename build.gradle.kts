import java.io.File
import java.util.Properties

plugins {
    id("com.android.application") version "8.4.2"
    id("org.jetbrains.kotlin.android") version "1.9.23"
}

// Release signing credentials live in local.properties (gitignored).
// This project intentionally uses the same WingRDP release signing key for distribution builds.
val localProperties = Properties().apply {
    file("local.properties").takeIf { it.isFile }?.bufferedReader(Charsets.UTF_8)?.use { load(it) }
}

val releaseStoreFileRaw = localProperties.getProperty("WINGRDP_RELEASE_STORE_FILE")?.trim().orEmpty()
val releaseStorePassword = localProperties.getProperty("WINGRDP_RELEASE_STORE_PASSWORD").orEmpty()
val releaseKeyAlias = localProperties.getProperty("WINGRDP_RELEASE_KEY_ALIAS").orEmpty()
val releaseKeyPassword = localProperties.getProperty("WINGRDP_RELEASE_KEY_PASSWORD").orEmpty()
val useDebugSigning = localProperties.getProperty("WINGRDP_USE_DEBUG_SIGNING")?.trim()?.toBoolean() == true
val hasReleaseSigning = listOf(
    releaseStoreFileRaw,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { it.isNotBlank() }
val releaseStoreFile = File(releaseStoreFileRaw).let {
    if (it.isAbsolute) it else rootProject.file(releaseStoreFileRaw)
}

android {
    namespace = "com.kakuritu.wingrdpad.vn"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kakuritu.wingrdpad.vn"
        minSdk = 28
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName(
                if (useDebugSigning || !hasReleaseSigning) "debug" else "release"
            )
        }
    }

    // Obtainium tracks a stable asset name instead of version-stamped filenames.
    applicationVariants.all {
        outputs.all {
            if (buildType.name == "release") {
                (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
                    .outputFileName = "WingRDPad-VN.apk"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

tasks.matching {
    it.name.startsWith("assembleRelease") || it.name.startsWith("bundleRelease")
}.configureEach {
    doFirst {
        if (!useDebugSigning && !hasReleaseSigning) {
            throw GradleException(
                "Release signing is not configured. Set WINGRDP_RELEASE_* in local.properties."
            )
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
}
