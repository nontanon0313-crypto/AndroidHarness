---
id: database
title: データベース
category: 基盤
order: 22
files: [app/src/main/java/com/androidharness/app/data/db/Database.kt]
docs: [repowiki/68-database-and-persistence.md]
related: [tasks, evaluation, memory]
auto: database
features:
  - 版を上げるときは既存のデータを残す移行を用意する | 検証済み | 各版の Migration と試験
  - 知識の表に確定度・根拠の固定先・版の列を足す移行 | 検証済み | 12/26 DB 41
  - 作業と実行の記録の上書きを REPLACE から Upsert に（子の作業・実行の記録が消えないように） | 検証済み | 12/25
---
表の一覧と版は、コードから自動で作っています（下）。

## 作業まわりの表の関係

```mermaid
erDiagram
  work_tasks ||--o{ work_tasks : "親と子（parentId）"
  work_tasks ||--o| task_meta : "種類・優先度の材料"
  work_tasks ||--o{ run_events : "実行の履歴"
  work_tasks ||--o{ outcome_events : "完了の確認の結果"
  work_tasks ||--o{ guard_events : "拒否された操作"
  work_tasks ||--o{ experiences : "経験"
  work_tasks ||--o{ predictions : "予測（書き換え不可）"
  work_tasks ||--o{ error_records : "誤り"
  work_tasks ||--o{ retrievals : "知識の検索"
  knowledge ||--o{ memory_links : "知識どうしのつながり"
  sessions ||--o{ usage_events : "呼び出しごとのトークン"
```
