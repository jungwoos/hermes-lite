package com.ssunday.hermeslite.ui

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.SessionRow
import com.ssunday.hermeslite.UiState
import kotlin.math.absoluteValue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(ui: UiState, vm: AppViewModel) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    var query by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<SessionRow?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Wordmark(Type.headline) },
                actions = {
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.refresh), style = Type.body) }, onClick = { menu = false; vm.refresh() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.settings), style = Type.body) }, onClick = { menu = false; vm.openSettings() })
                    }
                })
        },
        floatingActionButton = {
            AnimatedVisibility(ui.tab == 1, enter = scaleIn(tween(Motion.standard)) + fadeIn(), exit = scaleOut(tween(Motion.quick)) + fadeOut()) {
                FloatingActionButton(onClick = vm::newChat, shape = CircleShape, containerColor = p.actionPrimary, contentColor = p.textOnAction) {
                    Icon(Icons.Default.Add, stringResource(R.string.new_chat))
                }
            }
        },
        bottomBar = {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = Space.s8, bottom = Space.s12), contentAlignment = Alignment.Center) {
                val width = 104.dp
                Box(Modifier.clip(CircleShape).background(p.surfaceMuted).padding(Space.s4)) {
                    // The thumb slides between the two labels instead of jumping.
                    val x by animateDpAsState(width * ui.tab, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), label = "thumb")
                    Box(Modifier.offset(x = x).width(width).height(40.dp).clip(CircleShape).background(p.actionPrimary))
                    Row {
                        listOf(R.string.bots, R.string.sessions).forEachIndexed { i, label ->
                            val color by animateColorAsState(if (ui.tab == i) p.textOnAction else p.textSecondary, tween(Motion.standard), label = "tab")
                            Box(Modifier.width(width).height(40.dp).clip(CircleShape).clickable { vm.setTab(i) }, contentAlignment = Alignment.Center) {
                                Text(stringResource(label), color = color, style = Type.labelStrong)
                            }
                        }
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (ui.lost) Row(Modifier.fillMaxWidth().padding(horizontal = Space.screenInset), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lost), Modifier.weight(1f), color = p.statusUrgent, style = Type.label)
                TextButton(onClick = vm::reconnect, enabled = !ui.busy) { Text(stringResource(R.string.reconnect)) }
            }
            Crossfade(ui.tab, animationSpec = tween(Motion.standard), label = "tab content") { tab ->
                if (tab == 1) Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = Space.s16, vertical = Space.s4).clip(CircleShape)
                        .background(p.surfaceMuted).padding(horizontal = Space.s16, vertical = Space.s12), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Search, null, Modifier.size(20.dp), tint = p.textSecondary)
                        Spacer(Modifier.width(Space.s8))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text(stringResource(R.string.search), color = p.textSecondary, style = Type.body)
                            BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                                textStyle = Type.body.copy(color = p.textPrimary), cursorBrush = SolidColor(p.actionPrimary))
                        }
                    }
                    val rows = ui.sessions.filter { query.isBlank() || it.title.contains(query, true) || it.preview.contains(query, true) }
                    if (rows.isEmpty()) Empty(stringResource(R.string.no_sessions))
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = Space.s8)) {
                        items(rows, key = { it.profile + "/" + it.id }) { row ->
                            Column(Modifier.animateItem().fillMaxWidth()
                                .combinedClickable(onClick = { vm.openSession(row) }, onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress); deleting = row
                                }).padding(horizontal = Space.screenInset, vertical = Space.s12)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(row.title.ifBlank { row.preview.ifBlank { stringResource(R.string.untitled) } }, Modifier.weight(1f),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.bodyStrong)
                                    Spacer(Modifier.width(Space.s12))
                                    // Whose session it is, when it isn't the default profile's.
                                    if (row.profile != "default") {
                                        Text(row.profile, Modifier.clip(CircleShape).background(p.surfaceMuted).padding(horizontal = Space.s8, vertical = Space.s2),
                                            style = Type.caption, color = p.textSecondary)
                                        Spacer(Modifier.width(Space.s8))
                                    }
                                    Text(DateUtils.getRelativeTimeSpanString((row.startedAt * 1000).toLong(), System.currentTimeMillis(),
                                        DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(), style = Type.caption, color = p.textSecondary)
                                }
                                if (row.title.isNotBlank() && row.preview.isNotBlank()) Text(row.preview, Modifier.padding(top = Space.s2), maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, style = Type.label, color = p.textSecondary)
                            }
                        }
                    }
                } else Column {
                    if (ui.bots.isEmpty()) Empty(stringResource(R.string.no_bots))
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = Space.s8)) {
                        items(ui.bots, key = { it.name }) { bot ->
                            Row(Modifier.animateItem().fillMaxWidth().clickable { vm.openBot(bot) }
                                .padding(horizontal = Space.screenInset, vertical = Space.s12), verticalAlignment = Alignment.CenterVertically) {
                                // One calm hue per bot, stable for its name.
                                val hue = p.accents[bot.name.hashCode().absoluteValue % p.accents.size]
                                Box(Modifier.size(44.dp).clip(CircleShape).background(hue.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                    Text(bot.label.take(1).uppercase(), style = Type.bodyStrong, color = hue)
                                }
                                Spacer(Modifier.width(Space.s12))
                                Column(Modifier.weight(1f)) {
                                    Text(bot.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.bodyStrong)
                                    // An internal "[System: …]" note is not a line of conversation.
                                    val sub = bot.preview.takeUnless { it.startsWith("[System:") }.orEmpty().ifBlank { bot.description }
                                    if (sub.isNotBlank()) Text(sub, Modifier.padding(top = Space.s2), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = Type.label, color = p.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { row ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_title), style = Type.title) },
            text = { Text(row.title.ifBlank { row.preview }, style = Type.body) },
            confirmButton = { TextButton(onClick = { deleting = null; vm.delete(row) }) { Text(stringResource(R.string.delete), color = p.statusUrgent) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(horizontal = Space.screenInset, vertical = 32.dp),
        style = Type.body, color = LocalPalette.current.textSecondary)
}
