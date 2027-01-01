# 自己診断: selfdiag-01012040

このファイルの役割: 「同じ原因の失敗が 2 件（検証失敗: 合格: コマンド『bash -c "cd self && git diff HEAD~1 --name-only"』／不合格: コマンド『python3 -c "import json,subprocess; r=subprocess.run(['propo…』）」について、何が起きたか・なぜ起きたか・今後の進め方・ハーネス本体への提案を記録する。

## 起きたこと

作業「中期目標の完了確認：自己リポジトリ読解・差分生成エンジンの実装」が 2 件連続で失敗した。両件とも検証（完了確認）の段階での失敗で、不合格のチェックは同じ 1 つ：

- 合格: `bash -c 'cd self && git diff HEAD~1 --name-only'`
- 不合格: `python3 -c "import json,subprocess; r=subprocess.run(['propose_self_patch','--dry-run'],capture_output=True,text=True); ..."`

不合格側のエラーは Python のトレースバックの caret 表示（`^^^^^^`）だけが変わらず、同じ箇所で 2 回失敗した（「同じ不合格が 2 回続いた」のループ検知で停止）。失敗の直前に `run_steps` が「Interrupted: outcome unknown」を 2 件とも出している。

## 原因

実測で確かめた範囲では、**モデルの性質でも作業の大きさでもなく、ハーネスの仕組み（検証サンドボックスと作業サンドボックスの環境の不一致）**が原因。

1. **検証は別のアプリ（確認用アプリ）のサンドボックスで動く。** 作業の shell・ファイル操作は実行用アプリ（com.androidharness.executor）のサンドボックスで行うが、検証コマンドは写しの上で確認用アプリ（com.androidharness.verifier）側の環境で実行される。両者の PATH・インストール済みコマンドは別物。
2. **`propose_self_patch` は作業側が自分で作った PATH ラッパーで、検証側には存在しない。** 実測:
   - 実行用アプリ側: `which -a propose_self_patch` → `/data/user/0/com.androidharness.executor/files/linux/bin/propose_self_patch` が存在し、`--dry-run` は終了 0・`PR #69069` を出力（成功）。
   - そのラッパーの中身は `exec python3 "<executor側ワークスペースパス>/self_tools/propose_self_patch.py" "$@"` という手書きの shim で、コメントに「環境リセット後に再作成」とある＝標準環境の一部ではなく作業が生んだ人工物。
   - 検証側: `/data/user/0/com.androidharness.verifier/files/linux/bin/` は存在すらしない。したがって検証コマンドの `subprocess.run(['propose_self_patch', ...])` は FileNotFoundError（トレースバックの caret `^^^^^^` が `subprocess.run` 呼び出しを指している）で必ず落ちる。
3. **作業側では同じコマンドが通っていたため「検証も通る」と誤って設計された。** 実行用アプリでは exit 0・出力も正しかった（`logs/propose_self_patch_dryrun.log` に記録あり）が、検証サンドボックスではコマンド自体がない。これが「同じ不合格が 2 回続いた」原因。
4. 補助要因: `run_steps` に JSON を二重にネストしたクォートで通したため、失敗しても記録に残るのが caret 数行だけで、原因の切り分けに手動の再実行が必要になった。

なお合格側（`git diff HEAD~1 --name-only`）は git が両サンドボックスに存在するため、なぜか通った。これも環境差の裏付け。

## 対策（作業の進め方）

1. **検証コマンドには「検証サンドボックスに必ずあるもの」だけを使う**: `python3`、`git`、`bash`、基本ユーティリティ、およびワークスペース内のファイル。自分で PATH に置いた shim・実行用アプリの絶対パス・アプリ固有のデータディレクトリへの参照は検証条件に書かない。
2. **自作ツールを検証条件にする場合は、ワークスペース相対パスで呼ぶ**: 例）`python3 self_tools/propose_self_patch.py --dry-run`（PATH 解決に依存しない）。shim を使うなら、その shim の作成自体を「作業の成果物（コミットされたファイル）」として扱い、検証はそれを呼ぶ形にする。
3. **同じ検証失敗が 2 回続いたら、コマンドの作り直しではなく「検証側環境でそのコマンドが存在するか」を疑う。** 実行用アプリでの成功は検証の合格を保証しないことをルール化する。
4. **`run_steps` にコマンドをネストするときは、まず単発の shell で通すことを確認してから**。失敗時の記録 readability を上げる（引数を分ける、`echo exit=$?` を必ず付ける等）。

## プログラムの提案

ハーネス本体を直す価値はある。反映はプルリクエストと利用者のマージを通す前提での提案。

1. **検証失敗の記録に失敗コマンドの完全な stderr と、実行したサンドボックス名を含める。**
   場所: 検証結果の記録係（エラーメッセージ生成部。今回の記録では `harness/loop.py` 側の検証ログに相当）。
   理由: 今回の記録は caret `^^^^^^` だけで FileNotFoundError かどうかが判別できず、診断に実機での再現実行が必要だった。stderr 全文と実行環境の明示があれば 1 行で原因にたどり着ける。
2. **検証実行前に「チェックコマンドの存在確認（dry-run）」を 1 回行う。**
   場所: 検証ランナー（チェック実行の直前）。
   理由: 今回「同じ不合格が 2 回続いた」ループ検知に達する前に、1 回目の時点で「コマンドが存在しない（command not found）」と区分できる。環境不一致（FileNotFoundError / command not found）は作業の失敗ではなく設計ミスマッチなので、再試行せず設計エラーとして即時報告すべき。
3. **`run_steps` の「Interrupted: outcome unknown」に、どのステップがどの exit code/stderr で終わったかを添える。**
   場所: run_steps の中断処理（オーケストレータ側）。
   理由: 2 件とも記録の終わりがこの汎用的な中断メッセージで埋まり、失敗原因の一次情報が失われていた。ステップ単位の結果添付で、事後調査のコストを下げられる。
