package com.ssunday.hermeslite

import android.app.Application
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ssunday.hermeslite.chat.Ask
import com.ssunday.hermeslite.chat.ChatState
import com.ssunday.hermeslite.chat.Notice
import com.ssunday.hermeslite.chat.UserMsg
import com.ssunday.hermeslite.chat.reduce
import com.ssunday.hermeslite.net.Frame
import com.ssunday.hermeslite.net.HermesClient
import com.ssunday.hermeslite.net.HermesException
import com.ssunday.hermeslite.net.str
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class UiState(
    val connected: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val lost: Boolean = false,
    val url: String = "",
    val user: String = "",
    val chat: ChatState = ChatState(),
)

/** Encrypts the saved password with a key that never leaves the Android Keystore. */
private object Vault {
    private const val ALIAS = "hermeslite"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun seal(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }
    fun open(sealed: String): String? = runCatching {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12)) }
        String(cipher.doFinal(bytes, 12, bytes.size - 12))
    }.getOrNull()
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("server", 0)
    private val _ui = MutableStateFlow(UiState(url = prefs.getString("url", "")!!, user = prefs.getString("user", "")!!))
    val ui: StateFlow<UiState> = _ui

    private var client: HermesClient? = null
    private var sessionId: String? = null

    init { reconnect() }

    private fun text(id: Int) = getApplication<Application>().getString(id)
    private fun chat(change: ChatState.() -> ChatState) = _ui.update { it.copy(chat = it.chat.change()) }

    /** Signs in again with the saved password, if there is one. */
    fun reconnect() {
        val pass = prefs.getString("pass", null)?.let(Vault::open) ?: return
        if (_ui.value.url.isNotEmpty()) connect(_ui.value.url, _ui.value.user, pass)
    }

    fun connect(address: String, user: String, pass: String) {
        val url = address.trim().trimEnd('/').let { if ("://" in it) it else "http://$it" }
        _ui.update { it.copy(busy = true, error = null, url = url, user = user) }
        viewModelScope.launch {
            val next = try { HermesClient(url) } catch (_: IllegalArgumentException) {
                _ui.update { it.copy(busy = false, error = text(R.string.err_address)) }; return@launch
            }
            try {
                // Only a Hermes dashboard reports this flag; never send the password to anything else.
                if (next.status()["auth_required"] == null) throw HermesException(-1, "")
                next.signIn(user, pass)
                next.connect()
            } catch (e: Exception) {
                next.close()
                val message = when {
                    e is HermesException && e.code == 401 -> text(R.string.err_sign_in)
                    e is HermesException && e.code == -1 -> text(R.string.err_not_hermes)
                    e is IOException -> text(R.string.err_unreachable)
                    else -> e.message ?: text(R.string.err_unreachable)
                }
                _ui.update { it.copy(busy = false, connected = false, error = message) }
                return@launch
            }
            prefs.edit().putString("url", url).putString("user", user).putString("pass", Vault.seal(pass)).apply()
            client?.close()
            client = next
            // shortcut: a reconnect starts a fresh session instead of resuming and replaying the old one;
            // upgrade with session.resume when sessions land (M2).
            val keepTranscript = _ui.value.lost
            sessionId = null
            _ui.update { it.copy(connected = true, busy = false, lost = false, chat = if (keepTranscript) it.chat.copy(running = false, ask = null) else ChatState()) }
            try {
                for (frame in next.frames) onFrame(next, frame)
            } catch (e: Exception) {
                Log.w("HermesLite", "socket ended", e)
            }
            if (client === next) _ui.update { it.copy(lost = true, chat = it.chat.copy(running = false, ask = null)) }
        }
    }

    private fun onFrame(from: HermesClient, frame: Frame) {
        val sid = when (frame) {
            is Frame.Event -> frame.sessionId
            is Frame.ServerRequest -> frame.params["session_id"].str()
            is Frame.Reply -> null
        }
        val mine = sid != null && sid == sessionId
        if (frame is Frame.ServerRequest && !(mine && frame.method in setOf("approval", "clarify"))) {
            // Only refuse what is ours to answer; another window may own another session's request.
            if (mine) from.refuse(frame.id)
            return
        }
        if (mine) chat { reduce(frame) }
    }

    fun send(message: String) {
        val c = client ?: return
        chat { copy(items = items + UserMsg(message), running = true) }
        viewModelScope.launch {
            try {
                val sid = sessionId ?: (c.call("session.create", buildJsonObject { put("profile", "default") }) as JsonObject)["session_id"].str()!!
                    .also { sessionId = it }
                c.call("prompt.submit", buildJsonObject { put("session_id", sid); put("text", message) })
            } catch (e: Exception) {
                chat { copy(items = items + Notice(e.message ?: text(R.string.err_unreachable)), running = false) }
            }
        }
    }

    fun stop() {
        val c = client ?: return
        val sid = sessionId ?: return
        viewModelScope.launch { runCatching { c.call("session.interrupt", buildJsonObject { put("session_id", sid) }) } }
    }

    /** Answers the open approval or question once and clears its card. */
    fun answer(ask: Ask, result: JsonObject) {
        if (client?.respond(ask.rpcId, result) == true) chat { if (this.ask == ask) copy(ask = null) else this }
    }

    fun newChat() {
        sessionId = null
        _ui.update { it.copy(chat = ChatState()) }
    }

    fun signOut() {
        prefs.edit().remove("pass").apply()
        client?.close()
        client = null
        sessionId = null
        _ui.update { UiState(url = it.url, user = it.user) }
    }

    override fun onCleared() { client?.close() }
}
