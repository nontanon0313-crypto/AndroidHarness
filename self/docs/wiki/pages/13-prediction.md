---
id: prediction
title: 予測・リスク予測
category: 自律エージェント
order: 13
files: [app/src/main/java/com/androidharness/app/automation/Predictor.kt, app/src/main/java/com/androidharness/app/automation/Evaluation.kt]
docs: [docs/autonomy/PREDICTION_DESIGN.md, docs/autonomy/NEXT_PLAN_PREDICTION.md]
related: [memory, evaluation]
taskMatch: [予測, リスク]
features:
  - 確認の不合格の種類に「確認の基盤」（作業のせいでない：確認用アプリへの写しの失敗・応答しない・準備の失敗）と「本来のテスト」の分け（group）を付ける | 実装済み | 01/01 Evaluation
  - 評価の集計に、3 つの分け方（ExecArm：従来・実行フロー・役割分け）ごとの件数・初回合格・成功 1 件のトークンを同じ時期で出す（execArmPlainN・firstPassArmFlow・tokensPerOkArmSplit など） | 実装済み | 12/31 L-11 Evaluation。端末確認待ち
  - 評価の集計に、送る履歴を縮めた作業（ContextCompiler の組）と縮めない作業の初回合格・成功 1 件のトークンを分けて出す（firstPassCompiled・firstPassUncompiled・tokensPerOkCompiled・tokensPerOkUncompiled。入れた版以降の経験だけ） | 実装済み | 12/31 E-2b Evaluation。端末確認待ち
  - 縮め方を弱めた版 2（ContextCompiler.VERSION 2）が入るころ（01/01 02:00）より後の、縮めた組と縮めない組の初回合格・成功 1 件のトークンを分けて出す（firstPassCompiledV2・firstPassUncompiledV2・tokensPerOkCompiledV2・tokensPerOkUncompiledV2） | 実装済み | 01/01 L-1 Evaluation。端末確認待ち
  - 確認の不合格の種類を数えるとき、前の不合格のため頼まなかったコマンド（SKIPPED_COMMAND）は落ちた理由に数えない（Evaluation）| 実装済み | 12/31 2620cfc。端末確認待ち
  - 作業の前に成功・初回合格の確率と、トークン・時間の範囲を予測し保存 | 検証済み | predictions（書き換え不可）
  - 4 種類のリスク（検証の不合格・返答の繰り返し・文脈の上限・禁止操作）を確率で予測 | 実装済み | 12/22 追加。答え合わせのデータ待ち
  - 予測の採点（ブライアスコア・予測なしとの比較・誤警告・見落とし） | 実装済み | 評価の節（12/28 13:32 の目的の達成の集計・21:32 の目標の下に無い作業の内訳の追加、12/29 11:32 の失敗からの学習の集計の速さの改善・20:32 の目的の確かめ方ごとの数（purposeByWay）の追加でも予測の計算は変わらない）
  - 予測したリスクへの対策 | 未実装 | 予測は記録だけ
  - 予測の精度が予測なしより良い | 一部 | 12/28 時点で改善度 +0.05（初回合格）・+0.04（成功）とわずかに良い
  - 予測の評価（Evaluation の prediction・risk）にかかった秒を evalPart_prediction・evalPart_risk に残す（2 秒以上だけ・集計の中身は変えない） | 実装済み | 12/29 09:32。端末確認待ち
---
## 予測と答え合わせ

```mermaid
flowchart LR
  T[作業を始める前] --> P[同じ種類の過去の経験から予測<br/>3 件未満なら「根拠不足」]
  P --> DB[(予測を保存<br/>後から書き換えない)]
  F[作業が終わる] --> A[結果を 1 回だけ書く]
  DB --> A
  A --> S[採点：予測なし（全体の平均）と比べる]
```

リスクは「起きる確率」で出し、外れると点が下がる方法で採点します。何でも「起きる」と言うと誤警告で点が下がるので、リスクを並べるだけでは評価が上がりません。

12/28：予測の答え合わせとは別に、評価の失敗の理由の内訳は期間より前の誤りの記録も使うようにしました（予測の計算は変わりません）。同じ日の 13:32 に、評価の「目的の達成」を中期目標の完了確認で数えるようにしました（予測の計算は変わりません）。12/30 に確認の不合格の種類の切り分け（出力の切れ端を分ける）を直しましたが、予測の計算は変わりません。
