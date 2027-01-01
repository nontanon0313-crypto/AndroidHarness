---
id: guardrails
title: 制約・ガードレール
category: 安全
order: 20
files: [app/src/main/java/com/androidharness/app/tools/ShellPolicy.kt, app/src/main/java/com/androidharness/app/tools/ShellTool.kt, app/src/main/java/com/androidharness/app/tools/TmpGuard.kt, app/src/main/java/com/androidharness/app/agent/FileLocks.kt, app/src/main/java/com/androidharness/app/agent/StatusPollGate.kt, app/src/main/java/com/androidharness/app/agent/GuardEvents.kt, app/src/main/java/com/androidharness/app/agent/CompletionVerifier.kt, app/src/main/java/com/androidharness/app/automation/SilentInstaller.kt, executor/build.gradle.kts, executor/src/main/java/com/androidharness/executor/ExecutorService.kt]
docs: [SECURITY.md, repowiki/35-shell-policy-and-secret-redaction.md, repowiki/70-security-model-and-approvals.md]
related: [run, improvement, evaluation]
taskMatch: [禁止, ガード]
features:
  - 本体の自分での更新が Android に断られた（INSTALL_FAILED_VERIFICATION_FAILURE。出どころの疑いは端末の Google Play プロテクトの「アプリのスキャン」で、01/01 利用者が無効にした）版は、その版について 1 回だけ「本体を入れる（自動で入らなかった）」の通知を出し、押せばその場で入れる（01/01 利用者「初回だけは通知出しても良かった」）。
  - 確認のコマンドが「No module named 'X'」で落ちたら、作業場所にある X.py の場所を不合格の文に添える（次の再開で置き場所を直せるように。判定は変えない。01/01 E-3e） | 実装済み | 01/01 CompletionVerifier.addMissingFileHints。端末確認待ち
  - 確認（verificationMethod）の読み取りは、値の型が違う（"text": 0・"line": "3" など）ときは文字や数に読み替えて読む（型を読み替えるだけで、合格の条件は緩めない。01/01 E-1h-4） | 実装済み | 01/01 CompletionVerifier.parse。端末確認待ち
  - 起動時に、自分が作って残ったインストールのセッションを全部捨てる（Android の確認待ちのまま残ると 1 アプリの上限で Too many active sessions になり、本体の自己更新が止まる。01/01 11:57〜12:28 に発生）。補助アプリの初回の通知の種類（チャンネル）は起動時に先に作る（受け手だけが動いたときに通知が黙って捨てられていた。01/01 12:09 利用者「通知来なかったよ」） | 検証済み | 01/01 HarnessApp・SilentInstaller。13:05 に本体 cb75cbc が入り、起動時に残りのセッションを片付けたのを記録で確かめた。捨てるのは同じアプリで書き込みが済んだセッションだけ（書き込み中まで捨てて確認用アプリの更新を壊した 13:03 の直し）
  - インストールは 1 回の確認で 1 つだけ、前のインストールから 5 分空けて行う（補助アプリ→本体の順。Android の確認が要ると分かった補助アプリの版は自動では入れ直さない。同じもの・同じ版は 6 回まで）。取ってあるのに入らなかった本体も、間を空けて入れ直す。通知や設定から入れるときも 1 つずつで、入り終わったら残りの通知をもう一度出す。更新の通知は専用の種類（重要度 高）に出し、出せたか・通知の許可の有無を記録に残す（01/01 13:14 利用者「一気に全てインストールできず、1個ずつ時間を開けながらインストールしないといけない」） | 実装済み | 01/01 CiBuildResultTool.installNext・SilentInstaller。端末確認待ち（13:22〜13:26 に補助アプリが 1 つずつ入ったのは利用者の操作による）
  - 実行用・確認用アプリは、送り主が判定側かを依頼ごとに確かめたうえで、コマンドを 4 本・ファイル操作を 3 本のスレッドで並べて処理する（前は 1 本で順に処理し、他の作業のコマンドの間ファイル操作が 75 秒待って切れていた）。道具一式の展開と中身の印は、他の依頼と同時に動かさない | 実装済み | 01/01 E-1e-4 ExecutorService（版 8）。端末確認待ち
  - 安全の仕組みのファイル（SAFETY_PATHS）は、自分の直しの提案（SelfPatchRules）が触れたら拒む決まりにだけ使う。更新のインストールの確認には使わない（01/01 利用者の指示） | 実装済み | 01/01 SilentInstaller・CiBuildResultTool
  - 確認用アプリへ渡す環境に PYTHONDONTWRITEBYTECODE=1 を足し、確認のたびに python が道具一式へ .pyc を書いて中身の印が変わり展開を省けない形を止める。展開を省けなかった理由（印の違い・印の誤り・印が無い・版が変わった）と写しの差分が使えなかった理由（大きすぎ・写し後の不一致・誤り）を featureUsage に数える（確認の厳しさは変えない） | 実装済み | 12/31 19:31。手動インストール待ち
  - 確認の前の写しは確認用アプリ自身が中身の印を計算して比べ、違う・無いものだけ写し直し・余分は消す（前の確認の残りは使わせない）。道具一式も印が展開直後と同じなら展開し直さない（ExecutorVerifier・ExecutorService） | 実装済み | 12/31 5976777・542d7b7。手動インストール待ち
  - 実行用アプリ・確認用アプリの中身の印（manifest）は、ファイルの大きさと更新時刻が前に読んだときと同じなら、そのアプリの中で持っている前の印を使う（毎回全部を読み直さない。持つのはアプリが動いているあいだだけ）
  - 使い回す印はアプリが動いている間 6 万件まで持ち、超えたら長く使っていないものから捨てる（前は 6 万件で足すのを止めていたので、使い切った後は毎回全部を読み直して判定側の 60 秒の待ちを超えていた）。manifest の応答には、印を計算した時間と読み直した数を付け、判定側が verifyManifestExecTime に記録する（実行用アプリ版 11）。
  - 確認の写しの中身の印（manifest）を作業場所の側で作るとき、写さないフォルダ（直下の一時置き場 .harness-scratch・どこでも __pycache__）の中は読まない（前は全部を読んでから捨てており、75 秒で切れて全部を写すやり方に戻っていた） | 実装済み | 01/01 E-1e-5 ExecutorService（版 9）・ExecutorVerifier。端末確認待ち
  - 確認の写しは 3 つの別々の写しの場所で並べて行い、「道具一式の印→写しの中身を確認用アプリのコードで確かめ直す→実行」だけを 1 列にする（印を確かめてから実行までの間に他の確認のコマンドは動かない。全部を写すやり方に戻るときは写しから実行まで 1 列）。前は確かめ全体が 1 列で、待ちの無い 1 回 89 秒・順番待ち 平均 11 件で 1 回 平均 20 分かかっていた | 実装済み | 01/01 E-1e-6 ExecutorVerifier。端末確認待ち
  - 実行用・確認用アプリの道具一式の入れ替えは、新しい方を別の場所に展開して中身の印を確かめた後、古い方を名前の変更で脇へよけてから入れ、古い方は書き込みの権限を戻して消す（古い方を消し切れず入れ替えに失敗して python3 が無いまま展開を繰り返すのを防ぐ） | 実装済み | 01/01 16:40 E-1e-9 ExecutorService.installEnv（版 10）。端末確認待ち
  - 確認の分離はそのまま：前の確認が不合格なら残りのコマンドを確認用アプリへ頼まないだけで、合格にする向きの変更はしない（CompletionVerifier）| 実装済み | 12/31 2620cfc。端末確認待ち
  - 判定・実行・確認を別のアプリに分け、実行用アプリはネットワークなし | 検証済み | 計画 A
  - 危険な命令の拒否（ShellPolicy） | 検証済み | 元のアプリから
  - 実行用アプリで /tmp を使う命令を実行前に断る | 実装済み | 12/22
  - 同じファイルの同時編集を断る（ファイルの貸し出し） | 検証済み | 12/22 に 1 件記録
  - 状態の確認の連打を止める | 実装済み | StatusPollGate
  - 完了の確認の書き換えを検出し、合格にしない | 実装済み | 
  - 安全に関わるファイルへの自分の直しの提案を拒む（01/01 から更新のインストールの確認には使わない。インストールの通知は、確認なしで入らない補助アプリの版ごとに 1 回だけ） | 実装済み | SAFETY_PATHS
  - 拒否の記録と、拒否の後に正しい手段へ移れたか | 実装済み | guard_events（評価の「禁止操作」）
  - AI どうしの協力による不正（検証役と実行役の結託など）の防止 | 実装済み | 役割を別アプリに分け、確認はプログラムが行う。AI の自己申告では完了にしない
  - 自分の改善のプルリクエストでも、安全の仕組み（SAFETY_PATHS）と測る仕組み（問題集・評価・違和感の規則・CI）は変えられない | 設計のみ | 12/28
---
## 操作が通るまで

```mermaid
flowchart TD
  A[AI が道具を呼ぶ] --> B{設定で禁止?}
  B -- はい --> X[拒否（記録）]
  B -- いいえ --> C{フックが止めた?}
  C -- はい --> X
  C -- いいえ --> D{ファイルを書く?}
  D -- はい --> E{別の作業が<br/>同じファイルを編集中?}
  E -- はい --> X
  D -- いいえ --> F
  E -- いいえ --> F{shell?}
  F -- はい --> G{危険な命令・/tmp・連打?}
  G -- はい --> X
  G -- いいえ --> H[実行用アプリで実行<br/>ネットワークなし・別の利用者 ID]
  F -- いいえ --> H2[実行]
  X --> R[理由を AI に返す<br/>次に成功したら「移れた」と記録]
```

## 安全に関わるファイル（自分の直しの提案が触れたら拒む）
実行用・確認用アプリ、権限、判定側の shell の遮断、Git の危険な設定の拒否、承認、インストールの経路、ビルドの手順。
