# 失敗の合図と取る手順の対応表（FAILURE_KIND_MAP）

役割: 失敗で出る合図ごとに「最初に確認する場所・よくある原因・次に取る手順」を一行ずつ並べた引き継ぎ表。合図の正式名は `self/app/.../agent/RunManager.kt` の ErrorClass と `self/docs/autonomy/FAILURE_CAUSES.md`（原因の登録簿）で確定する。

## 1. 対応表

| 合図 | 最初に確認する場所 | よくある原因 | 次に取る手順 |
|---|---|---|---|
| MIDRUN_CHECK_FAIL | 失敗記録の errorClasses と、作業中に自分で走らせたコマンドの stderr（`SelfModel.kt` の failedCheckDuringRun が記録） | 作業の途中で自分で動かせた自己チェックコマンドの失敗（終わりの検証失敗と別枠。確認用アプリ側の失敗 VERIFY_INFRA は除外して数える） | 同じコマンドの再実行はせず、stderr を読んで「条件を変えた根拠」を 1 文書いてから再試行。同じ不合格が 2 回続いたら実装ではなく検証側（コマンドの存在・パス・文法）を疑う（`self/docs/retry_strategies_analysis.md` §2） |
| TASK_FAILED | `outcome.failReasons` の TASK_FAILED|… の縦棒より後ろの止め文（RunManager の recordTaskFailure） | tool_call_signature_repeat・output_loop 系・通信の誤り（stream was reset・DNS・token limit・電池停止）・「予期しない失敗」など、最後の中断の文が種類分けのどれにも当たらないものが多い | 止め文を FAILURE_CAUSES.md の「見分け方」に当てはめて原因と対策を確認。無ければ新しい種類として原因を記録・登録する。通信系は待って再開、繰り返し系は新しいチャットで別モデルに切り替えて再開 |
| OUTPUT_LOOP | `error_records` の OUTPUT_LOOP 行（ループで止めた理由と流れの形: 返答数・ツール呼び出し数・ターン数・最多行。LoopStopSummary のどの判定で止めたかも残る） | 同じ出力・同じコマンドの繰り返しを検知。特定のモデルが同じ出力を繰り返す癖と、道具の誤った案内（例: grep の時間切れを「正規表現の暴走」と出していた）で空回りした分 | 同じ出力の再発行を止め、視点を転じた別アプローチ（別コマンド・別ファイル・別検証手段）に切り替える。再発しやすいモデルは FAILURE_CAUSES の「output_loop_aborted」行のとおり後回し。タスクは 1 ファイル 400 行以下に分けて再設計 |
| 検証失敗（VERIFICATION_FAILED） | 完了確認の不合格文（`不合格: ` のあとの行）と、確認の見るパス・コマンドの書き方 | ① 作るはずのファイルが無い（確認が見る場所と別の場所・別の名前に作った）② 出力に期待した文字列が出ない ③ 確認側環境の差（確認用アプリの準備の失敗・実行用アプリの場所の直書き・この環境では動かないコマンド） | まず不合格文の「ファイルがありません／出力に…を含みません／コマンドが失敗」を FAILURE_CAUSES.md の該当行に当てる。作業のせいでない確認側環境の失敗（確認用アプリの準備の失敗等）は作業の責任にせず確認側を直す。同じ不合格が 2 回続いたら打ち切り・報告 |
| 再開3回（予期しない失敗） | `outcome.failReasons` の「予期しない失敗」行と、打ち切り文の末尾に付いた「最後の止まり方」（FAILURE_CAUSES の「予期しない失敗」行） | 再開の回数は完了でしか 0 に戻らないため、確認の不合格・返答の繰り返しなどの止まりが 3 回の枠を使い切る。「予期しない失敗」は最後の中断の文が種類分けのどれにも当たらないときの名前で、実際の止まり方ではない（多くは確認の不合格のあと） | 打ち切りに付いた「最後の止まり方」を読み、上の行（検証失敗・OUTPUT_LOOP・TASK_FAILED）の対応手順へ戻る。最後の止め文がFAILURE_CAUSES のどれにも当たらなければ、中断の理由の頭 40 字で原因を決めて登録簿に足す |

## 2. 共通の取り方（合図を問わず）

1. 同じコマンド・同じ条件での再実行はしない（再試行回数の上限は 2。詳細は `RETRY_POLICY.md`）。
2. 再試行前に必ず stderr / details を読み、「条件を変えた根拠」を 1 文書く。
3. 同じ不合格が 2 回続いたら検証側を疑い、それでも説明できなければ致命化して報告し、利用者の判断を仰ぐ。
4. 原因・対策・状態は `FAILURE_CAUSES.md` に 1 行で登録する（ここに無い理由が記録に出たら新しい種類）。
5. 直す手順は `SELF_MODIFY_GUIDE.md`（手順1: 読む → 手順2: 直す → 手順3: 出す）に従う。

## 3. 確かめ方

この表に並んでいる合図の文字列を grep で確かめる:

```bash
grep -c "MIDRUN_CHECK_FAIL\|TASK_FAILED\|OUTPUT_LOOP\|検証失敗\|再開3回" self/docs/autonomy/FAILURE_KIND_MAP.md
```

各行が 1 回以上出れば合格（5 合図すべてが表に並んでいる）。

## 4. 材料（出典）

- 合図の定義: `self/app/src/main/java/com/androidharness/app/agent/RunManager.kt`（ErrorClass の記録）・`self/app/src/main/java/com/androidharness/app/automation/SelfModel.kt`（MIDRUN_CHECK_FAIL の区別）
- 原因と対策の登録簿: `self/docs/autonomy/FAILURE_CAUSES.md`
- 再試行戦略（MIDRUN_CHECK_FAIL と検証失敗の区別・2 回打ち切り）: `self/docs/retry_strategies_analysis.md`
- 打ち切りの基準: `self/docs/autonomy/RETRY_POLICY.md`
- 直す手順: `self/docs/autonomy/SELF_MODIFY_GUIDE.md`
