# 仮想世界データ構造の試作記録

役割: 長期目標の仮想世界について、self/ 内の既存設計を読み直してデータ構造の一つ（世界状態と履歴の「第 2 層」）を試作記録としてまとめるもの。

作成日: 2027-01-02（JST）

## 1. 読んだ既存設計

| ファイル | 内容 |
|---|---|
| self/docs/autonomy/VIRTUAL_WORLD_DESIGN.md | 利用者の設計指示（AI住人・会話・Observer・Administrator・記憶と知識） |
| self/docs/virtual_world_data_structure.md | 「静的定義＋動的履歴」の 2 層データ構造の設計記録 |
| self/ 仮想世界データ構造の再確認.md | 設計と実装の食い違い・不足 10 項目の書き出し |
| self/virtual_world_prototype.py | グリッド world と 1 エージェントのプロトタイプ |
| self/proto/world_model.py / self/sim/engine.py | 第 1 層（Location/Entity）と tick 進行の実装 |

## 2. 今回選ぶデータ構造: EventLog（出来事ログ）

既存設計全体から一つ取り上げて試作記録にするのは、動的履歴の中心である EventLog。
理由: 設計指示の「Observer が全住人の活動を記録し、会話から知識獲得・行動変更・結果までを追跡できる構造」と「経験学習（過去の経験を次回の意思決定に使う）」は、どちらも完全な EventLog があれば成立する。逆に EventLog が欠けていると、再確認記録の不足 4・5（永続化と Event スキーマ未確定）が残り、仮想世界のリプレイ・分析・自己改善実験のすべてが止まる。

## 3. 確定したスキーマ（試作）

1 レコード 1 エントリ、追記のみ。既存の不足 5 の食い違いを解消する形へ寄せる。

```
Event {
  event_id:     一意な文字列（例: "ev.000123"）  // 設計指示 6 の「イベントID」に対応
  tick:         整数（0 始まり、1 tick = 1 時間）
  agent:        住人（エージェント）id
  kind:         "action" | "conversation" | "knowledge" | "goal" | "relationship" | "admin"
  action:       行動名（"eat" | "move" | "rest" | "talk" | ...）
  from:         行動前の場所の id（移動以外でも記録）
  to:           行動後の場所の id
  payload:      kind ごとの詳細（会話なら発言・相手、知識なら獲得した内容と情報源）
  needs_delta:  { 欲求名 -> 変化量 }
  ok:           成功したかどうか
  reason:       失敗理由（ok=false のときだけ、自由記述の要約）
  causes:       元になった event_id のリスト（因果の連鎖）
}
```

設計上の判断:

1. `kind` を持たせる — 設計指示は行動ログ・会話ログ・知識ログ・関係性ログなど 11 種類のログを区別して求める。別ファイルに分けず 1 本の EventLog に kind で出し分けると、Observer の分析（「会話から知識獲得へどう広がったか」）が 1 本の時系列で追える。
2. `causes` を持たせる — 「住人Aが森で資源を発見 → Bに共有 → Cにも伝播」をイベントIDで辿るには因果リストが必要（設計指示 6 の観測ログの例がまさにそれ）。
3. `payload` は kind ごとの自由構造にする — 会話が長くなるほど Event の必須項目は増えるため、必須の骨格（tick/agent/kind/from/to/ok）だけ固定し、中身は kind ごとに検証スキーマを増やす。
4. `reason` は失敗時のみ — 再確認記録の「失敗は失敗理由とともに記録」が未実装だった点（不足 5）を埋める。

## 4. トップレベルの永続化形式

再確認記録の不足 4 に対応し、既存設計（virtual_world_data_structure.md 3.3）のスキーマをそのまま採用する:

```
{
  "schema_version": 1,
  "world":   { locations, edges, entities },   // 第 1 層（静的定義）
  "states":  [ WorldState, ... ],              // tick ごとの状態（tick 昇順）
  "events":  [ Event, ... ],                   // EventLog（tick 昇順）
  "config":  { tick_per_day: 24, seed: 20270102, ... }
}
```

WorldState は `{tick, entities: {entity_id -> {location_id, needs, inventory}}}`。states は states 配列から、events は events 配列から復元でき、両方揃っていればリプレイが可能。

## 5. 整合性ルール

1. event_id は世界全体で一意、tick は単調非減少。
2. `agent` は存在する住人 id、`from`/`to` は存在する Location を指す（第 1 層の参照整合性と同じ規則）。
3. `causes` は自分より小さい event_id だけを指す（未来のイベントを参照しない＝閉路なし）。
4. `ok=false` のときだけ `reason` が存在する。

## 6. 既存実装からの移行メモ

- engine.py の `{tick, action, before, after, ok}` は `{tick, action, from, to, ok}` に項目名を揃えるだけで移行できる。agent と needs_delta は追加フィールド。
- virtual_world_prototype.py の agent.log（タプル）は kind="action" の Event に展開する。
- 住人の記憶・知識そのものは EventLog に保存しない。EventLog は「起きたこと」の正であり、記憶はそこから Observer・住人ごとに要約して作る派生データとする（設計指示 12 の情報分離: 住人が全世界を無条件に知らない構造を守る）。

## 7. この試作記録の位置づけ

これはデータ構造の一つの試作記録であり、実装ではない。次のステップは、このスキーマで validate_event_data を書き、第 2 層（states/events）の JSON 書き出しを world_model.py に追加すること。完了確認の基準は「events 配列から同じ状態にたどり着けるリプレイが 1 本通ること」。
