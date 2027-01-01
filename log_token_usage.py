# 役割: 環境変数に設定されたトークン使用量を token_usage.csv に記録する
import csv
import os
from datetime import datetime, timezone
from pathlib import Path

OUTPUT = Path("token_usage.csv")

FIELDS = ["timestamp", "provider", "model", "input_tokens", "output_tokens", "total_tokens"]


def read_env():
    provider = os.environ.get("TOKEN_USAGE_PROVIDER", "unknown")
    model = os.environ.get("TOKEN_USAGE_MODEL", "unknown")
    input_tokens = int(os.environ.get("TOKEN_USAGE_INPUT_TOKENS", "0"))
    output_tokens = int(os.environ.get("TOKEN_USAGE_OUTPUT_TOKENS", "0"))
    return provider, model, input_tokens, output_tokens


def main():
    provider, model, input_tokens, output_tokens = read_env()
    total = input_tokens + output_tokens
    timestamp = datetime.now(timezone.utc).isoformat()
    row = [timestamp, provider, model, str(input_tokens), str(output_tokens), str(total)]
    with OUTPUT.open("a", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        if f.tell() == 0:
            writer.writerow(FIELDS)
        writer.writerow(row)
    print(f"token_usage.csv updated: {provider}/{model} total={total}")


if __name__ == "__main__":
    main()
