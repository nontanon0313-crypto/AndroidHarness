---
id: screens
title: 画面
about: アプリの画面の種類と、それぞれの画面で見られること・できること。
forYou: どの画面を開けば知りたいことが分かるかが分かります。
category: 画面
order: 30
files: [app/src/main/java/com/androidharness/app/ui/AppNav.kt, app/src/main/java/com/androidharness/app/ui/ProjectNavigationSidebar.kt, app/src/main/java/com/androidharness/app/ui/progress/TaskProgressScreen.kt, app/src/main/java/com/androidharness/app/ui/stats/StatsScreen.kt, app/src/main/java/com/androidharness/app/ui/automation/AutomationScreen.kt, app/src/main/java/com/androidharness/app/MainActivity.kt]
docs: [repowiki/02-ui-shell-navigation-and-layouts.md]
related: [tasks, evaluation]
features:
  - 説明書の操作者：アプリの画面が開いていて 2 分触られていないとき（手順の版が変わったとき・前回から 1 日たったとき）に、決まった画面（会話の新規・初期設定・提供元・進捗・設定・予定した実行）を開いて撮り、入力欄・キー・メールを塗って harness-results の manual/shots に置き、撮る前の画面に戻す。触られたら止める。会話の履歴の画面は渡さない | 実装済み | 12/29 利用者の決定。端末確認待ち
  - 左の一覧（会話・プロジェクト・道具・進捗・提供元・設定） | 検証済み | 元のアプリ＋進捗
  - タスクの進捗（全体の進捗・現在の作業・遅延と停滞・今後の予定・親子の一覧・詳細） | 実装済み | 12/22 追加。端末での表示は確認待ち
  - 中期目標の承認の画面 | 検証済み | 
  - 使用量（モデル別のトークン） | 検証済み | 元のアプリから
  - タスクの進捗の画面（DB を 10 秒ごとに読む） | 実装済み | 12/22
  - Termux の許可・見張り役・FX デモの通知は、押すと必要な画面を開く | 実装済み | 12/22
  - アプリを開いたときに更新のインストール画面を出さない（01/01 05:56 利用者「またインストール通知が来たんだが？」）。ただし確認なしで入らない補助アプリの通知（版ごとに 1 回）を押して開いたときは、補助アプリの入れる画面を 1 つずつ出す。設定の GitHub の画面に「補助アプリを入れる」 | 実装済み | 01/01 MainActivity・GitHubIntegrationSection。端末確認待ち
---
## 画面の移り変わり

```mermaid
flowchart LR
  S[左の一覧] --> C[会話]
  S --> PJ[プロジェクト]
  S --> AU[予定した実行]
  S --> PG[タスクの進捗]
  S --> PV[提供元]
  S --> ST[設定]
  ST --> US[使用量]
  S --> TM[ターミナル] & BT[ビルドと試験]
  PG --> DT[作業の詳細]
```

## タスクの進捗の画面
- 上から：全体の進捗（完了 ÷ 全体、子を持たない作業だけ数える）、現在の作業、遅延・停滞、今後の予定（作業選びの順）、一覧（親子の展開・絞り込み・並び替え）。
- 作業を押すと詳細：目的、親子、優先度の内訳、予定、実行の履歴、問題、予測したリスク、完了の根拠。
- 10 秒ごとに DB を読み直します。表示のために AI は呼びません。
