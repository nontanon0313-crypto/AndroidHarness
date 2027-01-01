# PR作成後のステータス管理: PRごとの「追加検証要/マージ待ち/完了」をJSONファイルで軽量に追跡する

"""pr_status_tracker - PRステータス追跡の試作

PRが作成された後、次のいずれの状態にあるかをJSONファイルで管理する。
  - needs_verification : 追加の検証が必要
  - awaiting_merge     : 検証済み、マージ待ち
  - blocked            : 何かの理由で保留
  - merged             : マージ済み（記録用に残す）

ファイル操作は原子的書き込み（一時ファイル + rename）で行い、
破損したJSONは自動で退避して再作成する。
"""

from __future__ import annotations

import json
import os
import sys
import tempfile
from datetime import datetime, timezone

# ---------------------------------------------------------------
# 定数
# ---------------------------------------------------------------
VALID_STATUSES = ("needs_verification", "awaiting_merge", "blocked", "merged")
DEFAULT_STORE = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),  # self/
    "reports",
    "pr_status.json",
)

# ---------------------------------------------------------------
# 内部ヘルパー
# ---------------------------------------------------------------

def _now_iso() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def _empty_store() -> dict:
    return {"version": 1, "updated_at": None, "prs": {}}


def _load_store(path: str) -> dict:
    """ステータストアを読み込む。壊れていたら退避して空ストアを返す。"""
    if not os.path.exists(path):
        return _empty_store()
    try:
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        if not isinstance(data, dict) or "prs" not in data:
            raise ValueError("unexpected structure")
        data.setdefault("prs", {})
        return data
    except (json.JSONDecodeError, ValueError, OSError):
        # 破損ファイルは .broken.<timestamp> に退避して作り直す
        broken = path + ".broken." + _now_iso().replace(":", "").replace("-", "")
        try:
            os.replace(path, broken)
        except OSError:
            pass
        return _empty_store()


def _save_store(path: str, store: dict) -> None:
    """原子的にストアを書き込む（一時ファイル -> rename）。"""
    store["updated_at"] = _now_iso()
    directory = os.path.dirname(path) or "."
    os.makedirs(directory, exist_ok=True)
    fd, tmp = tempfile.mkstemp(
        prefix=".pr_status_", suffix=".tmp", dir=directory
    )
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            json.dump(store, f, ensure_ascii=False, indent=2, sort_keys=True)
            f.write("\n")
        os.replace(tmp, path)  # 原子的に置換
    except BaseException:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        raise


# ---------------------------------------------------------------
# 公開API
# ---------------------------------------------------------------

def add_pr(
    path: str,
    pr_id: str,
    title: str = "",
    status: str = "needs_verification",
    extra: dict | None = None,
) -> dict:
    """PRを登録する。既存のpr_idは上書き（履歴はhistoryに積む）。"""
    if status not in VALID_STATUSES:
        raise ValueError(f"invalid status: {status!r} (valid: {VALID_STATUSES})")
    store = _load_store(path)
    entry = store["prs"].get(pr_id)
    if entry is None:
        entry = {
            "pr_id": pr_id,
            "title": title,
            "status": status,
            "created_at": _now_iso(),
            "updated_at": _now_iso(),
            "history": [],
            "notes": [],
        }
    else:
        entry["history"].append(
            {"at": entry["updated_at"], "status": entry["status"]}
        )
        if title:
            entry["title"] = title
    entry["status"] = status
    entry["updated_at"] = _now_iso()
    if extra:
        entry.update(extra)
    store["prs"][pr_id] = entry
    _save_store(path, store)
    return entry


def update_status(path: str, pr_id: str, status: str, note: str = "") -> dict:
    """PRのステータスを更新する。必要なら1行のメモをnotesに追加。"""
    if status not in VALID_STATUSES:
        raise ValueError(f"invalid status: {status!r} (valid: {VALID_STATUSES})")
    store = _load_store(path)
    entry = store["prs"].get(pr_id)
    if entry is None:
        raise KeyError(f"PR not found: {pr_id!r} (先に add_pr で登録してください)")
    entry["history"].append({"at": entry["updated_at"], "status": entry["status"]})
    entry["status"] = status
    entry["updated_at"] = _now_iso()
    if note:
        entry["notes"].append({"at": entry["updated_at"], "note": note})
    _save_store(path, store)
    return entry


def get_pr(path: str, pr_id: str) -> dict | None:
    """1件のPRエントリを返す。無ければ None。"""
    return _load_store(path)["prs"].get(pr_id)


def list_prs(path: str, status: str | None = None) -> list[dict]:
    """全件または指定ステータスのエントリを updated_at 昇順で返す。"""
    prs = list(_load_store(path)["prs"].values())
    if status is not None:
        prs = [p for p in prs if p["status"] == status]
    return sorted(prs, key=lambda p: p.get("updated_at", ""))


def needs_verification(path: str, pr_id: str) -> bool:
    """そのPRに追加検証が必要か。"""
    entry = get_pr(path, pr_id)
    return entry is not None and entry["status"] == "needs_verification"


def awaiting_merge(path: str, pr_id: str) -> bool:
    """そのPRがマージ待ちか。"""
    entry = get_pr(path, pr_id)
    return entry is not None and entry["status"] == "awaiting_merge"


def remove_pr(path: str, pr_id: str) -> bool:
    """PRエントリを削除する。削除できたら True。"""
    store = _load_store(path)
    if pr_id not in store["prs"]:
        return False
    del store["prs"][pr_id]
    _save_store(path, store)
    return True


def summary(path: str) -> dict:
    """ステータス別の件数サマリーを返す。"""
    counts = {s: 0 for s in VALID_STATUSES}
    for entry in _load_store(path)["prs"].values():
        st = entry.get("status")
        if st in counts:
            counts[st] += 1
    return counts


# ---------------------------------------------------------------
# 自己テスト（python3 pr_status_tracker.py で実行）
# ---------------------------------------------------------------

def _selftest() -> int:
    tmpdir = tempfile.mkdtemp(prefix="pr_status_selftest_")
    p = os.path.join(tmpdir, "pr_status.json")

    assert list_prs(p) == [], "empty store should be empty list"
    e = add_pr(p, "PR-1", title="first", status="needs_verification")
    assert e["status"] == "needs_verification"
    assert needs_verification(p, "PR-1") and not awaiting_merge(p, "PR-1")

    update_status(p, "PR-1", "awaiting_merge", note="検証OK")
    assert awaiting_merge(p, "PR-1")
    assert get_pr(p, "PR-1")["notes"][-1]["note"] == "検証OK"

    add_pr(p, "PR-2", title="second")
    add_pr(p, "PR-3", title="third", status="merged")
    s = summary(p)
    assert s == {
        "needs_verification": 1,
        "awaiting_merge": 1,
        "blocked": 0,
        "merged": 1,
    }, s
    assert len(list_prs(p, status="awaiting_merge")) == 1

    # 不正ステータスは拒否
    for bad in ("weird", ""):
        try:
            update_status(p, "PR-1", bad)
        except ValueError:
            pass
        else:
            raise AssertionError(f"should reject status {bad!r}")
    # 未登録PRの更新は拒否
    try:
        update_status(p, "NOPE", "merged")
    except KeyError:
        pass
    else:
        raise AssertionError("should reject unknown pr")

    assert remove_pr(p, "PR-3") and not remove_pr(p, "PR-3")
    assert summary(p)["merged"] == 0

    # 壊れたJSONは退避されて空ストアになる
    with open(p, "w", encoding="utf-8") as f:
        f.write("{ broken json !!")
    assert list_prs(p) == []
    assert any(name.startswith(".pr_status") is False for name in os.listdir(tmpdir))

    print("pr_status_tracker selftest: OK")
    return 0


if __name__ == "__main__":
    sys.exit(_selftest())
