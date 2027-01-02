---
id: memory
title: 記憶・学習
about: ハーネスが作業の経験から知識を作り、次の作業で使い回すしくみと、その知識が本当に効いているかの測り方。
forYou: ハーネスが同じ失敗を繰り返さなくなるか・賢くなっていくかは、ここで決まります。
category: 自律エージェント
order: 12
files: [app/src/main/java/com/androidharness/app/automation/Knowledge.kt, app/src/main/java/com/androidharness/app/automation/KnowledgeProfile.kt, app/src/main/java/com/androidharness/app/automation/TermIndex.kt, app/src/main/java/com/androidharness/app/automation/SelfModel.kt, app/src/main/java/com/androidharness/app/automation/SelfCheck.kt, app/src/main/java/com/androidharness/app/automation/Decisions.kt, app/src/main/java/com/androidharness/app/agent/Blackboard.kt]
docs: [docs/autonomy/MEMORY_DESIGN.md]
related: [run, prediction, improvement, evaluation]
taskMatch: [記憶, 知識, 学習]
features:
  - 01/01 から経験の初回合格は、終わりの確認の不合格（確認用アプリ側の失敗を除く）が 1 度も無いことで決める。途中のコマンド失敗は MIDRUN_CHECK_FAIL として別に残し、最近 200 件も決め直す（前の決まりより初回合格の数字が上がるので、前後の比べはこの版の前と後で分ける） | 実装済み | 01/01 SelfModel。端末確認待ち
  - 経験の「初回合格」は、確認で不合格が無く、作業の途中でファイルを書いた後に確認と同じ試験を走らせて不合格を見ていないこと。ファイルを書く前に渡された試験を走らせた不合格は数えない（01/01 問題集の初回が 4% と出て、問題集自身の数え 75% と食い違ったため） | 実装済み | 01/01 SelfModel.failedCheckDuringRun。端末確認待ち
  - 知識の引き出しは作業の始めと新しい誤りが出たときだけ行い、作業のあいだは同じ結果を使う（12/31 引き出しが今日 3,226 回・平均 8 秒で端末を使い続けたため。利用者「探索は探索」） | 実装済み | 12/31 17:15 Knowledge。端末確認待ち
  - 渡す知識の絞り込み：対照群（作業 id で 4 件に 1 件・渡さない）以外の全部の作業に、題名・目的・誤りの語句や成績で当たった経路（KEYWORD・TEXT・PROVEN・RECENT_FAIL・ENTITY）の候補だけを渡し、同じ目標・関連だけの候補と試しの枠を外す。12/31 から 4 件に 2 件で従来の組（5 件・試しあり）と比べ、初回合格が高かったので 01/01 に全部へ広げた。対照群との比べは RetrievalAudit の routes に残る | 実装済み | 12/31 8-2・01/01 8-2a。端末確認待ち
  - 知識の誤適用の割合：知識ごとに使った回数と、使った作業が合格した回数から、使った回のうち合格しなかった割合を、状態（使う／疑わしい／やめた）別と使う知識の形（推測・手順・計算・定義）別に数え、進捗ページの「なぜ」の欄に出す（knowledgeProfile.misapply） | 実装済み | 01/01 KnowledgeProfile。端末確認待ち
  - 知識の引き出しの確かめ（RetrievalAudit）：6 時間に 1 回、端末の DB で「同じ原因の失敗の前に学んだ知識があったのに渡せたか」・取り逃しの原因・経路ごとの初回合格を数え、結果だけを harness-results の results/retrieval_audit.json に書く。引き出しにかかった時間も featureUsage の knowledgeForTask で測る | 実装済み | 12/31 06:24。端末確認待ち
  - 語句（実体）で知識を引く（経路 ENTITY）：作業の題名・目的・途中の誤りに出るファイル名・英字の名前・カタカナ・漢字の語・「」の語・人名（○○さん）について、同じ語句を持つ知識を引く。文字の似かたでは選ばない。多くの知識に出る語は使わず、当たった知識の珍しい語句から 1 段だけたどる（モデルは使わない） | 実装済み | 12/31 12:39 TermIndex。端末確認待ち
  - 作業の経験（結果・トークン・時間・誤り）を記録 | 検証済み | experiences
  - 経験から知識（事実・手順・落とし穴・判断の決まり）を作る | 検証済み | Learner
  - 複数の道筋（言葉・文の似かた・目標・実績・つながり・試し）で知識を探して渡す | 実装済み | KnowledgeBase.forTask
  - 対照群（4 件に 1 件は知識を渡さない）で効果を測る | 実装済み | 評価の「記憶の効果」
  - 矛盾する知識の扱い・有効期限 | 実装済み | MEMORY_DESIGN の M3〜M5
  - 同じ目標の作業どうしの掲示板（完了・不合格・打ち切りを共有） | 実装済み | 12/22 追加。書けるのはハーネスだけ
  - 記憶で同じ失敗を防げているか | 未確認 | 12/28 の評価でも、渡したとき 5.7%・渡さなかったとき 4.8% で差が無い
  - 提供元ごとの上限のかかり方（共有／モデルごと）を公式で確かめて使う | 実装済み | 12/27 PROVIDER_LIMITS.md
  - 調べた知識に出典・確かめた日を付ける | 未実装 | 12/28 予定表フェーズ 13（今は 3,598 件中 3,488 件が推測）
  - 道具なしの頼み（Learner.ask）は、答えたモデルの名前を呼び出し元に返せる（仮想世界のつなぎ役が答えに書く。頼み方・選び方は同じ） | 実装済み | 12/29 12:32。端末確認待ち
---
## 記憶の保存と再利用

```mermaid
flowchart LR
  R[作業が終わる] --> X[経験を記録]
  X --> L[知識を作る係が知識を作る<br/>事実・手順・落とし穴・判断の決まり]
  L --> K[(知識)]
  N[次の作業が始まる] --> S[知識を探す<br/>語句（実体）・言葉・文の似かた・目標・実績・つながり・試し]
  K --> S
  S --> C{対照群?<br/>4 件に 1 件}
  C -- はい --> Z[渡さない]
  C -- いいえ --> I[最初の指示に入れる]
  I --> O[結果で知識の確からしさを更新]
  B[(掲示板<br/>同じ目標の完了・不合格)] --> I
```

- 鍵やパスワードらしい文字列は、知識にする前に伏せます。
- 知識は AI が勝手に書き換えられません。作るのは知識を作る係（決まった手順で AI に経験をまとめさせ、形を検査したものだけ保存）です。
