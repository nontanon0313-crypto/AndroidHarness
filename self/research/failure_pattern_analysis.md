# 検証コマンド失敗パターンの収集と「次に試すべき修正」の傾向分析

役割: 過去の失敗ログから検証コマンドのエラー（FileNotFound・SyntaxError 等）の発生パターンを整理し、VERIFICATION_FAILED（同じ不合格の繰り返し）を防ぐための修正傾向と self/ 検証スクリプトの堅牢化方針をまとめた調査ノート。

作成: 2027-01-02（自律調査）。既存の `docs/error_pattern_analysis.md`（error_type 別の修正可否判定基準）と `docs/SELF_PATCH_FAILURES.md`（提案系障害 10 事例）は「判定基準・事例集」であり、本ファイルは「コマンドレベルの発生パターン → 次に見るべき修正」の対応表に焦点を置く（重複は参照で吸収）。

## 1. 調査の狙い

VERIFICATION_FAILED の最大の被害は「同じ不合格が繰り返されてループ検知で停止する」こと。
実例（self-diagnosis-selfdiag-01012040.md / -01020026.md）では、原因は作業コードではなく
**検証コマンドそのもの（記述・環境前提）** にあり、実装を作り直しても直らなかった。
したがって「コマンドが失敗したとき、次に試すべき修正」をエラー種別ごとに先回りして
特定できることが、同じ失敗のループを断つ唯一の手だてになる。

## 2. 調査対象（一次ソース）

| ソース | 内容 | 主な寄与 |
|--------|------|----------|
| `logs/patch_guard_verification_defect.md` | 検証コマンドの SyntaxError 記録 | パターン B の実例 |
| `self-diagnosis-selfdiag-01012040.md` | 検証側 FileNotFoundError（PATH shim 不在） | パターン A の実例・層の切り分け |
| `self-diagnosis-selfdiag-01020026.md` | 検証側 shell 起動失敗（Termux パス直書き） | パターン C の実例・誤診断記録 |
| `sample_failure_logs.jsonl`（12 件） | VERIFICATION_FAILED / EXCEPTION / API_ERROR / TASK_FAILED の分類済み記録 | パターン A・D・E・F の統計 |
| `self/reports/failure_patterns.json`（21 件） | 上記＋平文ログの集計 | 種別ごとの件数 |
| `failure_log.txt`（平文） | TIMEOUT / IO_ERROR / PARSE_ERROR | パターン F・ノイズ行の問題 |
| `logs/repair_2027-01-02.log` / `history.jsonl` | 実行ラッパの失敗記録（rc=127） | パターン G（shell=False 化） |
| `summary_6h.txt` | 直近 6h の中断理由 11 件 | 中断理由の分布 |
| 過去タスクの失敗記録（掲示板・システム側） | `python3 syntax_checker.py` 不合格、python3 -c クォート切れ、配置パス違い | パターン A・B・H の実例 |

## 3. エラー発生の発生パターン（8 パターン）

各パターンは「症状 → 証拠 → 発生条件 → 次に試すべき修正」の順で書く。

### パターン A: FileNotFoundError / command not found（コマンドやファイルが存在しない）

- **症状**: `FileNotFoundError`、`command not found`、rc=127。Python トレースバックの caret が
  コマンド呼び出し行を指す。
- **証拠**:
  - selfdiag-01012040: `subprocess.run(['propose_self_patch', ...])` が検証サンドボックスで必ず
    FileNotFoundError。`propose_self_patch` は実行側が自作した PATH shim で、検証側には
    `files/linux/bin/` 自体が存在しなかった。作業側では exit 0・`PR #69069`（logs/propose_self_patch_dryrun.log）。
  - 過去失敗: `python3 syntax_checker.py --help` が不合格。スクリプトは `self/scripts/` にあり、
    検証 cwd から相対パスでは見つからなかった。
  - sample_failure_logs.jsonl T-005: `FileNotFoundError: missing config.json`（loader.py:17）。
- **発生条件**: ① PATH shim・作業側の絶対パス・アプリ固有ディレクトリへの参照、② 検証 cwd と
  相対パスの不一致、③ 生成物の配置パスが完了条件の指定パスと違う。
- **次に試すべき修正**:
  1. 検証コマンドを**ワークスペース相対パス**に直す（`python3 self/scripts/syntax_checker.py`）。
  2. コマンドの存在確認を先に行う（`command -v foo`、`python3 -c "import os;print(os.path.exists(p))"`）。
  3. 同じ不合格 2 回目で実装のやり直しをせず「検証側にコマンドが存在するか」を疑う
     （自己診断両ファイルの共通結論）。command not found 系は再試行せず設計エラー扱い。
- **教訓**: 実行側での成功は検証の合格を保証しない（両サンドボックスの PATH・インストール済み
  コマンドは別物）。

### パターン B: SyntaxError（検証コマンド・埋め込みコードの記述ミス）

- **症状**: `SyntaxError: invalid syntax`、caret 1 行のみで原因が読めない。
- **証拠**:
  - logs/patch_guard_verification_defect.md: 完了判定コマンドが `from patch_guard is_safe`
    （`import` 欠落）で Python 側 SyntaxError。パッチでは如何にも復旧不能。正しい形
    （`from patch_guard import is_safe`）では出力 `False True` で実体的に合格していた。
  - 過去失敗の注意: `python3 -c` の 1 行クォート入れ子（`sys.path.insert(0,'self/tools')…`）で
    コマンドが途中で切れ VERIFICATION_FAILED。
- **発生条件**: ① 完了条件に書く python 式・import 文の手打ちミス、② -c の入れ子クォート、
  ③ `run_steps` への JSON 二重ネスト（selfdiag-01012040 補助要因）。
- **次に試すべき修正**:
  1. **実装ではなくコマンド文法を疑う**（同一失敗 2 回の対応として最優先）。
  2. 検証コードは `-c` の入れ子ではなく **.py ファイルに書いて実行**する。
  3. 完了条件に書く前に、単発の shell で 1 回通すことを確認する（SELF_PATCH_FAILURES 事例 1 の回避策）。
- **注意**: SyntaxError は「コマンドのバグ」であり対象コードのバグではない。実装側を直しても
  決して直らない＝同じ不合格の典型。

### パターン C: shell 起動失敗（Python ライブラリ内部の FileNotFoundError）

- **症状**: `os.popen` / `subprocess` 経由で Python トレースバック（caret 付き）が出るが、
  シェルコマンド自体は存在する。
- **証拠**: selfdiag-01020026: 検証側 Python の `subprocess.py` に Termux shell パスが
  ハードコード（`unix_shell = ('/data/data/com.termux/files/usr/bin/sh')`）され、
  `python3 -c "import os; print('PR' in os.popen('git branch').read())"` が必ず落ちた。
  作業側は同じコマンドで exit 0・`True`。原因を「検証側に git がない」と誤解釈して
  `git` shim をコミットする的外れな修正を行い、2 回目でループ検知に達した。
- **発生条件**: shell 起動系（popen/subprocess shell=True）を検証に使う＋環境ごとに
  shell パスの相違。
- **次に試すべき修正**:
  1. トレースバックの有無で層を切り分ける: 「コマンド不在（127, shell エラー）」と
     「shell 起動失敗（Python トレースバック）」は別の問題。
  2. 最小実験を先に: `python3 -c "print(1)"` → `python3 -c "import os; os.popen('echo hi')"`。
     通らなければコマンド作り直しではなく環境不一致として報告。
  3. 検証スクリプトは shell 非依存にする: `subprocess.run([...], shell=False)`、
     かつ shell を使う場合は `/bin/sh` → パス → `sh` の順フォールバック（実行側で
     subprocess.py を sed 修正した前例あり）。
- **教訓**: 同じ層の修正（この事例では git shim）を繰り返さない。層が特定できる前は修正コミットしない。

### パターン D: 出力不一致（コマンドは走るが期待文字列が出ない）

- **症状**: exit code は 0 ののに完了条件の文字列チェックに不合格（または逆）。
- **証拠**: sample_failure_logs.jsonl T-001: 期待 `OK`・実際 `NG`（verify.py）。
  掲示板の完了条件は「出力に `usage` / `SCAN_OK` / `regression_checked` を含む」型が多数。
  スクリプトがマーカーを stderr に出した場合や、`--help` 未対応だと即不合格。
- **発生条件**: ① マーカー出力先（stdout/stderr）違い、② 完了条件の期待値とスクリプトの
  実際の出力文言の乖離、③ 終了 code 0 なのに文字列がない。
- **次に試すべき修正**:
  1. スクリプト側: マーカーは **stdout へ・最後に 1 行**、終了 code 0 を保証、`--help` は
     argparse 標準で対応し `usage` を含める。
  2. 検証側: 文字列一致より **exit code 判定**を優先する（または両方チェック）。
  3. SELF_PATCH_FAILURES 事例 10: 検証スクリプトの出力に「不合格: 」等の判定語を含めない
     （判定側の切り分けで水増し集計の元）。表示は exit code と 1 行の OK/NG に留める。

### パターン E: ファイル不存在（file_exists チェック・入力ディレクトリ欠如）

- **症状**: `ファイル sample.txt が存在しません`、または集計スクリプトが
  `files_scanned: []` で 0 件。
- **証拠**:
  - sample_failure_logs.jsonl T-002（file_exists check）。
  - 過去の注意: 設計ドキュメントが `docs/verification_failure_analysis.md` に置かれ、
    検証が expectation の `self/research/failure_pattern_analysis.md` を見に行って
    「ファイルがありません」で初回失敗（本ファイルがまさにその対策の一例）。
  - self/reports/verification_aggregation.json: 入力 `self/verification_logs/runs` が
    存在せず 0 件処理（クラッシュはしない＝良好な実装例）。
- **発生条件**: 成果物を指定パス以外に置く、検証入力のディレクトリが存在しない。
- **次に試すべき修正**:
  1. 成果物は**完了条件が指定するパスに完全一致**で作成する（類似名・親ディレクトリ違いは誤）。
  2. 検証スクリプトは入力欠如を例外にせず **0 件として正常終了**する
     （analyze_verif_failures.py・aggregate_verification_results.py がこの方針）。
  3. 書き込み前に `os.makedirs(dirname, exist_ok=True)`。

### パターン F: タイムアウト

- **症状**: `コマンドの実行がタイムアウトしました`（exit_code -1）、平文ログでは
  `TIMEOUT connection reset` / `deadlock detected`。
- **証拠**: sample_failure_logs.jsonl T-003（`sleep 100`・timeout 30s）。failure_log.txt に
  TIMEOUT 4 件。summary_6h.txt では直近 6h の中断理由 11 件のうち最多がタイムアウト（3 件）。
- **発生条件**: 検証コマンドに待機・ネットワーク・大容量処理を含む、または基盤側の遅延。
- **次に試すべき修正**:
  1. 検証コマンドは**短時間・決定論的・オフライン**に設計する（sleep・ネットワーク・ビルドを含めず、
     結果はファイルや stdout で判定）。
  2. `deadlock detected` / `disk read failed` は致命（自動復旧不可、error_pattern_analysis.md §2.6）。
  3. タイムアウト後に同じコマンドを再実行しない（条件＝時間を変えない再実行は同じ失敗）。

### パターン G: 実行ラッパの扱い違い（shell=False による 127）

- **症状**: 本来はシェル組み立てコマンドのはずが `command not found: [Errno 2]
  No such file or directory: 'exit 3'` のように、**コマンド文字列全体が実行ファイル名と
  して扱われ** rc=127。
- **証拠**: logs/repair_2027-01-02.log attempt 2〜4 と history.jsonl 同一レコード:
  `'exit 3'`、`'ls /nonexistent-path-xyz'`、`bash -c '"'"'…'"'"'`（クォートカオタク）の
  3 件がすべてこの形。attempt 5 以降はシェル経由で正しく exit 3 / 7 を返している。
- **発生条件**: subprocess に shell=False で文字列を渡す、またはクォートの過剰な
  ネスト（`'"'"'…'"'"'`）でラッパが壊れる。
- **次に試すべき修正**:
  1. 検証実行は `subprocess.run(cmd, shell=True)` かリスト形式
     （`["bash", "-c", cmd]`）で、**文字列をそのまま実行ファイルにしない**。
  2. `bash -c` の二重クォートは避け、引数をリストで分ける（selfdiag-01012040 提案 4）。
  3. 失敗記録に完全な stderr と実行サンドボックス名を残す（両自己診断の共通提案）。

### パターン H: 状態汚染による冪等性崩れ（再実行で別の結果になる）

- **症状**: 1 回目は通る・2 回目に変化、または検証の副作用（一時ファイル・キャッシュ）が
  後続の検証・コピー処理を壊す。
- **証拠**:
  - 過去の失敗: 「超える・通常のファイルでない・一時のため写さなかったもの:
    .harness-scratch/, self/scripts/__pycache__/」— python3 実行が生んだ `__pycache__` が
    検証後のコピー処理を不合格にした。
  - self/tools/safe_executor.py の存在自体が対策（POLLUTABLE_ENV_KEYS: TMPDIR・PYTHONPATH・
    JAVA_TOOL_OPTIONS 等のリセット、STALE_FILE_HINTS: .tmp/.swp/.pyc、__pycache__ 検出）。
- **発生条件**: 検証コマンドが環境変数・カレントディレクトリ・バイトコードキャッシュに
  副作用を残す。
- **次に試すべき修正**:
  1. 検証実行前に状態をリセットまたはチェックする（safe_executor.py の mode=reset/check）。
  2. python 検証は `PYTHONDONTWRITEBYTECODE=1` を付け、`__pycache__` を検証対象外にする。
  3. 冪等性の検査自体をテストにする: `flaky_check` 系（.harness-scratch/flaky_cmdtest.json の
    同一コマンド 2 回実行→出力ハッシュ比較の試作済み）を定着させ、安定でない検証コマンドを
    完了条件に書かない。

## 4. 「コマンドが失敗したとき」の修正傾向一覧

| エラー信号 | 最初に疑う層 | 次に試す修正（優先順） | 再試行の可否 |
|------------|--------------|--------------------------|--------------|
| FileNotFoundError / rc=127 | 検証側環境・パス | ① ワークスペース相対パス化 ② 存在確認 ③ コマンド不在なら設計エラー扱い | 同じ条件では再実行しない |
| SyntaxError | 検証コマンドの記述 | ① import・クォートを直す ② -c を .py に置き換え ③ 単発 shell で下校 | 実装の作り直しはしない |
| Python トレースバック（popen/subprocess 内） | shell 起動・ライブラリ | ① 最小実験（print(1)→popen） ② shell=False 化 ③ shell パスフォールバック | 層が判明するまで修正コミットしない |
| 出力不一致 | 完了条件の期待値 | ① マーカーの出力先・文言を照合 ② exit code 判定へ変更 | 条件を変えて再実行可 |
| ファイル不存在 | 成果物の配置 | ① 指定パスに完全一致で配置 ② 入力は 0 件フォールバック | 作成して再実行可 |
| タイムアウト | コマンド設計 | ① 短縮・分割 ② sleep/ネットワーク除去 ③ 致命（deadlock 等）は人間判断へ | 同一条件再実行は禁止 |
| コマンド文字列が実行ファイル名扱い | ラッパの shell 設定 | ① shell=True / ["bash","-c",cmd] に修正 ② クォートの過剰なネスト解消 | 修正して再実行可 |
| 1 回目成功・2 回目失敗 | 副作用・環境汚染 | ① safe_executor でリセット ② PYTHONDONTWRITEBYTECODE=1 ③ flaky 判定で除外 | 安定化まで完了条件に書かない |

## 5. 「同じ不合格の繰り返し」が起きるメカニズムと防御

繰り返し（→ output_loop_aborted・ループ検知停止）に直結する経路は 3 つ:

1. **層違いの修正**: 環境不一致（パターン A・C）をコードのバグと誤認し、実装を
   作り直して同じ不合格を量産する（selfdiag-01020026 の git shim）。
   → 防御: 失敗 2 回目で「実装か検証コマンドか」を層判定の最小実験で切り替える。
2. **コマンド自身のバグの放置**: SyntaxError（パターン B）は対象コードをいくら直しても
   永不変。→ 防御: 完了条件のコマンドは登録前に単発実行で通す。
3. **条件を変えない再実行**: stderr を読まず同じコマンドを撃つだけ
   （SELF_PATCH_FAILURES 事例 4）。→ 防御: 再実行前に stderr 読みと「条件を変える根拠」を記録。

## 6. self/ 検証スクリプトの堅牢化への提言（実装候補）

1. **safe_executor.py（既存・試作）の強化**: rc=127 の「コマンド文字列全体が実行ファイル名」
   検出（パターン G）を事前警告に追加。実行後の環境差分レポート（--report）を完了条件の
   スクリプトでも推奨形にする。
2. **検証スクリプトの共通規約**（新規・既存両方）:
   - マーカー文字列を stdout 最終行に出し、exit code を 0/1 のみに絞る（パターン D）。
   - 入力が無くても例外にせず 0 件正常終了・"`no input`" 風 1 行出力（パターン E）。
   - `--self-test` を必ず持ち、完了条件は `--help` と `--self-test` の exit code に寄せる。
   - 副作用（キャッシュ・一時ファイル）は `.harness-scratch/` にだけ書き、
     `PYTHONDONTWRITEBYTECODE=1` 前提で書く（パターン H）。
3. **完了条件の書き方ルール**: ワークスペース相対パス・シェル組み立てなし・120 秒以内・
   判定語（「不合格: 」等）を出力に含めない（パターン A・F・H＋事例 10）。
4. **失敗記録の形式**: タイムスタンプ付き JSONL・stderr 全文・実行サンドボックス名・
   attempts を必ず残す（パターン A・C で caret のみから逆引きする成本を消す）。

## 7. 既存ドキュメントとの関係

- `docs/error_pattern_analysis.md`: error_type 別の修正可否（致命判定 4 条件）。本ファイルの
  パターン→修正傾向の対応表はそれを「検証コマンドの層別」に具体化したもの。
- `docs/SELF_PATCH_FAILURES.md`: 事例 1・2・3・10 がそれぞれパターン B・A・D に対応。
  本ファイルはパターン H（冪等性・状態汚染）を新規に切り出した。
- `logs/patch_guard_verification_defect.md`・自己診断 2 件: 一次記録。値は引用のみで再解釈しない。

## 8. 未解決・限界

- `self/verification_logs/runs` の実測データが無く（verification_aggregation.json は 0 件）、
  集計は sample_failure_logs.jsonl（12 件）＋自己診断記録ベース。実ログが溜まり次第、
  パターン分布の実測差し替えが必要。
- パターン G は repair_2027-01-02.log のデモ記録（attempt 2〜4）が唯一の実測。
  ラッパ本体のコード箇所は未確定。
- `logs/repair_2026-11-01.gz` は中身が "old log" 1 行のみで分析対象外。
