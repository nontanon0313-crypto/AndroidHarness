---
id: database
title: データベース
about: 端末の中に記録している表の種類と、その関係。
forYou: 記録がどこに残っているかが分かります。数字の出どころを確かめたいときに使います。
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
flowchart LR
  T[作業] --> T2[子の作業]
  T --> M[種類・優先度の材料]
  T --> R[実行の履歴]
  T --> O[確かめの結果]
  T --> G[断った操作]
  T --> X[経験]
  T --> P[予測（書き換えない）]
  T --> E[誤り]
  T --> Q[知識の検索の記録]
  K[知識] --> KL[知識どうしのつながり]
  S[会話] --> U[呼び出しごとのトークン]
```

作業 1 件ごとに、実行の履歴・確かめの結果・経験・予測などが結び付いて残ります。表の実際の名前（英語）は下の「表の一覧」にあります。
