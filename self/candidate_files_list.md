# self/ 修正候補ファイルリスト（断片）

走査対象: self/ 再帰、拡張子 .py .kt .md .json .sh .txt .yaml .yml
除外: __pycache__ .git build .gradle、および過去作業で既読のファイル
候補総数: 417（単純 315／大きめ 102）

## 単純な修正候補（行数 200 以下・優先）

| ファイル | 拡張 | 行数 | 修正の方向性 |
|---|---|---|---|
| self/docs/safe.txt | .txt | 0 | 単純（0行） |
| self/.harness-self.json | .json | 1 | 単純（1行）；形式・キー名の統一候補 |
| self/tools/diff_preview.py | .py | 2 | 単純（2行）；ロジックはそのまま、出力のみ調整 |
| self/docs/a.md | .md | 7 | 単純（7行）；文言・表記の微調整候補 |
| self/backups/before-fix-20270102-023731/manifest.json | .json | 8 | 単純（8行）；形式・キー名の統一候補 |
| self/diff_previewer.py | .py | 8 | 単純（8行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/RemotePromptIdentity.kt | .kt | 12 | 単純（12行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/AutomationRecovery.kt | .kt | 13 | 単純（13行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/PROVIDER_LIMITS.md | .md | 13 | 単純（13行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/SlotRetryWhy.kt | .kt | 14 | 単純（14行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/TmpGuard.kt | .kt | 14 | 単純（14行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/self_modify_failure_map.md | .md | 14 | 単純（14行）；文言・表記の微調整候補 |
| self/docs/autonomy/self_modify_log_guide.md | .md | 14 | 単純（14行）；文言・表記の微調整候補 |
| self/scripts/editor-tools/package.json | .json | 15 | 単純（15行）；形式・キー名の統一候補 |
| self/app/src/main/java/com/androidharness/app/agent/ShizukuAgentStatus.kt | .kt | 17 | 単純（17行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/BrowserOpenExternalTool.kt | .kt | 17 | 単純（17行）；ロジックはそのまま、出力のみ調整 |
| self/tests/mock_dependency_a.py | .py | 17 | 単純（17行）；print 出力の文言修正候補 |
| self/tests/mock_dependency_b.py | .py | 19 | 単純（19行）；print 出力の文言修正候補 |
| self/app/src/main/java/com/androidharness/app/agent/TodoPrompt.kt | .kt | 20 | 単純（20行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/tasks/goal-world-s1.json | .json | 20 | 単純（20行）；形式・キー名の統一候補 |
| self/failure_patterns.json | .json | 20 | 単純（20行）；形式・キー名の統一候補 |
| self/ 自分を直す作業の手順書.md | .md | 21 | 単純（21行）；文言・表記の微調整候補 |
| self/__main__.py | .py | 21 | 単純（21行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/ToolLedger.kt | .kt | 22 | 単純（22行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/AutomationActionReceiver.kt | .kt | 22 | 単純（22行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/NotificationTaps.kt | .kt | 22 | 単純（22行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/OutcomeRecorder.kt | .kt | 23 | 単純（23行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/SELF_MODIFY_GLOSSARY.md | .md | 23 | 単純（23行）；文言・表記の微調整候補 |
| self/docs/autonomy/CODE_LAYOUT.md | .md | 24 | 単純（24行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/TaskFiles.kt | .kt | 25 | 単純（25行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/DayKeys.kt | .kt | 25 | 単純（25行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/tasks/vw-s1-loop-memory.json | .json | 26 | 単純（26行）；形式・キー名の統一候補 |
| self/docs/autonomy/tasks/vw-s1-loop-next-b.json | .json | 26 | 単純（26行）；形式・キー名の統一候補 |
| self/docs/autonomy/tasks/vw-s1-loop-next.json | .json | 26 | 単純（26行）；形式・キー名の統一候補 |
| self/app/src/main/java/com/androidharness/app/agent/AutoCompaction.kt | .kt | 27 | 単純（27行）；ロジックはそのまま、出力のみ調整 |
| self/reports/verification_aggregation.json | .json | 27 | 単純（27行）；形式・キー名の統一候補 |
| self/app/src/main/java/com/androidharness/app/agent/RunCompletionStore.kt | .kt | 28 | 単純（28行）；エラーメッセージ文言の調整候補 |
| self/sample_typed.py | .py | 28 | 単純（28行）；ロジックはそのまま、出力のみ調整 |
| self/scripts/check_layout.py | .py | 28 | 単純（28行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/KeepaliveTracker.kt | .kt | 30 | 単純（30行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/ThinkingTiming.kt | .kt | 31 | 単純（31行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/self_modify_record_sample.md | .md | 31 | 単純（31行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ToolFailurePolicy.kt | .kt | 32 | 単純（32行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/PluginBinPath.kt | .kt | 32 | 単純（32行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/ADVANCEMENT_AUDIT.md | .md | 32 | 単純（32行）；文言・表記の微調整候補 |
| self/reports/diagnostic_report.txt | .txt | 32 | 単純（32行） |
| self/docs/autonomy/handover_memo_template.md | .md | 33 | 単純（33行）；文言・表記の微調整候補 |
| self/reports/fail_kinds_count.md | .md | 33 | 単純（33行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/Steering.kt | .kt | 34 | 単純（34行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/CHANGE_CHECKLIST.md | .md | 34 | 単純（34行）；文言・表記の微調整候補 |
| self/docs/wiki/pages/22-database.md | .md | 34 | 単純（34行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/LoopStatusTool.kt | .kt | 35 | 単純（35行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/PublicHttpAddresses.kt | .kt | 35 | 単純（35行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/MODEL_GENERATION_SURVEY.md | .md | 35 | 単純（35行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ThinkingLevel.kt | .kt | 36 | 単純（36行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/COMPARISON.md | .md | 36 | 単純（36行）；文言・表記の微調整候補 |
| self/docs/wiki/pages/13-prediction.md | .md | 36 | 単純（36行）；文言・表記の微調整候補 |
| self/ 安全な修正対象一覧.md | .md | 37 | 単純（37行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ChatImageContext.kt | .kt | 37 | 単純（37行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/FactsMismatch.kt | .kt | 37 | 単純（37行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/TaskDifficulty.kt | .kt | 37 | 単純（37行）；ロジックはそのまま、出力のみ調整 |
| self/ 停止条件カウンタ.py | .py | 38 | 単純（38行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/MemoryNotes.kt | .kt | 38 | 単純（38行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/WrittenFileSize.kt | .kt | 38 | 単純（38行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/NpmOnSharedStorage.kt | .kt | 38 | 単純（38行）；ロジックはそのまま、出力のみ調整 |
| self/docs/wiki/pages/30-screens.md | .md | 38 | 単純（38行）；末尾空白 1 箇所あり；文言・表記の微調整候補 |
| self/docs/wiki/pages/31-build.md | .md | 38 | 単純（38行）；文言・表記の微調整候補 |
| self/停止条件カウンタ.py | .py | 38 | 単純（38行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/MemoryTopics.kt | .kt | 39 | 単純（39行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/FileHistoryTools.kt | .kt | 39 | 単純（39行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/FAILURE_KIND_MAP.md | .md | 39 | 単純（39行）；文言・表記の微調整候補 |
| self/docs/autonomy/PR_BODY_TEMPLATE.md | .md | 39 | 単純（39行）；文言・表記の微調整候補 |
| self/docs/autonomy/RETRY_POLICY.md | .md | 39 | 単純（39行）；文言・表記の微調整候補 |
| self/docs/autonomy/self_modify_quiz.md | .md | 39 | 単純（39行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/WorkspaceTidy.kt | .kt | 40 | 単純（40行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/READ_NOTES.md | .md | 40 | 単純（40行）；文言・表記の微調整候補 |
| self/ 失敗記録の形式.md | .md | 41 | 単純（41行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/Blackboard.kt | .kt | 41 | 単純（41行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/CircuitCause.kt | .kt | 41 | 単純（41行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/TodoStore.kt | .kt | 41 | 単純（41行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/StorageAccessTool.kt | .kt | 41 | 単純（41行）；ロジックはそのまま、出力のみ調整 |
| self/prompts/self_repair_prompt.txt | .txt | 41 | 単純（41行） |
| self/app/src/main/java/com/androidharness/app/agent/ConfirmedFacts.kt | .kt | 42 | 単純（42行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/FileLocks.kt | .kt | 42 | 単純（42行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/AutomationNetwork.kt | .kt | 42 | 単純（42行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/CAPABILITY_SURVEY.md | .md | 42 | 単純（42行）；文言・表記の微調整候補 |
| self/scripts/build_codemap.py | .py | 42 | 単純（42行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ExecutionMemo.kt | .kt | 43 | 単純（43行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/TimeLimitUsage.kt | .kt | 43 | 単純（43行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/EvaluationCollector.kt | .kt | 43 | 単純（43行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/SubagentControlTools.kt | .kt | 43 | 単純（43行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/mcp/McpReconnectPolicy.kt | .kt | 43 | 単純（43行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/RoleSplit.kt | .kt | 44 | 単純（44行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/Decisions.kt | .kt | 44 | 単純（44行）；ロジックはそのまま、出力のみ調整 |
| self/docs/CHANGE_SAFETY_CHECKLIST.md | .md | 44 | 単純（44行）；文言・表記の微調整候補 |
| self/docs/autonomy/HANDBOOK_BOTTLENECK.md | .md | 44 | 単純（44行）；文言・表記の微調整候補 |
| self/docs/autonomy/self_modify_glossary.md | .md | 44 | 単純（44行）；文言・表記の微調整候補 |
| self/docs/wiki/pages/41-progress.md | .md | 44 | 単純（44行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/DeviceOwnerShellTool.kt | .kt | 45 | 単純（45行）；エラーメッセージ文言の調整候補 |
| self/docs/COMMAND_FAIL_RECORD.md | .md | 45 | 単純（45行）；文言・表記の微調整候補 |
| self/docs/autonomy/PREDICTION_DESIGN.md | .md | 45 | 単純（45行）；文言・表記の微調整候補 |
| self/docs/autonomy/SELF_MODIFY_HANDBOOK.md | .md | 45 | 単純（45行）；文言・表記の微調整候補 |
| self/proto/world_schema.json | .json | 45 | 単純（45行）；形式・キー名の統一候補 |
| self/app/src/main/java/com/androidharness/app/agent/RunTimeUsage.kt | .kt | 46 | 単純（46行）；ロジックはそのまま、出力のみ調整 |
| self/docs/wiki/pages/12-memory.md | .md | 46 | 単純（46行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/VerificationEvidence.kt | .kt | 47 | 単純（47行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ImageInspectionDelivery.kt | .kt | 47 | 単純（47行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/ENV_SETUP.md | .md | 47 | 単純（47行）；文言・表記の微調整候補 |
| self/docs/autonomy/TOOLS.md | .md | 47 | 単純（47行）；文言・表記の微調整候補 |
| self/docs/wiki/pages/21-models.md | .md | 47 | 単純（47行）；末尾空白 1 箇所あり；文言・表記の微調整候補 |
| self/scripts/test_message_truncation.py | .py | 47 | 単純（47行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/CiLogSummary.kt | .kt | 48 | 単純（48行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/fix_candidates.md | .md | 48 | 単純（48行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ChatContextPolicy.kt | .kt | 49 | 単純（49行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/CodeActivityCapture.kt | .kt | 49 | 単純（49行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/OperationPolicy.kt | .kt | 49 | 単純（49行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/WeaknessTrend.kt | .kt | 49 | 単純（49行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/handbook_scope_and_restrictions.md | .md | 49 | 単純（49行）；文言・表記の微調整候補 |
| self/tests/debug_log.txt | .txt | 49 | 単純（49行） |
| self/app/src/main/java/com/androidharness/app/agent/HarnessEnvironmentPrompt.kt | .kt | 50 | 単純（50行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/RetryPolicy.kt | .kt | 50 | 単純（50行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/GoalLedger.kt | .kt | 50 | 単純（50行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/self_modify_scope.md | .md | 50 | 単純（50行）；文言・表記の微調整候補 |
| self/scripts/claude_worktime.py | .py | 50 | 単純（50行）；print 出力の文言修正候補 |
| self/app/src/main/java/com/androidharness/app/tools/SubagentTools.kt | .kt | 52 | 単純（52行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/CAPABILITIES.md | .md | 52 | 単純（52行）；文言・表記の微調整候補 |
| self/reports/diagnostic_report.json | .json | 52 | 単純（52行）；形式・キー名の統一候補 |
| self/app/src/main/java/com/androidharness/app/automation/PriorityLog.kt | .kt | 53 | 単純（53行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/ChatAgentTools.kt | .kt | 53 | 単純（53行）；ロジックはそのまま、出力のみ調整 |
| self/scripts/release-smoke/run.sh | .sh | 53 | 単純（53行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/assets/probe/self_unpack.py | .py | 54 | 単純（54行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/SubagentConfiguration.kt | .kt | 54 | 単純（54行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/FactsEffect.kt | .kt | 54 | 単純（54行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/LongGoalStages.kt | .kt | 54 | 単純（54行）；ロジックはそのまま、出力のみ調整 |
| self/docs/wiki/pages/02-goal.md | .md | 54 | 単純（54行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/OutOfScopeWrite.kt | .kt | 55 | 単純（55行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/WorldProbe.kt | .kt | 55 | 単純（55行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/WebSearchText.kt | .kt | 55 | 単純（55行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/SELF_MODIFY_DESIGN.md | .md | 55 | 単純（55行）；文言・表記の微調整候補 |
| self/scripts/test_legacy_storage.sh | .sh | 56 | 単純（56行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/LeanMode.kt | .kt | 57 | 単純（57行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/EffortStats.kt | .kt | 57 | 単純（57行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/MODIFY_SELF_PROCEDURE.md | .md | 57 | 単純（57行）；文言・表記の微調整候補 |
| self/docs/autonomy/TASK_LIFECYCLE.md | .md | 57 | 単純（57行）；文言・表記の微調整候補 |
| self/docs/wiki/pages/20-guardrails.md | .md | 57 | 単純（57行）；末尾空白 1 箇所あり；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/NotificationActionReceiver.kt | .kt | 58 | 単純（58行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/change_log_template.md | .md | 59 | 単純（59行）；文言・表記の微調整候補 |
| self/docs/autonomy/HANDBOOK_CHANGELOG.md | .md | 60 | 単純（60行）；文言・表記の微調整候補 |
| self/docs/wiki/pages/14-improvement.md | .md | 60 | 単純（60行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/CalcTool.kt | .kt | 61 | 単純（61行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ArtifactTools.kt | .kt | 61 | 単純（61行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/CalcUsage.kt | .kt | 62 | 単純（62行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/UserDecisionGate.kt | .kt | 62 | 単純（62行）；ロジックはそのまま、出力のみ調整 |
| self/中断理由分類結果.json | .json | 62 | 単純（62行）；形式・キー名の統一候補 |
| self/docs/autonomy/FAILURE_CAUSES.md | .md | 64 | 単純（64行）；文言・表記の微調整候補 |
| self/docs/autonomy/HANDBOOK_DRYRUN_LOG.md | .md | 64 | 単純（64行）；文言・表記の微調整候補 |
| self/docs/autonomy/handbook_change_log_template.md | .md | 64 | 単純（64行）；文言・表記の微調整候補 |
| self/docs/autonomy/HANDBOOK_INDEX.md | .md | 65 | 単純（65行）；文言・表記の微調整候補 |
| self/docs/autonomy/HANDOFF_NOTE_FORMAT.md | .md | 66 | 単純（66行）；文言・表記の微調整候補 |
| self/docs/autonomy/notes/PROPOSAL_NOTES.md | .md | 66 | 単純（66行）；文言・表記の微調整候補 |
| self/docs/wiki/pages/11-run.md | .md | 66 | 単純（66行）；文言・表記の微調整候補 |
| self/scripts/local-model-smoke/create-fixture.py | .py | 66 | 単純（66行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/SubagentModelResolver.kt | .kt | 67 | 単純（67行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/BatteryGate.kt | .kt | 68 | 単純（68行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/TermIndex.kt | .kt | 68 | 単純（68行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/mcp/McpToolAdapter.kt | .kt | 68 | 単純（68行）；エラーメッセージ文言の調整候補 |
| self/docs/wiki/pages/01-overview.md | .md | 68 | 単純（68行）；文言・表記の微調整候補 |
| self/tools/check_safety_scope.py | .py | 68 | 単純（68行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/PackageInstallPresentation.kt | .kt | 69 | 単純（69行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/GrantPersistence.kt | .kt | 70 | 単純（70行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/LoopStopSummary.kt | .kt | 70 | 単純（70行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ChatImageResult.kt | .kt | 73 | 単純（73行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/SearchKeyCheck.kt | .kt | 73 | 単純（73行）；エラーメッセージ文言の調整候補 |
| self/docs/wiki/pages/40-evaluation.md | .md | 73 | 単純（73行）；末尾空白 1 箇所あり；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/TestRunUsage.kt | .kt | 74 | 単純（74行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/TavilyPageReader.kt | .kt | 74 | 単純（74行）；エラーメッセージ文言の調整候補 |
| self/test/runner.py | .py | 75 | 単純（75行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/AutomationWorker.kt | .kt | 76 | 単純（76行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/PROBLEM_SOLVING_ENGINE.md | .md | 76 | 単純（76行）；文言・表記の微調整候補 |
| self/tools/retry_logic.py | .py | 78 | 単純（78行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/Handoff.kt | .kt | 79 | 単純（79行）；エラーメッセージ文言の調整候補 |
| self/docs/OUTPUT_LOOP_CONDITION.md | .md | 79 | 単純（79行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/CustomReasoning.kt | .kt | 80 | 単純（80行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/VerifyRepeat.kt | .kt | 80 | 単純（80行）；エラーメッセージ文言の調整候補 |
| self/proto/world_sample.json | .json | 80 | 単純（80行）；形式・キー名の統一候補 |
| self/app/src/main/java/com/androidharness/app/automation/SelfPatchRules.kt | .kt | 81 | 単純（81行）；ロジックはそのまま、出力のみ調整 |
| self/docs/VIRTUAL_WORLD_STRUCTURE.md | .md | 81 | 単純（81行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/TransientRefund.kt | .kt | 83 | 単純（83行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/events/AgentEvent.kt | .kt | 83 | 単純（83行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/SearchProviders.kt | .kt | 83 | 単純（83行）；ロジックはそのまま、出力のみ調整 |
| self/ RESEARCH失敗傾向の調査.md | .md | 84 | 単純（84行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/GuardEvents.kt | .kt | 84 | 単純（84行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/ReadToolOutputTool.kt | .kt | 84 | 単純（84行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/ANOMALY_DETECTION.md | .md | 84 | 単純（84行）；文言・表記の微調整候補 |
| self/docs/autonomy/MEMORY_DESIGN.md | .md | 85 | 単純（85行）；文言・表記の微調整候補 |
| self/ 仮想世界データ構造の再確認.md | .md | 86 | 単純（86行）；文言・表記の微調整候補 |
| self/app/src/main/assets/probe/self_diff.py | .py | 86 | 単純（86行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/RememberedGrants.kt | .kt | 86 | 単純（86行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/ReviewWatcher.kt | .kt | 86 | 単純（86行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/assets/probe/ws_tidy.py | .py | 87 | 単純（87行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/AskUserOptions.kt | .kt | 87 | 単純（87行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/ResumptionContainerDeps.kt | .kt | 88 | 単純（88行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/InterruptionClassifier.kt | .kt | 89 | 単純（89行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/StreamOutputGuard.kt | .kt | 89 | 単純（89行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/SELF_MODIFY_GUIDE.md | .md | 89 | 単純（89行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/Advisor.kt | .kt | 90 | 単純（90行）；エラーメッセージ文言の調整候補 |
| self/scripts/anomaly_history.json | .json | 90 | 単純（90行）；形式・キー名の統一候補 |
| self/tools/backup_before_fix.py | .py | 90 | 単純（90行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/ApprovalPolicy.kt | .kt | 91 | 単純（91行）；エラーメッセージ文言の調整候補 |
| self/docs/wiki/pages/10-tasks.md | .md | 91 | 単純（91行）；文言・表記の微調整候補 |
| self/loop_detector.py | .py | 92 | 単純（92行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/DESIGN_A_LOOP.md | .md | 93 | 単純（93行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ChatTools.kt | .kt | 95 | 単純（95行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ActionLedger.kt | .kt | 96 | 単純（96行）；エラーメッセージ文言の調整候補 |
| self/docs/virtualworld_design.md | .md | 96 | 単純（96行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/QuestionTriage.kt | .kt | 97 | 単純（97行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/ProductInventory.kt | .kt | 97 | 単純（97行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/RepeatedAnswerScope.kt | .kt | 98 | 単純（98行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/EnvProbes.kt | .kt | 101 | 単純（101行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/fix_priority.md | .md | 101 | 単純（101行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/QuestionAutoContinue.kt | .kt | 102 | 単純（102行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/TaskContextGuard.kt | .kt | 102 | 単純（102行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/SelfPatchTool.kt | .kt | 102 | 単純（102行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/KnowledgeProfile.kt | .kt | 103 | 単純（103行）；ロジックはそのまま、出力のみ調整 |
| self/docs/autonomy/BRANCH_COMMIT_RULES.md | .md | 104 | 単純（104行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/InteractiveTools.kt | .kt | 105 | 単純（105行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/Prioritizer.kt | .kt | 107 | 単純（107行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/StructuredPageText.kt | .kt | 107 | 単純（107行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/GitHubPullRequestTool.kt | .kt | 108 | 単純（108行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/NetTls.kt | .kt | 108 | 単純（108行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/SearchBudget.kt | .kt | 108 | 単純（108行）；ロジックはそのまま、出力のみ調整 |
| self/docs/wiki/pages/03-architecture.md | .md | 108 | 単純（108行）；文言・表記の微調整候補 |
| self/retry_manager.py | .py | 110 | 単純（110行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/tools/simulation_proto.py | .py | 110 | 単純（110行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/CheckFollowUp.kt | .kt | 111 | 単純（111行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/ResumptionWorker.kt | .kt | 111 | 単純（111行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/CodeVolume.kt | .kt | 112 | 単純（112行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/SelfSource.kt | .kt | 112 | 単純（112行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ExecScratchRouting.kt | .kt | 112 | 単純（112行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/RunFollowUps.kt | .kt | 113 | 単純（113行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/CodeGraphTools.kt | .kt | 113 | 単純（113行）；ロジックはそのまま、出力のみ調整 |
| self/scripts/replan.py | .py | 113 | 単純（113行）；末尾空白 1 箇所あり；print 出力の文言修正候補 |
| self/app/src/main/java/com/androidharness/app/agent/SignatureProbeCaller.kt | .kt | 114 | 単純（114行）；エラーメッセージ文言の調整候補 |
| self/tools/type_hint_missing_scan.py | .py | 114 | 単純（114行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/risky_changes.md | .md | 115 | 単純（115行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/StreamRetrierInstaller.kt | .kt | 117 | 単純（117行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/WorkspaceToolRouting.kt | .kt | 118 | 単純（118行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/PlanApproval.kt | .kt | 119 | 単純（119行）；ロジックはそのまま、出力のみ調整 |
| self/reports/self_diagnosis.json | .json | 119 | 単純（119行）；形式・キー名の統一候補 |
| self/app/src/main/java/com/androidharness/app/agent/ContextOverflow.kt | .kt | 120 | 単純（120行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ContextCompiler.kt | .kt | 121 | 単純（121行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/StatusPollGate.kt | .kt | 121 | 単純（121行）；エラーメッセージ文言の調整候補 |
| self/docs/virtual_world_data_structure.md | .md | 121 | 単純（121行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/BuildProcedureGate.kt | .kt | 122 | 単純（122行）；ロジックはそのまま、出力のみ調整 |
| self/scripts/check_procedure_consistency.py | .py | 122 | 単純（122行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/SelfPatchProposer.kt | .kt | 123 | 単純（123行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/UniversalMemoryTools.kt | .kt | 124 | 単純（124行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/SUBMIT_FIX_PROCEDURE.md | .md | 124 | 単純（124行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/SelfCheck.kt | .kt | 125 | 単純（125行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/fix_history.md | .md | 125 | 単純（125行）；文言・表記の微調整候補 |
| self/scripts/type_hint_report.py | .py | 126 | 単純（126行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/PageImages.kt | .kt | 130 | 単純（130行）；ロジックはそのまま、出力のみ調整 |
| self/tools/classify_interrupt.py | .py | 132 | 単純（132行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/MemoryTools.kt | .kt | 133 | 単純（133行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/SubtaskPlanner.kt | .kt | 134 | 単純（134行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/AutomationRepository.kt | .kt | 134 | 単純（134行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/PROJECT_STATE_ARCHIVE_1219-1222.md | .md | 136 | 単純（136行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/CodeActivityGroups.kt | .kt | 138 | 単純（138行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/CiUpdateWorker.kt | .kt | 138 | 単純（138行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/AndroidSdkTools.kt | .kt | 139 | 単純（139行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/READ_SELF_PROCEDURE.md | .md | 140 | 単純（140行）；末尾空白 1 箇所あり；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/GitHubWorkflowWaitTool.kt | .kt | 143 | 単純（143行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/SecretRedactor.kt | .kt | 144 | 単純（144行）；ロジックはそのまま、出力のみ調整 |
| self/scripts/build-debug-apk-termux.sh | .sh | 144 | 単純（144行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/VisualGuideTool.kt | .kt | 147 | 単純（147行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/MissingFileNudge.kt | .kt | 148 | 単純（148行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/EXAMPLE_BRANCH_WALKTHROUGH.md | .md | 150 | 単純（150行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/LiveMode.kt | .kt | 152 | 単純（152行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/Definitions.kt | .kt | 153 | 単純（153行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/ContextHygiene.kt | .kt | 154 | 単純（154行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/TaskInbox.kt | .kt | 155 | 単純（155行）；ロジックはそのまま、出力のみ調整 |
| self/ 中断理由分類.py | .py | 156 | 単純（156行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/docs/retry_strategies_analysis.md | .md | 156 | 単純（156行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/TermuxWatchdog.kt | .kt | 159 | 単純（159行）；エラーメッセージ文言の調整候補 |
| self/中断理由分類.py | .py | 160 | 単純（160行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/scripts/build_products.py | .py | 162 | 単純（162行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/tools/count_fail_kinds.py | .py | 162 | 単純（162行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/docs/test_case_template.md | .md | 165 | 単純（165行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/FxSimWatch.kt | .kt | 166 | 単純（166行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ContextBreakdown.kt | .kt | 167 | 単純（167行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/HistoryCompactor.kt | .kt | 167 | 単純（167行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/good_fix_examples.md | .md | 167 | 単純（167行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/BgShell.kt | .kt | 171 | 単純（171行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/RetrievalAudit.kt | .kt | 172 | 単純（172行）；エラーメッセージ文言の調整候補 |
| self/scripts/classify_failure_patterns.py | .py | 172 | 単純（172行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/RunSteps.kt | .kt | 176 | 単純（176行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/EnvStatusTool.kt | .kt | 177 | 単純（177行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/SkillTools.kt | .kt | 177 | 単純（177行）；末尾空白 2 箇所あり；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ShellTool.kt | .kt | 179 | 単純（179行）；エラーメッセージ文言の調整候補 |
| self/scripts/page_check.py | .py | 180 | 単純（180行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/FuzzyEdit.kt | .kt | 181 | 単純（181行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/PkgTools.kt | .kt | 182 | 単純（182行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/WorkTaskTools.kt | .kt | 183 | 単純（183行）；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/NEXTGEN_DESIGN.md | .md | 183 | 単純（183行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/SideQuestions.kt | .kt | 184 | 単純（184行）；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/RecoveryPolicy.kt | .kt | 185 | 単純（185行）；エラーメッセージ文言の調整候補 |
| self/monitoring/loop_detector.py | .py | 185 | 単純（185行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ModelAvoid.kt | .kt | 188 | 単純（188行）；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/ResearchTools.kt | .kt | 191 | 単純（191行）；ロジックはそのまま、出力のみ調整 |
| self/diff_preview.py | .py | 191 | 単純（191行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/DETERMINISTIC_PLAN.md | .md | 191 | 単純（191行）；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/WorldBridge.kt | .kt | 193 | 単純（193行）；エラーメッセージ文言の調整候補 |
| self/ エラー解析ログ出力.py | .py | 197 | 単純（197行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/エラー解析ログ出力.py | .py | 197 | 単純（197行）；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/reports/failure_patterns.json | .json | 199 | 単純（199行）；形式・キー名の統一候補 |

## 大きめのファイル（出力調整のみ可行）

| ファイル | 拡張 | 行数 | 備考 |
|---|---|---|---|
| self/app/src/main/java/com/androidharness/app/automation/AutomationAiPlanner.kt | .kt | 201 | 大きめ（201行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/AUDIT_2026-12-13.md | .md | 201 | 大きめ（201行）→構造は触らない；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/AutomationTools.kt | .kt | 203 | 大きめ（203行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/TextFileWrites.kt | .kt | 207 | 大きめ（207行）→構造は触らない；ロジックはそのまま、出力のみ調整 |
| self/tools/impact_analyzer.py | .py | 211 | 大きめ（211行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ChatRecallTools.kt | .kt | 216 | 大きめ（216行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/PROJECT_STATE_ARCHIVE_1207-1218.md | .md | 216 | 大きめ（216行）→構造は触らない；文言・表記の微調整候補 |
| self/flaky_check.py | .py | 219 | 大きめ（219行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/scripts/build_effort.py | .py | 219 | 大きめ（219行）→構造は触らない；print 出力の文言修正候補 |
| self/app/src/main/assets/probe/world_probe.py | .py | 220 | 大きめ（220行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/SearchPassages.kt | .kt | 220 | 大きめ（220行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ResearchHttp.kt | .kt | 221 | 大きめ（221行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/tools/type_hint_scan.py | .py | 221 | 大きめ（221行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/SilentInstaller.kt | .kt | 222 | 大きめ（222行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/Housekeeping.kt | .kt | 224 | 大きめ（224行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/git_tools.py | .py | 225 | 大きめ（225行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/tools/diagnostic_report.py | .py | 226 | 大きめ（226行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/tools/verify_failure_logger.py | .py | 228 | 大きめ（228行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/research/failure_pattern_analysis.md | .md | 230 | 大きめ（230行）→構造は触らない；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/SelfModel.kt | .kt | 231 | 大きめ（231行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/AppSettingsTools.kt | .kt | 232 | 大きめ（232行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ReminderTools.kt | .kt | 233 | 大きめ（233行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/AppPluginsTool.kt | .kt | 240 | 大きめ（240行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/LiveCode.kt | .kt | 241 | 大きめ（241行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ChatImageZoomTool.kt | .kt | 241 | 大きめ（241行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/failure_summarizer.py | .py | 241 | 大きめ（241行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/FeatureUsage.kt | .kt | 243 | 大きめ（243行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/virtual_world_prototype.py | .py | 243 | 大きめ（243行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/SubagentRuns.kt | .kt | 245 | 大きめ（245行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/mcp/McpModels.kt | .kt | 248 | 大きめ（248行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/scripts/pr_status_tracker.py | .py | 248 | 大きめ（248行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/mcp/McpConnection.kt | .kt | 249 | 大きめ（249行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/tools/self_diagnosis_report.py | .py | 250 | 大きめ（250行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/Predictor.kt | .kt | 252 | 大きめ（252行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/scripts/aggregate_verification_results.py | .py | 252 | 大きめ（252行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/TaskControl.kt | .kt | 253 | 大きめ（253行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/sandbox_run.py | .py | 253 | 大きめ（253行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/TaskExecutionGuard.kt | .kt | 258 | 大きめ（258行）→構造は触らない；ロジックはそのまま、出力のみ調整 |
| self/sim/engine.py | .py | 258 | 大きめ（258行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/assets/product/stages.json | .json | 259 | 大きめ（259行）→構造は触らない；形式・キー名の統一候補 |
| self/regression_compare.py | .py | 262 | 大きめ（262行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/Tool.kt | .kt | 265 | 大きめ（265行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ToolPresentation.kt | .kt | 266 | 大きめ（266行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/scripts/query_experiment.py | .py | 269 | 大きめ（269行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/patch_safety_guard.py | .py | 274 | 大きめ（274行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/proto/world_model.py | .py | 277 | 大きめ（277行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/rollback_check.py | .py | 287 | 大きめ（287行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/scripts/standardize_patch_error_log.py | .py | 293 | 大きめ（293行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/DoctorTool.kt | .kt | 296 | 大きめ（296行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/LanguageServerTool.kt | .kt | 299 | 大きめ（299行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/tests/debug_logger.py | .py | 300 | 大きめ（300行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/mcp/McpOAuth.kt | .kt | 305 | 大きめ（305行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/scripts/build_wiki.py | .py | 306 | 大きめ（306行）→構造は触らない；print 出力の文言修正候補 |
| self/app/src/main/java/com/androidharness/app/agent/CompletionVerifier.kt | .kt | 316 | 大きめ（316行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/ThinkingSpecs.kt | .kt | 319 | 大きめ（319行）→構造は触らない；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/SearchApiBackends.kt | .kt | 320 | 大きめ（320行）→構造は触らない；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/agent/Calc.kt | .kt | 322 | 大きめ（322行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/LogcatTool.kt | .kt | 324 | 大きめ（324行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/tools/safe_executor.py | .py | 330 | 大きめ（330行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/mcp/McpTransport.kt | .kt | 338 | 大きめ（338行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/validate_result.py | .py | 353 | 大きめ（353行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/EFFICIENCY_LOG.md | .md | 355 | 大きめ（355行）→構造は触らない；末尾空白 1 箇所あり；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/Supervision.kt | .kt | 362 | 大きめ（362行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/AutomationManager.kt | .kt | 363 | 大きめ（363行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/impact_scan.py | .py | 399 | 大きめ（399行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/RequestMetrics.kt | .kt | 408 | 大きめ（408行）→構造は触らない；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/automation/Bench.kt | .kt | 411 | 大きめ（411行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/SelfDiagnosis.kt | .kt | 415 | 大きめ（415行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/GitHubTools.kt | .kt | 422 | 大きめ（422行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/backups/before-fix-20270102-023731/self__docs__autonomy__ROADMAP.md | .md | 438 | 大きめ（438行）→構造は触らない；文言・表記の微調整候補 |
| self/docs/autonomy/ROADMAP.md | .md | 438 | 大きめ（438行）→構造は触らない；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/ModelScout.kt | .kt | 466 | 大きめ（466行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/PatchTools.kt | .kt | 484 | 大きめ（484行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/MULTITASK_DESIGN.md | .md | 505 | 大きめ（505行）→構造は触らない；文言・表記の微調整候補 |
| self/docs/autonomy/NEXT_PLAN_PREDICTION.md | .md | 546 | 大きめ（546行）→構造は触らない；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/ResultsReporter.kt | .kt | 553 | 大きめ（553行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/StreamRetrier.kt | .kt | 557 | 大きめ（557行）→構造は触らない；末尾空白 3 箇所あり；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/NetTools.kt | .kt | 573 | 大きめ（573行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/CiBuildResultTool.kt | .kt | 578 | 大きめ（578行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/SearchBackends.kt | .kt | 579 | 大きめ（579行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/scripts/anomaly_rules.json | .json | 600 | 大きめ（600行）→構造は触らない；形式・キー名の統一候補 |
| self/scripts/editor-tools/package-lock.json | .json | 600 | 大きめ（600行）→構造は触らない；形式・キー名の統一候補 |
| self/reports/type_hint_results.json | .json | 628 | 大きめ（628行）→構造は触らない；形式・キー名の統一候補 |
| self/docs/autonomy/EVALUATION_DESIGN.md | .md | 650 | 大きめ（650行）→構造は触らない；文言・表記の微調整候補 |
| self/docs/autonomy/PROJECT_STATE.md | .md | 656 | 大きめ（656行）→構造は触らない；文言・表記の微調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/mcp/McpManager.kt | .kt | 658 | 大きめ（658行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/BrowserTools.kt | .kt | 664 | 大きめ（664行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/GitTools.kt | .kt | 682 | 大きめ（682行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/Knowledge.kt | .kt | 698 | 大きめ（698行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt | .kt | 703 | 大きめ（703行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/ShellPolicy.kt | .kt | 716 | 大きめ（716行）→構造は触らない；ロジックはそのまま、出力のみ調整 |
| self/app/src/main/java/com/androidharness/app/tools/MoreTools.kt | .kt | 719 | 大きめ（719行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/docs/autonomy/VIRTUAL_WORLD_DESIGN.md | .md | 805 | 大きめ（805行）→構造は触らない；文言・表記の微調整候補 |
| self/docs/CODEMAP.md | .md | 869 | 大きめ（869行）→構造は触らない；文言・表記の微調整候補 |
| self/scripts/build_guard.sh | .sh | 925 | 大きめ（925行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/Discovery.kt | .kt | 968 | 大きめ（968行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/tools/FileTools.kt | .kt | 1036 | 大きめ（1036行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/scripts/anomalies.py | .py | 1089 | 大きめ（1089行）→構造は触らない；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/automation/Evaluation.kt | .kt | 1178 | 大きめ（1178行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/OutputLoopDetector.kt | .kt | 1629 | 大きめ（1629行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/RunManager.kt | .kt | 2293 | 大きめ（2293行）→構造は触らない；エラーメッセージ文言の調整候補 |
| self/app/src/main/java/com/androidharness/app/agent/AgentEngine.kt | .kt | 4997 | 大きめ（4997行）→構造は触らない；末尾空白 1 箇所あり；print 出力の文言修正候補；エラーメッセージ文言の調整候補 |

注意: 実際の修正は docs/self/SELF_PATCH_HOWTO.md の手順（propose_self_patch）に従う。
