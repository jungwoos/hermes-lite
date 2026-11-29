package com.ssunday.hermeslite.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ssunday.hermeslite.AppViewModel
import com.ssunday.hermeslite.R
import com.ssunday.hermeslite.UiState

val Accent = Color(0xFFE8590C)

private val Light = lightColorScheme(
    primary = Color(0xFF111111), onPrimary = Color.White, secondary = Accent, onSecondary = Color.White,
    background = Color.White, onBackground = Color(0xFF111111), surface = Color.White, onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFF3F3F3), onSurfaceVariant = Color(0xFF6E6E6E),
    surfaceContainer = Color(0xFFF7F7F7), surfaceContainerHigh = Color(0xFFF3F3F3), surfaceContainerHighest = Color(0xFFEDEDED),
    outline = Color(0xFFCFCFCF), outlineVariant = Color(0xFFE8E8E8), error = Color(0xFFC62828))

private val Dark = darkColorScheme(
    primary = Color(0xFFF2F2F2), onPrimary = Color(0xFF111111), secondary = Accent, onSecondary = Color.White,
    background = Color(0xFF0E0E0E), onBackground = Color(0xFFF2F2F2), surface = Color(0xFF0E0E0E), onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1C1C1C), onSurfaceVariant = Color(0xFF9A9A9A),
    surfaceContainer = Color(0xFF161616), surfaceContainerHigh = Color(0xFF1C1C1C), surfaceContainerHighest = Color(0xFF242424),
    outline = Color(0xFF3A3A3A), outlineVariant = Color(0xFF262626), error = Color(0xFFEF9A9A))

@Composable
fun App(vm: AppViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                !ui.connected -> ConnectScreen(ui, vm::connect)
                ui.open -> ChatScreen(ui, vm)
                else -> HomeScreen(ui, vm)
            }
        }
    }
}

@Composable
private fun ConnectScreen(ui: UiState, onConnect: (String, String, String) -> Unit) {
    var address by rememberSaveable { mutableStateOf(ui.url) }
    var user by rememberSaveable { mutableStateOf(ui.user) }
    var pass by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(40.dp))
        val shape = RoundedCornerShape(14.dp)
        OutlinedTextField(
            address, { address = it }, Modifier.fillMaxWidth(), singleLine = true, shape = shape,
            label = { Text(stringResource(R.string.address)) }, placeholder = { Text(stringResource(R.string.address_hint)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            user, { user = it }, Modifier.fillMaxWidth(), singleLine = true, shape = shape,
            label = { Text(stringResource(R.string.username)) }, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            pass, { pass = it }, Modifier.fillMaxWidth(), singleLine = true, shape = shape,
            label = { Text(stringResource(R.string.password)) }, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        ui.error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { onConnect(address, user, pass) }, Modifier.fillMaxWidth().height(52.dp), shape = shape,
            enabled = !ui.busy && address.isNotBlank() && user.isNotBlank() && pass.isNotEmpty(),
        ) {
            if (ui.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            else Text(stringResource(R.string.connect), style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.unofficial), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
