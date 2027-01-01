# 変更を取り消す手順（自分の写しの修正後）

自分の写し（ワークスペース上のコピー）を直したあとに、その変更を元に戻す手順。
60 行以内で管理する。

## 前提
- 作業は必ずブランチを切って行う（1つだけ作る）。
- 写しの変更はすべて git で追跡できる状態にしてから始める。

## 手順

1. 写しを複製して、修正用ブランチを切る。
   ```sh
   git checkout -b task/revert-steps
   ```
2. 写しの中身を修正する（ファイル編集・追記など）。
3. 変更内容を確認し、必要ならコミットする。
   ```sh
   git status
   git diff
   ```
4. 修正が不要になったり破綻したら、変更を元に戻す。
   戻しはブランチを切り戻す形で行う（写しが無くならないよう、直前の状態は残しておく）。
   ```sh
   git checkout ai-fix-guide-typo
   ```
5. 取り消しが正しく行われたか確認する（確認命令は1本だけ）。
   ```sh
   git checkout ai-fix-guide-typo && git status --short && git log --oneline -1
   ```
6. 確認で問題があれば、退避先へ変更を保存する。

## 確認命令（1本）
```sh
git checkout ai-fix-guide-typo && git status --short
```
これにより、変更が戻った状態でワーキングツリーが確認できる。

## 失敗したときの退避先
- 退避先: `.harness-scratch/revert-backup/`（ワークスペース内）
  - 戻し時に失敗した場合は、変更を加えたファイルをこのディレクトリに退避してから
    `git checkout ai-fix-guide-typo` で戻す。
  - 退避例:
    ```sh
    mkdir -p .harness-scratch/revert-backup
    cp -r <変更したファイル> .harness-scratch/revert-backup/
    ```

## 注意
- `git checkout` で戻すときは、コミット済みの変更と未コミットの変更を区別する。
- 未コミットの変更は退避先にコピーしてから戻すと、元に戻せなくなる事態を防げる。
- 確認命令は1本だけ実行し、結果を記録してから終える。
