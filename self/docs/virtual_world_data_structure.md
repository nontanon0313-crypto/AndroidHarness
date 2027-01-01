# 仮想世界データ構造の設計記録

役割: 仮想世界を作るためのデータ構造を、自分の考えで整理した設計記録（既存の試作 world_model.py / virtualworld_design.md を土台に、土台となる考え方を定義する）。

作成日: 2027-01-02（JST）

## 1. 設計の基本方針

仮想世界のデータ構造は「世界が何であるか（静的構造）」と「世界に何が起きたか（動的履歴）」を分けて考える。
静的構造はほぼ不変で探索しやすく、動的履歴は追記のみで保存しやすい。この 2 層に分けると、保存・検証・再生（リプレイ）がすべて単純になる。

- 第 1 層: ワールド定義（World Definition）— 場所・エンティティ・ルール
- 第 2 層: 世界状態と履歴（World State & Log）— tick ごとの状態と出来事

## 2. 第 1 層: ワールド定義のデータ構造

### 2.1 Location（場所）

場所は階層ノードとして表現する。親への参照 `parent_id` と子のリスト `children` を持つ。
設計の理由: 現実の地理（国＞都道府県＞市…）と同じ構造にすると、エージェントの移動・情報の伝播・権限スコープを同じデータ構造で扱える。

```
Location {
  id:          一意な文字列（例: "loc.forests.well"）
  name:        表示名
  parent_id:   親場所の id（ルートは null）
  description: 説明文
  children:    子場所の id リスト
}
```

### 2.2 Entity（エンティティ）

エンティティは必ず 1 つの Location に所属する（単一所有制約）。
設計の理由: 「どこにあるか」を常に一意に決まるようにすると、観測（その場所で見えるもの）と移動（所属の書き換え）の処理が単純化される。

```
Entity {
  id:          一意な文字列
  name:        表示名
  kind:        "person" | "animal" | "object"
  location_id: 所属場所の id（存在する Location を指さなければならない）
  tags:        分類用の文字列リスト
}
```

### 2.3 Edge（接続）と Need（欲求）

- Edge: 場所同士を結ぶ方向付きの接続。`{from, to, cost}` で表す。移動コストは行動の点数決定に使う。
- Need: エージェントの内部状態。名前・現在値・最大値・重みのリストで持つ。
  例: `{name: "hunger", value: 60, max: 100, weight: 1.2}`。
  深刻度は `urgency = (max - value) * weight` で計算する（virtualworld_design.md と同じ式）。

### 2.4 整合性ルール（参照整合性）

1. `location_id` は必ず存在する Location を指す。
2. `parent_id` は閉路を作ってはならない（木構造を保証）。
3. id は世界全体で一意。

検証は world_model.py の validate_world_data（world_schema.json 準拠）ですでに実施しており、このルールはそのまま引き継ぐ。

## 3. 第 2 層: 世界状態と履歴のデータ構造

### 3.1 WorldState（スナップショット）

ある tick における世界の状態全体。書き換えではなく「追記」で保存するため、tick をキーにした辞書ではなくリスト（時系列配列）で持つ。

```
WorldState {
  tick:        整数（0 始まり、1 tick = 1 時間）
  entities:    { entity_id -> {location_id, needs, inventory} }
}
```

### 3.2 EventLog（出来事ログ）

tick ごとに起きたことを 1 レコード 1 エントリで追記する。リプレイと分析はここで可能な限り行い、WorldState からは復元できる。

```
Event {
  tick:     整数
  agent:    エージェント id
  action:   行動名（"eat" | "move" | "rest" | ...）
  from:     行動前の場所（移動以外でも記録）
  to:       行動後の場所
  needs_delta: { need名 -> 変化量 }
  ok:       成功したかどうか（失敗は失敗理由とともに記録）
}
```

設計の理由: 行動ループの「記録 (Reflect)」段はこの EventLog への追記そのものである。ログが完全なら、最初の状態から同じ行動列を再現すれば world を同じ状態にたどり着け、デバッグと検証が容易になる。

### 3.3 永続化形式

すべて JSON で保存する。トップレベルは次のスキーマを持つ（past に記録した失敗—スキーマ未定義での書き出しによる手戻り—を避けるため、先にこのスキーマを確定させる）。

```
{
  "schema_version": 1,
  "world":   { locations, edges, entities },   // 第 1 層
  "states":  [ WorldState, ... ],              // 第 2 層（tick 昇順）
  "events":  [ Event, ... ],                   // 第 2 層（tick 昇順）
  "config":  { tick_per_day: 24, ... }
}
```

## 4. 既存の試作との対応

| この設計の要素 | 既存の実装 |
|---|---|
| Location / Entity / World の階層と JSON 化 | self/proto/world_model.py |
| 行動ループ（観測→評価→決定→実行→記録） | self/docs/virtualworld_design.md |
| tick 進行とシミュレーション | self/sim/engine.py |

本記録はこれらの個別実装を「静的定義＋動的履歴」の 2 層データ構造に統一し、今後の拡張（他エージェント、物品の経済、学習）の足場とする。

## 5. 次の拡張候補

1. inventory（所持品）を Entity に持たせ、物品の移動経済を追加する。
2. EventLog に因果関係（causes リスト）を持たせ、行動の連鎖をたどれるようにする。
3. 複数エージェントを同期させるための tick 順の決定（乱数シードの共有）を規定する。
