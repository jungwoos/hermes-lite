package com.ssunday.hermeslite.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.sp
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.UiState

/** What ships inside the app, and the licence file in assets/licenses that covers it. */
private val NOTICES = listOf(
    Triple("Pretendard", "SIL Open Font License 1.1 · Kil Hyung-jin", "Pretendard-OFL.txt"),
    Triple("Phosphor Icons", "MIT License · Phosphor Icons", "Phosphor-MIT.txt"),
    Triple("Jetpack Compose, AndroidX", "Apache License 2.0 · The Android Open Source Project", "Apache-2.0.txt"),
    Triple("Kotlin, kotlinx.coroutines, kotlinx.serialization", "Apache License 2.0 · JetBrains", "Apache-2.0.txt"),
    Triple("OkHttp, Okio", "Apache License 2.0 · Square", "Apache-2.0.txt"),
    Triple("Multiplatform Markdown Renderer", "Apache License 2.0 · Mike Penz", "Apache-2.0.txt"),
    Triple("JetBrains Markdown", "Apache License 2.0 · JetBrains", "Apache-2.0.txt"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(ui: UiState, vm: AppViewModel) {
    val p = LocalPalette.current
    val context = LocalContext.current
    // About is a page of its own, reached from the info button; back returns to Settings first.
    var about by rememberSaveable { mutableStateOf(false) }
    var licence by remember { mutableStateOf<Pair<String, String>?>(null) }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    val back = { if (about) about = false else vm.closeSettings() }
    BackHandler(onBack = back)

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(if (about) R.string.about else R.string.settings), style = Type.title) },
            navigationIcon = { IconButton(onClick = back) { Icon(painterResource(R.drawable.ic_caret_left), stringResource(R.string.back)) } },
            actions = { if (!about) IconButton(onClick = { about = true }) { Icon(painterResource(R.drawable.ic_info), stringResource(R.string.about)) } })
    }) { pad ->
        Crossfade(about, Modifier.fillMaxSize().padding(pad), animationSpec = tween(Motion.standard), label = "settings page") { showAbout ->
            // On a wide screen the rows stay in a centred column instead of stretching edge to edge.
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = Size.settingsMax).fillMaxSize().verticalScroll(rememberScrollState())) {
                if (showAbout) {
                    Row2(stringResource(R.string.version), version)
                    Row2(stringResource(R.string.app_name), stringResource(R.string.unofficial))

                    Header(stringResource(R.string.open_source))
                    NOTICES.forEach { (name, terms, file) -> Row2(name, terms) { licence = name to file } }
                } else {
                    Header(stringResource(R.string.server))
                    Row2(stringResource(R.string.address), ui.url)
                    Row2(stringResource(R.string.username), ui.user)
                    Row2(stringResource(R.string.sign_out), null, color = p.statusUrgent, onClick = vm::signOut)

                    Header(stringResource(R.string.chat))
                    Row(Modifier.fillMaxWidth().padding(horizontal = Space.screenInset, vertical = Space.s12), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.text_size), Modifier.weight(1f), style = Type.body)
                        // Three sizes, picked in place; the chat follows at once.
                        Row(Modifier.clip(CircleShape).background(p.surfaceMuted)) {
                            listOf(R.string.size_small, R.string.size_default, R.string.size_big).forEachIndexed { i, label ->
                                val on = ui.chatSize == i
                                Box(Modifier.heightIn(min = Touch.min).clip(CircleShape).background(if (on) p.actionPrimary else Color.Transparent)
                                    .selectable(on, role = Role.RadioButton) { vm.setChatSize(i) }.padding(horizontal = Space.s12), contentAlignment = Alignment.Center) {
                                    Text(stringResource(label), style = Type.labelStrong, color = if (on) p.textOnAction else p.textSecondary)
                                }
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth().padding(horizontal = Space.screenInset, vertical = Space.s12), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.theme), Modifier.weight(1f), style = Type.body)
                        Row(Modifier.clip(CircleShape).background(p.surfaceMuted)) {
                            listOf(ThemeMode.System to R.string.theme_system, ThemeMode.Light to R.string.theme_light, ThemeMode.Dark to R.string.theme_dark).forEach { (mode, label) ->
                                val on = ui.themeMode == mode
                                Box(Modifier.heightIn(min = Touch.min).clip(CircleShape).background(if (on) p.actionPrimary else Color.Transparent)
                                    .selectable(on, role = Role.RadioButton) { vm.setThemeMode(mode) }.padding(horizontal = Space.s12), contentAlignment = Alignment.Center) {
                                    Text(stringResource(label), style = Type.labelStrong, color = if (on) p.textOnAction else p.textSecondary)
                                }
                            }
                        }
                    }

                    Header(stringResource(R.string.notifications))
                    Row2(stringResource(R.string.notification_settings), stringResource(R.string.notification_settings_hint)) {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }
                }
                Spacer(Modifier.height(Space.s24))
            }
            }
        }
    }

    licence?.let { (name, file) ->
        val text = remember(file) { runCatching { context.assets.open("licenses/$file").bufferedReader().use { it.readText() } }.getOrDefault("") }
        AlertDialog(
            onDismissRequest = { licence = null },
            title = { Text(name, style = Type.title) },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState()), style = Type.small, fontFamily = FontFamily.Monospace) },
            confirmButton = { TextButton(onClick = { licence = null }) { Text(stringResource(R.string.close)) } })
    }
}

@Composable
private fun Header(text: String) {
    val p = LocalPalette.current
    HorizontalDivider(Modifier.padding(top = Space.s8), color = p.borderSubtle)
    Text(text, Modifier.padding(start = Space.screenInset, end = Space.screenInset, top = Space.s20, bottom = Space.s4),
        style = Type.labelStrong, color = p.textSecondary)
}

@Composable
private fun Row2(title: String, detail: String?, color: Color = Color.Unspecified, onClick: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = Space.screenInset, vertical = Space.s12)) {
        Text(title, style = Type.body, color = if (color == Color.Unspecified) p.textPrimary else color)
        if (!detail.isNullOrBlank()) Text(detail, Modifier.padding(top = Space.s2), style = Type.label, color = p.textSecondary)
    }
}
