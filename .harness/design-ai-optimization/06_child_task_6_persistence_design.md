# 子タスク6: 永続ドキュメント・作業状態管理設計

## タスクID
`ai-optimization-child-006`

## 親タスクID
`ai-optimization-parent-001`

## 目的
会話履歴だけに作業状態を依存させない。設計書・索引・調査結果・作業タスクを永続保存し、再開時に親タスク・子タスク・設計書・直近の調査結果を読み直せるようにする。

## 背景
作業状態が会話文に依存し、再開時に同じ調査を繰り返す問題を解決する。タスクには最低限、タスクID・親タスクID・目的・背景・完了条件・現在の状態・実施済み作業・確認済み事実・未確認事項・発生した問題・変更対象・依存タスク・次に実行する作業・最終更新日時を保持する。

## 完了条件
以下の成果物がすべて保存されていること。
1. ドキュメント保存場所
2. タスクとドキュメントの関連付け方式
3. 再開時の読み込み手順
4. 更新履歴・変更履歴の管理方法

## 調査終了条件
上記4項目の設計書が保存され、実際にタスクとドキュメントが関連付けられ、後から検索・再読込できる状態であること。

## 現在の状態
設計未着手

## 実施済み作業
なし

## 確認済み事実
1. 既存のタスク管理は work_tasks テーブル（Room DB）で実装済み（Database.kt L150-206, WorkTimelineRepository.kt L580-681）
2. WorkTaskEntity は parentId, dependsOn, progressState, runState, phase, title, purpose, completionCondition, verificationMethod 等を持つ
3. WorkTimelineRepository は insertWorkTask, getWorkTask, getWorkTasks(parentId), getUnfinishedWorkTasks, getRunnableWorkTasks, claimWorkTask, updateWorkTaskProgress 等を提供
4. 既存の `.harness/memory.md` と `.harness/memory/*.md` トピックファイルがプロジェクトメモリとして機能
5. 既存の `.harness/` 直下に ARCHITECTURE.md, PROJECT_INDEX.md, SPECIFICATIONS.md, ENVIRONMENT.md, COMMANDS.md, BUILD_RULES.md, TEST_RULES.md, TROUBLESHOOTING.md が存在
6. 既存の `.harness/decisions/` に設計判断記録が存在
7. 今回の作業用ディレクトリ `.harness/design-ai-optimization/` を作成済み

## 未確認事項
- work_tasks DB に今回の設計タスクを実際に挿入する方法（KSPエラーでテスト実行不可のため、DB挿入は手動SQLまたはアプリ起動時の処理が必要）
- 読み取りログ（読み取り範囲記録）の永続化方式（DB または ファイル）

## 発生した問題
なし

## 変更対象
なし（設計のみ、ソースコードは変更しない）

## 依存タスク
子タスク1〜5が完了していること

## 次に実行する作業
子タスク7（統合設計・移行計画）に移行する。

## 最終更新日時
2026-11-26

---

# 永続ドキュメント・作業状態管理設計書

## 1. ドキュメント保存場所

| カテゴリ | 保存場所 | 説明 |
|---------|---------|------|
| 親タスク定義 | `.harness/design-ai-optimization/00_parent_task.md` | 親タスクの目的、背景、成果物、完了条件 |
| 子タスク定義 | `.harness/design-ai-optimization/01_child_task_*.md` | 各子タスクの詳細 |
| アーキテクチャ設計書 | `.harness/design-ai-optimization/03_child_task_3_architecture_docs.md` | 設計思想・アーキテクチャ |
| 索引 | `.harness/design-ai-optimization/index/` | 機能・ファイル・シンボル・呼び出し関係・データフロー・テスト索引 |
| 読み取りログ | `.harness/design-ai-optimization/read-logs/` | AIの読み取り範囲記録 |
| 既存設計書 | `.harness/ARCHITECTURE.md` | 既存のアーキテクチャドキュメント |
| 既存プロジェクト索引 | `.harness/PROJECT_INDEX.md` | 既存の全体索引 |
| 既存メモリ | `.harness/memory.md`, `.harness/memory/*.md` | 既存のプロジェクトメモリ |
| 既存判断記録 | `.harness/decisions/*.md` | 既存の設計判断記録 |

## 2. タスクとドキュメントの関連付け方式

### 2.1 タスクID命名規則
- 親タスク: `ai-optimization-parent-001`
- 子タスク: `ai-optimization-child-001` 〜 `ai-optimization-child-007`
- 関連ドキュメントファイル: `00_parent_task.md`, `01_child_task_1_investigation.md`, … 

### 2.2 タスクとドキュメントのマッピング

| タスクID | 関連ドキュメントファイル |
|---------|----------------------|
| ai-optimization-parent-001 | `00_parent_task.md` |
| ai-optimization-child-001 | `01_child_task_1_investigation.md` |
| ai-optimization-child-002 | `02_child_task_2_commonization_design.md` |
| ai-optimization-child-003 | `03_child_task_3_architecture_docs.md` |
| ai-optimization-child-004 | `04_child_task_4_search_index_design.md` |
| ai-optimization-child-005 | `05_child_task_5_reading_scope_control.md` |
| ai-optimization-child-006 | `06_child_task_6_persistence_design.md` |
| ai-optimization-child-007 | `07_child_task_7_integration_plan.md` |

### 2.3 索引からの逆引き
`index/file-index.md` には、各タスクIDに関連するドキュメントファイルパスを記録する。

## 3. 再開時の読み込み手順

作業再開時は、以下の順序で読み込む。

### ステップ1: 親タスクを読む
`.harness/design-ai-optimization/00_parent_task.md` を読み、プロジェクト全体の目的と進捗を確認する。

### ステップ2: 現在の子タスクを特定する
完了条件が満たされていない子タスクを特定する。`index/task-index.md` または各タスクファイルの「現在の状態」を確認。

### ステップ3: 対象子タスクを読む
該当する `01_child_task_*.md` を読み、目的・完了条件・現在の状態・実施済み作業・確認済み事実・未確認事項を確認する。

### ステップ4: 関連設計書を読む
必要に応じて、子タスクから参照される設計ドキュメント（03_architecture_docs.md等）を読む。

### ステップ5: 読み取りログを確認する
`.harness/design-ai-optimization/read-logs/` 配下の読み取りログを確認し、既に読んだ範囲を把握する。

### ステップ6: 作業を再開する
「次に実行する作業」に従って作業を続行する。

## 4. 更新履歴・変更履歴の管理方法

### 4.1 各タスクファイルの更新
タスクファイルには「最終更新日時」フィールドを持ち、作業のたびに更新する。

### 4.2 変更履歴の記録
重要な変更（設計判断の変更、完了条件の変更等）は、`.harness/decisions/` 配下に日付付きのファイルとして記録する。

### 4.3 タスクの状態遷移
| 状態 | 意味 |
|------|------|
| 未着手 | 作業を開始していない |
| 進行中 | 作業を実施中 |
| 完了 | 完了条件をすべて満たした |
| 保留 | 一時的に中断している |

### 4.4 タスクDB (work_tasks) への反映
将来的に、これらのタスク定義を work_tasks DB に挿入する場合は、以下のフィールドをマッピングする。

| タスクファイルのフィールド | work_tasks カラム |
|-------------------------|-----------------|
| タスクID | id |
| 親タスクID | parentId |
| 目的 | title / purpose |
| 背景 | purpose |
| 完了条件 | completionCondition |
| 現在の状態 | progressState |
| 実施済み作業 | (メタデータまたは関連ドキュメント) |
| 確認済み事実 | (メタデータまたは関連ドキュメント) |
| 未確認事項 | (メタデータまたは関連ドキュメント) |
| 発生した問題 | (メタデータまたは関連ドキュメント) |
| 変更対象 | (メタデータまたは関連ドキュメント) |
| 依存タスク | dependsOn |
| 次に実行する作業 | (メタデータまたは関連ドキュメント) |
| 最終更新日時 | updatedAt |

## 5. 重複タスクの防止

新しいタスクを作成する前に、以下を確認する。

1. 既存のタスクファイル（`.harness/design-ai-optimization/` 配下）に同様の目的のタスクがないか
2. 既存の work_tasks DB タスクに同様の目的のタスクがないか
3. 既存の設計書に同様の内容が記載されていないか

重複が見つかった場合は、新規作成せず既存タスクを更新する。

## 6. 未確認事項

- work_tasks DB へのタスク挿入を自動化するかどうか（今回は手動ドキュメントファイルとして保存）
- タスクの完了状態をプログラムで検知する仕組み

## 7. 決定事項

| 項目 | 決定内容 |
|------|---------|
| 読み取りログの保存先 | `.harness/design-ai-optimization/read-logs/` |
| 読み取りログのフォーマット | Markdown（1ファイル＝1タスクの読み取り記録） |

## 次に実行する作業
子タスク7（統合設計・移行計画）に移行する。

## 最終更新日時
2026-11-26
