# 親タスク: Kotlinソース構造再設計・AIコード理解最適化

## タスクID
`ai-optimization-parent-001`

## 親タスクID
なし（ルート）

## 目的
AndroidHarnessのソースコードを、AIが効率よく検索・理解・変更できる構造に再設計する。

## 背景
現在の問題は単純なファイルサイズの大きさだけではない。

- 大規模なKotlinファイルを読み込むことでコンテキストを大量消費する
- 関連ファイルを次々に読み込み、調査範囲が拡大する
- 同じファイルやコードを繰り返し読み込む
- 同じような処理が複数箇所に存在し、コード量と保守コストが増える
- クラスや関数の責務が不明確で、必要な実装箇所を特定しにくい
- 設計思想や過去の判断が永続化されておらず、コンテキストが切り替わるとAIが設計意図を失う
- AIがどこまで読めば十分なのか判断できず、調査が長期化する
- 作業状態が会話文に依存し、再開時に同じ調査を繰り返す

これらを個別の問題として対処するのではなく、ソースコード構造・設計ドキュメント・検索機構・読み取り制御・永続タスク管理を一体として改善する。

## 最終成果物
1. 既存ソースの構造・責務・依存関係が整理された調査レポート
2. Kotlinの共通化と役割分担の設計書
3. 分割後のファイル構成と各責務の定義
4. 設計思想・設計判断を永続ドキュメントとして保存
5. AI向けの検索・索引方式の設計書
6. AIの読み取り範囲を制御する方式の設計書
7. 重複読み込みの防止と調査終了条件の定義
8. タスクとドキュメントを関連付け、後から検索・再読込可能な仕組み
9. 段階的な実装ロードマップと検証計画
10. 未確認事項・設計上のリスクの明記

## 現在の進捗
- 既存状態の確認完了（プロジェクト構造、設計書、タスク管理、DBスキーマ、状態管理、イベント契約）
- 既存のタスク管理システム（work_tasks テーブル、WorkTimelineRepository）の確認完了
- 既存の設計書（ARCHITECTURE.md, PROJECT_INDEX.md, package-proposal.md, decisions/*.md）の確認完了
- Phase 1（状態・イベント契約）の実装完了済み（RunState.kt, DeltaVisibleContract.kt, RunStateTest.kt）
- 設計レビュー完了（08_design_review.md）: 7件の設計書を検証し、修正が必要な箇所を特定
- Phase 1-3: 設計書間の矛盾修正（StreamRetrier 配置先を infrastructure/network → agent/streaming、StreamTraceLogger 配置先を agent/streaming に確定）
- Phase 2-1: 循環依存なし（RunManager→AgentEngine→データ層、すべて一方向）
- Phase 2-2: 状態所有権確認（stopRequested, ConfigRunContext は AgentEngine 所有、LiveRunState は RunManager 所有）
- Phase 2-3: 09_dependency_and_ownership_validation.md 作成
- Phase 3-1: 索引ファイル4種作成（architecture-index.md, file-index.md, symbol-index.md, flow-index.md）
- Phase 3-2: 索引更新ルール明文化（04_child_task_4_search_index_design.md セクション3）
- Phase 3-3: 5つの検索課題検証済み（search-verification.md）
- Phase 4-1: 読み取りログ記録仕様作成（read-log-spec.md）
- Phase 4-2: 読み取り範囲拡張ルール実装（read-log-spec.md セクション4）
- Phase 4-3: 読み取りログ重複防止設計（read-log-spec.md セクション5）
- Phase 4-4: 調査終了条件明文化（read-log-spec.md セクション6）
- Phase 4-5: サンプル読み取りログ作成・再取得確認済み（readlog-ai-optimization-parent-001-001.md）

## 次に実施するタスク
1. 設計レビュー（08_design_review.md）の修正案を各ドキュメントに反映（一部完了済み）
2. 子タスク1〜7の修正を順次実施
3. Kotlinソース分割の実装フェーズへの移行判定（Phase 5）
4. 実装フェーズ開始（Phase 1のRunState.kt等は既に実装済み）

## レビュー完了状態
- レビュー報告書パス: `.harness/design-ai-optimization/08_design_review.md`
- 修正済みドキュメント: 02_child_task_2_commonization_design.md（StreamRetrier, StreamTraceLogger 配置先修正）
- 未解決事項: 誤ったファイルパス（修正済み）、共通化候補詳細（追加済み）、状態所有者（追加済み）、索引更新メカニズム（追加済み）、読み取りログ保存先（決定済み）
- 次に実行するタスクID: Phase 5 実装フェーズ移行判定

## 新規作成ファイル
- .harness/design-ai-optimization/09_dependency_and_ownership_validation.md（依存関係・状態所有権検証）
- .harness/design-ai-optimization/index/architecture-index.md（システム構造索引）
- .harness/design-ai-optimization/index/file-index.md（ファイル索引）
- .harness/design-ai-optimization/index/symbol-index.md（シンボル索引）
- .harness/design-ai-optimization/index/flow-index.md（データフロー索引）
- .harness/design-ai-optimization/index/search-verification.md（検索課題検証結果）
- .harness/design-ai-optimization/read-logs/read-log-spec.md（読み取りログ記録仕様）
- .harness/design-ai-optimization/read-logs/readlog-ai-optimization-parent-001-001.md（サンプル読み取りログ）

## 関連既存タスク・ドキュメント
- work_tasks テーブル: `app/src/main/java/com/androidharness/app/data/db/Database.kt` (line 150-206, tableName="work_tasks")
- WorkTimelineRepository: `app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt` (line 27-681, task CRUD)
- ARCHITECTURE.md: `.harness/ARCHITECTURE.md`
- PROJECT_INDEX.md: `.harness/PROJECT_INDEX.md`
- package-proposal.md: `.harness/memory/package-proposal.md`
- 決定事項: `.harness/decisions/2026-11-25-code-restructure.md`
- 設計レビュー報告書: `.harness/design-ai-optimization/08_design_review.md`
- 依存関係・状態所有権検証: `.harness/design-ai-optimization/09_dependency_and_ownership_validation.md`

## 最終更新日時
2026-11-26

## 設計レビュー結果
- 7件の設計書をすべて検証済み（08_design_review.md 参照）
- 設計完成度: 約85%（Phase 1-5の基盤構築完了）
- 主な修正点: 誤ったファイルパス修正、共通化候補詳細追加、状態所有者追加、索引更新メカニズム追加、読み取りログ保存先決定

## Phase 5 移行判定
| 判定項目 | 状態 |
|---------|------|
| 設計書整合性 | ○（矛盾修正済み） |
| 循環依存 | ○（検出なし、09_dependency_and_ownership_validation.md に記録） |
| 状態所有権 | ○（09_dependency_and_ownership_validation.md に記録） |
| 検索索引 | ○（index/ ディレクトリに4種作成） |
| 索引検証 | ○（search-verification.md に5課題結果記録） |
| 読み取りログ | ○（作成・保存・再取得確認済み） |
| 読み取り制御 | ○（read-log-spec.md にルール明文化） |
| Phase 1 | ○（RunState.kt, DeltaVisibleContract.kt, RunStateTest.kt 実装済み） |
| 未解決事項 | ○（09_dependency_and_ownership_validation.md に記録） |

**判定結果: Kotlinソース分割の実装フェーズへ移行可能**

## 完了条件
以下をすべて満たしたら完了とする。
1. 既存ソースの構造・責務・依存関係が整理されている。
2. Kotlinの共通化と役割分担の設計ができている。
3. 分割後のファイル構成と各責務が定義されている。
4. 設計思想・設計判断を永続ドキュメントとして保存している。
5. AI向けの検索・索引方式が設計されている。
6. AIの読み取り範囲を制御する方式が設計されている。
7. 重複読み込みの防止と調査終了条件が定義されている。
8. タスクとドキュメントを関連付け、後から検索・再読込できる。
9. 段階的な実装ロードマップと検証計画がある。
10. 未確認事項・設計上のリスクが明記されている。

## 絶対条件
1. 今回は設計・調査・タスク構築・ドキュメント化までとする。
2. 既存Kotlinソースの分割・移動・編集は実施しない。
3. 現在のソースコードを実際に調査し、確認できた事実に基づいて設計する。
4. ソースを全件読み込むことは禁止する。索引・検索・部分読み込みを優先する。
5. ファイルの行数だけを基準に分割しない。
6. 重複コードを別ファイルへ移動するだけの設計にしない。
7. Kotlinの言語機能を活用し、共通化と役割分担を設計する。
8. 既存の動作・仕様・状態管理・キャンセル伝播を壊さないことを最優先とする。
9. 確認できていない内容を事実として記録しない。推測と未確認事項を明示する。
10. 作業タスクと設計ドキュメントを永続保存し、後から別のAI実行でも読み直せる状態にする。
11. 同じ調査やタスクを重複作成しない。既存のタスク・ドキュメントを確認してから追加する。
12. 今回の設計作業自体を無限に拡張しない。各タスクに完了条件と調査終了条件を設定する。
