# 実装タスク: Phase 1 - AgentEvent独立ファイル化とイベント契約維持

## タスクID
`ai-optimization-child-008`

## 親タスクID
`ai-optimization-parent-001`

## 作業目的
AgentEvent の sealed interface 定義を AgentEngine.kt から独立ファイルに移動し、イベント契約を維持したまま AgentEngine の責務を縮小する。

## 変更対象
- 作成: `app/src/main/java/com/androidharness/app/agent/events/AgentEvent.kt`
- 削除対象: `app/src/main/java/com/androidharness/app/agent/AgentEngine.kt` 内の `sealed interface AgentEvent` 定義（L165-251）
- 修正対象: `AgentEngine.kt` の import 文（AgentEvent を参照するため）

## 変更禁止範囲
- イベントの種類・プロパティ名・型・nullable/non-null契約の変更
- イベント生成順序・送信方式の変更
- sealed 構造・可視性の変更
- RunManager の大規模分割、DeltaBuffers/SystemPromptBuilder/RunLifecycle/RunEventHandler の抽出
- Database の分割、DB スキーマ・Migration 変更
- stopRequested や CoroutineScope/Job の所有者変更
- ストリーミング処理の仕様変更
- 無関係なバグ修正やコード整形

## 事前確認事項
1. AgentEvent の定義位置: AgentEngine.kt L165-251（確認済み）
2. delta/visible契約: AgentEvent.Text は delta のみ（visibleを含まない）（確認済み）
3. RunManager.handleEvent(): event.delta を DeltaBuffers に蓄積、LiveRunState で visible を管理（確認済み）
4. AgentEvent.Text で visible を渡す既知問題: answerText(delta) で fileBlocks?.feed(delta) の結果を visible として emit（L710）。今回は修正せず記録のみ
5. 停止伝播: AgentEngine の runContext.stopRequested、RunManager.stop() からの伝達経路（確認済み、変更不要）
6. 依存する型の場所: ToolCallData (tools/Tool.kt), ToolResult (tools/Tool.kt), ChatMessage (core/Models.kt), LiveCodeDraft (agent/LiveCode.kt), ThinkingTiming (agent/ThinkingTiming.kt), ContextEstimate (agent/AgentEngine.kt), ApprovalRequest/QuestionRequest/EnvironmentRequest (agent/AgentEngine.kt), PackageInstallStatus (data/env/)

## 完了条件
- AgentEvent が独立ファイル（agent/events/AgentEvent.kt）になっている
- 循環依存を発生させていない
- 全イベント定義・プロパティ・型が維持されている
- 全生成箇所・受信箇所が解決できる
- delta/visible契約が変化していない
- コンパイル結果を確認・記録
- 関連テストの結果を記録
- 無関係な変更が混入していない
- タスクと作業ログを保存
- 保存した成果物を再取得できる

## 検証方法
- `compileDebugKotlin` で Kotlin コンパイルを実行
- 成功・失敗・実行不能を区別して報告
- AAPT2/KSP 環境エラーが発生した場合は、Kotlin コンパイル成功とテスト成功を混同しない

## 成果物
- `app/src/main/java/com/androidharness/app/agent/events/AgentEvent.kt`（新規作成）
- `.harness/design-ai-optimization/implementation/phase-1-agent-event.md`（作業報告）
- `.harness/design-ai-optimization/read-logs/readlog-ai-optimization-child-008-001.md`（読み取りログ）
- 索引ファイルの更新（file-index.md, symbol-index.md, flow-index.md）

## 未解決事項
- AgentEvent.Text に visible（累積全文）が渡される既知問題（L710）：今回は修正せず、次の実装フェーズで対応
- ApprovalRequest/QuestionRequest/EnvironmentRequest/ContextEstimate が AgentEngine.kt に定義されており、AgentEvent.kt からはインポートが必要

## 次の実装対象
- DeltaBuffers の責務分離（RunManager から agent/streaming/ へ）
- RunManager のイベント処理分離（RunEventHandler の抽出）
- SystemPrompt 生成処理の分離

## 最終更新日時
2026-11-26

## 完了状態
実装前（事前調査完了、実装未着手）
