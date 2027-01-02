---
id: models
title: モデル・提供元の管理
about: 使う AI モデルの探し方・選び方と、上限に当たったモデルを休ませて別のモデルで続けるしくみ。
forYou: 無料のモデルだけで止まらずに動き続けられる理由と、モデルが足りないときに何が起きるかが分かります。
category: 基盤
order: 21
files: [app/src/main/java/com/androidharness/app/automation/ModelScout.kt, app/src/main/java/com/androidharness/app/llm/ModelCooldown.kt, app/src/main/java/com/androidharness/app/llm/FallbackProvider.kt, app/src/main/java/com/androidharness/app/llm/FallbackPolicy.kt, app/src/main/java/com/androidharness/app/llm/ModelCatalog.kt, app/src/main/java/com/androidharness/app/llm/ModelsDev.kt, app/src/main/java/com/androidharness/app/agent/ModelAvoid.kt, app/src/main/java/com/androidharness/app/automation/Housekeeping.kt]
docs: [repowiki/28-model-catalog-and-capabilities.md, repowiki/30-provider-controls-and-fallback-chains.md]
related: [tasks, run, evaluation]
taskMatch: [モデル, 提供元]
features:
  - 判断待ちで止まった自動の作業を見回りが続けさせるので、作業を持ったまま止まるモデルの枠が空く | 実装済み | 01/01 Housekeeping。端末確認待ち
  - 作業の振り分けで、直近 3 日の成功 1 件あたりのトークン（失敗の分も含む）が全体の 1.3 倍以上（01/01 に 2 倍から下げた）のモデル（作業 5 件以上）を、打ち切り・検証の不合格の次に後回しにする（外さない。ModelAssignment.tokenHeavy・ModelScout.tokenHeavyModels。後回しにした回・それでも使った回は featureUsage の modelTokenHeavySkipped・modelTokenHeavyKept）| 実装済み | 12/31 先に効率 E-2。端末確認待ち
  - 休ませた理由をモデルごとに残して書き戻しに出す（誤りの JSON は message の中身を先に置いて 90 字に縮める。呼び出しの失敗は縮める前に切らずに渡す）。1 日の上限の戻りより長く休ませたモデルは 1 日 1 回試し直し、道具を呼べたら休みを解く（有料の誤りで休ませたものは除く） | 実装済み | 12/31 利用者「発見出来なかったことも含めて問題」。ModelScout.recheckBenched・ModelCooldown.releaseIfWrong。12/31 03:07 端末に入り、03:25 までに 12 個を試し直して 2 個の休みを解いた（benchRechecked・benchReleasedByProbe）。試し直しの結果で接続の確かめの記録（models）も今の値にし、使えなかったら「試し直しても使えない：〜」を休ませた理由に書く。理由は誤りの JSON の空白を詰めて message の中身を先に置く（ModelCooldown.shortReason）。休ませた理由の記録が無い休みは 24 時間を待たずに試し直し、試し直しが例外で失敗しても理由に残す（12/31 04:32）。試し直しの時間切れでこちらが取り消したとき（CancellationException）は、モデルの失敗として理由に書かない（12/31 22:40）
  - 休ませる長さに、覚えた周期は 2 回以上測ったものだけを使う（1 回だけの測定は試さなかった時間まで含むため）。Gemini 3 以降に別のモデルが作った履歴を渡すときは、署名の無い呼び出しに公式の検証を飛ばす印を付け、署名の誤りで 30 日休ませない | 実装済み | 12/31 利用者「サボってるモデルをなるべく作らないこと」。ModelCooldown.learnedRest・GeminiProvider.FOREIGN_SIGNATURE
  - Gemini に送る履歴の最後がモデルの発言で終わるときは、短い利用者の発言「続けてください。」を足して送る（Gemini は model で終わる履歴を 400 で拒むため） | 実装済み | 01/01・端末確認待ち
  - 登録した提供元の全モデルを試し、使えるものを記録（3 日以内に確かめたものは飛ばす） | 検証済み | ModelScout v9
  - 強さの順位（経験の初回合格＋名前の規模の見積もり） | 実装済み | 
  - 作業の種類ごとの成績で割り当てる | 実装済み | 12/22
  - 上限に達したモデルを休ませ、別のモデルへ切り替える（最大 40 候補） | 検証済み | ModelCooldown・FallbackPolicy
  - 全部が上限なら、モデル探しをやり直す。6 時間使えなければ利用者に通知 | 実装済み | watchQuota
  - 提供元を追加したら 15 分以内に全モデルを試す | 実装済み | 12/22
  - 課金が必要な提供元・モデルは除く | 実装済み | needsPayment
  - Cloudflare のモデル一覧（/models が無い） | 実装済み | モデル検索から取る
  - 無料モデルのある未登録の提供元を一覧に出す | 実装済み | ダッシュボードの候補
  - 直らない誤り（キーが無効・課金が必要など）のモデルは 30 日休ませる | 検証済み | 12/26 ModelCooldown.permanent
  - 返事が途切れた（Stream stalled）モデルと、返事の途中で通信が切れた（connection abort・reset・unexpected end of stream）モデルを 5 分休ませ、次の作業・再開は別のモデルで始める（休み明け 15 分以内にまた途切れれば倍。休み中にまた失敗しても休みは縮めない） | 実装済み | 12/29 FallbackProvider・stallCooled・abortCooled（18:32 足した）・12/30 休み中の失敗で休みを縮めない（ModelCooldown・coolWhileCooling）・端末確認待ち
  - 上限が提供元で共有かモデルごとかを、公式で確かめたものだけ使う（OpenRouter 無料・Cloudflare＝共有、Gemini・Groq＝モデルごと） | 実装済み | 12/27 ProviderLimitScope・PROVIDER_LIMITS.md
  - 上限が共有かモデルごとかを記録で数える（Nvidia など公式で分からない提供元） | 実装済み | 12/27 limitShared_・limitSeparate_・12/29 記録で共有と判断した requesty・tokenharbor・orcarouter・unorouter は共有として扱い、その中では強いモデルを選ぶ（Nvidia・ハーネス経由・agnes は不明のまま散らす）
  - 書き戻しに提供元の ID・名前・接続先のホスト・公式で分かる上限のかかり方を出す（limitShared_<ID> をどの提供元か読めるように。キーは出さない） | 実装済み | 12/29 latest.json の providers・端末確認待ち
  - 端末で動かすモデルの生成・調節（LoRA を作る・自己書き換え） | 構想 | 12/28 保留：端末で 0.5B も動かない
  - 始める前に作業の難しさを見積もる（渡された作業・やり直しは難しい、コード・確認の項目が多いと上がる。モデルは呼ばない） | 実装済み | 12/29 利用者の決定。TaskDifficulty
  - モデルの強さを、作業の種類と難しさごとの合格率（1 回目で合格 1・やり直して合格 0.6・失敗 0）で測り、難しい作業は提供元の散らしより合格率を先に見る | 実装済み | 12/29 利用者の決定
  - 強いモデル待ちの先送りをやめ、強いモデルが使えない間は弱いモデルで回す（先送りは定期評価の決めたモデルが休み中のときだけ） | 実装済み | 12/29 利用者の決定（以前の MT4 の先送りは廃止）
---
## モデルを選ぶまで

```mermaid
flowchart LR
  P[登録した提供元] --> S[モデル探し：全モデルを試す]
  S --> OK[(使えるモデル<br/>強さの順)]
  OK --> A[作業ごとの割り当て<br/>種類別の成績・空いた提供元]
  A --> R[実行]
  R -- 上限・障害 --> C[休ませる] --> A
  C -- 全部休み --> S
```

利用者の方針：無料のものだけ使う。登録は利用者が行い、ハーネスはキーを書き戻しや公開データに出しません。
