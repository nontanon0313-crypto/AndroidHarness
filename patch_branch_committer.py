# 差分コミット用ヘルパ: 日付から feature/self-patch-YYYYMMDD ブランチ名を作り staging/commit のコマンド列を組み立てて返す(既定では実行しない)。
import shlex


def branch_name(date_str: str) -> str:
    """日付文字列から feature/self-patch-YYYYMMDD 形式のブランチ名を作る。

    入力は "2027-01-17" や "20270117" などでもよい(ハイフンを除去する)。
    """
    digits = "".join(ch for ch in str(date_str) if ch.isdigit())
    if len(digits) != 8:
        raise ValueError(f"cannot parse date from {date_str!r}")
    return f"feature/self-patch-{digits}"


def resolve_branch(name: str, existing_branches) -> str:
    """既存ブランチと衝突する場合、末尾に連番サフィックスを付けて回避する。

    例: "feature/self-patch-20270117" が既にある場合は
    "feature/self-patch-20270117-2" などを返す。
    """
    existing = set(existing_branches or ())
    candidate = name
    counter = 2
    while candidate in existing:
        candidate = f"{name}-{counter}"
        counter += 1
    return candidate


def build_commands(
    date_str: str,
    repo_path: str = "self",
    clone_dir: str = ".harness-scratch/patch-clone",
    paths=None,
    message: str = "self patch",
    existing_branches=None,
    execute: bool = False,
):
    """見本リポジトリの複製だけで staging/commit するコマンド列を組み立てて返す。

    既定では実行せずリストを返すだけ(execute=True でもこの関数は実行しない。
    呼び出し側が execute を確認してから各コマンドを実行することを想定)。
    戻り値: (commands: list[str], branch: str, executed: bool)
    """
    if paths is None:
        paths = ["."]
    base = branch_name(date_str)
    branch = resolve_branch(base, existing_branches)

    q_repo = shlex.quote(repo_path)
    q_clone = shlex.quote(clone_dir)
    q_branch = shlex.quote(branch)
    q_msg = shlex.quote(message)
    q_paths = " ".join(shlex.quote(p) for p in paths)

    commands = [
        f"git clone --shared {q_repo} {q_clone}",
        f"cd {q_clone}",
        f"git checkout -b {q_branch}",
        f"git add -- {q_paths}",
        f"git commit -m {q_msg}",
    ]
    return commands, branch, execute


def main():
    import sys

    date_str = sys.argv[1] if len(sys.argv) > 1 else "20270101"
    commands, branch, executed = build_commands(date_str)
    print(f"branch: {branch}")
    for cmd in commands:
        print(cmd)
    print(f"(executed: {executed})")


if __name__ == "__main__":
    main()
