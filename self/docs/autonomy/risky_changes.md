# 壊れやすい変更（高影響箇所）— 注意点記録

役割: 他の多くの場所で使われている関数・変数・モジュールを洗い出し、修正時の注意点を記録する。
作成日: 2027-01-02。スキャン方法と確信度は末尾に記載。

注意: この記録は「ファイル名が同じ／同名のシンボルが複数コピーされている／同名定数が暗黙規約として再定義されている」という構造上のリスクを列挙したもので、実行時の依存グラフ解析ツール（self/impact_scan.py）の出力は過大評価が多い（後述）ため、下記は厳密な同名・重複の証拠と併記する。

## 凡例
- ✅ 実測済み（複数ファイルに同名定義／同名定数の出現を実際に確認）
- ⚠ ヒューリスティック（名前ベースの走査。過大評価の可能性あり）

---

## 1. workspace 直下の `ast.py` が標準 `ast` をシャドウする

- **種別**: モジュールシャドウ（最優先の壊れやすい変更）
- **どこに**: ワークスペース直下 `ast.py`（← `import ast` を素直に使うとこれが読まれる）
- **影響**: `from ast import parse` が workspace 側の実験スクリプトを読み込んで壊れる／意図しない挙動。`self/impact_scan.py` が `_is_stdlib_ast()` + 標準ライブラリの絶対パスから読み直す設計になっているのはこのため
- **注意点**
  - 新規スクリプトは素の `import ast` を workspace 直下で呼ばない
  - workspace 直下の `ast.py` を直す／移す／削除する変更は、`self/impact_scan.py` の `_load_ast_module()` のフォールバックロジックを含め、`self/impact_scan.py` / `scripts/hint_scan.py` / `docs/rsi/ast_analysis_guide.md` などの緩和策も同じタイミングで検証する
  - 対処は「シムを動かす」のではなく「シムを読ませない」方式に統一すること（既存パターン）

## 2. `run_git` 系の多重実装（5 箇所）

- **種別**: 同名関数・同名の環境変数が複数ファイルに再実装されている
- **どこに**:
  - `self/git_tools.py` — `run_git()`（`SAFE_GIT_ENV`, `GitResult`, `DEFAULT_TIMEOUT_SECONDS=60`）
  - `git_snapshot_script.py` — `run_git()`（`DEFAULT_SNAPSHOT_DIR` とセット）
  - `self/rollback_check.py` — `run_git()`
  - `utils/git_ops.py` — `run_git()`（シグネチャは `*args` → `str` 戻り値。上記と異なる）
  - `git_snapshot.py` — `run_git()`（同前系）
- ✅ 実測: `grep` で同名 `run_git` が 5 ファイルに定義、`DEFAULT_SNAPSHOT_DIR` は 2 ファイル、`root` 系定数は 30+ ファイルに再定義
- **注意点**
  - `self/git_tools.py` は戻り値が `GitResult`（辞書・オブジェクト）。`utils/git_ops.py` は `str` を返す。同名でも契約が異なるので、修正は 5 箇所それぞれに伝播させないと片方だけ動かさない状態が起きる
  - `git_snapshot_script.py` / `git_snapshot.py` は `DEFAULT_SNAPSHOT_DIR` と `run_git()` をセットで使う。一方だけ直すとスナップショットと差分取得が食い違う
  - `self/git_tools.py` を直すときは、`self/impact_scan.py` の `--self-test` と `git_snapshot_script.py --help` の両方を実行する

## 3. 重複シム・同名再実装の定番コピー

- **種別**: 意図的なコピー（シムまたは同一ロジックの再実装）
- ✅ 実測（同名ファイル・同名シンボル）
  - `loop_detector.py`（ルート）→ `self/loop_detector.py` を読み込むシム／`self/monitoring/loop_detector.py` は `REPEAT_THRESHOLD`, `normalize_line`, `read_input` を再定義
  - `summary_last6h.py`（ルート）と `scripts/summary_last6h.py`, `tools/gen_interrupt_summary_6h.py`, `scripts/interrupt_summary_6h_lite.py` — `parse_time`, `parse_line`, `normalize_reason`, `HOURS`, `FAIL_STATUSES` 等が 3〜4 系統
  - `runner.py`（`test/runner.py`, `self/test/runner.py`）
  - `rollback_check.py` — `self/rollback_check.py`（シンボルスキャン）と `tools/rollback_check.py`（バックアップ/適用）は**役割が違う**が同名
  - `diff_preview.py` — `self/diff_preview.py`（実体）と `self/diff_previewer.py`（import シム）
  - `log_token_usage.py` — `log_token_usage.py` と `scripts/log_token_usage.py`
  - `sample_typed.py` — `self/sample_typed.py` と `mock_self/sample_typed.py`
  - `runner.py` / `sample_typed.py` / `sample_untyped.py` — mock/ と self/ の双子
- **注意点**
  - 同名ファイルを見つけたら、先に「意図的なコピーか事故か」を確認する。誤って片方だけ修正すると他方が古い挙動を維持する
  - `loop_detector.py` 系の `REPEAT_THRESHOLD` は 3（self/loop_detector.py）と monitoring 側で同値になっているかを**未検証**（スキャンは実測しない）。変更は両側同時に

## 4. 暗黙の `ROOT` 定数規約（約 30 のファイルに再定義）

- **種別**: 暗黙の共通定数
- **どこに**: `ROOT = <script の親>` のような定義は 30+ の .py（主に `tests/` と `self/scripts/`, `self_tools/`, `test/`, `self/` の各補助スクリプト）
- ✅ 実測: `grep`/スキャンで `ROOT:` 30+ ファイルに定義
- **注意点**
  - どれかの `ROOT` を変えると、検証コマンドの実行先・出力先・スナップショットパスが食い違う
  - `self/impact_scan.py --root` はあえて明示的に渡している。スクリプト側は既定の cwd 依存なので、実行時に cwd がズレないことを確認する

## 5. 中核パイプライン（`run_self_patch_pipeline.py`）とその周辺

- **種別**: パイプライン（複数段が連動）
- **どこに**: `run_self_patch_pipeline.py`（315 行）— `safety check`(self/tools/patch_guard.py) を `sys.path.insert` で動的に import して呼び出す構造
- **注意点**
  - `sys.path.insert(0, ...)` による動的 import は `self/tools/patch_guard.py` を直した時刻とズレやすい。変更後は必ず `python3 run_self_patch_pipeline.py` の実実行を行う
  - `self/impact_scan.py` から 207 ファイルが"影響を受けそう"と判定されるのは名前一致のヒューリスティック（後述）であり、実際の影響は大幅に小さい。ただし確実に壊れるのは**実際に import している 3〜4 ファイル**（例: `self/diff_preview.py` は実際に 3 ファイルから import される）

## 6. self/impact_scan.py そのもの（207 件の「影響」は過大評価）

- **種別**: 解析ツールの過大評価
- **どこに**: `self/impact_scan.py` は `used`（名前一致）で逆辺を辿るため、`rel`, `parts`, `new` 等の一般語が多数ファイルで「参照」として拾われ、`self/impact_scan.py` を変更しただけで 207 ファイルが「影響を受けます」と報告される
- **注意点**
  - "影響を受けるファイル"の数は正確な依存ではなく過大評価。実際の依存は from-import 解決（`self/diff_preview.py` の実 import 先は 3 ファイル）で絞り込むこと
  - 現状の 207 件は"触るときは手動で 3〜5 件を確認する"という教訓を示す

## 7. 実際に cross-file で使われているライブラリ級シンボル

- **種別**: 実 import される 1 箇所から多数が消費する関数・定数
- ✅ 実測（import 解決で絞った結果）:
  - `self/diff_preview.py` — `DEMO_DIFF`, `check_hunk_applies`, `diff_two_files`, `format_diff_preview`, `parse_hunks`, `preview`, `print_diff_preview` → 消費ファイル: `self/diff_previewer.py`, `self/tools/diff_preview.py`, `tests/test_diff_preview.py`（3 ファイル）
  - `self/impact_scan.py` — `scan_tree`, `parse_file`, `report`, `self_test` → 主にテスト／自身のスキャン
  - `self/git_tools.py` — `run_git`, `get_diff`, `diff_summary`, `has_changes` → 4 ファイル以上（`git_snapshot_script.py`, `self/rollback_check.py`, `utils/git_ops.py` 周辺）
- **注意点**
  - `self/diff_preview.py` の `DEMO_DIFF` は実際に消費しているのでテストも更新が必要

## 8. 大型ファイル（800 行超は ⚠ に分割）

- ✅ 実測: `self/scripts/anomalies.py` 1089 行、`self/impact_scan.py` 399 行、`git_snapshot_script.py` 367 行、`self/validate_result.py` 353 行、`file_selector_base.py` 349 行、`sandbox_manager.py` 346 行、`self/tools/safe_executor.py` 330 行、`success_log_aggregator.py` 328 行、`run_self_patch_pipeline.py` 315 行、`self/scripts/build_wiki.py` 306 行
- `docs/CODEMAP.md` に `⚠` 付きで 30 ファイルが列記されている（861 ファイル中 800 行超）

## 9. 不安定な状態（git status）

- ✅ 実測: `M self/impact_scan.py`（未コミット）、`?? .harness-probe/`, `?? .harness-scratch/`, `?? __pycache__/`, `?? analysis/`, `?? analyze_verif_failures.py`, `?? ast.py` … 多数（前回スキャンで 230 件超）
- **注意点**: 作業ツリーは大きく汚れている。修正前に `python3 self/impact_scan.py --self-test` と `python3 self/git_tools.py --summary` で現在状態を確認する

---

## 修正時の推奨チェックリスト

1. `self/impact_scan.py --self-test` でスキャンツールが正常動作することを確認する
2. 変更対象ファイルが上記 1〜7 のいずれかに当てはまるか確認する
3. 同名再実装（`run_git` 系、`summary_last6h` 系、`runner.py` 系）は**両側を同時に**直す
4. `ROOT` 定数を触る変更は、`tests/` の全テストを再実行する
5. `git_snapshot_script.py` / `git_snapshot.py` / `self/git_tools.py` / `utils/git_ops.py` の 4 ファイルは同期させる
6. 修正後に `python3 -c "import self.git_tools; print('ok')"` と `python3 self/impact_scan.py --self-test` を実行する

## スキャン方法（再現）

- `.harness-scratch/risky_scan3.py`（同名定義/衝突のスキャン）、`.harness-scratch/risky_scan4.py`（import 解決による絞り込み）— 実行: `python3 .harness-scratch/risky_scan3.py` と `python3 .harness-scratch/risky_scan4.py`
- ヒューリスティックの限界: 同名定義は意図的コピーと事故の混在を区別できず、`ROOT` 系の 30+ 件は同名定数の再定義を集約したみかけの数値
- 確信度: 実 import されたシンボル（例: `self/diff_preview.py` の関数群）は ✅ 高、`run_git` 系 5 ファイルは ✅ 高、`ROOT` 系 30+ は ✅ 高（定義の同名は実測済み）、`loop_detector` 系の REPEAT_THRESHOLD は「同値は未検証」
