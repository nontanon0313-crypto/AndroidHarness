// 実行用アプリ（案A）。AI のシェルとファイル操作だけを受け持つ、判定側とは別の利用者 ID のアプリ。
// インターネットの権限を宣言しない（OS が通信を拒否する）。判定側と同じ署名の呼び出しにだけ応える。
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.androidharness.executor"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.androidharness.executor"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    signingConfigs {
        getByName("debug") {
            // 判定側（app）と同じ鍵で署名する。署名が一致しないと、判定側からの呼び出しを受け付けない。
            val stableDebugKey = rootProject.file("signing-keys/debug.keystore")
            if (stableDebugKey.exists()) storeFile = stableDebugKey
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}
