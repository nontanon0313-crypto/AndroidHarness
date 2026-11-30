コンパイル失敗の原因とこのパッケージの使い方

【原因】
1. AgentEvent を events パッケージへ移したのに、SubagentRuns.kt 等へ import が無い
2. Database.kt に AgentRunEventEntity / AgentRunToolEventEntity が列挙されているが、クラス本体が未作成（別作業の途中）
3. 巨大な AgentEngine 上書きは端末側の他変更と衝突しやすい

【このパッケージでやること】
- AgentEvent.kt を正しい定義で置き換え
- AgentEvent 参照ファイルへ import を自動追加
- 未実装の AgentRun*Entity を @Database entities から削除

【やらないこと】
- AgentEngine.kt / RunManager.kt の全面上書き（しない）
- OutputLoopDetector の配線はこのコンパイル回復の後、別タスクで最小差分追加

【実行】
bash APPLY_COMPILE_FIX.sh
その後 compileDebugKotlin（tmpdir 設定付き）
