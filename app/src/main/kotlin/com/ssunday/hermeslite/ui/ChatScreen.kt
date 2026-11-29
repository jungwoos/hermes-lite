package com.ssunday.hermeslite.ui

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.m3.Markdown
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.UiState
import com.ssunday.hermeslite.chat.Approval
import com.ssunday.hermeslite.chat.AssistantMsg
import com.ssunday.hermeslite.chat.Clarify
import com.ssunday.hermeslite.chat.Item
import com.ssunday.hermeslite.chat.Notice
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
    val chat = ui.chat
    val ask = chat.ask
    // Answers picked so far for the open question set; sent together after the last one.
    var answers by remember(ask?.rpcId) { mutableStateOf(mapOf<String, String?>()) }
    val question = (ask as? Clarify)?.questions?.firstOrNull { it.qid !in answers }

    fun pick(answer: String?) {
        val clarify = ask as? Clarify ?: return
        val next = answers + ((question ?: return).qid to answer)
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
            title = { Text(stringResource(R.string.rename)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { renaming = false; vm.rename(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(stringResource(R.string.cancel)) } })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(chat.title ?: ui.chatName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.new_chat), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                },
                navigationIcon = {
                    IconButton(onClick = vm::closeChat) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    if (vm.canRename) {
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; renaming = true })
                        }
                    }
                })
        },
        bottomBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (ui.lost) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.lost), Modifier.weight(1f), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = vm::reconnect, enabled = !ui.busy) { Text(stringResource(R.string.reconnect)) }
                }
                when (ask) {
                    is Approval -> AskCard(stringResource(R.string.approval_title), ask.description, ask.command) {
                        ask.choices.forEach { choice ->
                            val label = stringResource(when (choice) {
                                "once" -> R.string.choice_once; "session" -> R.string.choice_session
                                "always" -> R.string.choice_always; else -> R.string.choice_deny
                            })
                            val onClick = { vm.answer(ask, buildJsonObject { put("choice", choice) }) }
                            if (choice == "once") Button(onClick) { Text(label) } else OutlinedButton(onClick) { Text(label) }
                        }
                    }
                    is Clarify -> if (question != null) AskCard(question.text, "", "") {
                        question.choices.forEach { OutlinedButton(onClick = { pick(it) }) { Text(it) } }
                        TextButton(onClick = { pick(null) }) { Text(stringResource(R.string.skip)) }
                    }
                    null -> {}
                }
                Composer(
                    hint = stringResource(if (question != null) R.string.answer_hint else R.string.message_hint),
                    running = chat.running && question == null, enabled = !ui.lost,
                    onSend = { if (question != null) pick(it) else vm.send(it) }, onStop = vm::stop)
            }
        },
    ) { pad ->
        if (chat.items.isEmpty()) Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
            if (ui.busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Accent)
            else Text(stringResource(R.string.empty_chat), style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Reversed so the newest row stays pinned to the bottom while a reply streams in.
        LazyColumn(
            Modifier.fillMaxSize().padding(pad), reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (chat.running && chat.items.lastOrNull() !is AssistantMsg) item(key = "working") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp, color = Accent)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.working), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            itemsIndexed(chat.items.asReversed(), key = { i, _ -> chat.items.size - 1 - i }) { _, item -> ItemRow(item) }
        }
    }
}

@Composable
private fun ItemRow(item: Item) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (item) {
        is UserMsg -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Text(item.text, Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 14.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyLarge)
        }
        is AssistantMsg -> Markdown(item.text, modifier = Modifier.fillMaxWidth())
        is Thinking -> {
            var open by rememberSaveable { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().clickable { open = !open }) {
                Text(stringResource(R.string.thinking) + if (open) "  –" else "  +", style = MaterialTheme.typography.labelLarge, color = muted)
                if (open) Text(item.text, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = muted)
            }
        }
        is ToolCall -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (item.done) Icon(Icons.Default.Check, null, Modifier.size(14.dp), tint = muted)
            else CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = Accent)
            Spacer(Modifier.width(8.dp))
            Text(item.name, style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(8.dp))
            Text(item.detail, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = muted)
        }
        is Notice -> Text(item.text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        Stopped -> Text(stringResource(R.string.stopped), style = MaterialTheme.typography.labelLarge, color = muted)
    }
}

@Composable
private fun AskCard(title: String, body: String, code: String, actions: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        if (body.isNotBlank()) Text(body, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
        if (code.isNotBlank()) Text(code, Modifier.padding(top = 8.dp), maxLines = 6, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

@Composable
private fun Composer(hint: String, running: Boolean, enabled: Boolean, onSend: (String) -> Unit, onStop: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(colors.surfaceVariant)
            .padding(horizontal = 18.dp, vertical = 13.dp), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            BasicTextField(text, { text = it }, Modifier.fillMaxWidth(), enabled = enabled, maxLines = 6,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary))
        }
        Spacer(Modifier.width(8.dp))
        val stop = running && text.isBlank()
        val active = enabled && (stop || text.isNotBlank())
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(if (active) colors.primary else colors.surfaceVariant)
                .clickable(enabled = active, onClickLabel = stringResource(if (stop) R.string.stop else R.string.send)) {
                    if (stop) onStop() else { onSend(text.trim()); text = "" }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (stop) Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(colors.onPrimary))
            else Icon(Icons.Default.KeyboardArrowUp, null, tint = if (active) colors.onPrimary else colors.onSurfaceVariant)
        }
    }
}
