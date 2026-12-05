package com.ssunday.hermeslite.chat

import com.ssunday.hermeslite.net.Frame
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteTest {
    private fun req(method: String, sid: String) = Frame.ServerRequest("r1", method, buildJsonObject { put("session_id", sid) })

    @Test fun openSessionWindowOnlyDeclines() = assertEquals(Route.Decline("r1"), route(req("preview.read", "s1"), "s1", true))
    @Test fun withoutCapabilityStillRefuses() = assertEquals(Route.Refuse("r1"), route(req("preview.read", "s1"), "s1", false))
    @Test fun otherSessionTourDeclines() = assertEquals(Route.Decline("r1"), route(req("tour", "s2"), "s1", true))
    @Test fun sudoNeverDeclines() = assertEquals(Route.Refuse("r1"), route(req("sudo", "s1"), "s1", true))
    @Test fun openApprovalReduces() = assertEquals(Route.Reduce, route(req("approval", "s1"), "s1", true))
    @Test fun otherApprovalIgnored() = assertEquals(Route.Ignore, route(req("approval", "s2"), "s1", true))
}
