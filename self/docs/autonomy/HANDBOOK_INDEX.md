# 手順書の索引（HANDBOOK_INDEX）

<!-- このファイルは scripts/build_handbook_index.py が自動生成する。
     手では直さず、内容を変えたいときは手順書かスクリプトを直して
     python3 scripts/build_handbook_index.py を実行し直す。 -->

手順書置き場: self/docs/autonomy/（直下の .md のみ。索引自身は対象外）
並び順: ファイル名順（固定）。ファイル数: 54

| ファイル | 役割 |
| --- | --- |
| ADVANCEMENT_AUDIT.md | 高度化計画と現行実装の照合（2026-12-23） |
| ANOMALY_DETECTION.md | 違和感の自動検知（利用者が見る前に気付く仕組み） |
| AUDIT_2026-12-13.md | AndroidHarness 自律化 監査報告（2026-12-13） |
| BRANCH_COMMIT_RULES.md | 直しを出すときの名前付け（枝名）・記録（コミットメッセージ）の書き方の共通ルール |
| CAPABILITIES.md | 新しくできるようになったこと |
| CAPABILITY_SURVEY.md | 次の能力の調べ（12/28）：成果の正しさ・目的・知識・情報収集 |
| CHANGE_CHECKLIST.md | 直す前に毎回確認することを 1 枚の表にまとめた点検表。空欄を写し埋して使い、他の手順書（SELF_MODIFY_GUIDE 等）の「直す」手順の直前で必ず使う。 |
| CODE_LAYOUT.md | コードの構成の方針（エージェントが扱いやすい形） |
| COMPARISON.md | ハーネスと Claude の性能比較 |
| DESIGN_A_LOOP.md | 設計：判定と実行の OS 分離（案A）と、自動ループ |
| DETERMINISTIC_PLAN.md | 大きな課題：確定知識・確定演算の分離と、経験的知識・関係性ネットワーク |
| EFFICIENCY_LOG.md | 効率の記録（止まり・失敗・効率の定点観測と、直したことの効果） |
| EVALUATION_DESIGN.md | 評価基盤（最優先課題・12/22 利用者） |
| FAILURE_CAUSES.md | 失敗の原因の登録簿 |
| HANDBOOK_BOTTLENECK.md | 自分の停止理由の記録を「読む・直す・出す」の固定3段階に分けて件数で数える道具（scripts/failure_stage_stats.py）の使い道と読み方を定める。 |
| HANDBOOK_CHANGELOG.md | self/docs/autonomy/ の手順書（ハンドブック）を直したときの変更履歴を時系列で残す正本ファイル |
| HANDOFF_NOTE_FORMAT.md | 引き継ぎメモの書式（HANDOFF NOTE FORMAT） |
| MEMORY_DESIGN.md | 記憶の仕組みの設計（経験学習・長期記憶） |
| MODEL_GENERATION_SURVEY.md | モデルを「学習なし」で作る・調節する研究の調べと、ハーネスへの入れ方（12/28） |
| MODIFY_SELF_PROCEDURE.md | 自分を直す手順書 (MODIFY_SELF_PROCEDURE.md) |
| MULTITASK_DESIGN.md | 追加課題：複数モデルによるマルチタスク（12/21 20:14 受領） |
| NEXTGEN_DESIGN.md | AndroidHarness 次世代設計（高度自律・継続学習） |
| NEXT_PLAN_PREDICTION.md | 次の課題（利用者から 12/20 06:34 受領。いまの課題がすべて終わってから着手） |
| PREDICTION_DESIGN.md | 予測・先回り・自己改善（次期開発）の設計 |
| PROBLEM_SOLVING_ENGINE.md | 論理的な問題解決（12/31 利用者の参考「自律型・論理的問題解決エンジン」） |
| PROJECT_STATE.md | AndroidHarness 自律化プロジェクト 管理正本 |
| PROJECT_STATE_ARCHIVE_1207-1218.md | PROJECT_STATE の詳しい経緯（12/07〜12/18） |
| PROJECT_STATE_ARCHIVE_1219-1222.md | PROJECT_STATE の 12/19〜12/22 の詳しい経緯（12/30 03:32 の定期整理で移した） |
| PROVIDER_LIMITS.md | 提供元の上限のかかり方（公式で確かめたものだけ） |
| PR_BODY_TEMPLATE.md | 直しを提出するときのリクエスト文のひな型。{{変数を埋める}}順に見出しが決まる。 |
| READ_SELF_PROCEDURE.md | 自分を読む手順書 (READ_SELF_PROCEDURE.md) |
| RETRY_POLICY.md | 同じ直しを何度も試さないための基準。再試行の打ち切り回数・止まって報告する条件・止まったときに残す記録を 1 枚に定める。手順書本体（SELF_MODIFY_GUIDE.md）とは別文件。 |
| ROADMAP.md | 開発の予定（Claude が進めている改修） |
| SELF_MODIFY_DESIGN.md | 段階 2「自分を直せる」の設計と作業の一覧 |
| SELF_MODIFY_GUIDE.md | 自己修正ループの手順（読む → 直す → 出す）を定めたガイド。最初の「読む」手順は、自分のソースを順に開いてメモを取ること。 |
| SELF_MODIFY_HANDBOOK.md | 自己変更（self-modify）作業の手順・基準をまとめる手順書の本体。個々の詳細は関連文書へ切り出し、この手帳には「何基準で進め、いつ止めるか」を載せる。 |
| SUBMIT_FIX_PROCEDURE.md | 直しを出す手順 |
| TASK_LIFECYCLE.md | 作業の一生と進み具合の管理（12/28） |
| TOOLS.md | 足した道具の帳簿 |
| VIRTUAL_WORLD_DESIGN.md | 仮想世界の設計指示（2026-12-29 利用者・原文） |
| change_log_template.md | 手順書の変更履歴（日付・変更内容・理由・修正者）を記録するための標準テンプレート |
| fix_candidates.md | 直すべき場所をリストアップし、優先度（P0〜P2）と状態（未着手／着手中／完了）を管理する台帳。 |
| fix_history.md | 修正（パッチ・改修・ hotfix）をいつ・なぜ・何を・どう検証したかを時系列で残す記録ファイル |
| fix_priority.md | バグの影響と修正の難しさから自動修正の対象を選ぶ優先度のルールと、候補の書き方。 |
| handbook_change_log_template.md | 手順書（ハンドブック）の変更を「いつ・誰が（どのプロセスが）・何のために」記録するための Markdown テンプレート（記入用にコピーして使う） |
| handbook_scope_and_restrictions.md | 手順書（SELF_MODIFY_GUIDE・CHANGE_CHECKLIST 等）を適用する際に見るべき「禁止事項（RESTRICTIONS）」と「注意が必要なファイル群」をリスト形式で明文化したもの。不注意な修正を防ぐ門番として、修正着手前に必ずこの 1 枚を読む。 |
| handover_memo_template.md | 修正作業・手順更新の完了時に次の実行や利用者へ「現在の状態」「残りの課題」「次にすべきこと」を伝えるための引き継ぎメモ（Handover Memo）テンプレート。コピーして各 <…> を埋めて使う。書式の定義は self/docs/autonomy/HANDOFF_NOTE_FORMAT.md 参照。 |
| risky_changes.md | 他の多くの場所で使われている関数・変数・モジュールを洗い出し、修正時の注意点を記録する。 |
| self_modify_failure_map.md | 過去の失敗（確かめに落ちる・途中で止まる・同じ出し物を繰り返す）を型に分け、それぞれの不足が手順書のどの手順に対応するかを 1 行ずつ示す。 |
| self_modify_glossary.md | 手順書の用語集（自己修正の手順） |
| self_modify_log_guide.md | 自分のログを素早く読み、原因を探すための早見表です。 |
| self_modify_quiz.md | 用語を使った手順確認の質問集 |
| self_modify_record_sample.md | 修正記録フォーマットの記入例（直近の失敗 1 件の実例） |
| self_modify_scope.md | 自分で直してよいもの・絶対に触らないもの・迷ったときの扱いを 1 か所にまとめた記録。 |
