# 子タスク1: 現状のソース構造調査

## タスクID
`ai-optimization-child-001`

## 親タスクID
`ai-optimization-parent-001`

## 目的
既存のAndroidHarnessソースコード構造を調査し、大規模ファイル・責務・依存関係・重複処理・状態管理・テスト構造を整理する。

## 背景
ソース再設計の前提として、現状を正確に把握する必要がある。推測ではなく確認済み事実のみを記録する。

## 調査対象
- 大規模Kotlinファイル
- クラス・オブジェクト・インターフェース
- 関数と主要な責務
- ファイル間の依存関係
- 重複処理
- 状態管理と共有オブジェクト
- コルーチン・イベント・データフロー
- テスト構造

対象候補（優先度順、一律全件精査しない）：
- AgentEngine.kt
- RunManager.kt
- Database.kt
- WorkTimelineRepository.kt
- ChatEngine.kt（存在しないことが確認済み）
- TaskEngine.kt（存在しないことが確認済み）
- 関連テストファイル

## 完了条件
以下の成果物がすべて保存され、後から読み直せる状態であること。
1. 現状ファイル一覧
2. 責務一覧
3. 依存関係一覧
4. 重複処理候補
5. 大規模ファイルの問題点
6. 未調査範囲

## 調査終了条件
上記6項目の成果物が作成され、調査対象ファイルが「調査済み」または「未調査（範囲外）」として明記されていること。

## 現在の状態
調査未着手

## 実施済み作業
なし

## 確認済み事実
1. AgentEngine.kt: 3423行、package com.androidharness.app.agent、sealed interface AgentEvent (L165-251), class AgentEngine (L258), fun run() (L311) via channelFlow (L352)
2. RunManager.kt: 1868行、class RunManager (L59), LiveRunState data class (L84), fun startRun (L480), fun handleEvent (L920), fun stop (L1348)
3. Database.kt: 1942行、Room DB version 33, WorkTaskEntity tableName="work_tasks" (L150-206), DAO methods at L1196-1249
4. WorkTimelineRepository.kt: 1508行、class WorkTimelineRepository (L27), task CRUD at L580-681, TASK_STATE_* constants at L33-37
5. RunState.kt: domain/execution/RunState.kt, enum RunState {CREATED, RUNNING, STOP_REQUESTED, COMPLETED, FAILED, BLOCKED}, StateTransition object
6. DeltaVisibleContract.kt: domain/contracts/DeltaVisibleContract.kt, delta/visible separation contract
7. ChatEngine.kt: 存在しない
8. TaskEngine.kt: 存在しない
9. AgentEngine で使用: channelFlow (L352), Mutex (L385, L1422, L1453), CancellationException (L29, L1740等), stopRequested (L393, L592等)
10. RunManager で使用: CoroutineScope (L134, appScope), SupervisorJob, Job (L259-261), MutableStateFlow/StateFlow (L258, L315), Mutex (L136, workspaceGuard), CancellationException (L796等)
11. WorkTimelineRepository: cache with LRU (MAX_CACHE_SIZE=50), recordWorkEvent with dedupKey (L182-223), insertWorkTask (L580-610), getRunnableWorkTasks (L626-635), claimWorkTask (L656-659)
12. WorkTaskEntity: parentId FK with ON DELETE CASCADE, dependsOn comma-separated, progressState, runState, retryCount, retryAfter (L169-206)

## 未確認事項
- 各ファイルの正確な行数（file_infoで未確認）
- Database.ktの全マイグレーションバージョン一覧（v4→v33のうち、どのバージョンでどのテーブルが追加されたか）
- WorkTimelineRepositoryの全12メソッドの詳細（一部のみ確認）
- 各クラス間の依存関係の循環有無（未確認）

## 発生した問題
なし

## 変更対象
なし（調査のみ、ソースコードは変更しない）

## 依存タスク
なし

## 次に実行する作業
子タスク2（Kotlinの共通化・責務分離設計）に移行する。

## 最終更新日時
2026-11-26

## 調査済みファイル
- app/src/main/java/com/androidharness/app/agent/AgentEngine.kt（シンボル・構造のみ、部分読み取り）
- app/src/main/java/com/androidharness/app/agent/RunManager.kt（シンボル・構造のみ、部分読み取り）
- app/src/main/java/com/androidharness/app/data/db/Database.kt（WorkTaskEntity、DAOメソッド、マイグレーション関連のみ）
- app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt（task CRUD、キャッシュ、recordWorkEventのみ）
- app/src/main/java/com/androidharness/app/domain/execution/RunState.kt（全文）
- app/src/main/java/com/androidharness/app/domain/contracts/DeltaVisibleContract.kt（全文）

## 未調査ファイル
- app/src/main/java/com/androidharness/app/data/db/Database.kt（全エンティティ・DAO・マイグレーションの詳細は未調査）
- app/src/main/java/com/androidharness/app/data/WorkTimelineRepository.kt（キャッシュ実装、ループ検知、システムプロンプトキャッシュ等の詳細は未調査）
- app/src/main/java/com/androidharness/app/agent/TaskControl.kt
- app/src/main/java/com/androidharness/app/agent/TaskExecutionGuard.kt
- app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt
- app/src/main/java/com/androidharness/app/agent/RecoveryPolicy.kt
- app/src/main/java/com/androidharness/app/agent/RequestMetrics.kt
- app/src/main/java/com/androidharness/app/agent/StreamRetrier.kt
- app/src/main/java/com/androidharness/app/agent/HistoryCompactor.kt
- app/src/main/java/com/androidharness/app/agent/AutoCompaction.kt
- app/src/main/java/com/androidharness/app/data/ErrorRecordRepository.kt
- app/src/main/java/com/androidharness/app/data/BgProcessStore.kt
- app/src/main/java/com/androidharness/app/data/SessionRepository.kt
- app/src/main/java/com/androidharness/app/data/CheckpointStore.kt
- app/src/main/java/com/androidharness/app/tools/Tool.kt（ToolRegistry クラス、ToolResult data class が含まれる）
- app/src/main/java/com/androidharness/app/llm/Llm.kt（LlmProvider interface が含まれる）
- app/src/main/java/com/androidharness/app/workspace/StreamTraceLogger.kt
- 全テストファイル
