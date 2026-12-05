package com.ssunday.hermeslite.ui

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import com.ssunday.hermeslite.chat.shownModel
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.material3.minimumInteractiveComponentSize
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
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The widest a line of conversation gets; beyond it the column stays centred. */
private val READING = Size.reading

/** Small, Default, Big. */
private val CHAT_SCALE = floatArrayOf(0.88f, 1f, 1.16f)

/**
 * One conversation. [paneOfTwo] is true when the list sits beside it on a wide screen: then there is nothing
 * to go back to, so the title loses its chevron.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(ui: UiState, vm: AppViewModel, paneOfTwo: Boolean = false) {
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
            text = { OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.rename)) }, singleLine = true, textStyle = Type.body, shape = RoundedCornerShape(Radius.md)) },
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
        bottomBar = {
            // The composer floats: the transcript runs on beneath it and fades out behind this gradient.
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to p.surfaceBase.copy(alpha = Alpha.clear), 0.3f to p.surfaceBase)),
                contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = READING).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(horizontal = Space.s12).padding(top = Space.s20, bottom = Space.s8)) {
                if (ui.lost) Row(Modifier.fillMaxWidth().padding(horizontal = Space.s4).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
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
                ModelProfileChips(ui, vm)
                Composer(
                    hint = stringResource(if (question != null) R.string.answer_hint else R.string.message_hint),
                    running = chat.running && question == null, enabled = !ui.lost,
                    draft = ui.draft, draftId = ui.draftId, attachments = if (question == null) ui.pending else emptyList(),
                    onAttach = if (question == null) vm::attach else null, onDetach = vm::detach,
                    onSend = { if (question != null) pick(it) else vm.send(it) }, onStop = vm::stop)
            }
            }
        },
    ) { pad ->
        if (chat.items.isEmpty()) Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
            if (ui.busy) CircularProgressIndicator(Modifier.size(Size.spinner), strokeWidth = Size.stroke, color = p.textSecondary)
            else Text(stringResource(R.string.empty_chat), style = Type.headline, color = p.textSecondary)
        }
        // Reversed so the newest row stays pinned to the bottom while a reply streams in.
        // The list is reversed, so its far end is the oldest row: reaching it asks for the page before.
        val list = rememberLazyListState()
        LaunchedEffect(list, ui.hasEarlier, chat.prepended, chat.items.isEmpty()) {
            snapshotFlow { list.layoutInfo.let { it.totalItemsCount > 0 && (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 3 } }
                .collect { atTop -> if (atTop) vm.loadEarlier() }
        }
        // A row added at the newest end would otherwise land below the fold: the list holds on to the row it was showing.
        // So follow the newest row while the reader is on it, and always after their own message.
        var pinned by remember { mutableStateOf(true) }
        LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { if (!it) pinned = list.firstVisibleItemIndex == 0 } }
        LaunchedEffect(chat.items.size - chat.prepended, chat.running) {
            if (pinned || chat.items.lastOrNull() is UserMsg) list.scrollToItem(0)
        }
        // The size chosen in Settings scales every piece of text in the transcript together, headings and code included.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * CHAT_SCALE[ui.chatSize.coerceIn(0, 2)])) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = READING).fillMaxSize(), state = list, reverseLayout = true,
            contentPadding = PaddingValues(start = Space.s16, end = Space.s16, top = pad.calculateTopPadding() + Size.bar, bottom = pad.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(Space.s16),
        ) {
            if (chat.running && chat.items.lastOrNull() !is AssistantMsg) item(key = "working") { Working(Modifier.animateItem()) }
            itemsIndexed(chat.items.asReversed(), key = { i, _ -> chat.items.size - 1 - i - chat.prepended }) { _, item -> ItemRow(item, Modifier.animateItem()) }
            if (ui.loadingEarlier) item(key = "earlier") {
                Box(Modifier.fillMaxWidth().padding(vertical = Space.s8), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(Size.spinnerSm), strokeWidth = Size.strokeThin, color = p.textSecondary)
                }
            }
        }
        }
        }
        // No bar across the top: back, the title and the actions float as separate buttons over the transcript,
        // which fades out behind them.
        Box(Modifier.fillMaxWidth().height(pad.calculateTopPadding() + Size.topFade)
            .background(Brush.verticalGradient(0.45f to p.surfaceBase, 1f to p.surfaceBase.copy(alpha = Alpha.clear))))
        Row(Modifier.fillMaxWidth().padding(top = pad.calculateTopPadding() + Space.s8, start = Space.s12, end = Space.s12),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
            // Back and the title are one button: the chevron says where a tap on the name leads.
            Box(Modifier.weight(1f)) {
                Row(Modifier.minimumInteractiveComponentSize().heightIn(min = Size.control).floating().clickable(enabled = !paneOfTwo, onClickLabel = stringResource(R.string.back), onClick = vm::closeChat)
                    .padding(start = if (paneOfTwo) Space.s16 else Space.s6, end = Space.s16), verticalAlignment = Alignment.CenterVertically) {
                    if (!paneOfTwo) {
                        Icon(painterResource(R.drawable.ic_caret_left), null, tint = p.textPrimary)
                        Spacer(Modifier.width(Space.s2))
                    }
                    Text(chat.title ?: ui.chatName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.new_chat), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = Type.labelStrong)
                }
            }
            if (ui.isBot) Box(Modifier.minimumInteractiveComponentSize().heightIn(min = Size.control).floating().clickable(onClickLabel = stringResource(R.string.new_session), onClick = vm::newSessionWithBot)
                .padding(horizontal = Space.s16), contentAlignment = Alignment.Center) { Text(stringResource(R.string.new_action), style = Type.labelStrong) }
            if (ui.attached && !ui.isBot) Box {
                val moreLabel = stringResource(R.string.more)
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.minimumInteractiveComponentSize().size(Size.control).floating().clickable(role = Role.Button, onClickLabel = stringResource(R.string.more)) { menu = true }.semantics { contentDescription = moreLabel },
                    contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_dots), null, Modifier.size(Size.icon), tint = p.textPrimary) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.rename), style = Type.body) }, onClick = { menu = false; renaming = true })
                }
            }
        }

        // Scrolled back into history: one tap returns to the newest row.
        val scope = rememberCoroutineScope()
        val latestLabel = stringResource(R.string.latest)
        val away by remember { derivedStateOf { list.firstVisibleItemIndex > 1 } }
        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding() + Space.s4, end = Space.s16), contentAlignment = Alignment.BottomEnd) {
            AnimatedVisibility(away, enter = scaleIn(tween(Motion.standard)) + fadeIn(), exit = scaleOut(tween(Motion.quick)) + fadeOut()) {
                Box(Modifier.minimumInteractiveComponentSize().size(Size.control).floating().semantics { contentDescription = latestLabel }.clickable(role = Role.Button, onClickLabel = stringResource(R.string.latest)) { scope.launch { list.animateScrollToItem(0) } },
                    contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_caret_down), null, tint = p.textPrimary) }
            }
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
                Text(name, Modifier.widthIn(max = Size.attachmentMax).clip(RoundedCornerShape(Radius.sm)).background(p.surfaceMuted)
                    .padding(horizontal = Space.s12, vertical = Space.s6), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.label, color = p.textSecondary)
            }
            if (item.text.isNotBlank()) Text(item.text, Modifier.widthIn(max = Size.bubbleMax).clip(RoundedCornerShape(Radius.lg))
                .background(p.surfaceMuted).padding(horizontal = Space.s16, vertical = Space.s12), style = Type.body)
        }
        is AssistantMsg -> Markdown(item.text, modifier = modifier.fillMaxWidth())
        is Thinking -> {
            var open by rememberSaveable { mutableStateOf(false) }
            val thinkingLabel = stringResource(R.string.thinking)
            val stateLabel = stringResource(if (open) R.string.expanded else R.string.collapsed)
            Column(modifier.fillMaxWidth().minimumInteractiveComponentSize().clip(RoundedCornerShape(Radius.xs)).clickable(role = Role.Button) { open = !open }
                .semantics { contentDescription = thinkingLabel; stateDescription = stateLabel }.animateContentSize(tween(Motion.standard))) {
                Text(stringResource(R.string.thinking) + if (open) "  –" else "  +", style = Type.labelStrong, color = p.textSecondary)
                if (open) Text(item.text, Modifier.padding(top = Space.s6), style = Type.label, color = p.textSecondary)
            }
        }
        is ToolCall -> { val toolState = stringResource(if (item.done) R.string.done else R.string.running); Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { stateDescription = toolState }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(Size.iconSm), contentAlignment = Alignment.Center) {
                Crossfade(item.done, animationSpec = tween(Motion.standard), label = "tool") { done ->
                    if (done) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(Size.iconXs), tint = p.textSecondary)
                    else {
                        val pulse by rememberInfiniteTransition(label = "tool")
                            .animateFloat(0.25f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
                        Box(Modifier.size(Size.dot).alpha(pulse).clip(CircleShape).background(p.actionPrimary))
                    }
                }
            }
            Spacer(Modifier.width(Space.s8))
            Text(item.name, style = Type.labelStrong, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(Space.s8))
            Text(item.detail, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.caption, color = p.textSecondary)
        } }
        is Notice -> Text(item.text, modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = Type.label, color = p.statusUrgent)
        Stopped -> Text(stringResource(R.string.stopped), modifier, style = Type.labelStrong, color = p.textSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskCard(title: String, body: String, code: String, actions: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(bottom = Space.s8).clip(RoundedCornerShape(Radius.lg)).background(p.surfaceMuted).padding(Space.s16).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(title, Modifier.semantics { heading() }, style = Type.bodyStrong)
        if (body.isNotBlank()) Text(body, Modifier.padding(top = Space.s4), style = Type.label, color = p.textSecondary)
        if (code.isNotBlank()) Text(code, Modifier.padding(top = Space.s8).fillMaxWidth().heightIn(max = Size.askCodeMax).clip(RoundedCornerShape(Radius.sm))
            .background(p.surfaceBase).verticalScroll(rememberScrollState()).padding(Space.s12),
            style = Type.label, fontFamily = FontFamily.Monospace)
        FlowRow(Modifier.padding(top = Space.s12), horizontalArrangement = Arrangement.spacedBy(Space.s8),
            verticalArrangement = Arrangement.spacedBy(Space.s8), itemVerticalAlignment = Alignment.CenterVertically) { actions() }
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
                        Text(a.name, Modifier.widthIn(max = Size.chipMax), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.label)
                        IconButton(onClick = { onDetach(a) }) {
                            Icon(painterResource(R.drawable.ic_x), stringResource(R.string.remove), Modifier.size(Size.iconSm), tint = p.textSecondary)
                        }
                    }
                }
            }
        }
        val attachLabel = stringResource(R.string.attach)
        Row(verticalAlignment = Alignment.Bottom) {
            if (onAttach != null) {
                Box(Modifier.size(Touch.min).clip(CircleShape).semantics { contentDescription = attachLabel }.clickable(enabled = enabled, role = Role.Button, onClickLabel = stringResource(R.string.attach)) { picker.launch(arrayOf("*/*")) },
                    contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_plus), null, tint = p.textSecondary) }
                Spacer(Modifier.width(Space.s4))
            }
            Box(Modifier.weight(1f).heightIn(min = Touch.min).clip(RoundedCornerShape(Radius.composer)).background(p.surfaceMuted)
                .padding(horizontal = Space.s20, vertical = Space.s12), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) Text(hint, style = Type.body, color = p.textSecondary)
                BasicTextField(text, { text = it }, Modifier.fillMaxWidth().semantics { contentDescription = hint }.onPreviewKeyEvent { e ->
                    // With a hardware keyboard, Enter sends and Shift+Enter breaks the line. The on-screen keyboard never reports this key.
                    if (e.key == Key.Enter && e.type == KeyEventType.KeyDown && !e.isShiftPressed && enabled && (text.isNotBlank() || attachments.isNotEmpty())) {
                        onSend(text.trim()); text = ""; true
                    } else false
                }, enabled = enabled, maxLines = 6,
                    textStyle = Type.body.copy(color = p.textPrimary), cursorBrush = SolidColor(p.actionPrimary))
            }
            Spacer(Modifier.width(Space.s8))
            val ready = text.isNotBlank() || attachments.isNotEmpty()
            val stop = running && !ready
            val sendStopLabel = stringResource(if (stop) R.string.stop else R.string.send)
            val active = enabled && (stop || ready)
            val fill by animateColorAsState(if (active) p.actionPrimary else p.surfaceMuted, tween(Motion.quick), label = "send fill")
            Box(
                Modifier.size(Touch.min).clip(CircleShape).background(fill)
                    .semantics { contentDescription = sendStopLabel }
                    .clickable(enabled = active, role = Role.Button, onClickLabel = stringResource(if (stop) R.string.stop else R.string.send)) {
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
                    if (isStop) Box(Modifier.size(Size.iconXs).clip(RoundedCornerShape(Radius.dot)).background(p.textOnAction))
                    else Icon(painterResource(R.drawable.ic_caret_up), null, tint = if (active) p.textOnAction else p.textSecondary)
                }
            }
        }
    }
}

/** Two chips above the composer: the Profile (changeable until the chat has a session) and the model for the next send. Each hides when the host gave nothing to show. */
@Composable
private fun ModelProfileChips(ui: UiState, vm: AppViewModel) {
    val profiles = ui.bots.map { it.name }
    val showProfile = ui.profile.isNotBlank() && (profiles.size > 1 || ui.attached)
    val options = ui.modelOptions
    val model = shownModel(ui.modelPick, options)
    if (!showProfile && model == null) return
    Row(Modifier.padding(bottom = Space.s8).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
        if (showProfile) Chip(stringResource(R.string.chip_profile), ui.profile, profiles.filter { it != ui.profile }.takeIf { !ui.attached && it.isNotEmpty() }?.map { it to { vm.pickProfile(it) } })
        if (model != null) Chip(stringResource(R.string.chip_model), model.model,
            options?.choices?.filter { it != model }?.takeIf { it.isNotEmpty() }?.map { it.model to { vm.pickModel(it) } })
    }
}

/** A pill showing [value]; with [items] it opens a menu of them, otherwise it is read-only. */
@Composable
private fun Chip(label: String, value: String, items: List<Pair<String, () -> Unit>>?) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    val desc = stringResource(R.string.chip_desc, label, value)
    Box {
        Row(
            Modifier.heightIn(min = Touch.min).clip(RoundedCornerShape(Radius.sm)).background(p.surfaceMuted)
                .then(if (items != null) Modifier.clickable(role = Role.DropdownList, onClickLabel = stringResource(R.string.chip_change, label)) { open = true } else Modifier)
                .semantics(mergeDescendants = true) { contentDescription = desc }
                .padding(horizontal = Space.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value, Modifier.widthIn(max = Size.chipMax), maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.labelStrong, color = p.textPrimary)
        }
        DropdownMenu(open, { open = false }) {
            items?.forEach { (name, pick) -> DropdownMenuItem(text = { Text(name, style = Type.body) }, onClick = { open = false; pick() }) }
        }
    }
}
