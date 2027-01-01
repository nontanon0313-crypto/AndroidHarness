# 出力ループ検出の条件（output_loop）

- 役割: self/ 内の出力ループ検出コードを読み、どの条件で output_loop 系停止が発生するかを記録する。
- 調査日: 01/02（output_loop が 69 回発生している件への調査）
- 対象ファイル（実際に読んだもの）:
  - `self/app/src/main/java/com/androidharness/app/agent/OutputLoopDetector.kt`
  - `self/app/src/main/java/com/androidharness/app/agent/StreamOutputGuard.kt`
  - `self/app/src/main/java/com/androidharness/app/agent/AgentEngine.kt`
  - `self/app/src/main/java/com/androidharness/app/agent/LoopStopSummary.kt`

## 1. 終了理由の种类（AgentEngine が emit する文字列）

| 終了理由 | 発行条件（コード上の条件） | 箇所 |
|---|---|---|
| `output_loop_aborted` | ストリーム処理中に outputLoopAbort / actionLedger.streamAbortRequested が立った状態でラウンド終端に入ったとき。ツールは実行せず終了。 | AgentEngine.kt:1260 |
| `output_loop_session_killed` | sessionOutputLoopKill フラグが立ち、次のラウンドの先頭に入ったとき（ループ検知済みセッションの強制終了）。 | AgentEngine.kt:608 |
| `output_loop_fingerprint_repeat` | 回答指紋（OutputLoopDetector.answerFingerprint）が過去 24 件の既出集合に再出現したとき。 | AgentEngine.kt:1567-1576 |
| `tool_call_signature_repeat` | 同一ラウンド内で同一ツール+同一引数のシグネチャが 2 回以上出たとき（関連するが output_loop とは別終了理由）。 | AgentEngine.kt:1241-1251 |

## 2. outputLoopAbort を立てる条件（ストリーム側）

### 2.1 StreamOutputGuard.accept の判定順（全経路で共有のハードゲート）

1. **容量上限（hard-cap）**: `buffer.length + delta.length > maxChars` なら超過分だけ切り出し、`reason="hard-cap-<maxChars>"` で abort。
   - 回答: `MAX_ANSWER_CHARS = 1_500` 文字
   - 思考: `MAX_THINKING_CHARS = 24_000` 文字（`runawayOnly=true` で完全一致反復のみ検出、 past の「hard-cap-24000」記録はこれ）
   - Side/Subagent: `MAX_SIDE_CHARS = 1_500` 文字
2. **デルタ単体のループ**: `delta.length >= 24` かつ `detect(delta).detected` → `reason="delta-loop"`。思考は `inspectRunaway`、回答は既定で `inspect`。
3. **直前行と同一デルタ**: 直前行の長さが 6 以上で `delta.trim() == lastLine` → `reason="dup-line"`。
4. **蓄積全文検査**: 結合テキストが 12 文字以上で `detect(combined).detected` → ループ理由そのものを返す。

### 2.2 AgentEngine.processAnswerTextDelta の追加条件（回答ストリーム）

- デルタ 24 文字以上で `inspectRunaway` が検出 → abort（理由 `answer-delta:<reason>`）。
- 直前行（6 文字以上）と完全一致のデルタ → abort（理由 `answer-duplicate-line`）。
- 回答テキストが **1,500 文字を超えたら** ロックし以降のストリームを捨てる（`hard_cap`、possible output loop）。
- 蓄積 12 文字以上で `inspectRunaway` が検出 → abort（理由 `answer:<reason>`）、`strip(maxRepeats=1)` で繰り返しを 1 回に削る。

## 3. inspectRunaway（暴走判定）の条件 ― 思考・回答共通の強い証拠

`inspectRunaway` は「完全一致の反復」だけを検出する（D-23 の誤検知対策）。しきい値:

- 全体が `MIN_UNIT * 3 = 36` 文字未満なら検出不可能。
- **runaway-block**: 末尾ブロック（`MIN_UNIT=12` 文字以上、最大 `MAX_UNIT=8_000` 文字）が `RUNAWAY_REPEATS=3` 回以上連続 → `runaway-block xN len=…`
- **runaway-line**: 空白正規化後 20 文字以上（`RUNAWAY_MIN_LINE=20`）の同一行が
  - 連続 3 回（`RUNAWAY_REPEATS`）→ `runaway-line x3: …`
  - 離れて 6 回以上（`RUNAWAY_SCATTERED_REPEATS`）→ 同上（12/20 のテストコード下書き誤検知対策で 3→6 に緩和）
- **runaway-cycle**: 末尾の行の並びが周期 2..`CYCLE_PERIODS=24` で 3 周以上そのまま反復（各行 6 文字以上、周期内で異なる行が 2 種類以上）→ `runaway-cycle p=… x3`

## 4. inspect（回答用・包括判定）の主な規則と しきい値

`inspect` は 20 以上の規則を優先度順に実行する。代表例:

| 規則 | 条件（定数名=値） |
|---|---|
| 同一行 spam | 同一行が 3 回以上、または行のユニーク率低下（`UNIQUENESS_MIN_LINES=4`, `UNIQUENESS_RATIO=0.50`） |
| 計画宣言 spam | 「確認/実行/調査…します」系行が直近 `PLANNING_WINDOW=24` 行で `PLANNING_MIN_HITS=2` 以上、同一 planningKey は 2 回（`INTENT_KEY_REPEAT_THRESHOLD=2`） |
| 宣言形態の連続 | 「〜します/する」型が `FORM_PLANNING_CONSECUTIVE=5` 連続、または直近 `FORM_DENSITY_WINDOW=12` 行で割合 `FORM_DENSITY_RATIO=0.70` 以上（6 行以上） |
| 決定振動 | 決定・結論形態が `DECISION_FORM_HITS=4` 回 |
| 行・ブロック反復 | 同一行 2 回（`LINE_REPEAT_THRESHOLD=2`）、末尾ブロック 2 回（`BLOCK_REPEAT_THRESHOLD=2`） |
| 短い断片の連続 | 4〜11 文字の断片が `SHORT_RUN_THRESHOLD=4` 回（micro-stutter） |
| 周期反復 | 周期 2..24、末尾で `CYCLE_MIN_REPEATS=2` 回以上完走 |
| 密度 | 直近 `DENSITY_WINDOW=12` 行で同一/共通前置 `DENSITY_THRESHOLD=2` 回以上、共通前置は `NEAR_DUP_PREFIX=12` 文字 |
| セクション反復 | 80 文字以上（`SECTION_MIN_CHARS=80`）のセクションが 2 回以上（`SECTION_MIN_REPEATS=2`） |
| 連続計画宣言の上限 | ツール呼び出しなしの宣言が `CONSECUTIVE_PLANNING_LIMIT=4` を超えたら停止 |

## 5. 69 回到達のよくある経路（既往記録との対応）

- past task 記録の `hard-cap-24000` → §2.1 の思考バッファ上限（`MAX_THINKING_CHARS`）。
- `runaway-block x3 len=…` / `runaway-line x3` / `runaway-line x6` → §3 の暴走判定。
- `dup-line` / `answer-duplicate-line` → §2.1-3 / §2.2 の直前行一致。
- 正常なコード行・箇条書きの反復での誤検知は、思考を `inspectRunaway`（完全一致のみ）に切り替えた（D-23）ことで緩和済み。なお FC-008（fix_candidates.md）で「runaway-line/dup-line の判定改良」が未着手として記録されている。

## 6. 関連ファイル（このドキュメントの基盤データ）

- `self/tools/classify_interrupt.py` ― 中断理由を output_loop 等のカテゴリに分類する試作（`output_loop` 正規表現あり）。
- `self/failure_summarizer.py` ― `loop_abort` クーラスト（"output_loop"/"繰り返し"/"打ち切り"）。
- `self/reports/failure_patterns.json` ― `TASK_FAILED/output_loop` の集計。
- `self/docs/autonomy/PROJECT_STATE.md` D-12 ― OutputLoopDetector.kt の git 無視問題の記録。
