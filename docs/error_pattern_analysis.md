# エラーログの典型的パターン分類と「修正可能／致命的」判断基準

役割: 過去の失敗ログ（MIDRUN_CHECK_FAIL・VERIFICATION_FAILED・EXCEPTION 等）を整理し、自己修正時に error_type・details から「自動で修正可能か」「致命（人間判断が必要）か」を判定する基準を定めた参照資料。

## 1. 対象ログと出典

| 出典 | 内容 | 件数 |
|------|------|------|
| `sample_failure_logs.jsonl` | error_type / message / details 付きの失敗記録 | 12 |
| `failure_log.txt` | タイムスタンプ＋TYPE＋メッセージの平文ログ | 9 |
| `docs/SELF_PATCH_FAILURES.md` | 自己パッチ提案系の障害事例 10 件 | 10 |

ログを横断すると、失敗は **6 系統**に整理できる:

1. `VERIFICATION_FAILED` — 検証コマンドの出力・ファイル存在・タイムアウトによる不合格
2. `EXCEPTION` — Python 例外（ZeroDivisionError / FileNotFoundError / KeyError 等）
3. `API_ERROR` — プロバイダ側（HTTP 429 / 500 / 接続リセット）
4. `TASK_FAILED` — 完了条件未達・検証仕様なし・output_loop_aborted
5. `MIDRUN_CHECK_FAIL` — 実行中の中間チェック（変数 assert・import・境界値）の失敗 ※過去メモリに分類実績あり（`self/midrun_check_analyzer.py` 系）
6. `TIMEOUT` / `IO_ERROR` — 環境・基盤側の停止（平文ログ由来）

## 2. 分類基準（error_type 別の第一次分類）

判定は **error_type → details の中身** の 2 段階で行う。

### 2.1 VERIFICATION_FAILED

| サブパターン | 判定手がかり（details） | 修正可能性 | 根拠 |
|--------------|--------------------------|------------|------|
| 出力不一致（expected あり） | `command` + `expected` + `actual` | **修正可能**（条件を変えて再実行） | 実装側が wrong なら直せる。ただし同じ不合格が 2 回続いたら「検証側環境」を疑う（SELF_PATCH_FAILURES 事例 4・ルール 5） |
| ファイル不存在（file_exists） | `path` + `check` | **修正可能** | 作成漏れ。パス違い（作業／検証サンドボックス）も要確認（事例 2） |
| 検証コマンドのタイムアウト | `timeout_seconds` + exit_code -1 | **要判断** | `sleep 100` のような設計ミスなら修正可能。実処理が遅いだけなら分割・非同期化が必要 |

**致命的化の条件**: 同じコマンド・同じ条件での再実行が 1 回でも行われている（＝条件を変える根拠がない）場合は致命扱い。stderr を読まず再実行しない（共通ルール 1）。

### 2.2 EXCEPTION

| サブパターン | 修正可能性 | 備考 |
|--------------|------------|------|
| ZeroDivisionError 等の算術・論理例外 | **修正可能** | traceback_file / line が特定できるなら対象行を直せる |
| FileNotFoundError（設定ファイル等） | **修正可能** | 作成かパス修正で回復。ただし検証サンドボックスに存在しないコマンド／ファイルの場合は**設計エラー**であり致命（事例 2・3） |
| KeyError（スキーマ不整合） | **修正可能** | 例: protocol.py の `memory_used`。呼び出し側とスキーマ側を揃える |
| SyntaxError（パッチ生成コード内） | **パッチでは復旧不能→致命** | SELF_PATCH_FAILURES 事例 1。文法エラーを含むパッチは自動では直せず、生成側の修正が必要 |
| ModuleNotFoundError / ImportError | **修正可能** | インポート文の修正で回復（事例 1 の `from patch_guard is_safe` 型） |

**致命的化の条件**: 例外が発生したファイルが「検証サンドボックスに存在しない自作ラッパー」を指している場合、再試行しても回復しないため致命。

### 2.3 API_ERROR

| サブパターン | details 手がかり | 判定 |
|--------------|------------------|------|
| HTTP 429（レート制限） | `retry_after_seconds` あり | **一時的・自動再試行可**。retry_after 後に再実行 |
| HTTP 500（上流障害） | `retry_after_seconds: null` | **ブランク待機のみ**。即時再試行は禁止。3 回続いたら致命化 |
| 接続リセット | `status_code: null` | **ネットワーク側**。1 回再試行してだめなら致命（基盤側の問題として切り分け、事例 9） |

API_ERROR は**作業内容の誤りではない**ため、自己修正の対象にしない。タスク全体を「基盤待ち」として記録する。

### 2.4 TASK_FAILED

| サブパターン | メッセージ手がかり | 判定 |
|--------------|--------------------|------|
| 完了条件未達（attempts > 0） | `phase` + `attempts` + `last_error` | **修正可能**（last_error を再分類して対処）。attempts が上限（例: 3）に達したら致命 |
| 検証仕様なし | `attempts: 1`, `last_error: null` | **致命（設計欠陥）**。仕様を作るのは人間判断。自動修正しない |
| output_loop_aborted | `last_error: "OUTPUT_LOOP"` | **致命（検知による停止）**。同一出力のループは仕様上やり直せない。視点を転じた別アプローチが必要で、那是非自律的修正 |

### 2.5 MIDRUN_CHECK_FAIL

過去の実績（メモリ）に基づく中間チェックの 4 分類。優先順位: **import欠落 > 境界off-by-one > 変数assert誤り > その他**。

| サブパターン | 判定 | 修正可能性 |
|--------------|------|------------|
| import 欠落 | 正規表現が `import` 文の不在を検出 | **修正可能**（最優先で自動修正） |
| 境界 off-by-one | インデックス／比較演算子の境界不一致 | **修正可能**（期待値との差分が 1 の倍数なら自動） |
| 変数 assert 誤り | 代入後の変数名・値の不一致 | **修正可能**（変数名の誤変換は自動、ロジック違いは要確認） |
| その他 | 上記以外 | **要判断**。未分類が多発する場合は判定正規表現が甘い（過去教訓）。ログを先に確認して条件を直す |

### 2.6 TIMEOUT / IO_ERROR（平文ログ由来）

| パターン | 判定 |
|----------|------|
| `deadlock detected` | **致命**。デッドロックは自動復旧できない |
| `connection reset` / `upstream slow` | **一時的**。API_ERROR と同扱いで待機・再試行 |
| `disk read failed` | **致命**。IO 障害は基盤側 |
| タイムスタンプのない行（`garbage line`） | **記録破損**。集計から除外し、ログ形式の欠陥として別途報告 |

## 3. 自己修正の判断フロー

```
error_type を読む
 ├─ API_ERROR / TIMEOUT(一時) → 待機して再試行（自己修正しない）
 ├─ EXCEPTION(SyntaxError) / TASK_FAILED(検証仕様なし・OUTPUT_LOOP) → 致命。人間判断へ
 ├─ VERIFICATION_FAILED / EXCEPTION(通常) / MIDRUN_CHECK_FAIL(import等)
 │    ├─ stderr・details を読み、原因を特定できる → 条件を変えて修正・再実行
 │    ├─ 同じ不合格が 2 回目 → 「検証側環境・コマンドの存在・出力の切り分け」を疑う
 │    └─ 原因不明 → 致命化（闇打ち・再実行しない）
 └─ attempts が上限に到達 → 致命化
```

**共通の致命判定（4 条件）**:
1. 同じコマンド・同じ条件での再試行で 2 回連続失敗（＝条件を変えた根拠がない）
2. 失敗原因が「検証サンドボックスに存在しないコマンド／パス」（command not found 系）
3. 打ち切り理由が分類できない（「その他」・0 トークン中断）
4. attempts が上限に達している

**共通の修正可能判定（3 条件・すべて満たす）**:
1. 失敗原因が stderr / details / traceback から特定できる
2. 修正が「条件を変える」（コマンド変更・パス修正・入力行の修正）で済む
3. 対象が自前のコード・ワークスペース内ファイルである（プロバイダ・基盤・検証器ではない）

## 4. ログ形式の要件（今後の記録用）

自己修正を自動化するために、失敗記録は最低限これを含める:

- `error_type`（上記 6 系統のいずれか）
- `details.command` / `details.expected` / `details.actual`（検証系）
- `details.traceback_file` / `traceback_line`（例外系）
- `details.retry_after_seconds` / `status_code`（API 系）
- `attempts` と `last_error`（タスク系）
- タイムスタンプ付き 1 行 1 レコード（JSONL 推奨。平文ログは `garbage line` 集計エラーの元）

## 5. 未解決・要検討

- MIDRUN_CHECK_FAIL の実データが本ワークスペースのログに無く、分類は過去メモリ（midrun_check_analyzer）ベース。実ログが溜まり次第、正規表現の実測検証が必要。
- 「致命」判定の 4 条件のうち 3（理由不明中断）は、CircuitCause の「その他」に原文を残す仕様に依存する（SELF_PATCH_FAILURES 事例 9）。
- output_loop_aborted の回避は「視点を転じる」しかなく、自動では解けない。タスク設計時に分割（1 ファイル 400 行以下）で回避する前提。
