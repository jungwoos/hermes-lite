package com.ssunday.hermeslite

import org.junit.Assert.assertFalse
import org.junit.Test

class NotifierTimeoutTest {
    @Test fun timeoutClearsServiceUp() {
        Notifier.serviceTimedOut()
        assertFalse(Notifier.serviceUp)
    }
}
