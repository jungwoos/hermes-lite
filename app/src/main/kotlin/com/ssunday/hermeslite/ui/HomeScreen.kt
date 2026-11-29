package com.ssunday.hermeslite.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue

/** A surface that floats over scrolling content: the app's own base colour, a hairline and a soft shadow. */
@Composable
fun Modifier.floating(shape: Shape = CircleShape): Modifier {
    val p = LocalPalette.current
    return shadow(12.dp, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.16f))
        .clip(shape).background(p.surfaceBase).border(1.dp, p.borderSubtle, shape)
}

/** "5 min ago", "Yesterday", "Nov 13": in English whatever the phone's language, like the rest of the UI. */
private fun ago(epochSeconds: Double): String {
    val then = (epochSeconds * 1000).toLong()
    val minutes = (System.currentTimeMillis() - then) / 60_000
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} hr ago"
        minutes < 48 * 60 -> "Yesterday"
        minutes < 7 * 24 * 60 -> "${minutes / (24 * 60)} days ago"
        else -> SimpleDateFormat("MMM d", Locale.ENGLISH).format(Date(then))
    }
}

private val BAR = 64.dp
private val TOOLBAR = 56.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(ui: UiState, vm: AppViewModel) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SessionRow?>(null) }
    BackHandler(searching) { searching = false; query = "" }

    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = status + BAR
    val bottom = nav + Space.s12 + TOOLBAR + Space.s16

    Box(Modifier.fillMaxSize().background(p.surfaceBase)) {
        // Pulling the list down reloads both tabs; the indicator follows the finger, then spins until the host answers.
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(ui.refreshing, onRefresh = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.refresh() },
            Modifier.fillMaxSize(), state = pull,
            indicator = {
                PullToRefreshDefaults.Indicator(pull, ui.refreshing, Modifier.align(Alignment.TopCenter).padding(top = top),
                    containerColor = p.surfaceMuted, color = p.actionPrimary)
            }) {
            Crossfade(ui.tab, animationSpec = tween(Motion.standard), label = "tab content") { tab ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + Space.s4, bottom = bottom)) {
                    if (tab == 1) {
                        val rows = ui.sessions.filter { query.isBlank() || it.title.contains(query, true) || it.preview.contains(query, true) }
                        if (rows.isEmpty()) item(key = "empty") { Empty(stringResource(R.string.no_sessions)) }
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
                                    Text(ago(row.startedAt), style = Type.caption, color = p.textSecondary)
                                }
                                if (row.title.isNotBlank() && row.preview.isNotBlank()) Text(row.preview, Modifier.padding(top = Space.s2), maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, style = Type.label, color = p.textSecondary)
                            }
                        }
                    } else {
                        val bots = ui.bots.filter { query.isBlank() || it.label.contains(query, true) || it.description.contains(query, true) }
                        if (bots.isEmpty()) item(key = "empty") { Empty(stringResource(R.string.no_bots)) }
                        items(bots, key = { it.name }) { bot ->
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

        // Rows fade out as they pass behind the toolbar.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bottom + Space.s8)
            .background(Brush.verticalGradient(listOf(p.surfaceBase.copy(alpha = 0f), p.surfaceBase))))

        // The app bar stays put, flush with the top: name on the left, the Bots | Sessions switch in the middle, settings on the right.
        run {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(p.surfaceBase).padding(top = status).height(BAR)) {
                Text("Hermes", Modifier.align(Alignment.CenterStart).padding(start = Space.screenInset)
                    .highlighter(p.markHighlight).padding(horizontal = Space.s2), style = Type.headline)
                val cell = 64.dp
                // The switch looks 36 dp tall and takes touches over the bar's full height.
                Box(Modifier.align(Alignment.Center).height(BAR), contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.width(cell * 2 + 6.dp).height(36.dp).clip(CircleShape).background(p.surfaceMuted))
                    // The thumb slides between the two labels instead of jumping.
                    val x by animateDpAsState(3.dp + cell * ui.tab, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), label = "thumb")
                    Box(Modifier.offset(x = x).width(cell).height(30.dp).clip(CircleShape).background(p.actionPrimary))
                    Row(Modifier.padding(horizontal = 3.dp)) {
                        listOf(R.string.bots, R.string.sessions).forEachIndexed { i, label ->
                            val color by animateColorAsState(if (ui.tab == i) p.textOnAction else p.textSecondary, tween(Motion.standard), label = "tab")
                            Box(Modifier.width(cell).height(BAR).clickable(remember { MutableInteractionSource() }, indication = null) { vm.setTab(i) },
                                contentAlignment = Alignment.Center) { Text(stringResource(label), color = color, style = Type.caption, maxLines = 1) }
                        }
                    }
                }
                IconButton(onClick = vm::openSettings, Modifier.align(Alignment.CenterEnd).padding(end = Space.s8)) {
                    Icon(Icons.Outlined.Settings, stringResource(R.string.settings), tint = p.textPrimary)
                }
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .padding(start = Space.s16, end = Space.s16, bottom = Space.s12), horizontalAlignment = Alignment.CenterHorizontally) {
            if (ui.lost) Row(Modifier.padding(bottom = Space.s8).floating().padding(start = Space.s16, end = Space.s4), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lost), color = p.statusUrgent, style = Type.label)
                TextButton(onClick = vm::reconnect, enabled = !ui.busy) { Text(stringResource(R.string.reconnect)) }
            }
            // The floating toolbar: search and new chat within thumb's reach. Search opens in place.
            val focus = remember { FocusRequester() }
            LaunchedEffect(searching) { if (searching) focus.requestFocus() }
            Row(Modifier.floating().animateContentSize(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
                .height(TOOLBAR).then(if (searching) Modifier.fillMaxWidth() else Modifier).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (searching) {
                    Icon(Icons.Default.Search, null, Modifier.padding(start = Space.s12).size(20.dp), tint = p.textSecondary)
                    Box(Modifier.weight(1f).padding(horizontal = Space.s12)) {
                        if (query.isEmpty()) Text(stringResource(R.string.search), color = p.textSecondary, style = Type.body)
                        BasicTextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                            textStyle = Type.body.copy(color = p.textPrimary), cursorBrush = SolidColor(p.actionPrimary))
                    }
                    IconButton(onClick = { searching = false; query = "" }, Modifier.size(44.dp)) {
                        Icon(Icons.Default.Close, stringResource(R.string.close), Modifier.size(20.dp), tint = p.textSecondary)
                    }
                } else {
                    Row(Modifier.height(44.dp).clip(CircleShape).clickable { searching = true }.padding(horizontal = Space.s16),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Search, null, Modifier.size(20.dp), tint = p.textSecondary)
                        Spacer(Modifier.width(Space.s8))
                        Text(stringResource(R.string.search), style = Type.labelStrong, color = p.textSecondary)
                    }
                    Spacer(Modifier.width(Space.s4))
                    Row(Modifier.height(44.dp).clip(CircleShape).background(p.actionPrimary).clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.newChat()
                    }.padding(start = Space.s12, end = Space.s16), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Add, null, Modifier.size(20.dp), tint = p.textOnAction)
                        Spacer(Modifier.width(Space.s6))
                        Text(stringResource(R.string.new_chat), style = Type.labelStrong, color = p.textOnAction)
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
