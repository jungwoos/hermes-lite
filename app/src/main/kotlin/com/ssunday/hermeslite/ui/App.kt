package com.ssunday.hermeslite.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.UiState

private enum class Screen { Restoring, Connect, Home, Chat, Settings }

@Composable
fun App(vm: AppViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    HermesTheme {
        Surface(Modifier.fillMaxSize(), color = LocalPalette.current.surfaceBase) {
            val screen = when {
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
                    Screen.Settings -> SettingsScreen(ui, vm)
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
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Space.s24),
        verticalArrangement = Arrangement.Center,
    ) {
        Wordmark()
        Spacer(Modifier.height(Space.s6))
        Text(stringResource(R.string.tagline), style = Type.body, color = p.textSecondary)
        Spacer(Modifier.height(40.dp))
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
            Text(it, color = p.statusUrgent, style = Type.label)
        }
        Spacer(Modifier.height(Space.s24))
        Button(
            onClick = { onConnect(address, user, pass) }, Modifier.fillMaxWidth().height(52.dp), shape = shape,
            enabled = !ui.busy && address.isNotBlank() && user.isNotBlank() && pass.isNotEmpty(),
        ) {
            if (ui.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = p.textOnAction)
            else Text(stringResource(R.string.connect), style = Type.bodyStrong)
        }
        Spacer(Modifier.height(Space.s24))
        Text(stringResource(R.string.unofficial), style = Type.caption, color = p.textSecondary)
    }
}
