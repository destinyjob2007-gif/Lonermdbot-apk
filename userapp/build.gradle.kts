plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.loner.userapp"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.loner.md"
        minSdk = 26
        targetSdk = 34
        versionCode = (project.findProperty("VERSION_CODE") ?: "1").toString().toInt()
        versionName = (project.findProperty("VERSION_NAME") ?: "1.0.0").toString()
        buildConfigField("String", "HUB_URL", "\"${(project.findProperty("HUB_URL") ?: "").toString().trimEnd('/')}\"")
    }
    signingConfigs {
        val ks = System.getenv("KEYSTORE_PATH")
        if (ks != null && file(ks).exists()) {
            create("release") {
                storeFile = file(ks)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            // your own key when the secrets are set, otherwise the debug key (installs fine, but updates need the same key)
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}
dependencies {
    implementation(project(":common"))
}
