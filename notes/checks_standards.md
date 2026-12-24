# Checks 標準（確認方法の使い分け）

完了判定のチェック項目（file_exists / file_contains / command）を書くときのルール。
各項目には OK / NG の例を1行ずつ示す。

## 1. 3種の確認方法の使い分け

| 確認方法 | 使う場面 |
|---|---|
| file_exists | 「ファイルが存在する」ことだけを確認したいとき |
| file_contains | 「ファイルが特定の文字列を含む」ことを確認したいとき |
| command | コマンドを実行して「実行が成功し・出力が期待の文字列を含む」ことを確認したいとき |

- 使い分けの原則：
  - 存在確認だけなら file_exists を使い、command を使わない。
  - 中身確認まで必要なら file_contains を使う。
  - 挙動確認（実行・テスト・ビルド）が必要なら command を使う。

## 2. path はフォルダでなくファイルを指す

- file_exists / file_contains の path は必ず「ファイルのパス」にする。フォルダのパスは使わない。
  - OK: `notes/checks_standards.md` が存在する
  - NG: `notes` が存在する（フォルダを指している）

## 3. text は出力にそのまま現れる文字、大文字小文字を区別する

- file_contains の text は、ファイル内に「そのまま（正確に）現れる文字列」を書く。
- 一致は区分される。大文字・小文字・全角・半角・空白の違いがあると検出されない。
  - OK: 出力が `sample check OK` を含むなら text は `sample check OK`
  - NG: 出力が `sample check OK` なのに text が `Sample Check ok`

## 4. grep -q や /dev/null で出力を消さない

- command の確認は「出力に期待の文字列がある」で成り立つ。
  - 出力を空にする `grep -q` や `/dev/null` リダイレクトは使わない。
  - 確認に使う文字列は、コマンド実行の stdout にそのまま現れること。
  - OK: `python3 verify_samples.py`（stdout に `sample check OK` を出す）
  - NG: `python3 verify_samples.py | grep -q "sample check OK" && echo ok`（-q で出力が消える）

## 5. 書込先は作業場所内（/tmp 不可）

- 確認で使うファイル・一時ファイルは、必ず作業場所（ワークスペース）内に書く。
  - OK: `.harness-scratch/out.txt` に書いて from 確認
  - NG: `/tmp/out.txt` に書く（/tmp は禁止）

## 6. スクリプト・Python の実行方法

- シェルスクリプトは `bash x.sh` で、Python は `python3 x.py` で実行する。
  - OK: `bash run_check.sh`
  - NG: `sh run_check.sh`（bash を使わない）・`python x.py`（python3 を使わない）

## 7. 数字だけ出す確認

- コマンドが数字だけ stdout に出す場合、text はその数字そのものを書く。
  - OK: `echo 10` に対して text は `10`
  - NG: text が `10行` や `OK: 10` など、出力にない文字を含む
