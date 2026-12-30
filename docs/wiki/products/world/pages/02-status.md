---
id: status
title: 今の実態（自動の調査）
category: 仕様
order: 2
files: []
docs: []
features:
---
# 今の実態（自動の調査）

端末の中で、仮想世界のコードを読み、入口を実際に動かして調べた結果です（ソースは外に出していません）。

| 項目 | 結果 |
|---|---|
| 仮想世界の部品（Python） | 223 個（文法の誤り 1） |
| 動かす入口 | 130 個 |
| 入口を実際に動かした | 8 個中 正常に終わった 4・時間切れ 0・誤り 4 |
| 入口からつながっていない部品 | 78 個（どこからも使われていない 72 個） |
| AI モデル・ネットを呼ぶ部品 | 1 個 |
| 画面（描画） | なし（観察する画面は無い） |
| 決まった値だけを返す関数がある部品 | 47 個（仮の部品の疑い） |
| 中身が同じファイルの組 | 2 組 |
| 同じ名前のクラスが複数ある | 10 種類 |

## 役割ごとの部品（候補）

入口からつながって使われている部品と、どこにもつながっていない部品の数です。

| 役割 | 使われている | つながっていない |
|---|---|---|
| 会話 | 12 | 3 |
| 行動・判断 | 10 | 3 |
| 記憶 | 30 | 11 |
| 知識の共有 | 3 | 0 |
| 関係 | 13 | 17 |
| 記録（ログ） | 30 | 14 |
| 観測者 | 5 | 1 |
| 管理者 | 3 | 0 |
| 保存と復元 | 30 | 29 |

## 入口を動かした結果

| 入口 | 結果 | 出力の先頭 |
|---|---|---|
| run_agent.py | 誤り（1） | Traceback (most recent call last): |
| run_conversation_test.py | 誤り（1） | Traceback (most recent call last): |
| run_world.py | 誤り（1） | Traceback (most recent call last): |
| safety_stop/simulate_stop.py | 正常 | ============================================================ |
| scripts/run_introspection_cli.py | 誤り（2） | usage: run_introspection_cli.py [-h] [-o ファイル] [-q] path |
| sim/deque_memory_demo.py | 正常 | Memory buffer size: 5 |
| sim/fixed_seed_3step.py | 正常 | tick=1 pos=(1,-1) |
| sim/fixed_seed_test.py | 正常 | tick=1 pos=(1,-1) |
