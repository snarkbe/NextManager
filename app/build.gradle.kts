plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.nextmanager"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.nextmanager"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    // Release signing comes from ~/.gradle/gradle.properties (never committed).
    // Without those properties the release build is produced unsigned.
    val storeFile = providers.gradleProperty("NEXTMANAGER_STORE_FILE").orNull
    signingConfigs {
        if (storeFile != null) create("release") {
            this.storeFile = file(storeFile)
            storePassword = providers.gradleProperty("NEXTMANAGER_STORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("NEXTMANAGER_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("NEXTMANAGER_KEY_PASSWORD").get()
        }
    }
    buildTypes {
        debug {
            // Lets debug and release builds live side by side on the same phone.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // F-Droid and IzzyOnDroid reject the Google-encrypted dependency blob in the APK signing block.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    // Locale list from the res/values-xx folders → per-app language in Android settings.
    androidResources { generateLocaleConfig = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
