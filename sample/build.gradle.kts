plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "com.solusikoding.appupdate.sample"
    compileSdk { version = release(libs.versions.compileSdk.get().toInt()) { minorApiLevel = libs.versions.compileSdkMinor.get().toInt() } }

    defaultConfig {
        applicationId = "com.solusikoding.appupdate.sample"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = providers.gradleProperty("versionCode").getOrElse("1").toInt()
        versionName = "1.$versionCode"
        buildConfigField("String", "RELEASE_URL", "\"${providers.gradleProperty("releaseUrl").getOrElse("http://10.0.2.2:8000/release.json")}\"")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":app-update"))
    implementation(libs.androidx.activity)
}
