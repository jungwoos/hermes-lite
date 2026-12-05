package com.ssunday.hermeslite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ssunday.hermeslite.net.OrgKind
import com.ssunday.hermeslite.net.coordinatorSpeech
import com.ssunday.hermeslite.net.orgLayout
import com.ssunday.hermeslite.net.workerId
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mikepenz.markdown.m3.Markdown
import com.ssunday.hermeslite.net.DetailResult
import com.ssunday.hermeslite.net.sameItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.net.CompanyAttention
import com.ssunday.hermeslite.net.CompanyOverview
import com.ssunday.hermeslite.net.canAct
import com.ssunday.hermeslite.net.needsYou
import com.ssunday.hermeslite.net.sentClock
import com.ssunday.hermeslite.net.summarize
import com.ssunday.hermeslite.net.team
import com.ssunday.hermeslite.net.watch
import kotlinx.coroutines.delay

private const val REFRESH_MS = 30_000L

/** The Company screen. Width >= 600 dp (unfolded) gets two columns with the org chart; narrower gets the cover. Reloads every 30 s while on screen. */
@Composable
fun CompanyScreen(o: CompanyOverview, message: String?, vm: AppViewModel, top: Dp, bottom: Dp) {
    val owner = LocalLifecycleOwner.current
    // Only while the screen is visible: the loop stops in the background and restarts on return.
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { delay(REFRESH_MS); vm.loadCompany() }
        }
    }
    var asking by remember { mutableStateOf<CompanyAttention?>(null) }
    var selected by remember { mutableStateOf<CompanyAttention?>(null) }
    // The open item must still be in the list; once the server drops it (answered), the pane goes away.
    val open = selected?.let { s -> o.attention.firstOrNull { sameItem(it, s) } }
    val approve: (CompanyAttention, String) -> Unit = { a, note -> selected = null; vm.companyApprove(a, note) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= Dim.expandMin) Expanded(o, message, top, bottom, open, vm, { selected = it }, { selected = null }, approve) { asking = it }
        else Cover(o, message, top, bottom, open, { selected = it }) { asking = it }
        if (open != null && maxWidth < Dim.expandMin) Dialog({ selected = null }, DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(LocalPalette.current.surfaceBase)) { DetailPane(o, open, vm, Space.s24, Space.s8, { selected = null }, approve) }
        }
    }
    asking?.let { a -> NoteDialog(a, vm) { asking = null } }
}

@Composable
private fun StatRow(o: CompanyOverview) {
    val s = summarize(o)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
        Stat(stringResource(R.string.running), s.running.toString() + (s.max?.let { "/$it" } ?: ""), Modifier.weight(1f), running = s.running > 0)
        Stat(stringResource(R.string.needs_you), s.needsYou.toString(), Modifier.weight(1f))
        Stat(stringResource(R.string.blocked), s.blocked.toString(), Modifier.weight(1f))
        Stat(stringResource(R.string.next_wake), s.nextWake, Modifier.weight(1f))
    }
}

@Composable
private fun Cover(o: CompanyOverview, message: String?, top: Dp, bottom: Dp, open: CompanyAttention?, details: (CompanyAttention) -> Unit, ask: (CompanyAttention) -> Unit) {
    val p = LocalPalette.current
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(top = top, bottom = bottom, start = Space.screenInset, end = Space.screenInset),
        verticalArrangement = Arrangement.spacedBy(Space.s12)) {
        item { StatRow(o) }
        if (message != null) item { Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.label, color = p.statusUrgent) }
        needsAndWatch(o, open, details, ask)
        item { Heading(stringResource(R.string.team)) }
        items(team(o)) { r ->
            val line = r.project + ": " + r.coordinator
            val badge = stringResource(R.string.approvals_waiting, r.waiting)
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = line + ", " + (if (r.waiting > 0) badge else r.workers.joinToString()) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                Text(line, Modifier.weight(1f), style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                r.workers.forEach { Text(it, Modifier.clip(CircleShape).background(p.accents[0].copy(alpha = Alpha.chip)).padding(horizontal = Space.s8, vertical = Space.s2), style = Type.caption, color = p.accents[0]) }
                if (r.waiting > 0) Text(badge, Modifier.highlighter(p.markHighlight).padding(horizontal = Space.s4), style = Type.caption)
            }
        }
        item { Text(stringResource(R.string.team_hint), style = Type.caption, color = p.textSecondary) }
    }
}

/** "Needs you" cards then "Watch" lines; shared by the cover and the unfolded list column. */
private fun LazyListScope.needsAndWatch(o: CompanyOverview, open: CompanyAttention?, details: (CompanyAttention) -> Unit, ask: (CompanyAttention) -> Unit) {
    val need = needsYou(o)
    val watching = watch(o)
    if (o.approvalsEnabled) {
        item { Heading(stringResource(R.string.needs_you) + " · " + need.size, highlight = true) }
        items(need) { a -> NeedCard(o, a, open != null && sameItem(a, open), details, ask) }
    }
    if (watching.isNotEmpty()) {
        item { Heading(stringResource(R.string.watch) + " · " + watching.size) }
        items(watching) { a ->
            val p = LocalPalette.current
            Row(Modifier.fillMaxWidth().selectedFill(open != null && sameItem(a, open)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                Text(a.text, Modifier.weight(1f), style = Type.label, color = p.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                DetailsPill(a, details)
            }
        }
    }
}

@Composable
private fun Expanded(o: CompanyOverview, message: String?, top: Dp, bottom: Dp, open: CompanyAttention?, vm: AppViewModel,
    details: (CompanyAttention) -> Unit, close: () -> Unit, approve: (CompanyAttention, String) -> Unit, ask: (CompanyAttention) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.width(Dim.listWidth), contentPadding = PaddingValues(top = top, bottom = bottom, start = Space.screenInset, end = Space.s8),
            verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            item { Text(stringResource(R.string.company), Modifier.highlighter(p.markHighlight).padding(horizontal = Space.s2), style = Type.headline) }
            if (message != null) item { Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.label, color = p.statusUrgent) }
            needsAndWatch(o, open, details, ask)
        }
        if (open != null) Box(Modifier.weight(1f).fillMaxSize().padding(top = top, bottom = bottom, end = Space.screenInset)) { DetailPane(o, open, vm, 0.dp, 0.dp, close, approve) }
        else Column(Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = top, bottom = bottom, start = Space.s8, end = Space.screenInset), verticalArrangement = Arrangement.spacedBy(Space.s12)) {
            StatRow(o)
            Heading(stringResource(R.string.team))
            OrgChart(o)
            Heading(stringResource(R.string.projects))
            ProjectsTable(o)
        }
    }
}

@Composable
private fun NeedCard(o: CompanyOverview, a: CompanyAttention, selected: Boolean, details: (CompanyAttention) -> Unit, ask: (CompanyAttention) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.md)).background(p.surfaceMuted).selectedFill(selected).padding(Space.s12)) {
        Text(o.projects.firstOrNull { it.slug == a.project }?.name ?: a.project, style = Type.caption, color = p.textSecondary)
        Text(a.text, Modifier.padding(top = Space.s2), style = Type.body)
        if (a.sent != null) Text(stringResource(R.string.sent_at, sentClock(a.sent.at)), Modifier.padding(top = Space.s8), style = Type.caption, color = p.textSecondary)
        Row(Modifier.fillMaxWidth().padding(top = Space.s8), horizontalArrangement = Arrangement.spacedBy(Space.s8, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            DetailsPill(a, details)
            if (a.sent == null && canAct(o, a)) {
                val label = stringResource(if (a.action == "done") R.string.done else R.string.approve)
                val describe = stringResource(if (a.action == "done") R.string.done_item else R.string.approve_item, a.text)
                Text(label, Modifier.clip(CircleShape).background(p.actionPrimary).semantics { contentDescription = describe }
                    .clickable { ask(a) }.padding(horizontal = Space.s16, vertical = Space.s8), style = Type.labelStrong, color = p.textOnAction)
            }
        }
    }
}

/** The org chart: lines and curves are drawn on a Canvas, node labels sit on top at positions from [orgLayout]. */
@Composable
private fun OrgChart(o: CompanyOverview) {
    val p = LocalPalette.current
    val d = LocalDensity.current
    val bandLabel = if (o.slotsMax != null) stringResource(R.string.shared_workers, o.slotsMax) else stringResource(R.string.shared_workers_plain)
    val rows = team(o).associateBy { it.project }
    val bySlug = o.projects.mapNotNull { pr -> rows[pr.name]?.let { pr.slug to it } }.toMap()
    val badges = bySlug.mapValues { (_, r) -> pluralStringResource(R.plurals.approvals_badge, r.waiting, r.waiting) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val layout = remember(o, maxWidth, bandLabel) { orgLayout(o, maxWidth.value, bandLabel) }
        val byId = layout.nodes.associateBy { it.id }
        val line = p.borderControl
        val blue = p.accents[0]
        Box(Modifier.fillMaxWidth().height(layout.height.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val u = d.density
                val thin = Stroke(Dim.lineThin * u)
                layout.edges.forEach { (a, b) ->
                    val n = byId[a] ?: return@forEach; val m = byId[b] ?: return@forEach
                    val my = (n.y + n.h + m.y) / 2
                    drawPath(Path().apply { moveTo(n.cx * u, (n.y + n.h) * u); lineTo(n.cx * u, my * u); lineTo(m.cx * u, my * u); lineTo(m.cx * u, m.y * u) }, line, style = thin)
                }
                byId["band"]?.let { drawRoundRect(line, Offset(it.x * u, it.y * u), Size(it.w * u, it.h * u),
                    CornerRadius(Radius.sm.toPx()), Stroke(Dim.lineThin * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dim.bandDashOn * u, Dim.bandDashOff * u)))) }
                layout.runLinks.forEach { (a, b) ->
                    val w = byId[a] ?: return@forEach; val c = byId[b] ?: return@forEach
                    val x0 = w.cx * u; val y0 = w.y * u; val x1 = c.cx * u; val y1 = (c.y + c.h) * u
                    drawPath(Path().apply { moveTo(x0, y0); cubicTo(x0, (y0 + y1) / 2, x1, (y0 + y1) / 2, x1, y1) }, blue,
                        style = Stroke(Dim.lineLink * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(Dim.linkDashOn * u, Dim.linkDashOff * u))))
                }
            }
            layout.nodes.forEach { n ->
                val slug = n.id.removePrefix("co:").takeIf { n.kind == OrgKind.COORDINATOR }
                val r = slug?.let { bySlug[it] }
                val mod = Modifier.offset(n.x.dp, n.y.dp).width(n.w.dp)
                if (n.kind == OrgKind.BAND) {
                    Text(n.label, mod.padding(start = Space.s8, top = Space.s2), style = Type.caption, color = p.textSecondary)
                } else {
                    val busy = n.kind == OrgKind.WORKER && o.workers.firstOrNull { workerId(it.name) == n.id }?.running?.isNotEmpty() == true
                    val sem = if (r != null) Modifier.semantics { contentDescription = coordinatorSpeech(r, badges[slug].orEmpty()) } else Modifier.clearAndSetSemantics { }
                    Box(mod.height(n.h.dp).then(sem).clip(RoundedCornerShape(Radius.sm)).background(p.surfaceMuted)
                        .border(Dim.hairline, if (busy) blue else p.borderSubtle, RoundedCornerShape(Radius.sm)), contentAlignment = Alignment.Center) {
                        Text(n.label, Modifier.padding(horizontal = Space.s4), style = Type.label, color = p.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                    if (r != null && r.waiting > 0) Text(badges[slug].orEmpty(), Modifier.offset((n.x + n.w - Dim.badgeInset.value).dp, (n.y - Dim.badgeLift.value).dp).clearAndSetSemantics { }
                        .highlighter(p.markHighlight).padding(horizontal = Space.s4), style = Type.caption)
                }
            }
        }
    }
}

@Composable
private fun ProjectsTable(o: CompanyOverview) {
    val p = LocalPalette.current
    val cols = listOf(R.string.col_queue, R.string.col_run, R.string.col_blocked, R.string.col_done)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.sm)).background(p.surfaceMuted).padding(Space.s12), verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        Row {
            Text(stringResource(R.string.projects), Modifier.weight(1f), style = Type.caption, color = p.textSecondary)
            cols.forEach { Text(stringResource(it), Modifier.width(Dim.tableCol), style = Type.caption, color = p.textSecondary, textAlign = TextAlign.End) }
        }
        o.projects.forEach { pr ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pr.name, Modifier.weight(1f), style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                listOf(pr.ready, pr.running, pr.blocked, pr.doneToday).forEach { Text(it.toString(), Modifier.width(Dim.tableCol), style = Type.bodyStrong, textAlign = TextAlign.End) }
            }
        }
    }
}

@Composable
private fun NoteDialog(a: CompanyAttention, vm: AppViewModel, close: () -> Unit) {
    var note by remember { mutableStateOf("") }
    val label = stringResource(if (a.action == "done") R.string.done else R.string.approve)
    AlertDialog(onDismissRequest = close,
        title = { Text(label, style = Type.title) },
        text = {
            Column {
                Text(a.text, style = Type.body)
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().padding(top = Space.s12), singleLine = true, textStyle = Type.body,
                    placeholder = { Text(stringResource(R.string.note_hint)) })
            }
        },
        confirmButton = { TextButton(onClick = { close(); vm.companyApprove(a, note) }) { Text(label) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } })
}

@Composable
private fun Heading(text: String, highlight: Boolean = false) {
    val p = LocalPalette.current
    Text(text, Modifier.padding(top = Space.s8).let { if (highlight) it.highlighter(p.markHighlight).padding(horizontal = Space.s2) else it }, style = Type.title)
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, running: Boolean = false) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(Radius.sm)).background(p.surfaceMuted).padding(Space.s8)) {
        Text(value, style = Type.bodyStrong, color = if (running) p.accents[0] else p.textPrimary, maxLines = 1)
        Text(label, style = Type.caption, color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Marks the card whose detail is open. */
@Composable
private fun Modifier.selectedFill(on: Boolean): Modifier {
    val p = LocalPalette.current
    return if (on) border(Dim.hairline * 2, p.accents[0], RoundedCornerShape(Radius.md)) else this
}

@Composable
private fun DetailsPill(a: CompanyAttention, details: (CompanyAttention) -> Unit) {
    val p = LocalPalette.current
    val describe = stringResource(R.string.details_item, a.text)
    Text(stringResource(R.string.details), Modifier.clip(CircleShape).border(Dim.hairline, p.borderControl, CircleShape).semantics { contentDescription = describe }
        .clickable { details(a) }.padding(horizontal = Space.s16, vertical = Space.s8), style = Type.labelStrong, color = p.textPrimary)
}

/** One item's explanation (markdown from the server) with a fixed bar at the bottom: a note and Approve/Done. Shown in the right column or a full-screen sheet. */
@Composable
private fun DetailPane(o: CompanyOverview, a: CompanyAttention, vm: AppViewModel, top: Dp, bottom: Dp, close: () -> Unit, approve: (CompanyAttention, String) -> Unit) {
    val p = LocalPalette.current
    var tries by remember { mutableIntStateOf(0) }
    var result by remember(a.project, a.text, tries) { mutableStateOf<DetailResult?>(null) }
    LaunchedEffect(a.project, a.text, tries) { result = vm.companyDetail(a) }
    var note by remember(a.project, a.text) { mutableStateOf("") }
    val label = stringResource(if (a.action == "done") R.string.done else R.string.approve)
    val describe = stringResource(if (a.action == "done") R.string.done_item else R.string.approve_item, a.text)
    Column(Modifier.fillMaxSize().padding(top = top, start = Space.s20.takeIf { top > 0.dp } ?: 0.dp, end = Space.s20.takeIf { top > 0.dp } ?: 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a.text, Modifier.weight(1f).semantics { heading() }, style = Type.title, maxLines = 3, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = close) { Text(stringResource(R.string.close)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = Space.s8)) {
            when (val r = result) {
                null -> Text(stringResource(R.string.loading), style = Type.label, color = p.textSecondary)
                is DetailResult.Ok -> Markdown(r.text, modifier = Modifier.fillMaxWidth())
                else -> Column(verticalArrangement = Arrangement.spacedBy(Space.s8)) {
                    Text(stringResource(R.string.detail_failed), style = Type.body, color = p.statusUrgent)
                    TextButton(onClick = { tries++ }) { Text(stringResource(R.string.retry)) }
                }
            }
        }
        if (o.approvalsEnabled && canAct(o, a)) Row(Modifier.fillMaxWidth().padding(vertical = Space.s8), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
            OutlinedTextField(note, { note = it }, Modifier.weight(1f), singleLine = true, textStyle = Type.body, placeholder = { Text(stringResource(R.string.note_hint)) })
            Text(label, Modifier.clip(CircleShape).background(p.actionPrimary).semantics { contentDescription = describe }
                .clickable { approve(a, note) }.padding(horizontal = Space.s16, vertical = Space.s12), style = Type.labelStrong, color = p.textOnAction)
        }
    }
}
