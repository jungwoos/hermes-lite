package com.ssunday.hermeslite.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.UiState

/** What the right pane shows when side by side. Settings cover everything; Company needs the plugin's data. */
internal enum class RightPane { Pick, Chat, Settings, Company }

internal fun rightPane(settings: Boolean, tab: Int, hasCompany: Boolean, chatOpen: Boolean): RightPane = when {
    settings -> RightPane.Settings
    tab == 2 && hasCompany -> RightPane.Company
    chatOpen -> RightPane.Chat
    else -> RightPane.Pick
}

private enum class Screen { Restoring, Connect, Home, Chat, Panes, Settings }

@Composable
fun App(vm: AppViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    HermesTheme(ui.themeMode) {
        Surface(Modifier.fillMaxSize(), color = LocalPalette.current.surfaceBase) {
          BoxWithConstraints {
            // From 600 dp up (an unfolded phone, a tablet) the list and the chat sit side by side.
            val wide = maxWidth >= Dim.expandMin
            // The list pane folds to a rail from its menu button; the choice outlives a fold or a rotation.
            var railed by rememberSaveable { mutableStateOf(false) }
            val listWidth by animateDpAsState(if (railed) Size.rail else if (maxWidth >= Size.wideBreakpoint) Size.listWide else Size.listNarrow,
                spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow), label = "list pane")
            val screen = when {
                // Side by side, settings open in the right pane like a chat; folded, they take the screen.
                ui.connected && wide -> Screen.Panes
                ui.connected && ui.settings -> Screen.Settings
                ui.connected && ui.open -> Screen.Chat
                ui.connected -> Screen.Home
                ui.restoring -> Screen.Restoring
                else -> Screen.Connect
            }
            AnimatedContent(screen, label = "screen", transitionSpec = {
                val enter = fadeIn(tween(Motion.standard))
                val exit = fadeOut(tween(Motion.quick))
                when {
                    // A chat or settings slides in over the list and back out the way it came.
                    targetState == Screen.Chat || targetState == Screen.Settings -> (slideInHorizontally(tween(Motion.standard)) { it / 5 } + enter) togetherWith exit
                    initialState == Screen.Chat || initialState == Screen.Settings -> enter togetherWith (slideOutHorizontally(tween(Motion.standard)) { it / 5 } + exit)
                    else -> enter togetherWith exit
                }
            }) { shown ->
                when (shown) {
                    Screen.Restoring -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Wordmark() }
                    Screen.Connect -> ConnectScreen(ui, vm::connect)
                    Screen.Home -> HomeScreen(ui, vm)
                    Screen.Chat -> ChatScreen(ui, vm)
                    Screen.Panes -> Row(Modifier.fillMaxSize()) {
                        HomeScreen(ui, vm, Modifier.width(listWidth), pane = true, collapsed = railed, onToggle = { railed = !railed })
                        Box(Modifier.fillMaxHeight().width(Dim.hairline).background(LocalPalette.current.borderSubtle))
                        // Only the right pane changes: a chat, settings over it, or the invitation to pick one.
                        Crossfade(rightPane(ui.settings, ui.tab, ui.company != null, ui.open), Modifier.weight(1f).fillMaxHeight(),
                            animationSpec = tween(Motion.standard), label = "right pane") { showing ->
                            when (showing) {
                                RightPane.Settings -> SettingsScreen(ui, vm)
                                RightPane.Company -> ui.company?.let {
                                    CompanyScreen(it, ui.companyMessage, vm,
                                        WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + Space.s4,
                                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Space.s16)
                                }
                                RightPane.Chat -> ChatScreen(ui, vm, paneOfTwo = true)
                                else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Wordmark(Type.headline)
                                    Spacer(Modifier.height(Space.s8))
                                    Text(stringResource(R.string.pick_chat), style = Type.body, color = LocalPalette.current.textSecondary)
                                }
                            }
                        }
                    }
                    Screen.Settings -> SettingsScreen(ui, vm)
                }
            }
          }
        }
    }
}

@Composable
private fun ConnectScreen(ui: UiState, onConnect: (String, String, String) -> Unit) {
    val p = LocalPalette.current
    var address by rememberSaveable { mutableStateOf(ui.url) }
    var user by rememberSaveable { mutableStateOf(ui.user) }
    var pass by rememberSaveable { mutableStateOf("") }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
        Modifier.widthIn(max = Size.formMax).fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Space.s24),
        verticalArrangement = Arrangement.Center,
    ) {
        Wordmark()
        Spacer(Modifier.height(Space.s6))
        Text(stringResource(R.string.tagline), style = Type.body, color = p.textSecondary)
        Spacer(Modifier.height(Space.s40))
        val shape = RoundedCornerShape(Radius.md)
        OutlinedTextField(
            address, { address = it }, Modifier.fillMaxWidth(), singleLine = true, shape = shape, textStyle = Type.body,
            label = { Text(stringResource(R.string.address)) }, placeholder = { Text(stringResource(R.string.address_hint)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
        Spacer(Modifier.height(Space.s12))
        OutlinedTextField(
            user, { user = it }, Modifier.fillMaxWidth(), singleLine = true, shape = shape, textStyle = Type.body,
            label = { Text(stringResource(R.string.username)) }, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
        Spacer(Modifier.height(Space.s12))
        OutlinedTextField(
            pass, { pass = it }, Modifier.fillMaxWidth(), singleLine = true, shape = shape, textStyle = Type.body,
            label = { Text(stringResource(R.string.password)) }, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        ui.error?.let {
            Spacer(Modifier.height(Space.s12))
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = p.statusUrgent, style = Type.label)
        }
        Spacer(Modifier.height(Space.s24))
        Button(
            onClick = { onConnect(address, user, pass) }, Modifier.fillMaxWidth().heightIn(min = Size.buttonMin), shape = shape,
            enabled = !ui.busy && address.isNotBlank() && user.isNotBlank() && pass.isNotEmpty(),
        ) {
            if (ui.busy) CircularProgressIndicator(Modifier.size(Size.icon), strokeWidth = Size.stroke, color = p.textOnAction)
            else Text(stringResource(R.string.connect), style = Type.bodyStrong)
        }
        Spacer(Modifier.height(Space.s24))
        Text(stringResource(R.string.unofficial), style = Type.caption, color = p.textSecondary)
    }
    }
}
