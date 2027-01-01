# ログ全体を読み込まず直近の重要ログだけを抽出して要約する tail 方式ユーティリティ
import os
import re

# 重要ログの判定パターン（中断・エラー・失敗系）
IMPORTANT_PATTERNS = [
    re.compile(r"output_loop_aborted"),
    re.compile(r"repeated_status_answer_suppressed"),
    re.compile(r"tool_call_signature_repeat"),
    re.compile(r"Token limit reached"),
    re.compile(r"ERROR|FATAL|Exception"),
    re.compile(r"repeat_block_runaway|runaway-block"),
]

# 無視するノイズ行（Heartbeat や ping 系の雑談ログ）
NOISE_PATTERNS = [
    re.compile(r"^(\s*)(heartbeat|ping|tick|debug\s*$)", re.IGNORECASE),
]


def _is_important(line):
    """行が重要ログか判定する。"""
    for pat in NOISE_PATTERNS:
        if pat.search(line):
            return False
    for pat in IMPORTANT_PATTERNS:
        if pat.search(line):
            return True
    return False


def _estimate_tokens(text):
    """おおよそのトークン数を見積もる（空白区切りの語数ベース）。"""
    return len(text.split())


def tail_read(path, max_bytes=64 * 1024):
    """ファイル末尾の max_bytes だけを読み込む（ファイル全体は読まない）。"""
    try:
        size = os.path.getsize(path)
        with open(path, "rb") as f:
            if size > max_bytes:
                f.seek(size - max_bytes)
            data = f.read()
        return data.decode("utf-8", errors="replace")
    except OSError:
        return ""


def summarize_tail(path, max_bytes=64 * 1024, max_lines=50):
    """末尾だけを読み、重要行を最大 max_lines 本に絞って要約テキストを返す。"""
    content = tail_read(path, max_bytes=max_bytes)
    if not content:
        return ""
    lines = content.splitlines()
    important = [ln for ln in lines if _is_important(ln)]
    if not important:
        # 重要行がなければ直近 n 行にフォールバック
        important = lines[-max_lines:]
    else:
        important = important[-max_lines:]
    return "\n".join(important)


def summarize(log_dir="self", max_lines_per_file=50):
    """ディレクトリ内のログファイル群を tail 方式で要約し、削減レポートを返す。"""
    total_before = 0
    total_after = 0
    files = 0
    for dirpath, _dirs, filenames in os.walk(log_dir):
        for fn in filenames:
            if not fn.endswith((".log", ".jsonl", ".txt")):
                continue
            path = os.path.join(dirpath, fn)
            try:
                before_size = os.path.getsize(path)
            except OSError:
                continue
            summary = summarize_tail(path, max_lines=max_lines_per_file)
            after_text = summary
            before_text = open(path, "r", encoding="utf-8", errors="replace").read() \
                if before_size <= 4 * 1024 * 1024 else ""
            total_before += _estimate_tokens(before_text) if before_text else before_size // 4
            total_after += _estimate_tokens(after_text)
            files += 1
    return {
        "files": files,
        "tokens_before": total_before,
        "tokens_after": total_after,
        "reduction_pct": (
            round(100.0 * (total_before - total_after) / total_before, 1)
            if total_before else 0.0
        ),
    }


def _demo():
    """合成ログで 50% 以上のトークン削減を実証する。"""
    scratch = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".harness-scratch")
    os.makedirs(scratch, exist_ok=True)
    demo_path = os.path.join(scratch, "demo_app.log")

    # 1000 行のダミーログを生成（大半はノイズ、10 行が重要ログ）
    lines = []
    for i in range(990):
        lines.append(f"2026-01-01T10:{i//60:02d}:{i%60:02d} DEBUG heartbeat tick counter={i} status=ok payload_padding=aaaaaaaaaa")
    lines.insert(500, "2026-01-01T10:08:20 ERROR output_loop_aborted repeated tool call detected")
    lines.insert(800, "2026-01-01T10:13:20 WARN repeated_status_answer_suppressed after 3 identical replies")

    with open(demo_path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))

    report = summarize(scratch)
    return demo_path, report


def main():
    demo_path, report = _demo()
    print(f"demo log: {demo_path}")
    print(f"files summarized: {report['files']}")
    print(f"tokens before tail-summarization: {report['tokens_before']}")
    print(f"tokens after  tail-summarization: {report['tokens_after']}")
    print(f"reduction: {report['reduction_pct']}%")
    if report["reduction_pct"] >= 50.0:
        print("OPTIMIZED: token reduction >= 50% verified")
    else:
        print("FAILED: reduction below 50%")
        raise SystemExit(1)


if __name__ == "__main__":
    main()
