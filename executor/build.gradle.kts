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
        versionCode = 10
        versionName = "0.10"
    }

    // 同じ作りで 2 つのアプリを作る（案A）。
    // run: AI のファイル操作とシェルを行う実行用アプリ。
    // verify: 完了の確認コマンドだけを、判定側が写した作業場所で行う確認用アプリ。AI からは届かない（別の利用者 ID）。
    flavorDimensions += "role"
    productFlavors {
        create("run") {
            dimension = "role"
            applicationId = "com.androidharness.executor"
            manifestPlaceholders["appLabel"] = "AH Executor"
        }
        // タスク同士の隔離を強める（12/17）：作業タスクを 3 つの実行用アプリに振り分ける（別の利用者 ID）。
        create("run2") {
            dimension = "role"
            applicationId = "com.androidharness.executor2"
            manifestPlaceholders["appLabel"] = "AH Executor 2"
        }
        create("run3") {
            dimension = "role"
            applicationId = "com.androidharness.executor3"
            manifestPlaceholders["appLabel"] = "AH Executor 3"
        }
        create("verify") {
            dimension = "role"
            applicationId = "com.androidharness.verifier"
            manifestPlaceholders["appLabel"] = "AH Verifier"
        }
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

dependencies {
    // 判定側から渡された道具一式（tar.gz）の展開に使う。
    implementation(libs.commons.compress)
}
