# AndroidHarness PROJECT_INDEX

AndroidHarness コード再設計・段階的リファクタリング計画の全体索引。

このファイルは、AIがプロジェクトを理解し、正確に作業するための**最短経路の入り口**です。
毎回プロジェクト全体を読み直すのではなく、まずここから必要な情報の場所を特定してください。

---

## 1. ワークスペース概要

| 項目 | 値 |
|---|---|
| ワークスペースパス | `/storage/emulated/0/Android/data/com.androidharness.app/files/workspace` |
| メインブランチ | `main` (origin/main より ahead 2) |
| 未コミット変更 | 21ファイル（変更14 + 新規7） |
| 主要言語 | Kotlin (Jetpack Compose) |
| ビルドツール | Gradle 9.7.0 (wrapper), JDK 21.0.13.1 |
| Android SDK | API 37 (compileSdk) |
| デバイス | Android 17, API 37, MemTotal 11.6GB |

---

## 2. ドキュメント一覧（AI向け情報構造）

| ドキュメント | パス | 用途 | 更新頻度 |
|---|---|---|---|
| **PROJECT_INDEX** (本ファイル) | `.harness/PROJECT_INDEX.md` | 全体索引・入り口 | 低 |
| **ARCHITECTURE** | `.harness/ARCHITECTURE.md` | アーキテクチャと依存関係 | 中 |
| **SPECIFICATIONS** | `.harness/SPECIFICATIONS.md` | 主要機能の仕様 | 中 |
| **ENVIRONMENT** | `.harness/ENVIRONMENT.md` | 開発環境情報（パス、バージョン等） | 中 |
| **COMMANDS** | `.harness/COMMANDS.md` | 実証済みコマンド一覧 | 中 |
| **BUILD_RULES** | `.harness/BUILD_RULES.md` | ビルド方法と制約 | 中 |
| **TEST_RULES** | `.harness/TEST_RULES.md` | テスト方法と制約 | 中 |
| **TROUBLESHOOTING** | `.harness/TROUBLESHOOTING.md` | 既知の問題と解決方法 | 高 |
| **デザイン判断** | `.harness/decisions/` | 設計判断とその理由 | 低 |

---

## 3. 調査レポート・メモ（既存）

| ファイル | パス | 内容 |
|---|---|---|
| ワークスペース分析レポート | `.harness/memory/workspace-analysis.md` | コードベース構造、巨大ファイル、依存関係、イベント契約、状態管理 |
| パッケージ構成案 | `.harness/memory/package-proposal.md` | 新パッケージ構成、移行計画、段階別完了条件 |
| Work Timeline状態 | `.harness/memory/work-timeline.md` | Work Timeline機能の進捗、未完了作業 |
| AIループ検知調査 | `.harness/memory/loop-detection-investigation.md` | ループ検知・時間認識・再試行制御の既存実装 |
| Gradleビルドチェックポイント | `.harness/memory.md` | ビルド失敗の原因特定、修正方針、次の作業 |

---

## 4. 現在のコード構造（要約）

### 主要パッケージ（`app/src/main/java/com/androidharness/app/`）

| ディレクトリ | 説明 |
|---|---|
| `agent/` | エージェント実行エンジン（AgentEngine, RunManager, TaskControl等） |
| `data/` | データリポジトリ、DB、Roomエンティティ |
| `tools/` | ツール（シェル、ファイル操作等） |
| `ui/` | Jetpack Compose UI |
| `core/` | コアモデル（ChatMessage, Role, Diff等） |
| `llm/` | LLMプロバイダ、ストリーミングイベント |
| `workspace/` | ワークスペースファイルシステム |
| `automation/` | 自動化ワーカー |
| その他 | browser, chatgpt, config, github, local, plugins, reminders, repomap, router, skills, telegram, terminal |

### 巨大ファイル（3423行以上）

| ファイル | 行数 | 主要責務 |
|---|---|---|
| `agent/AgentEngine.kt` | 3423 | ハーネスループ、イベント契約(AgentEvent)、ストリーミング、ツール実行、コンパクション、システムプロンプト生成 |
| `agent/RunManager.kt` | 1868 | 実行ライフサイクル、LiveRunState、イベント処理(handleEvent)、承認/質問解決、巻き戻し/アンドゥ |
| `data/db/Database.kt` | 1940 | Room DB、エンティティ、DAO、マイグレーション |
| `data/WorkTimelineRepository.kt` | 1476 | 作業タイムラインCRUD、タスク実行状態、ループ検知、キャッシュ |

---

## 5. 5つの設計原則

1. **責務の分離**: 1クラスに複数の異なる責務を集中させない
2. **依存方向の統一**: Presentation > Application > Domain > Infrastructure の単方向依存
3. **状態管理の一元化**: 実行単位の状態と遷移ルールを明確に定義
4. **イベント契約の統一**: deltaとvisibleを混同しない、イベント名・データ・発行者・受信者を統一
5. **テスト可能性**: DeltaBuffers、停止判定、イベント変換、状態遷移等を独立してテスト可能

---

## 6. AIの作業開始時の標準手順

作業開始時は、毎回以下の順序で確認する：

1. **PROJECT_INDEX.md** から必要な情報の場所を特定する
2. 現在の作業状態と未完了事項を確認する（`.harness/memory.md` 等）
3. 関連する仕様書を読む（`ARCHITECTURE.md`, `SPECIFICATIONS.md` 等）
4. **ENVIRONMENT.md** で実行環境を確認する（パス、バージョン等）
5. **COMMANDS.md** で実行可能なコマンドを確認する
6. 対象ソースと関連テストを調べる
7. 既知の調査結果・失敗・禁止事項を再利用する

**毎回プロジェクト全体を読み直すことは禁止。**

---

## 7. 未コミット変更（保持必須）

未コミットの変更は**破棄しない**。以下は保全対象：

- `app/src/main/java/com/androidharness/app/HarnessApp.kt`
- `app/src/main/java/com/androidharness/app/agent/AgentEngine.kt`
- `app/src/main/java/com/androidharness/app/agent/HistoryCompactor.kt`
- `app/src/main/java/com/androidharness/app/agent/RunManager.kt`
- `app/src/main/java/com/androidharness/app/agent/StreamRetrier.kt`
- `app/src/main/java/com/androidharness/app/agent/TaskControl.kt`
- `app/src/main/java/com/androidharness/app/data/BgProcessStore.kt`
- `app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt`
- `app/src/main/java/com/androidharness/app/data/db/Database.kt`
- `app/src/main/java/com/androidharness/app/tools/BgShell.kt`
- `app/src/main/java/com/androidharness/app/ui/AppNav.kt`
- `app/src/main/java/com/androidharness/app/ui/buildtest/BuildTestScreen.kt`
- `app/src/main/java/com/androidharness/app/ui/chat/ChatViewModel.kt`
- `app/src/main/java/com/androidharness/app/ui/settings/DiagnosticReport.kt`
- `app/src/main/java/com/androidharness/app/ui/settings/TroubleshootingSection.kt`
- `app/src/test/java/com/androidharness/app/data/WorkTimelineRepositoryTest.kt`
- `gradle.properties`

新規ファイル（untracked）：
- `agent/RecoveryPolicy.kt`, `agent/RequestMetrics.kt`, `agent/TaskExecutionGuard.kt`, `agent/WorkResumptionManager.kt`
- `automation/ResumptionWorker.kt`
- `data/ErrorRecordRepository.kt`
- `workspace/StreamTraceLogger.kt`
- テスト: `agent/DeltaBuffersTest.kt`, `agent/RateLimitObservationTest.kt`, `agent/RequestMetricsTest.kt`, `agent/StreamRetrierCountingTest.kt`, `agent/WorkResumptionManagerTest.kt`, `data/WorkRateLimitIntegrityTest.kt`

---

## 8. 禁止事項

- 全面書き換え
- 目的のないファイル分割
- 無関係な機能変更
- 未コミット変更の破棄
- 検証していない変更の積み重ね
- 同じ調査の繰り返し
- grepタイムアウト後の同一検索の反復
- ユーザーへのソースコード貼り付け要求
- ユーザーへのTermuxでの手動調査要求

---

## 9. Phase 1 進捗（状態・イベント契約）

### 実装済み（新規ファイル追加、既存コード未変更）

| ファイル | パス | 内容 |
|---|---|---|
| RunState | `app/src/main/java/com/androidharness/app/domain/execution/RunState.kt` | 実行状態列挙（CREATED, RUNNING, STOP_REQUESTED, COMPLETED, FAILED, BLOCKED）と StateTransition 遷移ルール |
| DeltaVisibleContract | `app/src/main/java/com/androidharness/app/domain/contracts/DeltaVisibleContract.kt` | delta（今回チャンク）/visible（累積全文）のイベント契約規約 |
| RunStateTest | `app/src/test/java/com/androidharness/app/domain/execution/RunStateTest.kt` | RunState/StateTransition の独立テスト（16ケース） |

### 検証状況

| 項目 | 状態 | 備考 |
|---|---|---|
| 3ファイルのソース確認 | 完了 | 実際のファイルを読み取り確認 |
| AgentEngine/RunManager イベント契約照合 | 完了 | AgentEngine.kt L691-696 で visible を Text に発行、RunManager.kt L948 で delta として受信（契約不一致を実コードで確認） |
| テスト作成 | 完了 | RunStateTest.kt 16テストケース |
| テスト実行成功 | 未 | KSP エラー（`UnsatisfiedLinkError: libsqlitejdbc.so`）により `:app:testDebugUnitTest` がブロック |
| コンパイル検証 | 未 | KSP エラーにより `:app:compileDebugKotlin` に到達不可 |

### KSP エラー（ベースラインからの既知問題）

- 根本原因: `libsqlitejdbc.so` ネイティブライブラリのロード失敗（`UnsatisfiedLinkError`）
- `.gradle-home/.tmp` を `java.io.tmpdir` に設定したことで、SQLite JDBC がネイティブライブラリを `.tmp` に展開し、Android のリンク名前空間制約により JVM からアクセス不可
- KSP が SQLite をキャッシュ管理に使用しているため、KSP が `ExceptionInInitializerError` で失敗
- 環境/ビルド設定の問題であり、コード変更によるものではない
- プロセス37（過去）では `:app:compileDebugKotlin` 成功実績あり

### 10. 次の作業

1. KSP エラーの回避または環境修正（ユーザー判断が必要な場合あり）
2. テスト実行（RunStateTest）
3. 反復停止機構の設計・実装（ユーザーからの最優先課題）
4. ARCHITECTURE.md の作成
5. ENVIRONMENT.md の作成
6. COMMANDS.md の作成
7. 最終的な段階別移行計画の提示

---

**最終更新**: 2026-11-25
