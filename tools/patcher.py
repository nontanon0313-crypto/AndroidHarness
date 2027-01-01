# Diff適用用パッチ実行ラッパー
import subprocess
import os

def apply_diff(diff_content: str, target_file: str) -> bool:
    """Unified Diffを入力として受け取り、ターゲットファイルへ適用する"""
    if not os.path.exists(target_file):
        return False

    # パッチを一時ファイルに保存
    os.makedirs(".harness-scratch", exist_ok=True)
    patch_file = os.path.join(".harness-scratch", "temp.patch")
    with open(patch_file, "w") as f:
        f.write(diff_content)

    try:
        # -p0: パッチヘッダーの a/ b/ プレフィックスを除去せずそのまま使う
        # -i: パッチファイルを指定
        result = subprocess.run(
            ["patch", "-p0", "-i", patch_file, target_file],
            capture_output=True,
            text=True,
        )
        return result.returncode == 0
    except Exception:
        return False
    finally:
        if os.path.exists(patch_file):
            os.remove(patch_file)
