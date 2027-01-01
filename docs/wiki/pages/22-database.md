---
id: database
title: データベース
category: 基盤
order: 22
files: [app/src/main/java/com/androidharness/app/data/db/Database.kt, app/src/main/java/com/androidharness/app/data/SessionRepository.kt]
docs: [repowiki/68-database-and-persistence.md]
related: [tasks, evaluation, memory]
auto: database
features:
  - 版を上げるときは既存のデータを残す移行を用意する | 検証済み | 各版の Migration と試験
  - 知識の表に確定度・根拠の固定先・版の列を足す移行 | 検証済み | 12/26 DB 41
  - 作業と実行の記録の上書きを REPLACE から Upsert に（子の作業・実行の記録が消えないように） | 検証済み | 12/25
  - 会話の記録（messages）の 1 行が CursorWindow の 2MB を超えないよう、本文・考え・道具の呼び出しを 1 欄 25 万文字かつ UTF-8 で 45 万バイトまでに切り、開くときも文字数かバイト数で超えた行を縮める（SessionRepository.clampForStorage・OVERSIZED_ROW_SANITIZER） | 実装済み | 12/31 E-3d。端末確認待ち
  - それでも CursorWindow の失敗（1 行が 2MB を超えて読めない）が作業中に起きたら、全部の表の文字の欄で 60 万バイトを超えるものを切り、失敗した場所（スタックの自分の行）と切った欄を作業の中断の理由に残して、1 分後に続ける（失敗にしない。同じ作業で枠は TransientRefund まで。OversizedRowHealer・回数は featureUsage の dbRowHeal） | 実装済み | 01/01 18:40・端末確認待ち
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
