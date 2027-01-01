# repair_attempt_logger.py: Logs code repair attempts to JSONL for pattern analysis.
import json
import os
from datetime import datetime

LOG_FILE = "repair_attempts.jsonl"

def log_attempt(message, result, error_message=None):
    """Logs a repair attempt to LOG_FILE."""
    entry = {
        "timestamp": datetime.now().isoformat(),
        "message": message,
        "result": result,
        "error_message": error_message
    }
    with open(LOG_FILE, "a", encoding="utf-8") as f:
        f.write(json.dumps(entry, ensure_ascii=False) + "\n")
    return entry
