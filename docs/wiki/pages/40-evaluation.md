---
id: evaluation
title: 評価基盤
category: 評価と進捗
order: 40
files: [app/src/main/java/com/androidharness/app/automation/Evaluation.kt, app/src/main/java/com/androidharness/app/automation/EvaluationCollector.kt, app/src/main/java/com/androidharness/app/agent/GuardEvents.kt, app/src/main/java/com/androidharness/app/agent/OutcomeRecorder.kt, app/src/main/java/com/androidharness/app/automation/ResultsReporter.kt, app/src/main/java/com/androidharness/app/automation/Bench.kt]
docs: [docs/autonomy/EVALUATION_DESIGN.md]
related: [progress, prediction, memory, guardrails]
taskMatch: [評価]
features:
  - 書き戻しに説明書の操作者の状態（manualShots：撮った手順の版・最後に撮った時刻・結果）を足した | 実装済み | 12/29。端末確認待ち
  - 成果を 4 段階（自己申告・実装の確認・検証の合格・目的の達成）に分ける | 検証済み | 目的の達成は 12/28 から中期目標の完了確認で数える
  - 生産性・禁止操作・記憶・予測・自律性・並列・モデル別を期間別に集計 | 検証済み | ダッシュボードの評価の節
  - 実行の履歴（累積の試行）・リスク予測 | 実装済み | 12/22 から記録。件数待ち
  - 各値にデータの種類（実測・集計・推定・未取得・未検証・評価不能）と件数 | 検証済み | 
  - 外部 AI（ChatGPT・Claude 有料版）との比較 | 一部 | 枠のみ・未測定
  - 時間を測る仕組みの記録（featureUsage）に、通算の平均・最長に加えてその日の回数と平均（・今日 n 回 平均 m 秒） | 実装済み | 12/28 18:32 FeatureUsage.kt・端末確認待ち
  - 違和感の自動検知（しきい値で処理量・品質・予定表・判定・表示の食い違い） | 実装済み | 12/27 scripts/anomalies.py・anomaly_rules.json・12/28 中期目標 0 件は作業探しが電池・負荷で止まっている間は数えない・12/29 書き戻しを作り始めてから記録されるまでの遅れ（直近 3 回の最大 12 分以上）を効率の違和感に・12/30 始められる作業の数から、書き戻しの 10 分以内に作られた定期評価の回の問題を外す
  - 確認がファイルの有無だけで完了した割合 | 実装済み | 12/27 checkQuality
  - 確認の不合格の種類ごとの最後の時刻と直近 3 時間の回数（対策の後に減ったかを見る） | 実装済み | 12/28 verifyFailKinds の last・last3h
  - 1 日に書いたコードの行数（全体・確認に合格した作業の成果物） | 実装済み | 12/28 codeVolume
  - 調べる道具の使われ方と、問題集の調べる問題（難しさ 4） | 実装済み | 12/28 tool_*・Bench
  - 評価の見解を数字から自動で書く | 実装済み | 12/28 進捗ページの評価タブ
  - 失敗の理由の内訳（failReasons）は、失敗した作業の誤りの記録を期間の外まで遡って探す | 実装済み | 12/28 窓の外の不合格が「記録なし」になっていたのを直した
  - 目的まで確かめた作業の数（中期目標の完了確認に合格した目標の下の作業。目標の下に無い・確認前・不合格は未確認のまま） | 検証済み | 12/28 level4PurposeConfirmed・purposeDetail（21:15 の記録で 271/582 件・目標の下に無い 269 件）
  - 目標の下に無い作業の内訳：祖先をたどると中期目標に着く入れ子の作業（noGoalNested）と、id の頭ごとの数（noGoalByKind） | 検証済み | 12/28 23:05 の記録で入れ子 0・auto 188・bench 71。種類ごとの目的の確かめ方は CAPABILITY_SURVEY.md（問題集＝答え合わせ・改善＝狙った数字の前後・学ぶ＝知識が後で使われたか・長期目標の直下＝未確認）
  - 目標の下に無い作業の目的の確かめ方ごとの数（purposeByWay：answerCheck＝問題集は確認に合格した数を目的まで確認済みに数える・improvement＝改善・learning＝学ぶ・longTermDirect＝長期目標の直下・other）。答え合わせ以外は前後の数字や後で使われたかの記録が無いので「未確認」のまま出す | 実装済み | 12/29 20:32。端末確認待ち（記録だけ・判定は変えない）
  - 定期評価の多モデルの回：決めたモデルが休み続けたら、3 時間後に 1 問も終わっていない番はモデルごと替え（benchReassign）、途中まで終わった番は残りの問題だけを、使っていない提供元で同じ問題の別の番と重ならないモデルに替える（benchReassignTask） | 実装済み | 12/28・端末確認待ち
  - 本体が落ちた以外の終わり方（低メモリ・OS のシグナル・資源の使いすぎなど）を 1 行ずつ書き戻しの exitsOther に出す（落ちた記録は従来どおり exits） | 実装済み | 12/28 書き戻しの停止の原因を見分けるため・確認待ち
  - 書き戻しに中期目標の台帳（goalLedger：作成・完了の日時・作業の数・完了確認の状態） | 実装済み | 12/28
  - 機能の使用回数に「目標の確認を通す」作業を作った回数（featureUsage の goalFixMade）・「python3 -c」の中の読み込みの促し（verifyImportNudged に含む） | 実装済み | 12/29 14:32。端末確認待ち
  - 書き戻しに提供元の一覧（providers：ID・名前・種類・接続先のホスト・公式で分かる上限のかかり方・有効か。キーは出さない） | 実装済み | 12/29 limitShared_<ID> の提供元を読むため・端末確認待ち
  - 書き戻しを作る試みごとの、作るのにかかった秒・全体の秒・終わり方（書いた・同じ内容・失敗・取り消し）を直近 12 回 reportAttempts に出す | 実装済み | 12/29 作るのが 3→27 分に伸びた後の 2 時間の止まりを見分けるため・端末確認待ち
  - 15 分ごとの定期の回は、更新の確認→作業の受け取り→見回り→書き戻しの開始を先に動かし、経験の記録・振り返り・自己点検・作業探しはその後（段ごとの秒 ciStep_*・Android に止められた段 ciStopped_* を数える） | 実装済み | 12/29 書き戻しが約 10 分の制限で止められていたため順番を変えた
  - 書き戻しは定期の回を待たせずアプリの中で作る（作っている最中なら飛ばして reportSkipBusy に数える）。作る部分ごとの秒を reportPart_<部分>、取り消されたときは途中の部分を reportAttempts の行に出す | 実装済み | 12/29 08:32 作るのに 330〜1243 秒かかり、定期の回の中で 15 回止められたため・端末確認待ち
  - 見積もった難しさごとの完了・1 回目の合格と、モデルごとのかけた時間・回数別の完了を書き戻す（effortStats・記録だけ） | 実装済み | 12/29
  - ハーネスが作ったファイルと作ったタスクの対応を残し（書く道具の成功ごと）、作業場所のファイルの一覧を書き戻す。仕様サイトの「ハーネスが作ったもの」のページの元 | 実装済み | 12/29 ProductInventory・CodeVolume
  - 仮想世界の実装を端末の中で調べる（実行用アプリで調べる道具を動かし、入口・つながり・AI の呼び出し・画面・重複・仮の部品を判定し、入口を写しで動かす）。報告書だけを harness-results に送り、ソースは送らない。6 時間に 1 回 | 実装済み | 12/29 利用者の決定。WorldProbe
  - 説明書の画面を撮る操作者（与えられた機能だけを使う利用者の役割：決まった画面を開く・撮る）。画面が開いていて 2 分触られていないときだけ動き、触ると止まる。入力欄・キー・メールは塗ってから送る | 実装済み | 12/29 利用者の決定。OperatorSession・OperatorRole
  - 評価の集計は、DB から集める部分（evalPart_collect）と窓ごとの各部分（evalPart_outcome・retries・learning など）の秒を残す（2 秒以上だけ・集計の中身は変えない）。書き戻しの evaluation が平均 738 秒かかるため、重い部分だけを直すための記録 | 実装済み | 12/29 09:32。11:22 に記録が出た（learning 平均 89 秒×窓 5 つ・daily 59 秒）
  - 失敗からの学習（learning）は、誤りごとの原因の文を 1 回だけ作り、作業の種類・作業ごとに分けてから数える（数える中身は同じ・作業×誤りの二重の繰り返しで毎回正規表現を作っていたのをやめた） | 実装済み | 12/29 11:32。端末確認待ち
  - 書き戻しの worldBridge に、仮想世界のつなぎ役の答えた番の数・読めない答え・待ちの要求・観測者の記録にある発言（fake 以外）の数・最後の結果とモデルを出す。つなぎ役は書き戻しを待たせないよう別に動く | 実装済み | 12/29 12:32。端末確認待ち
---
評価の定義と計算式は [docs/autonomy/EVALUATION_DESIGN.md] にあります。数字は**ダッシュボード**の「評価」の節で見られます。

```mermaid
flowchart LR
  R[実行・確認・拒否・呼び出し] --> DB[(outcome_events・guard_events・<br/>run_events・usage_events・経験・予測)]
  DB --> E[Evaluation：プログラムで集計<br/>AI は呼ばない]
  E --> J[results/latest.json の evaluation]
  J --> D[ダッシュボード]
```
