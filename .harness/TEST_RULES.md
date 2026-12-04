# AndroidHarness TEST_RULES

テスト方法と制約。実際に確認した環境に基づき記載。

---

## 1. テストコマンド

### 1.1 全ユニットテスト実行

```bash
cd /storage/emulated/0/Android/data/com.androidharness.app/files/workspace
export GRADLE_USER_HOME="$PWD/.gradle-home"
export ANDROID_HOME=/data/user/0/com.androidharness.app/files/linux/home/android-sdk
bash gradlew :app:testDebugUnitTest
```

### 1.2 特定テストクラスのみ実行

```bash
bash gradlew :app:testDebugUnitTest --tests "com.androidharness.app.agent.DeltaBuffersTest"
```

### 1.3 特定パッケージのテスト実行

```bash
bash gradlew :app:testDebugUnitTest --tests "com.androidharness.app.data.*"
```

---

## 2. テストディレクトリ構造

| ディレクトリ | 主要テストクラス |
|---|---|
| `app/src/test/java/com/androidharness/app/agent/` | DeltaBuffersTest, WorkResumptionManagerTest, RequestMetricsTest, StreamRetrierTest, TaskControlTest, RetryPolicyTest, HistoryCompactorTest, AutoCompactionTest, ChatContextPolicyTest, ContextHygieneTest 等 |
| `app/src/test/java/com/androidharness/app/data/` | WorkTimelineRepositoryTest, CheckpointStoreTest, SessionRepositoryTest, WorkRateLimitIntegrityTest, ChatBackupTest, MemoryBackupTest 等 |
| `app/src/test/java/com/androidharness/app/ui/` | 等 (UI関連テスト) |
| `app/src/test/java/com/androidharness/app/tools/` | 等 (ツール関連テスト) |

---

## 3. テスト実行の制約

| 制約 | 内容 |
|---|---|
| メモリ | テスト実行も `-Xmx2g` 制約内で行う |
| 実行時間 | デバイス上のテストは時間がかかる場合がある。特定クラスのみ実行すると高速 |
| 依存関係 | テストクラスが独立していることを確認してから実行 |
| 失敗時 | テスト失敗の原因がビルドエラーかテストロジックかを区別する |

---

## 4. 独立実行可能なテスト（原則5に基づく）

| テスト対象 | テストクラス | 独立実行 | 備考 |
|---|---|---|---|
| DeltaBuffers | DeltaBuffersTest | ○ | スタンドアロンヘルパーでテスト |
| ストリームリトライ | StreamRetrierTest | ○ | 純粋ロジック |
| リクエストメトリクス | RequestMetricsTest | ○ | 純粋データクラス |
| タスク制御 | TaskControlTest | ○ | TaskControlStore ファイル永続化 |
| 作業再開 | WorkResumptionManagerTest | ○ | WorkResumptionDeps フェイク実装使用 |
| 作業タイムライン | WorkTimelineRepositoryTest | ○ | ProxyモックDAO 使用 |

---

## 5. テスト結果の記録

テスト実行後は以下を記録する：

- 実行コマンド
- 成功/失敗
- 失敗したテストクラスとメソッド
- エラーメッセージ
- 最終確認日時

記録先: `.harness/memory.md` または `.harness/TROUBLESHOOTING.md`

---

## 6. テスト命名規則

| 規則 | 内容 |
|---|---|
| テストメソッド名 | 日本語のバッククォート囲み（例：`fun `deltaを1回追加した結果はそのdelta`()`） |
| テストクラス名 | 対象クラス名 + `Test`（例：`DeltaBuffersTest`） |

---

## 7. テスト実行チェックリスト

- [ ] 環境変数を設定した
- [ ] 対象テストクラスが特定できた
- [ ] `--tests` フィルタで特定クラスを実行した（必要に応じて）
- [ ] テスト結果が全通過した
- [ ] 失敗した場合、原因を特定し TROUBLESHOOTING.md に記録した

---

**最終更新**: 2026-11-25
