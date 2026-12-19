plugins {
    id("com.android.application")
}

// Kredensial signing dibaca dari file di LUAR repo. File ini gitignored.
// Kalau tidak ada (mis. clone baru / CI), build release tetap jalan
// tetapi menghasilkan APK unsigned.
// Parser sederhana, tanpa java.util.Properties (bermasalah di Kotlin DSL).
val keystorePropsFile = rootProject.file("keystore.properties")
val ks: Map<String, String> = if (keystorePropsFile.exists()) {
    keystorePropsFile.readLines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
        .associate { line ->
            val i = line.indexOf('=')
            line.substring(0, i).trim() to line.substring(i + 1).trim()
        }
} else {
    emptyMap()
}
val hasSigning = ks.containsKey("storeFile")

android {
    namespace = "com.x.aimguide"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.x.aimguide"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "1.5"
    }

    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = file(ks["storeFile"]!!)
                storePassword = ks["storePassword"]
                keyAlias = ks["keyAlias"]
                keyPassword = ks["keyPassword"]
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
