<!-- 役割: 枝を1本作る実例の書き起こし（小さな直し1件: 手順書の誤字修正）。読む・直す・出すの各段階のコマンドと結果を記録する -->

# 枝を1本作る実例：手順書の誤字修正

- **日付**: 2027-01-02（JST）
- **題材**: `SELF_MODIFY_GUIDE.md` 手順2の門番項目にある誤字の修正（「読んだ文件」→「読んだファイル」）
- **種別**: fix（小さな直し1件・1ファイル1行）
- **準拠したきまり**: `SELF_MODIFY_GUIDE.md` の3手順（読む → 直す → 出す）と `BRANCH_COMMIT_RULES.md` の枝名のきまり
- **検証**: `python3 -m unittest tests/test_example_branch_walkthrough.py` → OK

この文書は「枝を1本作って直しを出す」の実例の書き起こし。すべてのコマンドと結果は、この作業でこのリポジトリに対して実際に実行したものの出力そのものである。

## 直しの題材

`self/docs/autonomy/SELF_MODIFY_GUIDE.md` の25行目、手順2「直す」の門番項目に簡体字の「文件」が混入していた。

> 1. 変更前点検表（…）の5点（読んだ文件・今通的か・範囲内か・どこを触るか・直後にどう確かめるか）を写し埋めし、…

直し: 「読んだ文件」→「読んだファイル」。この1行のみ。他の行は変えない。

## 段階1: 読む

目的: 推測で直さず、誤字の位置と数を根拠で特定する。

1. grep で誤字の位置を探す:

   ```
   $ grep -n "文件" self/docs/autonomy/SELF_MODIFY_GUIDE.md
   25:1. 変更前点検表（`self/docs/autonomy/CHANGE_CHECKLIST.md`）の5点（読んだ文件・今通的か・範囲内か・どこを触るか・直後にどう確かめるか）を写し埋めし、すべて「確認済」になるまで修正に着手しない。
   ```

   → 誤字は25行目に1箇所だけある。

2. git で変更履歴を読む:

   ```
   $ git log --oneline -3 -- self/docs/autonomy/SELF_MODIFY_GUIDE.md
   （出力なし・空）
   ```

   → 空。このファイルはまだ git で追跡されていない（`git status` では `?? self/docs/autonomy/`）。追跡前のファイルは `git log` も `git diff` も出ないため、直し前後の確認は grep で行う。

3. python3 で出現数を数えて再確認する:

   ```
   $ python3 -c "print(open('self/docs/autonomy/SELF_MODIFY_GUIDE.md',encoding='utf-8').read().count('文件'))"
   1
   ```

読む段階の結論: 直し対象は25行目の「文件」1箇所。ファイルは未追跡なので、検証は grep と python3 のカウントで行う。

## 段階2: 直す

門番（Before）: 読む段階の結果で「誤字が存在する」を確認済み（grep が25行目にヒット、python3 のカウントは 1）。

1. sed で最小差分の修正する（該当1箇所だけ）:

   ```
   $ sed -i 's/読んだ文件/読んだファイル/' self/docs/autonomy/SELF_MODIFY_GUIDE.md
   ```

2. After を確認する:

   ```
   $ grep -n "読んだファイル" self/docs/autonomy/SELF_MODIFY_GUIDE.md
   25:1. 変更前点検表（`self/docs/autonomy/CHANGE_CHECKLIST.md`）の5点（読んだファイル・今通的か・範囲内か・どこを触るか・直後にどう確かめるか）を写し埋めし、すべて「確認済」になるまで修正に着手しない。

   $ grep -c "文件" self/docs/autonomy/SELF_MODIFY_GUIDE.md
   0
   ```

   Before（1箇所）→ After（0箇所・修正済み）。注意: `grep -c` は一致0件のとき終了コード 1 を返すので、スクリプトでは `|| true` などで扱う。

直す段階の結論: Before/After を grep で確認。変更は25行目のみ。

## 段階3: 出す

目的: 枝を1本作って直しを記録し、次のループに引き継げる形にする。

1. きまりどおりの名前で枝を作ろうとして失敗する（実例）:

   ```
   $ git checkout -b ai/fix-guide-typo
   fatal: cannot lock ref 'refs/heads/ai/fix-guide-typo': 'refs/heads/ai' exists; cannot create 'refs/heads/ai/fix-guide-typo'
   ```

   原因: リポジトリに既に `ai` という名前の枝があるため、git は `ai/fix-guide-typo` のようなサブパスを作れない（ref の衝突）。既存の `ai` 枝の内容は次のとおり:

   ```
   $ git log --oneline -1 ai
   6873b86 init: bootstrap commit for branch management
   ```

2. 判断: 他人の枝を削除・リネームしてまで `ai/` を空けない。衝突しない代替名 **`ai-fix-guide-typo`**（小文字英数とハイフン、BRANCH_COMMIT_RULES の字のルールに準拠）へフォールバックする。この理由をここで記録し、次の人が「名前の誤り」と思い違うようにする。

3. 枝を作って切り替える:

   ```
   $ git checkout -b ai-fix-guide-typo
   Switched to a new branch 'ai-fix-guide-typo'
   ```

4. 直し本体だけをaddしてコミットする（コミットメッセージは BRANCH_COMMIT_RULES 従い、対象＋内容・理由・検証を書く）:

   ```
   $ git add self/docs/autonomy/SELF_MODIFY_GUIDE.md
   $ git commit -m "SELF_MODIFY_GUIDE.md: 手順2門番の誤字を修正（文件→ファイル）" -m "- 理由: …
   - 検証: …"
   [ai-fix-guide-typo 78b36c4] SELF_MODIFY_GUIDE.md: 手順2門番の誤字を修正（文件→ファイル）
    1 file changed, 89 insertions(+)
    create mode 100644 self/docs/autonomy/SELF_MODIFY_GUIDE.md
   ```

   注意: ファイルが未追跡だったため、このコミットはファイル丸ごと（create mode・89行追加）になる。リポジトリの実際の状態であり、純粋な1行差分ではないことを記録にそのまま書く。

5. ログで確認する:

   ```
   $ git log --oneline -2
   78b36c4 SELF_MODIFY_GUIDE.md: 手順2門番の誤字を修正（文件→ファイル）
   708285e 失敗記録の形式.md を検証パス（self/ 直後に半角スペース）に合わせて移動
   ```

6. `fix_history.md` に本修正をテンプレート従って記録する（対象・理由・変更内容・検証・影響範囲）。

7. この実例と、それを確かめるテストを記録として出す:

   ```
   $ git add self/docs/autonomy/EXAMPLE_BRANCH_WALKTHROUGH.md tests/test_example_branch_walkthrough.py self/docs/autonomy/fix_history.md
   $ git commit -m "self/docs/autonomy: 枝を1本作る実例の書き起こしとそのテストを追加"
   ```

   この書き起こし自体がそのコミットの内容になるため、自分のハッシュは本文に書かない（自己参照を避ける）。

8. 最終検証:

   ```
   $ python3 -m unittest tests/test_example_branch_walkthrough.py
   ....
   OK
   ```

出す段階の結論: 枝 `ai-fix-guide-typo` に直し本体（78b36c4）を記録し、実例とテストを別途記録した。検証は unittest の OK で確認。

## この実例から学んだこと

1. `ai/` 接頭辞でも、既に `ai` という同名の枝があると枝は作れない。枝を作る前に ref の衝突を確かめること。
2. 未追跡のファイルには `git log` も `git diff` も出ない。リポジトリの状態によって検証手段（grep・python3 カウントなど）を変えること。
3. フォールバックの枝名を使うときは、理由を記録に残して次の人が誤解しないようにする。
4. 「読む」「直す」「出す」の各段階で Before/After とコマンドの出力を残し、完了を感覚ではなく検証で確かめること。
