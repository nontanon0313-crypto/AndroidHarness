# stub_generator.py: ASTで対象ファイルのトップレベル関数名を抽出し、tests/ 配下にunittest形式の最小スケルトンを生成する
"""Generate unittest-style test stubs for top-level functions of a target file.

Usage:
    python3 stub_generator.py <target.py> [--tests-dir tests] [--force]

Parses <target.py> with the ast module, extracts top-level function names,
and writes one test method stub per function into
<tests_dir>/test_<target_stem>.py. Existing files are skipped unless --force.
"""

import argparse
import ast
import sys
from pathlib import Path

HEADER = '''"""Auto-generated test stubs for {module}.

Fill in the bodies of these tests later.
"""

import sys
import unittest
from pathlib import Path

# Make the target module importable when running from the tests/ directory.
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

{module_name} = __import__("{module}")


'''


def top_level_functions(tree: ast.Module) -> list:
    """Return names of functions/classes defined at module top level."""
    names = []
    for node in tree.body:
        if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            names.append(node.name)
        elif isinstance(node, ast.ClassDef):
            names.append(node.name)
    return names


def make_test_stub(func_name: str) -> str:
    """Build a minimal unittest test method skeleton for one name."""
    safe = func_name.replace("-", "_")
    return (
        f"    def test_{safe}(self):\n"
        f'        """TODO: test {func_name}()."""\n'
        f"        self.fail('not implemented: {safe}')\n"
    )


def make_test_class(module_stem: str, func_names: list) -> str:
    """Build the TestCase class containing all stubs."""
    class_name = "".join(part.capitalize() for part in module_stem.split("_")) or "Module"
    lines = [f"class Test{class_name}(unittest.TestCase):"]
    if not func_names:
        lines.append("    pass")
    else:
        for name in func_names:
            lines.append("")
            lines.append(make_test_stub(name).rstrip("\n"))
    lines.append("")
    lines.append("")
    lines.append('if __name__ == "__main__":')
    lines.append("    unittest.main()")
    return "\n".join(lines) + "\n"


def generate_stub_file(target: Path, tests_dir: Path) -> Path:
    """Parse target and write the stub test file; return its path."""
    source = target.read_text(encoding="utf-8")
    tree = ast.parse(source, filename=str(target))
    func_names = top_level_functions(tree)
    module_stem = target.stem
    module_name = module_stem

    out_path = tests_dir / f"test_{module_stem}.py"
    content = HEADER.format(module=module_stem, module_name=module_name)
    content += make_test_class(module_stem, func_names)
    out_path.write_text(content, encoding="utf-8")
    return out_path


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(
        prog="stub_generator",
        description="Generate unittest stubs for top-level functions of a Python file.",
    )
    parser.add_argument("target", help="Python file to parse")
    parser.add_argument("--tests-dir", default="tests", help="output directory (default: tests)")
    parser.add_argument("--force", action="store_true", help="overwrite existing stub file")
    args = parser.parse_args(argv)

    target = Path(args.target)
    if not target.is_file():
        print(f"error: target not found: {target}", file=sys.stderr)
        return 1

    tests_dir = Path(args.tests_dir)
    tests_dir.mkdir(parents=True, exist_ok=True)

    out_path = tests_dir / f"test_{target.stem}.py"
    if out_path.exists() and not args.force:
        print(f"skip: {out_path} already exists (use --force to overwrite)", file=sys.stderr)
        return 0

    try:
        written = generate_stub_file(target, tests_dir)
    except SyntaxError as exc:
        print(f"error: cannot parse {target}: {exc}", file=sys.stderr)
        return 2

    print(f"wrote {written}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
