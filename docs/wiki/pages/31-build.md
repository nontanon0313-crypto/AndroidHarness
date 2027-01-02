---
id: build
title: ビルド・CI と更新
about: コードを直してから、あなたの端末に新しい版が自動で入るまでの流れと、仕様サイト・進捗ページが作り直されるしくみ。
forYou: 更新がいつ・どうやって端末に届くか、届かないときに何が原因かが分かります。
category: 基盤
order: 31
files: [.github/workflows/nightly.yml, scripts/page_check.py, scripts/wiki_sync_check.py, .github/workflows/pr-build.yml, .github/workflows/wiki.yml, app/src/main/java/com/androidharness/app/tools/CiBuildResultTool.kt, app/src/main/java/com/androidharness/app/automation/SilentInstaller.kt, scripts/build_wiki.py, scripts/wiki_readable.py, scripts/build_products.py]
docs: [BUILD_PROCEDURE.md, repowiki/74-build-ci-and-testing.md]
related: [improvement, guardrails]
features:
  - 0 時を過ぎたら前日の成果がすぐ見えるよう、端末は日が変わったら評価の集計を 15 分を待たずに作り直し、仕様サイト・進捗ページは押し込みが無くても 0:01 と 0:20（日本時間）に作り直す。GitHub の定時は遅れることがあるので、端末の書き戻しの後（Pages の作り直しのたび）に元データが 0 時より前なら作り直しを起こす見張り（wiki_midnight.yml）と、定期点検の違和感検知（wiki_fresh の失敗で作り直しを起こす）が予備になる | 実装済み | 01/02 00:44 利用者「0時に更新されているようにして」。ResultsReporter・wiki.yml（b66e882）。01/03 定時の遅れで見張り wiki_midnight.yml を足した
  - 本体の自分での更新が Android に断られた（INSTALL_FAILED_VERIFICATION_FAILURE。出どころの疑いは端末の Google Play プロテクトの「アプリのスキャン」で、01/01 利用者が無効にした）版は、その版について 1 回だけ「本体を入れる（自動で入らなかった）」の通知を出し、押せばその場で入れる（01/01 利用者「初回だけは通知出しても良かった」）。
  - 起動時に、自分が作って残ったインストールのセッションを全部捨てる（Android の確認待ちのまま残ると 1 アプリの上限で Too many active sessions になり、本体の自己更新が止まる。01/01 11:57〜12:28 に発生）。補助アプリの初回の通知の種類（チャンネル）は起動時に先に作る（受け手だけが動いたときに通知が黙って捨てられていた。01/01 12:09 利用者「通知来なかったよ」） | 検証済み | 01/01 HarnessApp・SilentInstaller。13:05 に本体 cb75cbc が入り、起動時に残りのセッションを片付けたのを記録で確かめた。捨てるのは同じアプリで書き込みが済んだセッションだけ（書き込み中まで捨てて確認用アプリの更新を壊した 13:03 の直し）
  - インストールは 1 回の確認で 1 つだけ、前のインストールから 5 分空けて行う（補助アプリ→本体の順。Android の確認が要ると分かった補助アプリの版は自動では入れ直さない。同じもの・同じ版は 6 回まで）。取ってあるのに入らなかった本体も、間を空けて入れ直す。通知や設定から入れるときも 1 つずつで、入り終わったら残りの通知をもう一度出す。更新の通知は専用の種類（重要度 高）に出し、出せたか・通知の許可の有無を記録に残す（01/01 13:14 利用者「一気に全てインストールできず、1個ずつ時間を開けながらインストールしないといけない」） | 実装済み | 01/01 CiBuildResultTool.installNext・SilentInstaller。端末確認待ち（13:22〜13:26 に補助アプリが 1 つずつ入ったのは利用者の操作による）
  - 本体が最新でも、入っていない補助アプリ（実行用・確認用）はその版ごとに 1 回入れを試す（入らなければ初回だけ 1 つの通知）。Android の確認待ちのまま使わないインストールのセッションはその場で捨て、新しく作る前に同じアプリの古いセッションも捨てる（残ると 1 アプリ 50 個の上限で Too many active sessions になり、本体の更新まで入らなくなる。01/01 11:20 に発生） | 実装済み | 01/01 CiBuildResultTool・SilentInstaller.abandonStale。端末確認待ち
  - ビルドと試験は GitHub Actions だけ（手元での Gradle ビルドは禁止） | 検証済み | nightly.yml
  - 端末が成功したビルドを取り込み、確認なしでインストールする。01/01 利用者「更新の際何もチェックするものがないから自動で良い」で、安全の仕組みに関わる変更・差分を確かめられない版も確認なしで入れる（Android 11 以前だけ通知から入れる） | 実装済み | 12/19〜・01/01 CiBuildResultTool。端末確認待ち
  - インストールの通知（取得中・タップしてインストール）とアプリを開いたときのインストール画面は出さない（01/01 05:56 利用者「またインストール通知が来たんだが？」）。Android が確認を求めて入らないアプリ（前にファイルの画面などから入れた補助アプリ）と、入れるのに失敗した版は記録にだけ残し、違和感 install_blocked で Claude が気付く | 実装済み | 01/01 SilentInstallReceiver・anomalies.py。端末確認待ち
  - 確認なしで入らない補助アプリ（実行用 1〜3・確認用）があるときだけ、補助アプリ全部で 1 つの通知を、その版について 1 回だけ出す。押すと補助アプリを 1 つずつ入れる（1 回入れれば以後は確認なし・通知も出ない）。設定の GitHub の画面の「補助アプリを入れる」からも入れられる（01/01 10:25 利用者「初回だけは通知出しても良かった。見に行く方が手間」） | 実装済み | 01/01 SilentInstaller・MainActivity・GitHubIntegrationSection。端末確認待ち
  - この仕様サイトを main の更新のたびに作り直す | 実装済み | wiki.yml
  - 仕様サイトを作り直したあと、進捗ページを実際に描画して表示の約束（読み込み残り・今日の日付・今日昨日に終わったこと・能力・効率の行・320px のはみ出し）を確かめる「画面検査」の段を動かし、結果を wiki/page_check.json に置く（失敗は違和感 page_check） | 実装済み | 01/02 01:00 利用者「今後は失敗しないように対策まで」。wiki.yml・page_check.py（8f3a231）
  - 仕様サイトのページの files に書いた実装を変えたのにページを直していないコミットは、push の前の検査（scripts/hooks/pre-push → scripts/wiki_sync_check.py）で止める（wiki_stale が 3 回続いた再発の対策） | 実装済み | 01/02 01:40
  - 仕様サイトはハーネス本体（wiki/）と、ハーネスが作ったもの（wiki/products/<名前>/：仮想世界・道具）の別のサイトに分けて作り、各サイトの目次の上に互いのリンクを置く | 実装済み | 12/29 build_wiki.py・build_products.py
  - インストールは急ぎ・効率化・その他の 3 段（[急ぎ]＝すぐ、[効率]＝作業が 2 件以下か最長 1 時間、その他＝2 件以下か最長 3 時間）。試験や説明書だけの違いは入れない | 実装済み | 12/27 CiBuildResultTool.installDecision
  - ソースの地図（docs/CODEMAP.md）を変更のたびに作り直す・週 1 回大きいファイルを分ける | 実装済み | 12/27 build_codemap.py
  - 仕様サイトを作るときに、予定表の履歴から当初・実績・残り・予測・超過の集計（effort.json）も作り、進捗ページの工数の欄に渡す | 実装済み | 12/31 build_wiki.py・build_effort.py
  - 仕様サイトを作るときに docs/autonomy/CAPABILITIES.md から wiki/capabilities.json を作る（進捗ページの「新しくできるようになったこと」の元） | 実装済み | 12/29
  - 仕様サイトを作るときに docs/product と段階の JSON を wiki/product/ に写す（完成像のページの元） | 実装済み | 12/29
  - 仕様サイトを作るときに、段階の JSON（wiki/product/stages.json）を予定表の今の項目から作業・前提待ち・見届けの区間と今のステータスに組み立て直して置く（scripts/stage_plan.py。stages.json の書き直しを待たずに進捗ページが予定表に追い付く） | 実装済み | 01/02
  - 仕様サイトの作り直し（push・毎日 0:01・0:20）の後に、公開した進捗ページを描画して画面検査（scripts/page_check.py）をし、結果を wiki/page_check.json に置く。失敗は定期点検の違和感 page_check（急ぎ）。検査の失敗でページの公開は止めない | 実装済み | 01/02
  - 仕様サイトは利用者が読める日本語で出す：各ページの先頭に「このページで分かること」「あなたにとって」（ページの about・forYou）、細かい変更の記録と関係するプログラムは畳む、ファイルは日本語の名前（docs/wiki/file_names.json）を先に出しファイル名は括弧で添える、「段階 N」は段階の名前に置き換えて出す。ハーネスが作った道具のサイトは目的ごと（docs/wiki/products/tools/themes.json）に、何をするものか・あなたにとって・本体に入ったかをまとめる。読めないページは違和感 wiki_unreadable（急ぎ・scripts/wiki_readable.py） | 実装済み | 01/03
  - 画面検査に device_state（端末の状態の欄が、観測した事実〔最後の生存通知・最後の書き戻しからの分〕・推定・原因の確定かを分けて出しているか）を足し、仕様サイトの作り直しで端末の状態の推定と変わり目の記録（wiki/device_state.json）もページの元データに入れる | 実装済み | 01/02 22:40 page_check.py・build_wiki.py
---
## コードの変更が端末に届くまで

```mermaid
flowchart LR
  A[直したコードを GitHub に送る] --> B[GitHub の自動ビルド<br/>試験 → アプリの組み立て]
  B -- 成功 --> C[端末の更新確認<br/>最新の成功したビルド]
  C --> D{前の版との差分に<br/>安全に関わるファイル?}
  D -- いいえ --> E[補助アプリ → 本体の順に<br/>確認なしでインストール]
  D -- はい --> E
  E -- Android が確認を求めた・失敗 --> F[記録・違和感「自動で入らない」<br/>補助アプリは版ごとに 1 回だけ通知]
  A --> W[仕様サイトを作り直す]
```
