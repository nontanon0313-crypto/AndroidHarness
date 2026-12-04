# 設計判断記録：AndroidHarness コード再設計（2026-11-25）

## 1. パッケージ構成案の採用

### 決定
新パッケージ構成案（`.harness/memory/package-proposal.md`）を採用し、レイヤー構造（Presentation > Application > Domain > Infrastructure）に段階的に移行する。

### 理由
- 原則2（依存方向の統一）に基づき、上位レイヤーが下位の実装詳細に過度に依存しない構造が必要
- 現状の機能別パッケージ（agent, data, tools, ui 等）では、責務の境界が不明確
- AgentEngine (3423行)、RunManager (1868行) の巨大クラスを分離する必要がある

### 代替案と却下理由
- **機械的な全ファイル移動**: 却下。既存のアーキテクチャを無視し、副作用のリスクが高すぎる
- **全面書き換え**: 却下。未コミット変更の破棄、動作変更のリスクが高すぎる

---

## 2. 移行順序

### 決定
以下の順序で段階的に移行する。

| 段階 | 対象 | リスク |
|---|---|---|
| Phase 1 | 状態・イベント契約 | 低 |
| Phase 2 | AgentEngineの抽出（ストリーミング、コンテキスト） | 中 |
| Phase 3 | RunManagerの抽出（イベントハンドラ、ライフサイクル） | 中 |
| Phase 4 | WorkTimeline関連のパッケージ移動 | 中 |
| Phase 5 | Database、ツール実行の抽出 | 高 |

### 理由
- 影響が小さく、独立してテストできるものから始める（原則5）
- 各段階でコンパイル検証を行い、問題を早期に検出する
- 未コミット変更を保全しながら進める

---

## 3. ロジック変更とファイル分離の分離

### 決定
ロジック変更とファイル分割を同時に行わない。まずファイル移動・クラス抽出のみを行い、ロジック変更は後続の別作業として実行する。

### 理由
- 副作用を最小化し、問題の原因を特定しやすくする
- 原則5（テスト可能性）に基づき、既存動作を維持しながら構造を改善する

---

## 4. イベント契約の delta/visible 分離

### 決定
`AgentEvent.Text` には「今回のチャンク（delta）」のみを渡し、累積全文は `LiveRunState` 側で管理する。

### 理由
- 原則4（イベント契約の統一）。現状の `answerText(delta)` で `visible`（累積全文）をイベントに渡していることが契約不一致の原因
- `RunManager.handleEvent()` での二重累積を防ぐ

---

## 5. AI向け情報構造の配置場所

### 決定
AI向けドキュメントを `.harness/` ディレクトリ直下に配置する。

| ドキュメント | パス |
|---|---|
| PROJECT_INDEX.md | `.harness/PROJECT_INDEX.md` |
| ARCHITECTURE.md | `.harness/ARCHITECTURE.md` |
| SPECIFICATIONS.md | `.harness/SPECIFICATIONS.md` |
| ENVIRONMENT.md | `.harness/ENVIRONMENT.md` |
| COMMANDS.md | `.harness/COMMANDS.md` |
| BUILD_RULES.md | `.harness/BUILD_RULES.md` |
| TEST_RULES.md | `.harness/TEST_RULES.md` |
| TROUBLESHOOTING.md | `.harness/TROUBLESHOOTING.md` |
| decisions/ | `.harness/decisions/` |

### 理由
- `.harness/memory/` は既存のプロジェクトメモリ（チェックポイント等）と混在するため
- `.harness/` 直下に配置することで、AIが最短経路で情報にアクセスできる
- `.harness/` はランタイムアーティファクトではないため、ドキュメント配置に適している

---

## 6. 未コミット変更の保全

### 決定
現在の未コミット変更（21ファイル）はすべて保全する。コミット・プッシュは行わない。

### 理由
- ユーザー指示：「未コミット変更と work_tasks DB データは保持・未触。コミット・プッシュ禁止」
- リファクタリング中に作業を中断した場合に復元できるようにする

---

**最終更新**: 2026-11-25
