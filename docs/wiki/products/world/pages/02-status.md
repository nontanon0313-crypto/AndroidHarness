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
| 仮想世界の部品（Python） | 270 個（文法の誤り 2） |
| 動かす入口 | 176 個 |
| 入口を実際に動かした | 8 個中 正常に終わった 5・時間切れ 0・誤り 3 |
| 入口からつながっていない部品 | 72 個（どこからも使われていない 67 個） |
| AI モデル・ネットを呼ぶ部品 | 2 個 |
| 画面（描画） | なし（観察する画面は無い） |
| 決まった値だけを返す関数がある部品 | 47 個（仮の部品の疑い） |
| 中身が同じファイルの組 | 4 組 |
| 同じ名前のクラスが複数ある | 10 種類 |

## 役割ごとの部品（候補）

入口からつながって使われている部品と、どこにもつながっていない部品の数です。

| 役割 | 使われている | つながっていない |
|---|---|---|
| 会話 | 15 | 2 |
| 行動・判断 | 15 | 3 |
| 記憶 | 30 | 7 |
| 知識の共有 | 4 | 0 |
| 関係 | 22 | 23 |
| 記録（ログ） | 30 | 12 |
| 観測者 | 7 | 1 |
| 管理者 | 5 | 0 |
| 保存と復元 | 30 | 27 |

## 入口を動かした結果

| 入口 | 結果 | 出力の先頭 |
|---|---|---|
| ai/world_io.py | 誤り（1） | usage: python3 ai/world_io.py <world_state.json> |
| ai/world_list.py | 正常 | __init__.py |
| ai/world_sim.py | 正常 | ok |
| ai/world_state_io.py | 正常 | saved: ai/world_state.json |
| ai/world_step.py | 正常 | tick=1 agents=0 |
| ai/world_step_check.py | 正常 | 更新前 tick=1 agents=0 |
| executor:/tasks/goal-rsi/ai/world_step_check.py | 誤り（1） | Traceback (most recent call last): |
| run_agent.py | 誤り（1） | Traceback (most recent call last): |
