package com.ssunday.hermeslite

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CanSendTest {
    @Test fun newChatCanSend() = assertTrue(canSend(lost = false, needsAttach = false, attached = false))
    @Test fun existingChatNotAttachedCannotSend() = assertFalse(canSend(lost = false, needsAttach = true, attached = false))
    @Test fun existingChatAttachedCanSend() = assertTrue(canSend(lost = false, needsAttach = true, attached = true))
    @Test fun lostCannotSend() = assertFalse(canSend(lost = true, needsAttach = false, attached = true))
    @Test fun failedAttachExistingChatCannotSend() = assertFalse(canSend(lost = true, needsAttach = true, attached = false))
}
