---
id: architecture
title: システムアーキテクチャ
category: 全体
order: 3
files: [app/src/main/java/com/androidharness/app/automation/WorldBridge.kt, app/src/main/java/com/androidharness/app/HarnessApp.kt, app/src/main/java/com/androidharness/app/agent/AgentEngine.kt, app/src/main/java/com/androidharness/app/agent/RunManager.kt, app/src/main/java/com/androidharness/app/agent/WorkResumptionManager.kt, app/src/main/java/com/androidharness/app/automation/Housekeeping.kt, app/src/main/java/com/androidharness/app/automation/Discovery.kt, app/src/main/java/com/androidharness/app/automation/ModelScout.kt, app/src/main/java/com/androidharness/app/automation/ResultsReporter.kt, app/src/main/java/com/androidharness/app/automation/Knowledge.kt, app/src/main/java/com/androidharness/app/automation/Predictor.kt, app/src/main/java/com/androidharness/app/automation/Evaluation.kt]
docs: [repowiki/14-agent-execution-engine.md, repowiki/15-run-lifecycle-recovery-and-verification.md]
related: [overview, tasks, memory, models]
features:
  - 再開の判定（ResumptionWorker）は 15 分の見回り・作業の終わり・予約した時刻に動く。何も動いておらず動ける作業が無い間は、作業探しが 2 分後の予約を入れる | 実装 | 01/02 反省と改善
  - 0 時を過ぎたら前日の成果がすぐ見えるよう、端末は日が変わったら評価の集計を 15 分を待たずに作り直し、仕様サイト・進捗ページは押し込みが無くても 0:01 と 0:20（日本時間）に作り直す | 実装済み | 01/02 00:44 利用者「0時に更新されているようにして」。ResultsReporter・wiki.yml（b66e882）。端末確認待ち
  - 日ごとの記録（効率の行・動ける作業が無かった分数・書いた行の数）は年をまたいでも新しい順に並べ（年を持たない MM/DD の鍵は、今日より後なら前の年とみなす）、読み込みの上限（4,000 件）に届いたかを INFRA を除く前の件数で見て、届いたときは途中から始まったいちばん古い日を出さない。違和感の検知も同じ並べ直しをする（daily の実行の回数は再開を含むので、作業の数と比べて途中の日と決めるのはやめた・01/02 02:40） | 実装済み | 01/02 00:45 DayKeys・SelfDiagnosis・CodeVolume・anomalies.order_efficiency。12/31 を最新の終わった日と読んで合格 625→325 の減りと判断待ち 3 種を出した誤検知の直し。端末確認待ち
  - 計算の道具 calc と計算の案内は 01/01 に片付けた（見せた 6,985 回で使われたのは 1 回。作業は shell の python で計算しており、推論で数を出す誤りを防ぐ目的は満たされている。docs/autonomy/TOOLS.md）。
  - 自動の作業（利用者が見ていない作業）で shell に bash・pkg などの Linux 環境が無いときは、「Linux 環境を入れますか」の画面を出して待たずに、入れない前提で直接 python3 などを動かすようモデルに返す（AgentEngine。回数は featureUsage の envPromptSkippedBackground_*）。利用者が開いた会話では従来どおり聞く。
  - 本体の自分での更新が Android に断られた（INSTALL_FAILED_VERIFICATION_FAILURE）版は、その版について 1 回だけ「本体を入れる（自動で入らなかった）」の通知を出し、押せばその場で入れる（01/01 利用者「初回だけは通知出しても良かった」）。
  - 起動時に、自分が作って残ったインストールのセッションを全部捨てる（Android の確認待ちのまま残ると 1 アプリの上限で Too many active sessions になり、本体の自己更新が止まる。01/01 11:57〜12:28 に発生）。補助アプリの初回の通知の種類（チャンネル）は起動時に先に作る（受け手だけが動いたときに通知が黙って捨てられていた。01/01 12:09 利用者「通知来なかったよ」） | 実装済み | 01/01 HarnessApp・SilentInstaller。端末確認待ち（今の本体 9c32f15 は自分で更新できないので 1 回手で入れる）
  - 初回合格は終わりの確認（確認用アプリ）が 1 回目で通ったかだけで決め、作業の途中で自分で走らせたコマンドの失敗（MIDRUN_CHECK_FAIL）と確認用アプリ側の失敗（VERIFY_INFRA・作業のせいでない）は経験の errorClasses に別に記録する | 実装済み | 01/01 SelfModel.officialFirstPass。端末確認待ち
  - モデルに見せた道具と使った道具を、帳簿（docs/autonomy/TOOLS.md）に載せた道具について数える（ToolLedger・featureUsage の offer_<名前>・use_<名前>） | 実装済み | 01/01 AgentEngine・ToolLedger
  - 自動の作業には、ハーネスが自分で行う道具（model_scout：起動時と見回りで自動でモデルを探す）と利用者のチャット用の道具（propose_goal）を見せない | 実装済み | 01/01 AgentEngine
  - 実行フロー（RunSteps）：モデルが決めた手順（道具の呼び出しの並び）を 1 回で受け取り、依存（needs）の無い読むだけの手は同時に、他は順に、普段と同じ許可の道で実行する。失敗した手に依存する手だけを飛ばす。成功の判定はプログラム（道具の成功・終了コード 0・expect の文字列）。自動の作業を 3 組（従来・実行フロー・役割分け、ExecArm）に分け、AgentEngine が組ごとに見せる道具を変える | 実装済み | 12/31 L-11 AgentEngine・RunSteps。端末確認待ち
  - 実行フローの組では軽量モードのモデルにも run_steps を渡し、指示文に使う場面（互いの出力に依存しない手）と形の例を具体的に書く。見せた回数を featureUsage の runStepsOffered・見せなかった回数を runStepsNotOffered に数える（12/31 23:00〜01/01 02:20 の 41 件で使われた回数 0 だったため） | 実装済み | 01/01 RunSteps.NOTE・AgentEngine。端末確認待ち
  - 作業の 1 回の呼び出しで送る指示文と道具の説明の大きさ（千トークンの目安）を測る（featureUsage の ctxSystemKtok・ctxToolsKtok。費用の式 T ≈ n·S + … の S。送る中身は変えない） | 実装済み | 12/31 19:31。端末確認待ち
  - 送る履歴を縮める組（ContextCompiler.compactTools）では、道具の説明文と引数の説明を送らず、道具の名前と引数の名前・型だけを送る（「何をしたいか」「それに使うものはどれか」だけ。比べは同じ組の ctxToolsKtok と初回合格）
  - 送る履歴を縮める処理（ContextCompiler）は 01/01 16:00 から止めている（enabled=false。縮めた組の初回合格が 4.7 点低く、トークンは 8% しか減らなかったため）。書き戻しの評価の集計は書き戻しと別に作り直す | 実装済み | 01/01 L-1 判定・E-1f
  - 実行の中心 AgentEngine の作業の繰り返しの本体は、送る履歴を縮める処理（ContextCompiler）と 429 の未解除の記録の引き継ぎを別の関数に出し、JVM の 1 メソッドの上限を超えないようにする（動きは変えない） | 実装済み | 12/31 18:06
  - 送る入力の部分ごとの記録に、一番大きい道具の結果を直前の 1 束（今の手で読む分）と古い分に分け、古い分のうち 1,500 文字を超える量を数える（featureUsage の ctxPart_toolFresh・toolOld・toolOldOver1500。記録だけで縮めない） | 実装済み | 01/01 E-2a-2a AgentEngine。端末確認待ち
  - 指示文の部分ごとの変わり方（PromptStability）は、同じ会話（session）の前の手と比べ、モデルが替わった手は別に数える。CORE・ENVIRONMENT で変わった最初の行の頭も数える（先頭の使い回しを壊す行を見分けるため）。
  - 指示文の「確定した事実」の今の日時は、作業ごとに最初に組み立てた時刻に留める（6 時間を過ぎたら替える。分まで入った日時が毎手変わり、先頭の使い回しを壊していたため。ConfirmedFacts.pinnedNow）。
  - 再開を 3 回くり返して止めるとき（WorkResumptionManager）、最後の止まり方が種類分けのどれにも当たらない「その他」なら、打ち切りの文の後ろに最後の中断の理由の頭 40 字を足す（原因を後から確かめるため・CircuitCause） | 実装済み | 12/31 18:32。端末確認待ち
  - 端末の重い処理を減らす：知識の引き出しは作業の始めと新しい誤りが出たときだけ（作業のあいだは同じ結果）、評価の集計は 15 分に 1 回（12/31 利用者「処理落ちしてる？」「探索は探索」） | 実装済み | 12/31 17:15。端末確認待ち
  - 評価の集計の日ごとの数（daily）は、日付の文字を日の番号ごとに 1 回だけ作って使い回し、14 日ぶんを日ごとに 1 回だけ分けて数える（毎回全行を見直さない）
  - 共有の作業場所の片付け（WorkspaceTidy）：書き戻しのたび（10 分に 1 回まで）作業場所のファイル数を数え、1,200（確認の写しの上限 2,000 の 6 割）を超えたら、6 時間より古いファイルから .harness-scratch/archive/ へ移して 900 まで減らす（消さない・self/・.git/・.harness-probe/・.ai/ は動かさない） | 実装済み | 12/31 17:32 E-3c。端末確認待ち
  - 作業の振り分けで、直近 3 日の成功 1 件あたりのトークン（失敗の分も含む）が全体の 1.3 倍以上（01/01 に 2 倍から下げた）のモデル（作業 5 件以上）を、打ち切り・検証の不合格の次に後回しにする（外さない。ModelAssignment.tokenHeavy・ModelScout.tokenHeavyModels。後回しにした回・それでも使った回は featureUsage の modelTokenHeavySkipped・modelTokenHeavyKept）| 実装済み | 12/31 先に効率 E-2。端末確認待ち
  - 作業の後の確かめは、ファイルの確認を先に行い、どれかが不合格なら（またはコマンドが 1 つ不合格なら）残りのコマンドを確認用アプリへ頼まない（CompletionVerifier。不合格は変わらない。頼まなかった数は featureUsage の verifyCmdSkipped）| 実装済み | 12/31 2620cfc。端末確認待ち
  - いつもの「同じ回答の繰り返し」の見分けで、似ていた前の回答が道具を呼ぶときに添えた文（直後が道具の結果）なら、道具を使った後に同じまとめを最後の答えとして書いても止めず確認へ進める（RepeatedAnswerScope.Kind.AFTER_TOOLS_WORKED。本当に同じ答えを繰り返すときは回答指紋の再出現が止める。止めなかった回は featureUsage の repeatKeptAfterTools）| 実装済み | 12/31 11:32 [効率]。端末確認待ち
  - 知識の引き出しの確かめ（RetrievalAudit）：6 時間に 1 回、端末の DB で「同じ原因の失敗の前に学んだ知識があったのに渡せたか」・取り逃しの原因・経路ごとの初回合格を数え、結果だけを harness-results の results/retrieval_audit.json に書く。引き出しにかかった時間も featureUsage の knowledgeForTask で測る | 実装済み | 12/31 06:24。端末確認待ち
  - モデルの休み（ModelCooldown）は理由をモデルごとに持ち、書き戻し（ResultsReporter）の cooling に「（理由：〜）」で出す。見回り（Housekeeping）が長い休みを試し直し（ModelScout）、作業の実行（AgentEngine）は直らない失敗の理由を休みに渡す。試し直しの時間切れの取り消しはモデルの失敗にしない | 実装済み | 12/31
  - 実行の中心 AgentEngine は、目的が [自分の直し] で始まる作業にだけ軽量モードでも propose_self_patch を渡す（他の作業の道具の説明は増やさない） | 実装済み | 12/30 21:32 段階 2-1c-1。端末確認待ち
  - 説明書の画面を撮る操作者（manual/：OperatorRole・OperatorSession・ScreenCapture）と、latest.json 以外のファイルを harness-results に置く uploadFile | 実装済み | 12/29。端末確認待ち
  - 作業探し（Discovery）は、進めている中期目標が無くなると次の中期目標を求め、求めた中期目標は言葉で自己改善に落とさない。中期目標の「変わること」「確かめ方」は別の欄（change・verify）でも受けて目的に足す（01/02） | 実装済み | 12/28 15:32・19:32。詳しくは「開発の最終目標と目標の階層」
  - 作業探し（Discovery）は、未完了の作業が 3 件以上あるファイルを直す候補を登録しない（同じファイルの作業は同時に進まない） | 実装済み | 12/30 12:32。詳しくは「タスク管理・スケジューリング」。端末確認待ち
  - 主要な部品の構成（下の図） | 実装済み | コードの対応は「実装ファイル」
  - 違和感の検知（scripts/anomalies.py）・ソースの地図（docs/CODEMAP.md）・書いた行数（CodeVolume）・提供元の上限のかかり方（ProviderLimitScope） | 実装済み | 12/27〜12/28 に追加した部品（12/28 18:32 中期目標 0 件を作業探しの止め中は数えない。12/31 04:32 接続 OK なのに長く休ませているモデルの検知から、試し直して使えないと確かめた休みを除き数だけ内訳に出す）
  - 実行の管理 RunManager は、確認の命令（確認用アプリ）を作業場所の鍵の前に走らせ、鍵の中では判定だけを行う | 実装済み | 12/28 b4617ae・端末確認待ち
  - AI と道具の繰り返し AgentEngine は、作業のモデルが確認の見るファイルを作らずに終えようとしたら、確認の前に 1 回だけそのファイルを作らせる（MissingFileNudge。確認の判定は変えない。確認の命令が直接動かすファイル＝unittest tests/test_x.py なども対象。ファイルはあっても、命令の試験が読み込めない場所の自前のモジュールを一番上の名前で読み込んでいれば 1 回だけ直させる。確認の命令の出力に求める文字列が作業の道具の結果に一度も出ていなければ、命令を動かして確かめるよう 1 回だけ促す。促しの後に道具で直してから促しの前と同じまとめを書いても「同じ回答の繰り返し」で止めず確認へ進める。促しの後に道具を使わずに同じまとめなら止める。回答の指紋〔先頭の言葉の組み〕が同じ実行の中でまた出たときも止め、そのとき促しの後に道具を使った回かを数える。いつもの繰り返しで止めたときは、似ていた前の回答の直後に何があったか〔すぐ前・道具の結果・決まった促し・ほかの文〕とその後の道具の数を数える） | 実装済み | 12/28 12:32・22:32 命令のファイルを追加・12/29 10:32 読み込みの促しを追加・16:32 出力の文字列の促しを追加・12/30 06:32 促しの後の同じまとめを止めない・08:32 指紋で止めた回の見分けを数える・10:32 繰り返しで止めた回の直後の種類を数える・端末確認待ち
  - 評価の集計 Evaluation は、目的まで確かめた作業（完了確認に合格した中期目標の下の作業）を level4PurposeConfirmed・purposeDetail に数える（AI を使わない集計） | 検証済み | 12/28 13:32・21:15 の記録で 271/582 件。目標の下に無い作業の内訳（noGoalNested・noGoalByKind）は 12/28 21:32 に追加・端末確認待ち。12/29 11:32 失敗からの学習の集計（learning）は原因の文を誤りごとに 1 回だけ作り分けてから数える（中身は同じ・速さだけ）。12/29 20:32 目標の下に無い作業の目的の確かめ方ごとの数（purposeByWay）を追加・詳しくは「評価」
  - 作業探し Discovery は、中期目標の完了確認が不合格のとき、目標の確認そのものを確認にした「目標の確認を通す」作業（goalfix-）を決まった形で作る（モデルを使わない） | 実装済み | 12/29 14:32。端末確認待ち
  - 中期目標の台帳（GoalLedger）：既存の作業の表から、目標ごとの進み具合と完了実績を書き戻しに載せる | 実装済み | 12/28
  - 電池が 20% 以下で充電していないときは活動を一時停止（実行中の作業は次の区切りで中断・再開の回数は返す・新しい作業と作業探しは始めない）し、充電が始まったら再開する | 実装済み | 12/28 利用者の決定。BatteryGate。12/28 20:32：中断の文が後処理で「回復できない停止」→失敗になっていたのを中断に直した（RunManager）
  - 作業中に記録の 1 行が 2MB を超えて読めない（CursorWindow）ときは、全部の表の大きすぎる欄を切り、失敗した場所と切った欄を中断の理由に残して 1 分後に続ける（「回復できない停止」で失敗にしない。OversizedRowHealer） | 実装済み | 01/01 18:40 E-1h・端末確認待ち
  - CursorWindow の失敗は作業の外の失敗（INFRA）として数え、初回合格・学び・作業探しの弱点に入れない。渡す知識は対照群（作業 id で 4 件に 1 件）以外の全部で弱い経路と試しの枠を外す | 実装済み | 01/01 19:45 E-1h-1・8-2a。端末確認待ち
  - 作業探し（Discovery）は、確認「ls フォルダ」が出力にフォルダ名を求める必ず不合格の形を「ls -d フォルダ」に直してから登録する | 実装済み | 01/01 20:40 E-1h-2。端末確認待ち
  - 作業の後の確認の読み取り（CompletionVerifier）は、型の違う値（"text": 0・"line": "3" など）も型だけ緩めて読む。作業探しは、それでも読めない確認の作業を登録しない（理由「確認の形が読めない」・featureUsage の specUnreadableRejected） | 実装済み | 01/01 23:32 E-1h-4。端末確認待ち
  - 作業探しは、ハーネスの中の道具の名前をコマンドの頭や subprocess の引数の頭に置く確認、which・exists・isfile・access で道具がファイルとしてあるかを見る確認（確認用アプリに無く必ず不合格）、gh・git push の確認（確認用アプリに無く通信も遮断）、git status に「nothing to commit」を求める確認（同時に動く他の作業のファイルが出る）を使えない確認とし、中期目標の完了確認の写しから外す（Discovery.callsInAppTool・needsNetwork・gitCleanTreeCheck） | 実装済み | 01/01 21:40 E-1h-3・01/02 16:32 ファイルとしてあるかを見る形を追加・17:32 gh と git status を追加（E-1h-6）。端末確認待ち
  - 始める前に作業の難しさを見積もる（渡された作業・やり直しは難しい、コード・確認の項目が多いと上がる。モデルは呼ばない） | 実装済み | 12/29 利用者の決定。TaskDifficulty
  - モデルの強さを、作業の種類と難しさごとの合格率（1 回目で合格 1・やり直して合格 0.6・失敗 0）で測り、難しい作業は提供元の散らしより合格率を先に見る | 実装済み | 12/29 利用者の決定
  - 強いモデル待ちの先送りをやめ、強いモデルが使えない間は弱いモデルで回す（先送りは定期評価の決めたモデルが休み中のときだけ） | 実装済み | 12/29 利用者の決定（以前の MT4 の先送りは廃止）
  - ハーネスが作ったファイルと作ったタスクの対応を残し（書く道具の成功ごと）、作業場所のファイルの一覧を書き戻す。仕様サイトの「ハーネスが作ったもの」のページの元 | 実装済み | 12/29 ProductInventory・CodeVolume
  - 仮想世界の実装を端末の中で調べる（実行用アプリで調べる道具を動かし、入口・つながり・AI の呼び出し・画面・重複・仮の部品を判定し、入口を写しで動かす）。報告書だけを harness-results に送り、ソースは送らない。6 時間に 1 回 | 実装済み | 12/29 利用者の決定。WorldProbe
  - 仮想世界のつなぎ役：世界が書いた要求（vworld/bridge/outbox）をハーネス本体が読んでモデルに聞き、形を確かめた答え（行動・相手・言葉・理由・モデル・使った記憶）を inbox に書き、vworld/run_stage1.py を動かして番を進める。8 分に 1 回・1 番だけ・段階 1 は 12 番まで。答えた数と記録にある発言（fake 以外）の数を worldBridge に並べる（記録の方が多ければ、つなぎ役を通らない答えがある）。答えるのは住人の形の要求（resident と allowed_actions がある）だけで、ほかの形（観測者の要求など）の数と、名前の頭と鍵の組ごとの数（上位 3 組）、読めなかった理由ごとの回数・返事の先頭・モデルを呼んだときの誤り、outbox の数と答えのある数・最新の要求の名前、答え（inbox）のモデルごとの数（fake など作業の中で書かれた答えか）、番の実行（run_stage1.py）の出力の末尾も worldBridge に出す | 実装済み | 12/29 17:32。WorldBridge・端末確認待ち
  - 説明書の画面を撮る操作者（与えられた機能だけを使う利用者の役割：決まった画面を開く・撮る）。画面が開いていて 2 分触られていないときだけ動き、触ると止まる。入力欄・キー・メールは塗ってから送る | 実装済み | 12/29 利用者の決定。OperatorSession・OperatorRole
  - 書き戻し（ResultsReporter）は定期の回から切り離してアプリの中で作り（同時に 2 つ作らない）、作る部分ごとの秒（reportPart_*）と評価の集計の部分ごとの秒（evalPart_*。2 秒以上だけ）を記録する | 実装済み | 12/29 08:36・09:32。端末確認待ち。12/30 09:32 日ごとの効率に、合格した実行の回のモデルを呼んだ回数・1 回の入力と出力のトークン・キャッシュの割合（daily.callsCompleted）を足した（記録だけ）・端末確認待ち。01/02 05:40 日ごとのモデル別（daily.byModel）にも合格した実行の呼んだ回数（okCalls）とキャッシュの割合（cachedPct）を足した（E-2a-2c・記録だけ）・端末確認待ち
  - 生存通知（Heartbeat）：書き戻しとは別に、自分の通信（接続 15 秒・全体 30 秒）と自分の 5 分の繰り返しで results/heartbeat.json（約 2KB）を置く。中身は連番・作成時刻・端末とアプリの起動時刻・本体の版・書き戻しの最後の試み/成功/失敗/失敗の種類/作成中か・作業中か・端末の通信と省電力・状態の変わり目（送れなかった間の出来事を含む 24 件）。繰り返しが 12 分止まれば定期の回（CiUpdateWorker）が代わりに送る。通信の失敗は NetFailure が例外と HTTP の状態から種類に分ける（名前解決・接続/読み書きの時間切れ・未接続・暗号化・切断・認証・回数制限・サイズ・競合・GitHub 側・内部の例外）。監視側の scripts/device_state.py は受け取り時刻と作成時刻を分け、観測した事実・推定・確かさを分けて出し、生存通知も書き戻しも届かないときも「端末の停止か通信断（判定できない）」とだけ出す | 実装済み | 01/02 22:05 利用者「どっちも動いてるけど」「足りないらしいよ」。端末確認待ち
  - 書き戻し（ResultsReporter）の GitHub のトークンは判定側だけが持ち、自分の直しの提案（SelfPatchProposer・段階 2-1b-2）もこの判定側の REST 呼び出し（githubCall）で出す。実行用アプリには渡さない | 一部 | 12/30。作業から呼ぶ道具 propose_self_patch（SelfPatchTool・2-1b-3）も判定側で動く
  - 中期目標ごとに完了の時刻（空なら完了にした更新の時刻）と、その下で今日終わった作業の数を書き戻し、進捗ページの中期目標の欄の先頭に「今日の進み」（今日立てた・完了した中期目標と今日終わった作業）を出す | 実装済み | 12/29 利用者「今日一日で中期目標がどのくらい進んだのか分からない」
  - 長期目標までの段階（5 段階・終わったときの状態・確かめ方・目安。正本は app/src/main/assets/product/stages.json）を作業探しに渡し、新しい中期目標は今の段階に近づけるものだけにする（purpose の最初に「段階N：」） | 実装済み | 12/29 利用者の決定。LongGoalStages
  - 同時に動かす作業の上限は端末の状態で決める：充電中 30（少し熱いときは 12）・電池 50% 以上 12・50% 未満 3・熱いとき 2。上限の理由ごとの回数を毎日数える | 実装済み | 12/30 利用者の提案で充電中を 20→30
  - 中期目標は目的に「変わること（ハーネス本体・仮想世界・段階の数字のどれがどう変わるか）」と「確かめ方」を書いたものだけ受け付ける。作業場所に道具を作るだけでどこにもつながらない目標・最近の目標と同じ方向の目標は出させない。進捗ページは中期目標ごとに「これで変わること」を出す | 実装済み | 12/30 利用者「同じようなタスクを何回も実施していて進んでるのかわからない」
  - 段階 2-1a：自分のソース（main の今の版）の写しを、自分の作業場所の self/ に置く。判定側のアプリが zip を取り、実行用アプリの中で展開する。main が変わったときだけ・6 時間に 1 回まで。self/.harness-self.json に元の版を書く | 実装済み | 12/30。SelfSource
  - 12/31：self/ に置くのは直す対象の場所（agent・automation・tools・assets の product と probe・scripts・docs/autonomy・docs/wiki/pages・CODEMAP、約 300 ファイル）だけ。全部（約 2,800 ファイル）を置くと、共有の作業場所が確認の写しの上限（2,000 ファイル）を超えて全部の作業の確認が止まるため。差分もこの場所だけを比べ、ほかに置いたファイルは提案に入らない。置き方の版が変わったら 6 時間を待たずに置き直す。
  - 段階 2-1c-2：自分を直す作業（[自分の直し]）がまだ始まっていなくて、動いている・中断の自分を直す作業が無いときは、6 時間を待たずに self/ の写しを今の main に揃える（直しかけの self/ は消さない・揃えた回数は featureUsage の selfSourceSyncBeforeTask） | 実装済み | 12/30 22:32（SelfSource.syncBeforeSelfTask・ResultsReporter）。端末確認待ち
  - 段階 2-1c-3a：書き戻し（latest.json）の selfPatch に、自分を直す作業（[自分の直し]）の状態ごとの数と、直しの提案を出した・断られた数とその理由を出す（どこで止まったかを見る） | 実装済み | 12/30 23:32（SelfPatchProposer.summary・ResultsReporter）。端末確認待ち
  - 段階 2-1c-3b：自分を直す作業（[自分の直し]）が propose_self_patch を 1 回も呼ばずに終わると答えたら、終わる前に 1 回だけ呼ぶよう促す（直す必要が無かったなら理由を書いて終える。促した回数は featureUsage の selfPatchNudged） | 実装済み | 12/31 00:32（SelfPatchTool.needsNudge・AgentEngine）。端末確認待ち
  - 書き戻し（ResultsReporter）は latest.json を字下げなしで作り、GitHub への PUT だけ時間切れを 240 秒にする（他の呼び出しは 60 秒）。試みの結果は reportAttempts に最大 12 回残す | 実装済み | 01/02 18:45 5e4fd42（字下げ付き 1.84MB の PUT が 60 秒で続けて時間切れ）。19:06 以降の 6 回は全部書けた
---
## 主要な部品

```mermaid
flowchart TB
  subgraph HK[見回り（15 分ごと）Housekeeping]
    H1[止まった実行の回復]
    H2[使用量の上限の監視・モデル探し]
    H3[自己診断 SelfDiagnosis]
  end
  D[作業探し Discovery] --> W
  W[作業選び・再開 WorkResumptionManager] --> R[実行の管理 RunManager]
  R --> A[AI と道具の繰り返し AgentEngine]
  A --> T[道具（shell・ファイル・Git など）]
  A --> LLM[提供元への依頼]
  R --> CV[完了の確認 CompletionVerifier]
  R --> X[経験の記録 ExperienceRecorder]
  X --> K[知識 KnowledgeBase / Learner]
  X --> PR[予測の答え合わせ Predictor]
  K --> A
  MS[モデル探し ModelScout] --> W
  RR[書き戻し ResultsReporter] --> EV[評価の集計 Evaluation]
  HK --> W
```

| 部品 | 役割 |
|---|---|
| AgentEngine | AI への依頼と道具の実行を繰り返す中心の仕組み（元のアプリから） |
| RunManager | 1 回の実行の開始・終了・中断・完了の確認 |
| WorkResumptionManager | 次に動かす作業を選び、モデルを割り当てて始める |
| Discovery | 目標に向けた次の作業を探して登録する |
| Housekeeping | 15 分ごとの見回り（回復・上限の監視・自己診断） |
| ModelScout | 使えるモデルを全部試し、強い順に並べる |
| KnowledgeBase / Learner | 経験から知識を作り、次の作業に渡す（作業 id で 4 件に 2 件は語句・成績で当たった候補だけを渡し、従来の組・対照群と比べる。作業に出る語句〔ファイル名・名前など〕について持っている知識を TermIndex で引き、途中の誤りの語句でも引き直す） |
| Predictor | 作業の前に結果とリスクを予測し、後で答え合わせする |
| Evaluation | 成果・効率・判断を集計する（AI は呼ばない） |
| ResultsReporter | 状態と評価を GitHub に書き戻す |

12/28：Evaluation の失敗の理由の内訳は、期間（24 時間など）より前の誤りの記録も同じ作業なら使います。12/30：確認の不合格の種類を分けるとき、確認の出力の中の「不合格:」で切れた切れ端は「記録の切り分けの誤り」として分けます（判定は変えません）。
