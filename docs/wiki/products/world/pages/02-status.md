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
| 仮想世界の部品（Python） | 234 個（文法の誤り 1） |
| 動かす入口 | 150 個 |
| 入口を実際に動かした | 8 個中 正常に終わった 6・時間切れ 0・誤り 2 |
| 入口からつながっていない部品 | 66 個（どこからも使われていない 63 個） |
| AI モデル・ネットを呼ぶ部品 | 0 個（住人の考えや会話に AI は使われていない） |
| 画面（描画） | なし（観察する画面は無い） |
| 決まった値だけを返す関数がある部品 | 41 個（仮の部品の疑い） |
| 中身が同じファイルの組 | 3 組 |
| 同じ名前のクラスが複数ある | 9 種類 |

## 役割ごとの部品（候補）

入口からつながって使われている部品と、どこにもつながっていない部品の数です。

| 役割 | 使われている | つながっていない |
|---|---|---|
| 会話 | 13 | 3 |
| 行動・判断 | 15 | 3 |
| 記憶 | 30 | 7 |
| 知識の共有 | 4 | 0 |
| 関係 | 21 | 23 |
| 記録（ログ） | 30 | 12 |
| 観測者 | 5 | 2 |
| 管理者 | 5 | 0 |
| 保存と復元 | 30 | 25 |

## 入口を動かした結果

| 入口 | 結果 | 出力の先頭 |
|---|---|---|
| run_agent.py | 正常 | Log file created |
| run_conversation_test.py | 誤り（1） |   File "/data/data/com.androidharness.executor/files/workspa |
| run_world.py | 正常 | 住人数: 3, 時刻: 0 |
| safety_stop/simulate_stop.py | 正常 | ============================================================ |
| scripts/run_introspection_cli.py | 誤り（2） | usage: run_introspection_cli.py [-h] [-o ファイル] [-q] path |
| sim/relations.py | 正常 | OK |
| sim/relationship_store.py | 正常 | 0.5 |
| sim/resident_thought.py | 正常 | resident_thought engine initialized |
