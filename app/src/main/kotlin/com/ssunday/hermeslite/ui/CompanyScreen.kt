package com.ssunday.hermeslite.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

/** The Company cover: summary, what needs the user, what to watch, and the team. Reloads every 30 s while on screen. */
@Composable
fun CompanyScreen(o: CompanyOverview, message: String?, vm: AppViewModel, top: Dp, bottom: Dp) {
    val p = LocalPalette.current
    val owner = LocalLifecycleOwner.current
    // Only while the screen is visible: the loop stops in the background and restarts on return.
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { delay(REFRESH_MS); vm.loadCompany() }
        }
    }
    var asking by remember { mutableStateOf<CompanyAttention?>(null) }
    val s = summarize(o)
    val need = needsYou(o)
    val watching = watch(o)
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(top = top, bottom = bottom, start = Space.screenInset, end = Space.screenInset),
        verticalArrangement = Arrangement.spacedBy(Space.s12)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                Stat(stringResource(R.string.running), s.running.toString() + (s.max?.let { "/$it" } ?: ""), Modifier.weight(1f), running = s.running > 0)
                Stat(stringResource(R.string.needs_you), s.needsYou.toString(), Modifier.weight(1f))
                Stat(stringResource(R.string.blocked), s.blocked.toString(), Modifier.weight(1f))
                Stat(stringResource(R.string.next_wake), s.nextWake, Modifier.weight(1f))
            }
        }
        if (message != null) item { Text(message, style = Type.label, color = p.statusUrgent) }
        if (o.approvalsEnabled) {
            item { Heading(stringResource(R.string.needs_you) + " · " + need.size, highlight = true) }
            items(need) { a ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.md)).background(p.surfaceMuted).padding(Space.s12)) {
                    Text(o.projects.firstOrNull { it.slug == a.project }?.name ?: a.project, style = Type.caption, color = p.textSecondary)
                    Text(a.text, Modifier.padding(top = Space.s2), style = Type.body)
                    when {
                        a.sent != null -> Text(stringResource(R.string.sent_at, sentClock(a.sent.at)), Modifier.padding(top = Space.s8), style = Type.caption, color = p.textSecondary)
                        canAct(o, a) -> {
                            val label = stringResource(if (a.action == "done") R.string.done else R.string.approve)
                            val describe = stringResource(if (a.action == "done") R.string.done_item else R.string.approve_item, a.text)
                            Box(Modifier.fillMaxWidth().padding(top = Space.s8), contentAlignment = Alignment.CenterEnd) {
                                Text(label, Modifier.clip(CircleShape).background(p.actionPrimary).semantics { contentDescription = describe }
                                    .clickable { asking = a }.padding(horizontal = Space.s16, vertical = Space.s8), style = Type.labelStrong, color = p.textOnAction)
                            }
                        }
                    }
                }
            }
        }
        if (watching.isNotEmpty()) {
            item { Heading(stringResource(R.string.watch) + " · " + watching.size) }
            items(watching) { a -> Text(a.text, style = Type.label, color = p.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        item { Heading(stringResource(R.string.team)) }
        items(team(o)) { r ->
            val line = r.project + ": " + r.coordinator
            val badge = stringResource(R.string.approvals_waiting, r.waiting)
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = line + ", " + (if (r.waiting > 0) badge else r.workers.joinToString()) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                Text(line, Modifier.weight(1f), style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                r.workers.forEach { Text(it, Modifier.clip(CircleShape).background(p.accents[0].copy(alpha = 0.14f)).padding(horizontal = Space.s8, vertical = Space.s2), style = Type.caption, color = p.accents[0]) }
                if (r.waiting > 0) Text(badge, Modifier.highlighter(p.markHighlight).padding(horizontal = Space.s4), style = Type.caption)
            }
        }
        item { Text(stringResource(R.string.team_hint), style = Type.caption, color = p.textSecondary) }
    }

    asking?.let { a ->
        var note by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { asking = null },
            title = { Text(stringResource(if (a.action == "done") R.string.done else R.string.approve), style = Type.title) },
            text = {
                Column {
                    Text(a.text, style = Type.body)
                    OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().padding(top = Space.s12), singleLine = true, textStyle = Type.body,
                        placeholder = { Text(stringResource(R.string.note_hint)) })
                }
            },
            confirmButton = { TextButton(onClick = { asking = null; vm.companyApprove(a, note) }) { Text(stringResource(if (a.action == "done") R.string.done else R.string.approve)) } },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(stringResource(R.string.cancel)) } })
    }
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
