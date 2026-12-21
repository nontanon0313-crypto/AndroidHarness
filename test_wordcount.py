import unittest

from wordcount import count_words


class TestWordCount(unittest.TestCase):
    def test_counts_words(self):
        self.assertEqual(count_words("a bb  ccc\nd\n"), 4)
        self.assertEqual(str(count_words("a bb  ccc\nd\n")), "4")

    def test_empty_file(self):
        self.assertEqual(count_words(""), 0)

    def test_counts_words_in_file_content(self):
        self.assertEqual(count_words("a bb  ccc\nd\n"), len("a bb  ccc\nd\n".split()))


if __name__ == "__main__":
    unittest.main()
