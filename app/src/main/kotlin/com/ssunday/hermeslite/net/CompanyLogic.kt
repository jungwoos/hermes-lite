package com.ssunday.hermeslite.net

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Pure decisions behind the Company tab and cover screen, kept out of the UI so they can be unit tested. */

/** The tab exists only when the server answered the overview; anything else means "no company plugin here". */
fun showCompanyTab(result: CompanyResult?): Boolean = result is CompanyResult.Ok

/** The overview to keep after a refresh: a transient failure or expired session keeps [last]; only "not there" (Unavailable) hides the tab. */
fun nextCompany(last: CompanyOverview?, result: CompanyResult): CompanyOverview? = when (result) {
    is CompanyResult.Ok -> result.overview
    CompanyResult.Unavailable -> null
    CompanyResult.Failed, CompanyResult.SessionExpired -> last
}

/** Items waiting on the user, in server order. Empty when the server turned approvals off. */
fun needsYou(o: CompanyOverview): List<CompanyAttention> = if (o.approvalsEnabled) o.attention.filter { it.action != null } else emptyList()

/** Everything else the user should keep an eye on. */
fun watch(o: CompanyOverview): List<CompanyAttention> = o.attention.filter { it.action == null }

/** Whether the item gets a button: not yet answered, and its project has a coordinator to hear the answer. */
fun canAct(o: CompanyOverview, a: CompanyAttention): Boolean =
    a.action != null && a.sent == null && o.projects.firstOrNull { it.slug == a.project }?.coordinator != null

/** The same waiting item across refreshes: matched by project and text, as the server has no id. */
fun sameItem(a: CompanyAttention, b: CompanyAttention) = a.project == b.project && a.text == b.text

/** What to do after an approval answer. */
enum class FollowUp { Reload, AlreadyHandled, SignIn }

fun followUp(r: ApproveResult): FollowUp = when (r) {
    is ApproveResult.Done -> FollowUp.Reload
    ApproveResult.AlreadyHandled -> FollowUp.AlreadyHandled
    ApproveResult.SessionExpired -> FollowUp.SignIn
}

data class CompanySummary(val running: Int, val max: Int?, val needsYou: Int, val blocked: Int, val nextWake: String)

fun clock(epochSeconds: Double?, zone: ZoneId = ZoneId.systemDefault()): String =
    epochSeconds?.let { DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochSecond(it.toLong()).atZone(zone)) } ?: "—"

fun summarize(o: CompanyOverview, zone: ZoneId = ZoneId.systemDefault()) = CompanySummary(
    o.slotsRunning.size, o.slotsMax, needsYou(o).size, o.attention.count { it.kind == "blocked" }, clock(o.nextWakeAt, zone))

/** "2026-12-03 10:00" → "10:00"; anything else is shown as received. */
fun sentClock(at: String?): String = at?.let { Regex("""\d\d:\d\d$""").find(it)?.value ?: it }.orEmpty()

/** One Team line: a project's coordinator, the workers busy on it, and how many answers it waits for. */
data class CoordinatorRow(val project: String, val coordinator: String, val workers: List<String>, val waiting: Int)

fun team(o: CompanyOverview): List<CoordinatorRow> = o.projects.mapNotNull { p ->
    val name = p.coordinator ?: return@mapNotNull null
    CoordinatorRow(p.name, name,
        o.workers.filter { w -> w.running.any { it.project == p.slug } }.map { it.name },
        needsYou(o).count { it.project == p.slug && it.sent == null })
}
