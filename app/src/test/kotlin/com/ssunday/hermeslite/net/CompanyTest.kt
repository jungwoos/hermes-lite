package com.ssunday.hermeslite.net

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class CompanyTest {
    private val full = """
    {"now":1796251000.5,"day0":1796223600,"extra":"ignored",
     "head":{"name":"Max","profile":"default","model":"m"},
     "slots":{"max":3,"running":[{"id":"t_aaaaaaaa","title":"Build","assignee":"builder","started_at":1796250000,"max_runtime":7200,"project":"demo","board":"demo"}]},
     "next_wake":[1796254800.0,"demo"],
     "projects":[
      {"slug":"demo","name":"데모","coordinator":"demo-co","status":{"raw":"x","mtime":1.5,"approvals":["배포 승인 (정우님)","스토어 올리기"]},
       "sent":[{"item":"스토어 올리기","at":"2026-12-03 10:00","kind":"승인"}],
       "counts":{"ready":2,"running":1,"blocked":0,"done_today":4},"blocked":[]},
      {"slug":"bare","coordinator":"bare-co","status":{"raw":"","mtime":null},"sent":[],"counts":{"ready":0,"running":0,"blocked":1,"done_today":0}}],
     "workers":[{"name":"builder","model":"m","ready":1,"running":[{"id":"t_aaaaaaaa","title":"Build","assignee":"builder","project":"demo"}]},{"name":"reviewer","running":[]}],
     "attention":[
      {"kind":"approval","project":"demo","text":"배포 승인 (정우님)","sent":null},
      {"kind":"approval","project":"demo","text":"스토어 올리기","sent":{"at":"2026-12-03 10:00","kind":"승인","item":"스토어 올리기","note":"ok"}},
      {"kind":"blocked","project":"bare","text":"막힘","task":"t_bbbbbbbb","who":"builder"},
      {"kind":"stale","project":"bare","text":"안 바뀜"}],
     "runs":[]}"""

    private fun ok(body: String) = (companyOverviewResult(200, body) as CompanyResult.Ok).overview

    @Test fun parsesFullOverview() {
        val o = ok(full)
        assertEquals(3, o.slotsMax); assertEquals(1, o.slotsRunning.size); assertEquals("builder", o.slotsRunning[0].assignee)
        assertEquals(1796254800.0, o.nextWakeAt!!, 0.0); assertEquals("demo", o.nextWakeProject); assertEquals("Max", o.headName)
        val p = o.projects[0]
        assertEquals(listOf("배포 승인 (정우님)", "스토어 올리기"), p.approvals)
        assertEquals(CompanySent("2026-12-03 10:00", "승인", "스토어 올리기", null), p.sent[0])
        assertEquals(listOf(2, 1, 0, 4), listOf(p.ready, p.running, p.blocked, p.doneToday))
        assertEquals(listOf("builder", "reviewer"), o.workers.map { it.name }); assertEquals(1, o.workers[0].running.size)
    }

    @Test fun attentionSentTaskAndWhoAreOptional() {
        val a = ok(full).attention
        assertNull(a[0].sent); assertEquals("ok", a[1].sent!!.note)
        assertEquals("t_bbbbbbbb", a[2].task); assertEquals("builder", a[2].who)
        assertNull(a[3].task); assertNull(a[3].who); assertNull(a[3].sent)
    }

    @Test fun nullsAndMissingApprovals() {
        val o = ok("""{"now":1,"slots":{"max":null,"running":[]},"next_wake":null,"head":{"name":"Max"},
            "projects":[{"slug":"bare","status":{"raw":"","mtime":null},"sent":[],"counts":{"ready":0.0,"running":0,"blocked":1,"done_today":0}}],
            "workers":[],"attention":[]}""")
        assertNull(o.slotsMax); assertNull(o.nextWakeAt); assertNull(o.nextWakeProject)
        assertEquals(emptyList<String>(), o.projects[0].approvals)
        assertEquals("bare", o.projects[0].name)
        assertEquals(1, o.projects[0].blocked)
    }

    @Test fun floatCountsAndMissingSlotsAccepted() {
        val o = ok("""{"projects":[{"slug":"a","counts":{"ready":2.0,"running":1.0}}]}""")
        assertEquals(2, o.projects[0].ready); assertNull(o.slotsMax); assertTrue(o.attention.isEmpty())
    }

    @Test fun overviewUnavailableWhenNotPlugin() {
        assertEquals(CompanyResult.Unavailable, companyOverviewResult(404, """{"detail":"Not Found"}"""))
        assertEquals(CompanyResult.Unavailable, companyOverviewResult(500, "{}"))
        assertEquals(CompanyResult.Unavailable, companyOverviewResult(200, "<html>spa</html>"))
        assertEquals(CompanyResult.Unavailable, companyOverviewResult(200, """{"hello":1}"""))
        assertEquals(CompanyResult.Unavailable, companyOverviewResult(200, "[]"))
    }

    @Test fun parsesDetailText() {
        val o = Json.parseToJsonElement("""{"project":"demo","item":"x","text":"# 제목\n본문"}""").jsonObject
        assertEquals("# 제목\n본문", o["text"].str())
    }

    @Test fun detailQueryEncodesKoreanSpacesAndParens() {
        val item = "배포 승인 (정우님) & 확인=1"
        val url = "http://h:9119".toHttpUrl().newBuilder().addPathSegments("api/plugins/company/detail")
            .addQueryParameter("project", "demo").addQueryParameter("item", item).build()
        val q = url.encodedQuery!!
        assertTrue(q, ' ' !in q && "%26" in q && "%3D" in q && "%EB%B0%B0" in q)
        assertEquals(item, url.queryParameter("item")); assertEquals("demo", url.queryParameter("project"))
    }

    @Test fun approveOk() {
        val r = approveResult(200, """{"ok":true,"line":"- [ ] 2026-12-03 10:00 | 승인 | 항목","woke":true}""") as ApproveResult.Done
        assertEquals(CompanyApproved(true, "- [ ] 2026-12-03 10:00 | 승인 | 항목", true), r.value)
        assertEquals(false, (approveResult(200, """{"ok":true,"line":"l","woke":false}""") as ApproveResult.Done).value.woke)
    }

    @Test fun approve409IsAlreadyHandled() {
        assertEquals(ApproveResult.AlreadyHandled, approveResult(409, """{"detail":"이미 처리됐거나 없는 승인 항목. 새로고침하세요"}"""))
    }

    @Test fun approveOtherErrorsThrow() {
        assertEquals(404, assertThrows(HermesException::class.java) { approveResult(404, "{}") }.code)
        assertEquals(500, assertThrows(HermesException::class.java) { approveResult(500, "") }.code)
    }

    @Test fun numericSentAtIsIgnored() {
        val o = ok("""{"projects":[{"slug":"a","sent":[{"at":1796250500,"kind":"승인","item":"x"}]}]}""")
        assertNull(o.projects[0].sent[0].at); assertEquals("x", o.projects[0].sent[0].item)
    }

    @Test fun overview401IsSessionExpired() {
        assertEquals(CompanyResult.SessionExpired, companyOverviewResult(401, """{"detail":"Unauthorized"}"""))
    }

    @Test fun detailMapping() {
        assertEquals(DetailResult.Ok("# 제목"), companyDetailResult(200, """{"text":"# 제목"}"""))
        assertEquals(DetailResult.Unavailable, companyDetailResult(200, "<html>spa</html>"))
        assertEquals(DetailResult.Unavailable, companyDetailResult(200, """{"project":"demo"}"""))
        assertEquals(DetailResult.Unavailable, companyDetailResult(404, """{"detail":"Not Found"}"""))
        assertEquals(DetailResult.SessionExpired, companyDetailResult(401, ""))
    }

    @Test fun approve401IsSessionExpired() {
        assertEquals(ApproveResult.SessionExpired, approveResult(401, ""))
    }
}
