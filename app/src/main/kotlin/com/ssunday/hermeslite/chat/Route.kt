package com.ssunday.hermeslite.chat

import com.ssunday.hermeslite.net.Frame
import com.ssunday.hermeslite.net.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** What to do with one gateway frame. */
sealed interface Route {
    /** The frame belongs to the open chat: fold it into the transcript. */
    data object Reduce : Route
    /** A request in our session that we cannot answer: tell the server no. */
    data class Refuse(val id: String) : Route
    /** A window-only request the server asked us to decline (declines_not_shown). */
    data class Decline(val id: String) : Route
    /** Not ours (another window may own it), or nothing to do. */
    data object Ignore : Route
}

private val WINDOW_ONLY = setOf("preview.read", "preview.act", "terminal.read", "window.read", "tour")

/** Decides where [frame] goes for the chat open on [sessionId]. Pure. */
fun route(frame: Frame, sessionId: String?, declines: Boolean = false): Route {
    val sid = when (frame) {
        is Frame.Event -> frame.sessionId
        is Frame.ServerRequest -> frame.params["session_id"].str()
        is Frame.Reply -> null
    }
    val mine = sid != null && sid == sessionId
    // Never for sudo/secret/vault: the server would put the error text in the password slot.
    if (declines && frame is Frame.ServerRequest && frame.method in WINDOW_ONLY) return Route.Decline(frame.id)
    if (frame is Frame.ServerRequest && !(mine && frame.method in setOf("approval", "clarify"))) {
        // Only refuse what is ours to answer; another window may own another session's request.
        return if (mine) Route.Refuse(frame.id) else Route.Ignore
    }
    return if (mine) Route.Reduce else Route.Ignore
}

/** Builds the screen state for an attached session: stored rows, the turn in flight, and requests still waiting on the user. */
fun fromSnapshot(snapshot: JsonObject, history: Pair<List<Item>, Boolean>? = null): ChatState {
    val inflight = snapshot["inflight"] as? JsonObject
    val base = history?.first ?: transcript(snapshot["messages"] as? JsonArray ?: JsonArray(emptyList()))
    val running = snapshot["running"].str() == "true"
    // The server writes the user row to the DB on submit (session_workdir.py _persist_submit_user_row), so mid-turn
    // the history's last row is already inflight.user (maybe rewritten to @file refs); don't append it again.
    val userInHistory = running && base.lastOrNull() is UserMsg
    val items = base + listOfNotNull(
        inflight?.get("user").str()?.takeIf { it.isNotBlank() && !userInHistory }?.let { UserMsg(it) },
        inflight?.get("assistant").str()?.takeIf { it.isNotBlank() }?.let(::AssistantMsg))
    var chat = ChatState(items, running = running)
    for (request in (snapshot["open_requests"] as? JsonArray).orEmpty()) {
        val o = request as? JsonObject ?: continue
        chat = chat.reduce(Frame.ServerRequest(o["id"].str() ?: continue, o["method"].str() ?: continue, o["params"] as? JsonObject ?: JsonObject(emptyMap())))
    }
    return chat
}
