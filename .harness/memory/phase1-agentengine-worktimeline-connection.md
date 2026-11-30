# Phase 1 完了チェックポイント — AgentEngine と Work Timeline の実接続

## 完了日
2026-11-26

## 実施した変更
1. **RunManager.kt** に `WorkTimelineRepository` をコンストラクタ注入（`private val workTimelineRepository: WorkTimelineRepository`）
2. **RunManager.kt** `handleEvent` に作業イベント記録を追加：
   - `ToolStarted` → `recordWorkEvent("tool_started", ...)`（dedupKey=`tool_started|sessionId|callId`）
   - `ToolFinished` → `recordWorkEvent("tool_finished", ...)`（success/failure、dedupKey=`tool_finished|sessionId|callId`）
   - `Error` → `recordWorkEvent("error", ...)`（dedupKey=`error|sessionId|turnId|hash`）
   - `Finished` → `recordWorkEvent("finished", ...)` + `finishWorkSession(sessionId)`（セッション完了明示）
3. **HarnessApp.kt** `RunManager(` 生成に `workTimelineRepository = workTimeline` を追記

## 検証結果
- `:app:compileDebugKotlin` **BUILD SUCCESSFUL**（Kotlin 構文・型チェック通過、警告のみ）
- `:app:testDebugUnitTest` **実行不可**（AAPT2 デーモン起動失敗＝環境要因、コード変更によらない）
- KSP エラー (`libsqlitejdbc.so`) は既知の環境問題。`-x kspDebugKotlin` で回避してコンパイル成功

## 未解決の問題
- テスト実行は AAPT2 環境要因でブロック。実機または AAPT2 が動作する環境で WorkTimelineRepositoryTest を実行必要。
- タスク単位の実行レコード（`recordExecutionEvent` / `markWorkTaskRunning`）は ToolCallData にタスク ID がないため未実装。Phase 2 で紐付け仕様を策定。

## 次に実行する作業
Phase 2：未完了作業の検出と再開指示（`getUnfinishedWorkTasks()` / `getRunnableWorkTasks()` を活用）

## 設計上の決定事項
- dedupKey による重複防止は WorkTimelineRepository.recordWorkEvent の既存仕様を活用
- Finished イベントは常に "finished" イベントを記録し finishWorkSession でセッション完了を明示（完了済み作業が未完了として誤認されないよう）
- ロジック変更と大規模ファイル分割を同時に行わない方針を遵守（RunManager のみ変更、ファイル分割なし）

## 過去に失敗した方法とその理由
- `./gradlew` 直接実行：実行権限不足 → `bash gradlew` で実行
- `java.io.tmpdir` 存在しないディレクトリ：`.gradle-home/.tmp` を作成して `-Djava.io.tmpdir=` で指定
- KSP `libsqlitejdbc.so` ロード失敗：`-x kspDebugKotlin` でスキップして compileDebugKotlin のみ実行
- テスト実行：AAPT2 デーモン起動失敗でブロック（環境要因、回避策未特定）
