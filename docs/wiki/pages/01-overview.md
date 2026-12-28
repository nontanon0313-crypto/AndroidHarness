---
id: overview
title: システム全体の概要
category: 全体
order: 1
files: [app/src/main/java/com/androidharness/app/HarnessApp.kt, app/src/main/java/com/androidharness/app/agent/RunManager.kt, app/src/main/java/com/androidharness/app/automation/Housekeeping.kt, executor/build.gradle.kts]
docs: [README.md, docs/autonomy/PROJECT_STATE.md]
related: [goal, architecture, tasks, guardrails, evaluation]
features:
  - 判定用アプリ（本体）と、作業を実行する分離されたアプリ（実行用 3 つ・確認用 1 つ）の構成 | 検証済み | 端末で毎日動作
  - 作業を自分で見つけ、実行し、確認し、記録する繰り返し | 検証済み | 12/19〜 端末で連続稼働
  - 結果を GitHub に書き戻し、このサイトで見る | 検証済み | results/latest.json
  - 毎時の点検（Claude Code）が、違和感の検知・原因究明・効率・効果の判定・予定表の更新を行い、仕様が決まるたびにこのサイトも直す | 実装済み | 12/24〜（12/28 からサイトの更新を必須に）
  - 作業の後処理で確認の命令を作業場所の鍵の外で先に走らせ、試験の間もほかの作業を始められる（詳しくは「実行」のページ） | 実装済み | 12/28 b4617ae・端末確認待ち
  - 電池が 20% 以下で充電していないときは活動を一時停止（実行中の作業は次の区切りで中断・再開の回数は返す・新しい作業と作業探しは始めない）し、充電が始まったら再開する | 実装済み | 12/28 利用者の決定。BatteryGate。12/28 20:32：中断の文が後処理で「回復できない停止」→失敗になっていたのを中断に直した（RunManager）
  - ハーネスが作ったファイルと作ったタスクの対応を残し（書く道具の成功ごと）、作業場所のファイルの一覧を書き戻す。仕様サイトの「ハーネスが作ったもの」のページの元 | 実装済み | 12/29 ProductInventory・CodeVolume
---
AndroidHarness は Android 端末の上で動く AI エージェントの実行基盤です。元は人が指示して使うコーディング用アプリで、それを**自分で作業を見つけて進める自律エージェント**に作り替えています。

## 全体の構成

```mermaid
flowchart LR
  U[利用者] -- 指示・承認 --> J
  subgraph 端末
    J[本体（判定用アプリ）<br/>作業の管理・判定・記録]
    E1[実行用アプリ 1〜3<br/>ネットワークなし]
    V[確認用アプリ<br/>完了の確認を実行]
    DB[(端末の DB)]
    J <--> DB
    J -- 命令の実行を依頼 --> E1
    J -- 確認の命令 --> V
  end
  J -- 推論の依頼 --> L[AI の提供元<br/>Groq・Gemini・NVIDIA など]
  J -- 結果の書き戻し --> G[GitHub<br/>harness-results]
  G --> P[このサイト<br/>進み具合・評価・仕様]
  C[GitHub Actions<br/>ビルド] -- APK --> J
```

- **本体（判定用アプリ）**：作業の管理、AI への依頼、完了の判定、記録を行います。シェルの命令は自分では実行しません。
- **実行用アプリ（3 つ）**：AI が出した命令を実行します。ネットワークにつながらず、本体とは別の利用者 ID で動きます。
- **確認用アプリ**：作業が終わったかどうかの確認の命令を、作業をした側とは別の場所で実行します。
- **書き戻し**：本体は状態を GitHub の harness-results ブランチに書き、このサイトがそれを表示します。

## 1 つの作業の流れ（概略）

```mermaid
flowchart TD
  A[作業探しが作業を作る<br/>または利用者が渡す] --> B[作業選び<br/>優先度・依存・ファイルの重なり・モデル]
  B --> C[実行<br/>AI と道具の繰り返し]
  C --> D{AI が終わったと申告}
  D --> E[確認用アプリで完了の確認]
  E -- 合格 --> F[完了・経験と知識を記録]
  E -- 不合格 --> C
  C -- 上限・繰り返し・障害 --> G[中断] --> B
```

詳しくは各ページを見てください。進み具合と評価の数字は「ダッシュボード」に出ています。
