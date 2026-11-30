#!/bin/bash
# AndroidHarness — Termux / arm64 標準 debug APK ビルドスクリプト
#
# 使用方法:
#   ./scripts/build-debug-apk-termux.sh
#
# このスクリプトは、Android arm64 環境で debug APK を生成します。
# Gradle の AAPT2 起動問題（arm64 端末で x86-64 版 AAPT2 が動作しない）
# を android.aapt2FromMavenOverride で回避します。
#
# KSP タスクの除外について:
#   この Android arm64 / Termux 環境では、過去に kspDebugKotlin タスクが
#   java.lang.ExceptionInInitializerError で失敗したため、標準ビルドでは
#   一時的な回避策として -x kspDebugKotlin を使用しています。
#   KSP によるコード生成を必要とする変更（Room の Entity/DAO/Database 等）
#   を行った場合は、このスクリプトの適用対象外です。
#   その場合は -x kspDebugKotlin を外して KSP を実行してください。
#
# 終了コード:
#   0  ... ビルド成功かつ APK 生成を確認
#   1  ... 前提条件不備またはビルド失敗または APK 未生成

set -euo pipefail

# --- 設定（今回成功した値を初期利用） ---
AAPT2_PATH="/data/user/0/com.androidharness.app/files/linux/bin/aapt2"
GRADLE_PROPERTIES="gradle.properties"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"

error() {
    echo "[ERROR] $*" >&2
    exit 1
}

warn() {
    echo "[WARN] $*" >&2
}

# --- 1. プロジェクトルートの特定 ---
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$PROJECT_ROOT" || error "プロジェクトルートに移動できません: $PROJECT_ROOT"

GRADLE_USER_HOME="${PROJECT_ROOT}/.gradle-home"
export GRADLE_USER_HOME
mkdir -p "$GRADLE_USER_HOME"

echo "[1/13] プロジェクトルート: $PROJECT_ROOT"

# --- 2. Gradle Wrapper の確認 ---
if [[ ! -f "./gradlew" ]]; then
    error "./gradlew が見つかりません。プロジェクトルートで実行してください。"
fi
echo "[2/13] Gradle Wrapper: 存在確認 OK"

# --- 3. AGP / Gradle バージョンの確認（参考） ---
AGP_VERSION=$(grep -E '^agp\s*=' gradle/libs.versions.toml 2>/dev/null | sed -E 's/^agp\s*=\s*"([^"]+)"/\1/' || true)
GRADLE_VERSION=$(grep distributionUrl gradle/wrapper/gradle-wrapper.properties 2>/dev/null | sed -E 's/.*gradle-([0-9.]+)-bin.zip.*/\1/' || true)
echo "[3/13] AGP: ${AGP_VERSION:-未取得} / Gradle Wrapper: ${GRADLE_VERSION:-未取得} （想定: AGP 9.3.1 / Gradle 9.7.0）"

# --- 4. AAPT2 の存在確認 ---
if [[ ! -f "$AAPT2_PATH" ]]; then
    error "AAPT2 が見つかりません: $AAPT2_PATH"
fi
echo "[4/13] AAPT2 存在: $AAPT2_PATH"

# --- 5. AAPT2 の実行権限確認 ---
if [[ ! -x "$AAPT2_PATH" ]]; then
    error "AAPT2 に実行権限がありません: $AAPT2_PATH （chmod +x が必要）"
fi
echo "[5/13] AAPT2 実行権限: OK"

# --- 6. AAPT2 が arm64 用か確認 ---
AAPT2_ARCH=$(readelf -h "$AAPT2_PATH" 2>/dev/null | grep -i Machine | awk '{print $2}' || true)
if [[ "$AAPT2_ARCH" != "arm64" ]]; then
    error "AAPT2 が arm64 用ではありません（Machine: ${AAPT2_ARCH:-不明}）。arm64 用 AAPT2 を指定してください。"
fi
echo "[6/13] AAPT2 アーキテクチャ: arm64（OK）"

# --- 7. AAPT2 の直接実行確認（version で終了コードも確認） ---
if ! "$AAPT2_PATH" version >/dev/null 2>&1; then
    error "AAPT2 の直接実行に失敗しました: $AAPT2_PATH version"
fi
echo "[7/13] AAPT2 直接実行: OK（version 終了コード 0）"

# --- 8. Gradle 設定の確認（重複追記しない） ---
if grep -q '^android\.aapt2FromMavenOverride=' "$GRADLE_PROPERTIES" 2>/dev/null; then
    CURRENT=$(grep '^android\.aapt2FromMavenOverride=' "$GRADLE_PROPERTIES" | head -1 | cut -d= -f2-)
    if [[ "$CURRENT" != "$AAPT2_PATH" ]]; then
        warn "gradle.properties の android.aapt2FromMavenOverride が異なります（現在: $CURRENT）。ビルドを続行します。"
    else
        echo "[8/13] gradle.properties AAPT2 設定: $CURRENT（再利用）"
    fi
else
    warn "gradle.properties に android.aapt2FromMavenOverride が設定されていません。ビルドを続行します（失敗する可能性があります）。"
fi

# --- 9. KSP 適用範囲の注意 ---
echo "[9/13] KSP タスク除外の注意: このスクリプトは -x kspDebugKotlin（KSP タスク除外）でビルドします。"
echo "      Room の Entity/DAO/Database 等、KSP によるコード生成対象を変更した場合は、"
echo "      このスクリプトの適用対象外です。-x kspDebugKotlin を外して KSP を実行してください。"

# --- 10. ビルド実行 ---
echo "[10/13] ビルド実行: bash ./gradlew :app:assembleDebug -x kspDebugKotlin --no-daemon"
if ! bash ./gradlew :app:assembleDebug -x kspDebugKotlin --no-daemon; then
    error "Gradle ビルドに失敗しました。ログを確認してください。"
fi
echo "[10/13] Gradle ビルド: 成功"

# --- 11. APK の実在確認 ---
if [[ ! -f "$APK_PATH" ]]; then
    error "APK が生成されませんでした: $APK_PATH"
fi
echo "[11/13] APK 実在: $APK_PATH"

# --- 12. ファイルサイズ・SHA-256 取得 ---
APK_SIZE=$(stat -c %s "$APK_PATH" 2>/dev/null || stat -f %z "$APK_PATH" 2>/dev/null || echo "不明")
APK_SHA256=$(sha256sum "$APK_PATH" 2>/dev/null | awk '{print $1}' || echo "不明")
APK_MTIME=$(stat -c %y "$APK_PATH" 2>/dev/null || echo "不明")
echo "[12/13] APK 情報:
           サイズ: $APK_SIZE バイト
           更新日時: $APK_MTIME
           SHA-256: $APK_SHA256"

# --- 13. applicationId / versionCode / versionName / 署名情報 ---
echo "[13/13] パッケージ・署名情報:"
if command -v "$AAPT2_PATH" >/dev/null 2>&1; then
    "$AAPT2_PATH" dump badging "$APK_PATH" 2>/dev/null | grep -E "^package:|application:" | head -5 || true
fi
if command -v apksigner >/dev/null 2>&1; then
    apksigner verify --print-certs "$APK_PATH" 2>/dev/null | grep -iE "Signer:|digest:" | head -5 || true
else
    echo "           apksigner: 未インストールのため署名情報をスキップ"
fi

echo ""
echo "========================================"
echo "BUILD SUCCESSFUL: debug APK 生成完了"
echo "  APK: $APK_PATH"
echo "  サイズ: $APK_SIZE バイト"
echo "  SHA-256: $APK_SHA256"
echo "========================================"

exit 0
