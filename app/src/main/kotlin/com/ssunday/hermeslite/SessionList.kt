package com.ssunday.hermeslite

import com.ssunday.hermeslite.net.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

private val MACHINE_SOURCES = setOf("cron", "kanban", "oneshot", "subagent", "tool")

/** Reads a `profiles.list` answer into bots; the bot chat is `resolved_id`, else `id`. */
fun parseBots(json: JsonElement?): List<Bot> =
    ((json as? JsonObject)?.get("profiles") as? JsonArray).orEmpty().mapNotNull { row ->
        val o = row as? JsonObject ?: return@mapNotNull null
        val name = o["name"].str() ?: return@mapNotNull null
        val chat = o["canonical_session"] as? JsonObject
        Bot(name, o["display_name"].str()?.takeIf { it.isNotBlank() } ?: name, o["description"].str().orEmpty(),
            chat?.get("preview").str().orEmpty(), chat?.get("resolved_id").str() ?: chat?.get("id").str())
    }

/** Reads a `session.list` answer; scheduled and machine-made sessions are not conversations to pick up. */
fun parseSessions(json: JsonElement?, profile: String): List<SessionRow> =
    ((json as? JsonObject)?.get("sessions") as? JsonArray).orEmpty().mapNotNull { row ->
        val o = row as? JsonObject ?: return@mapNotNull null
        if (o["source"].str() in MACHINE_SOURCES) return@mapNotNull null
        SessionRow(o["resolved_id"].str() ?: o["id"].str() ?: return@mapNotNull null, o["title"].str().orEmpty(),
            o["preview"].str().orEmpty(), (o["started_at"] as? JsonPrimitive)?.doubleOrNull ?: 0.0, profile)
    }

/** [fetched] maps each asked profile to its rows, or null if its call failed; a failed profile keeps its previous rows. */
fun mergeSessions(previous: List<SessionRow>, fetched: Map<String, List<SessionRow>?>): List<SessionRow> =
    (fetched.values.filterNotNull().flatten() + previous.filter { fetched[it.profile] == null })
        .sortedByDescending { it.startedAt }
