---
id: parts
title: 道具と説明書の一覧
category: 仕様
order: 2
files: []
docs: []
features:
---
# 道具と説明書の一覧

## このページで分かること

ハーネスが作ったプログラム（道具）・説明書・設定が、目的ごとにどんな役割の部品でできているかをまとめたものです。一つ一つのファイルは各目的の「ファイルの一覧」を開くと、日本語の名前（ハーネスが書いた説明を、英語の言い方を日本語に直して短くしたもの）とファイル名で見られます。試験（確認）と動かした結果（記録）は数だけ出します。

## あなたにとっての役立ち

目的ごとに何がそろっているか・足りないかが分かります。道具が無く説明書だけの目的は、まだ考えただけの段階です。

## 自分のコードを直して本体に入れる

ハーネスが自分のプログラムの直し方を考え、直しを提案（GitHub のプルリクエスト）として出し、安全かどうかを機械で判定して本体に入れるための道具です。直しの案を作る道具・危ない変更を止める門番・提案の形を確かめる道具・自動で入れる手順があります。

道具 67・説明書 17・設定 8・確認 30・記録 15

| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |
|---|---|---|
| 直しの案を作る | 22 | 試験の案を自動で作る道具／小さい提案を自動で承認する道具 |
| 危ない変更を止める門番 | 31 | 安全の確かめの設定／安全の確かめまとまり |
| 提案の形・大きさを確かめる | 7 | 提案の差分行数をカウントする道具／提案の下書きの書き方を確かめる道具 |
| 提案を出す（GitHub とのやりとり） | 14 | 提案作成後の通知送信道具／提案ドラフト送信試し動かし |
| 本体に入れる判定と手順 | 9 | 自動で本体に入れるときの設定／本体に入れる待ち提案追跡ノート |
| 記録と集計 | 5 | 検閲結果をログに追記する／週次提案通過記録最終確認メモ |
| そのほか | 4 | 自動小規模直し提出機能のメイン部品／自分の直しが入りやすい環境（自己修正→提案提出）調査メモ |

<details><summary>ファイルの一覧（92 件・日本語の名前とファイル名）</summary>

| 名前（何をするか） | ファイル名 |
|---|---|
| Auto-本体に入れるworkflow:提案本体に入れる後にhooks/post-本体… | ci-auto-merge.yml |
| 中期目標の完了確認：自動門番で安全な提案のみ承認 | ci.yml |
| 安全の確かめの設定 | safety_check_config.yaml |
| 安全の確かめの設定 | safety_check_config.yaml |
| 安全の確かめを通した場合のみ自動本体に入れるする | auto_merge.yml |
| 提案の差分に対してscripts/安全の確かめを実行し、危険パターン検出時にジョブを失… | safety_check.yml |
| 自動で本体に入れるときの設定 | auto_merge_config.yaml |
| 自動で本体に入れるときの設定 | auto_merge_config.yaml |
| AI生成の修正内容を人間が確認しやすくするための提案テンプレート | PR_TEMPLATE.md |
| GitHubコマンド(gh)による提案作成の調査メモ | gh_command_research.md |
| GitHubコマンド(gh)による提案作成フロー調査 | gh_pr_flow.md |
| GitHubコマンド(gh)を使った提案作成フローの調査 | gh_cli_investigation.md |
| GitHubコマンド(gh)を使った提案作成・状態確認の調査結果 | research_gh_usage.md |
| Git差分検証の手法メモ（直し適用後の差分確認） | git_diff_verification.md |
| 修正提案 | pr_draft_sample.md |
| 修正提案テンプレート（AI生成） | fix_pr_template.md |
| 危険パターンリスト（安全の確かめの仕様） | safety_patterns.md |
| 安全チェック(安全の確かめ)ガイド | safety_check.md |
| 安全チェックの利用ドキュメント | safety_check_usage.md |
| 本体に入れる待ち提案追跡ノート | pending_prs.md |
| 自分の直しが入りやすい環境（自己修正→提案提出）調査メモ | self_patch_env.md |
| 自分の直しの提案の出し方の説明書 | README.md |
| 自己修正の安全境界チェックリスト | safe_self_patch_checklist.md |
| 自律修正runbook（修正提案→提案作成→検証→利用者通知） | runbook.md |
| 週次提案通過記録最終確認メモ | weekly_metrics_final.md |
| GitHub の操作（提案を出す）をまとめた道具 | gh_wrapper.py |
| GitHub呼び出し口を標準ライブラリurllibのみで呼び出し、指定枝から新しい提案… | gh_api_utils.py |
| GitHub呼び出し口連携道具:トークン付きで提案作成リクエストを送信する最小限の関数群 | github_api_utils.py |
| Git差分を別の処理経由で取得し、自動修正の意図どおりの差分かを確認する小さなツール | diff_check.py |
| Slack/Discord向け通知用基盤 | notifier.py |
| autofixまとまり | __init__.py |
| dangerous pattern表の形式を読み取って安全の確かめが消費できる記録の形… | auto_generate_patterns.py |
| diffが危険パターンを含むか判定する | safety_check_cli.py |
| から提案修正行数を読み、200行以下なら: yes、超過すれば: noを出力する | auto_merge_small.py |
| とから週次の検証サマリー（件数・合格/不合格・本体に入れる待ち）を印字する | weekly_verify_summary.py |
| に1行追記する | pr_metrics_log.py |
| まとまりの公開呼び出し口（ReviewResultなど）を提供する | __init__.py |
| を検証し、問題あれば行番号付きでエラーを出し、無ければ「OK」を返す | validate_safety_check_config.py |
| を読み込み必須キーと型を検証する道具 | validate_auto_merge_config.py |
| サンプルdiffを安全チェックにかけて結果を表示する | run_safety_check_demo.sh |
| ストア書き込み先を門番で検査する包装（安全対象パスから遠い既定フォルダへ集約） | safe_store_path.py |
| ダミー修正提案をゲートに通し、結果を記録ファイルに出力する | pipeline_check.py |
| 修正提案の信頼度スコアリング（簡易ルールベースヘルパー） | confidence.py |
| 危ない変更を見つける安全の確かめ | safety_check.py |
| 危ない変更を見つける安全の確かめ | safety_check.py |
| 壊れた直しの提案を早めに止める形の確かめ | consistency.py |
| 変更されたファイルとハンク情報を構造化して返す | parse_diff.py |
| 変更されたファイル名や差分の要約を元に、GitHubの提案用タイトルと本文を自動生成す… | pr_generator.py |
| 安全の確かめまとまり | __init__.py |
| 安全の確かめ部品を使ってサンプル差分を読み、危険パターン検出結果を人間向けに出力するデ… | run_safety_check_demo.py |
| 安全チェック失敗時のログ出力形式を定義・実装するCLI:検出した危険パターンを | safety_check_cli.py |
| 安全チェック関連の中間成果物（schema・統合道具・網羅テスト・一致確認）が揃ってい… | check_auto_gate.py |
| 安全対象パスを判定する門番関数(段階2-2) | path_gate.py |
| 小さい提案を自動で承認する道具 | auto_approve.py |
| 小規模直し(変更行数10行以下)を検知したらmain枝へ直しを当てるで自動適用する道具 | auto_apply.py |
| 差分を検出し、10行以下なら提案を出すで提案を作成し通知を送る | propose_self_patch.py |
| 差分を読み、危険パターンの検出結果と件数を表示するだけ（修正・変更の記録はしない） | safety_check_dryrun.py |
| 差分テキストの行数判定し、10行以下なら自動提案作成可とみなす純粋関数decide | self_patch_gate.py |
| 差分生成器の出力テキストが標準的なunified差分形式に準拠しているかを検証するチェ… | diff_format_checker.py |
| 差分行数とconfigの閾値から提案作成可否を判定するロジック | pr_decision.py |
| 提案の下書きの書き方を確かめる道具 | pr_lint.py |
| 提案の差分行数をカウントする道具 | check_pr_size.py |
| 提案タイトル・本文を差分ファイル一覧と行数から生成する純粋関数道具 | pr_body.py |
| 提案ドラフト送信試し動かし | pr_draft_sender.py |
| 提案作成後の通知送信道具 | pr_notify.py |
| 提案作成時にを実行し、--本体に入れる-automaticフラグを付与するGitフック… | install_git_hook.py |
| 提案添付用証跡メタデータ（生成時刻・検証結果・変更の記録ハッシュ・修正範囲サマリ）を記… | provenance.py |
| 提案直しのパスを受け取り構文確認＋許可制限＋検証コマンドを別の処理で流して合格/不合格… | integration_driver.py |
| 提案管理および自動承認・作成を支援する道具 | pr_manager.py |
| 本体に入れた・入れられなかった記録を書く道具 | merge_logger.py |
| 本体に入れられなかったときの知らせと記録 | merge_logger.py |
| 検証通過フラグと証跡メタデータから枝名と提案本文を生成して印字する道具 | create_pr.py |
| 検閲結果をログに追記する | recorder.py |
| 直しの提案の形が正しいかを確かめる道具 | proposal_schema.py |
| 直し形式の差分から加算・変更行数を集計し、200行以下か判定する | pr_size_parser.py |
| 直し構造チェックと結果記録を束ね、検閲通過時のみはいを返す | gate.py |
| 自分のリポジトリの状態（変更・履歴・提案）を出す道具 | self_repo_info.py |
| 自分の写しリポジトリの枝一覧を画面する道具 | branch_lister.py |
| 自動で入れようとした結果を記録する道具 | merge_event_logger.py |
| 自動ビルドステータスをチェックし、成功時はいを返す判定ロジック | ci_status_checker.py |
| 自動小規模直し提出機能のメイン部品 | auto_pr.py |
| 自動本体に入れる用の安全チェック関数 | diff_line_counter.py |
| 自動検証パス後にai枝へpushし提案を作成する自動提案作成道具 | auto_pr.py |
| 自己修正の対象パスを安全かどうか判定する門番関数（自分の写しに根拠） | safe_path_check.py |
| 自己修正提案の検閲結果（ReviewResult）を定義し、プログラムと記録の形式ログ… | schema.py |
| 自律修正で生成された提案を記録の形式行（1行1件）で記録・再読み込みする | proposal_log.py |
| 自律修正フロー（検出→修正案生成→検証→提案ドラフト）を提案を作らずに一巡し、各ステッ… | safe_dry_run.py |
| 自律修正用フィクスチャからunified差分風の修正提案を生成する小さなツール | diff_generator.py |
| 許可ディレクトリ（既定自分の写し）外の読み書きを検出・警告する門番 | guardian.py |
| 試験の案を自動で作る道具 | auto_test_proposer.py |
| 通しのintegration test:自律修正フロー ( → → →提案ドラフト)を… | e2e_self_fix.py |
| 週次修正提案の通過・本体に入れる件数を集計する骨組み | weekly_stats.py |

</details>

## 失敗の原因を調べて分類する

作業が失敗したときの記録（ログ）を集め、失敗の種類ごとに分けて数え、多い順に並べる道具です。次にどこを直すと効くかを決める材料を作ります。

道具 57・説明書 21・設定 0・確認 31・記録 18

| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |
|---|---|---|
| 失敗の記録を集める | 15 | 修正後の再検証用実行コマンド生成器／確かめの出力を整理した失敗の記録に変える道具 |
| 失敗を種類に分ける | 23 | 通っている検証の書き方調査／失敗記録を分類するための基準メモ |
| 数えて並べる・報告する | 5 | 週単位の検証失敗件数を集計する簡易道具 |
| 自分の状態を調べる（診断） | 5 | 不具合を調べる土台の説明書／同じ原因の失敗2件（使用量の上限） |
| そのほか | 30 | 統合E2E試作道具／過去の失敗を短くまとめる書式 |

<details><summary>ファイルの一覧（78 件・日本語の名前とファイル名）</summary>

| 名前（何をするか） | ファイル名 |
|---|---|
| E2E試作用手動チェックリスト | e2e_checklist.md |
| GitHub Actions安全チェックジョブ必須化チェックリスト | safety_ci_checklist.md |
| python3実行時の典型的な失敗と対処法 | command_failure_workarounds.md |
| ハーネス失敗の記録テンプレート（エラー種別・タイムスタンプ・部品・メッセージをプレース… | debug_log_template.md |
| 不具合を調べる土台の説明書 | README_DEBUG_FOUNDATION.md |
| 中断から再開できる中間保存レスポンスフォーマット設計 | midsave_format.md |
| 保存書式の例 | save_format.md |
| 出典（failure-classification-criteria） | sources.md |
| 同じ原因の失敗2件（使用量の上限） | self-diagnosis-selfdiag-01022107.md |
| 失敗パターン分類の主要基準をリサーチ結果から整理したリファレンス文書 | failure_classification_criteria.md |
| 失敗記録を分類するための基準メモ | failure_patterns.md |
| 失敗記録を書くための雛形ファイル（情報の抜けを防ぐための枠組み） | failure_log_template.md |
| 安全チェック用パターン定義スキーマ | safety_pattern_schema.md |
| 指紋検出器（出力ループ検出）受け入れ条件チェックリスト | fingerprint_detector_acceptance.md |
| 検証失敗の回避策テンプレート集 | checkfail_playbook.md |
| 検証道具 | debug_classification.md |
| 直近の失敗ログ（等）を分析し、分類基準（環境/構文エラー /ロジック不整合）をまとめた… | failure_patterns_study.md |
| 自分の写し一覧取得の失敗原因調査 | self_list_investigation.md |
| 自律修正フロー週次チェックリスト | autonomous_fix_checklist.md |
| 通っている検証の書き方調査 | verify_patterns_survey.md |
| 過去の失敗を短くまとめる書式 | fail_summary.md |
| with文でモデル呼び出しを囲みトークン使用量を数え、上限超過で例外を送出する | token_monitor.py |
| が失敗種別の書き方（定義・キーワード・例）を記載しているか検証する道具 | verify_debug_classification.py |
| の末尾が同じ検証失敗でN連続したら修正提案を抑制するスイッチを末尾に書き込む | suppress_flag.py |
| エラーテキストを分類カテゴリにマッチさせるキーワードベースの分類関数 | categorize_failure.py |
| コマンドを動かして合否を返す道具 | auto_verify.py |
| サンプル/ログを読み取り失敗種別を抽出・集計する | verify_log_checker.py |
| トークン使用量の記録と閾値超過時の例外送出を担う最小道具 | token_monitor.py |
| ファイルの有無の確かめの記録をまとめる道具 | check_paths_summary.py |
| モデル別の初回合格率を集計し、低い順に並べた失敗内訳レポートを出力する道具 | first_pass_by_model.py |
| 作業1件ごとの初回成否をに追記し、件数・初回合格率・失敗内訳を集計する道具 | record_first_pass.py |
| 作業の途中経過（実施済み手順・作成ファイル・次の一手）をcheckpoints/<作業… | checkpoint.py |
| 作業場所の一番上から自分の写しを読み込むためのshim | failure_pattern_detector.py |
| 修正後の再検証用実行コマンド生成器 | re_run_verifier.py |
| 危険パターン定義（表の形式・記録の形式・スキーマ）の整合性を検証する | validate_pattern_schema.py |
| 同じ不合格メッセージが連続で2回以上出ているかを数える関数（自動回避の切り替え判断の基… | count_repeat_fail.py |
| 失敗の記録（種類・コマンド・足りない道具）を集める道具 | collect_failures.py |
| 失敗コマンドログからパターンを抽出し失敗原因を自動分類して出力する | analyze_failures.py |
| 失敗ログのカテゴリ分類精度向上テスト | failure_rules.py |
| 失敗ログ雛形・分類関数・検証道具の統合動作確認（サンプルログの分類が想定種別と一致する… | integration_check.py |
| 失敗ログ（テキスト/記録の形式）からファイル名を正規表現で抽出してリスト出力する道具 | extract_failure_files.py |
| 失敗ログ（テキスト）からキーワード・失敗種別・終了コード・キー行を抽出して印字する道具 | extract_signals.py |
| 失敗ログ（テキスト）を読み、エラー種別・終了コード・キーメッセージ行を抽出して印字する… | extract_failure_signals.py |
| 失敗ログ（記録の形式）を読み込み、失敗ファイル名を失敗原因で分類して出力する道具 | analyze_failed_files.py |
| 安全チェックの出力テキストまたは差分ファイルから危険パターンの1行サマリーを出力する（… | safety_summary.py |
| 安全境界照合チェッカー（checklist/危険パターンを1件ずつ照合する） | boundary_check.py |
| 定義された記録の形式形式の検証失敗ログ（verification-failure-lo… | extract_unfixed_files.py |
| 抽出信号から失敗種別をキーワード判定する関数部品 | categorizer.py |
| 未構造化テキストログから「ファイル名」「エラーメッセージ」「行番号」を抽出して簡易に変… | log_parser_proto.py |
| 検証失敗のログからコマンドと出力だけを200トークン以内に要約し、手順番号＋失敗パター… | fail_shrinker.py |
| 検証失敗の理由を「構文エラー」「実行時エラー」「テスト失敗」などに分類するための定数… | failure_categories.py |
| 検証失敗を記録し、再試行時に同じ方法を避けるためのヘルパー | retry_avoider.py |
| 検証失敗パターンの定量分析道具（/ metrics /から繰り返しパターンを集計してレ… | failure_analysis.py |
| 検証失敗メッセージの連続回数（streak）を数えるレポート部品 | streak_report.py |
| 検証失敗ログを読み、原因を上位カテゴリに分類して件数と例をファイルに保存する | verify_cause.py |
| 検証失敗ログ（定義済み形式）から検証エラーを含むファイル名の一覧を抽出する | extract_failed_files.py |
| 検証失敗ログ（等）から失敗したファイルパスの一覧をテキストファイルに抽出する | extract_failed_files.py |
| 検証失敗ログ（等）を解析し、失敗パターン別集計を自分の写しに出力する | failure_summary.py |
| 検証失敗ログ（等）を集計し、不合格理由・コマンド種類・連続回数ごとの件数を出力する | fail_stats.py |
| 検証失敗時にコマンドとその出力をに保存するラッパー | save_verification_failure_log.py |
| 検証失敗時にコマンドの画面/stderrを別ファイルへ保存するデバッグ補助道具 | debug_cmd_output.py |
| 検証失敗時に使う拒否理由のコード→説明の対応表 | reject_reasons.py |
| 検証失敗時に変数状態・直前コマンド出力などのコンテキストを軽量にファイルへ保存し、次の… | failure_context_saver.py |
| 検証失敗時の拒否理由コードと時刻を中間ログに1行記録する | reject_reason_log.py |
| 検証失敗（/等）の記録・分類・繰り返し判定用データ構造 | failure_patterns.py |
| 特定の失敗が起きた際に次に取るべき行動の指示セットを格納する部品 | recovery_templates.py |
| 発生ログから平均トークン数と繰り返しパターン統計を抽出しを生成する | output_loop_analysis.py |
| 確かめの出力を整理した失敗の記録に変える道具 | structured_failure_log.py |
| 確かめの失敗が続いたら止める安全装置 | circuit_breaker.py |
| 統合E2E試作道具 | e2e_trial.py |
| 統合テスト用の模擬ガード関数（例外を投げずに制御を戻す安全モック） | guard_mock.py |
| 自動検証の実行ごとにへ1行記録する | verify_log.py |
| 落ちた検証コマンドを作業場所で再実行し、終了コード・出力行数・失敗の種類を3行で報告す… | replay_failed_check.py |
| 記録の文から失敗の型を見分ける道具 | failure_pattern.py |
| 週単位の検証失敗件数を集計する簡易道具 | weekly_fail_count.py |
| 過去の作業規模（トークン数・所要時間・失敗規模）を抜き取り、何トークンを超えたら作業を… | task_size_threshold.py |
| 過去の失敗作業データ(出力サイズ・実行時間)を分析し、作業分割の閾値を算出して画面に表… | calc_split_threshold.py |
| 過去の実行ログ（成績データ）から失敗タイプの発生頻度をカウントする小さな解析道具 | log_analyzer.py |

</details>

## 長い出力とトークンの無駄を止める

AI の出力が同じ文を繰り返して止まらなくなるのを見つけて止める道具と、作業ごとのトークン（AI が読み書きする文字の量）を数える道具です。

道具 30・説明書 6・設定 0・確認 13・記録 3

| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |
|---|---|---|
| 出力の繰り返しを見つけて止める | 23 | 出力ループへの組み込み手順メモ／出力ループ検出（指紋）まわりの取り込みメモ |
| トークンを数える | 11 | 出力の量の目安の説明書／トークンの使い方を詳しく数える道具 |
| そのほか | 2 | 応答長超過時に短くまとめ直す道具 |

<details><summary>ファイルの一覧（36 件・日本語の名前とファイル名）</summary>

| 名前（何をするか） | ファイル名 |
|---|---|
| 出力の量の目安の説明書 | output_budget_guide.md |
| 出力ループへの組み込み手順メモ | output_fingerprint_integration.md |
| 出力ループ検出（指紋）まわりの取り込みメモ | loop_guard_release_notes.md |
| 応答長ガードの仕様（上限超過時に「どのタイミングで」「どう制御するか」のフロー） | guard_spec.md |
| 指紋検出器公開APIリファレンスと使用例 | fingerprint_detector_reference.md |
| 指紋検出（loop/fingerprint）まわりの名前衝突調査 | loop_detector_naming_survey.md |
| 1回のモデル呼び出しで消費したトークン数（入力＋出力）を概算で数える簡易カウンタ | token_counter.py |
| 2つの出力の行の入れ替わり度合い(0〜1)を出し、しきい値超えで通す判定をする | fingerprint_change_ratio.py |
| を早めに止める応答出力の伸び量ガード（閾値付き自己テスト付き） | output_guard.py |
| ガード機能（応答長の上限）の設定値を読み込む設定ローダー | guard_config.py |
| トークンの使い方を詳しく数える道具 | token_stats.py |
| トークンの使い方を集めて表にする道具 | token_usage_logger.py |
| トークン使用量の推移を追跡し、記録の形式に記録する | token_trend.py |
| トークン使用量を日付時刻付きで1行ずつログファイルに書き出すロガー | token_logger.py |
| トークン数ではなく文字数・バイト数を軽量に測る | length_checker.py |
| ハッシュと回数を記録の形式ファイルに保存・読み戻す | fingerprint_store.py |
| メイン応答ループに応答長ガード（自分の写し）を差し込む | main.py |
| モデルが使えないときに別のモデルへ切り替える道具 | model_fallback.py |
| 作業ごとのトークン使用量を記録・読み取りして合計や目安を表示するトラッカー | token_tracker.py |
| 出力の1ブロックが「繰り返しに見えても破棄してよい対象か」を除外規則で判定する | fingerprint_protect_rules.py |
| 出力の繰り返しで止まった作業を記録から見つける道具 | output_loop_aborted_monitor.py |
| 出力ループ指紋検出器のエントリポイント:自分の写しの再エクスポート | fingerprint_detector.py |
| 出力ループ検出器と同一規約で末尾N行SHA-256を検証する道具 | verify_hash_module.py |
| 出力ループ検出器（出力フィガープリント）の設定値を一元管理する構成部品 | loop_fingerprint_settings.py |
| 出力窓の正規化（normalize）と直近n行のsha256ハッシュを提供する部品 | output_fingerprint.py |
| 反復検出（フィガープリント）の設定値を既定値・記録の形式・環境変数から組み立てる部品 | fingerprint_config.py |
| 実行の記録からトークンの使い方を数える道具 | logs_token_stats.py |
| 応答の長さ（文字数・概算トークン数）を測る道具 | response_length_utils.py |
| 応答長を超えたときに短くまとめ直す道具（長すぎる応答を上限以内に省略整形する） | response_shorten_utils.py |
| 応答長ガードの設定値（上限/ enabled）を読み出すローダー | response_guard.py |
| 応答長超過時に「もっと短く答えてください」で再試行するループ処理の試作 | retry_logic.py |
| 応答長超過時に短くまとめ直す道具 | response_retry.py |
| 指紋ストアファイルに形式の版番号を付け、旧形式を読み込み時に新款へ移行する | fingerprint_store_migration.py |
| 指紋検出器まわりのtests配下のテストをpython3 -m unittestでまと… | run_fingerprint_tests.sh |
| 現在の使用量と上限から上限超過かどうかを判定する | token_limit.py |
| 直近N行の出力のSHA-256ハッシュを保存し、重複出力を検出する | output_fingerprint.py |

</details>

## 止まっても作業を続ける

端末の再起動・電池切れ・アプリの停止のあとに、途中の状態を保存しておいて続きから再開する道具と、電池や使う記憶の量を見て安全に止める道具です。

道具 8・説明書 0・設定 0・確認 5・記録 2

| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |
|---|---|---|
| 状態の保存と復元 | 4 | 出力を送る直前に通すゲート／安全なファイルバックアップ用道具 |
| 電池・記憶の量を見て止める | 2 | 停止記録をに追記するロガー／止まった時刻を記録する道具 |
| そのほか | 2 | （日本語の説明なし） |

<details><summary>ファイルの一覧（8 件・日本語の名前とファイル名）</summary>

| 名前（何をするか） | ファイル名 |
|---|---|
| ストア（反復判定用保存ストア）に保存されているハッシュと対応する出力内容の一覧を表示す… | store_cli.py |
| 停止時の情報（時刻・理由・スタックトレース）をファイルに保存する道具 | stop_recorder.py |
| 停止記録をに追記するロガー | stop_logger.py |
| 出力を送る直前に通すゲート | output_gate.py |
| 壊れた行を含むテキストストアを「壊れた行だけ削除・正常行はそのまま残す」非対称復旧する | store_partial_recovery.py |
| 安全なファイルバックアップ用道具 | __init__.py |
| 指定unittestファイルをワークスペースルートから実行する | run_unit.sh |
| 止まった時刻を記録する道具 | stop_records.py |

</details>

## 確かめ（テスト）の仕組み

作ったものが正しく動くかを確かめる試験の書き方・まとめて自動で動かす手順・確かめの結果の記録です。

道具 33・説明書 5・設定 1・確認 43・記録 9

| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |
|---|---|---|
| 試験の枠組みと動かし方 | 1 | 拒否理由テスト統合実行の確認メモ |
| 確かめの結果の記録 | 9 | 記録の形式を記録の形式に対して検証し、妥当ならを出力する／自動検証で判定した修正案を記録するためのスキーマと検証関数 |
| 自動ビルドの手順 | 3 | 通る検証コマンドの雛形集／中期目標の完了確認：自動検証による安全なコード修正の自動化 |
| そのほか | 26 | 提案検証ドライバ設計メモ／検証に合格する書き方ガイド |

<details><summary>ファイルの一覧（39 件・日本語の名前とファイル名）</summary>

| 名前（何をするか） | ファイル名 |
|---|---|
| 中期目標の完了確認：自動検証による安全なコード修正の自動化 | auto_verify_pr.yml |
| 拒否理由コード表の前提調査メモ | reject_reasons_facts.md |
| 拒否理由テスト統合実行の確認メモ | reject_reasons_confirm.md |
| 提案検証ドライバ設計メモ | driver_design.md |
| 検証に合格する書き方ガイド | verified_guide.md |
| 通る検証コマンドの雛形集 | verify_cmd_recipes.md |
| LLMが生成した修正コードを対象ファイルに安全に書き込む適用道具 | apply_fix.py |
| Python・Git・認証・作業ディレクトリなどの前提条件を独立に確認し | env_check.py |
| textへの説明文混入・出力を消す書き方（grep -q / > /dev/null）… | check_text_lint.py |
| のログから成功件数をカウントする週次検証サマリー生成器 | summary_gen.py |
| の結果を受けて承認/却下を機械的に判定する安全ゲート | safe_fix_gate.py |
| ストアの中身を見る確認・掃除用コマンド：ストアフォルダの記録の形式を直接読み、指紋の数… | loop_store_cli.py |
| ストアへの同時書き込みを守る排他ロック（ロックファイル）＋一時ファイル差し替え | loop_store_lock.py |
| 一覧表示の出力に指定フォルダ名が写っているか検査し、安全な一覧コマンドを組み立てる | ls_rules.py |
| 不合格時の別の確認方法（command型の代替確認）を返す関数部品 | alternative_check.py |
| 修正対象ファイルが許可境界内かつ危険操作を含まないかを検証する | boundary_check.py |
| 修正後のファイルに対して検証コマンド（例: python3 -m unittest）を… | run_verification.py |
| 修正後ファイルに対する検証用コマンドを生成する最小構成のロジック | command_generator.py |
| 修正案の既存テスト検証道具 | safe_fix_verify.py |
| 修正案をverify → gate →の順に実行する端到端道具 | safe_fix_run.py |
| 差分内パスが自分の写し以外を指していないか検証する安全チェック（純粋関数） | self_path_check.py |
| 必須キーと型を検証して設定辞書を返す | config_loader.py |
| 成功率記録から初回合格率を計算し、97%以上なら「目標達成」と出力する確認道具 | check_rate.py |
| 指定フォルダ内を走査し、「」を含む行を検出・表示するLint道具 | lint_bad_notes.py |
| 提案済み修正案との重複を機械検出する確認道具（フローには組込まない） | dedupe_proposals.py |
| 書き込み先パスの安全性を確認してから書き込む | store.py |
| 検出・修正案生成・検証・ドラフト・追跡の成否を記録の形式行（1行1件）で記録・読み返し… | step_log.py |
| 検証が拒否した提案について理由コード＋提案ID＋日時をに1行追記するCLI | log_reject_reason.py |
| 検証の事前確認道具（dry-run） | check_preflight.py |
| 検証の期待出力を自動で選ぶ道具（3候補を返す） | suggest_check_text.py |
| 検証実行前に必要ファイルの存在と構文チェックだけを行う試し動かし道具（とcompile… | precheck_dryrun.py |
| 検証系コマンドのパスを正規化して解決する | path_resolver.py |
| 環境変数で指紋検出器を有効・無効に切り替える切替部品 | loop_detector_switch.py |
| 確認コマンドの書き方崩れ（クォート・テスト実行形式・ファイル不在・数えだけ）を検出する… | check_lint.py |
| 自分の写しディレクトリ内のファイル構造を確実にリストアップする検証用道具 | list_self.py |
| 自動ビルドワークフローに安全チェックステップが含まれ、必須チェックとして機能する構成か… | check_ci_workflow_step.py |
| 自動検証で判定した修正案を記録するためのスキーマと検証関数 | safe_fix_record.py |
| 自律修正フロー設定ファイルを読み込み、未知キー・型違反・範囲違反を検出する検証関数 | verify_config.py |
| 記録の形式を記録の形式に対して検証し、妥当ならを出力する | validate_settings.py |

</details>

## 1 回目で合格する力

作業を 1 回目で合格させるために、大きすぎる作業を分ける基準を出す道具や、モデルごとの合格の割合を集計する道具です。

道具 3・説明書 9・設定 0・確認 0・記録 1

| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |
|---|---|---|
| 合格の割合を集計する | 9 | 作業の初回合格を上げるための改善メモ／初回合格率を集計してに書き込む記録道具 |
| そのほか | 3 | （日本語の説明なし） |

<details><summary>ファイルの一覧（12 件・日本語の名前とファイル名）</summary>

| 名前（何をするか） | ファイル名 |
|---|---|
| #原因 | improve-data.md |
| #原因 | improve-git.md |
| Git作業の初回合格率改善（33%） | improve-git.md |
| 作業の初回合格が低い原因と次からの決まり | improve-research.md |
| 作業の初回合格を上げるための改善メモ | improve-code.md |
| 作業の初回合格率（31% / 32件）改善メモ | improve-data.md |
| 作業の初回合格率（41% / 151件）改善メモ | improve-code.md |
| 自己点検：の作業の初回合格が低い原因を調べる | improve-data.md |
| 調査 | trial_route_rule.md |
| 作業単位の初回合格率（, , , timestamp）をの表の形式へ記録し集計する道具 | record_work_rate.py |
| 作業完了記録から初回合格率を集計し、97%目標かどうかを表示する道具 | success_rate.py |
| 初回合格率を集計してに書き込む記録道具 | write_rate_record.py |

</details>

## 自分を高め続ける方法の調べものと設計

長期目標（自分で自分を高め続けること）に向けて、外の方法を調べたり、仕組みの案・雛形を書いたりしたものです。多くは説明書で、動くプログラムは少なめです。

道具 5・説明書 9・設定 1・確認 2・記録 2

| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |
|---|---|---|
| 調べもの | 3 | 安全チェックのエッジケース調査／近似重複検出の其他方式の比較メモ |
| 仕組みの案・設計 | 7 | インターフェース設計メモ／重複修正提案の抑制チェック |
| 雛形・書き方の決まり | 1 | （日本語の説明なし） |
| そのほか | 4 | 自分の写し読み取り仕様メモ／管理を自分で回すための見える化のメモ |

<details><summary>ファイルの一覧（15 件・日本語の名前とファイル名）</summary>

| 名前（何をするか） | ファイル名 |
|---|---|
| config.記録の形式の雛形 | config.json |
| weekly週次集計試し動かし結果記録（ダミーデータ） | weekly_aggregate_sample.md |
| インターフェース設計メモ | boundary_check_design.md |
| 作業場所の道具を本体につなぐ設計のまとめ | integration_design.md |
| 出典 | sources.md |
| 安全チェックのエッジケース調査 | safety_edge_cases.md |
| 管理を自分で回すための見える化のメモ | stage3_observability_notes.md |
| 自分の写し読み取り仕様メモ | self_read_spec.md |
| 自律修正フロー runbook（autonomous-fix-flow） | autonomous-fix-flow.md |
| 近似重複検出の其他方式の比較メモ | loop_similarity_methods.md |
| 修正コード案を対象ファイルに書き込むための適用道具 | apply_fix.py |
| 修正提案の影響範囲をの判定結果とGit差分から1ページにまとめる小さな生成器 | impact_summary.py |
| 修正案生成後に現在のファイルと修正案の差分（差分）をGit差分で抽出する試作道具 | git_diff_extractor.py |
| 自分の写しディレクトリ構造を再帰探索し、テキストファイルに書き出す道具 | generate_self_structure.py |
| 重複修正提案の抑制チェック | duplicate_check.py |

</details>

## 小さな練習

CSV の合計や電池の判定など、仕組みを覚えるための小さな練習で作ったものです。

道具 22・説明書 2・設定 2・確認 7・記録 18

| 部品の役割 | 道具・説明書・設定の数 | 例（ハーネスが書いた説明） |
|---|---|---|
| 小さな練習 | 26 | 指数バックオフ付きリトライ道具／自律修正用設定スキーマとサンプル |

<details><summary>ファイルの一覧（26 件・日本語の名前とファイル名）</summary>

| 名前（何をするか） | ファイル名 |
|---|---|
| 自律修正用設定スキーマとサンプル | auto_fix.config.example.json |
| 自律修正用設定スキーマとサンプル | auto_fix.config.schema.json |
| 影響範囲メモ（変更ファイル数: 4） | impact_summary.md |
| （説明なし） | summary.md |
| Git差分から変更ファイル一覧を取得し、許可された修正範囲内か判定する部品 | scope_check.py |
| Git差分を使って200行未満の変更を自動で検出し、対象ファイルのパスと変更行数を返す… | diff_detector.py |
| Git差分等のunified差分文字列から、ファイルヘッダを除いた+/-行数を数える | diff_lines.py |
| Slack/Discord向け通知用基盤 | notifier.py |
| python3 -c ""実行ラッパ:コード文字列中のクォートや改行を安全に扱って実行… | safe_exec_wrapper.py |
| python3 -cスニペットを「作業場所の直下をimport経路にして」実行する安全… | run_py_snippet.py |
| を使う書き込み口 | storage.py |
| ゲートの破棄・部分破棄・保持判定の根拠を人間が読める1行のメッセージにする独立部品 | loop_discard_explain.py |
| コマンド出力を--max-lines行に圧縮するフィルタ（先頭と末尾だけ残し、1行目に… | trim_command_output.py |
| コマンド実行結果の長い出力を行数またはバイト数で切り詰め、切断メッセージを付けるフィルタ | output_truncate_filter.py |
| 出力の行列表を受け取り、ゲート通過時の通った块数・破棄块数・行数ベース削減量を1行要約… | loop_reduction_report.py |
| 判定のたびに1行記録の形式（時刻・入力長・ハッシュ先頭・判定）を追記し、壊れた行を読み… | event_log.py |
| 回避策（別の方法への切り替え）のループ回数制限を管理する部品 | recovery_manager.py |
| 指数バックオフ付きリトライ道具 | retry_utils.py |
| 検出前後の出力行数・重複ブロック数を比較して削減率を計算しレポートを出力する | reduction_report.py |
| 短い行の連続反復（output loopの前兆）を単体で検出する試作 | repeat_guard.py |
| 自分の写し配下のファイル一覧を安全に一覧出力する | list_self.py |
| 自動承認/却下の件数ログを表の形式に追記する記録道具 | safe_fix_stats.py |
| 記録の形式ストアから古い・不要なエントリと上限超過分を削除する | store_cleanup.py |
| 記録の形式記録ストアから件数上限と寿命を超えた記録を外す掃除関数 | prune_store.py |
| 通知送信道具（urllibのみ） | webhook_utils.py |
| 部品 | config_loader.py |

</details>

## 役割の説明が無いもの

先頭に日本語の説明が無く、作った作業の題名も英語のものが 1 件あります。何をするものか分からないため、ハーネスに説明を書かせるか、片付ける対象です。

- src/analyzer/reports/summary.md

