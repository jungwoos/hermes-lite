package com.ssunday.hermeslite

import com.ssunday.hermeslite.ui.RightPane
import com.ssunday.hermeslite.ui.rightPane
import org.junit.Test
import org.junit.Assert.assertEquals

class RightPaneTest {
    @Test fun settingsWinOverEverything() = assertEquals(RightPane.Settings, rightPane(true, 2, true, true))
    @Test fun companyTabShowsCompanyOverChat() = assertEquals(RightPane.Company, rightPane(false, 2, true, true))
    @Test fun companyTabWithoutDataFallsToChat() = assertEquals(RightPane.Chat, rightPane(false, 2, false, true))
    @Test fun otherTabsShowChat() = assertEquals(RightPane.Chat, rightPane(false, 1, true, true))
    @Test fun nothingOpenShowsInvitation() { assertEquals(RightPane.Pick, rightPane(false, 0, true, false)); assertEquals(RightPane.Pick, rightPane(false, 2, false, false)) }
}
