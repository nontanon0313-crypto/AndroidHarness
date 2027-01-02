---
id: run
title: 実行・完了の確認・中断と再開
about: 1 つの作業を AI が実際に進める流れと、終わったと言ったときに本当に終わったかを別のアプリで確かめるしくみ、止まったときの再開のしかた。
forYou: 「完了」が AI の自己申告ではなく、プログラムの確かめに合格したものだけだと分かります。合格の数字がどれだけ信用できるかの根拠です。
category: 自律エージェント
order: 11
files: [app/src/main/java/com/androidharness/app/agent/RunManager.kt, app/src/main/java/com/androidharness/app/agent/CompletionVerifier.kt, app/src/main/java/com/androidharness/app/agent/VerifyRepeat.kt, app/src/main/java/com/androidharness/app/agent/OutputLoopDetector.kt, app/src/main/java/com/androidharness/app/agent/OutcomeRecorder.kt, app/src/main/java/com/androidharness/app/agent/MissingFileNudge.kt, app/src/main/java/com/androidharness/app/automation/Housekeeping.kt]
docs: [repowiki/15-run-lifecycle-recovery-and-verification.md]
related: [tasks, guardrails, evaluation]
features:
  - 道具一式の python の subprocess.py に残る Termux の sh の場所を /system/bin/sh に直してから固める（実行用・確認用アプリの確認で os.popen・shell=True が FileNotFoundError で必ず不合格になっていた） | 実装済み | 01/02 LinuxEnvironment.TermuxPythonShell。端末確認待ち
  - 確認のコマンドが「No module named 'X'」で落ちたら、作業場所にある X.py の場所を不合格の文に添える（次の再開で置き場所を直せるように。判定は変えない。01/01 E-3e） | 実装済み | 01/01 CompletionVerifier.addMissingFileHints。端末確認待ち
  - 確認（verificationMethod）の読み取りは、値の型が違う（"text": 0・"line": "3" など）ときは文字や数に読み替えて読む（判定の中身は変えない。01/01 E-1h-4） | 実装済み | 01/01 CompletionVerifier.parse。端末確認待ち
  - 作業中に DB の行が大きすぎて読めない（CursorWindow）ときは、大きすぎる欄を切って 1 分後に続ける。止まりの理由には切った欄（表.欄）を先に、場所を後に書く（評価の集計で頭だけ残っても、どの表のどの欄かが分かるように） | 実装済み | 01/01 18:40 OversizedRowHealer・01/02 00:55 理由の順を入れ替え。端末確認待ち
  - 行を切る直しを通らずに、実行の中の読み込みで起きた CursorWindow が止まりの理由の文（印なし）で届いたときも、続ける前に全部の表の大きすぎる欄を切る（featureUsage dbRowHealLate で数える。以前は切らずに 1 分後に続けて同じ行で落ち、返す枠を使い切って失敗になっていた） | 実装済み | 01/02 22:40 E-1h-7 RunManager.healRawOversized・端末確認待ち
  - 判断待ちで止まった自動の作業は、答えが決まりにあるので見回りが決まりのとおり続けさせる（git の操作・指定の確認コマンド・時刻の門番。承認の仕組みは弱めない） | 実装済み | 01/01 Housekeeping。端末確認待ち
  - 見回りは止まった実行の再開に加え、長く休ませたモデルの試し直しも裏で回す（作業の実行を待たせない） | 実装済み | 12/31 Housekeeping.watchQuota
  - 完了の確認はプログラムで行い、命令は確認用アプリで実行する | 検証済み | outcome_events に記録
  - 確認の内容が実行中に書き換えられたら合格にしない | 実装済み | 書き換えの検出（tampered）
  - 作業のモデルが確認の見るファイルを作らずに終えようとしたら、確認の前に 1 回だけ作らせる（判定は変えない・子の作業を待つときは促さない）。12/28 22:32 から、確認の命令が作業場所の一番上で直接動かすファイル（python3 x.py・unittest tests/test_x.py・unittest tests.test_x・pytest tests/x.py。cd を含む命令は見ない）も対象。12/29 10:32 から、ファイルはあっても、命令の試験が一番上の行で読み込む名前が読み込める場所（unittest・pytest は作業場所の一番上、どれもファイルのフォルダ）に無く、同じ名前の .py が別の場所にあれば、読み込み方か場所を直すよう 1 回だけ促す（よく使う標準の名前は除く） | 実装済み | 12/28 12:32・22:32・12/29 10:32・featureUsage の verifyMissingNudged・verifyMissingNudgedCmd・verifyImportNudged・端末確認待ち 12/29 14:32 から、確認の命令の「python3 -c "import x …"」の中の読み込みも見る（一番上に無く別の場所にあるモジュール。命令は変えず、一番上から読める場所に置くよう促す）。 12/29 16:32 から、確認の命令の出力に求める文字列（大文字・小文字・引用符も同じ）が、その作業の道具の結果に一度も出ないまま終えようとしたら、命令を自分で動かして確かめるよう 1 回だけ促す（featureUsage の verifyOutputNudged。判定は変えない）。
  - 1 作業の使用量の上限（150 万トークン）で中断し、30 分後に別のモデルで続ける（最大 2 回） | 実装済み | 12/22 に 6 時間待ちから変更
  - 返答の繰り返しを検出して止め、3 分後に別のモデルで再開 | 実装済み | OutputLoopDetector・ModelAvoid
  - 直らない不合格（確認の命令が環境で動かない・同じ不合格が 2 回）は打ち切る | 実装済み | VerifyRepeat
  - 止まった実行を見回りが見つけて再開する | 検証済み | Housekeeping.recoverStalls
  - 電池の一時停止で止めた作業は、後処理で「回復できない停止」の失敗にせず中断にして、あとで再開する | 実装済み | 12/28 20:32・端末確認待ち（retries.pauseReasons と失敗の理由で確かめる）
  - 作業中に記録の 1 行が 2MB を超えて読めない（CursorWindow）ときは、全部の表の大きすぎる欄を切り、失敗した場所と切った欄を中断の理由に残して 1 分後に続ける（「回復できない停止」で失敗にしない。OversizedRowHealer） | 実装済み | 01/01 18:40 E-1h・端末確認待ち
  - 何回目の実行で合格したか・打ち切りを数える（1 回の実行には同じ実行の中での直しを含む） | 実装済み | 12/27 attemptsToPass
  - 作業の後処理では、確認の命令を作業場所の鍵を取る前に走らせ、鍵の中では判定だけ行う（試験の間もほかの作業を始められる） | 実装済み | 12/28 verifyPreTime・finishGuardHold
  - 確認用アプリは確認の命令を 1 つずつ実行するので、頼んだときの順番待ちの数と 1 回の確かめの時間を分けて記録する | 実装済み | 12/31 verifyCmdQueue・verifyCmdTime・verifyCmdSolo
  - 完了の確認はファイルの確認を先に行い、どれかが不合格なら（またはコマンドが 1 つ不合格なら）残りのコマンドは確認用アプリへ頼まない（不合格は変わらない。頼まなかったコマンドには「前の確認が不合格のため実行していません」と出し、不合格の種類には数えない） | 実装済み | 12/31 07:40 verifyCmdSkipped・端末確認待ち
  - ファイルの有無だけで合格した作業のファイルが空・.json が読めない・コードが中身なしかを数える（判定は変えない） | 実装済み | 12/28 CheckFollowUp.shallow（フェーズ 13 確認の質）
  - 作るコードは 1 ファイル 400 行までに分け、先頭に役割を書く | 実装済み | 12/27 エージェントが探しやすい形（CODE_LAYOUT.md）
---
## 1 回の実行

```mermaid
sequenceDiagram
  participant W as 作業選び
  participant R as 実行の管理
  participant A as AI と道具のやりとり
  participant E as 実行用アプリ
  participant V as 確認用アプリ
  W->>R: 開始（作業・モデル）
  loop 終わるまで
    R->>A: AI に依頼
    A->>E: 命令の実行（ネットワークなし）
    E-->>A: 結果
  end
  A-->>R: 終わったと申告
  R->>V: 完了の確認（ファイル・命令）
  V-->>R: 合格 / 不合格
  alt 合格
    R->>R: 完了・経験を記録
  else 不合格
    R->>R: 理由を残して続ける／打ち切る
  end
```

完了の確認は、先にファイルの確認を判定側で行い、合格したときだけ命令を確認用アプリへ 1 つずつ頼みます。前の確認が不合格なら、残りの命令は頼みません（確認用アプリは 1 つずつしか確かめないので、列を短くするため）。

## 中断と再開

| きっかけ | 何をするか |
|---|---|
| 使用量の上限（1 作業 150 万トークン） | 30 分後に別のモデルで続ける。2 回まで |
| 返答の繰り返し | そのモデルを 24 時間避け、3 分後に再開 |
| 確認に不合格 | 理由を次の指示に入れて続ける。同じ不合格が 2 回なら打ち切り |
| 提供元の上限・障害 | 別のモデルへ切り替え。全部だめなら上限の監視がモデル探しをやり直す |
| 実行が止まった | 15 分ごとの見回りが見つけて再開 |
