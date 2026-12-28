---
id: tasks
title: タスク管理・スケジューリング
category: 自律エージェント
order: 10
files: [app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt, app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt, app/src/main/java/com/androidharness/app/agent/ModelAvoid.kt, app/src/main/java/com/androidharness/app/agent/TaskFiles.kt, app/src/main/java/com/androidharness/app/automation/Discovery.kt, app/src/main/java/com/androidharness/app/ui/progress/TaskProgressModel.kt]
docs: [docs/autonomy/MULTITASK_DESIGN.md, repowiki/76-work-timeline-and-time-management.md]
related: [run, models, screens, evaluation]
taskMatch: [並列, マルチタスク, 作業選び]
features:
  - 作業の状態（未着手・進行中・中断・完了・失敗・承認待ち・却下） | 検証済み | work_tasks
  - 優先度の式（価値・緊急・目標への寄与・成功の見込み・費用・危険）の高い順に選ぶ | 実装済み | Discovery.score
  - 依存関係（先行作業が完了するまで始めない） | 実装済み | getRunnableWorkTasks
  - 同じファイルを直す作業を同時に始めない | 実装済み | 12/22 追加。効果は評価の「同じファイルの衝突」で確認中
  - 端末の負荷で同時に動かす数を決める（充電中など 8、発熱時 2） | 実装済み | Discovery.maxOpen
  - 失敗・中断した作業は強いモデルが空くまで先送り（最大 3 回） | 実装済み | ModelAssignment
  - 繰り返しに陥ったモデルはその作業で 24 時間避ける | 実装済み | ModelAvoid
  - 作業の進み具合の画面（アプリの「進捗」） | 実装済み | 12/22 追加。端末での表示は確認待ち
  - 期限（完了予定日）の管理 | 未実装 | 作業に期限の記録が無い
  - 作業探しは同時に 1 つだけ動かす（重なると同じ分解が重複する） | 検証済み | 12/24 RUN_LOCK
  - 進めている中期目標が 0 件なら、作業探しは次の中期目標を 1〜2 件必ず求める | 実装済み | 12/28 15:32。端末確認待ち（noMidAskMid）
  - 進めている中期目標が 0 件のときは、求めた中期目標を「設定」などの言葉で自己改善に落とさず、中期目標のまま登録する | 実装済み | 12/28 19:32。端末確認待ち（featureUsage の noMidKeptMid）
  - モデルの振り分け：動いている作業の少ない提供元を先に、その中で動いている作業の少ないモデル（上限を共有する提供元の中では強いモデル） | 実装済み | 12/27 ModelAssignment・ProviderLimitScope
  - 効率化に効く作業・中期目標の完了確認を優先する | 実装済み | 12/24 Prioritizer +0.3
  - 作業を始める判定の前に、相談役への問い合わせをまとめて並行で頼む（1 件ずつ最大 90 秒待っていた） | 実装済み | 12/27 a431309
  - 進み具合は今の中期目標（親）ごとに出し、完了した目標は実績として分ける（目標が無いときは待機中） | 実装済み | 12/28 TASK_LIFECYCLE.md・GoalLedger
  - 完了した作業は実行・作業探しの対象から外し、履歴は消さない（重複の判定と経験に使う） | 検証済み | 12/28 調べて確認
  - 中期目標が 0 件になったら、次の中期目標を必ず 1〜2 件出す | 実装済み | 12/28 15:32
  - 完了した中期目標の再オープン・新しい有益な作業が無いときに待つ | 未実装 | 12/28 予定表フェーズ 13
  - 電池が 20% 以下で充電していないときは活動を一時停止（実行中の作業は次の区切りで中断・再開の回数は返す・新しい作業と作業探しは始めない）し、充電が始まったら再開する | 実装済み | 12/28 利用者の決定。BatteryGate。12/28 20:32：中断の文が後処理で「回復できない停止」→失敗になっていたのを中断に直した（RunManager）
  - 始める前に作業の難しさを見積もる（渡された作業・やり直しは難しい、コード・確認の項目が多いと上がる。モデルは呼ばない） | 実装済み | 12/29 利用者の決定。TaskDifficulty
  - モデルの強さを、作業の種類と難しさごとの合格率（1 回目で合格 1・やり直して合格 0.6・失敗 0）で測り、難しい作業は提供元の散らしより合格率を先に見る | 実装済み | 12/29 利用者の決定
  - 強いモデル待ちの先送りをやめ、強いモデルが使えない間は弱いモデルで回す（先送りは定期評価の決めたモデルが休み中のときだけ） | 実装済み | 12/29 利用者の決定（以前の MT4 の先送りは廃止）
---
## 作業の状態の移り変わり

```mermaid
stateDiagram-v2
  state "未着手" as NS
  state "計画の承認待ち" as AW
  state "却下" as RJ
  state "進行中" as IP
  state "完了" as DN
  state "中断" as PS
  state "失敗" as FL
  [*] --> NS: 作業探し・利用者が登録
  [*] --> AW: 中期目標の提案など
  AW --> NS: 承認
  AW --> RJ: 却下
  NS --> IP: 作業選びが開始
  IP --> DN: 確認に合格
  IP --> PS: 上限・返答の繰り返し・障害・不合格
  PS --> IP: 再開の時刻が来た
  IP --> FL: 再開の上限・直らない不合格
  PS --> FL: 再開の上限
  DN --> [*]
  FL --> [*]
```

## 作業選び（見回りや実行の終わりのたび）

```mermaid
flowchart TD
  A[動かせる作業を優先度順に並べる] --> B{先行作業は完了?}
  B -- いいえ --> X[今回は飛ばす]
  B -- はい --> C{再開の時刻を過ぎた?}
  C -- いいえ --> X
  C -- はい --> D{動いている作業と<br/>ファイルが重なる?}
  D -- はい --> X
  D -- いいえ --> E{同時に動かせる数に<br/>空きがある?}
  E -- いいえ --> X
  E -- はい --> F[モデルを選ぶ<br/>種類別の成績・休み中を除く・<br/>避けるモデルを除く・空いた提供元を先に]
  F --> G{難しい作業なのに<br/>強いモデルが無い?}
  G -- はい --> H[10 分先送り（回数は減らさない）]
  G -- いいえ --> I[開始]
```

- 「難しい作業」は、前の回で失敗・中断したものです。
- 同時に動かす数は、充電中か電池 50% 以上で発熱していなければ 8、それ以外は 3、発熱時は 2 です。
