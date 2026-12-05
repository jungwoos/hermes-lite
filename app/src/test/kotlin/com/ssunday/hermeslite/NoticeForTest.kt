package com.ssunday.hermeslite

import com.ssunday.hermeslite.net.HermesException
import java.io.IOException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeForTest {
    @Test fun okhttpIoIsUnreachable() = assertEquals(NoticeText(R.string.err_unreachable), noticeFor(IOException("unexpected end of stream")))
    @Test fun ourOwnTextKept() = assertEquals(NoticeText(raw = "a.png is too large"), noticeFor(UserFacingException("a.png is too large")))
    @Test fun socketClosed() = assertEquals(NoticeText(R.string.err_unreachable), noticeFor(HermesException(0, "socket is closed")))
    @Test fun notConnected() = assertEquals(NoticeText(R.string.err_unreachable), noticeFor(HermesException(0, "not connected")))
    @Test fun otherHermesCode() = assertEquals(NoticeText(R.string.err_generic, 5000), noticeFor(HermesException(5000, "boom")))
    @Test fun http401() = assertEquals(NoticeText(R.string.err_sign_in), noticeFor(HermesException(401, "x")))
    @Test fun unknownException() = assertEquals(NoticeText(R.string.err_generic, 0), noticeFor(IllegalStateException("x")))
    @Test fun timeout() {
        val e = runCatching { runBlocking { withTimeout(1) { delay(1000) } } }.exceptionOrNull()!!
        assert(e is TimeoutCancellationException)
        assertEquals(NoticeText(R.string.err_unreachable), noticeFor(e))
    }
}
