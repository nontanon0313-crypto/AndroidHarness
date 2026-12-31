---
id: improvement
title: 自己改善
category: 自律エージェント
order: 14
files: [app/src/main/java/com/androidharness/app/automation/SelfDiagnosis.kt, app/src/main/java/com/androidharness/app/automation/SelfCheck.kt, app/src/main/java/com/androidharness/app/automation/Decisions.kt, app/src/main/java/com/androidharness/app/tools/CiBuildResultTool.kt, app/src/main/java/com/androidharness/app/automation/SilentInstaller.kt, app/src/main/java/com/androidharness/app/automation/SelfPatchTool.kt]
docs: [docs/autonomy/DESIGN_A_LOOP.md]
related: [guardrails, build, evaluation]
taskMatch: [自己診断, 振り返り, 改善]
features:
  - 送る履歴を今の手に要るものへ縮める（原本は変えない）：利用者と作業の指示・直近 3 手は全部、同じ呼び出しの古い結果は 1 行、古い道具の結果は先頭だけ（誤りは長め）、古い長い引数は省略、古い考えは送らない。自動の作業の半分で比べる | 実装済み | 12/31 利用者「極限までコンテキストを圧縮し、効率化すること」。ContextCompiler
  - 知識を語句（実体）で引く：ファイル名・英字の名前・カタカナ・漢字の語・「」の語・人名（○○さん）を決まった規則で取り出し、作業の題名・目的・この作業の最近の誤りの語句について持っている知識を引く。多くの知識に出る語は使わず、当たった知識の珍しい語句からもう 1 段たどる。モデルは使わない | 実装済み | 12/31 利用者「語句が似ているかどうかは判断基準ではない。その語句について関連した知識を持っているかどうか」。TermIndex・KnowledgeBase.forTask の ENTITY
  - 作業に計算の道具 calc を渡す（十進数・丸めの桁と方法を毎回明示・ゼロ除算と単位の不一致は誤り・日数と分の差）。安全の仕組みのファイルに触れない追加の道具で、軽量モードのモデルにも渡す | 実装済み | 12/31。CalcTool・LeanMode
  - 15 分ごとの見回りで、実行が動いていない「進行中」の作業が何を待っているか（会話なし・確認・後続の実行中・再開の時刻待ち・実行中の印だけ・印なし）を数え、efficiency の「動いていない内訳」に日の平均と直近の見回りの値を出す | 実装済み | 12/31 先に効率 E-1b・SelfDiagnosis（記録だけ）
  - 見回りで異常（止まり・失敗の増加など）を見つけ、自己診断の作業を作る | 検証済み | selfdiag-
  - 毎日の振り返り（記憶の道筋の成績・しきい値の調整）と、振り返りの作業 | 検証済み | selfcheck-
  - ハーネス自身のコードの変更：安全に関わる部分は利用者の手動インストール | 実装済み | SAFETY_PATHS
  - 改善の前後の効果の測定 | 実装済み | 評価の「自己改善の前後」（推定）
  - 日ごとの効率の行に、成功 1 件のトークンの内訳（初回合格・やり直した合格・失敗の分、種類ごと）を出す | 実装済み | 12/30 EfficiencyBreakdown.tokenSplit（成功 1 件のトークンが増えたときに原因を分ける）
  - 日ごとの効率の行に、15 分ごとの見回りで数えた「進行中のうち実行が本当に動いている数」と「その作業のモデルが休み中の数」の平均（数えた回つき）を出す | 実装済み | 12/31 SelfDiagnosis（先に効率 E-1a。版を入れる前の見回りで薄まらないよう数えた回を別に持つ）
  - 日ごとの効率の行に、渡された作業の内訳（id の頭ごとの件数・初回合格・成功 1 件のトークン、多い順に 5 つ）を出す | 実装済み | 12/30 EfficiencyBreakdown.givenByKind（段階 2 の「渡された作業の初回合格」がどの種類で落ちているかを見る。記録だけ）
  - 毎時の点検：違和感の検知（しきい値）→止まり・失敗の原因（登録簿）・効率・効果の判定・予定表の更新 | 検証済み | 12/24〜。ANOMALY_DETECTION.md・FAILURE_CAUSES.md
  - 効果の判定（あり／なし／保留／判定できない／記録だけ）と判定し忘れの検知 | 実装済み | 12/27
  - 効果なしなら次の手を足し、24 時間以内に着手する | 実装済み | 12/27
  - ハーネスが自分のコードの改善をプルリクエストで出す（入れるのは CI・問題集が悪くならず・点検の確認の後。安全と測る仕組みは変えられない） | 設計のみ | 12/28 利用者の承認。予定表フェーズ 14
  - 判断の仕組みを数字の組にして世代で良くする | 設計のみ | 12/28 予定表フェーズ 15（MODEL_GENERATION_SURVEY.md）
  - 同時に動かす作業の上限は端末の状態で決める：充電中 30（少し熱いときは 12）・電池 50% 以上 12・50% 未満 3・熱いとき 2。上限の理由ごとの回数を毎日数える | 実装済み | 12/30 利用者の提案で充電中を 20→30
  - 段階 2-1a：自分のソース（main の今の版）の写しを、自分の作業場所の self/ に置く。判定側のアプリが zip を取り、実行用アプリの中で展開する。main が変わったときだけ・6 時間に 1 回まで。self/.harness-self.json に元の版を書く | 実装済み | 12/30。SelfSource
  - 段階 2-1c-2：自分を直す作業（[自分の直し]）がまだ始まっていなくて、動いている・中断の自分を直す作業が無いときは、6 時間を待たずに self/ の写しを今の main に揃える（直しかけの self/ は消さない・揃えた回数は featureUsage の selfSourceSyncBeforeTask） | 実装済み | 12/30 22:32（SelfSource.syncBeforeSelfTask・ResultsReporter）。端末確認待ち
  - 段階 2-1b：自分の直し（差分）を出す前に、AI を使わない決まりで断る。安全の仕組み（SAFETY_PATHS）・測る仕組み（問題集・評価・書き戻し・違和感の規則・段階の正本・門番自身）に触れる、300 行か 10 ファイルを越える、提案の本文に「変わること」「確かめ方」が無い、のどれかで断る。決まりは本体にだけあり、作業からは変えられない | 一部 | 12/30。SelfPatchRules（判定だけ。直しを出す道具からはまだ呼ばない）
  - 段階 2-1b-2：実行用アプリが self/ と元の版の zip（self-base.zip）を比べて差分を作り（self_diff.py・ネットなし）、判定側が決まりに当て、送るファイルが差分のファイルと一致するときだけ、今のトークンで self-patch/<印> の枝に 1 コミット入れて提案（プルリクエスト）を出す。断った・出した結果は 20 件まで残す | 一部 | 12/30。SelfPatchProposer（作業から呼ぶ道具は 2-1b-3）
  - 段階 2-1b-3：作業から呼ぶ道具 propose_self_patch（id・題名・本文）。差分は実行用アプリで作り、判定側は元の版の zip と今の self/ の行数で差分と中身の食い違い（差分を小さく見せた書き換え）を断ってから、決まりを当てて提案を出す。main には入れない。軽量モードの道具の一覧には入れず、自分を直す作業（2-1c）にだけ渡す | 実装済み | 12/30 22:58 端末で確かめた（写しの取り直し 1 回の後に PR #2 を出した）。SelfPatchTool
  - 段階 2-1c-1：作業探しが段階 2〜4 の間、self/ を直して propose_self_patch で出す「自分を直す作業」（目的の先頭に [自分の直し]）を出せる。決まり（self/ の下だけ・300 行 10 ファイルまで・安全と測る仕組みのファイルは直さない）を説明に渡し、その印のある作業にだけ軽量モードのモデルにも propose_self_patch を渡す | 一部 | 12/30。LongGoalStages.selfPatchBrief・SelfPatchTool.offered（端末での動きは未確認・featureUsage の discoverySelfPatch）
  - 段階 2-1b-4：提案の親の版は判定側が覚えている写しの版で決める（作業が self/.harness-self.json を書き換えても変わらない）。写しの印が今の版を指していなければ、残してある元の版の zip から self/ を取り直し、直しをやり直すよう伝えて断る（ネットなし・取り直しの回数は featureUsage の selfCopyRestored） | 一部 | 12/30 18:32。SelfSource.restoreIfBroken（端末での動きは未確認）
  - 段階 2-1c-3a：書き戻しの selfPatch に、自分を直す作業（[自分の直し]）の数と進み具合・提案の出た数・断られた数・断りの理由の上位・最近の記録 10 件を出す（作業が出ない・作業が失敗・道具が断る、のどこで止まったかを見る） | 一部 | 12/30 23:32 SelfPatchProposer.summary（端末での動きは未確認）
  - 段階 2-1c-3b：自分を直す作業（[自分の直し]）が propose_self_patch を 1 回も呼ばずに終わると答えたら、終わる前に 1 回だけ呼ぶよう促す（直す必要が無かったなら理由を書いて終える。促した回数は featureUsage の selfPatchNudged） | 実装済み | 12/31 00:32（SelfPatchTool.needsNudge・AgentEngine）。端末確認待ち
---
## 自己改善の流れ

```mermaid
flowchart TD
  H[見回り・毎日の振り返り] --> F{異常・改善点?}
  F -- はい --> T[改善の作業を作る]
  T --> R[実行・確認]
  R --> C{ハーネス自身の<br/>コードを変える?}
  C -- 安全に関わる --> PR[プルリクエスト → 自動レビュー → 利用者がマージ]
  C -- それ以外 --> CI[GitHub Actions でビルド]
  PR --> CI
  CI --> I{安全に関わる<br/>ファイルを含む?}
  I -- いいえ --> S[確認なしで自動インストール]
  I -- はい --> M[利用者が手でインストール]
  S --> E[評価で前後を比べる]
  M --> E
```
