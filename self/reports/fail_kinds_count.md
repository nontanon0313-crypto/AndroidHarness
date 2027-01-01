# 失敗の種類ごとの件数

- 生成日時: 2027-01-02T03:25:56+09:00
- 対象: /data/data/com.androidharness.executor/files/workspace/tasks/goal-rsi/self 内のログファイル（6 ファイルに失敗記録あり）

## 種類ごとの合計

| 失敗の種類 | 件数 |
| --- | ---: |
| VERIFICATION_FAILED | 25 |
| TASK_FAILED | 26 |
| OUTPUT_LOOP | 0 |
| API_ERROR | 35 |
| EXCEPTION | 25 |
| TIMEOUT | 15 |
| IO_ERROR | 14 |
| PARSE_ERROR | 9 |
| MIDRUN_CHECK_FAIL | 0 |
| UNKNOWN | 11 |

## ファイル別の内訳

| ファイル | VERIFICATION_FAILED | TASK_FAILED | OUTPUT_LOOP | API_ERROR | EXCEPTION | TIMEOUT | IO_ERROR | PARSE_ERROR | MIDRUN_CHECK_FAIL | UNKNOWN |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| reports/diagnostic_report.json | 6 | 6 | 0 | 14 | 6 | 0 | 4 | 2 | 0 | 4 |
| reports/diagnostic_report.txt | 2 | 2 | 0 | 4 | 2 | 0 | 2 | 2 | 0 | 2 |
| reports/failure_patterns.json | 8 | 8 | 0 | 8 | 8 | 2 | 2 | 2 | 0 | 2 |
| reports/self_diagnosis.json | 9 | 9 | 0 | 9 | 9 | 12 | 6 | 3 | 0 | 3 |
| scripts/anomaly_rules.json | 0 | 1 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| tests/debug_log.txt | 0 | 0 | 0 | 0 | 0 | 1 | 0 | 0 | 0 | 0 |

> 注: JSON の件数表（counts など）を優先して読み、無ければテキスト中のトークンを数える。
> 1行に同じ種類が複数あっても 1 件として数える。
