package com.androidharness.app.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.androidharness.app.AppContainer
import com.androidharness.app.data.WorkTimelineRepository as W
import com.androidharness.app.data.db.WorkTaskEntity
import com.androidharness.app.ui.common.AppHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class Loaded(val view: TaskProgressModel.View, val input: TaskProgressModel.Input, val at: Long)

private enum class Filter(val label: String) { ALL("すべて"), RUNNING("実行中"), NOT_STARTED("未着手"), PAUSED("保留・中断"), DONE("完了"), FAILED("失敗"), HUMAN("対応待ち"), STALLED("遅延・停滞") }
private enum class Sort(val label: String) { PRIORITY("優先順位"), UPDATED("更新日時"), CREATED("作成日時"), TIME("実績時間") }

private val fmt get() = java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.JAPAN)
private fun t(ms: Long?) = ms?.let { fmt.format(java.util.Date(it)) } ?: "－"
private fun mins(ms: Long) = (ms / 60_000).let { if (it >= 60) "${it / 60} 時間 ${it % 60} 分" else "$it 分" }

/** タスクの進捗（12/22）。DB を 10 秒ごとに読み直して表示する（表示のために AI は呼ばない）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskProgressScreen(container: AppContainer, onBack: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val loaded by produceState<Loaded?>(null, container, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = runCatching { load(container) }.getOrNull() ?: value
                delay(10_000)
            }
        }
    }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var sort by rememberSaveable { mutableStateOf(Sort.PRIORITY) }
    var detail by remember { mutableStateOf<WorkTaskEntity?>(null) }
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    Scaffold(containerColor = MaterialTheme.colorScheme.surface, topBar = {
        AppHeader("タスクの進捗", subtitle = loaded?.let { "最終更新 ${t(it.at)}・10 秒ごとに更新" } ?: "読み込み中", onBack = onBack)
    }) { padding ->
        val l = loaded ?: return@Scaffold
        val v = l.view
        val byId = l.input.tasks.associateBy { it.id }
        val runsByTask = l.input.runs.groupBy { it.taskId }
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Summary(v) }
            item { Section("現在の作業（${v.current.size} 件）") }
            if (v.current.isEmpty()) item { Small("動いている作業はありません") }
            items(v.current, key = { "c-" + it.id }) { task ->
                Box(onClick = { detail = task }) {
                    Text(task.title, fontWeight = FontWeight.Bold)
                    Small("親：" + (byId[task.parentId]?.title ?: "－"))
                    Small("状態の更新から ${mins(l.at - task.updatedAt)}（${t(task.updatedAt)}）・モデル ${l.input.liveModels[task.id] ?: "－"}・試行 ${(runsByTask[task.id]?.size ?: 0) + 1} 回目")
                    Small("次の工程：完了の確認（${com.androidharness.app.agent.CompletionVerifier.parse(task.verificationMethod)?.checks?.size ?: 0} 件の確認）。作業の途中の進み具合は記録していないため、この作業の進捗率は出せない")
                    task.interruptionReason?.takeIf { it.isNotBlank() }?.let { Small("前回の中断：" + it.take(120)) }
                }
            }
            if (v.stalls.isNotEmpty()) {
                item { Section("遅延・停滞（${v.stalls.size} 件）") }
                items(v.stalls, key = { "s-" + it.kind + it.task.id }) { s ->
                    Box(onClick = { detail = s.task }) {
                        Text("${s.kind}：${s.task.title}", fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Small(s.reason); Small("再開の条件：" + s.resumeWhen)
                    }
                }
            }
            item { Section("今後の予定（作業選びの順）") }
            if (v.next.isEmpty()) item { Small("待っている作業はありません（作業探しが次の作業を作ります）") }
            items(v.next.take(12), key = { "n-" + it.task.id }) { n ->
                Box(onClick = { detail = n.task }) {
                    Text("${n.order}. ${n.task.title}", fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Small("優先度 ${"%.2f".format(n.priority)}・見積もり ${n.estMinutes?.let { "%.0f 分（同じ種類の中央値）".format(it) } ?: "未見積もり"}")
                    Small(n.blocker?.let { "開始を妨げている条件：$it" + (n.plannedStart?.let { s -> "（予定 ${t(s)}・未確定）" } ?: "") } ?: "開始：空き次第（予定は未確定）")
                }
            }
            item { Section("一覧") }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Filter.entries.forEach { f -> FilterChip(filter == f, { filter = f }, { Text(f.label) }, Modifier.heightIn(min = 40.dp)) }
                }
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Small("並び：")
                    Sort.entries.forEach { s -> FilterChip(sort == s, { sort = s }, { Text(s.label) }, Modifier.heightIn(min = 40.dp)) }
                }
            }
            if (filter == Filter.ALL) {
                val rows = flatten(v.roots, expanded)
                items(rows, key = { "t-" + it.first.task.id }) { (node, depth) ->
                    TreeRow(node, depth, node.task.id in expanded, onToggle = {
                        expanded = if (node.task.id in expanded) expanded - node.task.id else expanded + node.task.id
                    }, onOpen = { detail = node.task })
                }
            } else {
                val list = filtered(l, filter, sort)
                if (list.isEmpty()) item { Small("該当する作業はありません") }
                items(list, key = { "f-" + it.id }) { task ->
                    Box(onClick = { detail = task }) {
                        Text(task.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Small("${task.progressState}・更新 ${t(task.updatedAt)}・実績 ${mins(runsByTask[task.id].orEmpty().sumOf { it.endedAt - it.startedAt })}（記録のある実行）")
                    }
                }
            }
            item { Small("進捗率は子を持たない作業の件数で数え（親と子を二重に数えない）、作業の重さは考えない。完了は目的の達成を意味しない。見込みと予定は推定で、確定ではない。") }
            item { androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp)) }
        }
        detail?.let { task -> Detail(container, l, task, onOpen = { detail = it }, onDismiss = { detail = null }) }
    }
}

private suspend fun load(c: AppContainer): Loaded = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val dao = c.dao
    val tasks = dao.getAllWorkTasks()
    val metas = runCatching { dao.allTaskMeta() }.getOrDefault(emptyList()).associateBy { it.taskId }
    val live = tasks.filter { it.progressState == W.TASK_STATE_IN_PROGRESS }.associate { tk ->
        tk.id to tk.sessionId?.let { sid -> runCatching { c.runManager.controls.flow(sid).value.provider?.model }.getOrNull() } }
    val input = TaskProgressModel.Input(now = now, tasks = tasks, metas = metas,
        runnableOrder = runCatching { c.workTimeline.getRunnableWorkTasks().map { it.id } }.getOrDefault(emptyList()),
        runs = runCatching { dao.runEventsSince(now - 30L * 24 * 60 * 60_000) }.getOrDefault(emptyList()),
        errors = runCatching { dao.errorRecordsSince(now - 30L * 24 * 60 * 60_000) }.getOrDefault(emptyList()),
        experiences = runCatching { dao.recentExperiences(2000) }.getOrDefault(emptyList()),
        liveModels = live)
    Loaded(TaskProgressModel.build(input), input, now)
}

private fun flatten(nodes: List<TaskProgressModel.Node>, expanded: Set<String>, depth: Int = 0): List<Pair<TaskProgressModel.Node, Int>> =
    nodes.flatMap { n -> listOf(n to depth) + if (n.task.id in expanded) flatten(n.children, expanded, depth + 1) else emptyList() }

private fun filtered(l: Loaded, f: Filter, s: Sort): List<WorkTaskEntity> {
    val kids = l.input.tasks.groupBy { it.parentId }
    val leaves = l.input.tasks.filter { kids[it.id].isNullOrEmpty() && it.phase != null }
    val stalled = l.view.stalls.map { it.task.id }.toSet()
    val human = setOf(W.TASK_STATE_AWAITING_APPROVAL, W.TASK_STATE_AWAITING_CHECK_APPROVAL)
    val pick = when (f) {
        Filter.ALL -> leaves
        Filter.RUNNING -> leaves.filter { it.progressState == W.TASK_STATE_IN_PROGRESS }
        Filter.NOT_STARTED -> leaves.filter { it.progressState == W.TASK_STATE_NOT_STARTED }
        Filter.PAUSED -> leaves.filter { it.progressState == W.TASK_STATE_PAUSED }
        Filter.DONE -> leaves.filter { it.progressState == W.TASK_STATE_COMPLETED }
        Filter.FAILED -> leaves.filter { it.progressState == W.TASK_STATE_FAILED }
        Filter.HUMAN -> l.input.tasks.filter { it.progressState in human }
        Filter.STALLED -> l.input.tasks.filter { it.id in stalled }
    }
    val order = l.input.runnableOrder.withIndex().associate { it.value to it.index }
    val runTime = l.input.runs.groupBy { it.taskId }.mapValues { (_, v) -> v.sumOf { it.endedAt - it.startedAt } }
    return when (s) {
        Sort.PRIORITY -> pick.sortedBy { order[it.id] ?: Int.MAX_VALUE }
        Sort.UPDATED -> pick.sortedByDescending { it.updatedAt }
        Sort.CREATED -> pick.sortedByDescending { it.createdAt }
        Sort.TIME -> pick.sortedByDescending { runTime[it.id] ?: 0L }
    }
}

@Composable
private fun Summary(v: TaskProgressModel.View) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(v.percent?.let { "全体の進捗 %.1f%%".format(it) } ?: "全体の進捗 －", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(progress = { ((v.percent ?: 0.0) / 100).toFloat() }, modifier = Modifier.fillMaxWidth().height(8.dp))
            Small("完了 ${v.done} / 全 ${v.total} 件（却下 ${v.rejected} 件を除く）")
            Text("実行中 ${v.running}・未着手 ${v.notStarted}・保留・中断 ${v.paused}・失敗 ${v.failed}・対応待ち ${v.awaitingHuman}")
            Text("完了の見込み：" + (v.eta.at?.let { t(it) + "（推定）" } ?: "未見積もり"), fontWeight = FontWeight.Bold)
            Small(v.eta.basis)
        }
    }
}

@Composable
private fun TreeRow(n: TaskProgressModel.Node, depth: Int, open: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val hasKids = n.children.isNotEmpty()
    Row(Modifier.fillMaxWidth().padding(start = (depth * 14).dp).clickable { if (hasKids) onToggle() else onOpen() }.padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (hasKids) (if (open) "▾" else "▸") else "・", modifier = Modifier.padding(top = 2.dp))
        Column(Modifier.weight(1f)) {
            Text(n.task.title, fontWeight = if (hasKids) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (hasKids) {
                val pct = if (n.total == 0) "－" else "%.0f%%".format(n.done * 100.0 / n.total)
                Small("$pct・完了 ${n.done} / ${n.total} 件・失敗 ${n.failed}・${n.task.progressState}")
                LinearProgressIndicator(progress = { if (n.total == 0) 0f else n.done.toFloat() / n.total }, modifier = Modifier.fillMaxWidth().height(4.dp))
            } else Small(n.task.progressState)
        }
        if (hasKids) TextButton(onClick = onOpen) { Text("詳細") }
    }
}

@Composable
private fun Detail(c: AppContainer, l: Loaded, task: WorkTaskEntity, onOpen: (WorkTaskEntity) -> Unit, onDismiss: () -> Unit) {
    val extra by produceState<Triple<List<com.androidharness.app.data.db.ErrorRecordEntity>, List<com.androidharness.app.data.db.PredictionEntity>,
        List<com.androidharness.app.data.db.OutcomeEventEntity>>?>(null, task.id) {
        value = withContext(Dispatchers.IO) {
            Triple(runCatching { c.dao.getErrorRecordsByTask(task.id) }.getOrDefault(emptyList()),
                runCatching { c.dao.predictionsForTask(task.id) }.getOrDefault(emptyList()),
                runCatching { c.dao.outcomeEventsSince(0L).filter { it.taskId == task.id } }.getOrDefault(emptyList()))
        }
    }
    val byId = l.input.tasks.associateBy { it.id }
    val kids = l.input.tasks.filter { it.parentId == task.id }
    val runs = l.input.runs.filter { it.taskId == task.id }.sortedBy { it.startedAt }
    val meta = l.input.metas[task.id]
    val next = l.view.next.firstOrNull { it.task.id == task.id }
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
        title = { Text(task.title, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Kv("ID", task.id); Kv("状態", task.progressState + (task.interruptionReason?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: ""))
                Kv("目的・要求", task.purpose ?: "－"); Kv("完了の条件", task.completionCondition ?: "－")
                Kv("親", byId[task.parentId]?.title ?: "－")
                if (kids.isNotEmpty()) {
                    Kv("子", "${kids.count { it.progressState == W.TASK_STATE_COMPLETED }} / ${kids.size} 件完了（タップで開く）")
                    kids.take(20).forEach { k -> Text("・${k.title}（${k.progressState}）", Modifier.clickable { onOpen(k) }, style = MaterialTheme.typography.bodySmall) }
                }
                Kv("優先度", meta?.let { "%.2f（価値 %.1f・緊急 %.1f・費用 %.1f・危険 %.1f・種類 %s）".format(
                    com.androidharness.app.automation.Discovery.score(it, byId[task.parentId]?.phase == null), it.value, it.urgency, it.cost, it.risk, it.kind) } ?: "既定（0.50・材料なし）")
                Kv("予定", next?.let { "作業選びの ${it.order} 番目。" + (it.blocker ?: "空き次第") + "・見積もり " + (it.estMinutes?.let { m -> "%.0f 分（推定）".format(m) } ?: "未見積もり") } ?: "－")
                Kv("日時", "作成 ${t(task.createdAt)}・更新 ${t(task.updatedAt)}・完了 ${t(task.completedAt)}")
                Kv("依存", task.dependsOn?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.joinToString("、") { d -> (byId[d]?.title ?: d) + "（" + (byId[d]?.progressState ?: "不明") + "）" }?.ifEmpty { null } ?: "なし")
                HorizontalDivider()
                Kv("実行の履歴", if (runs.isEmpty()) "記録なし（12/22 以前の実行は記録していない）" else "")
                runs.forEach { r -> Text("・${t(r.startedAt)}〜${t(r.endedAt)}（${mins(r.endedAt - r.startedAt)}）${r.status}・${r.model ?: "－"}" + (r.reason?.let { "：" + it.take(60) } ?: ""), style = MaterialTheme.typography.bodySmall) }
                val e = extra
                if (e != null) {
                    Kv("発生した問題", if (e.first.isEmpty()) "なし" else "")
                    e.first.take(8).forEach { er -> Text("・${t(er.occurredAt)} ${er.errorClass}：${er.message.take(100)}", style = MaterialTheme.typography.bodySmall) }
                    val risks = e.second.filter { it.target.startsWith("RISK_") }
                    Kv("予測したリスク", if (risks.isEmpty()) "記録なし" else risks.joinToString("、") { p ->
                        p.target.removePrefix("RISK_") + " " + (p.predicted?.let { "%.0f%%".format(it * 100) } ?: "根拠不足") + (p.actual?.let { a -> if (a == 1.0) "→起きた" else "→起きなかった" } ?: "") })
                    Kv("実施した対策", "記録なし（リスクに応じた対策はまだ行っていない）")
                    val last = e.third.maxByOrNull { it.at }
                    Kv("完了判定の根拠", last?.let { "確認 ${it.checksPassed}/${it.checksTotal} 件合格" + (if (it.verified) "（合格）" else "（不合格）") + "・目的の達成は未検証" }
                        ?: (task.verificationMethod?.let { "確認はまだ行っていない" } ?: "確認の指定なし"))
                }
                Kv("残作業", when (task.progressState) { W.TASK_STATE_COMPLETED -> "なし"; W.TASK_STATE_REJECTED -> "なし（却下）"
                    else -> "完了の条件を満たし、確認に合格すること" })
            }
        })
}

@Composable private fun Kv(k: String, v: String) {
    Column { Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); if (v.isNotEmpty()) Text(v, style = MaterialTheme.typography.bodyMedium) }
}

@Composable private fun Section(s: String) = Text(s, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))

@Composable private fun Small(s: String) = Text(s, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable private fun Box(onClick: () -> Unit, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
    }
}
