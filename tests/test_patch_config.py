# test_patch_config.py - unit tests for self/tools/patch_config.py
import importlib.util
import json
import os
import tempfile
import unittest

_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
_MODULE_PATH = os.path.join(_ROOT, "self", "tools", "patch_config.py")
_spec = importlib.util.spec_from_file_location("patch_config", _MODULE_PATH)
patch_config = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(patch_config)

ConfigError = patch_config.ConfigError
load_config = patch_config.load_config


class LoadConfigTest(unittest.TestCase):
    """Verify load_config validation, defaults, and error handling."""

    def setUp(self):
        scratch = os.path.join(_ROOT, ".harness-scratch")
        os.makedirs(scratch, exist_ok=True)
        fd, self.path = tempfile.mkstemp(suffix=".json", dir=scratch)
        os.close(fd)

    def tearDown(self):
        if os.path.exists(self.path):
            os.remove(self.path)

    def _write(self, data):
        with open(self.path, "w", encoding="utf-8") as fh:
            json.dump(data, fh)

    def test_valid_config_returns_dict_with_defaults(self):
        self._write({
            "target_dirs": ["src"],
            "max_diff_lines": 500,
            "branch_prefix": "patch/",
            "output_dir": "out",
        })
        cfg = load_config(self.path)
        self.assertIsInstance(cfg, dict)
        for key in ("target_dirs", "max_diff_lines", "branch_prefix", "output_dir",
                    "unified_diff_lines", "context_lines", "strip_trailing_ws"):
            self.assertIn(key, cfg)
        self.assertEqual(cfg["target_dirs"], ["src"])
        self.assertEqual(cfg["max_diff_lines"], 500)
        self.assertEqual(cfg["unified_diff_lines"], 3)
        self.assertEqual(cfg["context_lines"], 3)
        self.assertTrue(cfg["strip_trailing_ws"])

    def test_missing_required_key_raises_config_error(self):
        self._write({
            "max_diff_lines": 100,
            "branch_prefix": "p/",
            "output_dir": "o",
        })
        with self.assertRaises(ConfigError) as ctx:
            load_config(self.path)
        self.assertIn("config_error", str(ctx.exception))

    def test_wrong_type_raises_config_error(self):
        self._write({
            "target_dirs": ["src"],
            "max_diff_lines": "many",
            "branch_prefix": "p/",
            "output_dir": "o",
        })
        with self.assertRaises(ConfigError) as ctx:
            load_config(self.path)
        self.assertIn("config_error", str(ctx.exception))

    def test_bool_rejected_for_int_key(self):
        self._write({
            "target_dirs": ["src"],
            "max_diff_lines": True,
            "branch_prefix": "p/",
            "output_dir": "o",
        })
        with self.assertRaises(ConfigError) as ctx:
            load_config(self.path)
        self.assertIn("config_error", str(ctx.exception))

    def test_missing_file_raises_config_error(self):
        missing = os.path.join(self.path, "does_not_exist.json")
        with self.assertRaises(ConfigError) as ctx:
            load_config(missing)
        self.assertIn("config_error", str(ctx.exception))


if __name__ == "__main__":
    unittest.main()
