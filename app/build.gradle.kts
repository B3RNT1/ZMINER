plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "info.zkas.zminer"
    compileSdk = 35

    defaultConfig {
        applicationId = "info.zkas.zminer"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/zminer-debug.keystore")
            storePassword = "zminer-debug"
            keyAlias = "zminer-debug"
            keyPassword = "zminer-debug"
        }
        create("release") {
            val storePath = System.getenv("ZMINER_KEYSTORE")
            if (!storePath.isNullOrBlank()) {
                storeFile = file(storePath)
                storePassword = System.getenv("ZMINER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ZMINER_KEY_ALIAS")
                keyPassword = System.getenv("ZMINER_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    testImplementation("junit:junit:4.13.2")
}

tasks.register("ensureXmrigBinaries") {
    doLast {
        val missing = listOf("arm64-v8a", "armeabi-v7a").filter { abi ->
            !file("src/main/jniLibs/$abi/libxmrig.so").exists()
        }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Missing XMRig binaries for ${missing.joinToString()}. " +
                    "Run scripts/build-xmrig-android.sh first.",
            )
        }
    }
}

tasks.configureEach {
    if (name.startsWith("merge") && name.endsWith("JniLibFolders")) {
        dependsOn("ensureXmrigBinaries")
    }
}
