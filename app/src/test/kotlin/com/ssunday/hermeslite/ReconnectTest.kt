package com.ssunday.hermeslite

import com.ssunday.hermeslite.net.HermesException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ReconnectTest {
    @Test fun refusedSignInIsFatal() = assertTrue(isFatal(HermesException(401, "")))
    @Test fun notHermesIsFatal() = assertTrue(isFatal(HermesException(-1, "")))
    @Test fun serverErrorIsTransient() = assertFalse(isFatal(HermesException(503, "")))
    @Test fun missingTicketIsTransient() = assertFalse(isFatal(HermesException(0, "server gave no socket ticket")))
    @Test fun ioErrorIsTransient() = assertFalse(isFatal(IOException("timeout")))
    @Test fun backoffSteps() = assertEquals(listOf(1000L, 2000L, 5000L, 10000L, 30000L), (0..4).map(::retryDelay))
    @Test fun backoffHoldsAtLast() = assertEquals(30000L, retryDelay(MAX_RETRIES))
    @Test fun negativeAttemptClamps() = assertEquals(1000L, retryDelay(-1))
}
