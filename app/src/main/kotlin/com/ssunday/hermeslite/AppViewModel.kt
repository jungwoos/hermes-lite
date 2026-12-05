package com.ssunday.hermeslite

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ssunday.hermeslite.chat.ModelChoice
import com.ssunday.hermeslite.chat.ModelOptions
import com.ssunday.hermeslite.chat.modelSwitchValue
import com.ssunday.hermeslite.chat.parseModelOptions
import com.ssunday.hermeslite.chat.Ask
import com.ssunday.hermeslite.chat.AssistantMsg
import com.ssunday.hermeslite.chat.ChatState
import com.ssunday.hermeslite.chat.Item
import com.ssunday.hermeslite.chat.Notice
import com.ssunday.hermeslite.chat.UserMsg
import com.ssunday.hermeslite.chat.Route
import com.ssunday.hermeslite.chat.fromSnapshot
import com.ssunday.hermeslite.chat.reduce
import com.ssunday.hermeslite.chat.route
import com.ssunday.hermeslite.chat.rows
import com.ssunday.hermeslite.chat.transcript
import com.ssunday.hermeslite.net.DetailResult
import com.ssunday.hermeslite.net.FollowUp
import com.ssunday.hermeslite.net.followUp
import com.ssunday.hermeslite.net.CompanyAttention
import com.ssunday.hermeslite.net.CompanyOverview
import com.ssunday.hermeslite.net.CompanyResult
import com.ssunday.hermeslite.net.nextCompany
import com.ssunday.hermeslite.net.Frame
import com.ssunday.hermeslite.net.HermesClient
import com.ssunday.hermeslite.net.HermesException
import com.ssunday.hermeslite.net.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.ssunday.hermeslite.ui.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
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
    /** The last session delete failed; shown above the session list until the next refresh. */
    val deleteError: String? = null,
    val lost: Boolean = false,
    /** Signing in with the saved password at launch; the connect form stays hidden meanwhile. */
    val restoring: Boolean = false,
    val url: String = "",
    val user: String = "",
    val chat: ChatState = ChatState(),
    /** A chat is on screen (otherwise the home list is). */
    val open: Boolean = false,
    /** Title to show until the host names the session: the row's title or the bot's name. */
    val chatName: String? = null,
    val isBot: Boolean = false,
    /** The chat on screen is attached to a live session on the host (so it can be renamed, for one). */
    val attached: Boolean = false,
    /** Which list row the open chat came from ("profile/storedId"), so a two-pane layout can mark it. */
    val openKey: String? = null,
    val settings: Boolean = false,
    /** Chat text size chosen in Settings: 0 small, 1 default, 2 big. */
    val chatSize: Int = 1,
    /** Theme chosen in Settings. */
    val themeMode: ThemeMode = ThemeMode.System,
    /** Older rows of the open chat exist on the host and load when the list is scrolled to its top. */
    /** The home lists are being reloaded (pull to refresh shows it). */
    val refreshing: Boolean = false,
    val hasEarlier: Boolean = false,
    val loadingEarlier: Boolean = false,
    /** 0 Bots, 1 Sessions, 2 Company (only while [company] is set). */
    val tab: Int = 0,
    /** The company plugin's overview; null when the server has none, which hides the Company tab. */
    val company: CompanyOverview? = null,
    /** The last approval's problem, shown above the Company screen until the next one. */
    val companyMessage: String? = null,
    val sessions: List<SessionRow> = emptyList(),
    val bots: List<Bot> = emptyList(),
    /** Files picked or shared in, waiting to go out with the next message. */
    val pending: List<Attachment> = emptyList(),
    /** Text shared in from another app; [draftId] changes each time so the composer takes it once. */
    val draft: String = "",
    val draftId: Int = 0,
    /** Profile the open chat runs under; changeable until a session exists. */
    val profile: String = "default",
    /** The host's model list for [profile]; null when it gave none (the chip hides). */
    val modelOptions: ModelOptions? = null,
    /** Model picked for the next send; null keeps what the host runs. */
    val modelPick: ModelChoice? = null,
)

data class Attachment(val uri: Uri, val name: String, val mime: String)

data class SessionRow(val id: String, val title: String, val preview: String, val startedAt: Double, val profile: String = "default")

/** A Hermes Profile shown as a contact; [chatId] is its one ongoing "Bot Chat", if it has one yet. */
data class Bot(val name: String, val label: String, val description: String, val preview: String, val chatId: String?)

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

class AppViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("server", 0)
    private val _ui = MutableStateFlow(UiState(url = prefs.getString("url", "")!!, user = prefs.getString("user", "")!!,
        chatSize = prefs.getInt("chat_size", 1).coerceIn(0, 2),
        themeMode = ThemeMode.fromKey(prefs.getString("theme_mode", null))))
    val ui: StateFlow<UiState> = _ui

    private var client: HermesClient? = null
    private var profile = DEFAULT_PROFILE
    /** The model pick already set on the open session, so a send does not repeat it. */
    private var appliedModel: ModelChoice? = null
    /** Runtime id of the session on screen; null until it is created or attached. */
    private var sessionId: String? = null
    /** Stored id of that session: what to resume after the socket drops and comes back. */
    private var storedId: String? = null
    /**
     * The rows last seen in each chat, so reopening one paints at once while the host's copy loads behind it.
     * shortcut: kept in memory only and the host still sends the whole transcript on every open;
     * upgrade to session.resume with omit_messages plus the paged /api/sessions/{id}/messages route.
     */
    private val seen = object : LinkedHashMap<String, ChatState>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ChatState>?) = size > 20
    }
    private var seenKey: String? = null
    /** Paging through the open chat's stored rows: where they come from, how far back we are, and which we hold. */
    private var historyId: String? = null
    private var historyOffset = 0
    private val historyIds = HashSet<Long>()
    /** Bumped on every open/close so a slow attach can't land on a chat the user already left. */
    private var opened = 0

    /** Something was shared in before sign-in finished; a chat opens for it once connected. */
    private var sharedWhileAway = false

    /** Whether the activity is on screen; a turn that ends unseen is announced with a notification. */
    var visible = false
        set(value) {
            field = value
            if (!value) retryJob?.cancel()
            else if (_ui.value.lost && !_ui.value.busy) scheduleRetry()
        }

    private var retryJob: Job? = null
    private var attempts = 0

    /** One backoff retry while the app is visible and the connection is lost; never two at once. */
    private fun scheduleRetry() {
        if (!visible || attempts >= MAX_RETRIES || retryJob?.isActive == true) return
        val wait = retryDelay(attempts)
        retryJob = viewModelScope.launch {
            delay(wait)
            attempts++
            if (visible && _ui.value.connected && !_ui.value.busy) reconnect(auto = true)
        }
    }

    init {
        reconnect()
        viewModelScope.launch {
            var wasRunning = false
            var wasAsking = false
            _ui.collect { s ->
                val running = s.chat.running
                if (running != wasRunning) {
                    wasRunning = running
                    Notifier.turn(app, running)
                    if (!running && !visible && !s.lost) Notifier.done(app, s.chat.title ?: s.chatName ?: text(R.string.app_name),
                        (s.chat.items.lastOrNull() as? AssistantMsg)?.text?.take(240) ?: text(R.string.notif_done))
                }
                val asking = s.chat.ask != null
                if (asking && !wasAsking && !visible) Notifier.done(app, s.chat.title ?: s.chatName ?: text(R.string.app_name), text(R.string.notif_ask))
                wasAsking = asking
            }
        }
    }

    private fun text(id: Int) = getApplication<Application>().getString(id)
    private fun say(n: NoticeText) = n.raw ?: if (n.arg != null) getApplication<Application>().getString(n.id, n.arg) else text(n.id)
    private fun chat(change: ChatState.() -> ChatState) = _ui.update { it.copy(chat = it.chat.change()) }
    /** [mine] is the opened generation the failing call started under; a late failure from another chat is dropped. */
    private fun fail(e: Exception, mine: Int = opened) {
        if (!sameChat(mine, opened)) return
        chat { copy(items = items + Notice(say(noticeFor(e))), running = false) }
    }

    /** Signs in again with the saved password, if there is one. */
    fun reconnect(auto: Boolean = false) {
        if (!auto) { attempts = 0; retryJob?.cancel() }
        val pass = prefs.getString("pass", null)?.let(Vault::open) ?: return
        if (_ui.value.url.isEmpty()) return
        if (!_ui.value.connected) _ui.update { it.copy(restoring = true) }
        connect(_ui.value.url, _ui.value.user, pass)
    }

    fun connect(address: String, user: String, pass: String) {
        val url = address.trim().trimEnd('/').let { if ("://" in it) it else "http://$it" }
        _ui.update { it.copy(busy = true, error = null, url = url, user = user) }
        viewModelScope.launch {
            val next = try { HermesClient(url) } catch (_: IllegalArgumentException) {
                _ui.update { it.copy(busy = false, restoring = false, error = text(R.string.err_address)) }; return@launch
            }
            try {
                // Only a Hermes dashboard reports this flag; never send the password to anything else.
                if (next.status()["auth_required"] == null) throw HermesException(-1, "")
                next.signIn(user, pass)
                next.connect()
            } catch (e: Exception) {
                next.close()
                val fatal = isFatal(e)
                val message = when {
                    e is HermesException && e.code == 401 -> text(R.string.err_sign_in)
                    e is HermesException && e.code == -1 -> text(R.string.err_not_hermes)
                    else -> text(R.string.err_unreachable)
                }
                // A reconnect that cannot reach the host yet keeps the screen and retries; only a refusal signs out.
                _ui.update { it.copy(busy = false, connected = it.connected && !fatal, lost = it.lost || (it.connected && !fatal), restoring = false, error = message) }
                if (fatal) retryJob?.cancel() else if (_ui.value.connected) scheduleRetry()
                return@launch
            }
            prefs.edit().putString("url", url).putString("user", user).putString("pass", Vault.seal(pass)).apply()
            client?.close()
            client = next
            sessionId = null
            val resumeId = storedId?.takeIf { _ui.value.open }
            attempts = 0
            _ui.update { it.copy(connected = true, busy = false, lost = false, restoring = false, attached = false, chat = it.chat.copy(running = false, ask = null)) }
            refresh()
            // After the process was killed nothing is open; bring back the chat that was.
            chatToRestore(saved[SAVED_CHAT], _ui.value.open)?.let { r ->
                open(r.profile, r.name, r.isBot, key = r.profile + "/" + r.storedId) { attachStored(it, r.storedId, r.profile) }
            }
            // The chat that was open when the socket dropped picks up where the host now is.
            val resumed = opened
            if (resumeId != null) launch {
                // attachStored writes the history position, so check before it and again before land(): another chat may have opened meanwhile.
                if (!sameChat(resumed, opened)) return@launch
                runCatching { val (snapshot, history) = attachStored(next, resumeId, profile); if (sameChat(resumed, opened)) land(snapshot, history) }.onFailure { Log.w("HermesLite", "resume after reconnect", it) }
            }
            if (sharedWhileAway) { sharedWhileAway = false; if (!_ui.value.open) newChat() }
            try {
                for (frame in next.frames) onFrame(next, frame)
            } catch (e: Exception) {
                Log.w("HermesLite", "socket ended", e)
            }
            if (client === next) {
                _ui.update { it.copy(lost = true, chat = it.chat.copy(running = false, ask = null)) }
                scheduleRetry()
            }
        }
    }

    private fun onFrame(from: HermesClient, frame: Frame) {
        when (val r = route(frame, sessionId, from.declines)) {
            is Route.Reduce -> chat { reduce(frame) }
            is Route.Refuse -> from.refuse(r.id)
            is Route.Decline -> from.decline(r.id)
            Route.Ignore -> {}
        }
    }

    /** Reloads the home lists: every profile as a bot, and the recent sessions of all of them, newest first. */
    fun refresh(keepDeleteError: Boolean = false) {
        val c = client ?: return
        _ui.update { it.copy(refreshing = true, deleteError = if (keepDeleteError) it.deleteError else null) }
        viewModelScope.launch {
            val bots = runCatching {
                val rows = (c.call("profiles.list", buildJsonObject { put("include_sessions", true) }) as JsonObject)["profiles"] as? JsonArray
                rows.orEmpty().mapNotNull { (it as? JsonObject)?.let { o ->
                    val name = o["name"].str() ?: return@let null
                    val botChat = o["canonical_session"] as? JsonObject
                    Bot(name, o["display_name"].str()?.takeIf { it.isNotBlank() } ?: name, o["description"].str().orEmpty(),
                        botChat?.get("preview").str().orEmpty(), botChat?.get("resolved_id").str() ?: botChat?.get("id").str())
                } }
            }.onFailure { Log.w("HermesLite", "profiles.list", it) }.getOrNull()
            if (bots != null) _ui.update { it.copy(bots = bots) }
            // shortcut: one session.list per profile, the newest 100 of each before scheduled runs are dropped
            // (a busy cron can still crowd out older chats), searched on the device;
            // upgrade to the paged /api/sessions route and its search when lists outgrow this.
            val profiles = bots?.map { it.name }?.ifEmpty { null } ?: listOf(DEFAULT_PROFILE)
            val sessions = profiles.map { profile ->
                async {
                    runCatching {
                        val rows = (c.call("session.list", buildJsonObject { put("profile", profile); put("limit", 100) }) as JsonObject)["sessions"] as? JsonArray
                        rows.orEmpty().mapNotNull { (it as? JsonObject)?.let { o ->
                            // Scheduled and machine-made sessions are not conversations to pick up.
                            if (o["source"].str() in setOf("cron", "kanban", "oneshot", "subagent", "tool")) return@let null
                            SessionRow(o["resolved_id"].str() ?: o["id"].str() ?: return@let null, o["title"].str().orEmpty(),
                                o["preview"].str().orEmpty(), (o["started_at"] as? JsonPrimitive)?.doubleOrNull ?: 0.0, profile)
                        } }
                    }.onFailure { Log.w("HermesLite", "session.list $profile", it) }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().sortedByDescending { it.startedAt }
            _ui.update { it.copy(sessions = sessions, refreshing = false) }
        }
        loadCompany()
    }

    /** Reads the company overview; anything but a good answer hides the tab. */
    fun loadCompany() {
        val c = client ?: return
        viewModelScope.launch {
            val result = c.companyOverview()
            if (c !== client) return@launch
            _ui.update { it.copy(company = nextCompany(it.company, result)) }
        }
    }

    /** Loads one item's explanation; an expired session starts a re-login and shows as an error with retry. */
    suspend fun companyDetail(item: CompanyAttention): DetailResult {
        val c = client ?: return DetailResult.Unavailable
        return c.companyDetail(item.project, item.text).also { if (it is DetailResult.SessionExpired) reconnect() }
    }

    /** Sends the user's answer to one waiting item, then reloads; problems show as [UiState.companyMessage]. */
    fun companyApprove(item: CompanyAttention, note: String) {
        val c = client ?: return
        val kind = item.action ?: return
        viewModelScope.launch {
            val problem = try {
                when (followUp(c.companyApprove(item.project, item.text, kind, note.trim()))) {
                    FollowUp.Reload -> null
                    FollowUp.AlreadyHandled -> text(R.string.already_handled)
                    FollowUp.SignIn -> text(R.string.company_signing_in).also { reconnect() }
                }
            } catch (e: HermesException) { getApplication<Application>().getString(R.string.company_failed_code, e.code)
            } catch (_: IOException) { text(R.string.company_failed) }
            _ui.update { it.copy(companyMessage = problem) }
            if (problem == null || problem == text(R.string.already_handled)) loadCompany()
        }
    }

    fun setChatSize(size: Int) {
        prefs.edit().putInt("chat_size", size).apply()
        _ui.update { it.copy(chatSize = size) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.key).apply()
        _ui.update { it.copy(themeMode = mode) }
    }

    fun openSettings() = _ui.update { it.copy(settings = true) }
    fun closeSettings() = _ui.update { it.copy(settings = false) }

    fun setTab(tab: Int) = _ui.update { it.copy(tab = tab) }

    fun newChat() = open(DEFAULT_PROFILE, null, isBot = false, attach = null)

    fun openSession(row: SessionRow) = open(row.profile, row.title.ifBlank { row.preview }, isBot = false, key = row.profile + "/" + row.id) { attachStored(it, row.id, row.profile) }

    /** From a bot's chat: a fresh, ordinary session with the same profile. It is created on the first message. */
    fun newSessionWithBot() = open(profile, _ui.value.chatName, isBot = false, attach = null)

    fun openBot(bot: Bot) = open(bot.name, bot.label, isBot = true, key = bot.chatId?.let { bot.name + "/" + it }) { c ->
        bot.chatId?.let { attachStored(c, it, bot.name) } ?: ((c.call("session.create", buildJsonObject {
            // The title is how Hermes Desktop and Hermex find a profile's one Bot Chat.
            put("profile", bot.name); put("title", "Bot Chat"); put("hidden", true)
            put("follow_profile_config", true); put("source", "gui")
        }) as JsonObject) to null)
    }

    private suspend fun resume(c: HermesClient, storedId: String, profile: String) = c.call("session.resume", buildJsonObject {
        // The rows come in pages over REST instead, newest first, so a long chat opens as fast as a short one.
        put("session_id", storedId); put("profile", profile); put("omit_messages", true); put("source", "gui")
    }) as JsonObject

    /** Reads one page of the open chat's history, dropping rows already held (new turns shift the offsets). */
    private suspend fun page(c: HermesClient, storedId: String, profile: String, offset: Int): Pair<List<Item>, Boolean> {
        val all = (c.messages(storedId, profile, offset, PAGE)["messages"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val fresh = all.filter { row -> (row["id"] as? JsonPrimitive)?.longOrNull?.let(historyIds::add) ?: true }
        return rows(fresh) to (all.size >= PAGE)
    }

    /** Attaches to a stored session and reads its newest page side by side. */
    private suspend fun attachStored(c: HermesClient, storedId: String, profile: String): Pair<JsonObject, Pair<List<Item>, Boolean>?> = coroutineScope {
        historyId = storedId
        historyOffset = 0
        historyIds.clear()
        val first = async { runCatching { page(c, storedId, profile, 0) }.onFailure { Log.w("HermesLite", "history page", it) }.getOrNull() }
        resume(c, storedId, profile) to first.await()
    }

    /** Scrolled to the top of what is loaded: fetch the page before it. */
    fun loadEarlier() {
        val c = client ?: return
        val id = historyId ?: return
        val now = _ui.value
        if (!now.hasEarlier || now.loadingEarlier || now.busy) return
        val mine = opened
        _ui.update { it.copy(loadingEarlier = true) }
        viewModelScope.launch {
            val older = runCatching { page(c, id, profile, historyOffset + PAGE) }.onFailure { Log.w("HermesLite", "history page", it) }.getOrNull()
            if (mine != opened) return@launch
            if (older == null) { _ui.update { it.copy(loadingEarlier = false, hasEarlier = false) }; return@launch }
            historyOffset += PAGE
            _ui.update { it.copy(loadingEarlier = false, hasEarlier = older.second,
                chat = it.chat.copy(items = older.first + it.chat.items, prepended = it.chat.prepended + older.first.size)) }
        }
    }

    /** Puts an attached session on screen: its stored rows, the turn in flight, and any request still waiting on the user. */
    private fun land(snapshot: JsonObject, history: Pair<List<Item>, Boolean>? = null) {
        sessionId = snapshot["session_id"].str()
        storedId = snapshot["stored_session_id"].str() ?: storedId
        if (seenKey == null) seenKey = storedId?.let { "$profile/$it" }
        // Survives process death; the id and name only, so a restart can open the same chat again.
        storedId?.let { saved[SAVED_CHAT] = SavedChat(profile, it, _ui.value.chatName, _ui.value.isBot).encode() }
        val chat = fromSnapshot(snapshot, history)
        _ui.update { it.copy(busy = false, attached = true, openKey = seenKey ?: it.openKey, hasEarlier = history?.second == true, loadingEarlier = false, chat = chat.copy(title = it.chat.title)) }
    }

    private fun open(profile: String, name: String?, isBot: Boolean, key: String? = null,
                     attach: (suspend (HermesClient) -> Pair<JsonObject, Pair<List<Item>, Boolean>?>)?) {
        val c = client ?: return
        val mine = ++opened
        this.profile = profile
        sessionId = null
        storedId = null
        appliedModel = null
        seenKey = key
        historyId = null
        historyOffset = 0
        historyIds.clear()
        val cached = key?.let { seen[it] }
        // Picking a chat leaves settings, which may be showing in the same pane.
        _ui.update { it.copy(open = true, settings = false, profile = profile, modelOptions = null, modelPick = null, openKey = key, chatName = name, isBot = isBot, attached = false, busy = attach != null && cached == null, hasEarlier = false, loadingEarlier = false,
            chat = cached?.copy(running = false, ask = null) ?: ChatState()) }
        loadModelOptions(c, mine)
        if (attach == null) return
        viewModelScope.launch {
            try {
                val (snapshot, history) = attach(c)
                if (mine != opened) return@launch
                land(snapshot, history)
            } catch (e: Exception) {
                if (mine != opened) return@launch
                _ui.update { it.copy(busy = false) }
                fail(e)
            }
        }
    }

    /** Asks the host for its model list under [profile]; any failure just leaves the chip hidden. */
    private fun loadModelOptions(c: HermesClient, mine: Int) {
        val forProfile = profile
        viewModelScope.launch {
            val options = runCatching {
                parseModelOptions(c.call("model.options", buildJsonObject { put("profile", forProfile) }) as JsonObject)
            }.onFailure { Log.w("HermesLite", "model.options", it) }.getOrNull()?.takeIf { it.choices.isNotEmpty() }
            if (mine == opened && forProfile == profile) _ui.update { it.copy(modelOptions = options) }
        }
    }

    fun pickModel(choice: ModelChoice) = _ui.update { it.copy(modelPick = choice) }

    /** Moves a chat that has no session yet to another Profile; its model pick is dropped with it. */
    fun pickProfile(name: String) {
        val c = client ?: return
        if (sessionId != null || storedId != null || name == profile) return
        profile = name
        appliedModel = null
        _ui.update { it.copy(profile = name, modelOptions = null, modelPick = null) }
        loadModelOptions(c, opened)
    }

    fun closeChat() {
        opened++
        (seenKey ?: storedId?.let { "$profile/$it" })?.let { key -> if (_ui.value.chat.items.isNotEmpty()) seen[key] = _ui.value.chat }
        seenKey = null
        sessionId = null
        storedId = null
        saved.remove<String>(SAVED_CHAT)
        // The rows stay while the screen slides away; open() clears them. The turn itself goes on at the host.
        _ui.update { it.copy(open = false, openKey = null, busy = false, attached = false, chat = it.chat.copy(running = false, ask = null)) }
        refresh()
    }

    /** Queues picked or shared files for the next message, with the names and types the provider reports. */
    fun attach(uris: List<Uri>) {
        val resolver = getApplication<Application>().contentResolver
        val added = uris.map { uri ->
            val name = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment ?: "file"
            Attachment(uri, name, resolver.getType(uri) ?: "application/octet-stream")
        }
        _ui.update { it.copy(pending = (it.pending + added).distinctBy { a -> a.uri }.take(10)) }
    }

    fun detach(attachment: Attachment) = _ui.update { it.copy(pending = it.pending - attachment) }

    /** Something shared from another app: it lands in a chat's composer, never sent on its own. */
    fun share(text: String?, uris: List<Uri>) {
        attach(uris)
        if (!text.isNullOrBlank()) _ui.update { it.copy(draft = text, draftId = it.draftId + 1) }
        if (_ui.value.connected && !_ui.value.open) newChat() else if (!_ui.value.connected) sharedWhileAway = true
    }

    /** A photo as base64 JPEG, upright and at most 1568 px on its long side: what a model reads, in one small frame. */
    private fun imageBase64(a: Attachment): String {
        val resolver = getApplication<Application>().contentResolver
        fun <T> read(block: (java.io.InputStream) -> T): T =
            (resolver.openInputStream(a.uri) ?: throw UserFacingException(getApplication<Application>().getString(R.string.err_unreadable, a.name))).use(block)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2 * MAX_IMAGE_SIDE) sample *= 2
        var bitmap = read { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: throw UserFacingException(getApplication<Application>().getString(R.string.err_unreadable, a.name))
        val turn = when (read { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
        }
        val scale = minOf(1f, MAX_IMAGE_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height))
        if (turn != 0f || scale < 1f) bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height,
            Matrix().apply { postScale(scale, scale); postRotate(turn) }, true)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun fileDataUrl(a: Attachment): String {
        val app = getApplication<Application>()
        val bytes = (app.contentResolver.openInputStream(a.uri) ?: throw UserFacingException(app.getString(R.string.err_unreadable, a.name))).use {
            // shortcut: a file rides in one socket frame, so it is capped; upgrade to the multipart
            // /api/chat/file-upload route when people need bigger files.
            val head = it.readUpTo(MAX_FILE_BYTES + 1)
            if (head.size > MAX_FILE_BYTES) throw UserFacingException(app.getString(R.string.err_too_large, a.name))
            head
        }
        return "data:${a.mime};base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun send(message: String) {
        val c = client ?: return
        val files = _ui.value.pending
        val mine = opened
        _ui.update { it.copy(pending = emptyList(), chat = it.chat.copy(items = it.chat.items + UserMsg(message, files.map { f -> f.name }), running = true)) }
        viewModelScope.launch {
            try {
                val sid = sessionId ?: (c.call("session.create", buildJsonObject { put("profile", profile); put("source", "gui") }) as JsonObject).let {
                    // Another chat may be open by now: its ids are not ours to overwrite.
                    if (sameChat(mine, opened)) storedId = it["stored_session_id"].str()
                    it["session_id"].str()!!.also { id -> if (sameChat(mine, opened)) sessionId = id }
                }
                if (sameChat(mine, opened)) _ui.update { it.copy(attached = true) }
                // Images queue on the session for the next turn; other files come back as an @file: ref for the prompt.
                val refs = files.mapNotNull { f ->
                    if (f.mime.startsWith("image/")) {
                        val data = withContext(Dispatchers.IO) { imageBase64(f) }
                        c.call("image.attach_bytes", buildJsonObject { put("session_id", sid); put("content_base64", data); put("filename", f.name) })
                        null
                    } else {
                        val data = withContext(Dispatchers.IO) { fileDataUrl(f) }
                        (c.call("file.attach", buildJsonObject { put("session_id", sid); put("name", f.name); put("data_url", data) }) as JsonObject)["ref_text"].str()
                    }
                }
                // Same call the dashboard's /model makes; a refusal keeps the model the host runs.
                _ui.value.modelPick?.takeIf { it != appliedModel }?.let { pick ->
                    runCatching { c.call("config.set", buildJsonObject { put("session_id", sid); put("key", "model"); put("value", modelSwitchValue(pick)); put("profile", profile) }) }
                        .onSuccess { if (sameChat(mine, opened)) appliedModel = pick }.onFailure { Log.w("HermesLite", "config.set model", it) }
                }
                c.call("prompt.submit", buildJsonObject { put("session_id", sid); put("text", (refs + message).filter { it.isNotBlank() }.joinToString("\n")) })
            } catch (e: Exception) {
                fail(e, mine)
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

    fun rename(title: String) {
        val c = client ?: return
        val sid = sessionId ?: return
        val mine = opened
        viewModelScope.launch {
            try {
                c.call("session.title", buildJsonObject { put("session_id", sid); put("title", title) })
                if (sameChat(mine, opened)) chat { copy(title = title) }
            } catch (e: Exception) { fail(e, mine) }
        }
    }

    fun delete(row: SessionRow) {
        val c = client ?: return
        _ui.update { it.copy(deleteError = null) }
        viewModelScope.launch {
            runCatching { c.call("session.delete", buildJsonObject { put("session_id", row.id); put("profile", row.profile) }) }
                .onFailure { Log.w("HermesLite", "session.delete", it); _ui.update { s -> s.copy(deleteError = text(R.string.err_delete)) } }
            refresh(keepDeleteError = true)
        }
    }

    fun signOut() {
        saved.remove<String>(SAVED_CHAT)
        seen.clear()
        prefs.edit().remove("pass").apply()
        client?.close()
        client = null
        sessionId = null
        opened++
        _ui.update { UiState(url = it.url, user = it.user, chatSize = it.chatSize, themeMode = it.themeMode) }
    }

    override fun onCleared() { client?.close() }

    private companion object {
        const val SAVED_CHAT = "open_chat"
        const val DEFAULT_PROFILE = "default"
        const val PAGE = 100
        const val MAX_IMAGE_SIDE = 1568
        const val MAX_FILE_BYTES = 8 * 1024 * 1024
    }
}

/** True when an async reply still belongs to the chat that is open: same opened generation. */
internal fun sameChat(mine: Int, current: Int) = mine == current
