import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

WORDCOUNT = Path(__file__).parent / "wordcount.py"


def run_wordcount(content):
    with tempfile.NamedTemporaryFile(
        mode="w", encoding="utf-8", delete=False, suffix=".txt"
    ) as f:
        f.write(content)
        tmp = f.name
    try:
        result = subprocess.run(
            [sys.executable, str(WORDCOUNT), tmp],
            capture_output=True,
            text=True,
            check=True,
        )
        return result.stdout.strip()
    finally:
        Path(tmp).unlink(missing_ok=True)


class TestWordCount(unittest.TestCase):
    def test_counts_words(self):
        self.assertEqual(run_wordcount("a bb  ccc\nd\n"), "4")

    def test_empty_file(self):
        self.assertEqual(run_wordcount(""), "0")


if __name__ == "__main__":
    unittest.main()
