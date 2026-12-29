import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.mavenPublish)
}

kotlin {
    android {
        namespace = "com.solusikoding.appupdate"
        compileSdk { version = release(libs.versions.compileSdk.get().toInt()) { minorApiLevel = libs.versions.compileSdkMinor.get().toInt() } }
        minSdk = libs.versions.minSdk.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        androidResources { enable = true }
        withHostTest {}
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.glass.ui)
            api(libs.coroutines.core)
            api(libs.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.coroutines.test)
        }
        androidMain.dependencies {
            implementation(libs.coroutines.android)
            implementation(libs.androidx.core)
            implementation(libs.androidx.lifecycle.process)
        }
    }
}

mavenPublishing {
    publishToMavenCentral()
    // Maven Central rejects unsigned files, but a local build must work without the key.
    if (providers.gradleProperty("signingInMemoryKey").isPresent || providers.gradleProperty("signing.keyId").isPresent) {
        signAllPublications()
    }
    pom {
        name.set("App Update")
        description.set("In-app updates for Android apps that are not on Google Play, with a Compose Multiplatform interface.")
        inceptionYear.set("2026")
        url.set("https://github.com/Solusi-Koding/app-update")
        licenses {
            license {
                name.set("The Apache License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("Solusi-Koding")
                name.set("Solusi Koding")
                url.set("https://github.com/Solusi-Koding")
            }
        }
        scm {
            url.set("https://github.com/Solusi-Koding/app-update")
            connection.set("scm:git:https://github.com/Solusi-Koding/app-update.git")
            developerConnection.set("scm:git:ssh://git@github.com/Solusi-Koding/app-update.git")
        }
    }
}

publishing {
    repositories {
        maven {
            name = "build"
            url = uri(rootProject.layout.buildDirectory.dir("repo"))
        }
    }
}
