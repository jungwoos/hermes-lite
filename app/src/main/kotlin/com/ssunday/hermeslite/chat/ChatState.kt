package com.ssunday.hermeslite.chat

import com.ssunday.hermeslite.net.Frame
import com.ssunday.hermeslite.net.str
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

sealed interface Item
data class UserMsg(val text: String, val attachments: List<String> = emptyList()) : Item
data class AssistantMsg(val text: String) : Item
data class Thinking(val text: String) : Item
data class ToolCall(val id: String, val name: String, val detail: String, val done: Boolean = false) : Item
data class Notice(val text: String) : Item
data object Stopped : Item

/** Something the agent is blocked on until the user answers. [rpcId] is the server request to answer. */
sealed interface Ask { val rpcId: String }
data class Approval(override val rpcId: String, val command: String, val description: String, val choices: List<String>) : Ask
data class Question(val qid: String, val text: String, val choices: List<String>)
data class Clarify(override val rpcId: String, val questions: List<Question>) : Ask

data class ChatState(
    val items: List<Item> = emptyList(),
    val running: Boolean = false,
    val ask: Ask? = null,
    val title: String? = null,
    /** How many rows were added in front by "load earlier"; keeps list keys stable across those inserts. */
    val prepended: Int = 0,
)

private val DEFAULT_CHOICES = listOf("once", "session", "always", "deny")

private fun JsonObject.strings(key: String) = (this[key] as? JsonArray)?.mapNotNull { it.str() }.orEmpty()

private fun ChatState.add(item: Item) = copy(items = items + item)

/** Turns a stored session's messages (from `session.resume`) into transcript rows. */
fun transcript(messages: JsonArray): List<Item> = messages.flatMap { m ->
    val o = m as? JsonObject ?: return@flatMap emptyList()
    val text = o["text"].str().orEmpty()
    if (o["display_kind"].str() == "hidden") return@flatMap emptyList()
    when (o["role"].str()) {
        "user" -> if (text.isBlank() || text.startsWith("[System:")) emptyList() else listOf(UserMsg(text))
        "assistant" -> listOfNotNull(
            o["reasoning"].str()?.takeIf { it.isNotBlank() }?.let(::Thinking), text.takeIf { it.isNotBlank() }?.let(::AssistantMsg))
        "tool" -> listOf(ToolCall(o["tool_call_id"].str().orEmpty(), o["name"].str() ?: "tool", o["context"].str().orEmpty(), done = true))
        else -> emptyList()
    }
}

/**
 * Turns one page of stored rows (`GET /api/sessions/{id}/messages`) into transcript rows.
 * A tool call shows from the assistant row that made it, so the separate `tool` result rows are skipped.
 */
fun rows(messages: List<JsonObject>): List<Item> = messages.flatMap { o ->
    if (o["display_kind"].str() == "hidden" || o["_compressed_summary"].str() == "true") return@flatMap emptyList()
    val text = o["display_content"].str() ?: o["content"].str().orEmpty()
    when (o["role"].str()) {
        "user" -> if (text.isBlank() || text.startsWith("[System:")) emptyList() else listOf(UserMsg(text))
        "assistant" -> {
            val calls = when (val raw = o["tool_calls"]) {
                is JsonArray -> raw
                // Older rows keep the calls as a JSON string.
                else -> raw.str()?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() }
            }.orEmpty().mapNotNull { call ->
                val c = call as? JsonObject ?: return@mapNotNull null
                val fn = c["function"] as? JsonObject
                ToolCall(c["id"].str().orEmpty(), fn?.get("name").str() ?: c["name"].str() ?: "tool",
                    (fn?.get("arguments").str() ?: "").replace(Regex("\\s+"), " ").take(120), done = true)
            }
            listOfNotNull(o["reasoning"].str()?.takeIf { it.isNotBlank() }?.let(::Thinking), text.takeIf { it.isNotBlank() }?.let(::AssistantMsg)) + calls
        }
        else -> emptyList()
    }
}

/** Folds one gateway frame into the transcript. Pure, so the whole turn logic is unit-tested. */
fun ChatState.reduce(frame: Frame): ChatState = when (frame) {
    is Frame.Reply -> this
    is Frame.ServerRequest -> when (frame.method) {
        "approval" -> copy(ask = Approval(
            frame.id, frame.params["command"].str().orEmpty(), frame.params["description"].str().orEmpty(),
            frame.params.strings("choices").ifEmpty { DEFAULT_CHOICES }))
        "clarify" -> copy(ask = Clarify(frame.id, (frame.params["questions"] as? JsonArray).orEmpty().mapNotNull {
            val q = it as? JsonObject ?: return@mapNotNull null
            Question(q["qid"].str() ?: return@mapNotNull null, q["question"].str().orEmpty(), q.strings("choices"))
        }))
        else -> this
    }
    is Frame.Event -> {
        val p = frame.payload
        when (frame.type) {
            "message.start" -> copy(running = true)
            "message.delta" -> p["text"].str()?.let { text ->
                val last = items.lastOrNull()
                if (last is AssistantMsg) copy(items = items.dropLast(1) + last.copy(text = last.text + text))
                else add(AssistantMsg(text))
            } ?: this
            "message.interim" ->
                if (p["already_streamed"].str() == "true" || p["text"].str().isNullOrBlank()) this
                else add(AssistantMsg(p["text"].str()!!))
            // thinking.delta is spinner text and reasoning.available repeats the answer; neither is reasoning.
            "reasoning.delta" -> p["text"].str()?.let { text ->
                val last = items.lastOrNull()
                if (last is Thinking) copy(items = items.dropLast(1) + last.copy(text = last.text + text))
                else add(Thinking(text))
            } ?: this
            "tool.start" -> add(ToolCall(
                p["tool_id"].str().orEmpty(), p["name"].str() ?: "tool",
                p["preview"].str() ?: p["context"].str() ?: p["args_text"].str().orEmpty()))
            "tool.complete" -> copy(items = items.map {
                if (it is ToolCall && it.id == p["tool_id"].str()) it.copy(done = true, detail = p["summary"].str() ?: it.detail) else it
            })
            "message.complete" -> {
                var s = copy(running = false, ask = null)
                val text = p["text"].str()
                // A streamed reply is already on screen; only a non-streamed one arrives here.
                if (!text.isNullOrBlank() && s.items.lastOrNull() !is AssistantMsg && p["response_reused"].str() != "true")
                    s = s.add(AssistantMsg(text))
                if (p["status"].str() == "interrupted") s = s.add(Stopped)
                p["error"].str()?.takeIf { it.isNotBlank() }?.let { s = s.add(Notice(it)) }
                s
            }
            "error" -> copy(running = false, ask = null).add(Notice(p["message"].str().orEmpty()))
            "session.title" -> copy(title = p["title"].str() ?: title)
            "request.cancel" -> if (ask?.rpcId == p["id"].str()) copy(ask = null) else this
            else -> this
        }
    }
}
