import java.util.Properties

plugins {
    id("com.android.application")
}

val museGadgetSdkVersion = "v0.4.0"
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.reader(Charsets.UTF_8).use { load(it) }
}
val echoKeystorePath = localProps.getProperty("echo.keystoreFile", "").trim()
val echoKeystoreFile = if (echoKeystorePath.isNotEmpty()) rootProject.file(echoKeystorePath) else null
val switchBotToken = localProps.getProperty("switchbot.token", "").trim()
val switchBotSecret = localProps.getProperty("switchbot.secret", "").trim()
val switchBotRooms = localProps.getProperty("switchbot.rooms", "").trim()
    .replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "jp.nuits.echomuse"
    compileSdk = 35

    defaultConfig {
        applicationId = "jp.nuits.echomuse"
        minSdk = 30
        targetSdk = 34
        versionCode = 12
        versionName = "0.1.11-custom"
        buildConfigField("String", "MUSE_GADGET_SDK_VERSION", "\"$museGadgetSdkVersion\"")
        buildConfigField("String", "SWITCHBOT_TOKEN", "\"$switchBotToken\"")
        buildConfigField("String", "SWITCHBOT_SECRET", "\"$switchBotSecret\"")
        buildConfigField("String", "SWITCHBOT_ROOMS", "\"$switchBotRooms\"")
        ndk {
            abiFilters += "armeabi-v7a"
        }
    }

    if (echoKeystoreFile != null && echoKeystoreFile.exists()) {
        signingConfigs {
            create("echo") {
                storeFile = echoKeystoreFile
                storePassword = localProps.getProperty("echo.keystorePassword", "android")
                keyAlias = localProps.getProperty("echo.keyAlias", "androiddebugkey")
                keyPassword = localProps.getProperty("echo.keyPassword", "android")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        debug {
            if (echoKeystoreFile != null && echoKeystoreFile.exists()) {
                signingConfig = signingConfigs.getByName("echo")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.github.nuitsjp.muse-gadget-android:media-rtc:$museGadgetSdkVersion")
    implementation("com.github.nuitsjp.muse-gadget-android:wakeword:$museGadgetSdkVersion")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
