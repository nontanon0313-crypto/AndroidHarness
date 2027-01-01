# 役割: 仮想世界の「場所(Location)」と「エンティティ(Entity)」の階層構造を表現し JSON 化するための最小データモデル（1ファイル）
"""world_model: 場所とエンティティの相互関係を表現する最小データ構造。

- Location: 場所（子場所を持つ階層ノード）。エンティティを内包できる。
- Entity: 存在するもの（人物・物など）。どの Location に所属するかを持つ。
- World: 複数 Location のルート。to_json / save_json で階層構造 JSON を生成。
- validate_world_data: world_schema.json に従う簡易検証（依存なしの手書きチェック）。
- 実行すると world_sample.json を生成し、内容と検証結果を表示する。
"""

from __future__ import annotations

import json
from dataclasses import dataclass, field
from pathlib import Path
from typing import Optional

SCHEMA_PATH = Path(__file__).parent / "world_schema.json"
SAMPLE_OUTPUT = Path(__file__).parent / "world_sample.json"


@dataclass
class Entity:
    """世界に存在するもの（人物・動物・物）。必ず 1 つの Location に所属する。"""

    id: str
    name: str
    kind: str  # "person" | "animal" | "object" など
    location_id: str
    tags: list[str] = field(default_factory=list)

    def to_dict(self) -> dict:
        return {
            "id": self.id,
            "name": self.name,
            "kind": self.kind,
            "location_id": self.location_id,
            "tags": list(self.tags),
        }

    @classmethod
    def from_dict(cls, data: dict) -> "Entity":
        return cls(
            id=data["id"],
            name=data["name"],
            kind=data["kind"],
            location_id=data["location_id"],
            tags=list(data.get("tags", [])),
        )


@dataclass
class Location:
    """場所。parent_id で親-location を指し、children で子階層を持つ。"""

    id: str
    name: str
    parent_id: Optional[str] = None
    description: str = ""
    children: list["Location"] = field(default_factory=list)
    entities: list[Entity] = field(default_factory=list)

    def add_child(self, child: "Location") -> None:
        child.parent_id = self.id
        self.children.append(child)

    def add_entity(self, entity: Entity) -> None:
        self.entities.append(entity)

    def iter_all(self) -> list["Location"]:
        """自分自身を含む全子孫を列挙（深さ優先）。"""
        out = [self]
        for child in self.children:
            out.extend(child.iter_all())
        return out

    def to_dict(self) -> dict:
        return {
            "id": self.id,
            "name": self.name,
            "parent_id": self.parent_id,
            "description": self.description,
            "children": [c.to_dict() for c in self.children],
            "entities": [e.to_dict() for e in self.entities],
        }

    @classmethod
    def from_dict(cls, data: dict) -> "Location":
        loc = cls(
            id=data["id"],
            name=data["name"],
            parent_id=data.get("parent_id"),
            description=data.get("description", ""),
        )
        loc.children = [cls.from_dict(c) for c in data.get("children", [])]
        loc.entities = [Entity.from_dict(e) for e in data.get("entities", [])]
        return loc


@dataclass
class World:
    """ルート。名前付き Location の森を持つ。"""

    name: str
    locations: list[Location] = field(default_factory=list)

    def add_location(self, loc: Location) -> None:
        if loc.parent_id is not None:
            raise ValueError("ルートに追加する Location の parent_id は None であること")
        self.locations.append(loc)

    def find_location(self, loc_id: str) -> Optional[Location]:
        for root in self.locations:
            for loc in root.iter_all():
                if loc.id == loc_id:
                    return loc
        return None

    def to_dict(self) -> dict:
        return {
            "name": self.name,
            "locations": [loc.to_dict() for loc in self.locations],
        }

    def to_json(self, indent: int = 2) -> str:
        return json.dumps(self.to_dict(), ensure_ascii=False, indent=indent)

    def save_json(self, path: Path = SAMPLE_OUTPUT) -> Path:
        path.write_text(self.to_json() + "\n", encoding="utf-8")
        return path

    @classmethod
    def from_dict(cls, data: dict) -> "World":
        world = cls(name=data["name"])
        world.locations = [Location.from_dict(l) for l in data.get("locations", [])]
        return world

    @classmethod
    def load_json(cls, path: Path) -> "World":
        return cls.from_dict(json.loads(path.read_text(encoding="utf-8")))


def validate_world_data(data: dict) -> list[str]:
    """world_schema.json の要点を手元で検査し、違反メッセージのリストを返す（空なら正常）。

    依存ライブラリなしの最小検証。チェック項目:
    - 顶层に name, locations が必要
    - Location: id/name が文字列、parent_id は文字列か null、children/entities は配列
    - Entity: id/name/kind/location_id が文字列、tags は配列
    - location_id は実在する Location を指すこと
    """
    errors: list[str] = []
    if not isinstance(data, dict):
        return ["トップレベルはオブジェクトであること"]
    if "name" not in data or not isinstance(data["name"], str):
        errors.append("name が文字列でない/不足")
    locations = data.get("locations")
    if not isinstance(locations, list):
        errors.append("locations は配列であること")
        return errors

    known_ids: set[str] = set()

    def check_location(loc, path: str) -> None:
        if not isinstance(loc, dict):
            errors.append(f"{path}: location はオブジェクト")
            return
        for key in ("id", "name"):
            if not isinstance(loc.get(key), str):
                errors.append(f"{path}: {key} が文字列でない/不足")
        pid = loc.get("parent_id")
        if pid is not None and not isinstance(pid, str):
            errors.append(f"{path}: parent_id は文字列か null")
        lid = loc.get("id")
        if isinstance(lid, str):
            if lid in known_ids:
                errors.append(f"{path}: id '{lid}' が重複")
            known_ids.add(lid)
        children = loc.get("children", [])
        if not isinstance(children, list):
            errors.append(f"{path}: children は配列")
        else:
            for i, child in enumerate(children):
                check_location(child, f"{path}/children[{i}]")
        entities = loc.get("entities", [])
        if not isinstance(entities, list):
            errors.append(f"{path}: entities は配列")
        else:
            for i, ent in enumerate(entities):
                check_entity(ent, f"{path}/entities[{i}]", known_ids)

    def check_entity(ent, path: str, loc_ids: set) -> None:
        if not isinstance(ent, dict):
            errors.append(f"{path}: entity はオブジェクト")
            return
        for key in ("id", "name", "kind", "location_id"):
            if not isinstance(ent.get(key), str):
                errors.append(f"{path}: {key} が文字列でない/不足")
        tags = ent.get("tags", [])
        if not isinstance(tags, list) or not all(isinstance(t, str) for t in tags):
            errors.append(f"{path}: tags は文字列配列")
        loc_id = ent.get("location_id")
        if isinstance(loc_id, str) and loc_id not in loc_ids:
            errors.append(f"{path}: location_id '{loc_id}' が実在しない")

    for i, loc in enumerate(locations):
        check_location(loc, f"locations[{i}]")
    # 2nd pass: entities の location_id 解決（全 id 確定後に検証）
    for loc in locations:
        def collect(l):
            for child in l.get("children", []) or []:
                collect(child)
        collect(loc)
    # 実在 id 集合で再チェック
    def check_entities_against(data_ids: set) -> None:
        def walk(l):
            for ent in l.get("entities", []) or []:
                if isinstance(ent, dict):
                    lid = ent.get("location_id")
                    if isinstance(lid, str) and lid not in data_ids:
                        errors.append(f"location_id '{lid}' が実在しない")
            for child in l.get("children", []) or []:
                if isinstance(child, dict):
                    walk(child)
        for loc in locations:
            if isinstance(loc, dict):
                walk(loc)
    check_entities_against(known_ids)
    return errors


def build_sample_world() -> World:
    """location と entity を含む階層構造のサンプル World を返す。"""
    town = Location(id="loc_town", name="中央都市", description="世界の最初の階層-location")
    market = Location(id="loc_market", name="市場", description="にぎわう商業地区")
    tavern = Location(id="loc_tavern", name="酒場", description="情報交換の場")
    forest = Location(id="loc_forest", name="東の森", description="危険な woodland 地帯")
    town.add_child(market)
    market.add_child(tavern)
    town.add_entity(Entity(id="ent_mayor", name="町長", kind="person",
                           location_id="loc_town", tags=["leader", "npc"]))
    market.add_entity(Entity(id="ent_merchant", name="行商人", kind="person",
                             location_id="loc_market", tags=["shop"]))
    tavern.add_entity(Entity(id="ent_map", name="古い地図", kind="object",
                             location_id="loc_tavern", tags=["quest"]))
    forest.add_entity(Entity(id="ent_wolf", name="狼", kind="animal",
                             location_id="loc_forest", tags=["hostile"]))
    world = World(name="試作世界A")
    world.add_location(town)
    world.add_location(forest)
    return world


def main() -> None:
    world = build_sample_world()
    path = world.save_json()
    print(f"generated: {path}")
    reloaded = World.load_json(path)
    print(f"reload ok: name={reloaded.name}, roots={len(reloaded.locations)}")
    errors = validate_world_data(reloaded.to_dict())
    if errors:
        print("validation FAILED:")
        for e in errors:
            print(" -", e)
    else:
        print("validation ok (sample world)")
    # 不正データの Negative テスト
    bad = {"name": "bad", "locations": [{"id": "l1", "name": "x",
           "entities": [{"id": "e1", "name": "y", "kind": "person",
                         "location_id": "missing_loc", "tags": []}]}]}
    bad_errors = validate_world_data(bad)
    assert bad_errors, "不正データは検出されるはず"
    print(f"negative test ok: {len(bad_errors)} error(s) detected")


if __name__ == "__main__":
    main()
