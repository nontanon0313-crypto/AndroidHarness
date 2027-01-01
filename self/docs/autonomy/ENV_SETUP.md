# ENV_SETUP — 手順（自己修正・テスト）を試す環境の揃え方と確認

このファイルの役割: 「手順を試す環境」に必要なものの清单と、在り無を確かめる方法を書く。

## 必要なもの（4 点）

1. **python3 の版**
   - 実行コマンド: `python3 --version`
   - 2027-01-02 時点の実測値: Python 3.14.10
   - 基準: 3.10 以上があればよい（type 記法・match 文などが使える）。

2. **git**
   - 実行コマンド: `git --version`
   - 2027-01-02 時点の実測値: git version 2.56.1
   - 注意: 分離 Executor（サンドボックス）ではネットワークがなく `git remote -v` は無出力。
     リモート未設定のときは push/PR 手順をスキップする設計にする。

3. **作業場所の書き込み権**
   - 確認方法: `touch .harness-scratch/.wtest && rm .harness-scratch/.wtest` が成功すること。
   - 一時ファイルはワークスペース直下の `.harness-scratch/` に置く。
     `/tmp` や `/data/local/tmp` は使わない（harnesscratch パス以外は禁止）。
   - Gradle/Java を使う場合も `TMPDIR="$PWD/.harness-scratch"` を設定する。

4. **テストの置き場**
   - 既存の場所: `tests/`（自動検証用）と `test/`。新規テストは `tests/` に置き、
     一時スクリプトは `.harness-scratch/` に置く。
   - 名前衝突を避けるため、ファイル名に自分の作業用の接尾辞を付ける。

## 在り無の確認道具

`scripts/check_selfmodify_env.py` を実行する:

```sh
python3 scripts/check_selfmodify_env.py
```

出力に `python3` の行（版番号つき）が出れば、環境の 1 番目が揃っている。
各行は `[OK]` / `[NG]` で結果を示し、すべて `[OK]` なら exit code 0、
1 つでも `[NG]` なら exit code 1 で終わる。

## 既知の注意

- 検証ファイルの写しに `.git` が入っていないと「not a git repository」になる。
  スクリプトはリポジトリの存在チェックを持っておくこと。
- Python ファイルの作成は `write_file` 道具を使う（shell の printf リダイレクトだと
  永続化しない事象が過去にある）。
- コードは 1 ファイル 400 行以内、先頭に役割を 1 行書く。
