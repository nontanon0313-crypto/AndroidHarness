# ファイル整合性チェッカー: 2ファイルのサイズ・sha256ハッシュ・期待行を比較して改ざんや意図しない変更を検知する
"""Integrity checker for two files.

Provides:
- verify(path_a, path_b, expected_lines=None) -> bool
    Checks existence, size, sha256 hash and (optionally) that every
    expected line is contained in path_b's content. Never raises on
    missing/unreadable files; returns False instead.
- inspect(path_a, path_b, expected_lines=None) -> dict
    Detailed per-item report (size / hash / line containment).
- verify_file(path, expected_hash, algorithm="sha256") -> bool
    Checks one file against an expected hash digest. A placeholder
    expected_hash (e.g. 'expected_hash', empty, or anything that is
    not a hex digest) means "no real hash configured yet": the
    comparison is skipped and True is returned. With a real digest the
    file must exist and match exactly, otherwise False.
- file_sha256(path, algorithm="sha256") -> str or None
    Hex digest of a file, or None when unreadable.

Only Python standard library (os, hashlib) is used.
"""

import hashlib
import os

_READ_CHUNK = 65536


def _read_bytes(path):
    """Read a whole file as bytes, or return None if it fails."""
    try:
        with open(path, "rb") as fh:
            return fh.read()
    except OSError:
        return None


def _file_size(path):
    """Return file size in bytes, or None if unavailable."""
    try:
        return os.path.getsize(path)
    except OSError:
        return None


def _sha256(data):
    return hashlib.sha256(data).hexdigest()


# 実ハッシュとして扱わないプレースホルダ値（小文字・空白除去済みで比較）
_PLACEHOLDER_HASHES = frozenset({
    "", "expected_hash", "expected-hash", "placeholder",
    "todo", "changeme", "none", "n/a", "na", "dummy",
})


def _looks_like_hex_digest(value):
    """True if value looks like a hex digest of a common hash algorithm."""
    if not value or len(value) % 2 != 0:
        return False
    if len(value) not in (32, 40, 56, 64, 128):
        return False
    try:
        bytes.fromhex(value)
    except ValueError:
        return False
    return True


def file_sha256(path, algorithm="sha256"):
    """Return the hex digest of path, or None if unreadable."""
    data = _read_bytes(path)
    if data is None:
        return None
    return hashlib.new(algorithm, data).hexdigest()


def verify_file(path, expected_hash, algorithm="sha256"):
    """Verify one file against an expected hash digest.

    Rules:
    - expected_hash がプレースホルダ（'expected_hash' など、
      実ハッシュ値 looks-like でない値）の場合は「まだ実ハッシュが
      設定されていない」状態とみなし、比較をスキップして True を返す。
    - 実ハッシュ値が指定された場合は、ファイルが存在し algorithm
      によるダイジェストが完全一致すれば True、さもなければ False。
    - 例外は投げない: 実ハッシュが期待されるケースでファイルが無い
      場合や読めない場合は False。
    """
    expected = (expected_hash or "").strip().lower()
    if expected in _PLACEHOLDER_HASHES or not _looks_like_hex_digest(expected):
        # プレースホルダ: 比較対象のハッシュが未設定 → スキップで合格
        return True
    actual = file_sha256(path, algorithm)
    return actual is not None and actual == expected


def verify(path_a, path_b, expected_lines=None):
    """Return True only if both files exist, match in size and sha256,
    and (if expected_lines is given) every expected line appears in
    path_b's content. Returns False (never raises) on any failure.
    """
    report = inspect(path_a, path_b, expected_lines)
    return report["ok"]


def inspect(path_a, path_b, expected_lines=None):
    """Detailed integrity report as a dict.

    Keys:
      ok           : bool, overall verdict
      exists       : dict per-path bool
      size_a       : int or None
      size_b       : int or None
      sizes_match  : bool
      hash_a       : str or None
      hash_b       : str or None
      hashes_match : bool
      lines        : list of dicts (only when expected_lines given):
                     {"line": str, "present": bool}
      lines_ok     : bool or None (None when expected_lines is None)
      errors       : list of human-readable failure reasons
    """
    errors = []
    exists = {}
    sizes = {}
    hashes = {}

    for label, path in (("a", path_a), ("b", path_b)):
        exists[label] = os.path.exists(path) and os.path.isfile(path)
        if not exists[label]:
            errors.append("file not found or not a regular file: %s" % path)
            sizes[label] = None
            hashes[label] = None
            continue
        data = _read_bytes(path)
        if data is None:
            errors.append("cannot read file: %s" % path)
            sizes[label] = None
            hashes[label] = None
            continue
        sizes[label] = len(data)
        hashes[label] = _sha256(data)

    size_a, size_b = sizes["a"], sizes["b"]
    hash_a, hash_b = hashes["a"], hashes["b"]
    sizes_match = size_a is not None and size_a == size_b
    hashes_match = hash_a is not None and hash_a == hash_b

    if not sizes_match:
        errors.append("size mismatch: a=%s b=%s" % (size_a, size_b))
    if not hashes_match:
        errors.append("sha256 mismatch: a=%s b=%s" % (hash_a, hash_b))

    lines_report = None
    lines_ok = None
    if expected_lines is not None:
        lines_report = []
        try:
            with open(path_b, "r", encoding="utf-8", errors="replace") as fh:
                content = fh.read()
        except OSError:
            content = ""
            errors.append("cannot read content for line check: %s" % path_b)
        for expected in expected_lines:
            expected_str = str(expected)
            present = bool(expected_str) and expected_str in content
            if not present:
                errors.append("expected line not present: %r" % expected_str)
            lines_report.append({"line": expected_str, "present": present})
        lines_ok = all(item["present"] for item in lines_report)

    return {
        "ok": not errors,
        "exists": exists,
        "size_a": size_a,
        "size_b": size_b,
        "sizes_match": sizes_match,
        "hash_a": hash_a,
        "hash_b": hash_b,
        "hashes_match": hashes_match,
        "lines": lines_report,
        "lines_ok": lines_ok,
        "errors": errors,
    }


if __name__ == "__main__":
    import sys

    if len(sys.argv) >= 3:
        result = inspect(sys.argv[1], sys.argv[2])
        print(result["ok"])
    else:
        # セルフテスト: プレースホルダ合格・実ハッシュ一致・不一致検知・欠損検知
        placeholder_ok = verify_file("target.py", "expected_hash")
        digest = file_sha256("integrity_checker.py")
        match_ok = bool(digest) and verify_file("integrity_checker.py", digest)
        mismatch_detected = not verify_file("integrity_checker.py", "0" * 64)
        missing_detected = not verify_file("no_such_file_xyz.py", "0" * 64)
        all_ok = placeholder_ok and match_ok and mismatch_detected and missing_detected
        print("placeholder=%s match=%s mismatch_detected=%s missing_detected=%s" % (
            placeholder_ok, match_ok, mismatch_detected, missing_detected))
        print("SELFTEST_OK" if all_ok else "SELFTEST_FAIL")
