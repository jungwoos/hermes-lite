package com.ssunday.hermeslite.net

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

class CompanyLogicTest {
    private val json = """
    {"now":1,"owner":{"label":"Jungwoo"},"features":{"approvals":true},"head":{"name":"Max"},
     "slots":{"max":3,"running":[{"id":"t1","assignee":"builder","project":"demo"}]},
     "next_wake":[0,"demo"],
     "projects":[{"slug":"demo","name":"Demo","coordinator":"demo-co","counts":{}},{"slug":"solo","name":"Solo","coordinator":null,"counts":{}}],
     "workers":[{"name":"builder","running":[{"id":"t1","project":"demo"}]},{"name":"idle","running":[]}],
     "attention":[
      {"kind":"approval","project":"demo","text":"Ship it","action":"approve"},
      {"kind":"approval","project":"demo","text":"Do thing (me)","action":"done"},
      {"kind":"approval","project":"demo","text":"Sent one","action":"approve","sent":{"at":"2026-12-03 10:05","kind":"approve"}},
      {"kind":"approval","project":"solo","text":"No coordinator","action":"approve"},
      {"kind":"blocked","project":"demo","text":"Stuck"},
      {"kind":"stale","project":"demo","text":"Old","action":"bogus"}]}"""
    private fun o(s: String = json) = (companyOverviewResult(200, s) as CompanyResult.Ok).overview

    @Test fun parsesOwnerFeaturesAndAction() {
        val x = o()
        assertEquals("Jungwoo", x.ownerLabel); assertTrue(x.approvalsEnabled)
        assertEquals(listOf("approve", "done", "approve", "approve", null, null), x.attention.map { it.action })
    }

    @Test fun featuresMissingMeansApprovalsOn() {
        assertTrue(o("""{"projects":[]}""").approvalsEnabled); assertNull(o("""{"projects":[]}""").ownerLabel)
        assertFalse(o("""{"projects":[],"features":{"approvals":false}}""").approvalsEnabled)
    }

    @Test fun tabShownOnlyWhenOk() {
        assertTrue(showCompanyTab(CompanyResult.Ok(o())))
        assertFalse(showCompanyTab(CompanyResult.Unavailable)); assertFalse(showCompanyTab(CompanyResult.SessionExpired)); assertFalse(showCompanyTab(null))
    }

    @Test fun splitsNeedsYouAndWatch() {
        assertEquals(4, needsYou(o()).size); assertEquals(listOf("Stuck", "Old"), watch(o()).map { it.text })
        val off = o(json.replace("\"approvals\":true", "\"approvals\":false"))
        assertTrue(needsYou(off).isEmpty())
    }

    @Test fun buttonNeedsActionNoSentAndCoordinator() {
        val x = o(); val a = x.attention
        assertTrue(canAct(x, a[0])); assertTrue(canAct(x, a[1]))
        assertFalse(canAct(x, a[2])); assertFalse(canAct(x, a[3])); assertFalse(canAct(x, a[4]))
    }

    @Test fun summaryCounts() {
        val s = summarize(o(), ZoneId.of("UTC"))
        assertEquals(CompanySummary(1, 3, 4, 1, "00:00"), s)
        assertEquals("—", summarize(o(json.replace("\"next_wake\":[0,\"demo\"],", "")), ZoneId.of("UTC")).nextWake)
        assertNull(summarize(o(json.replace("\"max\":3", "\"max\":null"))).max)
    }

    @Test fun teamRowsSkipProjectsWithoutCoordinator() {
        assertEquals(listOf(CoordinatorRow("Demo", "demo-co", listOf("builder"), 2)), team(o()))
    }

    @Test fun sentClockTakesTime() { assertEquals("10:05", sentClock("2026-12-03 10:05")); assertEquals("", sentClock(null)) }

    @Test fun refreshKeepsLastOverviewOnTransientFailure() {
        val last = o()
        assertEquals(last, nextCompany(last, CompanyResult.Failed))
        assertEquals(last, nextCompany(last, CompanyResult.SessionExpired))
        assertNull(nextCompany(last, CompanyResult.Unavailable))
        assertEquals(last, nextCompany(null, CompanyResult.Ok(last)))
    }

    @Test fun orgLayoutNodesAndLinks() {
        val l = orgLayout(o(), 400f, "Shared")
        // owner, head, 1 coordinator (solo has none), band, 2 workers
        assertEquals(6, l.nodes.size)
        assertEquals(listOf("owner" to "head", "head" to "co:demo"), l.edges)
        assertEquals(listOf("worker:builder" to "co:demo"), l.runLinks)
        assertTrue(l.nodes.all { it.x >= 0f && it.x + it.w <= 400f })
        assertTrue(l.nodes.all { it.y + it.h <= l.height })
    }

    @Test fun orgLayoutWrapsNarrow() {
        val wide = orgLayout(o(), 800f, "S"); val narrow = orgLayout(o(), 130f, "S")
        assertEquals(wide.nodes.size, narrow.nodes.size)
        assertTrue(narrow.height > wide.height)
    }

    @Test fun speechLine() {
        assertEquals("Demo: demo-co, builder working, 2 approvals", coordinatorSpeech(CoordinatorRow("Demo", "demo-co", listOf("builder"), 2), "2 approvals"))
    }
}

class CompanyDetailFlowTest {
    private fun att(p: String, t: String) = CompanyAttention("approval", p, t, null, null, null, "approve")

    @Test fun detailQueryEncodesSpacesKoreanAndAmpersand() {
        val item = "Ship v2 & 배포 승인 (정우님)"
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("h").addPathSegments("api/plugins/company/detail")
            .addQueryParameter("project", "demo").addQueryParameter("item", item).build()
        assertEquals(item, url.queryParameter("item"))
        assertEquals(setOf("project", "item"), url.queryParameterNames)
        assertTrue(!url.toString().contains(" ") && !url.toString().contains("& "))
    }

    @Test fun detailTextKeptAsReceived() {
        val md = "## 제목\n- a & b\n"
        assertEquals(DetailResult.Ok(md), companyDetailResult(200, buildJsonObject { put("text", md) }.toString()))
    }

    @Test fun approveAnswersMapToFollowUps() {
        assertEquals(FollowUp.AlreadyHandled, followUp(approveResult(409, "")))
        assertEquals(FollowUp.Reload, followUp(approveResult(200, """{"ok":true}""")))
        assertEquals(FollowUp.SignIn, followUp(approveResult(401, "")))
    }

    @Test fun selectionIsByProjectAndText() {
        assertTrue(sameItem(att("a", "x"), att("a", "x")))
        assertTrue(!sameItem(att("a", "x"), att("b", "x")))
        assertTrue(!sameItem(att("a", "x"), att("a", "y")))
    }
}
