---
id: goal
title: 開発の最終目標と目標の階層
category: 全体
order: 2
files: [app/src/main/java/com/androidharness/app/automation/Discovery.kt, app/src/main/java/com/androidharness/app/MainActivity.kt]
docs: [docs/autonomy/NEXTGEN_DESIGN.md, docs/autonomy/PROJECT_STATE.md]
related: [tasks, improvement, evaluation]
taskMatch: [GOAL_LONG, GOAL_MID]
features:
  - 長期目標「人間のように自発的な思考を行い、最終的に RSI を実現する」 | 実装済み | goal-rsi として登録
  - 短期の作業は承認なしで作って進める | 検証済み | 端末で毎日数十件
  - RSI（自己の能力を自分で高め続けること）そのもの | 構想 | 達成の判定方法も未定
  - 中期目標はハーネスが作り、承認を待たずに進める（通知もしない） | 検証済み | 12/26 利用者の決定。AUTO_APPROVE_MID
  - 中期目標は作る前に作業へ分けきり、全部終わったら完了確認（goalcheck）をして閉じる | 検証済み | 12/24〜。中期目標の完了 43/44（12/28）
  - 最終の目標：自分で最新の情報を集め、自分を改善する | 構想 | 12/28 利用者の決定。予定表フェーズ 14
---
## 目標の階層

```mermaid
flowchart TD
  L[長期目標（利用者が決める）<br/>自発的な思考 → RSI]
  L --> M1[中期目標<br/>ハーネスが提案 → 利用者が承認]
  L --> S0[短い作業・学習・自己改善<br/>承認なしで作る]
  M1 --> S1[作業] & S2[作業] & S3[作業]
```

- **長期目標**は利用者が決めます。いまは 1 つ（12/17 登録）です。
- **中期目標**はハーネスが作業探しの中で提案し、利用者が通知または画面から承認・却下します。承認されるまで、その下の作業は作りません。
- **短期の作業**は承認なしで作り、すぐに進めます。

## 決めごと（利用者と合意済み）
- 有料の提供元は使わない。
- 安全に関わる自分自身のコードの変更は、プルリクエストと自動レビューを経て、利用者がマージする。
- 利用者への通知は、利用者が対応しないと進まない問題だけ。
