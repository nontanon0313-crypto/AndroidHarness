# パス在庫確認（self-diagnosis）

日時: 2025-12-24 23:46 (executor 側ワークスペース `executor://tasks/goal-rsi` で実施)
目的: 前回失敗の原因がパスの食い違いかを確認するため、実在パスを列挙する。

## 実在するファイル

### tasks/goal-rsi/ (`ls -la` の結果)
```
total 11
drwx------. 2 u0_a577 u0_a577 3452 Dec 24 23:34 .
drwx------. 3 u0_a577 u0_a577 3452 Dec 24 23:34 ..
-rw-------. 1 u0_a577 u0_a577 2691 Dec 24 23:34 world-integration-plan.md
```

- `tasks/goal-rsi/world-integration-plan.md` — 唯一の実在ファイル

### executor 側ワークスペース直下 (確認対象の2ファイル)
```
-rw-------. 1 u0_a577 u0_a577 6632 Dec 24 14:12 tests/test_integrated_agent_loop.py
-rw-------. 1 u0_a577 u0_a577 2800 Dec 23 19:50 tests/unittest_discover_investigation.md
```

- `tests/test_integrated_agent_loop.py` — 実在
- `tests/unittest_discover_investigation.md` — 実在

## 存在しなかったパス

| パス | 結果 |
|---|---|
| `tasks/goal-rsi/tests/` | `ls: cannot access 'tasks/goal-rsi/tests/': No such file or directory` |
| `tasks/goal-rsi/tests/unittest_discover_investigation.md` | 親ディレクトリが存在しないため不可 |
| `tasks/goal-rsi/tests/test_integrated_agent_loop.py` | 親ディレクトリが存在しないため不可 |

## 失敗コマンドとの対応

| 失敗していた参照パス | 実際の正しいパス | 対応 |
|---|---|---|
| `tasks/goal-rsi/tests/unittest_discover_investigation.md` | `tests/unittest_discover_investigation.md` (ワークスペース直下) | `tests/` は `tasks/goal-rsi/` ではなくワークスペース直下にある |
| `tasks/goal-rsi/tests/test_integrated_agent_loop.py` | `tests/test_integrated_agent_loop.py` (ワークスペース直下) | 同上 |
| `self-diagnosis-selfdiag-12242255.md` (掲示板 12/24 23:17 の失敗) | このワークスペースでは `tasks/goal-rsi/` 直下にも作業ルートにも未作成 | 前タスクが作成前に中断したため生成されず |
| `tasks/goal-rsi/world-integration-plan.md` | 同一パスで実在 (12/24 に作成済み) | 既存の self-diagnosis md は書き換えない方針どおり触らない |

### 結論
`tests/` ディレクトリは executor 側ワークスペース直下に存在し、`tasks/goal-rsi/tests/` という相対パスは誤り。
以後のタスクでは `tests/...` を参照する際はワークスペース直下のパスを使うこと。
