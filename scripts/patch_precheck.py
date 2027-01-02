# self/scripts/patch_precheck.py: 危ない直しを弾く判定の下書き（self/selfcheck/patch_precheck.py と同じ内容の提出用写し）
"""出す直しの対象パスに安全の仕組みや記録のファイルが含まれるか判定する。

危ない直し（executor/、GitTools.kt、WorkspaceToolRouting.kt、
.github/workflows/、.harness-self.json、記録ファイル）を propose_self_patch
の前に機械で弾くための下書き。100 行以内を保つ。
"""

# 止めるべき一覧: 安全の仕組み
PROTECTED_PREFIXES = (
    "executor/",
    ".github/workflows/",
)
PROTECTED_NAMES = (
    "GitTools.kt",
    "WorkspaceToolRouting.kt",
    ".harness-self.json",
)
# 止めるべき一覧: 記録のファイル（ログ・ハッシュ・記録データ）
RECORD_SUFFIXES = (".log", ".jsonl", ".hash")
RECORD_NAMES = (
    "revert_log.txt",
    "token_usage_raw.jsonl",
    "file_hashes.hash",
    "hash_baselines.json",
    "gate_block_log.md",
)


def _normalize(path):
    """先頭の ./ と a/ b/ 接頭辞を除いて正規化する。"""
    p = str(path).strip()
    for prefix in ("./", "a/", "b/"):
        while p.startswith(prefix):
            p = p[len(prefix):]
    return p


def is_blocked(path):
    """1 つのパスが危ない直しに該当するかを True/False で返す。"""
    p = _normalize(path)
    name = p.rsplit("/", 1)[-1]
    if p.startswith(PROTECTED_PREFIXES):
        return True
    if name in PROTECTED_NAMES or p in PROTECTED_NAMES:
        return True
    if name in RECORD_NAMES or p.endswith(RECORD_SUFFIXES):
        return True
    return False


def precheck_paths(paths):
    """パス一覧を評価し {"verdict": "PASS"/"BLOCK", "blocked": [...]} を返す。"""
    blocked = [p for p in paths if is_blocked(p)]
    verdict = "BLOCK" if blocked else "PASS"
    return {"verdict": verdict, "blocked": blocked}


def precheck_patch_text(diff_text):
    """diff 文本から +++ / --- ヘッダのパスを取り出して precheck_paths する。"""
    paths = []
    for line in str(diff_text).splitlines():
        for mark in ("+++ ", "--- "):
            if line.startswith(mark):
                target = line[len(mark):].strip()
                if target and target != "/dev/null":
                    paths.append(target)
    return precheck_paths(paths)
