# AndroidHarness 次世代設計（高度自律・継続学習）

2026-12-17 作成。依頼文：「AndroidHarness 次世代進化計画」（利用者が ChatGPT に書かせたもの）。
この文書はフェーズ A（既存実装の評価）と設計・ロードマップ。コードはまだ変えていない。

## 0. 前提と、正直に書いておくこと

- 頭脳は無料モデル（gpt-oss-120b・qwen・nemotron など）。推論の力には限りがあるので、**賢さはモデルに任せず、手順と検証をアプリ側の仕組みで強制する**。
  「自分で発見・評価・学習する」の各段も、モデルの自由な思考ではなく、決まった入力（記録・数値）→決まった出力形式→アプリが検査、の小さな段に分ける。
- 「学習」はモデルの重みを変えることではない。**経験を構造化して保存し、次の判断の入力に入れ、効果を測る**こと。効果が出ない知識は捨てる。
- 高度な自律と無制限の権限は分ける（依頼文 1-1・9）。既存の案A（実行用アプリ・確認用アプリ・本体の仲介）の上に乗せ、権限は増やさない。

## 1. フェーズ A：既存実装の評価（現在の main）

| 依頼の機能 | 既にあるもの | 状態 | 不足 |
|---|---|---|---|
| タスク・階層 | work_tasks（親子・依存・phase）、plan_subtasks、マスタープラン | 実機で動作 | 「長期／中期目標」の区別、目標ごとの価値・状態 |
| 実行・再開 | RunManager、WorkResumptionManager（リース・再試行・回路遮断・クォータ待ち）、ResumptionWorker（15 分） | 実機で動作 | 優先順位で選ぶ仕組み（今は見つかった順） |
| 検証 | CompletionVerifier（ファイル・コマンド）、確認用アプリ（写しで実行） | 実機で動作 | 「期待との差」を数値で残すこと |
| 経験の記録 | work_events・execution_events・judgments・error_records・usage_events・task_executions | 記録はある | 1 件の「経験」としてまとめた形がない。成功の記録が薄い |
| 教訓 | error_records の recentLessons（失敗種類の直近 5 件をタスクの文脈に入れる、T6） | 動作 | 原因・対策・適用条件・信頼度がない。成功要因がない。効果を測っていない |
| 長期記憶 | memories（remember/recall、FACT など） | 動作 | 根拠・信頼度・鮮度・使用回数がない |
| モデル選択 | ModelScout（試して選ぶ）・ModelCooldown（上限で休ませ順に回す）・軽量モード・FallbackProvider | 実機で動作（T21A） | 作業の種類ごとの成績で選ぶこと |
| 課題の発見 | なし（目標は Claude か利用者が置く：受け取り口・propose_goal） | — | **最重要の不足** |
| 自己認識 | なし（成績は散らばった記録にあるだけ） | — | 能力・成功率の集計 |
| 自己改善 | 自動レビュー・修正タスク・通知でのマージ（PR 経由） | 実機で動作 | 改善の前後比較 |
| 安全 | OperationPolicy、隔離（3 実行用アプリ＋確認用アプリ）、計画・目標・マージの承認通知、TaskBudget（1 回 150 万トークン・60 分） | 実機で動作 | 自動生成タスクの量の上限、重複防止 |
| 結果の外部確認 | 結果の書き戻し（harness-results）、成果物・使用量の通知 | 動作 | — |

結論：**実行・検証・安全・モデル切替の土台は揃っている。欠けているのは「何をやるかを自分で決める層（発見・評価・優先順位）」と「経験を知識に変えて使い、効果を測る層」。**
新しい実行系は作らず、この 2 層を既存の work_tasks・RunManager・WorkResumptionManager の上に足す。

## 2. 全体構成（既存への統合）

```
            ┌──────────── 15 分ごと（CiUpdateWorker）／タスク完了時（RunManager の締め） ────────────┐
観測 ─→ 発見（Discovery）─→ 評価・優先順位（Priority）─→ 登録（work_tasks） ─→ 実行（既存）─→ 検証（既存）
  ↑                                                                                                     │
  └── 知識（Knowledge）←── 学習（Learning：振り返り→抽出→統合）←── 経験（Experience：1 タスク 1 件）←──┘
                         │
                自己モデル（Self-Model：経験と使用量の集計）→ 能力不足の発見 → 学習・改善タスク
```

| 依頼の責務 | 置き場所（新規は ★） |
|---|---|
| Goal Manager | work_tasks に `kind`（GOAL_LONG／GOAL_MID／TASK）を足す。長期目標は利用者が承認したものだけ（§6） |
| Proactive Task Discovery | ★ automation/Discovery.kt（観測→候補→評価→登録。モデル呼び出しは 1 回の決まった形式） |
| Priority Manager | ★ agent/Priority.kt（数値の式。モデルに任せない）。WorkResumptionManager の「次に動かすタスク」の選び方を置き換える |
| Experience Memory | ★ experiences 表（タスク 1 件＝経験 1 件。既存の記録から自動で作る） |
| Knowledge / Learning / Reflection | ★ knowledge 表 ＋ automation/Learning.kt（完了・失敗のたびに振り返り→抽出→統合） |
| Self-Model | ★ automation/SelfModel.kt（experiences と usage_events の集計。表は作らず毎回計算） |
| Self-Improvement | 既存の PR・自動レビュー・通知マージ ＋ 前後比較（§5 の効果測定） |
| Model Selection | 既存 ModelScout／ModelCooldown ＋ 作業の種類ごとの成績で並べ替え |
| Planning / Execution / Evaluation | 既存（plan_subtasks、RunManager、CompletionVerifier・確認用アプリ） |
| Long-Term Scheduler | 既存 ResumptionWorker・CiUpdateWorker（15 分）＋ 1 日 1 回の自己点検 |

## 3. DB 設計（Room 35 → 36、追加だけ・既存の列は変えない）

**work_tasks に追加**
- `kind` TEXT 既定 'TASK'（GOAL_LONG／GOAL_MID／TASK／LEARNING／IMPROVEMENT）
- `origin` TEXT 既定 'USER'（USER／CLAUDE／DISCOVERY／REVIEW）
- `value` REAL・`urgency` REAL・`cost` REAL・`risk` REAL（0〜1、発見時の評価）
- `fingerprint` TEXT（重複防止。正規化した題名＋目的の要約の SHA-1、一意）

**experiences（新）** — 1 タスクの結果を 1 行に
- id、taskId、goalId（最上位）、kind、model（主に使ったもの）、tokens、minutes、attempts（再開回数）
- outcome（SUCCESS／FAIL／ABANDONED）、verifyPassedFirst（初回の確認で合格したか）
- errorClasses（失敗の種類の一覧）、toolsUsed（道具ごとの回数）
- expectation（計画時の見込み：分・トークン）、gap（実際との差）
- knowledgeUsed（この作業の文脈に入れた知識の id 一覧）
- createdAt

**knowledge（新）** — 意味・手続き・判断の記憶を 1 表で
- id、type（FACT／PROCEDURE／PITFALL／DECISION_RULE）、text（200 字まで）
- conditions（いつ当てはまるか：作業の種類・道具・作業場所など、キーワード）
- evidence（元の experiences の id 一覧）、source（OBSERVED＝記録から確認／INFERRED＝モデルの推測）
- confidence（0〜1）、uses、successesWhenUsed、lastUsedAt、status（ACTIVE／SUSPECT／RETIRED）、updatedAt

**既存 memories は利用者向けの長期記憶としてそのまま**。knowledge はハーネスの作業用。

## 4. 処理の流れ

### 4-1. 経験の記録（実行の後、毎回・モデル不要）
RunManager のタスク締め（完了・不合格・中断・判断待ち）で、既存の記録（usage_events・error_records・task_executions・確認の記録）から experiences を 1 行作る。プログラムだけで作るので、無料モデルの調子に左右されない。

### 4-2. 学習（経験の後。モデル 1 回、形式を強制）
- 入力：その経験 1 件＋同じ種類の過去の経験の要約＋その作業で使った知識。
- 出力：JSON の配列（最大 3 件）`{type, text, conditions, source}`。形式が違えば捨てる（アプリが検査）。
- 統合：既存の知識と conditions・text が近ければ新規にせず evidence を足して confidence を上げる。食い違えば両方を SUSPECT にする。
- 失敗の経験からは「原因と次の対策」（PITFALL）を、成功からは「効いた手順」（PROCEDURE）を求める。
- **INFERRED の知識は confidence 0.3 から**。2 回以上の別の経験で裏付けられたら上げる。

### 4-3. 知識の利用と効果測定（学習が本当に効いたか）
- タスクの開始時に、conditions が合う ACTIVE の知識を confidence×鮮度の順に最大 5 件、タスクの文脈（TaskContextGuard）に入れ、experiences.knowledgeUsed に残す。
- 結果で uses・successesWhenUsed を更新。**使ったときの成功率が、使わなかった同種の作業の成功率を下回り続けたら SUSPECT→RETIRED**。
- 「保存しただけで学習完了としない」（依頼文 12）は、この比較で判定する。

### 4-4. 自己モデル（1 日 1 回、集計だけ）
作業の種類（コード・調査・データ・Git など、題名と使った道具から分類）ごとに：成功率、初回合格率、平均トークン・時間、よくある失敗の種類、モデルごとの成功率。
- 成功率が低い種類 → LEARNING タスク候補（例：「Git 操作の手順をまとめて試す」）。
- モデルごとの成功率 → モデル選択に使う（§4-6）。
- 結果の書き戻しに入れる（Claude と利用者が見られる）。

### 4-5. 課題の発見（Discovery）
起動条件：
1. 1 日 1 回の自己点検（自己モデルの悪化・繰り返す失敗の種類・止まっているタスク）。
2. 出来事：タスクの失敗・不合格・判断待ち、レビューの要修正、上限による全モデル停止。
3. 承認済みの長期目標と現状の差（目標ごとに「完了の確認」を持たせ、満たしていないもの）。
4. 調査の報告書の「未解決の問い」の節。

候補の作り方：観測した事実を入力に、モデル 1 回で `{title, purpose, kind, value, urgency, cost, risk, goalId, checks}` の配列を出させ、アプリが検査する。

**歯止め（コードで強制）**
- fingerprint が既存と同じ候補は登録しない。過去 30 日に却下・放棄されたものも同様。
- 自動で作るタスクは 1 日 N 件（初期 5）まで、未着手の自動タスクは同時に M 件（初期 10）まで。超えたら優先度の低いものを延期。
- value×(1−risk) が下限未満のものは登録しない。
- 長期目標に結び付かない候補は、自己改善・学習のものだけ認める。
- 発見そのもの（モデル呼び出し）も 1 日の回数に上限。

### 4-6. 優先順位（Priority、数値の式）
`score = 0.35·value + 0.25·urgency + 0.15·goalContribution + 0.1·successProb − 0.1·cost − 0.05·risk`（すべて 0〜1、初期の重み）。
- successProb は自己モデルの「その種類の成功率」。依存が終わっていないものは対象外。
- 実行中のタスクは中断しない。次に動かすタスクを選ぶときだけ使う（依頼文 5）。
- 重みは、後から experiences で「先にやったものが価値を生んだか」を見て調整する（フェーズ E）。

### 4-7. モデル選択
既存の順に回す仕組み（ModelCooldown）は残し、**並び順だけ**を作業の種類ごとの成功率（自己モデル）で変える。成績が足りない種類は ModelScout の規模の順。長期記憶・目標・タスク状態は DB にあるので、モデルが変わっても失われない（既に T21A で確認）。

## 5. 安全と自律の境界（コードで強制）

| 操作 | 扱い |
|---|---|
| 隔離作業場所での作業・確認・学習の記録・知識の更新 | 完全自律 |
| 自動での短期・中期の目標とタスクの作成（上限内・承認済みの長期目標の下） | 完全自律 |
| **新しい長期目標** | 利用者の承認（通知）※要確認 §8 |
| 外部への送信（PR 作成） | 自律（既存方針）。**main への取り込みは通知の承認**（既存） |
| ハーネス自身のソースの変更（自己改善のうちコード） | PR＋自動レビュー＋利用者のマージのみ。安全制御のファイル（OperationPolicy・隔離・承認・予算）を変える PR は自動では承認しない |
| 重要な設定・権限・予算の変更、データ削除、金銭 | 不可（道具を出さない）または承認 |

既存の歯止め（TaskBudget、回路遮断、出力ループ検出、クォータ待ち）はそのまま使う。

## 6. 長時間の稼働と復旧
- 状態はすべて DB（work_tasks・experiences・knowledge）にあり、会話の履歴に頼らない。再起動後は ResumptionWorker が続きから動かす（既存）。
- 発見・学習・自己点検は、それぞれ短い 1 回の処理（モデル 1 回）にして、15 分ごとの作業者の中で順番に動かす。失敗しても次の回にやり直すだけ（冪等：fingerprint と experience の taskId で重複しない）。
- 全モデルが上限なら休み、上限が明けたら続ける（既存）。

## 7. ロードマップ（フェーズ B〜F）

各フェーズの完了は、**Claude が置く試験タスクを実機で通し、結果の書き戻しで確認**して判定する。

### フェーズ B：経験の記録と自己モデル（基礎）
- 内容：DB 36（kind・origin・評価列・fingerprint、experiences、knowledge の表）、タスク締めで experiences を作る、自己モデルの集計と書き戻し。
- ファイル：data/db/Database.kt（移行 35→36）、agent/RunManager.kt（締め）、★automation/SelfModel.kt、automation/ResultsReporter.kt。
- 完了条件：既存の試験タスクを 3 件流すと experiences が 3 行でき、書き戻しに作業の種類ごとの成功率が出る。移行の単体試験が通る。
- リスク：移行の失敗 → 追加だけにし、移行の試験を必須にする。

### フェーズ C：学習と知識の利用・効果測定
- 内容：Learning（振り返り→抽出→統合）、知識の注入（TaskContextGuard を拡張）、uses・成功率の更新、SUSPECT・RETIRED。
- 完了条件（実動作）：**同じ種類の試験タスクを 2 回流し、1 回目で失敗した点について 2 回目で該当の知識が注入され、2 回目の初回合格・トークン・時間が改善する**ことを書き戻しで確認。わざと誤った知識を入れ、使ったときの成績が悪ければ RETIRED になることも確認。

### フェーズ D：自己点検・能力不足の発見・改善の検証
- 内容：1 日 1 回の自己点検、成功率の低い種類から LEARNING／IMPROVEMENT タスクを作る、改善の前後で同じ種類の成績を比較して結果を知識にする。
- 完了条件：成功率の低い種類を人工的に作り（難しめの試験タスク）、自己点検が学習タスクを作り、その後の同種タスクの成績が上がる（または上がらなかったと正しく記録する）。

### フェーズ E：発見・目標・優先順位の統合
- 内容：Discovery（4 つの起動条件と歯止め）、Priority（式で選ぶ）、長期目標の階層、モデル選択の並び替え。
- 完了条件：**利用者も Claude もタスクを置かない 48 時間に**、承認済みの長期目標の下でハーネスが自分でタスクを作って片づけ、重複・上限超え・無限生成がないことを書き戻しで確認。

### フェーズ F：総合の実動作検証（依頼文 12 の 18 項目）
- 方法：上の各フェーズの試験を連続で流し、18 項目ごとに書き戻しの証拠（experiences・knowledge・タスクの履歴）で○×を付ける。再起動（強制終了）とモデル切替を途中に入れる。
- 判定：保存しただけでは○にしない。「使って成績が上がった」証拠があるものだけ○。

## 8. 利用者に決めてほしいこと（方針）
1. 新しい**長期目標**をハーネスが自分で作るとき、承認を求めるか（案：求める。短期・中期は上限内で自律）。
2. 自動で作るタスクの上限（案：1 日 5 件、未着手は同時 10 件まで）。
3. 最初の長期目標（ハーネスが自分で動き続けるための目標）を何にするか（例：「ハーネス自身の改善」「競輪 EV ツールの改善」など）。
