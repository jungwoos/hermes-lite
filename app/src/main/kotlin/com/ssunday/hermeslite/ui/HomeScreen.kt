package com.ssunday.hermeslite.ui

import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.SessionRow
import com.ssunday.hermeslite.UiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(ui: UiState, vm: AppViewModel) {
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<SessionRow?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold) },
                actions = {
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.refresh)) }, onClick = { menu = false; vm.refresh() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.sign_out)) }, onClick = { menu = false; vm.signOut() })
                    }
                })
        },
        floatingActionButton = {
            if (ui.tab == 1) FloatingActionButton(onClick = vm::newChat, shape = CircleShape, containerColor = colors.primary, contentColor = colors.onPrimary) {
                Icon(Icons.Default.Add, stringResource(R.string.new_chat))
            }
        },
        bottomBar = {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp, top = 8.dp), contentAlignment = Alignment.Center) {
                Row(Modifier.clip(CircleShape).background(colors.surfaceVariant).padding(4.dp)) {
                    listOf(R.string.bots, R.string.sessions).forEachIndexed { i, label ->
                        val on = ui.tab == i
                        Text(stringResource(label),
                            Modifier.clip(CircleShape).background(if (on) colors.primary else colors.surfaceVariant)
                                .clickable { vm.setTab(i) }.padding(horizontal = 22.dp, vertical = 10.dp),
                            color = if (on) colors.onPrimary else colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (ui.lost) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lost), Modifier.weight(1f), color = colors.error, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::reconnect, enabled = !ui.busy) { Text(stringResource(R.string.reconnect)) }
            }
            if (ui.tab == 1) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(24.dp))
                    .background(colors.surfaceVariant).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text(stringResource(R.string.search), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                        BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary))
                    }
                }
                val rows = ui.sessions.filter { query.isBlank() || it.title.contains(query, true) || it.preview.contains(query, true) }
                if (rows.isEmpty()) Empty(stringResource(R.string.no_sessions))
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(rows, key = { it.id }) { row ->
                        Column(Modifier.fillMaxWidth().combinedClickable(onClick = { vm.openSession(row) }, onLongClick = { deleting = row })
                            .padding(horizontal = 20.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(row.title.ifBlank { row.preview.ifBlank { stringResource(R.string.untitled) } }, Modifier.weight(1f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.width(12.dp))
                                Text(DateUtils.getRelativeTimeSpanString((row.startedAt * 1000).toLong(), System.currentTimeMillis(),
                                    DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            if (row.title.isNotBlank() && row.preview.isNotBlank()) Text(row.preview, Modifier.padding(top = 2.dp), maxLines = 1,
                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            } else {
                if (ui.bots.isEmpty()) Empty(stringResource(R.string.no_bots))
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(ui.bots, key = { it.name }) { bot ->
                        Row(Modifier.fillMaxWidth().clickable { vm.openBot(bot) }.padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
                                Text(bot.label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(bot.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                val sub = bot.preview.ifBlank { bot.description }
                                if (sub.isNotBlank()) Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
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
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(row.title.ifBlank { row.preview }) },
            confirmButton = { TextButton(onClick = { deleting = null; vm.delete(row) }) { Text(stringResource(R.string.delete), color = colors.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 32.dp),
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
