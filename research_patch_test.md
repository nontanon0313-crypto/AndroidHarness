# git diff の出力形式とパッチ適用の挙動調査

役割: コンテキスト不一致時に `git apply` と `patch`（toybox 版）がどう失敗するかの実験記録。

- 実施日: 2027-01-02 (JST)
- 環境: AndroidHarness 分離エグゼキュータ（Android 17 / arm64）
  - `git`: linux prefix 版（`.../files/linux/bin/git`）
  - `patch`: **/system/bin/patch = Android toybox 版**（GNU patch は未導入。GNU patch 独特の fuzz・.rej 挙動は本環境では未検証）
- 実験場所: `.harness-scratch/patchtest/repo`（git 初期済みのテストリポジトリ）
- 実験スクリプト: `.harness-scratch/patchtest/run_experiments.py`（hunk の行数カウントを自動検証してパッチを生成）
- テストファイル: `f.txt` = `line1`〜`line5` の 5 行

## 1. git diff の出力形式（確認できたもの）

```
diff --git a/f.txt b/f.txt
index b3c5a95..8c392b0 100644
--- a/f.txt
+++ b/f.txt
@@ -1,5 +1,5 @@
 line1
-line2
+line2 MOD
 line3
 line4
 line5
```

- ヘッダ `@@ -old_start,old_count +new_start,new_count @@` の count は
  「コンテキスト行（先頭空白）＋削除行（`-`）」と「コンテキスト行＋追加行（`+`）」の行数。
  **1 行でも数え違うと corrupt とみなされる**（§4-C 参照）。
- `git diff` は `a/`・`b/` プレフィックス付きなので `git apply -p1`（デフォルト）か `patch -p1` が必要。

## 2. 正常適用のベースライン（S）

| 実験 | 内容 | 結果 |
|---|---|---|
| S1 | `git apply --check p_good.patch`（git diff が生成した正常パッチ） | exit=0 |
| S2 | `git apply p_good.patch` | exit=0、ファイル変更される |

## 3. コンテキスト不一致（A・E）— 最重要

ファイルが `line2 MOD` に変化している状態に、旧側が `line2` のパッチを当てる:

| 実験 | ツール | 結果 |
|---|---|---|
| A1 | `git apply --check` | exit=1、stderr: `error: patch failed: f.txt:1` / `error: f.txt: patch does not apply` |
| A2 | `git apply` | exit=1、**ファイルは一切変更されない（アトミック）** |
| A3 | `patch -p1 --dry-run` | exit=1、stderr: `Hunk 1 FAILED 1/1.`＋拒否した hunk 全文を出力 |
| A4 | `patch -p1`（実適用） | exit=1、ファイル不変、**`.rej` ファイルは作られない**（toybox 版） |
| E2 | `patch -p1`（fuzz: コンテキスト 1 行違い） | exit=1、`Hunk 1 FAILED`。**toybox patch は fuzz 非対応** |
| E3 | `git apply`（同じ fuzz ケース） | exit=1、`patch failed`。**git apply も fuzz 非対応** |

要点:
- 両ツールとも「完全一致」を求める。部分一致・曖昧一致は許さない。
- エラーメッセージは `f.txt:1` の形で **ファイル名と失敗 hunk の開始行** を示すので、失敗箇所の特定に使える。
- GNU patch と異なり toybox patch は `.rej` を書かず、失敗 hunk を stderr に出すだけ。

## 4. その他の失敗モード

### B: 2-hunk パッチで hunk2 だけ不整合（line6 が存在しない）
- `git apply`（B1/B2）: exit=1、`patch failed: f.txt:3`。**hunk1 も適用されない = ファイル単位でアトミック（all-or-nothing）**。
- `patch`（B3, toybox）: exit=1、`Hunk 2 FAILED 3/3.`。**hunk1 は適用されず、ファイル全体が不変**（toybox patch も hunk 失敗時はファイルを書き換えない）。GNU patch なら hunk1 適用＋hunk2 を `.rej` への挙動になるはずだが未検証。

### C: ヘッダの行数と本文の行数不一致（corrupt patch）
- `git apply`（C1）: **exit=128**、`error: corrupt patch at p_corrupt.patch:8`（行番号付き）。適用前にパース錯誤で終了。
- `patch`（C2, toybox）: **exit=0 なのに何も適用されない**。サイレント無視で最も危険。→ 「patch の exit=0 を信じるな。適用後にファイル内容を確認すること」。

### D: 空白の扱い
- コンテキスト行の先頭空白違い（`  A` vs `A`）は `git apply` は default・`--ignore-space-change`・`--ignore-whitespace` すべてで exit=1（これらオプションは追加行の空白エラーの扱いであり、コンテキスト照合は緩まない）。
- toybox patch も同様に FAILED。

### F: -p レベル
- `patch -p0`: `a/f.txt` ではなく `b/f.txt` を探して `No such file or directory`（git diff は 2 つのパスを持つため -p0 は不可）。
- `git apply -p0`: `error: a/f.txt: No such file or directory`。
- `git apply -p2`: exit=128、`error: git diff header lacks filename information when removing 2 leading pathname components`。

## 5. 部分適用をどうするか（G）

- **`git apply --reject`（G1）**: 適用できる hunk だけ適用し、失敗 hunk を `f.txt.rej` に書き出す（exit=1 だが部分適用は成功）。
  ```
  --f.txt--      : line2 が NEW になる（hunk1 適用済み）
  --f.txt.rej--  : 拒否された hunk2 の全文
  ```
- `git apply -R`（G2）: リバース適用成功（exit=0）。「すでに適用済みか」の判定に使える。
- `git apply --3way`（G3）: blobs が無い shallow なリポジトリでは `error: repository lacks the necessary blob to perform 3-way merge` → `Falling back to direct application...` となり、旧側が一致していれば普通に適用された。

## 6. 自律パッチ適用時の指針（まとめ）

1. **事前検証は `git apply --check`** を使う（exit=0 なら適用可能。失敗時は `ファイル名:行番号` が得られる）。
2. `git apply` は**ファイル単位でアトミック**。1 hunk でも失敗すると全体不適用。部分的に進めたいなら `git apply --reject`（`.rej` を後処理）。
3. fuzz・曖昧一致は両ツールとも不可。**コンテキスト行は一字一句（空白含む）一致が必要**。行番号がずれていても内容が一致する位置を探して適用できる（E1 で正常適用を確認）。
4. `patch`（toybox）は corrupt patch でも **exit=0 で何もしない**ことがある。適用後のファイル内容検証（`git diff` やハッシュ比較）を必ず行う。
5. hunk ヘッダの行数は「空白＋`-`」「空白＋`+`」で数える。自動生成時はカウントをプログラムで検証する（`run_experiments.py` の仕組みを参照）。
6. git diff 由来パッチには `-p1`（またはデフォルト）が必要。`-p0` はパス解決に失敗する。
7. 注意: 本環境の `patch` は toybox 版。GNU patch（`pkg_install patch` で導入可）は「fuzz 最大でコンテキスト 2 行近く緩める」「失敗 hunk を `.rej` へ」「他 hunk は適用」という仕様とされるが、本記録では未検証。
