---
id: progress
title: 開発の進捗・残タスク
category: 評価と進捗
order: 41
files: [app/src/main/java/com/androidharness/app/ui/progress/TaskProgressModel.kt, app/src/main/java/com/androidharness/app/automation/ResultsReporter.kt]
docs: [docs/autonomy/PROJECT_STATE.md, docs/autonomy/MULTITASK_DESIGN.md, docs/autonomy/PREDICTION_DESIGN.md, docs/autonomy/EVALUATION_DESIGN.md]
related: [evaluation, tasks]
auto: progress
features:
  - 説明書の画像は latest.json とは別に harness-results の manual/shots に置く（中身が同じなら書かない） | 実装済み | 12/29。端末確認待ち
  - 端末の作業の状況をこのページで見る（書き戻しを読む） | 検証済み | results/latest.json
  - 端末の画面「タスクの進捗」 | 実装済み | 確認待ち
  - 進捗ページの並び：違和感→図（効率の推移・進み具合・タスクスケジュール）→課題・作業の一覧 | 実装済み | 12/28 利用者の決定
  - 狭い画面・大きい文字でも文字が重ならない | 実装済み | 12/28 360px・320px と文字 1.3 倍で確認
  - 端末の作業：今の中期目標ごとの進み具合と完了実績を分けて出す（目標の数の累計は出さない） | 実装済み | 12/28
  - 書き出した時点の同時の上限と分かれ（runLimitNow：充電中 20・電池 50% 以上 12・未満 3・高温 2）を出す。違和感「動いている作業が少ない」は上限の 1 つ手前まで動いていれば数えない | 実装済み | 12/28 17:32・端末確認待ち
  - 見積もった難しさごとの完了・1 回目の合格と、モデルごとのかけた時間・回数別の完了を書き戻す（effortStats・記録だけ） | 実装済み | 12/29
  - 自分の作業場所のファイルの一覧（行数・先頭の説明・作ったタスク）を 2 時間に 1 回数えて書き戻す（products・利用者から渡された作業の場所は数だけ） | 実装済み | 12/29 ProductInventory
  - 仮想世界の実装を端末の中で調べる（実行用アプリで調べる道具を動かし、入口・つながり・AI の呼び出し・画面・重複・仮の部品を判定し、入口を写しで動かす）。報告書だけを harness-results に送り、ソースは送らない。6 時間に 1 回 | 実装済み | 12/29 利用者の決定。WorldProbe
  - 説明書の画面を撮る操作者（与えられた機能だけを使う利用者の役割：決まった画面を開く・撮る）。画面が開いていて 2 分触られていないときだけ動き、触ると止まる。入力欄・キー・メールは塗ってから送る | 実装済み | 12/29 利用者の決定。OperatorSession・OperatorRole
  - 書き戻しは定期の回から切り離してアプリの中で作る。作るのにかかった秒と終わり方（reportAttempts）、部分ごとの秒（reportPart_*・evalPart_*）を出す | 実装済み | 12/29 08:36・09:32。端末確認待ち
  - 書き戻しの worldBridge に、仮想世界のつなぎ役の答えた番の数・読めない答え・待ちの要求・観測者の記録にある発言（fake 以外）の数・最後の結果とモデルを出す。つなぎ役は書き戻しを待たせないよう別に動く | 実装済み | 12/29 12:32。端末確認待ち
  - 中期目標ごとに完了の時刻（空なら完了にした更新の時刻）と、その下で今日終わった作業の数を書き戻し、進捗ページの中期目標の欄の先頭に「今日の進み」（今日立てた・完了した中期目標と今日終わった作業）を出す | 実装済み | 12/29 利用者「今日一日で中期目標がどのくらい進んだのか分からない」
  - 進捗ページの上に「新しくできるようになったこと」を新しい順に出す（元は docs/autonomy/CAPABILITIES.md。端末で動くのを確かめた新しい能力だけ。障害の修正・改善・小さな改修は載せない） | 実装済み | 12/29 利用者の決定
---
下の表は、端末が書き戻した最新の状態を、このページを開いたときに読んで表示しています（仕様サイトに作業の情報を書き写していないので、二重管理になりません）。

開発の計画（設計書）ごとの状況は、それぞれの設計書の状況の表にあります：記憶（MEMORY_DESIGN）、予測（PREDICTION_DESIGN）、並列（MULTITASK_DESIGN）、評価（EVALUATION_DESIGN）、全体の記録（PROJECT_STATE）。
