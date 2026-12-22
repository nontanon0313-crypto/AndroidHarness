---
id: improvement
title: 自己改善
category: 自律エージェント
order: 14
files: [app/src/main/java/com/androidharness/app/automation/SelfDiagnosis.kt, app/src/main/java/com/androidharness/app/automation/SelfCheck.kt, app/src/main/java/com/androidharness/app/automation/Decisions.kt, app/src/main/java/com/androidharness/app/tools/CiBuildResultTool.kt, app/src/main/java/com/androidharness/app/automation/SilentInstaller.kt]
docs: [docs/autonomy/DESIGN_A_LOOP.md]
related: [guardrails, build, evaluation]
taskMatch: [自己診断, 振り返り, 改善]
features:
  - 見回りで異常（止まり・失敗の増加など）を見つけ、自己診断の作業を作る | 検証済み | selfdiag-
  - 毎日の振り返り（記憶の道筋の成績・しきい値の調整）と、振り返りの作業 | 検証済み | selfcheck-
  - ハーネス自身のコードの変更：安全に関わる部分はプルリクエスト・自動レビュー・利用者のマージ | 実装済み | review-pr- の作業
  - 改善の前後の効果の測定 | 実装済み | 評価の「自己改善の前後」（推定）
---
## 自己改善の流れ

```mermaid
flowchart TD
  H[見回り・毎日の振り返り] --> F{異常・改善点?}
  F -- はい --> T[改善の作業を作る]
  T --> R[実行・確認]
  R --> C{ハーネス自身の<br/>コードを変える?}
  C -- 安全に関わる --> PR[プルリクエスト → 自動レビュー → 利用者がマージ]
  C -- それ以外 --> CI[GitHub Actions でビルド]
  PR --> CI
  CI --> I{安全に関わる<br/>ファイルを含む?}
  I -- いいえ --> S[確認なしで自動インストール]
  I -- はい --> M[利用者が手でインストール]
  S --> E[評価で前後を比べる]
  M --> E
```
