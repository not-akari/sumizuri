import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.kotlinSerialization)
}

// What the app and the sync server both use, so the two can never disagree. It holds no screens and nothing of a system beyond the targets.
kotlin {
    jvm()
    iosArm64()
    iosSimulatorArm64()

    // Android and the desktop both run on Java, so their crypto is written once in jvmSharedMain.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmShared") {
                withJvm()
                withCompilations { it.target.platformType == KotlinPlatformType.androidJvm }
            }
        }
    }

    android {
        namespace = "com.sumizuri.sync.core"
        compileSdk {
            version = release(
                libs.versions.android.compileSdk
                    .get()
                    .toInt(),
            ) {
                minorApiLevel = libs.versions.android.compileSdkMinor
                    .get()
                    .toInt()
            }
        }
        minSdk = libs.versions.android.minSdk
            .get()
            .toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
        }
        // Android and the desktop run on Java, so they use the Java crypto classes, with Argon2 from Bouncy Castle.
        getByName("jvmSharedMain").dependencies {
            implementation(libs.bouncycastle)
        }
        // An iPhone uses the cryptography library for AES and HMAC, and its own Argon2 and zlib. The app brings the engine of the library.
        iosMain.dependencies {
            implementation(libs.cryptography.core)
        }
    }
}
