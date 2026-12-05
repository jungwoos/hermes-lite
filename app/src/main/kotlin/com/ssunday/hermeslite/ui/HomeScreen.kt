package com.ssunday.hermeslite.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.minimumInteractiveComponentSize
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
    return shadow(Elevation.floating, shape, ambientColor = p.shadowAmbient, spotColor = p.shadowSpot)
        .clip(shape).background(p.surfaceBase).border(Dim.hairline, p.borderSubtle, shape)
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

private val BAR = Size.bar
private val NAV = Size.nav
/** Height of the nav bar when it stands upright in the rail: four 44 dp buttons, the rule, gaps and padding. */
private val RAIL_NAV = Size.railNav

/**
 * The list of bots and sessions. It fills the phone's screen when folded and is the narrow left pane when
 * unfolded; [modifier] sets which and [pane] says so (Company then opens on the right). One floating bar at the bottom says where you are (Bots, Sessions) and
 * what you can do (Search, New chat).
 *
 * As a pane it can be [collapsed] to a rail with [onToggle] (the menu button): the list steps out, and the nav
 * bar turns from a row into a column, each button travelling to its new place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(ui: UiState, vm: AppViewModel, modifier: Modifier = Modifier, pane: Boolean = false, collapsed: Boolean = false, onToggle: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SessionRow?>(null) }
    // The Company tab exists only while the server has the plugin; without it a stale choice falls back to Bots.
    val tab = if (ui.company == null && ui.tab == 2) 0 else ui.tab
    BackHandler(searching) { searching = false; query = "" }
    // The row to mark as open. While settings cover the chat, the gear is what is lit, not a row.
    val marked = ui.openKey.takeUnless { ui.settings }

    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = status + BAR
    val bottom = nav + Space.s12 + NAV + Space.s16

    BoxWithConstraints(modifier.fillMaxSize().background(p.surfaceBase)) {
        // A pane this narrow has no room to name the selected tab; the filled circle says it alone.
        val labelled = maxWidth >= Size.labelBreakpoint
        // Pulling the list down reloads both tabs; the indicator follows the finger, then spins until the host answers.
        val pull = rememberPullToRefreshState()
        val listAlpha by animateFloatAsState(if (collapsed) 0f else 1f, tween(Motion.quick), label = "list alpha")
        if (listAlpha > 0f) PullToRefreshBox(ui.refreshing, onRefresh = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.refresh() },
            Modifier.fillMaxSize().alpha(listAlpha), state = pull,
            indicator = {
                PullToRefreshDefaults.Indicator(pull, ui.refreshing, Modifier.align(Alignment.TopCenter).padding(top = top),
                    containerColor = p.surfaceMuted, color = p.actionPrimary)
            }) {
            Crossfade(tab, animationSpec = tween(Motion.standard), label = "tab content") { tab ->
                if (tab == 2 && ui.company != null) {
                    // As a pane the right side shows Company; only one CompanyScreen may run its refresh loop.
                    if (pane) Box(Modifier.fillMaxSize().padding(top = top)) { Empty(stringResource(R.string.company_on_right)) }
                    else CompanyScreen(ui.company, ui.companyMessage, vm, top + Space.s4, bottom)
                } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = top + Space.s4, bottom = bottom)) {
                    if (tab == 1) {
                        val rows = ui.sessions.filter { query.isBlank() || it.title.contains(query, true) || it.preview.contains(query, true) }
                        ui.deleteError?.let { msg -> item(key = "delete-error") { Text(msg, Modifier.padding(horizontal = Space.screenInset, vertical = Space.s8), style = Type.label, color = p.statusUrgent) } }
                        if (rows.isEmpty()) item(key = "empty") { Empty(stringResource(R.string.no_sessions)) }
                        items(rows, key = { it.profile + "/" + it.id }) { row ->
                            // The row the open chat came from is marked, which matters once list and chat sit side by side.
                            val on = marked == row.profile + "/" + row.id
                            Column(Modifier.animateItem().fillMaxWidth().padding(horizontal = Space.s8).clip(RoundedCornerShape(Radius.md))
                                .background(if (on) p.surfaceMuted else Color.Transparent)
                                .combinedClickable(onLongClickLabel = stringResource(R.string.delete), onClick = { vm.openSession(row) }, onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress); deleting = row
                                }).padding(horizontal = Space.s12, vertical = Space.s12)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(row.title.ifBlank { row.preview.ifBlank { stringResource(R.string.untitled) } }, Modifier.weight(1f),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = Type.bodyStrong)
                                    Spacer(Modifier.width(Space.s12))
                                    // Whose session it is, when it isn't the default profile's.
                                    if (row.profile != "default") {
                                        Text(row.profile, Modifier.clip(CircleShape).background(if (on) p.surfaceBase else p.surfaceMuted)
                                            .padding(horizontal = Space.s8, vertical = Space.s2), style = Type.caption, color = p.textSecondary)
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
                            val on = bot.chatId != null && marked == bot.name + "/" + bot.chatId
                            Row(Modifier.animateItem().fillMaxWidth().padding(horizontal = Space.s8).clip(RoundedCornerShape(Radius.md))
                                .background(if (on) p.surfaceMuted else Color.Transparent).clickable { vm.openBot(bot) }
                                .padding(horizontal = Space.s12, vertical = Space.s12), verticalAlignment = Alignment.CenterVertically) {
                                // One calm hue per bot, stable for its name.
                                val hue = p.accents[bot.name.hashCode().absoluteValue % p.accents.size]
                                Box(Modifier.size(Size.controlLg).clip(CircleShape).background(hue.copy(alpha = Alpha.chip)), contentAlignment = Alignment.Center) {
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

        // In the rail the bots stay within reach as a column of their avatars; a tap opens that bot's chat.
        if (collapsed && tab == 0) LazyColumn(Modifier.fillMaxSize().alpha(1f - listAlpha), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.s8),
            contentPadding = PaddingValues(top = status + Space.s8 + Size.listTopInset + Space.s8, bottom = nav + Space.s12 + RAIL_NAV + Space.s16)) {
            items(ui.bots, key = { it.name }) { bot ->
                val hue = p.accents[bot.name.hashCode().absoluteValue % p.accents.size]
                val on = bot.chatId != null && marked == bot.name + "/" + bot.chatId
                // The open bot wears a ring, since there is no row to tint here.
                Box(Modifier.size(Size.avatarRing).clip(CircleShape).border(Size.stroke, if (on) p.actionPrimary else Color.Transparent, CircleShape)
                    .semantics { contentDescription = bot.label }.clickable(role = Role.Button, onClickLabel = bot.label) { vm.openBot(bot) }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(Size.controlLg).clip(CircleShape).background(hue.copy(alpha = Alpha.chip)), contentAlignment = Alignment.Center) {
                        Text(bot.label.take(1).uppercase(), style = Type.bodyStrong, color = hue)
                    }
                }
            }
        }

        // Rows fade out as they pass behind the nav bar.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((if (collapsed) nav + Space.s12 + RAIL_NAV + Space.s16 else bottom) + Space.s8)
            .background(Brush.verticalGradient(listOf(p.surfaceBase.copy(alpha = Alpha.clear), p.surfaceBase))))

        // The app bar stays put, flush with the top: the name and settings, and as a pane the menu button that folds it.
        if (collapsed) Column(Modifier.align(Alignment.TopCenter).padding(top = status + Space.s8), horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = { onToggle?.invoke() }) { Icon(painterResource(R.drawable.ic_sidebar), stringResource(R.string.expand), tint = p.textPrimary) }
            // Lit while settings are showing beside the list; a second tap closes them.
            IconButton(onClick = { if (ui.settings) vm.closeSettings() else vm.openSettings() },
                Modifier.clip(CircleShape).background(if (ui.settings) p.surfaceMuted else Color.Transparent)) {
                Icon(painterResource(R.drawable.ic_gear), stringResource(R.string.settings), tint = p.textPrimary)
            }
        } else Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(p.surfaceBase).padding(top = status).heightIn(min = BAR)
            .padding(start = if (onToggle != null) Space.s8 else Space.screenInset, end = Space.s8), verticalAlignment = Alignment.CenterVertically) {
            if (onToggle != null) {
                IconButton(onClick = onToggle) { Icon(painterResource(R.drawable.ic_sidebar), stringResource(R.string.collapse), tint = p.textPrimary) }
                Spacer(Modifier.width(Space.s4))
            }
            Text("Hermes", Modifier.highlighter(p.markHighlight).padding(horizontal = Space.s2), style = Type.headline, maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            // Lit while settings are showing beside the list; a second tap closes them.
            IconButton(onClick = { if (ui.settings) vm.closeSettings() else vm.openSettings() },
                Modifier.clip(CircleShape).background(if (ui.settings) p.surfaceMuted else Color.Transparent)) {
                Icon(painterResource(R.drawable.ic_gear), stringResource(R.string.settings), tint = p.textPrimary)
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .padding(start = if (collapsed) Space.s4 else Space.s12, end = if (collapsed) Space.s4 else Space.s12, bottom = Space.s12),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (ui.lost && !collapsed) Row(Modifier.padding(bottom = Space.s8).floating().padding(start = Space.s16, end = Space.s4).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lost), color = p.statusUrgent, style = Type.label)
                TextButton(onClick = vm::reconnect, enabled = !ui.busy) { Text(stringResource(R.string.reconnect)) }
            }
            // The floating nav bar. Search opens in place and takes the whole bar while it is open.
            val focus = remember { FocusRequester() }
            LaunchedEffect(searching) { if (searching) focus.requestFocus() }
            // 0 = a row along the bottom, 1 = a column in the rail. Every button glides between its two places.
            val turn by animateFloatAsState(if (collapsed) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow), label = "nav turn")
            val open = { if (collapsed) onToggle?.invoke() }
            if (searching && !collapsed) Row(Modifier.floating().animateContentSize(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
                .heightIn(min = NAV).fillMaxWidth().padding(Space.s6), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(start = Space.s12).size(Size.icon), tint = p.textSecondary)
                Box(Modifier.weight(1f).padding(horizontal = Space.s12)) {
                    val searchHint = stringResource(R.string.search)
                    if (query.isEmpty()) Text(searchHint, color = p.textSecondary, style = Type.body)
                    BasicTextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = searchHint }, singleLine = true,
                        textStyle = Type.body.copy(color = p.textPrimary), cursorBrush = SolidColor(p.actionPrimary))
                }
                IconButton(onClick = { searching = false; query = "" }) {
                    Icon(painterResource(R.drawable.ic_x), stringResource(R.string.close), Modifier.size(Size.icon), tint = p.textSecondary)
                }
            } else TurningBar(turn, Modifier.floating(RoundedCornerShape(Radius.pill)).padding(Space.s6)) {
                // In the rail there is no list to switch, so a tab or search first opens the pane.
                NavTab(R.drawable.ic_robot, stringResource(R.string.bots), tab == 0, labelled && !collapsed) { vm.setTab(0); open() }
                NavTab(R.drawable.ic_chats, stringResource(R.string.sessions), tab == 1, labelled && !collapsed) { vm.setTab(1); open() }
                if (ui.company != null) NavTab(R.drawable.ic_tree, stringResource(R.string.company), tab == 2, labelled && !collapsed) { vm.setTab(2); open() }
                // A rule between the places and the actions; it turns with the bar.
                Box(Modifier.padding(Space.s2).size(width = lerp(Dim.hairline, Size.icon, turn), height = lerp(Size.icon, Dim.hairline, turn)).background(p.borderSubtle))
                val searchLabel = stringResource(R.string.search)
                val newChatLabel = stringResource(R.string.new_chat)
                Box(Modifier.minimumInteractiveComponentSize().size(Size.controlLg).clip(CircleShape).semantics { contentDescription = searchLabel }.clickable(role = Role.Button, onClickLabel = searchLabel) { open(); searching = true },
                    contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(Size.iconLg), tint = p.textPrimary) }
                Box(Modifier.minimumInteractiveComponentSize().size(Size.controlLg).clip(CircleShape).background(p.surfaceMuted).semantics { contentDescription = newChatLabel }.clickable(role = Role.Button, onClickLabel = newChatLabel) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.newChat()
                }, contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_plus), null, Modifier.size(Size.iconLg), tint = p.textPrimary) }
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

/**
 * Lays its children out as a row ([turn] = 0), a column ([turn] = 1), or anywhere between: each child sits on
 * the straight line from its place in the row to its place in the column, and the bar's own size follows.
 */
@Composable
private fun TurningBar(turn: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, _ ->
        val gap = Space.s4.roundToPx()
        val items = measurables.map { it.measure(Constraints()) }
        val rowWidth = items.sumOf { it.width } + gap * (items.size - 1)
        val rowHeight = items.maxOf { it.height }
        val columnWidth = items.maxOf { it.width }
        val columnHeight = items.sumOf { it.height } + gap * (items.size - 1)
        layout(lerp(rowWidth, columnWidth, turn), lerp(rowHeight, columnHeight, turn)) {
            var x = 0
            var y = 0
            for (item in items) {
                item.place(lerp(x, (columnWidth - item.width) / 2, turn), lerp((rowHeight - item.height) / 2, y, turn))
                x += item.width + gap
                y += item.height + gap
            }
        }
    }
}

/** One of the two places in the nav bar. The selected one fills in and, where there is room, spells its name. */
@Composable
private fun NavTab(icon: Int, label: String, selected: Boolean, labelled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val fill by animateColorAsState(if (selected) p.actionPrimary else Color.Transparent, tween(Motion.standard), label = "nav fill")
    val tint by animateColorAsState(if (selected) p.textOnAction else p.textSecondary, tween(Motion.standard), label = "nav tint")
    Row(Modifier.minimumInteractiveComponentSize().heightIn(min = Size.controlLg).clip(CircleShape).background(fill).selectable(selected, role = Role.Tab, onClick = onClick).semantics { contentDescription = label }.padding(horizontal = Space.s11),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(Size.iconLg), tint = tint)
        AnimatedVisibility(selected && labelled, enter = expandHorizontally(tween(Motion.standard)) + fadeIn(tween(Motion.standard)),
            exit = shrinkHorizontally(tween(Motion.standard)) + fadeOut(tween(Motion.quick))) {
            Text(label, Modifier.padding(start = Space.s6, end = Space.s4), style = Type.labelStrong, color = p.textOnAction, maxLines = 1)
        }
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(horizontal = Space.screenInset, vertical = Space.s32),
        style = Type.body, color = LocalPalette.current.textSecondary)
}
