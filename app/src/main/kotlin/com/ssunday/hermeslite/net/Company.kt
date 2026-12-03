package com.ssunday.hermeslite.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/** Models for the optional `company` dashboard plugin. Unknown keys are ignored; numbers may be int or float. [CompanySent.at] is the server text "YYYY-MM-DD HH:MM". */
data class CompanySent(val at: String?, val kind: String?, val item: String?, val note: String?)

data class CompanyRunning(val id: String?, val title: String?, val assignee: String?, val project: String?)

data class CompanyProject(
    val slug: String,
    val name: String,
    val coordinator: String?,
    /** Items waiting for the user; empty when the project has no STATUS_LINE. */
    val approvals: List<String>,
    val sent: List<CompanySent>,
    val ready: Int,
    val running: Int,
    val blocked: Int,
    val doneToday: Int,
)

data class CompanyWorker(val name: String, val running: List<CompanyRunning>)

/** [kind] is approval, blocked, rejected, cron, overrun or stale. [sent] is set once the user already answered. */
data class CompanyAttention(
    val kind: String, val project: String, val text: String,
    val sent: CompanySent?, val task: String?, val who: String?,
    /** "approve" or "done" for an item waiting on the user (the button to show); null for a plain watch item. */
    val action: String? = null,
)

data class CompanyOverview(
    val now: Double?,
    val slotsMax: Int?,
    val slotsRunning: List<CompanyRunning>,
    val nextWakeAt: Double?,
    val nextWakeProject: String?,
    val headName: String?,
    val projects: List<CompanyProject>,
    val workers: List<CompanyWorker>,
    val attention: List<CompanyAttention>,
    val ownerLabel: String? = null,
    /** `features.approvals`; a server that doesn't say has approvals. */
    val approvalsEnabled: Boolean = true,
)

/** Outcome of loading the overview. Anything but [Ok] means "no company plugin here": hide the tab. */
sealed interface CompanyResult {
    data class Ok(val overview: CompanyOverview) : CompanyResult
    data object Unavailable : CompanyResult
    /** The request itself failed (network): the plugin may well be there, so keep what was shown. */
    data object Failed : CompanyResult
    /** HTTP 401: the login session expired; the caller should re-login. */
    data object SessionExpired : CompanyResult
}

/** Outcome of loading one approval's detail text. */
sealed interface DetailResult {
    data class Ok(val text: String) : DetailResult
    data object Unavailable : DetailResult
    data object SessionExpired : DetailResult
}

data class CompanyApproved(val ok: Boolean, val line: String?, val woke: Boolean)

/** Outcome of an approval. [AlreadyHandled] (HTTP 409) means: refresh the list. */
sealed interface ApproveResult {
    data class Done(val value: CompanyApproved) : ApproveResult
    data object AlreadyHandled : ApproveResult
    /** HTTP 401: the login session expired; the caller should re-login. */
    data object SessionExpired : ApproveResult
}

private fun JsonElement?.obj() = this as? JsonObject
private fun JsonElement?.arr() = this as? JsonArray ?: JsonArray(emptyList())
private fun JsonElement?.num() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull
/** A JSON string only; numbers, booleans and null give null. */
private fun JsonElement?.text() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun JsonElement?.int() = num()?.toInt()

private fun sent(e: JsonElement?): CompanySent? = e.obj()?.let {
    CompanySent(it["at"].text(), it["kind"].str(), it["item"].str(), it["note"].str())
}

private fun running(e: JsonElement): CompanyRunning? = e.obj()?.let {
    CompanyRunning(it["id"].str(), it["title"].str(), it["assignee"].str(), it["project"].str())
}

fun parseCompanyOverview(o: JsonObject): CompanyOverview {
    val wake = o["next_wake"] as? JsonArray
    return CompanyOverview(
        now = o["now"].num(),
        slotsMax = o["slots"].obj()?.get("max").int(),
        slotsRunning = o["slots"].obj()?.get("running").arr().mapNotNull(::running),
        nextWakeAt = wake?.getOrNull(0).num(),
        nextWakeProject = wake?.getOrNull(1).str(),
        headName = o["head"].obj()?.get("name").str(),
        projects = o["projects"].arr().mapNotNull { e ->
            val p = e.obj() ?: return@mapNotNull null
            val slug = p["slug"].str() ?: return@mapNotNull null
            val counts = p["counts"].obj()
            CompanyProject(
                slug = slug,
                name = p["name"].str() ?: slug,
                coordinator = p["coordinator"].str(),
                approvals = p["status"].obj()?.get("approvals").arr().mapNotNull { it.str() },
                sent = p["sent"].arr().mapNotNull(::sent),
                ready = counts?.get("ready").int() ?: 0,
                running = counts?.get("running").int() ?: 0,
                blocked = counts?.get("blocked").int() ?: 0,
                doneToday = counts?.get("done_today").int() ?: 0,
            )
        },
        workers = o["workers"].arr().mapNotNull { e ->
            val w = e.obj() ?: return@mapNotNull null
            CompanyWorker(w["name"].str() ?: return@mapNotNull null, w["running"].arr().mapNotNull(::running))
        },
        attention = o["attention"].arr().mapNotNull { e ->
            val a = e.obj() ?: return@mapNotNull null
            CompanyAttention(
                a["kind"].str() ?: return@mapNotNull null, a["project"].str().orEmpty(), a["text"].str().orEmpty(),
                sent(a["sent"]), a["task"].str(), a["who"].str(),
                a["action"].text()?.takeIf { it == "approve" || it == "done" },
            )
        },
        ownerLabel = o["owner"].obj()?.get("label").str(),
        approvalsEnabled = (o["features"].obj()?.get("approvals") as? JsonPrimitive)?.booleanOrNull ?: true,
    )
}

/** Maps the overview HTTP answer to a result: only a 2xx JSON object counts as a company plugin. */
fun companyOverviewResult(code: Int, body: String): CompanyResult {
    if (code == 401) return CompanyResult.SessionExpired
    if (code !in 200..299) return CompanyResult.Unavailable
    val o = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return CompanyResult.Unavailable
    if (o["projects"] !is JsonArray) return CompanyResult.Unavailable
    return CompanyResult.Ok(parseCompanyOverview(o))
}

/** Maps the detail HTTP answer: only a 2xx JSON object with a string `text` is [DetailResult.Ok]. */
fun companyDetailResult(code: Int, body: String): DetailResult {
    if (code == 401) return DetailResult.SessionExpired
    if (code !in 200..299) return DetailResult.Unavailable
    val o = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return DetailResult.Unavailable
    return o["text"].text()?.let { DetailResult.Ok(it) } ?: DetailResult.Unavailable
}

/** Maps the approve HTTP answer; 409 becomes [ApproveResult.AlreadyHandled], 401 [ApproveResult.SessionExpired], other failures throw. */
fun approveResult(code: Int, body: String): ApproveResult {
    if (code == 409) return ApproveResult.AlreadyHandled
    if (code == 401) return ApproveResult.SessionExpired
    if (code !in 200..299) throw HermesException(code, "POST /approve failed ($code)")
    val o = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull()
    return ApproveResult.Done(CompanyApproved(
        (o?.get("ok") as? JsonPrimitive)?.booleanOrNull ?: false, o?.get("line").str(),
        (o?.get("woke") as? JsonPrimitive)?.booleanOrNull ?: false))
}
