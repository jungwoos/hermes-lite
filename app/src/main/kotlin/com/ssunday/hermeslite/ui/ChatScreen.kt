package com.ssunday.hermeslite.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.m3.Markdown
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.Attachment
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.UiState
import com.ssunday.hermeslite.chat.Approval
import com.ssunday.hermeslite.chat.Ask
import com.ssunday.hermeslite.chat.AssistantMsg
import com.ssunday.hermeslite.chat.Clarify
import com.ssunday.hermeslite.chat.Item
import com.ssunday.hermeslite.chat.Notice
import com.ssunday.hermeslite.chat.Question
import com.ssunday.hermeslite.chat.Stopped
import com.ssunday.hermeslite.chat.Thinking
import com.ssunday.hermeslite.chat.ToolCall
import com.ssunday.hermeslite.chat.UserMsg
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(ui: UiState, vm: AppViewModel) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val chat = ui.chat
    val ask = chat.ask
    // Answers picked so far for the open question set; sent together after the last one.
    var answers by remember(ask?.rpcId) { mutableStateOf(mapOf<String, String?>()) }
    val question = (ask as? Clarify)?.questions?.firstOrNull { it.qid !in answers }

    fun pick(answer: String?) {
        val clarify = ask as? Clarify ?: return
        val next = answers + ((question ?: return).qid to answer)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        answers = next
        if (clarify.questions.all { it.qid in next }) vm.answer(clarify, buildJsonObject {
            put("answers", buildJsonObject { next.forEach { (qid, a) -> put(qid, a?.let(::JsonPrimitive) ?: JsonNull) } })
        })
    }

    var renaming by remember { mutableStateOf(false) }
    BackHandler(onBack = vm::closeChat)
    if (renaming) {
        var name by remember { mutableStateOf(chat.title ?: ui.chatName.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.rename), style = Type.title) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, textStyle = Type.body, shape = RoundedCornerShape(Radius.md)) },
            confirmButton = {
                TextButton(onClick = { renaming = false; vm.rename(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(stringResource(R.string.cancel)) } })
    }

    // The card that is open, or the one that just closed while it animates away.
    val card: Pair<Ask, Question?>? = when {
        ask is Approval -> ask to null
        ask is Clarify && question != null -> ask to question
        else -> null
    }
    var lastCard by remember { mutableStateOf(card) }
    if (card != null) lastCard = card

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(chat.title ?: ui.chatName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.new_chat), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = Type.title)
                },
                navigationIcon = {
                    IconButton(onClick = vm::closeChat) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    if (ui.isBot) IconButton(onClick = vm::newSessionWithBot) { Icon(Icons.Default.Add, stringResource(R.string.new_session)) }
                    if (vm.canRename) {
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.rename), style = Type.body) }, onClick = { menu = false; renaming = true })
                        }
                    }
                })
        },
        bottomBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)).padding(horizontal = Space.s12, vertical = Space.s8)) {
                if (ui.lost) Row(Modifier.fillMaxWidth().padding(horizontal = Space.s4), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.lost), Modifier.weight(1f), color = p.statusUrgent, style = Type.label)
                    TextButton(onClick = vm::reconnect, enabled = !ui.busy) { Text(stringResource(R.string.reconnect)) }
                }
                AnimatedVisibility(card != null,
                    enter = expandVertically(tween(Motion.standard)) + fadeIn(tween(Motion.standard)),
                    exit = shrinkVertically(tween(Motion.quick)) + fadeOut(tween(Motion.quick))) {
                    val (shownAsk, shownQuestion) = lastCard ?: return@AnimatedVisibility
                    when (shownAsk) {
                        is Approval -> AskCard(stringResource(R.string.approval_title), shownAsk.description, shownAsk.command) {
                            shownAsk.choices.forEach { choice ->
                                val label = stringResource(when (choice) {
                                    "once" -> R.string.choice_once; "session" -> R.string.choice_session
                                    "always" -> R.string.choice_always; else -> R.string.choice_deny
                                })
                                val onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.answer(shownAsk, buildJsonObject { put("choice", choice) })
                                }
                                when (choice) {
                                    "once" -> Button(onClick) { Text(label) }
                                    "deny" -> TextButton(onClick) { Text(label, color = p.statusUrgent) }
                                    else -> OutlinedButton(onClick) { Text(label) }
                                }
                            }
                        }
                        is Clarify -> AskCard(shownQuestion?.text.orEmpty(), "", "") {
                            shownQuestion?.choices?.forEach { OutlinedButton(onClick = { pick(it) }) { Text(it) } }
                            TextButton(onClick = { pick(null) }) { Text(stringResource(R.string.skip)) }
                        }
                    }
                }
                Composer(
                    hint = stringResource(if (question != null) R.string.answer_hint else R.string.message_hint),
                    running = chat.running && question == null, enabled = !ui.lost,
                    draft = ui.draft, draftId = ui.draftId, attachments = if (question == null) ui.pending else emptyList(),
                    onAttach = if (question == null) vm::attach else null, onDetach = vm::detach,
                    onSend = { if (question != null) pick(it) else vm.send(it) }, onStop = vm::stop)
            }
        },
    ) { pad ->
        if (chat.items.isEmpty()) Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
            if (ui.busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = p.textSecondary)
            else Text(stringResource(R.string.empty_chat), style = Type.headline, color = p.textSecondary)
        }
        // Reversed so the newest row stays pinned to the bottom while a reply streams in.
        LazyColumn(
            Modifier.fillMaxSize().padding(pad), reverseLayout = true,
            contentPadding = PaddingValues(horizontal = Space.s16, vertical = Space.s12), verticalArrangement = Arrangement.spacedBy(Space.s16),
        ) {
            if (chat.running && chat.items.lastOrNull() !is AssistantMsg) item(key = "working") { Working(Modifier.animateItem()) }
            itemsIndexed(chat.items.asReversed(), key = { i, _ -> chat.items.size - 1 - i }) { _, item -> ItemRow(item, Modifier.animateItem()) }
        }
    }
}

/** The highlighter drawing itself under the word, back and forth, while the agent works. */
@Composable
private fun Working(modifier: Modifier) {
    val sweep by rememberInfiniteTransition(label = "working")
        .animateFloat(0.08f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sweep")
    Box(modifier) {
        Text(stringResource(R.string.working), Modifier.highlighter(LocalPalette.current.markHighlight, sweep).padding(horizontal = Space.s2),
            style = Type.labelStrong)
    }
}

@Composable
private fun ItemRow(item: Item, modifier: Modifier) {
    val p = LocalPalette.current
    when (item) {
        is UserMsg -> Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.s6)) {
            item.attachments.forEach { name ->
                Text(name, Modifier.widthIn(max = 240.dp).clip(RoundedCornerShape(Radius.sm)).background(p.surfaceMuted)
                    .padding(horizontal = Space.s12, vertical = Space.s6), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.label, color = p.textSecondary)
            }
            if (item.text.isNotBlank()) Text(item.text, Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(Radius.lg))
                .background(p.surfaceMuted).padding(horizontal = Space.s16, vertical = Space.s12), style = Type.body)
        }
        is AssistantMsg -> Markdown(item.text, modifier = modifier.fillMaxWidth())
        is Thinking -> {
            var open by rememberSaveable { mutableStateOf(false) }
            Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.xs)).clickable { open = !open }.animateContentSize(tween(Motion.standard))) {
                Text(stringResource(R.string.thinking) + if (open) "  –" else "  +", style = Type.labelStrong, color = p.textSecondary)
                if (open) Text(item.text, Modifier.padding(top = Space.s6), style = Type.label, color = p.textSecondary)
            }
        }
        is ToolCall -> Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                Crossfade(item.done, animationSpec = tween(Motion.standard), label = "tool") { done ->
                    if (done) Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = p.textSecondary)
                    else {
                        val pulse by rememberInfiniteTransition(label = "tool")
                            .animateFloat(0.25f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
                        Box(Modifier.size(7.dp).alpha(pulse).clip(CircleShape).background(p.actionPrimary))
                    }
                }
            }
            Spacer(Modifier.width(Space.s8))
            Text(item.name, style = Type.labelStrong, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(Space.s8))
            Text(item.detail, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.caption, color = p.textSecondary)
        }
        is Notice -> Text(item.text, modifier.fillMaxWidth(), style = Type.label, color = p.statusUrgent)
        Stopped -> Text(stringResource(R.string.stopped), modifier, style = Type.labelStrong, color = p.textSecondary)
    }
}

@Composable
private fun AskCard(title: String, body: String, code: String, actions: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(bottom = Space.s8).clip(RoundedCornerShape(Radius.lg)).background(p.surfaceMuted).padding(Space.s16),
    ) {
        Text(title, style = Type.bodyStrong)
        if (body.isNotBlank()) Text(body, Modifier.padding(top = Space.s4), style = Type.label, color = p.textSecondary)
        if (code.isNotBlank()) Text(code, Modifier.padding(top = Space.s8).fillMaxWidth().clip(RoundedCornerShape(Radius.sm))
            .background(p.surfaceBase).padding(Space.s12), maxLines = 6, overflow = TextOverflow.Ellipsis,
            style = Type.label, fontFamily = FontFamily.Monospace)
        Row(Modifier.padding(top = Space.s12).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s8),
            verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

@Composable
private fun Composer(
    hint: String, running: Boolean, enabled: Boolean, draft: String, draftId: Int, attachments: List<Attachment>,
    onAttach: ((List<Uri>) -> Unit)?, onDetach: (Attachment) -> Unit, onSend: (String) -> Unit, onStop: () -> Unit,
) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    // Text shared in from another app arrives as a draft; each new one replaces what is typed.
    var text by rememberSaveable(draftId) { mutableStateOf(draft) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { onAttach?.invoke(it) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Column {
        AnimatedVisibility(attachments.isNotEmpty(), enter = expandVertically(tween(Motion.standard)) + fadeIn(), exit = shrinkVertically(tween(Motion.quick)) + fadeOut()) {
            Row(Modifier.padding(bottom = Space.s8).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                attachments.forEach { a ->
                    Row(Modifier.clip(RoundedCornerShape(Radius.sm)).background(p.surfaceMuted).padding(start = Space.s12), verticalAlignment = Alignment.CenterVertically) {
                        Text(a.name, Modifier.widthIn(max = 160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.label)
                        IconButton(onClick = { onDetach(a) }, Modifier.size(36.dp)) {
                            Icon(Icons.Default.Close, stringResource(R.string.remove), Modifier.size(16.dp), tint = p.textSecondary)
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            if (onAttach != null) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, onClickLabel = stringResource(R.string.attach)) { picker.launch(arrayOf("*/*")) },
                    contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, tint = p.textSecondary) }
                Spacer(Modifier.width(Space.s4))
            }
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(p.surfaceMuted)
                .padding(horizontal = Space.s20, vertical = Space.s12), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) Text(hint, style = Type.body, color = p.textSecondary)
                BasicTextField(text, { text = it }, Modifier.fillMaxWidth(), enabled = enabled, maxLines = 6,
                    textStyle = Type.body.copy(color = p.textPrimary), cursorBrush = SolidColor(p.actionPrimary))
            }
            Spacer(Modifier.width(Space.s8))
            val ready = text.isNotBlank() || attachments.isNotEmpty()
            val stop = running && !ready
            val active = enabled && (stop || ready)
            val fill by animateColorAsState(if (active) p.actionPrimary else p.surfaceMuted, tween(Motion.quick), label = "send fill")
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(fill)
                    .clickable(enabled = active, onClickLabel = stringResource(if (stop) R.string.stop else R.string.send)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (stop) onStop() else {
                            // Ask once the user has a reason to care: a reply they may not wait around for.
                            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                                notify.launch(Manifest.permission.POST_NOTIFICATIONS)
                            onSend(text.trim()); text = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Send and stop swap by scaling through each other, not by a hard cut.
                AnimatedContent(stop, label = "send or stop", transitionSpec = {
                    (scaleIn(tween(Motion.quick), initialScale = 0.6f) + fadeIn(tween(Motion.quick))) togetherWith
                        (scaleOut(tween(Motion.quick), targetScale = 0.6f) + fadeOut(tween(Motion.quick)))
                }) { isStop ->
                    if (isStop) Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(p.textOnAction))
                    else Icon(Icons.Default.KeyboardArrowUp, null, tint = if (active) p.textOnAction else p.textSecondary)
                }
            }
        }
    }
}
