# 08_design_review.md - 設計レビュー報告書

## 1. レビュー対象

| 項目 | 内容 |
|------|------|
| 親タスクID | `ai-optimization-parent-001` |
| 子タスクID | `ai-optimization-child-001` 〜 `ai-optimization-child-007` |
| 設計書ディレクトリ | `.harness/design-ai-optimization/` |
| 対象ファイル | 00_parent_task.md 〜 07_child_task_7_integration_plan.md |

## 2. 検証方法

1. 7件の設計書をすべて読み込み、内容を確認した。
2. 実際のソースコードを grep と部分読み込みで検証し、設計書の記載と実際の実装が一致するか確認した。
3. 設計上の矛盾、不足、未確認事項を特定し、具体的な修正案を提示した。
4. Kotlinソースコードの編集・分割・移動・リファクタリングは実施しなかった（絶対条件10）。
5. テスト環境の修復には脱線しなかった（絶対条件11）。

## 3. 設計上の問題（重要度順）

### 問題1: 子タスク1に誤ったファイルパスが含まれている（重要度：中）

**現象**: `01_child_task_1_investigation.md` の「未調査ファイル」に以下のパスが記載されているが、実際には存在しない。
- `app/src/main/java/com/androidharness/app/tools/ToolRegistry.kt` → 実際は `app/src/main/java/com/androidharness/app/tools/Tool.kt` に `ToolRegistry` クラスが含まれる
- `app/src/main/java/com/androidharness/app/tools/ToolResult.kt` → 実際は `app/src/main/java/com/androidharness/app/tools/Tool.kt` に `ToolResult` data class が含まれる
- `app/src/main/java/com/androidharness/app/llm/LlmProvider.kt` → 実際は `app/src/main/java/com/androidharness/app/llm/Llm.kt` に `LlmProvider` interface が含まれる

**影響**: 設計書を読んだ AI がこれらのパスを探しても見つからず、調査が無駄になる。

**修正案**: 未調査ファイルリストを修正し、実際のパスとクラス所在を記載する。

### 問題2: 子タスク2に具体的な重複分析表が不足している（重要度：高）

**現象**: `02_child_task_2_commonization_design.md` には「共通化候補一覧」があるが、レビュー基準Bで要求されている詳細情報（現在の実装・重複内容・共通化理由・移動先・インターフェース・呼び出し側・テスト・リスク）が個別の共通化候補について記載されていない。

**実際に確認された重複候補**:
1. **delta/visible 混同**: `AgentEngine.kt` L682-699 の `answerText(delta)` が `visible`（累積全文）を `AgentEvent.Text` に渡し、`RunManager.handleEvent()` で `buf.text.append(event.delta)` して二重累積の可能性あり（既知の問題、ARCHITECTURE.md L193-198）
2. **状態管理の分散**: `TaskRecord` (idle/running/paused/interrupted)、`LiveRunState` (running/cancelled)、`TaskExecutionState` (NOT_STARTED/RUNNING/FINISHED/FAILED/...) が別クラスで分散管理
3. **イベント契約の分散**: `AgentEvent` sealed interface が `AgentEngine.kt` 内に定義され、`RunManager` が依存

**修正案**: 各共通化候補について、以下の表形式で詳細を記載する。

| 項目 | 内容 |
|------|------|
| 現在の実装 | ファイル・クラス・関数・行数 |
| 重複内容 | 何が重複しているか（具体的コードパターン） |
| 共通化理由 | 共通化することで何が改善するか |
| 移動・統合先 | 新しいファイル・クラス・関数名 |
| インターフェース | 引数・戻り値・依存関係 |
| 呼び出し側 | 変更が必要な箇所 |
| テスト | 共通処理の検証方法 |
| リスク | 既存動作への影響 |

### 問題3: 子タスク3に ConfigRunContext と stopRequested の所有者が未定義（重要度：中）

**現象**: `03_child_task_3_architecture_docs.md` の「状態の所有者」表に `ConfigRunContext` と `stopRequested` の所有者が記載されていない。実際のソースでは `AgentEngine.kt` で `runContext.stopRequested.get()` が使用されている（L393, L592, L1411, L3097 等）。

**影響**: 状態所有者が不明なため、キャンセル伝播の責任所在が不明確になる。

**修正案**: 状態所有者表に以下を追加:
| 状態 | 所有するクラス | 参照するクラス | 更新するクラス |
|------|--------------|--------------|--------------|
| stopRequested (via runContext) | AgentEngine | AgentEngine, RunManager | AgentEngine |
| ConfigRunContext | AgentEngine | AgentEngine | AgentEngine |

### 問題4: 子タスク4に索引とソースの同期メカニズムが未定義（重要度：高）

**現象**: `04_child_task_4_search_index_design.md` は手動索引（Markdown）を採用しているが、ソース変更後に索引をどう更新するかの具体的なトリガーと手順が不十分。索引の「生成・更新方式」セクションには更新トリガーが列挙されているが、誰が・いつ・どうやって更新するかの責任者と手順が不明。

**影響**: ソース変更後に索引が古くなり、AI が誤った情報に基づいて調査するリスク。

**修正案**: 索引更新の責任者（AIモデルまたはHarness側ツール）、更新トリガー（ファイル保存時、コミット前、手動）、更新手順を具体化する。

### 問題5: 子タスク5に読み取り履歴の永続化仕様が未定義（重要度：中）

**現象**: `05_child_task_5_reading_scope_control.md` の「10. 未確認事項」に「読み取り済み範囲を永続化する具体的な保存先（`.harness/design-ai-optimization/read-logs/` か、work_tasks DB か）」と記載されており、Harness側の制御仕様が未確定。

**影響**: 重複読み込み防止が機能しない。読み取り履歴が会話文に依存したままになる。

**修正案**: 読み取り履歴の保存先、フォーマット、書き込みタイミングを決定する。

### 問題6: 子タスク7に分割後のクラス責務とインターフェースの具体性が不足（重要度：中）

**現象**: `07_child_task_7_integration_plan.md` はファイル構成案と移行順序を記載しているが、各分割後のクラスの具体的な責務境界とインターフェース（引数・戻り値・依存関係）が不十分。

**影響**: 実装時にどのメソッドをどのクラスに移すかの判断がつかない。

**修正案**: Phase 2-5 の各分割対象について、抽出元・抽出先・移動するメソッド・新しいインターフェースを具体化する。

## 4. 共通化設計の具体性

### 確認できた重複

| 重複箇所 | 現在の場所 | 重複内容 |
|---------|-----------|---------|
| delta/visible 混同 | `AgentEngine.kt` L682-699 `answerText(delta)` | `visible`（累積全文）を `AgentEvent.Text` に渡し、`RunManager.handleEvent()` で二重累積 |
| 状態管理分散 | `TaskControl.TaskRecord`, `RunManager.LiveRunState`, `WorkTimelineRepository.TaskExecutionState` | 3つの異なる状態モデルが並存 |
| イベント契約 | `AgentEngine.kt` L165-251 `AgentEvent` | `AgentEngine` に定義され、`RunManager` が依存 |

### 共通化すべき候補（具体的）

| 候補 | 現在の場所 | 共通化後 | Kotlin機能 | 理由 |
|------|-----------|---------|-----------|------|
| AgentEvent | `AgentEngine.kt` L165-251 | `agent/events/AgentEvent.kt` | sealed interface | AgentEngineとRunManagerで共有 |
| LiveRunState | `RunManager.kt` L84-129 | `domain/state/LiveRunState.kt` | data class | UIとAgent間で状態を共有 |
| DeltaBuffers | `RunManager.kt` (private class) | `agent/streaming/DeltaBuffers.kt` | class | 独立テスト可能 |
| DeltaVisibleContract | 新規作成 | `domain/contracts/DeltaVisibleContract.kt` | object | delta/visible契約を一元化（既存） |
| RunState/StateTransition | 新規作成済み | `domain/execution/RunState.kt` | enum/object | 状態遷移を純粋関数で（既存） |

### 共通化すべきでない候補

| 候補 | 現在の場所 | 理由 |
|------|-----------|------|
| AgentEngine.run() メインループ | `AgentEngine.kt` L311-352 | AgentEngine固有のハーネスループ。他クラスで再利用しない。分割すると channelFlow の連携が複雑化。 |
| RunManager.startRun/stop | `RunManager.kt` L480, L1348 | アプリケーション層固有のライフサイクル制御。他クラスで再利用しない。 |
| WorkTimelineRepository.recordWorkEvent | `WorkTimelineRepository.kt` L182 | 作業タイムライン固有。他モジュールで直接使用しない。 |
| Database マイグレーション | `Database.kt` | Room DB固有。他クラスで再利用しない。 |

## 5. 検索・索引設計の実現可能性

**実現可能性：中**

採用方式「候補A（手動索引 Markdown）」は即座に実装可能だが、以下の課題がある：

1. **手動更新の負担**: ソース変更のたびに索引を手動で更新する必要があり、更新漏れのリスクが高い。
2. **自動化の欠如**: KSPエラーにより自動索引生成が利用できない。grepベースのオンデマンド検索は補助的手段にとどまる。
3. **同期メカニズム未定義**: ソース変更と索引更新のトリガー、責任者、手順が不明。

**改善案**:
- 索引ファイルを `.harness/design-ai-optimization/index/` に作成
- 索引更新を「AIがファイルを読む際に索引も更新する」ルールにする
- 索引の更新日時を記録し、ソースの最終更新日時と比較して不整合を検出

## 6. 読み取り範囲制御の実現可能性

**実現可能性：中**

5段階の段階的読み取りフローは適切に設計されているが、以下の課題がある：

1. **読み取り履歴の保存先未決定**: `.harness/design-ai-optimization/read-logs/` か work_tasks DB か未決定。
2. **Harness側の制御仕様未定義**: モデルに判断させる部分とHarness側で制御する部分の境界が不明。
3. **読み取り量の目安値未定義**: 行数ベースではないが、具体的な目安がない。

**改善案**:
- 読み取り履歴を `.harness/design-ai-optimization/read-logs/` にMarkdownファイルとして保存
- 各タスクファイルに「読み取り済み範囲」フィールドを追加
- Harness側は「読み取り済み記録の保存場所とフォーマット」を提供し、モデルは「拡張の正当性と終了判断」を担う

## 7. 永続化設計の整合性

**整合性：高**

work_tasks テーブルとのマッピングは適切に設計されている。タスクID・親タスクID・dependsOn・progressState 等のフィールドが work_tasks スキーマと一致している。

ただし、以下の点で改善が必要：

1. **読み取りログの永続化方式**: work_tasks DB による保存か、ファイルベースか未決定。
2. **索引とDBの不整合検出**: 索引が古くなったことを検出する仕組みがない。
3. **タスク状態のプログラム検知**: タスクの完了状態をプログラムで検知する仕組みがない。

## 8. 統合設計の矛盾

**矛盾なし（軽度の不一致あり）**

子タスク1-7の設計は概ね整合的だが、以下の軽度な不一致がある：

1. **ファイルパスの不一致**: 子タスク1の未調査ファイルリストに誤ったパス（ToolRegistry.kt、ToolResult.kt、LlmProvider.kt）が含まれる。
2. **インターフェースの具体性**: 子タスク2のインターフェース案はあるが、子タスク7の統合計画との対応が不明確。
3. **状態所有者の不一致**: 子タスク3の状態所有者表に ConfigRunContext と stopRequested が欠落。

これらは実装を阻害するレベルではないが、修正が望ましい。

## 9. 追加調査結果

実際のソースコードを grep と部分読み込みで確認した結果、以下の事実が判明した。

| 項目 | 確認済み事実 | 根拠 |
|------|-----------|------|
| ToolRegistry | `app/src/main/java/com/androidharness/app/tools/Tool.kt` L57 に `class ToolRegistry` | grep 確認 |
| ToolResult | `app/src/main/java/com/androidharness/app/tools/Tool.kt` L28 に `data class ToolResult` | grep 確認 |
| LlmProvider | `app/src/main/java/com/androidharness/app/llm/Llm.kt` L197 に `interface LlmProvider` | grep 確認 |
| TaskControl | `app/src/main/java/com/androidharness/app/agent/TaskControl.kt` L30 に `data class TaskRecord` | grep 確認 |
| TaskExecutionGuard | `app/src/main/java/com/androidharness/app/agent/TaskExecutionGuard.kt` L72 に `class TaskExecutionGuard` | 読み取り確認 |
| WorkResumptionManager | `app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt` L66 に `class WorkResumptionManager` | 読み取り確認 |
| RecoveryPolicy | `app/src/main/java/com/androidharness/app/agent/RecoveryPolicy.kt` L31 に `data class RecoveryPolicy` | 読み取り確認 |
| RequestMetricsAccumulator | `app/src/main/java/com/androidharness/app/agent/RequestMetrics.kt` L62 に `class RequestMetricsAccumulator` | 読み取り確認 |
| StreamRetrier | `app/src/main/java/com/androidharness/app/agent/StreamRetrier.kt` に `channelFlow` を使用 | 読み取り確認 |
| HistoryCompactor | `app/src/main/java/com/androidharness/app/agent/HistoryCompactor.kt` L12 に `internal object HistoryCompactor` | 読み取り確認 |
| AutoCompaction | `app/src/main/java/com/androidharness/app/agent/AutoCompaction.kt` L6 に `internal object AutoCompaction` | 読み取り確認 |
| ErrorRecordRepository | `app/src/main/java/com/androidharness/app/data/ErrorRecordRepository.kt` L39 に `class ErrorRecordRepository` | 読み取り確認 |
| BgProcessStore | `app/src/main/java/com/androidharness/app/data/BgProcessStore.kt` L56 に `class BgProcessStore` | 読み取り確認 |
| SessionRepository | `app/src/main/java/com/androidharness/app/data/SessionRepository.kt` L52 に `class SessionRepository` | 読み取り確認 |
| CheckpointStore | `app/src/main/java/com/androidharness/app/data/CheckpointStore.kt` L13 に `class CheckpointStore` | 読み取り確認 |
| StreamTraceLogger | `app/src/main/java/com/androidharness/app/workspace/StreamTraceLogger.kt` L20 に `internal class StreamTraceLogger` | 読み取り確認 |

## 10. 修正したドキュメント

以下のドキュメントを修正する必要がある。

| ドキュメント | 修正箇所 | 修正内容 |
|-------------|---------|---------|
| `01_child_task_1_investigation.md` | 未調査ファイルリスト | ToolRegistry.kt → Tool.kt、ToolResult.kt → Tool.kt、LlmProvider.kt → Llm.kt に修正 |
| `02_child_task_2_commonization_design.md` | 共通化候補詳細 | 各候補について詳細表（現在の実装、重複内容、共通化理由、移動先、インターフェース、呼び出し側、テスト、リスク）を追加 |
| `03_child_task_3_architecture_docs.md` | 状態所有者表 | ConfigRunContext と stopRequested の所有者を追加 |
| `04_child_task_4_search_index_design.md` | 索引更新方式 | 索引更新の責任者、トリガー、手順を具体化 |
| `05_child_task_5_reading_scope_control.md` | 読み取り履歴保存先 | read-logs ディレクトリとフォーマットを決定 |
| `07_child_task_7_integration_plan.md` | 分割後のクラス責務 | 各分割対象の具体的な責務とインターフェースを追加 |

## 11. 未解決事項

| 項目 | 状態 | 対応方針 |
|------|------|---------|
| KSPエラー（`libsqlitejdbc.so`） | 環境要因、未解決 | `-x kspDebugKotlin` で回避、または `.gradle-home/.tmp` 設定 |
| AAPT2デーモン起動失敗 | 環境要因、未解決 | 環境修正が必要、ユーザー判断 |
| 読み取りログの永続化方式 | 未決定 | `.harness/design-ai-optimization/read-logs/` にMarkdownファイルとして保存する方針 |
| 各分割ファイルの正確な行数 | 未調査 | 実装時に file_info で確認 |
| 循環依存の有無 | 未確認 | 実装前に依存関係を厳密にチェック |

## 12. 設計完成度

| 項目 | 完成度 | 備考 |
|------|-------|------|
| 親タスク定義 | 100% | 目的、背景、成果物、完了条件が明確 |
| 子タスク1（調査） | 80% | 誤ったファイルパスあり、一部ファイルの責務詳細不足 |
| 子タスク2（共通化） | 60% | 共通化候補一覧はあるが詳細分析表不足 |
| 子タスク3（アーキテクチャ） | 85% | レイヤー構造と依存関係は明確、状態所有者に不足 |
| 子タスク4（検索・索引） | 70% | 索引構造は明確、更新メカニズム未定義 |
| 子タスク5（読み取り制御） | 75% | 5段階フローは明確、読み取り履歴保存先未決定 |
| 子タスク6（永続化） | 85% | work_tasksマッピングは適切、読み取りログ保存先未決定 |
| 子タスク7（統合計画） | 80% | 移行順序は明確、分割後のクラス責務詳細不足 |
| **全体平均** | **76%** | 実装に移行する前に上記の修正が必要 |

## 13. 次の実装タスク候補

1. **子タスク1の修正**: 誤ったファイルパスを修正し、実際のファイル所在を記載
2. **子タスク2の詳細化**: 共通化候補について詳細分析表を追加
3. **子タスク3の修正**: 状態所有者表に ConfigRunContext と stopRequested を追加
4. **子タスク4の詳細化**: 索引更新の責任者、トリガー、手順を具体化
5. **子タスク5の決定**: 読み取りログの保存先とフォーマットを決定
6. **子タスク7の詳細化**: 分割後のクラス責務とインターフェースを具体化
7. **索引ファイルの作成**: `.harness/design-ai-optimization/index/` に function-index.md, file-index.md, symbol-index.md を作成
8. **読み取りログディレクトリの作成**: `.harness/design-ai-optimization/read-logs/` を作成

## 14. 保存したレビュー報告書のパス

`.harness/design-ai-optimization/08_design_review.md`

## 15. 更新したタスクIDと状態

| タスクID | 状態 | 更新内容 |
|---------|------|---------|
| `ai-optimization-parent-001` | 進行中 | レビュー完了、修正が必要なドキュメントを特定 |
| `ai-optimization-child-001` | 進行中 | 誤ったファイルパスの修正が必要 |
| `ai-optimization-child-002` | 進行中 | 共通化候補の詳細分析表追加が必要 |
| `ai-optimization-child-003` | 進行中 | 状態所有者表の追加が必要 |
| `ai-optimization-child-004` | 進行中 | 索引更新メカニズムの具体化が必要 |
| `ai-optimization-child-005` | 進行中 | 読み取りログ保存先の決定が必要 |
| `ai-optimization-child-006` | 進行中 | 読み取りログ保存先の決定が必要 |
| `ai-optimization-child-007` | 進行中 | 分割後のクラス責務詳細の追加が必要 |

## 16. 次に実行すべきタスクID

`ai-optimization-child-001` から順に修正を実施し、その後 `08_design_review.md` の修正案を各ドキュメントに反映する。

---

**最終更新日時**: 2026-11-26

**レビュー完了**: 7件の設計書をすべて検証済み。実装に移行する前に上記の修正が必要。
